"""Checks which services a pull request selects for testing."""

import importlib.util
from pathlib import Path
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "detect-ci-changes.py"
SPEC = importlib.util.spec_from_file_location("detect_ci_changes", SCRIPT)
assert SPEC and SPEC.loader
DETECT = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(DETECT)


class CiSelectionTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        for name in ("identity-service", "other-service"):
            directory = self.root / "services" / name
            directory.mkdir(parents=True)
            (directory / "build.gradle.kts").touch()

    def select(self, *paths):
        return DETECT.select(list(paths), self.root)

    def test_selects_the_changed_service(self):
        self.assertEqual(self.select("services/identity-service/src/A.java"),
                         ["identity-service"])
        self.assertEqual(self.select("services/sample-service/src/A.java"), [])

    def test_shared_change_selects_all_services(self):
        for path in ("libs/platform/A.java", "gradle/libs.versions.toml", "gradle.properties"):
            with self.subTest(path=path):
                self.assertEqual(self.select(path), ["ALL-SERVICES"])

    def test_readme_changes_select_nothing(self):
        self.assertEqual(self.select("README.md", "libs/contracts/README.md",
                                     "services/identity-service/README.md"), [])

    def test_readme_does_not_hide_other_changes(self):
        self.assertEqual(self.select("libs/contracts/README.md",
                                     "services/other-service/src/A.java"), ["other-service"])

    def test_markdown_contracts_still_select_all_services(self):
        # Tests of identity-service read these files.
        self.assertEqual(self.select("libs/contracts/identity/roles-v1.md"), ["ALL-SERVICES"])

    def test_compile_tasks_of_the_selected_services(self):
        self.assertEqual(DETECT.compile_tasks(["identity-service"]), [
            ":services:identity-service:testClasses",
            ":services:identity-service:integrationTestClasses",
            ":services:identity-service:spotlessCheck",
        ])
        self.assertEqual(len(DETECT.compile_tasks(["identity-service", "other-service"])), 6)

    def test_compile_tasks_of_all_services(self):
        self.assertEqual(DETECT.compile_tasks(["ALL-SERVICES"]),
                         ["testClasses", "integrationTestClasses", "spotlessCheck"])

    def test_nothing_selected_has_no_compile_tasks(self):
        self.assertEqual(DETECT.compile_tasks([]), [])


if __name__ == "__main__":
    unittest.main()
