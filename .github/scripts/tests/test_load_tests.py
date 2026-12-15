import importlib.util
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest import mock
import urllib.error
import uuid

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

    def test_production_refuses_only_the_stress_profile(self):
        for profile in ("smoke", "load"):
            with self.subTest(profile=profile):
                self.assertEqual("prod", load_script.read_inputs({"ENTORNO": "prod", "PROFILE": profile})["target"])
        with self.assertRaises(load_script.InputError):
            load_script.read_inputs({"ENTORNO": "prod", "PROFILE": "stress"})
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


def nothing(env, target):
    return None, "the account has no deployed environment"


def check(env, probe=lambda url: None, discover=nothing):
    return load_script.precheck(env, probe=probe, discover=discover)


class PrecheckTest(unittest.TestCase):
    def down(self, url):
        return "HTTP 503"

    def test_a_configured_and_reachable_qa_is_ready(self):
        decision = check(CONFIGURED)
        self.assertTrue(decision["ready"])
        self.assertEqual(URL, decision["base_url"])

    def test_both_environments_need_only_the_password_and_find_the_rest(self):
        for target in ("qa", "prod"):
            with self.subTest(target=target):
                decision = check({"ENTORNO": target, "LOAD_PASSWORD": "not-a-real-password"},
                                 discover=lambda env, target: (URL, ""))
                self.assertTrue(decision["ready"])
                self.assertEqual((URL, "pruebascarga"), (decision["base_url"], decision["default_username"]))

    def test_without_a_password_the_laboratory_is_skipped(self):
        decision = check({})
        self.assertEqual((False, False), (decision["ready"], decision["broken"]))
        self.assertIn("LOAD_PASSWORD", decision["reasons"][0])
        self.assertNotIn("LOAD_USERNAME", decision["reasons"][0])

    def test_empty_secrets_count_as_missing(self):
        self.assertFalse(check({**CONFIGURED, "LOAD_PASSWORD": "  "})["ready"])

    def test_the_public_scenario_needs_no_account(self):
        self.assertTrue(check({"LOAD_BASE_URL": URL, "SCENARIOS": "public"})["ready"])

    def test_a_laboratory_without_a_deployment_is_skipped_and_says_why(self):
        decision = check({"LOAD_PASSWORD": "not-a-real-password"})
        self.assertEqual((False, False), (decision["ready"], decision["broken"]))
        self.assertIn("no deployed environment", decision["reasons"][0])

    def test_a_deployment_that_does_not_answer_is_broken(self):
        decision = check(CONFIGURED, probe=self.down)
        self.assertEqual((False, True), (decision["ready"], decision["broken"]))
        self.assertIn("HTTP 503", decision["reasons"][0])

    def test_the_reasons_name_the_environment_that_is_tested(self):
        self.assertIn("production", check({**CONFIGURED, "ENTORNO": "prod"}, probe=self.down)["reasons"][0])
        self.assertIn("QA", check(CONFIGURED, probe=self.down)["reasons"][0])

    def test_a_bad_address_is_an_error(self):
        with self.assertRaises(load_script.InputError):
            check({**CONFIGURED, "LOAD_BASE_URL": "http://localhost:8081"})

    def test_wrong_inputs_fail_even_when_the_settings_are_missing(self):
        with self.assertRaises(load_script.InputError):
            check({"PROFILE": "soak"})


class DiscoveryTest(unittest.TestCase):
    LABORATORY = {"PERMITIR_DESPLIEGUE_AWS": "true", "AWS_REGION": "us-east-1", "AWS_ACCESS_KEY_ID": "key"}

    def discover(self, env, stdout="abc123", code=0, target="qa"):
        self.asked = []

        def run(command, **kwargs):
            self.asked.append(command)
            return subprocess.CompletedProcess(command, code, stdout, "")
        return load_script.discover_url(env, target, run)

    def test_it_builds_the_address_of_the_api_of_the_environment(self):
        self.assertEqual((URL, ""), self.discover(self.LABORATORY))
        self.assertIn("mp-stg-", " ".join(self.asked[0]))
        address, _ = self.discover(self.LABORATORY, target="prod")
        self.assertTrue(address.endswith("/prod"))

    def test_a_laboratory_that_is_not_allowed_is_not_asked(self):
        address, why = self.discover({**self.LABORATORY, "PERMITIR_DESPLIEGUE_AWS": "false"})
        self.assertIsNone(address)
        self.assertIn("PERMITIR_DESPLIEGUE_AWS", why)
        self.assertEqual([], self.asked)

    def test_without_credentials_or_region_it_is_not_asked(self):
        for name in ("AWS_REGION", "AWS_ACCESS_KEY_ID"):
            with self.subTest(name=name):
                self.assertIsNone(self.discover({**self.LABORATORY, name: ""})[0])
                self.assertEqual([], self.asked)

    def test_a_session_that_ended_or_an_empty_account_has_no_address(self):
        self.assertIn("session", self.discover(self.LABORATORY, code=255)[1])
        self.assertIn("no deployed", self.discover(self.LABORATORY, stdout="")[1])


class OutputsTest(unittest.TestCase):
    def write(self, decision):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        output, summary = Path(folder.name, "output"), Path(folder.name, "summary")
        with mock.patch("builtins.print") as printed:
            load_script.write_outputs(decision, str(output), str(summary), "A")
        self.printed = " ".join(str(call.args[0]) for call in printed.call_args_list)
        return output.read_text(encoding="utf-8"), summary

    def test_a_skipped_laboratory_is_a_notice(self):
        output, summary = self.write(check({}))
        self.assertIn("ready=false", output)
        self.assertIn("skipped", summary.read_text(encoding="utf-8"))
        self.assertIn("::notice", self.printed)

    def test_a_broken_environment_is_an_error(self):
        _, summary = self.write(check(CONFIGURED, probe=lambda url: "HTTP 503"))
        self.assertIn("failed", summary.read_text(encoding="utf-8"))
        self.assertIn("::error", self.printed)

    def test_a_ready_run_writes_no_summary(self):
        output, summary = self.write(check(CONFIGURED))
        self.assertIn("ready=true", output)
        self.assertIn(f"base_url={URL}", output)
        self.assertFalse(summary.exists())


class ExitCodeTest(unittest.TestCase):
    """A skipped laboratory does not fail its job; the run fails when none was tested."""

    def run_main(self, command, env):
        with tempfile.TemporaryDirectory() as folder, mock.patch("builtins.print"):
            env = {"GITHUB_OUTPUT": str(Path(folder, "output")),
                   "GITHUB_STEP_SUMMARY": str(Path(folder, "summary")), **env}
            return load_script.main(["load-tests.py", command], env)

    def test_a_laboratory_that_is_not_configured_is_skipped(self):
        self.assertEqual(0, self.run_main("precheck", {}))

    def test_it_fails_when_the_inputs_are_wrong(self):
        self.assertEqual(1, self.run_main("precheck", {"PROFILE": "soak"}))

    def test_a_run_that_tested_nothing_fails(self):
        with tempfile.TemporaryDirectory() as folder:
            self.assertEqual(1, self.run_main("result", {"RESULTS_FOLDER": folder}))
            Path(folder, "load-tests-qa-B").mkdir()
            Path(folder, "load-tests-qa-B", "summary.json").write_text("{}", encoding="utf-8")
            self.assertEqual(0, self.run_main("result", {"RESULTS_FOLDER": folder}))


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


class ModuleBTest(unittest.TestCase):
    def setUp(self):
        self.base = {
            "MODULO": "B", "ENTORNO": "qa", "PROFILE": "load", "LOAD_BASE_URL": URL,
            "LOAD_B_USERNAME_A": "load-a", "LOAD_B_PASSWORD_A": "fake-a",
            "LOAD_B_USERNAME_B": "load-b", "LOAD_B_PASSWORD_B": "fake-b",
            "LOAD_B_TENANT_A": str(uuid.UUID(int=501)), "LOAD_B_TENANT_B": str(uuid.UUID(int=502)),
            "LOAD_B_FIXTURE_JSON": json.dumps({"A": [str(uuid.UUID(int=i)) for i in range(1, 101)],
                                                "B": [str(uuid.UUID(int=i)) for i in range(101, 201)]}),
        }

    def test_b_defaults_and_reuses_gateway(self):
        with mock.patch("builtins.print"):
            result = check(self.base)
        self.assertTrue(result['ready'])
        self.assertEqual(result['script'], 'tests/load/module-b.js')
        self.assertEqual(result['scenarios'], ['query', 'list', 'isolation'])
        self.assertEqual(result['load_b_peo_url'], URL)
        self.assertEqual(result['load_b_identity_url_a'], URL)

    def test_b_independent_https_urls(self):
        env = {**self.base, 'LOAD_B_PEO_URL': 'https://peo.test/qa', 'LOAD_B_IDENTITY_URL_B': 'https://id.test/qa'}
        with mock.patch('builtins.print'):
            result = check(env)
        self.assertEqual(result['load_b_peo_url'], 'https://peo.test/qa')
        self.assertEqual(result['load_b_identity_url_b'], 'https://id.test/qa')
        with self.assertRaises(load_script.InputError):
            check({**env, 'LOAD_B_PEO_URL': 'http://peo.test'})

    def test_b_checks_both_identity_origins_and_peo(self):
        env = {**self.base, 'LOAD_B_IDENTITY_URL_A': 'https://ida.test/qa',
               'LOAD_B_IDENTITY_URL_B': 'https://idb.test/qa', 'LOAD_B_PEO_URL': 'https://peo.test/qa'}
        calls = []
        with mock.patch('builtins.print'):
            result = load_script.precheck(env, probe=lambda url: calls.append(url),
                                          peo_probe=lambda url: calls.append(url))
        self.assertTrue(result['ready'])
        self.assertEqual(calls, ['https://ida.test/qa', 'https://idb.test/qa', 'https://peo.test/qa'])
        with mock.patch('builtins.print'):
            result = load_script.precheck(env, probe=lambda url: None, peo_probe=lambda url: 'HTTP 503')
        self.assertTrue(result['broken'])

    def test_b_explicit_urls_need_no_gateway_discovery(self):
        env = {**self.base, 'LOAD_BASE_URL': '', 'LOAD_B_IDENTITY_URL_A': 'https://ida.test/qa',
               'LOAD_B_IDENTITY_URL_B': 'https://idb.test/qa', 'LOAD_B_PEO_URL': 'https://peo.test/qa'}
        with mock.patch('builtins.print'):
            result = check(env)
        self.assertTrue(result['ready'])
        self.assertEqual(result['base_url'], 'https://ida.test/qa')

    def test_b_no_aca_or_writes_without_contract(self):
        for scenarios in ('aca_periods', 'register', 'update', 'query,query', 'unknown'):
            with self.subTest(scenarios=scenarios), self.assertRaises(load_script.InputError):
                load_script.read_inputs({**self.base, 'SCENARIOS': scenarios})

    def test_academic_requires_explicit_approved_policy_and_fixture(self):
        academic = {**self.base, 'SCENARIOS': 'aca_periods,aca_structure',
                    'LOAD_B_ACA_POLICY_APPROVED': 'yes', 'LOAD_B_ACA_TENANT_ALIAS': 'A',
                    **{f'LOAD_B_ACA_{kind}_ID': str(uuid.UUID(int=600+i)) for i, kind in enumerate(('PERIOD', 'LEVEL', 'COURSE', 'GROUP'))}}
        with mock.patch('builtins.print'):
            self.assertTrue(check(academic)['ready'])
        for override in ({'LOAD_B_ACA_POLICY_APPROVED': ''}, {'LOAD_B_ACA_PERIOD_ID': 'invalid'}, {'SCENARIOS':'aca_denial'}):
            with self.assertRaises(load_script.InputError):
                check({**academic, **override})

    def test_b_production_only_smoke_reads(self):
        self.assertEqual('prod', load_script.read_inputs({**self.base, 'ENTORNO':'prod', 'PROFILE':'smoke'})['target'])
        for profile, scenarios in [('load','query'), ('stress','query'), ('smoke','register')]:
            with self.assertRaises(load_script.InputError):
                load_script.read_inputs({**self.base, 'ENTORNO':'prod', 'PROFILE':profile, 'SCENARIOS':scenarios})

    def test_b_missing_secrets_skip_and_invalid_fixture_fails(self):
        self.assertFalse(check({**self.base, 'LOAD_B_PASSWORD_B': ''})['ready'])
        for change in ({'LOAD_B_TENANT_B': self.base['LOAD_B_TENANT_A']}, {'LOAD_B_FIXTURE_JSON': '{bad'}, {'LOAD_B_USERNAME_A':'rector'}):
            with self.assertRaises(load_script.InputError):
                check({**self.base, **change})

    def test_no_qa_in_pr_is_not_claimed_as_tested(self):
        with tempfile.TemporaryDirectory() as folder, mock.patch('builtins.print'):
            summary = Path(folder, 'summary')
            env = {'RESULTS_FOLDER': folder, 'ALLOW_EMPTY_QA_PR':'true', 'GITHUB_STEP_SUMMARY':str(summary)}
            self.assertEqual(0, load_script.main(['x', 'result'], env))
            self.assertIn('not run', summary.read_text(encoding='utf-8'))
            self.assertEqual(1, load_script.main(['x', 'result'], {**env, 'ALLOW_EMPTY_QA_PR':'false'}))
            self.assertEqual(1, load_script.main(['x', 'result'], {**env, 'ENTORNO':'prod'}))

    def test_b_summary_is_strictly_sanitized(self):
        with tempfile.TemporaryDirectory() as folder:
            source, destination = Path(folder, 'raw'), Path(folder, 'summary.json')
            source.write_text(json.dumps({'setup_data': {'token':'secret'}, 'metrics': {
                'peo_samples{operation:query}': {'count': 3, 'rate': 2, 'url':'https://private/uuid'},
                'peo_end_to_end_ms{operation:query}': {'med': 3, 'p(95)': 4, 'p(99)': 5},
                'peo_http_5xx{operation:query}': {'value': 0},
                'http_req_duration{url:https://private/uuid}': {'med': 1},
                'checks': {'passes': 3, 'fails': 0},
            }}), encoding='utf-8')
            load_script.sanitize_summary(source, destination)
            text = destination.read_text(encoding='utf-8')
            self.assertNotIn('secret', text)
            self.assertNotIn('https://private', text)
            self.assertNotIn('uuid', text)
            self.assertIn('| query | 3 | 2.00 | 3.0 | 4.0 | 5.0 | 0.00% |', load_script.summarize_b(destination, 'A', 'load', 'QA'))


if __name__ == "__main__":
    unittest.main()
