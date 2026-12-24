"""Checks which services and images a change selects, without the real repository."""

import contextlib
import importlib.util
import io
import json
import os
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest import mock
from unittest.mock import patch


SCRIPT = Path(__file__).resolve().parents[1] / "detect-changes.py"
SPEC = importlib.util.spec_from_file_location("detect_changes", SCRIPT)
assert SPEC and SPEC.loader
DETECT = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(DETECT)


class ModuleBSelectionTest(unittest.TestCase):
    """Exercise Module B against the actual service and library declarations."""

    root = SCRIPT.parents[2]

    def test_rds_bundle_selects_only_module_b_images(self):
        expected = ["academic-service", "people-service"]
        self.assertEqual(DETECT.select_images([DETECT.MODULE_B_CA], self.root), expected)
        self.assertEqual(DETECT.select_published([DETECT.MODULE_B_CA], self.root), expected)

    def test_service_changes_select_only_the_changed_service(self):
        for service in ("people-service", "academic-service"):
            with self.subTest(service=service):
                self.assertEqual(DETECT.select_projects(
                    [f"services/{service}/src/main/Example.java"], self.root), [service])

    def test_contract_and_platform_changes_include_both_services(self):
        for path in ("libs/contracts/openapi/people-service.yaml",
                     "libs/contracts/proto/academic-service/v1/academic-service.proto",
                     "libs/contracts/avro/mp.b.persona.v1.avdl",
                     "libs/platform/src/main/Example.java"):
            with self.subTest(path=path):
                selected = DETECT.select_projects([path], self.root)
                self.assertTrue(selected == [DETECT.ALL] or
                                {"people-service", "academic-service"} <= set(selected))

    def test_module_b_terraform_changes_trigger_the_existing_check(self):
        for composition in ("77-modulo-b-security", "78-modulo-b-topics",
                            "79-modulo-b-databases", "84-modulo-b-ecs"):
            with self.subTest(composition=composition):
                path = f"infra/terraform/compositions/{composition}/main.tf"
                self.assertEqual(DETECT.select_projects([path], self.root), [])
                self.assertTrue(DETECT.other_checks([path])["terraform"])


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

    def test_shared_change_selects_all_services(self):
        for path in ("build-logic/build.gradle.kts", "config/checkstyle/checkstyle.xml",
                     "gradle/wrapper/gradle-wrapper.properties", "gradle.properties",
                     ".github/workflows/ci.yml"):
            with self.subTest(path=path):
                self.assertEqual(self.select(path), ["ALL-SERVICES"])

    def test_readme_changes_select_nothing(self):
        self.assertEqual(self.select("README.md", "libs/contracts/README.md",
                                     "services/identity-service/README.md"), [])

    def test_readme_does_not_hide_other_changes(self):
        self.assertEqual(self.select("libs/contracts/README.md",
                                     "services/other-service/src/A.java"), ["other-service"])

    def test_check_tasks_of_the_selected_services(self):
        self.assertEqual(DETECT.check_tasks(["identity-service"], "compilacion", self.root), [
            ":services:identity-service:testClasses",
            ":services:identity-service:integrationTestClasses",
        ])
        both = ["identity-service", "other-service"]
        self.assertEqual(DETECT.check_tasks(both, "formato", self.root), [
            ":services:identity-service:spotlessCheck",
            ":services:other-service:spotlessCheck",
        ])

    def test_check_tasks_of_all_services(self):
        self.assertEqual(DETECT.check_tasks(["ALL-SERVICES"], "lint", self.root),
                         ["checkstyleMain", "checkstyleTest", "checkstyleIntegrationTest"])

    def test_all_services_in_a_repository_without_services_has_no_integration_tasks(self):
        # qa has only libraries while it is promoted, and Gradle fails when no project has the task.
        shutil.rmtree(self.root / "services")
        self.assertEqual(DETECT.check_tasks(["ALL-SERVICES"], "compilacion", self.root),
                         ["testClasses"])
        self.assertEqual(DETECT.check_tasks(["ALL-SERVICES"], "lint", self.root),
                         ["checkstyleMain", "checkstyleTest"])
        self.assertEqual(DETECT.check_tasks(["ALL-SERVICES"], "completo", self.root),
                         ["check", "testClasses"])
        self.assertEqual(DETECT.plan_tests(["ALL-SERVICES"], self.root), {"ALL-SERVICES": {
            "unitarias": "test", "funcionales": "", "servicios": ""}})

    def test_full_analysis_runs_check_and_compiles_the_integration_tests(self):
        self.assertEqual(DETECT.check_tasks(["identity-service"], "completo", self.root), [
            ":services:identity-service:check",
            ":services:identity-service:testClasses",
            ":services:identity-service:integrationTestClasses",
        ])

    def test_nothing_selected_has_no_check_tasks(self):
        for check in DETECT.CHECKS:
            with self.subTest(check=check):
                self.assertEqual(DETECT.check_tasks([], check, self.root), [])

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


CATALOG = """
[versions]
java = "21"
nimbus = "1"
sdk = "2"

[libraries]
nimbus-jose-jwt = { module = "a:nimbus", version.ref = "nimbus" }
aws-sdk-bom = { module = "a:bom", version.ref = "sdk" }
errorprone-core = { module = "a:errorprone", version = "1" }
json-lib = { module = "a:json", version = "1" }
unused = { module = "a:unused", version = "1" }
"""


class AffectedSelectionTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        arch = 'testImplementation(project(":libs:arch-rules"))'
        platform = 'implementation(project(":libs:platform"))'
        testing = 'testImplementation(project(":libs:testing"))'
        self.write("libs/platform/build.gradle.kts", "implementation(libs.json.lib)")
        self.write("libs/testing/build.gradle.kts", 'api(project(":libs:platform"))')
        self.write("libs/arch-rules/build.gradle.kts",
                   'testImplementation(project(":libs:platform"))')
        self.write("libs/contracts/build.gradle.kts", "")
        self.write("services/identity-service/build.gradle.kts", f"    {platform}\n    {arch}")
        self.write("services/risk-service/build.gradle.kts",
                   f"    {platform}\n    {arch}\n    {testing}")
        self.write("services/api-authorizer/build.gradle.kts",
                   f"    implementation(libs.nimbus.jose.jwt)\n"
                   f"    implementation(platform(libs.aws.sdk.bom))\n    {arch}")
        self.write("build-logic/src/main/kotlin/mentora.calidad.gradle.kts",
                   'errorprone(libs.findLibrary("errorprone-core").get())\n'
                   'libs.findVersion("java")')
        self.write("gradle/libs.versions.toml", CATALOG)

    def write(self, path, content):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(content, encoding="utf-8")

    def select(self, *paths, previous=None):
        return DETECT.select_projects(list(paths), self.root, previous)

    def catalog(self, old, new):
        """Selection for a catalog whose current text differs from the previous one in `old`."""
        previous = CATALOG.replace(new, old) if new else CATALOG + old
        self.assertNotEqual(previous, CATALOG)
        return self.select("gradle/libs.versions.toml", previous=previous)

    def test_openapi_contract_selects_its_service_and_the_contracts(self):
        self.assertEqual(self.select("libs/contracts/openapi/identity-service.yaml"),
                         ["identity-service", "libs:contracts"])
        self.assertEqual(self.select("libs/contracts/openapi/unknown-service.yaml"),
                         ["libs:contracts"])

    def test_identity_contracts_select_identity_service(self):
        # Tests of identity-service read some of these files.
        self.assertEqual(self.select("libs/contracts/identity/roles-v1.md"),
                         ["identity-service", "libs:contracts"])
        self.assertEqual(self.select("libs/contracts/events/module-c-topics.json"),
                         ["libs:contracts"])

    def test_library_selects_itself_and_its_dependents(self):
        self.assertEqual(self.select("libs/platform/src/main/java/A.java"),
                         ["identity-service", "libs:arch-rules", "libs:platform",
                          "libs:testing", "risk-service"])
        self.assertEqual(self.select("libs/testing/src/main/java/A.java"),
                         ["libs:testing", "risk-service"])
        self.assertEqual(self.select("libs/arch-rules/src/main/java/A.java"),
                         ["api-authorizer", "identity-service", "libs:arch-rules",
                          "risk-service"])

    def test_file_outside_a_library_selects_all(self):
        for path in ("libs/notes.txt", "libs/removed/src/A.java"):
            with self.subTest(path=path):
                self.assertEqual(self.select(path), ["ALL-SERVICES"])

    def test_dependency_that_cannot_be_read_selects_all(self):
        self.write("services/risk-service/build.gradle.kts", 'val shared = ":libs:platform"')
        self.assertEqual(self.select("libs/platform/src/main/java/A.java"), ["ALL-SERVICES"])

    def test_commented_dependency_is_ignored(self):
        self.write("services/api-authorizer/build.gradle.kts", '// not on ":libs:platform"')
        self.assertNotIn("api-authorizer", self.select("libs/platform/src/main/java/A.java"))

    def test_dependency_added_by_a_convention_selects_all(self):
        self.write("build-logic/src/main/kotlin/mentora.servicio.gradle.kts",
                   'implementation(project(":libs:platform"))')
        self.assertEqual(self.select("libs/platform/src/main/java/A.java"), ["ALL-SERVICES"])

    def test_catalog_library_selects_its_users(self):
        self.assertEqual(self.catalog('"a:nimbus-old"', '"a:nimbus"'), ["api-authorizer"])
        self.assertEqual(self.catalog('nimbus = "0"', 'nimbus = "1"'), ["api-authorizer"])

    def test_catalog_library_of_a_library_reaches_its_dependents(self):
        self.assertIn("risk-service", self.catalog('"a:json-old"', '"a:json"'))

    def test_catalog_lookup_by_name_counts_as_use(self):
        self.write("services/risk-service/build.gradle.kts", 'libs.findLibrary("unused").get()')
        self.assertEqual(self.catalog('"a:unused-old"', '"a:unused"'), ["risk-service"])

    def test_catalog_entry_with_a_shorter_name_is_not_confused(self):
        added = 'aws-sdk = { module = "a:sdk", version = "1" }'
        previous = CATALOG
        self.write("gradle/libs.versions.toml", CATALOG + added)
        self.assertEqual(self.select("gradle/libs.versions.toml", previous=previous),
                         ["ALL-SERVICES"])

    def test_catalog_changes_that_reach_everything_select_all(self):
        for old, new in (('"a:errorprone-old"', '"a:errorprone"'),
                         ('java = "17"', 'java = "21"'),
                         ('"a:unused-old"', '"a:unused"'),
                         ('\n[plugins]\nx = { id = "x", version = "1" }\n', None)):
            with self.subTest(old=old):
                self.assertEqual(self.catalog(old, new), ["ALL-SERVICES"])
        self.assertEqual(self.select("gradle/libs.versions.toml"), ["ALL-SERVICES"])

    def test_catalog_comment_selects_nothing(self):
        previous = "# before\n" + CATALOG
        self.assertEqual(self.select("gradle/libs.versions.toml", previous=previous), [])

    def test_local_folder_selects_the_services_that_read_it(self):
        self.write("services/identity-service/src/integrationTest/java/A.java",
                   'Path.of("../../infra/local/keycloak/realm.json")')
        self.assertEqual(self.select("infra/local/keycloak/realm.json"), ["identity-service"])
        self.assertEqual(self.select("infra/local/keycloak-check/run.sh"), [])
        self.assertEqual(self.select("infra/local/compose.yml"), [])

    def test_library_tasks_leave_out_integration_tests(self):
        self.assertEqual(DETECT.check_tasks(["libs:platform"], "compilacion", self.root),
                         [":libs:platform:testClasses"])

    def test_changed_services_are_tested_in_a_job_each(self):
        plan = DETECT.plan_tests(["identity-service", "risk-service"], self.root)
        self.assertEqual(list(plan), ["identity-service", "risk-service"])
        self.assertEqual(plan["risk-service"], {
            "unitarias": ":services:risk-service:test",
            "funcionales": ":services:risk-service:integrationTest",
            "servicios": "risk-service",
        })

    def test_change_that_reaches_a_library_is_tested_in_one_job(self):
        self.assertEqual(DETECT.plan_tests(["identity-service", "libs:contracts"], self.root), {"AFECTADOS": {
            "unitarias": ":services:identity-service:test :libs:contracts:test",
            "funcionales": ":services:identity-service:integrationTest",
            "servicios": "identity-service",
        }})
        only_library = DETECT.plan_tests(["libs:contracts"], self.root)["AFECTADOS"]
        self.assertEqual((only_library["funcionales"], only_library["servicios"]), ("", ""))

    def test_full_and_empty_test_plans(self):
        self.assertEqual(DETECT.plan_tests([], self.root), {})
        everything = DETECT.plan_tests(["ALL-SERVICES"], self.root)["ALL-SERVICES"]
        self.assertEqual(everything["unitarias"], "test")
        self.assertEqual(everything["funcionales"], "integrationTest")

    def test_pull_request_compares_the_catalog_with_the_base(self):
        previous = CATALOG.replace('"a:nimbus"', '"a:nimbus-old"')
        answers = {"diff": b"gradle/libs.versions.toml\0", "show": previous.encode()}
        env = {"EVENTO": "pull_request", "BASE": "abc123", "RAMA": "dev"}
        output = io.StringIO()
        with patch.dict(os.environ, env, clear=True):
            with patch.object(DETECT.subprocess, "check_output",
                              side_effect=lambda command: answers[command[1]]):
                with contextlib.redirect_stdout(output):
                    DETECT.ci(self.root)
        fields = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual(json.loads(fields["proyectos"]), ["api-authorizer"])
        self.assertEqual(json.loads(fields["seleccion"]), ["api-authorizer"])
        self.assertIn("api-authorizer", json.loads(fields["pruebas"]))
        self.assertEqual(fields["formato"], ":services:api-authorizer:spotlessCheck")

    def test_explains_the_file_that_makes_ci_check_everything(self):
        rows = DETECT.explain(
            ["services/risk-service/src/A.java", "config/checkstyle/checkstyle.xml"], self.root)
        self.assertEqual(rows[0][0], "config/checkstyle/checkstyle.xml")
        self.assertTrue(rows[0][1].startswith("revisa todo"))
        self.assertIn("reglas", rows[0][1])
        self.assertEqual(rows[1], ("services/risk-service/src/A.java", "revisa risk-service"))

    def test_explains_what_selects_nothing(self):
        effects = dict(DETECT.explain(
            ["services/risk-service/README.md", "infra/local/compose.yml"], self.root))
        self.assertTrue(effects["services/risk-service/README.md"].startswith("se ignora"))
        self.assertTrue(effects["infra/local/compose.yml"].startswith("no revisa nada"))

    def test_explains_the_checks_that_are_not_about_gradle(self):
        effects = dict(DETECT.explain(
            ["infra/terraform/modules/alb/main.tf", ".github/scripts/check-terraform.sh",
             ".github/redocly.yaml"], self.root))
        self.assertEqual(effects["infra/terraform/modules/alb/main.tf"], "revisa Terraform")
        self.assertEqual(effects[".github/scripts/check-terraform.sh"], "revisa Terraform")
        self.assertEqual(effects[".github/redocly.yaml"], "revisa los contratos OpenAPI")

    def test_terraform_and_openapi_run_only_when_their_files_change(self):
        none = {"terraform": False, "openapi": False}
        self.assertEqual(DETECT.other_checks(["services/risk-service/src/A.java"]), none)
        self.assertEqual(DETECT.other_checks([]), none)
        self.assertEqual(DETECT.other_checks(["infra/terraform/modules/alb/main.tf"]),
                         {"terraform": True, "openapi": False})
        self.assertEqual(DETECT.other_checks(["libs/contracts/openapi/identity-service.yaml"]),
                         {"terraform": False, "openapi": True})
        self.assertEqual(DETECT.other_checks([".github/workflows/ci.yml"]),
                         {"terraform": True, "openapi": True})

    def test_without_something_to_compare_every_check_runs(self):
        self.assertEqual(DETECT.other_checks(None), {"terraform": True, "openapi": True})

    def test_explains_a_library_with_its_dependents(self):
        effects = dict(DETECT.explain(["libs/testing/src/main/java/A.java"], self.root))
        self.assertEqual(effects["libs/testing/src/main/java/A.java"],
                         "revisa libs:testing, risk-service")

    def test_explains_why_a_library_change_makes_ci_check_everything(self):
        effects = dict(DETECT.explain(["libs/notes.txt"], self.root))
        self.assertIn("fuera de una librería", effects["libs/notes.txt"])
        self.write("services/risk-service/build.gradle.kts", 'val shared = ":libs:platform"')
        effects = dict(DETECT.explain(["libs/platform/src/main/java/A.java"], self.root))
        self.assertIn("dependencia de librería", effects["libs/platform/src/main/java/A.java"])

    def test_explains_a_catalog_that_cannot_be_followed(self):
        effects = dict(DETECT.explain(["gradle/libs.versions.toml"], self.root))
        self.assertIn("catálogo de versiones", effects["gradle/libs.versions.toml"])

    def test_files_of_one_local_folder_share_a_read_of_the_services(self):
        paths = ["infra/local/keycloak/a.json", "infra/local/keycloak/b.json"]
        with patch.object(DETECT, "local_readers", return_value={"identity-service"}) as readers:
            rows = DETECT.explain(paths, self.root)
        readers.assert_called_once()
        self.assertEqual([effect for _, effect in rows], ["revisa identity-service"] * 2)

    def test_summary_names_the_only_file_that_makes_ci_check_everything(self):
        rows = DETECT.explain(
            ["services/risk-service/src/A.java", "config/checkstyle/checkstyle.xml"], self.root)
        text = DETECT.summary(["ALL-SERVICES"], rows, self.root, ["identity-service"])
        self.assertIn("Lo forzó un solo archivo: `config/checkstyle/checkstyle.xml`.", text)
        self.assertIn("Proyectos revisados (7):", text)
        self.assertIn("`libs:platform`", text)
        self.assertIn("Imágenes a comprobar: `identity-service`.", text)
        table = text.split("| --- | --- |\n")[1]
        self.assertTrue(table.startswith("| `config/checkstyle/checkstyle.xml` |"))

    def test_summary_counts_several_files_that_make_ci_check_everything(self):
        rows = DETECT.explain(["config/a.xml", "gradle.properties"], self.root)
        text = DETECT.summary(["ALL-SERVICES"], rows, self.root, [])
        self.assertIn("Lo forzaron 2 archivos, entre ellos `config/a.xml`, `gradle.properties`.", text)
        self.assertIn("Imágenes a comprobar: ninguna.", text)

    def test_summary_of_one_service_shows_the_files_that_selected_it(self):
        rows = DETECT.explain(
            ["services/risk-service/src/A.java", "services/risk-service/src/B.java"], self.root)
        text = DETECT.summary(["risk-service"], rows, self.root, [])
        self.assertIn("Se revisa solo lo que el cambio puede afectar.", text)
        self.assertIn("Proyectos revisados (1): `risk-service`.", text)
        self.assertIn("| `services/risk-service/src/B.java` | revisa risk-service |", text)

    def test_summary_of_a_readme_says_there_is_nothing_to_check(self):
        rows = DETECT.explain(["services/risk-service/README.md"], self.root)
        text = DETECT.summary([], rows, self.root, [])
        self.assertIn("Nada que revisar", text)
        self.assertNotIn("Proyectos revisados", text)
        self.assertIn("se ignora", text)

    def test_summary_cuts_a_long_table_and_counts_the_rest(self):
        paths = [f"services/risk-service/src/A{number:02d}.java" for number in range(25)]
        text = DETECT.summary(["risk-service"], DETECT.explain(paths, self.root), self.root, [])
        self.assertEqual(text.count("| revisa risk-service |"), DETECT.SUMMARY_ROWS)
        self.assertIn("Y 5 archivos más.", text)
        self.assertIn(f"<summary>Archivos cambiados ({len(paths)})</summary>", text)
        self.assertTrue(text.endswith("</details>"))

    def test_summary_of_a_manual_run_gives_the_reason(self):
        text = DETECT.summary(["ALL-SERVICES"], [], self.root, [], "**Se revisa todo.** Manual.")
        self.assertIn("**Se revisa todo.** Manual.", text)
        self.assertNotIn("Lo forzó", text)
        self.assertNotIn("| Archivo | Efecto |", text)

    def test_pull_request_writes_the_summary_and_keeps_the_outputs(self):
        answers = {"diff": b"config/checkstyle/checkstyle.xml\0", "show": b""}
        file = self.root / "summary.md"
        env = {"EVENTO": "pull_request", "BASE": "abc123", "RAMA": "dev",
               "GITHUB_STEP_SUMMARY": str(file)}
        output = io.StringIO()
        with patch.dict(os.environ, env, clear=True):
            with patch.object(DETECT.subprocess, "check_output",
                              side_effect=lambda command: answers[command[1]]):
                with contextlib.redirect_stdout(output):
                    DETECT.ci(self.root)
        keys = [line.split("=", 1)[0] for line in output.getvalue().splitlines()]
        self.assertEqual(keys, ["proyectos", "seleccion", "pruebas", "formato", "compilacion",
                                "lint", "completo", "imagenes", "terraform", "openapi"])
        values = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual((values["terraform"], values["openapi"]), ("false", "false"))
        written = file.read_text(encoding="utf-8")
        self.assertIn("Lo forzó un solo archivo: `config/checkstyle/checkstyle.xml`.", written)
        self.assertIn("Otras comprobaciones: ninguna.", written)

    def test_a_change_in_terraform_selects_no_project_but_runs_its_check(self):
        answers = {"diff": b"infra/terraform/modules/alb/main.tf\0", "show": b""}
        env = {"EVENTO": "pull_request", "BASE": "abc123", "RAMA": "dev"}
        output = io.StringIO()
        with patch.dict(os.environ, env, clear=True):
            with patch.object(DETECT.subprocess, "check_output",
                              side_effect=lambda command: answers[command[1]]):
                with contextlib.redirect_stdout(output):
                    DETECT.ci(self.root)
        values = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual(values["proyectos"], "[]")
        self.assertEqual((values["terraform"], values["openapi"]), ("true", "false"))

    def test_a_manual_run_of_one_service_runs_no_other_check(self):
        output = io.StringIO()
        with patch.dict(os.environ, {"SERVICIO": "identity-service"}, clear=True):
            with contextlib.redirect_stdout(output):
                DETECT.ci(self.root)
        values = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual((values["terraform"], values["openapi"]), ("false", "false"))

    def test_a_summary_that_cannot_be_written_does_not_stop_the_ci(self):
        errors = io.StringIO()
        with patch.dict(os.environ, {"GITHUB_STEP_SUMMARY": str(self.root)}, clear=True):
            with contextlib.redirect_stderr(errors):
                DETECT.write_summary("text")
        self.assertIn("Cannot write the summary of the step", errors.getvalue())


class ImageSelectionTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        for name, dockerfile in (("identity-service", True), ("other-service", False)):
            directory = self.root / "services" / name
            directory.mkdir(parents=True)
            (directory / "build.gradle.kts").touch()
            if dockerfile:
                (directory / "Dockerfile").touch()

    def test_selects_changed_services(self):
        self.assertEqual(DETECT.select_published(["services/identity-service/src/A.java"], self.root),
                         ["identity-service"])
        self.assertEqual(DETECT.select_published(["README.md"], self.root), [])

    def test_platform_requires_all_images_and_manual_qa_b(self):
        eureka = self.root / "services" / "eureka-server"
        eureka.mkdir(parents=True)
        (eureka / "build.gradle.kts").touch()
        (eureka / "Dockerfile").touch()
        keycloak = self.root / "infra" / "keycloak"
        keycloak.mkdir(parents=True)
        (keycloak / "Dockerfile").touch()
        env = {"SERVICIO": "PLATFORM", "EVENTO": "workflow_dispatch",
               "GITHUB_REF": "refs/heads/qa", "LAB": "B"}
        output = io.StringIO()
        with patch.dict(os.environ, env, clear=True), contextlib.redirect_stdout(output):
            DETECT.images(self.root)
        fields = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual(json.loads(fields["servicios"]), list(DETECT.PLATFORM_IMAGES))
        self.assertEqual(json.loads(fields["sin_dockerfile"]), [])
        for key, value in (("LAB", "A"), ("LAB", "TODOS"), ("GITHUB_REF", "refs/heads/main"),
                           ("EVENTO", "push"), ("EVENTO", "workflow_call")):
            with self.subTest(key=key, value=value), patch.dict(os.environ, env | {key: value}, clear=True):
                with self.assertRaises(ValueError):
                    DETECT.images(self.root)
        (eureka / "Dockerfile").unlink()
        with patch.dict(os.environ, env, clear=True), self.assertRaises(ValueError):
            DETECT.images(self.root)

    def test_shared_change_selects_all_services(self):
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

    def test_explicit_unknown_service_is_rejected(self):
        for selection in ("../identity-service", "unknown-service"):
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

    def test_push_shared_change_reports_every_service_without_a_dockerfile(self):
        output = io.StringIO()
        env = {"EVENTO": "push", "BASE": "abc123", "SERVICIO": ""}
        with patch.dict(os.environ, env, clear=True):
            with patch.object(DETECT.subprocess, "check_output", return_value=b"libs/platform/a\0"):
                with contextlib.redirect_stdout(output):
                    DETECT.images(self.root)
        fields = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual(json.loads(fields["sin_dockerfile"]), ["other-service"])

    def test_push_unrelated_change_builds_what_is_deployed(self):
        output = io.StringIO()
        env = {"EVENTO": "push", "BASE": "abc123", "SERVICIO": ""}
        with patch.dict(os.environ, env, clear=True):
            with patch.object(DETECT.subprocess, "check_output", return_value=b"README.md\0"):
                with contextlib.redirect_stdout(output):
                    DETECT.images(self.root)
        fields = dict(line.split("=", 1) for line in output.getvalue().splitlines())
        self.assertEqual(json.loads(fields["servicios"]), ["identity-service"])

    def test_invalid_project_directory_fails_selection(self):
        directory = self.root / "services" / "Bad service"
        directory.mkdir()
        (directory / "build.gradle.kts").touch()
        with self.assertRaises(ValueError):
            DETECT.candidates(self.root)

    def test_changing_a_test_publishes_no_image(self):
        self.assertEqual(DETECT.select_published(
            [".github/scripts/tests/test_detect_changes.py"], self.root), [])


class ImagesOfADeploymentTest(unittest.TestCase):
    def selection(self, env, changed=()):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            for name in ("identity-service", "other-service"):
                (root / "services" / name).mkdir(parents=True)
                (root / "services" / name / "build.gradle.kts").touch()
            (root / "services" / "identity-service" / "Dockerfile").touch()
            (root / "infra" / "keycloak").mkdir(parents=True)
            (root / "infra" / "keycloak" / "Dockerfile").touch()
            printed = io.StringIO()
            with mock.patch.dict(os.environ, env, clear=True),                     mock.patch.object(DETECT, "changed_paths", return_value=list(changed)),                     contextlib.redirect_stdout(printed):
                DETECT.images(root)
        return {key: json.loads(value) for key, _, value in
                (line.partition("=") for line in printed.getvalue().splitlines())}

    def test_a_push_builds_every_image(self):
        found = self.selection({"EVENTO": "push", "BASE": "abc"}, ["infra/terraform/main.tf"])
        self.assertEqual(["identity-service", "keycloak"], found["servicios"])

    def test_keycloak_can_be_asked_alone(self):
        found = self.selection({"SERVICIO": "keycloak"})
        self.assertEqual((["keycloak"], []), (found["servicios"], found["sin_dockerfile"]))


class ReuseImagesTest(unittest.TestCase):
    CANDIDATES = ["identity-service", "eureka-server", "keycloak"]

    def selection(self, reports, env=None):
        """`reports`: laboratory -> images it lacks; None writes no report (it did not answer)."""
        with tempfile.TemporaryDirectory() as temp:
            for lab, missing in (reports or {}).items():
                (Path(temp) / f"missing.{lab}.json").write_text(json.dumps(missing))
            variables = {"CANDIDATES": json.dumps(self.CANDIDATES), "EXISTING_FOLDER": temp,
                         **(env or {})}
            printed = io.StringIO()
            with mock.patch.dict(os.environ, variables, clear=True), \
                    contextlib.redirect_stdout(printed):
                DETECT.reuse(Path(temp))
        return json.loads(printed.getvalue().partition("=")[2])

    def test_it_builds_what_any_laboratory_lacks(self):
        self.assertEqual(["identity-service", "keycloak"],
                         self.selection({"A": ["keycloak"], "B": ["identity-service"]}))

    def test_it_builds_in_the_order_of_the_candidates(self):
        self.assertEqual(["identity-service", "eureka-server"],
                         self.selection({"A": ["eureka-server", "identity-service"]}))

    def test_it_builds_nothing_when_every_laboratory_has_everything(self):
        self.assertEqual([], self.selection({"A": [], "B": []}))

    def test_a_laboratory_that_did_not_answer_does_not_count(self):
        self.assertEqual([], self.selection({"A": []}))

    def test_without_any_answer_everything_is_built(self):
        self.assertEqual(self.CANDIDATES, self.selection({}))

    def test_a_service_asked_by_hand_is_built_even_if_the_laboratories_have_it(self):
        self.assertEqual(self.CANDIDATES, self.selection({"A": []}, {"SERVICIO": "ALL-SERVICES"}))

    def test_a_service_that_is_not_a_candidate_is_never_added(self):
        self.assertEqual(["keycloak"], self.selection({"A": ["keycloak", "ghost-service"]}))


if __name__ == "__main__":
    unittest.main()
