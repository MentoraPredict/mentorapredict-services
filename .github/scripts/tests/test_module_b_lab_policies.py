import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).parents[1] / "module_b_lab_policies.py"


class LabPoliciesTest(unittest.TestCase):
    def test_policy_limits_state_to_operator_and_requires_tls(self):
        with tempfile.TemporaryDirectory() as temp:
            out = Path(temp) / "policies"
            role = "arn:aws:iam::123456789012:role/voclabs"
            args = [sys.executable, str(SCRIPT), "--account", "123456789012", "--bucket", "test-b79-state",
                    "--operator-role", role, "--out", str(out)]
            subprocess.run(args, check=True)
            bucket = json.loads((out / "bucket.json").read_text())
            key = json.loads((out / "kms.json").read_text())
            self.assertEqual(bucket["Statement"][0]["Condition"]["StringNotEquals"]["aws:PrincipalArn"], [role])
            self.assertEqual(bucket["Statement"][1]["Condition"], {"Bool": {"aws:SecureTransport": "false"}})
            self.assertEqual(key["Statement"][1]["Condition"]["StringNotEquals"]["aws:PrincipalArn"], [role])
            denied = subprocess.run([*args[:6], "--operator-role", role.replace("voclabs", "LabRole"),
                                     "--out", str(Path(temp) / "denied")], capture_output=True)
            self.assertNotEqual(denied.returncode, 0)


if __name__ == "__main__":
    unittest.main()
