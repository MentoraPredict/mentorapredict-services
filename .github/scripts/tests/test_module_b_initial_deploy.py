import contextlib
import json
from pathlib import Path
import tempfile
import unittest
from unittest import mock

import test_deploy_environment as base

deploy = base.deploy


def config():
    return {"bootstrap": {"new_installation": True, "writers_stopped": True, "max_encryptions": 500,
                          "crypto_secret_name": "qa/b/crypto",
                          "service_secret_names": {"PEO": {"runtime": "qa/b/pr", "migration": "qa/b/pm"},
                                                   "ACA": {"runtime": "qa/b/ar", "migration": "qa/b/am"}}},
            "execution_role_arns": {"PEO": "arn:aws:iam::111111111111:role/peo-exec", "ACA": "arn:aws:iam::111111111111:role/aca-exec"},
            "task_role_arns": {"PEO": "arn:aws:iam::111111111111:role/peo-task", "ACA": "arn:aws:iam::111111111111:role/aca-task"},
            "service_secret_arns": {}, "crypto_secret_arn": "",
            "master_secret_arn": "arn:aws:secretsmanager:us-east-1:111111111111:secret:master",
            "image_digests": {code: "sha256:" + "a" * 64 for code in ("PEO", "ACA")},
            "name_prefix": "qa", "cluster_arn": "cluster", "vpc_id": "vpc", "vpc_cidr_block": "10.0.0.0/16",
            "private_subnet_ids": ["subnet-a", "subnet-b"], "database_host": "db.example.org",
            "database_security_group_id": "sg-db", "alb_listener_arn": "listener", "alb_security_group_id": "sg-alb",
            "oidc_issuer_uri": "https://example.org", "oidc_jwk_set_uri": "https://example.org/jwks",
            "oidc_audience": "api", "https_egress_cidr": "10.0.0.0/16"}


class InitialDeployTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.cloud = mock.Mock(settings=base.settings(), work=Path(self.temp.name))
        self.cloud.hide.side_effect = lambda value: value
        self.cloud.resources.return_value = []
        self.secrets = {}
        self.cloud.secret_arn.side_effect = lambda name: self.secrets.get(name, "")
        def write(name, value):
            self.assertNotIn(name, self.secrets)
            arn = "arn:aws:secretsmanager:us-east-1:111111111111:secret:" + name + "-abcdef"
            self.secrets[name] = arn
            return arn
        self.cloud.write_secret.side_effect = write
        self.cloud.read_secret.return_value = json.dumps({"password": "synthetic"})

    def test_initial_preflight_checks_infrastructure_before_secret_creation(self):
        value = config()
        value.update({"cluster_arn": "arn:aws:ecs:us-east-1:111111111111:cluster/qa",
                      "vpc_id": "vpc-a", "database_security_group_id": "sg-a", "alb_security_group_id": "sg-b",
                      "alb_listener_arn": "arn:aws:elasticloadbalancing:us-east-1:111111111111:listener/app/qa/abcd/abcd",
                      "private_subnet_ids": ["subnet-a", "subnet-b"]})
        self.cloud.read_secret.return_value = json.dumps({"username": "admin", "password": "synthetic"})
        def aws(*args):
            if args[:2] == ("ec2", "describe-vpcs"):
                return json.dumps({"Vpcs": [{"CidrBlock": "10.0.0.0/16"}]})
            if args[:2] == ("ec2", "describe-security-groups"):
                return json.dumps({"SecurityGroups": [{"GroupId": "sg-a", "VpcId": "vpc-a"}, {"GroupId": "sg-b", "VpcId": "vpc-a"}]})
            if args[:2] == ("ecr", "describe-repositories"):
                return json.dumps({"repositories": [{"imageTagMutability": "IMMUTABLE"}]})
            if args[:2] == ("ecr", "describe-images"):
                return json.dumps({"imageDetails": [{"imageDigest": "sha256:" + "a" * 64, "imageTags": ["sha-abcdef0"]}]})
            raise AssertionError(args)
        self.cloud.aws.side_effect = aws
        response = mock.Mock()
        response.geturl.return_value = "https://example.org/jwks"
        response.read.return_value = b'{"keys":[{"kty":"RSA"}]}'
        with mock.patch.object(deploy.urllib.request, "urlopen") as urlopen, \
                mock.patch.object(deploy, "same_source", return_value=True):
            urlopen.return_value.__enter__.return_value = response
            result = deploy.prepare_module_b(self.cloud, {"MODULE_B_DEPLOY": "true", "MODULE_B_CONFIG": json.dumps(value)})
        self.assertEqual(value["bootstrap"], result["bootstrap"])
        self.cloud.write_secret.assert_not_called()
        self.cloud.read_secret.assert_called_once_with(value["master_secret_arn"])

    def test_first_creation_and_retry_never_overwrite_existing_secrets(self):
        value = config()
        self.assertFalse(deploy.prepare_module_b_initial_secrets(self.cloud, value))
        self.assertEqual(4, self.cloud.write_secret.call_count)
        self.assertFalse(deploy.prepare_module_b_initial_secrets(self.cloud, value))
        self.assertEqual(4, self.cloud.write_secret.call_count)
        self.secrets["qa/b/crypto"] = "arn:aws:secretsmanager:us-east-1:111111111111:secret:crypto-abcdef"
        del self.secrets["qa/b/pr"]
        with self.assertRaises(deploy.DeployError):
            deploy.prepare_module_b_initial_secrets(self.cloud, value)
        self.assertEqual(4, self.cloud.write_secret.call_count)

    def test_no_secret_replacement_once_database_state_exists(self):
        self.cloud.resources.side_effect = lambda layer: ([{"type": "postgresql_role"}] if layer.startswith("79-") else [])
        with self.assertRaises(deploy.DeployError):
            deploy.prepare_module_b_initial_secrets(self.cloud, config())
        self.cloud.write_secret.assert_not_called()

    def test_interrupted_secret_creation_resumes_without_overwriting(self):
        value = config()
        original = self.cloud.write_secret.side_effect
        def interrupted(name, content):
            if name == "qa/b/pm":
                raise deploy.DeployError("synthetic interruption")
            return original(name, content)
        self.cloud.write_secret.side_effect = interrupted
        with self.assertRaises(deploy.DeployError):
            deploy.prepare_module_b_initial_secrets(self.cloud, value)
        first_arn = self.secrets["qa/b/pr"]
        self.cloud.write_secret.side_effect = original
        deploy.prepare_module_b_initial_secrets(self.cloud, value)
        self.assertEqual(first_arn, self.secrets["qa/b/pr"])
        self.assertEqual(4, len(self.secrets))

    def test_first_and_update_sequence_and_intermediate_failures(self):
        for initial in (True, False):
            for failure in (None, "77-modulo-b-security", "79-modulo-b-databases", "migration", "bootstrap", "counter", "84-modulo-b-ecs"):
                if not initial and failure == "bootstrap":
                    continue
                with self.subTest(initial=initial, failure=failure):
                    value = config()
                    if not initial:
                        value.pop("bootstrap")
                        value["crypto_secret_arn"] = "existing"
                    events = []
                    def phase(name):
                        events.append(name)
                        if failure == name:
                            raise deploy.DeployError("synthetic failure")
                    def apply(layer, variables):
                        phase(layer)
                        return {"service_configuration": {"PEO": {"environment": {}}, "ACA": {}}}
                    self.cloud.apply.side_effect = apply
                    def bootstrap(cloud, cfg, bastion):
                        phase("bootstrap")
                        cfg["crypto_secret_arn"] = "fresh"
                    with mock.patch.object(deploy, "WINDOWS", False), \
                            mock.patch.object(deploy, "prepare_module_b_initial_secrets", side_effect=lambda *a: events.append("secrets") or False), \
                            mock.patch.object(deploy, "tunnel", return_value=contextlib.nullcontext()), \
                            mock.patch.object(deploy, "verify_module_b_tls"), \
                            mock.patch.object(deploy, "migrate_module_b", side_effect=lambda *a: phase("migration")), \
                            mock.patch.object(deploy, "initialize_module_b_authority", side_effect=bootstrap), \
                            mock.patch.object(deploy.module_b, "validate_config"), \
                            mock.patch.object(deploy, "verify_module_b_secret_permissions"), \
                            mock.patch.object(deploy, "verify_module_b_counter", side_effect=lambda *a: (phase("counter"), self.cloud.read_secret.return_value)[1]), \
                            mock.patch.object(deploy, "snapshot_module_b_tasks", return_value={}), \
                            mock.patch.object(deploy, "verify_module_b_ready", side_effect=lambda *a: phase("ready")):
                        if failure:
                            with self.assertRaises(deploy.DeployError):
                                deploy.deploy_module_b(self.cloud, value, "i-123",
                                                   {"valkey_secret_arn": "arn:valkey",
                                                    "valkey_security_group_id": "sg-valkey"})
                            self.assertEqual(failure, events[-1])
                            self.assertNotIn("ready", events)
                        else:
                            deploy.deploy_module_b(self.cloud, value, "i-123",
                                                   {"valkey_secret_arn": "arn:valkey",
                                                    "valkey_security_group_id": "sg-valkey"})
                            self.assertEqual((["secrets"] if initial else []) + ["77-modulo-b-security", "79-modulo-b-databases", "migration"] +
                                             (["bootstrap", "77-modulo-b-security"] if initial else []) + ["counter", "84-modulo-b-ecs", "ready"], events)

    def test_retry_with_existing_authority_never_initializes_it_again(self):
        value = config()
        value["crypto_secret_arn"] = "existing"
        self.cloud.apply.return_value = {"service_configuration": {"PEO": {"environment": {}}, "ACA": {}}}
        with mock.patch.object(deploy, "WINDOWS", False), \
                mock.patch.object(deploy, "prepare_module_b_initial_secrets", return_value=True), \
                mock.patch.object(deploy, "tunnel", return_value=contextlib.nullcontext()), \
                mock.patch.object(deploy, "verify_module_b_tls"), \
                mock.patch.object(deploy, "migrate_module_b"), \
                mock.patch.object(deploy, "initialize_module_b_authority") as initialize, \
                mock.patch.object(deploy.module_b, "validate_config"), \
                mock.patch.object(deploy, "verify_module_b_secret_permissions"), \
                mock.patch.object(deploy, "verify_module_b_counter", return_value=self.cloud.read_secret.return_value), \
                mock.patch.object(deploy, "snapshot_module_b_tasks", return_value={}), \
                mock.patch.object(deploy, "verify_module_b_ready"):
            deploy.deploy_module_b(self.cloud, value, "i-123",
                                                   {"valkey_secret_arn": "arn:valkey",
                                                    "valkey_security_group_id": "sg-valkey"})
        initialize.assert_not_called()

    def test_rollback_changes_only_tasks_and_rejects_changed_authority(self):
        value = config() | {"crypto_secret_arn": "crypto"}
        self.cloud.read_secret.return_value = "same"
        snapshot = {"qa-people-service": "task:peo-old", "qa-academic-service": "task:aca-old"}
        deploy.rollback_module_b_tasks(self.cloud, value, snapshot, "same")
        self.assertEqual("ecs", self.cloud.aws.call_args.args[0])
        self.cloud.aws.reset_mock()
        with self.assertRaises(deploy.DeployError):
            deploy.rollback_module_b_tasks(self.cloud, value, snapshot, "different")
        self.cloud.aws.assert_not_called()

    def test_failed_first_deployment_stops_only_new_services(self):
        value = config() | {"crypto_secret_arn": "crypto"}
        self.cloud.aws.return_value = json.dumps({"services": [{"serviceName": "qa-people-service"}],
                                                  "failures": [{"reason": "MISSING"}]})
        deploy.rollback_module_b_tasks(self.cloud, value, {}, "authority")
        calls = self.cloud.aws.call_args_list
        self.assertEqual("describe-services", calls[0].args[1])
        self.assertIn("--desired-count", calls[1].args)
        self.assertIn("0", calls[1].args)

    def test_initial_authority_refuses_a_running_peo(self):
        value = config()
        value["service_secret_arns"] = {"PEO": {"migration": "arn"}}
        self.cloud.aws.return_value = json.dumps({"services": [{"status": "ACTIVE", "runningCount": 1}], "failures": []})
        with mock.patch.object(deploy, "load") as load, self.assertRaises(deploy.DeployError):
            deploy.initialize_module_b_authority(self.cloud, value, "i-123")
        load.assert_not_called()

    def test_initial_authority_calls_existing_bootstrap_after_writer_check(self):
        value = config()
        value["service_secret_arns"] = {"PEO": {"migration": "migration-arn"}}
        value["crypto_kms_key_arn"] = "kms-arn"
        self.cloud.aws.return_value = json.dumps({"services": [], "failures": [{"reason": "MISSING"}]})
        helper = mock.Mock()
        helper.initialize.return_value = "new-crypto-arn"
        with mock.patch.object(deploy, "load", return_value=helper):
            deploy.initialize_module_b_authority(self.cloud, value, "i-123")
        self.assertEqual("new-crypto-arn", value["crypto_secret_arn"])
        self.assertTrue(helper.initialize.call_args.kwargs["writers_stopped"])
        self.assertEqual("kms-arn", helper.initialize.call_args.kwargs["kms_key_arn"])

    def test_authority_change_after_counter_check_blocks_ecs(self):
        value = config()
        value.pop("bootstrap")
        value["crypto_secret_arn"] = "existing"
        self.cloud.apply.return_value = {"service_configuration": {"PEO": {}, "ACA": {}}}
        self.cloud.read_secret.return_value = "changed"
        with mock.patch.object(deploy, "WINDOWS", False), \
                mock.patch.object(deploy, "tunnel", return_value=contextlib.nullcontext()), \
                mock.patch.object(deploy, "verify_module_b_tls"), \
                mock.patch.object(deploy, "migrate_module_b"), \
                mock.patch.object(deploy, "verify_module_b_counter", return_value="before"), \
                mock.patch.object(deploy, "snapshot_module_b_tasks", return_value={}), \
                self.assertRaises(deploy.DeployError):
            deploy.deploy_module_b(self.cloud, value, "i-123",
                                                   {"valkey_secret_arn": "arn:valkey",
                                                    "valkey_security_group_id": "sg-valkey"})
        self.assertEqual(["77-modulo-b-security", "79-modulo-b-databases"],
                         [call.args[0] for call in self.cloud.apply.call_args_list])


if __name__ == "__main__":
    unittest.main()
