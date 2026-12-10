import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
import urllib.error

spec = importlib.util.spec_from_file_location("load_script", Path(__file__).parents[1] / "load-tests.py")
load_script = importlib.util.module_from_spec(spec)
spec.loader.exec_module(load_script)

URL = "https://abc123.execute-api.us-east-1.amazonaws.com/qa"
CONFIGURED = {"LOAD_BASE_URL": URL, "LOAD_USERNAME": "load-admin", "LOAD_PASSWORD": "not-a-real-password"}


class Response:
    def __init__(self, status):
        self.status = status

    def __enter__(self):
        return self

    def __exit__(self, *args):
        return False


def opener_answering(*codes):
    """Answers with each code in turn; an exception in the list is raised."""
    queue = list(codes)
    calls = []

    def opener(url, timeout):
        calls.append(url)
        item = queue.pop(0) if len(queue) > 1 else queue[0]
        if isinstance(item, Exception):
            raise item
        if item >= 400:
            raise urllib.error.HTTPError(url, item, "answer", {}, None)
        return Response(item)

    opener.calls = calls
    return opener


def no_wait(_):
    return None


class InputsTest(unittest.TestCase):
    def test_defaults_are_the_smoke_profile_and_every_scenario(self):
        inputs = load_script.read_inputs({})
        self.assertEqual(("smoke", ["public", "sign-in", "authorized"], "1"), (inputs["profile"], inputs["scenarios"], inputs["factor"]))

    def test_an_unknown_profile_is_an_error(self):
        with self.assertRaises(load_script.InputError):
            load_script.read_inputs({"PROFILE": "soak"})

    def test_an_unknown_scenario_is_an_error(self):
        with self.assertRaises(load_script.InputError):
            load_script.read_inputs({"SCENARIOS": "public,write"})

    def test_the_factor_must_be_a_positive_number(self):
        for factor in ("0", "-1", "two", "1; rm -rf"):
            with self.subTest(factor=factor), self.assertRaises(load_script.InputError):
                load_script.read_inputs({"RATE_FACTOR": factor})

    def test_the_script_defaults_to_module_a(self):
        self.assertEqual("tests/load/module-a.js", load_script.read_inputs({})["script"])

    def test_another_module_can_name_its_script(self):
        self.assertEqual("tests/load/module-b/enrolment.js", load_script.read_inputs({"SCRIPT": "tests/load/module-b/enrolment.js"})["script"])

    def test_a_script_outside_tests_load_is_an_error(self):
        for script in ("scripts/evil.js", "tests/load/../../evil.js", "tests/load/run.sh", "/tmp/x.js", "tests/load/a b.js"):
            with self.subTest(script=script), self.assertRaises(load_script.InputError):
                load_script.read_inputs({"SCRIPT": script})

    def test_the_target_defaults_to_qa(self):
        self.assertEqual("qa", load_script.read_inputs({})["target"])

    def test_an_unknown_target_is_an_error(self):
        with self.assertRaises(load_script.InputError):
            load_script.read_inputs({"ENTORNO": "staging"})

    def test_production_takes_only_the_smoke_profile(self):
        self.assertEqual("prod", load_script.read_inputs({"ENTORNO": "prod"})["target"])
        for profile in ("load", "stress"):
            with self.subTest(profile=profile), self.assertRaises(load_script.InputError):
                load_script.read_inputs({"ENTORNO": "prod", "PROFILE": profile})
        self.assertEqual("stress", load_script.read_inputs({"ENTORNO": "qa", "PROFILE": "stress"})["profile"])

    def test_a_decimal_factor_is_accepted(self):
        self.assertEqual("0.5", load_script.read_inputs({"RATE_FACTOR": "0.5"})["factor"])


class AddressTest(unittest.TestCase):
    def test_the_trailing_slash_is_removed(self):
        self.assertEqual(URL, load_script.normalize_url(URL + "/"))

    def test_only_https_without_credentials_is_accepted(self):
        for raw in ("http://example.com", "https://user:pass@example.com", "https://exa mple.com", "", "localhost:8081"):
            with self.subTest(raw=raw):
                self.assertIsNone(load_script.normalize_url(raw))


class ReachabilityTest(unittest.TestCase):
    def test_an_answer_under_500_means_it_is_up(self):
        self.assertIsNone(load_script.answers(URL, opener_answering(200), sleeper=no_wait))
        self.assertIsNone(load_script.answers(URL, opener_answering(401), sleeper=no_wait))

    def test_it_asks_the_public_route(self):
        opener = opener_answering(200)
        load_script.answers(URL, opener, sleeper=no_wait)
        self.assertEqual([URL + "/v1/login-methods"], opener.calls)

    def test_a_gateway_that_answers_503_is_down(self):
        self.assertEqual("HTTP 503", load_script.answers(URL, opener_answering(503), sleeper=no_wait))

    def test_it_retries_and_recovers(self):
        self.assertIsNone(load_script.answers(URL, opener_answering(503, 503, 200), sleeper=no_wait))

    def test_a_connection_error_is_down(self):
        failure = load_script.answers(URL, opener_answering(urllib.error.URLError("no route")), sleeper=no_wait)
        self.assertEqual("URLError", failure)


class PrecheckTest(unittest.TestCase):
    def up(self, url):
        return None

    def down(self, url):
        return "HTTP 503"

    def test_a_configured_and_reachable_qa_is_ready(self):
        decision = load_script.precheck(CONFIGURED, probe=self.up)
        self.assertTrue(decision["ready"])
        self.assertEqual(URL, decision["base_url"])

    def test_without_settings_it_is_not_ready_and_says_what_is_missing(self):
        decision = load_script.precheck({}, probe=self.up)
        self.assertFalse(decision["ready"])
        text = " ".join(decision["reasons"])
        for name in ("LOAD_BASE_URL", "LOAD_USERNAME", "LOAD_PASSWORD"):
            self.assertIn(name, text)

    def test_empty_secrets_count_as_missing(self):
        decision = load_script.precheck({**CONFIGURED, "LOAD_PASSWORD": "  "}, probe=self.up)
        self.assertFalse(decision["ready"])

    def test_the_public_scenario_needs_no_account(self):
        decision = load_script.precheck({"LOAD_BASE_URL": URL, "SCENARIOS": "public"}, probe=self.up)
        self.assertTrue(decision["ready"])

    def test_a_laboratory_that_does_not_answer_is_not_ready(self):
        decision = load_script.precheck(CONFIGURED, probe=self.down)
        self.assertFalse(decision["ready"])
        self.assertIn("HTTP 503", decision["reasons"][0])

    def test_the_reasons_name_the_environment_that_is_tested(self):
        self.assertIn("production", load_script.precheck({"ENTORNO": "prod"}, probe=self.up)["reasons"][0])
        self.assertIn("production", load_script.precheck({**CONFIGURED, "ENTORNO": "prod"}, probe=self.down)["reasons"][0])
        self.assertIn("QA", load_script.precheck({}, probe=self.up)["reasons"][0])

    def test_a_bad_address_is_an_error(self):
        with self.assertRaises(load_script.InputError):
            load_script.precheck({**CONFIGURED, "LOAD_BASE_URL": "http://localhost:8081"}, probe=self.up)

    def test_wrong_inputs_fail_even_when_the_settings_are_missing(self):
        with self.assertRaises(load_script.InputError):
            load_script.precheck({"PROFILE": "soak"}, probe=self.up)


class OutputsTest(unittest.TestCase):
    def test_the_outputs_and_the_summary_of_a_run_that_did_not_start(self):
        with tempfile.TemporaryDirectory() as folder:
            output, summary = Path(folder, "output"), Path(folder, "summary")
            decision = load_script.precheck({}, probe=lambda url: None)
            load_script.write_outputs(decision, str(output), str(summary), "A")
            self.assertIn("ready=false", output.read_text(encoding="utf-8"))
            text = summary.read_text(encoding="utf-8")
            self.assertIn("not run", text)
            self.assertIn("fails on purpose", text)
            self.assertIn("LOAD_BASE_URL", text)

    def test_a_ready_run_writes_no_summary(self):
        with tempfile.TemporaryDirectory() as folder:
            output, summary = Path(folder, "output"), Path(folder, "summary")
            decision = load_script.precheck(CONFIGURED, probe=lambda url: None)
            load_script.write_outputs(decision, str(output), str(summary), "A")
            self.assertIn("ready=true", output.read_text(encoding="utf-8"))
            self.assertIn(f"base_url={URL}", output.read_text(encoding="utf-8"))
            self.assertFalse(summary.exists())


class ExitCodeTest(unittest.TestCase):
    """The step of the workflow is red when the tests cannot run: a pass that tested nothing is a lie."""

    def run_precheck(self, env):
        with tempfile.TemporaryDirectory() as folder:
            output = Path(folder, "output")
            env = {**env, "GITHUB_OUTPUT": str(output), "GITHUB_STEP_SUMMARY": str(Path(folder, "summary"))}
            return load_script.main(["load-tests.py", "precheck"], env)

    def test_it_fails_when_the_environment_is_not_configured(self):
        self.assertEqual(1, self.run_precheck({}))

    def test_it_fails_when_the_inputs_are_wrong(self):
        self.assertEqual(1, self.run_precheck({"PROFILE": "soak"}))


class SummaryTest(unittest.TestCase):
    def write(self, content):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        path = Path(folder.name, "summary.json")
        path.write_text(json.dumps(content), encoding="utf-8")
        return path

    def test_it_reads_the_values_at_the_top_level_of_each_metric(self):
        path = self.write({"metrics": {
            "http_reqs": {"count": 1200, "rate": 20},
            "http_req_failed": {"value": 0.002},
            "checks": {"value": 0.998},
            "http_req_duration": {"p(95)": 212.4, "p(99)": 640.9},
            "dropped_iterations": {"count": 0},
        }})
        text = load_script.summarize(path, "A", "load")
        for expected in ("| Requests | 1200 |", "| Failed requests | 0.20 % |", "| Duration p95 | 212 ms |", "| Dropped iterations | 0 |"):
            self.assertIn(expected, text)

    def test_it_reads_the_values_under_values(self):
        path = self.write({"metrics": {"http_req_duration": {"values": {"p(95)": 100, "p(99)": 200}}}})
        self.assertIn("| Duration p99 | 200 ms |", load_script.summarize(path, "A", "smoke"))

    def test_the_title_names_production(self):
        path = self.write({"metrics": {}})
        self.assertTrue(load_script.summarize(path, "A", "smoke", "production").startswith("## Load tests of production A"))

    def test_a_missing_metric_is_not_available(self):
        self.assertIn("| Requests | n/a |", load_script.summarize(self.write({"metrics": {}}), "A", "smoke"))


if __name__ == "__main__":
    unittest.main()
