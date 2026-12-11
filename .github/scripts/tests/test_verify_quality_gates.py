"""Checks the architecture and coverage gates against reports written in a temporary tree."""

import contextlib
import importlib.util
import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch


SCRIPT = Path(__file__).resolve().parents[1] / "verify-quality-gates.py"
SPEC = importlib.util.spec_from_file_location("verify_quality_gates", SCRIPT)
assert SPEC and SPEC.loader
GATES = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(GATES)


def suite(name: str, tests: int = 3, skipped: int = 0) -> str:
    return (f'<testsuite name="{name}" tests="{tests}" skipped="{skipped}" failures="0" '
            f'errors="0"></testsuite>')


def jacoco(domain: tuple[int, int] | None, other: tuple[int, int] = (0, 100)) -> str:
    packages = ""
    if domain is not None:
        packages += ('<package name="ec/edu/mentora/x/domain/model"><counter type="LINE" '
                     f'missed="{domain[1]}" covered="{domain[0]}"/></package>')
    packages += ('<package name="ec/edu/mentora/x/infrastructure"><counter type="LINE" '
                 f'missed="{other[1]}" covered="{other[0]}"/></package>')
    return f"<report>{packages}</report>"


class QualityGatesTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)

    def service(self, name, tests_xml=None, coverage_xml=None):
        directory = self.root / "services" / name
        directory.mkdir(parents=True, exist_ok=True)
        (directory / "build.gradle.kts").touch()
        if tests_xml is not None:
            results = directory / "build" / "test-results" / "test"
            results.mkdir(parents=True, exist_ok=True)
            for file_name, content in tests_xml.items():
                (results / file_name).write_text(content, encoding="utf-8")
        if coverage_xml is not None:
            reports = directory / "build" / "reports" / "jacoco" / "test"
            reports.mkdir(parents=True, exist_ok=True)
            (reports / "jacocoTestReport.xml").write_text(coverage_xml, encoding="utf-8")

    def run_main(self, selection):
        output, errors = io.StringIO(), io.StringIO()
        with (patch.object(GATES.Path, "cwd", return_value=self.root),
              patch.dict(GATES.os.environ, {"PROYECTO": selection}),
              contextlib.redirect_stdout(output), contextlib.redirect_stderr(errors)):
            code = GATES.main()
        return code, output.getvalue(), errors.getvalue()

    def good(self, name):
        self.service(name,
                     {"TEST-ec.edu.mentora.ArquitecturaHexagonalTest.xml":
                      suite("ec.edu.mentora.ArquitecturaHexagonalTest")},
                     jacoco((90, 10)))

    def test_all_services_skips_the_example_and_passes(self):
        self.good("risk-service")
        self.good("identity-service")
        self.service("sample-service")
        code, output, _ = self.run_main("ALL-SERVICES")
        self.assertEqual(code, 0)
        self.assertIn("risk-service", output)
        self.assertNotIn("sample-service", output)
        self.assertIn("passed for 2 service(s)", output)

    def test_single_service_ignores_the_others(self):
        self.good("risk-service")
        self.service("quiz-service")  # no reports: it must not be checked
        code, output, _ = self.run_main("risk-service")
        self.assertEqual(code, 0)
        self.assertNotIn("quiz-service", output)

    def test_several_services_are_checked_and_no_other(self):
        self.good("risk-service")
        self.good("identity-service")
        self.service("quiz-service")  # no reports: it must not be checked
        code, output, _ = self.run_main("identity-service risk-service")
        self.assertEqual(code, 0)
        self.assertIn("passed for 2 service(s)", output)

    def test_missing_architecture_report_fails(self):
        self.service("risk-service", {"TEST-Other.xml": suite("Other")}, jacoco((90, 10)))
        code, _, errors = self.run_main("risk-service")
        self.assertEqual(code, 1)
        self.assertIn("architecture gate did not run", errors)

    def test_architecture_suite_with_only_skipped_tests_fails(self):
        self.service("risk-service",
                     {"TEST-ArquitecturaHexagonalTest.xml":
                      suite("ArquitecturaHexagonalTest", tests=3, skipped=3)},
                     jacoco((90, 10)))
        code, _, errors = self.run_main("risk-service")
        self.assertEqual(code, 1)
        self.assertIn("no executed tests", errors)

    def test_invalid_junit_xml_fails(self):
        self.service("risk-service", {"TEST-ArquitecturaHexagonalTest.xml": "<not-xml"},
                     jacoco((90, 10)))
        code, _, errors = self.run_main("risk-service")
        self.assertEqual(code, 1)
        self.assertIn("invalid JUnit XML", errors)

    def test_domain_coverage_below_threshold_fails(self):
        self.service("risk-service",
                     {"TEST-ArquitecturaHexagonalTest.xml": suite("ArquitecturaHexagonalTest")},
                     jacoco((79, 21)))
        code, output, errors = self.run_main("risk-service")
        self.assertEqual(code, 1)
        self.assertIn("79.00%", output)
        self.assertIn("below the required 80%", errors)

    def test_domain_coverage_exactly_at_threshold_passes(self):
        self.service("risk-service",
                     {"TEST-ArquitecturaHexagonalTest.xml": suite("ArquitecturaHexagonalTest")},
                     jacoco((80, 20)))
        self.assertEqual(self.run_main("risk-service")[0], 0)

    def test_only_domain_packages_count_for_coverage(self):
        self.service("risk-service",
                     {"TEST-ArquitecturaHexagonalTest.xml": suite("ArquitecturaHexagonalTest")},
                     jacoco((90, 10), other=(0, 1000)))
        self.assertEqual(self.run_main("risk-service")[0], 0)

    def test_no_domain_lines_is_not_applicable(self):
        self.service("risk-service",
                     {"TEST-ArquitecturaHexagonalTest.xml": suite("ArquitecturaHexagonalTest")},
                     jacoco(None))
        code, output, _ = self.run_main("risk-service")
        self.assertEqual(code, 0)
        self.assertIn("not applicable", output)

    def test_missing_coverage_report_fails(self):
        self.service("risk-service",
                     {"TEST-ArquitecturaHexagonalTest.xml": suite("ArquitecturaHexagonalTest")})
        code, _, errors = self.run_main("risk-service")
        self.assertEqual(code, 1)
        self.assertIn("JaCoCo XML report not found", errors)

    def test_every_failing_service_is_reported(self):
        self.good("identity-service")
        self.service("risk-service", {}, jacoco((10, 90)))
        self.service("quiz-service", {}, jacoco((10, 90)))
        code, _, errors = self.run_main("ALL-SERVICES")
        self.assertEqual(code, 1)
        self.assertIn("risk-service", errors)
        self.assertIn("quiz-service", errors)
        self.assertNotIn("identity-service", errors)

    def test_rejects_unknown_excluded_and_malformed_names(self):
        self.service("risk-service")
        self.service("sample-service")
        for selection in ("missing-service", "sample-service", "../risk-service", "Risk", "",
                          "risk-service missing-service"):
            with self.subTest(selection=selection):
                code, _, errors = self.run_main(selection)
                self.assertEqual(code, 1)
                self.assertIn("Cannot select", errors)


if __name__ == "__main__":
    unittest.main()
