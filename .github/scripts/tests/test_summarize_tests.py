"""Checks the summary of a CI run against reports written in a temporary tree."""

import importlib.util
import json
from pathlib import Path
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "summarize-tests.py"
SPEC = importlib.util.spec_from_file_location("summarize_tests", SCRIPT)
assert SPEC and SPEC.loader
SUMMARY = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SUMMARY)

PASSED = {"CAMBIOS": "success", "ESTATICO": "success", "UNITARIAS": "success",
          "FUNCIONALES": "success", "SECRETOS": "success", "IMAGEN": "skipped",
          "TERRAFORM": "skipped", "OPENAPI": "skipped", "PROYECTOS": '["identity-service"]'}


def suite(name: str, tests: int, failures: int = 0, skipped: int = 0, cases: str = "") -> str:
    return (f'<testsuite name="{name}" tests="{tests}" failures="{failures}" errors="0" '
            f'skipped="{skipped}" time="1.5">{cases}</testsuite>')


class SummarizeTestsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)

    def write(self, path: str, text: str) -> None:
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8")

    def junit(self, module: str, task: str, name: str, xml: str) -> None:
        self.write(f"work/{module}/build/test-results/{task}/TEST-{name}.xml", xml)

    def save(self, folder: str, data: dict) -> None:
        self.write(f"results/{folder}/{SUMMARY.FILE_NAME}", json.dumps(data))

    def report(self, env: dict) -> str:
        return SUMMARY.report(self.root / "results", self.root / "load", env)

    def test_no_qa_is_not_reported_as_executed_on_pr(self):
        text = self.report({**PASSED, 'CARGA': 'success', 'ALLOW_EMPTY_QA_PR': 'true'})
        self.assertIn('No ejecutado: QA sin configurar', text)

    def test_module_b_sanitized_metrics_appear_in_ci(self):
        self.write('load/a/summary.json', json.dumps({'metrics': {
            'checks': {'passes': 3, 'fails': 0},
            'peo_samples{operation:query}': {'count': 3, 'rate': 2},
            'peo_http_5xx{operation:query}': {'value': 0},
            'peo_end_to_end_ms{operation:query}': {'med': 10, 'p(95)': 20, 'p(99)': 30},
        }}))
        text = self.report({**PASSED, 'CARGA': 'success'})
        self.assertIn('| query | 3 | 2.0 | 10.0 | 20.0 | 30.0 | 0.0 |', text)

    def test_counts_by_module_and_keeps_the_failed_tests(self):
        case = ('<testcase classname="ec.edu.mentora.idn.RolTest" name="rejects()">'
                '<failure message="expected: &lt;a|b&gt;&#10;but was c"/></testcase>')
        self.junit("services/identity-service", "test", "A", suite("A", 10, failures=1, cases=case))
        self.junit("services/identity-service", "test", "B", suite("x.ArquitecturaHexagonalTest", 12))
        self.junit("libs/platform", "test", "C", suite("C", 3, skipped=1))
        self.junit("services/identity-service", "integrationTest", "D", suite("D", 99))

        data = SUMMARY.collect("unitarias", self.root / "work")

        modules = {part["name"]: part for part in data["modules"]}
        self.assertEqual((modules["identity-service"]["tests"], modules["platform"]["tests"]), (22, 3))
        self.assertEqual(data["architecture"]["tests"], 12)
        self.assertEqual(data["failures"], [{"module": "identity-service", "test": "RolTest.rejects()",
                                             "message": "expected: &lt;a\\|b> but was c"}])

    def test_counts_the_terraform_tests_of_each_folder(self):
        log = ('== terraform fmt\n== infra/terraform/modules/alb\n  run "private_alb"... pass\n'
               'Success! 2 passed, 0 failed.\n== infra/terraform/modules/ecs\n'
               '  run "reject_latest"... fail\nFailure! 7 passed, 1 failed.\n')

        data = SUMMARY.terraform(log)

        self.assertEqual([(part["name"], part["tests"], part["failed"]) for part in data["modules"]],
                         [("modules/alb", 2, 0), ("modules/ecs", 8, 1)])
        self.assertEqual(data["failures"][0]["test"], "reject_latest")

    def test_reads_a_single_artifact_that_has_no_folder_of_its_own(self):
        self.junit("services/identity-service", "test", "A", suite("A", 187))
        self.save(".", SUMMARY.collect("unitarias", self.root / "work"))

        text = self.report(PASSED)

        self.assertIn("| Unitarias | ✅ Correcto | 187 | 187 | 0 | 0 | 1.5 s |", text)

    def test_adds_up_several_jobs_and_shows_every_type(self):
        part = {"name": "identity-service", "tests": 5, "failed": 0, "skipped": 0, "seconds": 2.0}
        self.save("a", {"kind": "unitarias", "modules": [part], "architecture": None,
                        "coverage": [{"service": "identity-service", "covered": 9, "total": 10,
                                      "minimum": 80.0}]})
        self.save("b", {"kind": "terraform", "modules": [{**part, "name": "modules/alb", "tests": 2}]})

        text = self.report({**PASSED, "TERRAFORM": "success"})

        self.assertIn("**✅ Ningún trabajo falló.**", text)
        self.assertIn("| Funcionales e integración | ✅ Correcto (sin pruebas) | – |", text)
        self.assertIn("| Terraform | ✅ Correcto | 2 | 2 | 0 | 0 | – |", text)
        self.assertIn("| Carga (k6, verificaciones) | ⚪ Todavía no está en el CI de esta rama |", text)
        self.assertIn("| Extremo a extremo | ⚪ Todavía no hay una suite |", text)
        self.assertIn("| identity-service | ✅ 90.00 % | 9/10 | 80 % |", text)

    def test_says_why_a_job_did_not_run(self):
        env = {**PASSED, "UNITARIAS": "skipped", "FUNCIONALES": "skipped", "RAPIDO": "true"}

        self.assertIn("| 3. Pruebas unitarias | ⚪ Omitido: en PR a dev no se ejecutan |", self.report(env))
        self.assertIn("| 5. Comprobar imagen | ⚪ Omitido: el cambio no le afecta |",
                      self.report(PASSED))
        self.assertIn("| 4. Pruebas funcionales | ⚪ Omitido: falló un trabajo anterior |",
                      self.report({**env, "ESTATICO": "failure"}))

    def test_shows_the_measures_of_k6(self):
        metrics = {"checks": {"passes": 90, "fails": 10}, "http_reqs": {"count": 100},
                   "http_req_failed": {"value": 0.02}, "http_req_duration": {"p(95)": 310.4}}
        self.write("load/summary.json", json.dumps({"metrics": metrics}))

        text = self.report({**PASSED, "CARGA": "failure"})

        self.assertIn("**❌ Con fallos:** 9. Pruebas de carga.", text)
        self.assertIn("| Carga (k6, verificaciones) | ❌ Falló | 100 | 90 | 10 | 0 | – |", text)
        self.assertIn("| Peticiones fallidas | 2.00 % |", text)
        self.assertIn("| Duración p95 | 310 ms |", text)
        self.assertIn("| Duración p99 | n/d |", text)

    def test_adds_the_counts_and_keeps_the_worst_times_of_several_laboratories(self):
        for lab, requests, p95 in (("A", 100, 200), ("B", 50, 400)):
            metrics = {"checks": {"passes": requests, "fails": 0}, "http_reqs": {"count": requests},
                       "http_req_duration": {"p(95)": p95}}
            self.write(f"load/load-tests-qa-{lab}/summary.json", json.dumps({"metrics": metrics}))

        text = self.report({**PASSED, "CARGA": "success"})

        self.assertIn("2 laboratorios", text)
        self.assertIn("| Peticiones | 150 |", text)
        self.assertIn("| Duración p95 | 400 ms |", text)

    def test_says_when_the_load_tests_could_not_run(self):
        text = self.report({**PASSED, "CARGA": "failure"})

        self.assertIn("La carga no dejó mediciones", text)


if __name__ == "__main__":
    unittest.main()
