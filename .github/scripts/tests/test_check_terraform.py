"""Checks the flow of check-terraform.sh with a fake terraform, so no provider is downloaded."""

import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "check-terraform.sh"
# Logs every call. It fails the calls that contain FAIL_ON, to play a broken folder.
FAKE = """#!/bin/sh
echo "$*" >> "$LOG"
echo "${TF_PLUGIN_CACHE_MAY_BREAK_DEPENDENCY_LOCK_FILE:-unset}" >> "$LOG.env"
# Plays an init that adds a provider (or only a hash) to the lock file of the folder.
case "$*" in *" init "*)
  dir=${1#-chdir=}
  [ -n "${ADD_PROVIDER:-}" ] && [ -f "$dir/.terraform.lock.hcl" ] && echo 'provider "registry.terraform.io/x/y" {' >> "$dir/.terraform.lock.hcl"
  [ -n "${ADD_HASH:-}" ] && [ -f "$dir/.terraform.lock.hcl" ] && echo '    "h1:new",' >> "$dir/.terraform.lock.hcl";;
esac
if [ -n "${FAIL_ON:-}" ]; then
  case "$*" in *"$FAIL_ON"*) exit 1;; esac
fi
exit 0
"""


@unittest.skipUnless(shutil.which("sh"), "needs a POSIX shell")
class CheckTerraformTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.log = self.root / "calls.log"
        self.fake = self.root / "fake-terraform"
        self.fake.write_text(FAKE, encoding="utf-8", newline="\n")
        self.fake.chmod(0o755)
        self.folder("modules/alb", tests=True, lock=True)
        self.folder("modules/tags")
        self.folder("compositions/60-platform", lock=True)

    def folder(self, name, tests=False, lock=False):
        path = self.root / "infra" / "terraform" / name
        path.mkdir(parents=True)
        (path / "main.tf").write_text("# fake\n", encoding="utf-8")
        if lock:
            (path / ".terraform.lock.hcl").write_text("# fake\n", encoding="utf-8")
        if tests:
            (path / "tests").mkdir()
            (path / "tests" / "x.tftest.hcl").write_text("# fake\n", encoding="utf-8")

    def run_script(self, fail_on="", cache=False, extra=None):
        env = {**os.environ, "TERRAFORM": str(self.fake), "LOG": str(self.log), "FAIL_ON": fail_on,
               **(extra or {})}
        env.pop("GITHUB_STEP_SUMMARY", None)
        env.pop("TF_PLUGIN_CACHE_DIR", None)
        if cache:
            env["TF_PLUGIN_CACHE_DIR"] = str(self.root / "plugins")
        return subprocess.run(["sh", str(SCRIPT)], cwd=self.root, env=env, text=True,
                              capture_output=True, check=False)

    def calls(self):
        return self.log.read_text(encoding="utf-8").splitlines() if self.log.exists() else []

    def test_checks_every_folder_and_tests_only_the_ones_that_have_tests(self):
        result = self.run_script()
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        calls = self.calls()
        for folder in ("modules/alb", "modules/tags", "compositions/60-platform"):
            self.assertTrue(any(f"-chdir=infra/terraform/{folder} validate" in c for c in calls), folder)
        tested = [c for c in calls if " test " in f" {c} "]
        self.assertEqual(len(tested), 1)
        self.assertIn("modules/alb", tested[0])

    def test_the_lock_file_is_read_only_when_it_exists(self):
        self.run_script()
        inits = {c.split()[0]: c for c in self.calls() if " init " in f" {c} "}
        self.assertIn("-lockfile=readonly", inits["-chdir=infra/terraform/modules/alb"])
        self.assertNotIn("-lockfile=readonly", inits["-chdir=infra/terraform/modules/tags"])

    def test_with_the_plugin_cache_the_lock_file_may_get_a_hash_but_not_a_provider(self):
        lock = self.root / "infra/terraform/modules/alb/.terraform.lock.hcl"
        lock.write_text('provider "registry.terraform.io/hashicorp/aws" {\n  version = "6.74.0"\n',
                        encoding="utf-8")
        result = self.run_script(cache=True, extra={"ADD_HASH": "1"})
        self.assertEqual(result.returncode, 0, result.stdout)
        inits = {c.split()[0]: c for c in self.calls() if " init " in f" {c} "}
        self.assertNotIn("-lockfile=readonly", inits["-chdir=infra/terraform/modules/alb"])
        result = self.run_script(cache=True, extra={"ADD_PROVIDER": "1"})
        self.assertEqual(result.returncode, 1)
        self.assertIn("modules/alb: init changed the providers of the lock file", result.stdout)

    def test_a_module_that_receives_providers_is_validated_by_its_tests(self):
        path = self.root / "infra/terraform/modules/alb"
        (path / "versions.tf").write_text("configuration_aliases = [aws.copy]\n", encoding="utf-8")
        self.run_script()
        calls = self.calls()
        self.assertFalse(any("modules/alb validate" in c for c in calls))
        self.assertTrue(any("modules/alb test" in c for c in calls))
        self.assertTrue(any("modules/tags validate" in c for c in calls))

    def test_the_plugin_cache_may_not_match_the_lock_but_only_when_it_is_used(self):
        env_log = Path(f"{self.log}.env")
        self.run_script()
        self.assertEqual(set(env_log.read_text(encoding="utf-8").split()), {"unset"})
        env_log.unlink()
        self.run_script(cache=True)
        self.assertEqual(set(env_log.read_text(encoding="utf-8").split()), {"true"})
        self.assertTrue((self.root / "plugins").is_dir())

    def test_a_failure_does_not_hide_the_rest_and_is_listed(self):
        result = self.run_script(fail_on="modules/tags validate")
        self.assertEqual(result.returncode, 1)
        self.assertIn("infra/terraform/modules/tags: validate failed", result.stdout)
        self.assertTrue(any("60-platform validate" in c for c in self.calls()))

    def test_a_folder_that_does_not_initialize_is_not_validated(self):
        result = self.run_script(fail_on="modules/tags init")
        self.assertEqual(result.returncode, 1)
        self.assertIn("modules/tags: init failed", result.stdout)
        self.assertFalse(any("modules/tags validate" in c for c in self.calls()))

    def test_a_format_problem_fails_the_run(self):
        result = self.run_script(fail_on="fmt")
        self.assertEqual(result.returncode, 1)
        self.assertIn("format", result.stdout)

    def test_without_terraform_code_there_is_nothing_to_check(self):
        shutil.rmtree(self.root / "infra")
        result = self.run_script()
        self.assertEqual(result.returncode, 0)
        self.assertEqual(self.calls(), [])


if __name__ == "__main__":
    unittest.main()
