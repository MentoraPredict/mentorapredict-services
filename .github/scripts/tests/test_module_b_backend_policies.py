import importlib.util
from pathlib import Path
import unittest

def load(name, file):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).parents[1] / file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module

policies = load("policies", "module_b_backend_policies.py")
deploy = load("backend_deploy", "deploy-environment.py")


class BackendPoliciesTest(unittest.TestCase):
    def setUp(self):
        self.account, self.region, self.bucket = "111111111111", "us-east-1", "isolated-79-test"
        self.key = f"arn:aws:kms:{self.region}:{self.account}:key/test"
        self.roles = [f"arn:aws:iam::{self.account}:role/{name}" for name in ("deploy", "state", "recovery")]

    def render(self):
        return policies.render(self.account, self.region, self.bucket, self.key, *self.roles)

    def test_policies_match_preflight_and_only_lock_can_be_deleted(self):
        result = self.render()
        bucket = f"arn:aws:s3:::{self.bucket}"
        condition = {"StringNotEquals": {"aws:PrincipalArn": self.roles[1:]}}
        self.assertTrue(deploy._deny(result["bucket.json"], "s3:*", {bucket, bucket + "/*"}, condition))
        self.assertTrue(deploy._deny(result["kms.json"], "kms:*", {"*"}, condition))
        statements = result["state-role.json"]["Statement"]
        deletable = [s for s in statements if "s3:DeleteObject" in s["Action"]]
        self.assertEqual(1, len(deletable))
        self.assertTrue(deletable[0]["Resource"].endswith(".tfstate.tflock"))
        self.assertEqual(self.roles[0], result["trust-state.json"]["Statement"][0]["Principal"]["AWS"])

    def test_rejects_shared_roles_wrong_account_and_unsafe_bucket(self):
        for values in ((self.account, self.region, self.bucket, self.key, self.roles[0], self.roles[0], self.roles[2]),
                       (self.account, self.region, "bad..bucket", self.key, *self.roles),
                       ("222222222222", self.region, self.bucket, self.key, *self.roles)):
            with self.subTest(values=values), self.assertRaises(ValueError):
                policies.render(*values)


if __name__ == "__main__":
    unittest.main()
