"""Checks which services and images a change selects, without the real repository."""

import contextlib
import importlib.util
import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch


SCRIPT = Path(__file__).resolve().parents[1] / "detect-changes.py"
SPEC = importlib.util.spec_from_file_location("detect_changes", SCRIPT)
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
        return DETECT.select_projects(list(paths), self.root)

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

    def test_check_tasks_of_the_selected_services(self):
        self.assertEqual(DETECT.check_tasks(["identity-service"], "compilacion"), [
            ":services:identity-service:testClasses",
            ":services:identity-service:integrationTestClasses",
        ])
        self.assertEqual(DETECT.check_tasks(["identity-service", "other-service"], "formato"), [
            ":services:identity-service:spotlessCheck",
            ":services:other-service:spotlessCheck",
        ])

    def test_check_tasks_of_all_services(self):
        self.assertEqual(DETECT.check_tasks(["ALL-SERVICES"], "lint"),
                         ["checkstyleMain", "checkstyleTest", "checkstyleIntegrationTest"])

    def test_full_analysis_runs_check_and_compiles_the_integration_tests(self):
        self.assertEqual(DETECT.check_tasks(["identity-service"], "completo"), [
            ":services:identity-service:check",
            ":services:identity-service:testClasses",
            ":services:identity-service:integrationTestClasses",
        ])

    def test_nothing_selected_has_no_check_tasks(self):
        for check in DETECT.CHECKS:
            with self.subTest(check=check):
                self.assertEqual(DETECT.check_tasks([], check), [])

    def images(self, *paths):
        (self.root / "services" / "identity-service" / "Dockerfile").touch()
        return DETECT.select_images(list(paths), self.root)

    def test_image_files_select_that_image(self):
        for name in ("Dockerfile", "Dockerfile.dockerignore", "build.gradle.kts"):
            with self.subTest(name=name):
                self.assertEqual(self.images(f"services/identity-service/{name}"),
                                 ["identity-service"])

    def test_shared_build_files_select_every_image(self):
        for path in ("gradle/libs.versions.toml", "build-logic/build.gradle.kts",
                     "libs/platform/build.gradle.kts", "compose.yml",
                     ".github/scripts/smoke-test-image.py"):
            with self.subTest(path=path):
                self.assertEqual(self.images(path), ["identity-service"])

    def test_sources_and_documents_select_no_image(self):
        self.assertEqual(self.images("services/identity-service/src/A.java",
                                     "libs/platform/A.java", "gradle/README.md",
                                     "services/other-service/build.gradle.kts"), [])

    def branch_images(self, branch, *paths):
        (self.root / "services" / "identity-service" / "Dockerfile").touch()
        return DETECT.pull_request_images(list(paths), self.root, branch)

    def test_a_source_change_builds_the_image_only_towards_qa(self):
        for path in ("services/identity-service/src/A.java", "libs/platform/A.java"):
            with self.subTest(path=path):
                self.assertEqual(self.branch_images("qa", path), ["identity-service"])
                self.assertEqual(self.branch_images("dev", path), [])

    def test_qa_selects_no_image_without_a_dockerfile_or_for_documents(self):
        self.assertEqual(self.branch_images("qa", "services/other-service/src/A.java",
                                            "services/identity-service/README.md"), [])

    def test_build_changes_are_checked_towards_dev_and_qa_but_not_main(self):
        self.assertEqual(self.branch_images("dev", "compose.yml"), ["identity-service"])
        self.assertEqual(self.branch_images("qa", "compose.yml"), ["identity-service"])
        self.assertEqual(self.branch_images("main", "compose.yml"), [])


class ImageSelectionTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        for name, dockerfile in (("identity-service", True), ("other-service", False),
                                 ("sample-service", True)):
            directory = self.root / "services" / name
            directory.mkdir(parents=True)
            (directory / "build.gradle.kts").touch()
            if dockerfile:
                (directory / "Dockerfile").touch()

    def test_selects_changed_services_and_excludes_example(self):
        self.assertEqual(DETECT.select_published(["services/identity-service/src/A.java"], self.root),
                         ["identity-service"])
        self.assertEqual(DETECT.select_published(["services/sample-service/Dockerfile"], self.root), [])
        self.assertEqual(DETECT.select_published(["README.md"], self.root), [])

    def test_shared_change_selects_all_non_example_services(self):
        for path in ("libs/platform/a", "gradle/libs.versions.toml", ".dockerignore"):
            with self.subTest(path=path):
                self.assertEqual(DETECT.select_published([path], self.root), ["identity-service", "other-service"])

    def test_readme_changes_select_nothing(self):
        self.assertEqual(DETECT.select_published(["libs/contracts/README.md",
                                        "services/identity-service/README.md"], self.root), [])
        self.assertEqual(DETECT.select_published(["libs/contracts/identity/roles-v1.md"], self.root),
                         ["identity-service", "other-service"])

    def test_missing_dockerfile_is_reported_for_all_and_specific_service(self):
        for selection in ("ALL-SERVICES", "other-service"):
            with self.subTest(selection=selection):
                output = io.StringIO()
                with patch.dict(os.environ, {"SERVICIO": selection}, clear=True):
                    with contextlib.redirect_stdout(output):
                        DETECT.images(self.root)
                fields = dict(line.split("=", 1) for line in output.getvalue().splitlines())
                self.assertEqual(json.loads(fields["sin_dockerfile"]), ["other-service"])
                expected = ["ALL-SERVICES"] if selection == "ALL-SERVICES" else [selection]
                self.assertEqual(json.loads(fields["pruebas"]), expected)

    def test_explicit_sample_or_unknown_service_is_rejected(self):
        for selection in ("sample-service", "../identity-service", "unknown-service"):
            with self.subTest(selection=selection):
                with patch.dict(os.environ, {"SERVICIO": selection}, clear=True):
                    with self.assertRaises(ValueError):
                        DETECT.images(self.root)

    def test_push_selects_changed_service_from_git_diff(self):
        output = io.StringIO()
        env = {"EVENTO": "push", "BASE": "abc123", "SERVICIO": ""}
        with patch.dict(os.environ, env, clear=True):
            with patch.object(DETECT.subprocess, "check_output",
                              return_value=b"services/identity-service/src/A.java\0"):
                with contextlib.redirect_stdout(output):
                    DETECT.images(self.root)
        fields = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual(json.loads(fields["servicios"]), ["identity-service"])
        self.assertEqual(json.loads(fields["sin_dockerfile"]), [])
        self.assertEqual(json.loads(fields["pruebas"]), ["identity-service"])

    def test_push_shared_change_runs_full_ci(self):
        output = io.StringIO()
        env = {"EVENTO": "push", "BASE": "abc123", "SERVICIO": ""}
        with patch.dict(os.environ, env, clear=True):
            with patch.object(DETECT.subprocess, "check_output", return_value=b"libs/platform/a\0"):
                with contextlib.redirect_stdout(output):
                    DETECT.images(self.root)
        fields = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual(json.loads(fields["pruebas"]), ["ALL-SERVICES"])

    def test_push_unrelated_change_has_no_targets(self):
        output = io.StringIO()
        env = {"EVENTO": "push", "BASE": "abc123", "SERVICIO": ""}
        with patch.dict(os.environ, env, clear=True):
            with patch.object(DETECT.subprocess, "check_output", return_value=b"README.md\0"):
                with contextlib.redirect_stdout(output):
                    DETECT.images(self.root)
        fields = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual(json.loads(fields["pruebas"]), [])
        self.assertEqual(json.loads(fields["servicios"]), [])

    def test_invalid_project_directory_fails_selection(self):
        directory = self.root / "services" / "Bad service"
        directory.mkdir()
        (directory / "build.gradle.kts").touch()
        with self.assertRaises(ValueError):
            DETECT.candidates(self.root)

    def test_changing_a_test_publishes_no_image(self):
        self.assertEqual(DETECT.select_published(
            [".github/scripts/tests/test_detect_changes.py"], self.root), [])


if __name__ == "__main__":
    unittest.main()
