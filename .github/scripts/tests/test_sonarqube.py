"""Checks what SonarQube is loaded with and how the result of the quality gate is shown."""

import importlib.util
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[3]


def module(name: str, path: str):
    spec = importlib.util.spec_from_file_location(name, ROOT / path)
    assert spec and spec.loader
    loaded = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(loaded)
    return loaded


CONFIGURE = module("sonar_configure", "infra/sonarqube/configure.py")
SUMMARY = module("sonar_summary", ".github/scripts/sonar-summary.py")


class FakeServer:
    """Answers what a new server answers and keeps the calls that change something."""

    def __init__(self, conditions: list[dict]):
        self.conditions = conditions
        self.changes: list[tuple[str, dict]] = []

    def call(self, path: str, data: dict | None = None, password: str | None = None) -> dict:
        if data is not None:
            self.changes.append((path, data))
            return {"token": "sqp_new"} if path.endswith("/generate") else {}
        if path.startswith("api/system/status"):
            return {"status": "UP"}
        if path.startswith("api/authentication/validate"):
            return {"valid": False}
        if path.startswith("api/qualitygates/show"):
            return {"conditions": self.conditions}
        return {}


class SonarQubeTest(unittest.TestCase):
    def setUp(self):
        self.definition = json.loads(CONFIGURE.DEFINITION.read_text(encoding="utf-8"))

    def test_the_gate_asks_what_the_task_asks_for_new_code(self):
        limits = {c["metric"]: (c["op"], c["error"]) for c in self.definition["gate"]["conditions"]}

        self.assertEqual(limits["new_coverage"], ("LT", "80"))
        self.assertEqual(limits["new_duplicated_lines_density"], ("GT", "3"))
        self.assertEqual(limits["new_vulnerabilities"], ("GT", "0"))
        self.assertEqual(limits["new_reliability_rating"], ("GT", "1"))
        self.assertEqual(limits["new_maintainability_rating"], ("GT", "1"))

    def test_the_analysis_and_the_server_name_the_same_project(self):
        properties = (ROOT / "sonar-project.properties").read_text(encoding="utf-8")
        key = self.definition["project"]["key"]

        self.assertIn(f"sonar.projectKey={key}\n", properties)
        self.assertEqual(SUMMARY.PROJECT, key)

    def test_leaves_the_gate_as_the_file_says(self):
        current = [{"id": "1", "metric": "new_coverage", "op": "LT", "error": "60"},
                   {"id": "2", "metric": "new_violations", "op": "GT", "error": "0"},
                   {"id": "3", "metric": "new_vulnerabilities", "op": "GT", "error": "0"}]
        wanted = [{"metric": "new_coverage", "op": "LT", "error": "80"},
                  {"metric": "new_vulnerabilities", "op": "GT", "error": "0"},
                  {"metric": "new_reliability_rating", "op": "GT", "error": "1"}]

        self.assertEqual(CONFIGURE.gate_changes(current, wanted), [
            ("update_condition", {"id": "1", "metric": "new_coverage", "op": "LT", "error": "80"}),
            ("create_condition", {"metric": "new_reliability_rating", "op": "GT", "error": "1"}),
            ("delete_condition", {"id": "2"})])

    def test_loads_a_new_server_and_gives_a_token_only_of_analysis(self):
        server = FakeServer([])
        server.password = "Aa1-secret-of-the-test"

        token = CONFIGURE.load(server, self.definition, with_token=True)

        paths = [path for path, _ in server.changes]
        self.assertEqual(paths[0], "api/users/change_password")
        self.assertEqual(paths.count("api/qualitygates/create_condition"), 5)
        self.assertIn("api/qualitygates/select", paths)
        self.assertEqual(token, "sqp_new")
        self.assertEqual(server.changes[-1][1]["type"], "PROJECT_ANALYSIS_TOKEN")

    def test_the_summary_shows_which_condition_failed(self):
        text = SUMMARY.table({"status": "ERROR", "conditions": [
            {"metricKey": "new_vulnerabilities", "status": "ERROR", "actualValue": "1", "errorThreshold": "0"}]},
            "https://sonar.example/")

        self.assertIn("**❌ No se cumple** (ERROR).", text)
        self.assertIn("| Vulnerabilidades nuevas | 1 | máximo 0 | ❌ |", text)
        self.assertIn("https://sonar.example/dashboard?id=mentorapredict-services", text)

    def test_the_summary_lists_each_finding_with_its_file_and_line(self):
        text = SUMMARY.findings("Vulnerabilidades abiertas", {"paging": {"total": 2}, "issues": [
            {"severity": "CRITICAL", "component": "mentorapredict-services:services/a/A.java", "line": 7,
             "rule": "java:S2077", "message": "Do not build | this query."}]})

        self.assertIn("### Vulnerabilidades abiertas: 2", text)
        self.assertIn("| Crítica | `services/a/A.java:7` | `java:S2077` | Do not build \\| this query. |", text)
        self.assertIn("Se muestran 1", text)

    def test_the_summary_says_when_there_is_nothing(self):
        self.assertIn("Ninguno.", SUMMARY.findings("Vulnerabilidades abiertas", {"issues": []}))


if __name__ == "__main__":
    unittest.main()
