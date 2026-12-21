"""Checks what the summary of the SonarQube analysis shows and how the workflow calls it."""

import contextlib
import importlib.util
import io
import os
from pathlib import Path
import unittest
from unittest import mock
import urllib.error

ROOT = Path(__file__).resolve().parents[3]
spec = importlib.util.spec_from_file_location("sonar_summary", ROOT / ".github/scripts/sonar-summary.py")
summary = importlib.util.module_from_spec(spec)
spec.loader.exec_module(summary)

GATE = {"status": "ERROR", "conditions": [
    {"metricKey": "new_coverage", "comparator": "LT", "status": "ERROR", "actualValue": "71.0",
     "errorThreshold": "80"},
    {"metricKey": "software_quality_security_rating", "comparator": "GT", "status": "OK", "actualValue": "1",
     "errorThreshold": "2"}]}


class SonarSummaryTest(unittest.TestCase):
    def test_the_scanner_works_in_the_repository_where_the_summary_reads(self):
        workflow = (ROOT / ".github/workflows/sast.yml").read_text(encoding="utf-8")

        # The folder of the image cannot be written by the user of the runner, and dies with it.
        self.assertIn("--env SCANNER_WORKDIR_PATH=/usr/src/.scannerwork ", workflow)
        self.assertIn("-f .scannerwork/report-task.txt", workflow)

    def test_each_member_analyzes_its_own_project(self):
        workflow = (ROOT / ".github/workflows/sast.yml").read_text(encoding="utf-8")
        properties = (ROOT / "sonar-project.properties").read_text(encoding="utf-8")

        self.assertIn('-Dsonar.projectKey="$SONAR_PROJECT_KEY"', workflow)
        self.assertIn("sonar.projectKey=qa2627-apellido-proyecto", properties)

    def test_shows_new_code_apart_with_each_limit(self):
        text = summary.conditions(GATE)

        self.assertIn("### Código nuevo", text)
        self.assertIn("| Cobertura (%) | 71.0 | mínimo 80 | ❌ |", text)
        self.assertIn("### Todo el código", text)
        self.assertIn("| Security Rating | A | máximo B | ✅ |", text)

    def test_fills_the_report_of_the_course(self):
        text = summary.report("1.1", "2026-12-14 10:00 UTC", GATE,
                              {"ncloc": "1200", "coverage": "65.4", "security_rating": "1.0"},
                              {"HIGH": 3})

        self.assertIn("| Fecha y versión del escaneo | 2026-12-14 10:00 UTC, versión 1.1 |", text)
        self.assertIn("| Estado del Quality Gate | ❌ Failed |", text)
        self.assertIn("| Condición(es) que fallaron | Cobertura (%) (código nuevo) |", text)
        self.assertIn("| Issues (Blocker / High / Medium / Low) | 0 / 3 / 0 / 0 |", text)
        self.assertIn("| A / ver en el servidor / ver en el servidor |", text)

    def test_lists_each_finding_with_its_file_line_and_standard(self):
        text = summary.findings("Hallazgos", {"paging": {"total": 2}, "issues": [
            {"impacts": [{"severity": "HIGH"}], "component": "clave:services/a/A.java", "line": 7,
             "rule": "java:S2077", "tags": ["cwe", "sql"], "message": "Do not build | this query."}]})

        self.assertIn("### Hallazgos: 2", text)
        self.assertIn("| High | `services/a/A.java:7` | java:S2077 (cwe) | Do not build \\| this query. |", text)
        self.assertIn("Se muestran 1", text)

    def test_still_shows_the_gate_when_the_token_cannot_read_the_rest(self):
        def get(url, path, query):
            if path == "api/qualitygates/project_status":
                return {"projectStatus": GATE}
            raise urllib.error.HTTPError(path, 403, "Forbidden", {}, None)

        environment = {"SONAR_HOST_URL": "https://sonar.example/", "SONAR_PROJECT_KEY": "qa2627-x-y"}
        with mock.patch.object(summary, "get", get), mock.patch.dict(os.environ, environment), \
                contextlib.redirect_stdout(io.StringIO()) as written:
            summary.main()

        self.assertIn("| Estado del Quality Gate | ❌ Failed |", written.getvalue())
        self.assertIn("SONAR_READ_TOKEN", written.getvalue())


if __name__ == "__main__":
    unittest.main()
