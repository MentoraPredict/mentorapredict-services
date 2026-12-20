"""Checks how the image smoke test reads compose.yml and waits for a service."""

import importlib.util
from pathlib import Path
import unittest
from unittest.mock import patch


SCRIPT = Path(__file__).resolve().parents[1] / "smoke-test-image.py"
SPEC = importlib.util.spec_from_file_location("smoke_test_image", SCRIPT)
assert SPEC and SPEC.loader
SMOKE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SMOKE)


class SmokeTestImageTest(unittest.TestCase):
    def setUp(self):
        self.now = 0.0

    def wait(self, answers, running=True, timeout=30):
        replies = iter(answers)

        def sleep(seconds):
            self.now += seconds

        SMOKE.wait_until_ready(lambda: next(replies, False), lambda: running, timeout,
                               clock=lambda: self.now, sleep=sleep)

    def test_reads_the_image_and_container_port(self):
        config = {"services": {"identity-service": {
            "image": "mentorapredict/identity-service:local",
            "ports": [{"target": 8080, "published": "8081"}]}}}
        self.assertEqual(SMOKE.compose_service(config, "identity-service"),
                         ("mentorapredict/identity-service:local", 8080))

    def test_rejects_a_service_missing_from_compose(self):
        with self.assertRaisesRegex(ValueError, "compose.yml"):
            SMOKE.compose_service({"services": {}}, "identity-service")

    def test_rejects_a_service_without_published_port(self):
        with self.assertRaises(ValueError):
            SMOKE.compose_service({"services": {"a": {"image": "a:local"}}}, "a")

    def test_waits_until_the_service_is_ready(self):
        self.wait([False, False, True])
        self.assertEqual(self.now, 6)

    def test_fails_at_once_when_the_container_stops(self):
        with self.assertRaisesRegex(RuntimeError, "stopped"):
            self.wait([False], running=False)
        self.assertEqual(self.now, 0)

    def test_fails_when_the_time_runs_out(self):
        with self.assertRaisesRegex(RuntimeError, "not ready"):
            self.wait([], timeout=9)

    def test_builds_only_the_dependencies_that_have_a_build_and_no_image(self):
        config = {"services": {
            "identity-service": {"image": "identity:local", "build": {"context": "."},
                                 "depends_on": {"eureka-server": {}, "kafka": {}}},
            "eureka-server": {"image": "eureka:local", "build": {"context": "."}, "depends_on": {"relay": {}}},
            "relay": {"image": "relay:local", "build": {"context": "."}},
            "kafka": {"image": "kafka:4"}}}
        self.assertEqual(["eureka-server", "relay"], sorted(SMOKE.dependencies_to_build(
            config, "identity-service", lambda image: False)))
        self.assertEqual(["relay"], SMOKE.dependencies_to_build(
            config, "identity-service", lambda image: image == "eureka:local"))
        self.assertEqual([], SMOKE.dependencies_to_build(
            config, "identity-service", lambda image: True))

    def test_a_service_without_dependencies_builds_nothing(self):
        config = {"services": {"audit-service": {"image": "audit:local", "build": {"context": "."}}}}
        self.assertEqual([], SMOKE.dependencies_to_build(config, "audit-service", lambda i: False))

    def test_an_unreachable_address_is_not_ready(self):
        self.assertFalse(SMOKE.is_ready("http://127.0.0.1:1/actuator/health/readiness"))

    def test_module_b_refuses_non_ci_before_calling_docker(self):
        with patch.dict("os.environ", {"GITHUB_ACTIONS": "false", "CI": "false"}), \
                patch.object(SMOKE.subprocess, "check_call") as docker:
            with self.assertRaisesRegex(RuntimeError, "isolated GitHub Actions"):
                SMOKE.smoke_module_b("people-service", None, 10)
            docker.assert_not_called()

    def test_module_b_uses_separate_projects_and_only_its_own_cleanup(self):
        with patch.dict("os.environ", {"GITHUB_ACTIONS": "true", "CI": "true"}), \
                patch.object(SMOKE.subprocess, "check_call") as check_call, \
                patch.object(SMOKE.subprocess, "run") as run, \
                patch.object(SMOKE.subprocess, "check_output", return_value="127.0.0.1:12345"), \
                patch.object(SMOKE.subprocess, "call") as cleanup, \
                patch.object(SMOKE, "is_ready", return_value=True):
            SMOKE.smoke_module_b("academic-service", None, 10)
            commands = [item.args[0] for item in check_call.call_args_list]
            ca_check = next(command for command in commands if command[:2] == ["docker", "run"])
            self.assertIn("sha256sum -c", ca_check[-1])
            self.assertIn("/app/rds-ca.pem", ca_check[-1])
            self.assertEqual(run.call_count, 2)  # Provisioning and synthetic ACA seed.
            commands = [item.args[0] for item in cleanup.call_args_list]
            self.assertEqual(len(commands), 2)
            projects = [command[command.index("--project-name") + 1] for command in commands]
            self.assertNotEqual(*projects)
            self.assertTrue(all(project.startswith("mpc574ci") for project in projects))
            self.assertTrue(all("--remove-orphans" not in command for command in commands))

    def test_module_b_accepts_an_explicit_local_image_without_retagging(self):
        with patch.dict("os.environ", {"GITHUB_ACTIONS": "true", "CI": "true",
                                      "MODULE_B_SMOKE_IMAGE": "mpc560-qa2-aca:local"}), \
                patch.object(SMOKE.subprocess, "check_call") as check_call, \
                patch.object(SMOKE.subprocess, "run"), \
                patch.object(SMOKE.subprocess, "check_output", return_value="127.0.0.1:12345"), \
                patch.object(SMOKE.subprocess, "call"), \
                patch.object(SMOKE, "is_ready", return_value=True):
            SMOKE.smoke_module_b("academic-service", None, 10)
            self.assertIn(["docker", "image", "inspect", "mpc560-qa2-aca:local"],
                          [call.args[0] for call in check_call.call_args_list])

    def test_module_b_archive_cannot_be_replaced_by_local_image_override(self):
        archive = Path("scanned.oci.tar")
        with patch.dict("os.environ", {"GITHUB_ACTIONS": "true", "CI": "true",
                                      "MODULE_B_SMOKE_IMAGE": "untrusted:local"}), \
                patch.object(SMOKE, "load_archive") as load, \
                patch.object(SMOKE.subprocess, "check_call"), \
                patch.object(SMOKE.subprocess, "run"), \
                patch.object(SMOKE.subprocess, "check_output", return_value="127.0.0.1:12345"), \
                patch.object(SMOKE.subprocess, "call"), \
                patch.object(SMOKE, "is_ready", return_value=True):
            SMOKE.smoke_module_b("people-service", archive, 10)
            load.assert_called_once_with(archive, "mentorapredict/people-service:local")


if __name__ == "__main__":
    unittest.main()
