"""Checks the summary of the JUnit reports against reports written in a temporary tree."""

import importlib.util
from pathlib import Path
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "summarize-tests.py"
SPEC = importlib.util.spec_from_file_location("summarize_tests", SCRIPT)
assert SPEC and SPEC.loader
SUMMARY = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SUMMARY)


def suite(tests: int, failures: int = 0, errors: int = 0, skipped: int = 0, time: float = 1.5) -> str:
    return (f'<testsuite name="x" tests="{tests}" failures="{failures}" errors="{errors}" '
            f'skipped="{skipped}" time="{time}"></testsuite>')


class SummarizeTestsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)

    def report(self, artifact: str, name: str, xml: str) -> None:
        folder = self.root / artifact / "services" / "x" / "build" / "test-results" / "test"
        folder.mkdir(parents=True, exist_ok=True)
        (folder / f"TEST-{name}.xml").write_text(xml, encoding="utf-8")

    def test_adds_up_the_suites_of_a_project(self):
        self.report("resultados-unitarias-identity-service", "A", suite(10, failures=1, skipped=2))
        self.report("resultados-unitarias-identity-service", "B", suite(5, errors=1, time=2.0))

        table = SUMMARY.summarize(self.root)

        self.assertIn("| Unitarias | identity-service | 15 | 11 | 2 | 2 | 3.5 s |", table)

    def test_tells_unit_and_functional_tests_apart_and_orders_them(self):
        self.report("resultados-funcionales-identity-service", "A", suite(4))
        self.report("resultados-unitarias-identity-service", "A", suite(20))
        self.report("resultados-unitarias-AFECTADOS", "A", suite(7))

        rows = [line for line in SUMMARY.summarize(self.root).splitlines() if line.startswith("| ")][2:]

        self.assertEqual(
            [row.split("|")[1].strip() + "/" + row.split("|")[2].strip() for row in rows],
            ["Unitarias/AFECTADOS", "Unitarias/identity-service",
             "Funcionales e integración/identity-service"],
        )

    def test_ignores_folders_that_are_not_test_results(self):
        self.report("reportes-unitarias-identity-service", "A", suite(3))
        self.report("resultados-carga-identity-service", "A", suite(3))
        self.report("resultados-unitarias-", "A", suite(3))

        self.assertIn("No quedó ningún reporte de pruebas", SUMMARY.summarize(self.root))

    def test_says_so_when_there_is_nothing_to_read(self):
        self.assertIn("No quedó ningún reporte de pruebas", SUMMARY.summarize(self.root))
        self.assertIn("No quedó ningún reporte de pruebas", SUMMARY.summarize(self.root / "missing"))

    def test_counts_a_report_it_cannot_read_without_failing(self):
        self.report("resultados-unitarias-identity-service", "A", suite(2))
        self.report("resultados-unitarias-identity-service", "B", "<testsuite")

        table = SUMMARY.summarize(self.root)

        self.assertIn("| Unitarias | identity-service (reportes ilegibles: 1) | 2 | 2 | 0 | 0 | 1.5 s |", table)

    def test_a_project_name_with_hyphens_stays_whole(self):
        self.assertEqual(
            SUMMARY.split_name("resultados-funcionales-api-authorizer"),
            ("funcionales", "api-authorizer"),
        )


if __name__ == "__main__":
    unittest.main()
