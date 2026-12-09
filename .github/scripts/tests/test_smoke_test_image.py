"""Checks how the image smoke test reads compose.yml and waits for a service."""

import importlib.util
from pathlib import Path
import unittest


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

    def test_an_unreachable_address_is_not_ready(self):
        self.assertFalse(SMOKE.is_ready("http://127.0.0.1:1/actuator/health/readiness"))


if __name__ == "__main__":
    unittest.main()
