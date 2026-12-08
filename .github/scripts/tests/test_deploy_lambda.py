import base64
import hashlib
import importlib.util
from pathlib import Path
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("deploy_lambda", Path(__file__).parents[1] / "deploy-lambda.py")
deploy_lambda = importlib.util.module_from_spec(spec)
spec.loader.exec_module(deploy_lambda)


class FakeCloud:
    def __init__(self, current, taken=None):
        self.current = current
        self.taken = taken
        self.updates = 0

    def aws(self, *args):
        if args[1] == "get-function-configuration":
            return self.current
        if args[1] == "update-function-code":
            self.updates += 1
            return self.taken
        return ""


class DeployLambdaTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.package = Path(folder.name) / "function.zip"
        self.package.write_bytes(b"package")
        self.digest = base64.b64encode(hashlib.sha256(b"package").digest()).decode()

    def test_replaces_other_code(self):
        cloud = FakeCloud("old", self.digest)
        self.assertTrue(deploy_lambda.update(cloud, "authorizer", self.package))
        self.assertEqual(1, cloud.updates)

    def test_changes_nothing_when_the_code_is_the_same(self):
        cloud = FakeCloud(self.digest)
        self.assertFalse(deploy_lambda.update(cloud, "authorizer", self.package))
        self.assertEqual(0, cloud.updates)

    def test_fails_when_lambda_keeps_another_package(self):
        with self.assertRaises(deploy_lambda.ecs.DeployError):
            deploy_lambda.update(FakeCloud("old", "other"), "authorizer", self.package)


if __name__ == "__main__":
    unittest.main()
