import fnmatch
import importlib.util
import contextlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

spec = importlib.util.spec_from_file_location(
    "deploy_environment", Path(__file__).parents[1] / "deploy-environment.py")
deploy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(deploy)
layers = deploy.layers


def setUpModule():
    """say() appends to the summary of the job. The tests run inside a CI job and play a whole
    deployment with a fake cloud: without this, the page of that job shows deployments that never
    happened."""
    environment = mock.patch.dict(os.environ)
    environment.start()
    os.environ.pop("GITHUB_STEP_SUMMARY", None)
    unittest.addModuleCleanup(environment.stop)


ACCOUNT = "111111111111"
ON = {"PERMITIR_DESPLIEGUE_AWS": "true"}


def settings(name="qa"):
    return layers.Settings(name=name, account=ACCOUNT, region="us-east-1", bucket="state",
                           web_bucket="web")


NET = {"vpc_id": "vpc-1", "vpc_cidr_block": "10.0.0.0/16", "subnet_ids_by_tier": {
    tier: [f"subnet-{tier}-a", f"subnet-{tier}-b"] for tier in ("aplicacion", "datos", "gestion")}}
IDENTITY = {"database_address": "idn.db", "database_security_group_id": "sg-idn",
            "valkey_security_group_id": "sg-valkey", "valkey_secret_arn": "arn:valkey",
            "valkey_endpoint": "valkey"}
KEYCLOAK = {"database_address": "kc.db", "database_security_group_id": "sg-kc"}
TENANT = {"database_address": "ten.db", "database_security_group_id": "sg-ten"}
AUDIT = {"database_address": "aud.db", "database_security_group_id": "sg-aud"}
KAFKA = "kafka.internal:9092"
BASTION = {"security_group_id": "sg-bastion", "instance_ids": {"us-east-1a": "i-1"}}
PUBLIC = {"public_url": "https://api.example/qa", "origin": "https://api.example",
          "keycloak_url": "https://api.example/qa/auth"}
IMAGES = {name: f"registry/{name}@sha256:{'a' * 64}" for name in layers.IMAGE_SOURCES}


class Secrets(dict):
    def __missing__(self, name):
        return f"arn:{name}"


class IsolatedBackendTest(unittest.TestCase):
    def setUp(self):
        self.cloud = mock.Mock()
        self.cloud.settings = settings()
        self.cloud.hide.side_effect = lambda value: value
        self.env = {"MODULE_B_STATE_BUCKET": "separate-b-state",
                    "MODULE_B_STATE_KMS_KEY_ARN": "arn:aws:kms:us-east-1:111111111111:key/b-key",
                    "MODULE_B_STATE_ROLE_ARN": "arn:aws:iam::111111111111:role/b-state",
                    "MODULE_B_STATE_RECOVERY_ROLE_ARN": "arn:aws:iam::111111111111:role/b-recovery"}
        role = self.env["MODULE_B_STATE_ROLE_ARN"]
        recovery = self.env["MODULE_B_STATE_RECOVERY_ROLE_ARN"]
        self.roles = [recovery, role]
        resources = ["arn:aws:s3:::separate-b-state", "arn:aws:s3:::separate-b-state/*"]
        self.bucket_policy = {"Statement": [
            {"Effect": "Deny", "Principal": "*", "Action": "s3:*", "Resource": resources,
             "Condition": {"StringNotEquals": {"aws:PrincipalArn": self.roles}}},
            {"Effect": "Deny", "Principal": "*", "Action": "s3:*", "Resource": resources,
             "Condition": {"Bool": {"aws:SecureTransport": "false"}}}]}
        self.key_policy = {"Statement": [
            {"Effect": "Deny", "Principal": "*", "Action": "kms:*", "Resource": "*",
             "Condition": {"StringNotEquals": {"aws:PrincipalArn": self.roles}}}]}
        self.replies = {
            ("sts", "get-caller-identity"): {"Account": ACCOUNT, "Arn": f"arn:aws:sts::{ACCOUNT}:assumed-role/b-state/test"},
            ("s3api", "get-bucket-location"): {"LocationConstraint": None},
            ("s3api", "get-bucket-versioning"): {"Status": "Enabled"},
            ("s3api", "get-public-access-block"): {"PublicAccessBlockConfiguration": {
                name: True for name in ("BlockPublicAcls", "IgnorePublicAcls", "BlockPublicPolicy", "RestrictPublicBuckets")}},
            ("s3api", "get-bucket-encryption"): {"ServerSideEncryptionConfiguration": {"Rules": [
                {"ApplyServerSideEncryptionByDefault": {"SSEAlgorithm": "aws:kms", "KMSMasterKeyID": self.env["MODULE_B_STATE_KMS_KEY_ARN"]}, "BucketKeyEnabled": True}]}},
            ("s3api", "get-bucket-policy"): {"Policy": json.dumps(self.bucket_policy)},
            ("kms", "describe-key"): {"KeyMetadata": {"Arn": self.env["MODULE_B_STATE_KMS_KEY_ARN"],
                                                        "KeyState": "Enabled", "KeyManager": "CUSTOMER"}},
            ("kms", "get-key-policy"): {"Policy": json.dumps(self.key_policy)},
        }
        def aws(*args):
            if args[:2] == ("sts", "get-caller-identity"):
                return json.dumps({"Account": ACCOUNT, "Arn": f"arn:aws:sts::{ACCOUNT}:assumed-role/deploy/session"})
            if args[:2] == ("kms", "describe-key"):
                return f"arn:aws:kms:us-east-1:{ACCOUNT}:key/shared"
            if args[:2] == ("sts", "assume-role"):
                return json.dumps({"Credentials": {"AccessKeyId": "test-id", "SecretAccessKey": "test-secret", "SessionToken": "test-token"}})
            if args[:2] == ("iam", "simulate-principal-policy"):
                actions = args[args.index("--action-names") + 1:args.index("--resource-arns")]
                return json.dumps({"EvaluationResults": [{"EvalDecision": "allowed"} for _ in actions]})
            raise AssertionError(args)
        self.cloud.aws.side_effect = aws
        self.cloud.command.side_effect = lambda args, *a, **kw: json.dumps(self.replies[tuple(args[4:6])])

    def test_accepts_separate_verified_boundary(self):
        result = deploy.validate_module_b_state_backend(self.cloud, self.env)
        self.assertEqual(result["bucket"], self.env["MODULE_B_STATE_BUCKET"])
        self.assertEqual(result["role_arn"], self.env["MODULE_B_STATE_ROLE_ARN"])
        self.cloud.apply.assert_not_called()

    def test_lab_qa_approval_and_production_guard(self):
        self.assertFalse(deploy.lab_qa_enabled(settings(), {}))
        self.assertTrue(deploy.lab_qa_enabled(settings(), {"MODULE_B_LAB_QA_APPROVED": "true"}))
        with self.assertRaises(deploy.DeployError):
            deploy.lab_qa_enabled(settings("prod"), {"MODULE_B_LAB_QA_APPROVED": "true"})
        with self.assertRaises(deploy.DeployError):
            deploy.lab_qa_enabled(settings(), {"MODULE_B_LAB_QA_APPROVED": "yes"})

    def test_lab_backend_uses_only_verified_deploy_identity(self):
        principal = f"arn:aws:iam::{ACCOUNT}:role/deploy"
        env = self.env | {"MODULE_B_LAB_QA_APPROVED": "true", "MODULE_B_LAB_DEPLOY_ROLE_ARN": principal}
        self.bucket_policy["Statement"][0]["Condition"]["StringNotEquals"]["aws:PrincipalArn"] = [principal]
        self.key_policy["Statement"][0]["Condition"]["StringNotEquals"]["aws:PrincipalArn"] = [principal]
        self.replies[("s3api", "get-bucket-policy")]["Policy"] = json.dumps(self.bucket_policy)
        self.replies[("kms", "get-key-policy")]["Policy"] = json.dumps(self.key_policy)
        self.replies[("sts", "get-caller-identity")]["Arn"] = f"arn:aws:sts::{ACCOUNT}:assumed-role/deploy/session"
        result = deploy.validate_module_b_state_backend(self.cloud, env)
        self.assertEqual(result["role_arn"], "")
        self.assertFalse(any(call.args[:2] == ("sts", "assume-role") for call in self.cloud.aws.call_args_list))
        with self.assertRaises(deploy.DeployError):
            deploy.validate_module_b_state_backend(self.cloud, env | {"MODULE_B_LAB_DEPLOY_ROLE_ARN": f"arn:aws:iam::{ACCOUNT}:role/LabRole"})
        with self.assertRaises(deploy.DeployError):
            deploy.validate_module_b_state_backend(self.cloud, env | {"MODULE_B_LAB_QA_APPROVED": "false"})

    def test_rejects_missing_and_shared_configuration(self):
        for key, value in (("MODULE_B_STATE_BUCKET", ""), ("MODULE_B_STATE_BUCKET", "state"),
                           ("MODULE_B_STATE_KMS_KEY_ARN", "arn:aws:kms:us-east-1:111111111111:key/shared"),
                           ("MODULE_B_STATE_ROLE_ARN", "arn:aws:iam::111111111111:role/deploy"),
                           ("MODULE_B_STATE_RECOVERY_ROLE_ARN", self.env["MODULE_B_STATE_ROLE_ARN"])):
            with self.subTest(key=key, value=value), self.assertRaises(deploy.DeployError):
                deploy.validate_module_b_state_backend(self.cloud, self.env | {key: value})
        self.cloud.apply.assert_not_called()

    def test_rejects_insecure_configuration_or_policies(self):
        for key, value in ((('s3api', 'get-bucket-versioning'), {"Status": "Suspended"}),
                           (('s3api', 'get-public-access-block'), {"PublicAccessBlockConfiguration": {}}),
                           (('s3api', 'get-bucket-encryption'), {"ServerSideEncryptionConfiguration": {"Rules": []}}),
                           (('s3api', 'get-bucket-policy'), {"Policy": json.dumps({"Statement": []})}),
                           (('kms', 'get-key-policy'), {"Policy": json.dumps({"Statement": []})})):
            with self.subTest(key=key):
                previous = self.replies[key]
                self.replies[key] = value
                with self.assertRaises(deploy.DeployError):
                    deploy.validate_module_b_state_backend(self.cloud, self.env)
                self.replies[key] = previous
        self.cloud.apply.assert_not_called()

    def test_rejects_missing_state_role_permissions(self):
        previous = self.cloud.aws.side_effect
        def denied(*args):
            if args[:2] == ("iam", "simulate-principal-policy"):
                return json.dumps({"EvaluationResults": [{"EvalDecision": "implicitDeny"}]})
            return previous(*args)
        self.cloud.aws.side_effect = denied
        with self.assertRaisesRegex(deploy.DeployError, "lacks required"):
            deploy.validate_module_b_state_backend(self.cloud, self.env)
        self.cloud.apply.assert_not_called()

    def test_only_79_uses_verified_backend_and_assumed_role(self):
        with tempfile.TemporaryDirectory() as temp:
            cloud = deploy.Cloud(settings(), Path(temp))
            cloud.module_b_backend = {"bucket": "separate-b-state", "key_arn": "arn:key:b", "role_arn": "arn:role:b"}
            with mock.patch.object(cloud, "terraform") as terraform:
                cloud.init("79-modulo-b-databases")
                args = terraform.call_args.args
                self.assertIn("-backend-config=bucket=separate-b-state", args)
                self.assertIn("-backend-config=kms_key_id=arn:key:b", args)
                self.assertIn("-backend-config=use_lockfile=true", args)
                self.assertIn("arn:role:b", (Path(temp) / "module-b-backend.tfbackend").read_text())
                cloud.init("40-network")
                self.assertIn("-backend-config=bucket=state", terraform.call_args.args)

    def test_79_refuses_initialization_without_verified_backend(self):
        with tempfile.TemporaryDirectory() as temp:
            cloud = deploy.Cloud(settings(), Path(temp))
            with mock.patch.object(cloud, "terraform") as terraform, self.assertRaises(deploy.DeployError):
                cloud.init("79-modulo-b-databases")
            terraform.assert_not_called()


class ModuleBGuardTest(unittest.TestCase):
    def test_invalid_request_is_blocked_before_mutations(self):
        cloud = mock.Mock()
        cloud.settings = settings()
        for env in ({"MODULE_B_DEPLOY": "yes"}, {"MODULE_B_DEPLOY": "true", "MODULE_B_CONFIG": "{}"}):
            with self.subTest(env=env), self.assertRaises(deploy.DeployError):
                deploy.prepare_module_b(cloud, env)
        cloud.apply.assert_not_called()

    def test_b_production_does_not_bypass_the_qa_only_composition(self):
        cloud = mock.Mock()
        cloud.settings = settings("prod")
        with self.assertRaises(deploy.DeployError):
            deploy.prepare_module_b(cloud, {"MODULE_B_DEPLOY": "true"})
        cloud.read_secret.assert_not_called()
        cloud.apply.assert_not_called()

    def test_database_plan_refuses_destroy_or_replacement(self):
        plan = {"resource_changes": [{"address": "postgresql_role.runtime", "type": "postgresql_role",
                                      "change": {"actions": ["delete", "create"]}}]}
        with self.assertRaises(deploy.DeployError):
            deploy.check_plan("79-modulo-b-databases", plan)

    def test_registry_includes_b_services_without_changing_deployed_image_set(self):
        cloud = mock.Mock()
        cloud.settings = settings()
        cloud.resources.return_value = []
        cloud.find.return_value = None
        deploy.ensure_repositories(cloud, module_b_enabled=True)
        variables = cloud.apply.call_args.args[1]
        self.assertTrue({"people-service", "academic-service"} <= set(variables["repositories"]))
        self.assertNotIn("people-service", layers.IMAGE_SOURCES)
        self.assertNotIn("academic-service", layers.IMAGE_SOURCES)

    def test_disabled_b_does_not_create_its_repositories_or_remove_existing_ones(self):
        cloud = mock.Mock()
        cloud.settings = settings()
        cloud.resources.return_value = []
        cloud.find.return_value = None
        deploy.ensure_repositories(cloud)
        names = set(cloud.apply.call_args.args[1]["repositories"])
        self.assertNotIn("people-service", names)
        self.assertNotIn("academic-service", names)
        cloud.resources.return_value.append({"type": "aws_ecr_repository", "index": "people-service"})
        deploy.ensure_repositories(cloud)
        self.assertIn("people-service", cloud.apply.call_args.args[1]["repositories"])

    def test_the_load_test_of_qa_runs_only_when_it_is_asked_for(self):
        workflow = (deploy.ROOT / ".github/workflows/cd.yml").read_text(encoding="utf-8")
        load = workflow.split("\n  load:\n", 1)[1].split("\n  version:\n", 1)[0]
        self.assertIn("vars.LOAD_TESTS_QA == 'true'", load)
        self.assertIn("vars.LOAD_TESTS_PROD != 'false'", load)

    def test_workflow_records_b_selection_in_each_publication_job(self):
        workflow = (deploy.ROOT / ".github/workflows/cd.yml").read_text(encoding="utf-8")
        publish = workflow.split("\n  publish:\n", 1)[1].split("\n  deploy:\n", 1)[0]
        self.assertIn("name: Registrar si B está habilitado en el laboratorio", publish)
        self.assertIn("publication-selection-${{ matrix.service }}-${{ matrix.lab }}", publish)
        self.assertIn("vars.MODULE_B_DEPLOY == 'true'", publish)
        self.assertIn('"$RUNNER_TEMP/publications/$service.*.disabled"', workflow)
        self.assertIn('"$RUNNER_TEMP/publications/$service.*.enabled"', workflow)

    def test_enabled_preflight_checks_secrets_permissions_and_digests(self):
        import test_module_b_preflight
        fixture = test_module_b_preflight.PreflightTest()
        fixture.setUp()
        config = fixture.config
        config.update({"name_prefix": "qa-b", "cluster_arn": "arn:aws:ecs:us-east-1:123456789012:cluster/shared", "vpc_id": "vpc-1",
                       "vpc_cidr_block": "10.0.0.0/16", "private_subnet_ids": ["subnet-a", "subnet-b"],
                       "database_security_group_id": "sg-1", "alb_listener_arn": "arn:aws:elasticloadbalancing:us-east-1:123456789012:listener/app/shared/abcd/abcd",
                       "alb_security_group_id": "sg-2"})
        cloud = mock.Mock()
        cloud.settings = layers.Settings("qa", "123456789012", "us-east-1", "state", "web")
        cloud.read_secret.side_effect = lambda arn: json.dumps(fixture.authority if arn == config["crypto_secret_arn"]
                                                               else {"username": "synthetic", "password": "synthetic"})
        def aws(*args):
            if args[:2] == ("iam", "simulate-principal-policy"):
                return json.dumps({"EvaluationResults": [{"EvalDecision": "allowed"}]})
            if args[:2] == ("secretsmanager", "describe-secret"):
                return "{}"
            if args[:2] == ("ec2", "describe-vpcs"):
                return json.dumps({"Vpcs": [{"CidrBlock": "10.0.0.0/16"}]})
            if args[:2] == ("ec2", "describe-security-groups"):
                return json.dumps({"SecurityGroups": [{"GroupId": "sg-1", "VpcId": "vpc-1"},
                                                       {"GroupId": "sg-2", "VpcId": "vpc-1"}]})
            if args[:2] == ("ecr", "describe-repositories"):
                return json.dumps({"repositories": [{"imageTagMutability": "IMMUTABLE"}]})
            if args[:2] == ("ecr", "describe-images"):
                return json.dumps({"imageDetails": [{"imageDigest": args[args.index("--image-ids") + 1].split("=", 1)[1],
                                                      "imageTags": ["sha-abcdef0"]}]})
            raise AssertionError(args)
        cloud.aws.side_effect = aws
        env = {"MODULE_B_DEPLOY": "true", "MODULE_B_CONFIG": json.dumps(config)}
        response = mock.Mock()
        response.geturl.return_value = "https://issuer.example/jwks"
        response.read.return_value = b'{"keys":[{"kty":"RSA"}]}'
        with mock.patch.object(deploy.urllib.request, "urlopen") as urlopen, \
                mock.patch.object(deploy, "same_source", return_value=True):
            urlopen.return_value.__enter__.return_value = response
            self.assertEqual(deploy.prepare_module_b(cloud, env), config)
        cloud.apply.assert_not_called()
        fixture.authority["write_enabled"] = False
        with mock.patch.object(deploy.urllib.request, "urlopen") as urlopen, \
                mock.patch.object(deploy, "same_source", return_value=True):
            urlopen.return_value.__enter__.return_value = response
            self.assertEqual(deploy.prepare_module_b(cloud, env), config)
        with self.assertRaises(deploy.module_b.PreflightError):
            deploy.module_b.validate_authority(fixture.authority)
        cloud.apply.assert_not_called()
        fixture.authority["write_enabled"] = True
        def kms_denied(*args):
            if args[:2] == ("secretsmanager", "describe-secret"):
                return json.dumps({"KmsKeyId": "key"})
            if args[:2] == ("kms", "describe-key"):
                return json.dumps({"KeyMetadata": {"KeyManager": "CUSTOMER", "Arn": "arn:key"}})
            if args[:2] == ("iam", "simulate-principal-policy") and "kms:Decrypt" in args:
                return json.dumps({"EvaluationResults": [{"EvalDecision": "implicitDeny"}]})
            return aws(*args)
        cloud.aws.side_effect = kms_denied
        with mock.patch.object(deploy.urllib.request, "urlopen") as urlopen, \
                self.assertRaisesRegex(deploy.DeployError, "cannot decrypt"):
            urlopen.return_value.__enter__.return_value = response
            deploy.prepare_module_b(cloud, env)
        cloud.apply.assert_not_called()
        cloud.aws.side_effect = lambda *args: (json.dumps({"EvaluationResults": [{"EvalDecision": "implicitDeny"}]})
                                              if args[:2] == ("iam", "simulate-principal-policy") else aws(*args))
        with mock.patch.object(deploy.urllib.request, "urlopen") as urlopen, \
                self.assertRaises(deploy.DeployError):
            urlopen.return_value.__enter__.return_value = response
            deploy.prepare_module_b(cloud, env)
        cloud.apply.assert_not_called()

    def test_missing_counter_blocks_deployment(self):
        cloud = mock.Mock()
        cloud.work = Path("/tmp")
        cloud.read_secret.side_effect = [json.dumps({"active_id": "test", "active_version": 1,
                                                     "epoch": "00000000-0000-4000-8000-000000000000",
                                                     "max_encryptions": 100}),
                                         json.dumps({"username": "synthetic", "password": "synthetic"})]
        cloud.hide.side_effect = lambda value: value
        cloud.command.return_value = "0"
        with mock.patch.object(deploy.module_b, "validate"), self.assertRaises(deploy.DeployError):
            deploy.verify_module_b_counter(cloud, {"crypto_secret_arn": "crypto",
                                                    "service_secret_arns": {"PEO": {"migration": "migration"}},
                                                    "database_host": "db.example.org"}, 5432)
        self.assertEqual([mock.call("crypto"), mock.call("migration")], cloud.read_secret.call_args_list)
        self.assertIn("peo_migrator", cloud.command.call_args.args[0])
        self.assertIn("usos < limite", cloud.command.call_args.kwargs["stdin"])
        cloud.apply.assert_not_called()

    def test_shared_platform_mismatch_is_rejected(self):
        config = {"vpc_id": "vpc-wrong", "private_subnet_ids": ["subnet-aplicacion-a", "subnet-aplicacion-b"],
                  "alb_listener_arn": "listener", "alb_security_group_id": "sg-alb", "cluster_arn": "arn/cluster"}
        cluster = {"cluster_name": "cluster", "alb": {"listener_arn": "listener", "security_group_id": "sg-alb"}}
        with self.assertRaises(deploy.DeployError):
            deploy.verify_module_b_platform(config, NET, cluster)

    def test_readiness_checks_task_health_and_exact_service_images(self):
        config = {"cluster_arn": "cluster", "image_digests": {"PEO": "sha256:" + "a" * 64,
                                                                "ACA": "sha256:" + "b" * 64}}
        outputs = {"service_arns": {"PEO": "arn:peo", "ACA": "arn:aca"}, "peo_target_group_arn": "target"}
        cloud = mock.Mock()
        cloud.settings = settings()
        def aws(*args):
            if args[:2] == ("ecs", "wait"):
                return ""
            if args[:2] == ("ecs", "describe-services"):
                return json.dumps({"services": [{"serviceArn": "arn:peo", "runningCount": 1,
                                                  "desiredCount": 1, "taskDefinition": "peo"},
                                                 {"serviceArn": "arn:aca", "runningCount": 1,
                                                  "desiredCount": 1, "taskDefinition": "aca"}]})
            if args[:2] == ("ecs", "describe-task-definition"):
                peo = args[args.index("--task-definition") + 1] == "peo"
                name, code = ("people-service", "PEO") if peo else ("academic-service", "ACA")
                return json.dumps({"taskDefinition": {"containerDefinitions": [
                    {"name": name, "image": cloud.settings.image(name, config["image_digests"][code])}]}})
            if args[:2] == ("ecs", "list-tasks"):
                return json.dumps({"taskArns": ["task"]})
            if args[:2] == ("ecs", "describe-tasks"):
                return json.dumps({"tasks": [{"healthStatus": "HEALTHY"}]})
            if args[:2] == ("elbv2", "describe-target-health"):
                return json.dumps({"TargetHealthDescriptions": [{"TargetHealth": {"State": "healthy"}}]})
            raise AssertionError(args)
        cloud.aws.side_effect = aws
        deploy.verify_module_b_ready(cloud, config, outputs)
        cloud.aws.side_effect = lambda *args: (json.dumps({"tasks": [{"healthStatus": "UNHEALTHY"}]})
                                              if args[:2] == ("ecs", "describe-tasks") else aws(*args))
        with self.assertRaises(deploy.DeployError):
            deploy.verify_module_b_ready(cloud, config, outputs)

    def test_main_passes_validated_configuration_to_deployment(self):
        config = {"validated": True}
        cloud = mock.Mock()
        with mock.patch.dict(os.environ, {"MODULE_B_DEPLOY": "true"}, clear=True), \
                mock.patch.object(deploy, "settings_from", return_value=settings()), \
                mock.patch.object(deploy, "Cloud", return_value=cloud), \
                mock.patch.object(deploy, "check_account"), \
                mock.patch.object(deploy, "prepare_module_b", return_value=config), \
                mock.patch.object(deploy, "validate_module_b_state_backend", return_value={"verified": True}), \
                mock.patch.object(deploy, "ensure_state"), \
                mock.patch.object(deploy, "apply_environment") as apply, \
                mock.patch.object(deploy, "report_deployed"):
            self.assertEqual(0, deploy.main(["apply"]))
            self.assertIs(apply.call_args.args[2], config)

    def test_backend_failure_stops_before_any_state_or_apply(self):
        cloud = mock.Mock()
        with mock.patch.dict(os.environ, {"MODULE_B_DEPLOY": "true"}, clear=True), \
                mock.patch.object(deploy, "settings_from", return_value=settings()), \
                mock.patch.object(deploy, "Cloud", return_value=cloud), \
                mock.patch.object(deploy, "check_account"), \
                mock.patch.object(deploy, "prepare_module_b", return_value={"ok": True}), \
                mock.patch.object(deploy, "validate_module_b_state_backend", side_effect=deploy.DeployError("unsafe")), \
                mock.patch.object(deploy, "ensure_state") as state, \
                mock.patch.object(deploy, "apply_environment") as apply:
            self.assertEqual(1, deploy.main(["apply"]))
            state.assert_not_called()
            apply.assert_not_called()

    def test_registry_rejects_b_in_production_and_invalid_flags(self):
        for flag, environment in (("true", settings("prod")), (" true ", settings())):
            with self.subTest(flag=flag), mock.patch.dict(os.environ, {"MODULE_B_DEPLOY": flag}, clear=True), \
                    mock.patch.object(deploy, "settings_from", return_value=environment), \
                    mock.patch.object(deploy, "Cloud", return_value=mock.Mock()), \
                    mock.patch.object(deploy, "check_account"), \
                    mock.patch.object(deploy, "ensure_state") as state, \
                    mock.patch.object(deploy, "ensure_repositories") as repositories:
                self.assertEqual(1, deploy.main(["registry"]))
                state.assert_not_called()
                repositories.assert_not_called()

    def test_b_compositions_run_in_order_and_stop_on_failure(self):
        config = {
            "execution_role_arns": {"PEO": "arn:aws:iam::111111111111:role/peo", "ACA": "arn:aws:iam::111111111111:role/aca"},
            "task_role_arns": {"PEO": "arn:peo", "ACA": "arn:aca"},
            "service_secret_arns": {"PEO": {"runtime": "p1", "migration": "p2"}, "ACA": {"runtime": "a1", "migration": "a2"}},
            "crypto_secret_arn": "crypto", "master_secret_arn": "master",
            "image_digests": {"PEO": "sha256:" + "a" * 64, "ACA": "sha256:" + "b" * 64},
            "name_prefix": "qa", "cluster_arn": "cluster", "vpc_id": "vpc", "vpc_cidr_block": "10.0.0.0/16",
            "private_subnet_ids": ["subnet-a", "subnet-b"], "database_host": "db.example.org",
            "database_security_group_id": "sg-db", "alb_listener_arn": "listener", "alb_security_group_id": "sg-alb",
            "oidc_issuer_uri": "https://example.org", "oidc_jwk_set_uri": "https://example.org/jwks",
            "oidc_audience": "mentora", "https_egress_cidr": "10.0.0.0/16",
        }
        from contextlib import nullcontext
        for failure in (None, "77-modulo-b-security", "79-modulo-b-databases", "84-modulo-b-ecs"):
            with self.subTest(failure=failure), tempfile.TemporaryDirectory() as temp:
                cloud = mock.Mock()
                cloud.settings = settings()
                cloud.work = Path(temp)
                def apply(layer, variables):
                    if layer == failure:
                        raise deploy.DeployError("simulated failure")
                    return {"service_configuration": {"PEO": {}, "ACA": {}}}
                cloud.apply.side_effect = apply
                with mock.patch.object(deploy, "WINDOWS", False), \
                        mock.patch.object(deploy, "tunnel", return_value=nullcontext()), \
                        mock.patch.object(deploy, "verify_module_b_tls"), \
                        mock.patch.object(deploy, "migrate_module_b"), \
                        mock.patch.object(deploy, "verify_module_b_counter", return_value=cloud.read_secret.return_value), \
                        mock.patch.object(deploy, "snapshot_module_b_tasks", return_value={}), \
                        mock.patch.object(deploy, "verify_module_b_ready") as ready:
                    if failure:
                        with self.assertRaises(deploy.DeployError):
                            deploy.deploy_module_b(cloud, config, "bastion", IDENTITY)
                    else:
                        deploy.deploy_module_b(cloud, config, "bastion", IDENTITY)
                    calls = [call.args[0] for call in cloud.apply.call_args_list]
                    order = ["77-modulo-b-security", "79-modulo-b-databases", "84-modulo-b-ecs"]
                    self.assertEqual(calls, order if failure is None else order[:order.index(failure) + 1])
                    self.assertEqual(ready.call_count, 1 if failure is None else 0)

    def test_invalid_authority_stops_after_databases_before_ecs(self):
        config = {
            "execution_role_arns": {"PEO": "arn:aws:iam::111111111111:role/peo", "ACA": "arn:aws:iam::111111111111:role/aca"},
            "task_role_arns": {"PEO": "arn:peo", "ACA": "arn:aca"},
            "service_secret_arns": {"PEO": {"runtime": "p1", "migration": "p2"}, "ACA": {"runtime": "a1", "migration": "a2"}},
            "crypto_secret_arn": "crypto", "master_secret_arn": "master", "database_host": "db.example.org",
        }
        with tempfile.TemporaryDirectory() as temp:
            cloud = mock.Mock()
            cloud.settings, cloud.work = settings(), Path(temp)
            cloud.apply.return_value = {"service_configuration": {"PEO": {}, "ACA": {}}}
            with mock.patch.object(deploy, "WINDOWS", False), \
                    mock.patch.object(deploy, "tunnel", return_value=__import__("contextlib").nullcontext()), \
                    mock.patch.object(deploy, "verify_module_b_tls"), \
                    mock.patch.object(deploy, "migrate_module_b"), \
                    mock.patch.object(deploy, "verify_module_b_counter", side_effect=deploy.DeployError("disabled")), \
                    self.assertRaises(deploy.DeployError):
                deploy.deploy_module_b(cloud, config, "bastion", IDENTITY)
            self.assertEqual(["77-modulo-b-security", "79-modulo-b-databases"],
                             [call.args[0] for call in cloud.apply.call_args_list])

    def test_migrations_run_both_scanned_images_with_tls_and_no_password_arguments(self):
        with tempfile.TemporaryDirectory() as temp:
            cloud = mock.Mock()
            cloud.settings, cloud.work = settings(), Path(temp)
            cloud.aws.return_value = "synthetic-token"
            cloud.hide.side_effect = lambda value: value
            cloud.read_secret.return_value = json.dumps({"password": "synthetic-password"})
            config = {"database_host": "db.example.org",
                      "image_digests": {code: "sha256:" + "a" * 64 for code in ("PEO", "ACA")},
                      "service_secret_arns": {code: {"migration": code} for code in ("PEO", "ACA")}}
            deploy.migrate_module_b(cloud, config, 15432)
            runs = [c for c in cloud.command.call_args_list if c.args[1].startswith("Run ")]
            self.assertEqual(["Run PEO Flyway migrations", "Run ACA Flyway migrations"], [c.args[1] for c in runs])
            for call in runs:
                self.assertIn("sslmode=verify-full", call.kwargs["env"]["DB_MIGRATION_URL"])
                self.assertNotIn("synthetic-password", str(call.args[0]))
                self.assertIn("--read-only", call.args[0])

    def test_failed_first_migration_does_not_start_second(self):
        with tempfile.TemporaryDirectory() as temp:
            cloud = mock.Mock(settings=settings(), work=Path(temp))
            cloud.aws.return_value = "synthetic-token"
            cloud.hide.side_effect = lambda value: value
            cloud.read_secret.return_value = json.dumps({"password": "synthetic-password"})
            def command(args, what, **kwargs):
                if what == "Run PEO Flyway migrations":
                    raise deploy.DeployError("migration failed")
                return ""
            cloud.command.side_effect = command
            config = {"database_host": "db.example.org",
                      "image_digests": {code: "sha256:" + "a" * 64 for code in ("PEO", "ACA")},
                      "service_secret_arns": {code: {"migration": code} for code in ("PEO", "ACA")}}
            with self.assertRaises(deploy.DeployError):
                deploy.migrate_module_b(cloud, config, 15432)
            self.assertNotIn("Run ACA Flyway migrations", [call.args[1] for call in cloud.command.call_args_list])

    def test_failed_migration_stops_before_authority_and_ecs(self):
        config = {"execution_role_arns": {"PEO": "a", "ACA": "b"},
                  "task_role_arns": {"PEO": "a", "ACA": "b"}, "service_secret_arns": {},
                  "crypto_secret_arn": "crypto", "master_secret_arn": "master", "database_host": "db.example.org"}
        with tempfile.TemporaryDirectory() as temp:
            cloud = mock.Mock(settings=settings(), work=Path(temp))
            with mock.patch.object(deploy, "WINDOWS", False), \
                    mock.patch.object(deploy, "tunnel", return_value=__import__("contextlib").nullcontext()), \
                    mock.patch.object(deploy, "verify_module_b_tls"), \
                    mock.patch.object(deploy, "migrate_module_b", side_effect=deploy.DeployError("migration failed")), \
                    mock.patch.object(deploy, "verify_module_b_counter") as counter, \
                    self.assertRaises(deploy.DeployError):
                deploy.deploy_module_b(cloud, config, "bastion", IDENTITY)
            counter.assert_not_called()
            self.assertEqual(["77-modulo-b-security", "79-modulo-b-databases"],
                             [call.args[0] for call in cloud.apply.call_args_list])


def platform(public=None, name="qa", kafka=None, rabbitmq=None, eureka=None):
    return layers.platform(settings(name), NET, BASTION, IDENTITY, KEYCLOAK, TENANT, AUDIT,
                           IMAGES, Secrets(), public, "alb.internal" if public else None, kafka,
                           rabbitmq, eureka)


def result(stdout="", code=0, stderr=""):
    return subprocess.CompletedProcess([], code, stdout, stderr)


class LayersTest(unittest.TestCase):
    def test_the_first_apply_has_no_keycloak_nor_addresses(self):
        variables = platform()
        self.assertEqual(["identity-service"], list(variables["services"]))
        self.assertEqual("", variables["services"]["identity-service"]["environment"]["IDN_WEB_ORIGINS"])

    def test_with_the_gateway_both_know_their_public_addresses(self):
        services = platform(PUBLIC)["services"]
        self.assertEqual("https://api.example/qa/auth", services["keycloak"]["environment"]["KC_HOSTNAME"])
        self.assertEqual("http://alb.internal/auth",
                         services["identity-service"]["environment"]["IDN_KEYCLOAK_BASE_URL"])

    def test_tenant_reaches_identity_through_the_load_balancer_once_it_exists(self):
        variables = platform(PUBLIC)
        environment = variables["services"]["tenant-service"]["environment"]
        self.assertEqual(
            ("http://alb.internal", "http://alb.internal/oauth2/jwks",
             variables["services"]["identity-service"]["environment"]["IDN_ISSUER"]),
            (environment["MENTORA_PERMISSIONS_IDENTITY_URL"], environment["TEN_IDENTITY_JWKS_URI"],
             environment["TEN_IDENTITY_ISSUER"]))
        self.assertIn("tenant-service", variables["alb_callers"])
        self.assertEqual(["identity-service"], platform()["alb_callers"])

    def test_the_routes_of_tenant_go_before_the_ones_of_identity(self):
        routes = platform(PUBLIC)["alb"]["routes"]
        self.assertLess(routes["tenant-service"]["priority"], routes["identity-service"]["priority"])
        # The module rejects a longer list when it plans, which terraform validate does not show.
        module = (deploy.TERRAFORM_ROOT / "modules/alb/variables.tf").read_text(encoding="utf-8")
        limit = int(re.search(r"length\(service\.path_patterns\) <= (\d+)", module).group(1))
        for name, route in routes.items():
            with self.subTest(service=name):
                self.assertLessEqual(len(route["path_patterns"]), limit)
        contract = (deploy.ROOT / "libs/contracts/openapi/tenant-service.yaml").read_text(
            encoding="utf-8")
        for path in re.findall(r"^  (/v1/[^:]+):", contract, re.M):
            with self.subTest(path=path):
                self.assertTrue(any(
                    fnmatch.fnmatchcase(path, pattern)
                    for pattern in routes["tenant-service"]["path_patterns"]))

    def test_every_service_reaches_the_valkey_of_the_authorization_state(self):
        variables = platform(PUBLIC)
        self.assertEqual(variables["services"]["identity-service"]["secrets"]["IDN_VALKEY_URL"],
                         variables["services"]["tenant-service"]["secrets"]["TEN_VALKEY_URL"])
        self.assertEqual(variables["services"]["identity-service"]["secrets"]["IDN_VALKEY_URL"],
                         variables["services"]["audit-service"]["secrets"]["AUD_VALKEY_URL"])
        for name in ("identity-valkey", "tenant-valkey", "audit-valkey"):
            self.assertEqual("sg-valkey", variables["data_connections"][name]["security_group_id"])

    def test_a_sign_in_returns_to_the_web_or_to_the_mobile_application(self):
        environment = platform(PUBLIC)["services"]["identity-service"]["environment"]
        self.assertEqual("https://api.example/qa/web/callback,mentorapredict://callback",
                         environment["IDN_SIGN_IN_RETURN_URLS"])

    def test_the_administrator_signs_in_with_a_password_alone(self):
        # Temporary, until MPC-84 adds the second factor.
        environment = platform(PUBLIC)["services"]["identity-service"]["environment"]
        self.assertEqual("true", environment["IDN_ADMIN_PASSWORD_SIGN_IN"])

    def test_variables_match_the_ones_of_the_manual_guide(self):
        # The guide fills 60-platform from this file: a variable added to one must reach the other.
        example = (deploy.TERRAFORM_ROOT / "compositions/60-platform/qa.tfvars.example").read_text(
            encoding="utf-8")
        written = set(re.findall(r"^\s+((?:IDN|TEN|AUD|DB|KC|MENTORA|SPRING|EUREKA)_[A-Z_]+)\s*=", example,
                                 re.M))
        services = platform(PUBLIC)["services"]
        generated = {name for service in services.values()
                     for group in ("environment", "secrets") for name in service[group]}
        self.assertEqual(written, generated)

    def test_audit_has_its_routes_its_database_and_its_keys(self):
        variables = platform(PUBLIC)
        routes = variables["alb"]["routes"]
        self.assertLess(routes["audit-service"]["priority"], routes["identity-service"]["priority"])
        contract = (deploy.ROOT / "libs/contracts/openapi/audit-service.yaml").read_text(
            encoding="utf-8")
        for path in re.findall(r"^  (/v1/[^:{]+)", contract, re.MULTILINE):
            with self.subTest(path=path):
                self.assertTrue(any(fnmatch.fnmatch(path, pattern)
                                    for pattern in routes["audit-service"]["path_patterns"]))
        service = variables["services"]["audit-service"]
        self.assertEqual("http://alb.internal/oauth2/jwks",
                         service["environment"]["AUD_IDENTITY_JWKS_URI"])
        # Without it the denials of each user are not asked for.
        self.assertEqual("http://alb.internal",
                         service["environment"]["MENTORA_PERMISSIONS_IDENTITY_URL"])
        self.assertEqual({"DB_PASSWORD", "DB_MIGRATION_PASSWORD", "AUD_SIGNING_KEY",
                          "AUD_SIGNING_PUBLIC_KEY", "AUD_VALKEY_URL"}, set(service["secrets"]))
        self.assertEqual("sg-aud",
                         variables["data_connections"]["audit-database"]["security_group_id"])

    def test_the_services_register_only_once_there_is_a_registry(self):
        registry = "http://nlb.internal:8761/eureka/"
        without = platform(PUBLIC)["services"]
        connected = platform(PUBLIC, eureka=registry)["services"]
        for name in layers.EVENT_SERVICES:
            with self.subTest(service=name):
                self.assertEqual("false", without[name]["environment"]["EUREKA_ENABLED"])
                environment = connected[name]["environment"]
                self.assertEqual(("true", registry),
                                 (environment["EUREKA_ENABLED"], environment["EUREKA_URL"]))
        self.assertNotIn("EUREKA_ENABLED", connected["keycloak"]["environment"])

    def test_the_events_are_on_only_once_there_is_a_broker(self):
        without = platform(PUBLIC)["services"]
        connected = platform(PUBLIC, kafka=KAFKA)["services"]
        for name, prefix in layers.EVENT_SERVICES.items():
            with self.subTest(service=name):
                self.assertNotIn(f"{prefix}_EVENTS_ENABLED", without[name]["environment"])
                environment = connected[name]["environment"]
                self.assertEqual(("true", KAFKA), (environment[f"{prefix}_EVENTS_ENABLED"],
                                                   environment[f"{prefix}_KAFKA_BOOTSTRAP_SERVERS"]))
        clients = layers.brokers(
            settings(), NET, {"cluster_name": "c", "task_security_group_ids": Secrets(
                {name: f"sg-{name}" for name in layers.EVENT_SERVICES})},
            "image", Secrets())["client_security_group_ids"]
        self.assertEqual(set(layers.EVENT_SERVICES), set(clients))

    def test_the_invitation_notices_are_on_only_once_there_is_a_broker(self):
        without = platform(PUBLIC)["services"]["identity-service"]
        self.assertNotIn("IDN_NOTICES_ENABLED", without["environment"])
        self.assertNotIn("IDN_RABBITMQ_PASSWORD", without["secrets"])
        connected = platform(PUBLIC, rabbitmq="brokers.internal:5672")["services"]
        identity = connected["identity-service"]
        self.assertEqual(("true", "brokers.internal", "5672"), tuple(
            identity["environment"][name]
            for name in ("IDN_NOTICES_ENABLED", "IDN_RABBITMQ_HOST", "IDN_RABBITMQ_PORT")))
        secrets = Secrets()
        self.assertEqual(
            (secrets["rabbitmq_user"], secrets["rabbitmq_password"]),
            (identity["secrets"]["IDN_RABBITMQ_USERNAME"],
             identity["secrets"]["IDN_RABBITMQ_PASSWORD"]))
        # Only identity-service publishes them.
        for name in ("tenant-service", "audit-service"):
            self.assertNotIn("IDN_RABBITMQ_HOST", connected[name]["environment"])

    def test_the_database_of_audit_has_one_name_everywhere(self):
        name = deploy.layers.AUDIT_DATABASE
        for path, text in (
                ("compositions/63-audit-data/main.tf", f'database_name   = "{name}"'),
                ("compositions/60-platform/qa.tfvars.example", f":5432/{name}?"),
                ("scripts/sql/audit-roles.sql", f"ON DATABASE {name} TO"),
                ("scripts/qa-audit-database.ps1", f'$sql "{name}"')):
            with self.subTest(path=path):
                self.assertIn(text, (deploy.TERRAFORM_ROOT / path).read_text(encoding="utf-8"))

    def test_production_has_aurora_replicas_and_a_cluster_of_keycloak(self):
        data = layers.identity_data(settings("prod"), NET, BASTION)
        self.assertEqual(("aurora", 2, "produccion"),
                         (data["database_engine"], data["valkey_nodes"], data["environment"]))
        keycloak = platform(PUBLIC, "prod")["services"]["keycloak"]
        self.assertEqual((2, [7800, 57800]), (keycloak["desired_count"], keycloak["cluster_ports"]))
        self.assertEqual(2, len(layers.network(settings("prod"))["zonas"]))

    def test_only_production_replicates_the_brokers(self):
        for name, nodes in (("qa", 1), ("prod", 3)):
            with self.subTest(name=name):
                variables = layers.brokers(settings(name), NET,
                                           {"cluster_name": "c",
                                            "task_security_group_ids": {"identity-service": "sg"}},
                                           "image", Secrets())
                self.assertEqual((nodes, nodes),
                                 (variables["kafka"]["nodes"], variables["rabbitmq"]["nodes"]))
                self.assertEqual(name == "prod", "cookie_secret_arn" in variables["rabbitmq"])

    def test_every_layer_has_its_state_key(self):
        for layer, key in layers.STATE_KEYS.items():
            example = (deploy.TERRAFORM_ROOT / "compositions" / layer / "backend.hcl.example")
            # 57-connectivity has no example file.
            if example.is_file():
                self.assertIn(f'"{key}"', example.read_text(encoding="utf-8"), layer)

    def test_every_layer_declares_the_backend_that_keeps_its_state(self):
        # Without the block, init ignores the settings of the bucket and the state stays in the
        # folder of the layer: the next runner would not find it and would create everything again.
        for layer in layers.STATE_KEYS:
            with self.subTest(layer=layer):
                files = (deploy.TERRAFORM_ROOT / "compositions" / layer).glob("*.tf")
                self.assertTrue(any('backend "s3"' in f.read_text(encoding="utf-8") for f in files))

    def test_the_locks_accept_the_providers_of_linux_and_windows(self):
        # The script reads the locks and never writes them. One checksum per platform is needed,
        # or Terraform rejects the provider it has just installed.
        for layer in deploy.layers.STATE_KEYS:
            lock = deploy.TERRAFORM_ROOT / "compositions" / layer / ".terraform.lock.hcl"
            if lock.is_file():
                with self.subTest(layer=layer):
                    self.assertGreaterEqual(lock.read_text(encoding="utf-8").count('"h1:'), 2)

    def test_the_database_of_identity_has_one_name_that_rds_accepts(self):
        name = deploy.layers.IDENTITY_DATABASE
        self.assertNotEqual("identity", name)
        for path, text in (
                ("compositions/66-identity-data/main.tf", f'database_name   = "{name}"'),
                ("compositions/60-platform/qa.tfvars.example", f":5432/{name}?"),
                ("scripts/sql/identity-roles.sql", f"ON DATABASE {name} TO"),
                ("scripts/qa-common.ps1", f'$Database = "{name}"')):
            with self.subTest(path=path):
                self.assertIn(text, (deploy.TERRAFORM_ROOT / path).read_text(encoding="utf-8"))

    def test_the_database_of_tenant_has_one_name_everywhere(self):
        name = deploy.layers.TENANT_DATABASE
        for path, text in (
                ("compositions/64-tenant-data/main.tf", f'database_name   = "{name}"'),
                ("compositions/60-platform/qa.tfvars.example", f":5432/{name}?"),
                ("scripts/sql/tenant-roles.sql", f"ON DATABASE {name} TO"),
                ("scripts/qa-tenant-database.ps1", f'$sql "{name}"')):
            with self.subTest(path=path):
                self.assertIn(text, (deploy.TERRAFORM_ROOT / path).read_text(encoding="utf-8"))


def regional(name, region):
    return layers.Settings(name=name, account=ACCOUNT, region=region, bucket="state",
                           web_bucket="web")


class IdentityCapacityTest(unittest.TestCase):
    def test_identity_gets_two_vcpu_for_the_password_hashing(self):
        for name in ("qa", "prod"):
            with self.subTest(name=name):
                service = layers.identity_service(settings(name), "image", IDENTITY, Secrets())
                self.assertEqual((2048, 4096), (service["cpu"], service["memory"]))


class LogsBucketTest(unittest.TestCase):
    def test_the_load_balancer_can_write_to_a_private_bucket(self):
        documents = {}
        cloud = mock.Mock()
        cloud.settings = settings()
        cloud.find.return_value = "found"
        cloud.document.side_effect = lambda name, value: documents.setdefault(name, value) and name

        deploy.ensure_logs_bucket(cloud)

        bucket = cloud.settings.logs_bucket
        self.assertEqual(bucket, platform()["alb"]["access_logs_bucket"])
        delivery, tls = documents["logs-policy.json"]["Statement"]
        self.assertEqual({"Service": "logdelivery.elasticloadbalancing.amazonaws.com"},
                         delivery["Principal"])
        self.assertEqual(f"arn:aws:s3:::{bucket}/AWSLogs/{ACCOUNT}/*", delivery["Resource"])
        self.assertEqual("Deny", tls["Effect"])
        rule = documents["logs-encryption.json"]["Rules"][0]
        self.assertEqual("AES256", rule["ApplyServerSideEncryptionByDefault"]["SSEAlgorithm"])
        lifecycle = documents["logs-lifecycle.json"]["Rules"][0]
        self.assertEqual(("Enabled", {"Days": 30}), (lifecycle["Status"], lifecycle["Expiration"]))
        actions = [call.args[1] for call in cloud.aws.call_args_list]
        self.assertEqual(["put-public-access-block", "put-bucket-encryption",
                          "put-bucket-lifecycle-configuration", "put-bucket-policy"], actions)


class LoadTestAccountTest(unittest.TestCase):
    def identity(self, name, secrets):
        return layers.identity_service(settings(name), "image", IDENTITY, secrets)

    def with_password(self):
        secrets = Secrets()
        secrets["IDN_LOAD_TEST_PASSWORD"] = "arn:load"
        return secrets

    def test_both_environments_receive_the_account_when_there_is_a_password(self):
        for name in ("qa", "prod"):
            with self.subTest(name=name):
                service = self.identity(name, self.with_password())
                self.assertEqual("pruebascarga", service["environment"]["IDN_LOAD_TEST_USERNAME"])
                self.assertEqual("arn:load", service["secrets"]["IDN_LOAD_TEST_PASSWORD"])

    def test_without_a_password_there_is_no_account(self):
        for name in ("qa", "prod"):
            with self.subTest(name=name):
                environment = self.identity(name, Secrets())["environment"]
                self.assertNotIn("IDN_LOAD_TEST_USERNAME", environment)


class EurekaConfigurationTest(unittest.TestCase):
    """libs/discovery registers every service in Eureka at localhost unless told otherwise."""

    def test_identity_does_not_look_for_a_registry_that_this_layer_does_not_have(self):
        for name in ("qa", "prod"):
            with self.subTest(name=name):
                service = layers.identity_service(settings(name), "image", IDENTITY, Secrets())
                self.assertEqual("false", service["environment"]["EUREKA_ENABLED"])

    def test_module_c_uses_the_brokers_eureka_registry(self):
        net = {"vpc_id": "vpc", "vpc_cidr_block": "10.0.0.0/16",
               "subnet_ids_by_tier": {"aplicacion": ["subnet-a", "subnet-b"]}}
        cluster = {"cluster_name": "cluster", "cluster_arn": "arn:cluster",
                   "alb": {"dns_name": "alb.internal", "listener_arn": "arn:listener",
                           "security_group_id": "sg-alb"}}
        kafka = {"kafka_bootstrap_servers": "kafka:9092", "kafka_security_group_id": "sg-kafka",
                 "nlb_security_group_id": "sg-brokers",
                 "eureka_url": "http://brokers.internal:8761/eureka/"}
        images = {service["service"]: "image" for service in layers.MODULE_C.values()}
        config = layers.module_c_ecs(settings("qa"), net, cluster, kafka, images, {"valkey_secret_arn": "arn:valkey", "valkey_security_group_id": "sg-valkey"})
        self.assertEqual("true", config["common_environment"]["EUREKA_ENABLED"])
        self.assertEqual(kafka["eureka_url"], config["common_environment"]["EUREKA_URL"])
        self.assertEqual("sg-brokers", config["eureka_security_group_id"])
        self.assertEqual(8761, config["eureka_port"])


class ServiceNamesTest(unittest.TestCase):
    """The ECS services carry the prefix of the environment; the images are named by container."""

    class Cloud:
        def __init__(self, rollouts=("COMPLETED",)):
            self.asked = []
            self.rollouts = list(rollouts)
            self.polls = 0

        def aws(self, *args):
            if args[1] == "describe-services":
                services = []
                for token in args[args.index("--services") + 1:]:
                    if token.startswith("--"):
                        break
                    services.append(token)
                if "--query" in args:
                    self.asked.extend(services)
                    return "task-definition"
                rollout = self.rollouts[min(self.polls, len(self.rollouts) - 1)]
                self.polls += 1
                return json.dumps({"services": [
                    {"status": "ACTIVE", "desiredCount": 1, "runningCount": 1, "pendingCount": 0,
                     "deployments": [{"status": "PRIMARY", "rolloutState": rollout}]}
                    for _ in services], "failures": []})
            if args[1] == "describe-task-definition":
                return "image"
            if args[1] == "list-services":
                return "arn:service"
            raise AssertionError(args)

    def test_the_running_image_is_read_from_the_service_with_the_prefix(self):
        names = {name: {"name": f"mp-stg-use1-{name}"} for name in (
            "identity-service", "tenant-service", "audit-service", "keycloak")}
        expected = {service["name"]: "image" for service in names.values()}
        cloud = self.Cloud()
        deploy.wait_for_services(cloud, "cluster", expected)
        self.assertEqual([f"mp-stg-use1-{name}" for name in names], cloud.asked)

    def test_waits_until_every_deployment_is_completed(self):
        expected = {"mp-stg-use1-identity-service": "image"}
        cloud = self.Cloud(rollouts=("IN_PROGRESS", "COMPLETED"))
        with mock.patch.object(deploy.time, "sleep") as sleep:
            deploy.wait_for_services(cloud, "cluster", expected)
        self.assertEqual(2, cloud.polls)
        self.assertEqual(1, sleep.call_count)
        self.assertEqual(["mp-stg-use1-identity-service"], cloud.asked)


class FakeCloud:
    """Answers the questions of a recovery."""

    def __init__(self, secrets=(), points=()):
        self.settings = regional("prod", "us-west-2")
        self.known = set(secrets)
        self.points = list(points)
        self.asked = []

    def secret_arn(self, name):
        return f"arn:{name}" if name in self.known else ""

    def secret(self, name, make):
        self.asked.append(name)
        return f"arn:{name}"

    def aws(self, *args):
        self.asked.append(args[:2])
        return json.dumps({"RecoveryPoints": self.points})


def point(database, day, status="COMPLETED"):
    return {"Status": status, "CreationDate": f"2026-12-{day:02}T05:00:00+00:00",
            "ResourceArn": f"arn:aws:rds:us-east-1:{ACCOUNT}{layers.DATABASES[database]}",
            "RecoveryPointArn": f"arn:copy:{database}:{day}"}


class RecoveryTest(unittest.TestCase):
    secrets = [f"mp-prod/{name}" for name in deploy.SECRET_NAMES]

    def test_only_production_in_the_primary_region_copies_to_the_other(self):
        data = ["arn:a"]
        primary = regional("prod", "us-east-1")
        self.assertEqual("us-west-2", layers.backups(primary, data)["copy_region"])
        self.assertEqual({"region": "us-west-2", "registry_id": ACCOUNT},
                         layers.shared(primary, [])["replication_destination"])
        for settings_ in (regional("qa", "us-east-1"), regional("prod", "us-west-2")):
            with self.subTest(name=settings_.name, region=settings_.region):
                self.assertNotIn("copy_region", layers.backups(settings_, data))
                self.assertNotIn("replication_destination", layers.shared(settings_, []))

    def test_a_restore_is_only_for_production_in_the_recovery_region(self):
        env = {"RESTAURAR_RESPALDOS": "true"}
        self.assertTrue(deploy.restoring(env, regional("prod", "us-west-2")))
        self.assertFalse(deploy.restoring({}, regional("prod", "us-west-2")))
        for settings_ in (regional("prod", "us-east-1"), regional("qa", "us-west-2")):
            with self.assertRaises(deploy.DeployError):
                deploy.restoring(env, settings_)

    def test_takes_the_newest_finished_copy_of_each_database(self):
        points = [point(name, day) for name in layers.DATABASES for day in (3, 7)]
        points.append(point("identity", 8, status="PARTIAL"))
        with mock.patch.object(deploy, "say"):
            chosen = deploy.latest_backups(FakeCloud(self.secrets, points))
        self.assertEqual({name: f"arn:copy:{name}:7" for name in layers.DATABASES}, chosen)

    def test_does_not_restore_without_every_backup_and_secret(self):
        incomplete = [point("identity", 7), point("keycloak", 7), point("tenant", 7),
                      point("audit", 7)]
        with mock.patch.object(deploy, "say"), self.assertRaisesRegex(deploy.DeployError, "n8n"):
            deploy.latest_backups(FakeCloud(self.secrets, incomplete))
        with self.assertRaisesRegex(deploy.DeployError, "signing-key"):
            deploy.latest_backups(FakeCloud(self.secrets[1:], incomplete))

    def test_every_secret_of_an_environment_is_one_a_recovery_asks_for(self):
        cloud = FakeCloud()
        cloud.settings = regional("prod", "us-east-1")
        cloud.hide = lambda value: value
        cloud.read_secret = lambda arn: "value"
        cloud.write_secret = lambda name, value, arn="": f"arn:{name}"
        deploy.ensure_secrets(cloud, {})
        self.assertEqual(set(self.secrets), set(cloud.asked))

    def test_a_restored_realm_returns_to_the_new_address(self):
        sent = []

        def send(url, method="GET", **kwargs):
            sent.append((method, url, kwargs.get("body")))
            if url.endswith("/token"):
                return {"access_token": "t"}
            return [{"id": "1"}] if "?clientId=" in url else {}
        deploy.set_redirect_uri("secret", "http://kc/auth", "https://new/callback", send)
        self.assertEqual(("PUT", "http://kc/auth/admin/realms/mentora/clients/1",
                          {"clientId": "identity-service",
                           "redirectUris": ["https://new/callback"]}), sent[-1])


class PublicCheckTest(unittest.TestCase):
    def test_asks_for_addresses_the_gateway_publishes(self):
        asked = []
        with mock.patch.object(deploy, "request", side_effect=asked.append), \
                mock.patch.object(deploy, "until", side_effect=lambda *args: args[1]()), \
                mock.patch.object(deploy, "say"):
            deploy.check_public_api("https://api.example.test/qa")
        self.assertEqual(
            ["https://api.example.test/qa/v1/login-methods",
             "https://api.example.test/qa/auth/realms/mentora/.well-known/openid-configuration"],
            asked)


class ProgressTest(unittest.TestCase):
    def test_shows_each_resource_without_its_identifiers(self):
        for line, shown in (
                ("module.db.aws_db_instance.this[0]: Creating...",
                 "module.db.aws_db_instance.this[0]: Creating..."),
                ("aws_vpc.this: Creation complete after 1m5s [id=vpc-0abc]",
                 "aws_vpc.this: Creation complete after 1m5s"),
                ("aws_security_group.a: Destroying... [id=sg-0abc]",
                 "aws_security_group.a: Destroying..."),
                ("aws_db_instance.a: Still creating... [05m00s elapsed]",
                 "aws_db_instance.a: Still creating... 05m00s"),
                ("aws_db_instance.a: Still creating... [05m10s elapsed]", None),
                ("aws_vpc.this: Refreshing state... [id=vpc-0abc]", None),
                ('url = "https://abc123.execute-api.us-east-1.amazonaws.com/qa"', None),
                ("Apply complete! Resources: 3 added, 0 changed, 0 destroyed.",
                 "Apply complete! Resources: 3 added, 0 changed, 0 destroyed.")):
            with self.subTest(line=line):
                self.assertEqual(shown, deploy.progress_of(line))

    def test_a_command_can_be_followed_line_by_line(self):
        lines = []
        result = deploy.run([sys.executable, "-c", "print('one'); print('two')"],
                            on_line=lines.append)
        self.assertEqual((0, ["one", "two"]), (result.returncode, lines))


class GuardTest(unittest.TestCase):
    def plan(self, kind, actions):
        return {"resource_changes": [{"address": f"{kind}.this", "type": kind,
                                      "change": {"actions": actions}}]}

    def test_never_destroys_or_replaces_data(self):
        for actions in (["delete"], ["delete", "create"], ["create", "delete"]):
            with self.subTest(actions=actions), self.assertRaises(deploy.DeployError):
                deploy.check_plan("66-identity-data", self.plan("aws_db_instance", actions))

    def test_allows_updates_and_replacing_what_holds_nothing(self):
        deploy.check_plan("66-identity-data", self.plan("aws_db_instance", ["update"]))
        deploy.check_plan("57-connectivity", self.plan("aws_instance", ["delete", "create"]))


class ImagesTest(unittest.TestCase):
    DETAILS = [
        {"imageDigest": "old", "imagePushedAt": "2026-01-01", "imageTags": ["sha-aaaaaaa"]},
        {"imageDigest": "new", "imagePushedAt": "2026-02-01", "imageTags": ["sha-bbbbbbb"]},
        {"imageDigest": "other", "imagePushedAt": "2026-03-01", "imageTags": ["sha-ccccccc", "v1"]},
    ]

    def found(self, running=""):
        return deploy.built_from_this_code(self.DETAILS, "keycloak", running,
                                           matches=lambda commit, _: commit != "ccccccc")

    def test_takes_the_newest_image_of_this_code(self):
        self.assertEqual(("new", "sha-bbbbbbb"), self.found())

    def test_keeps_the_running_one_while_its_code_is_the_same(self):
        self.assertEqual(("old", "sha-aaaaaaa"), self.found("old"))
        self.assertEqual(("new", "sha-bbbbbbb"), self.found("other"))

    def test_has_nothing_when_no_image_is_of_this_code(self):
        self.assertIsNone(deploy.built_from_this_code(
            self.DETAILS, "keycloak", matches=lambda *_: False))


class MissingImagesTest(unittest.TestCase):
    """The CD builds only the images that a laboratory does not have for this code."""

    def cloud(self, repositories):
        """A cloud whose ECR holds `repositories`: service -> list of image details, or None."""
        cloud = deploy.Cloud(settings(), Path("."), runner=lambda *a, **k: None)
        asked = []

        def find(*args):
            asked.append(args[args.index("--repository-name") + 1])
            details = repositories.get(args[args.index("--repository-name") + 1])
            return None if details is None else json.dumps({"imageDetails": details})

        cloud.find = find
        cloud.asked = asked
        return cloud

    def image(self, commit="aaaaaaa"):
        return [{"imageDigest": "sha256:1", "imagePushedAt": "2026-01-01",
                 "imageTags": [f"sha-{commit}"]}]

    def missing(self, repositories, candidates, module_b=False, same=True):
        cloud = self.cloud(repositories)
        lacking = deploy.missing_images(cloud, candidates, module_b, matches=lambda *_: same)
        return lacking, cloud.asked

    def test_an_image_of_this_code_is_not_built_again(self):
        lacking, _ = self.missing({"identity-service": self.image()}, ["identity-service"])
        self.assertEqual([], lacking)

    def test_an_image_of_other_code_is_built(self):
        lacking, _ = self.missing({"identity-service": self.image()}, ["identity-service"],
                                  same=False)
        self.assertEqual(["identity-service"], lacking)

    def test_a_repository_that_does_not_exist_yet_is_built(self):
        lacking, _ = self.missing({}, ["identity-service", "keycloak"])
        self.assertEqual(["identity-service", "keycloak"], lacking)

    def test_a_repository_without_images_is_built(self):
        lacking, _ = self.missing({"eureka-server": []}, ["eureka-server"])
        self.assertEqual(["eureka-server"], lacking)

    def test_only_the_missing_ones_are_reported(self):
        lacking, _ = self.missing({"identity-service": self.image(), "keycloak": []},
                                  ["identity-service", "keycloak"])
        self.assertEqual(["keycloak"], lacking)

    def test_module_b_is_not_asked_for_while_it_is_off_in_the_laboratory(self):
        lacking, asked = self.missing({}, ["people-service", "identity-service"])
        self.assertEqual((["identity-service"], ["identity-service"]), (lacking, asked))
        lacking, _ = self.missing({}, ["people-service"], module_b=True)
        self.assertEqual(["people-service"], lacking)

    def test_a_service_whose_sources_are_unknown_is_built(self):
        lacking, asked = self.missing({}, ["unregistered-service"])
        self.assertEqual((["unregistered-service"], []), (lacking, asked))


class ReportMissingImagesTest(unittest.TestCase):
    def report(self, cloud, env):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "nested" / "missing.A.json"
            deploy.report_missing_images(cloud, {**env, "MISSING_IMAGES_FILE": str(path)})
            return json.loads(path.read_text(encoding="utf-8"))

    def test_it_writes_what_the_laboratory_lacks(self):
        cloud = deploy.Cloud(settings(), Path("."), runner=lambda *a, **k: None)
        with mock.patch.object(deploy, "missing_images", return_value=["keycloak"]) as ask:
            written = self.report(cloud, {"CANDIDATES": '["identity-service","keycloak"]'})
        self.assertEqual(["keycloak"], written)
        self.assertEqual((["identity-service", "keycloak"], False), ask.call_args.args[1:])

    def test_when_ecr_cannot_be_asked_every_image_is_built(self):
        cloud = deploy.Cloud(settings(), Path("."), runner=lambda *a, **k: None)
        with mock.patch.object(deploy, "missing_images", side_effect=deploy.DeployError("denied")):
            written = self.report(cloud, {
                "CANDIDATES": '["identity-service","people-service","keycloak"]'})
        self.assertEqual(["identity-service", "keycloak"], written)

    def test_a_laboratory_that_is_off_answers_nothing(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "missing.A.json"
            env = {"ENTORNO": "qa", "CANDIDATES": '["keycloak"]', "MISSING_IMAGES_FILE": str(path)}
            with mock.patch.dict(os.environ, env, clear=True):
                self.assertEqual(0, deploy.main(["images"]))
            self.assertFalse(path.exists())


class AccountTest(unittest.TestCase):
    def cloud(self, answer):
        return deploy.Cloud(settings(), Path("."), runner=lambda *a, **k: answer)

    def test_an_environment_that_did_not_allow_it_is_left_alone(self):
        with self.assertRaises(deploy.Skipped):
            deploy.check_account({}, self.cloud(result(ACCOUNT)))

    def test_an_ended_session_is_skipped(self):
        with self.assertRaises(deploy.Skipped):
            deploy.check_account(ON, self.cloud(result(code=254, stderr="ExpiredToken")))

    def test_another_account_fails(self):
        with self.assertRaises(deploy.DeployError):
            deploy.check_account(ON, self.cloud(result("222222222222")))

    def test_errors_hide_the_account_and_the_secrets(self):
        cloud = self.cloud(result(code=1, stderr=f"arn::{ACCOUNT}: PASSWORD 'hunter2hunter2'"))
        cloud.hide("hunter2hunter2")
        with self.assertRaises(deploy.DeployError) as caught:
            cloud.aws("rds", "describe")
        self.assertNotIn(ACCOUNT, str(caught.exception))
        self.assertNotIn("hunter2", str(caught.exception))


class DeploymentEvidenceTest(unittest.TestCase):
    """Only a real deployment may lead to the tag of a version."""

    def run_apply(self, **patches):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "output.txt"
            output.write_text("", encoding="utf-8")
            with mock.patch.dict(os.environ, {"GITHUB_OUTPUT": str(output)}), \
                    mock.patch.multiple(deploy, settings_from=lambda env: settings(),
                                        ensure_state=mock.DEFAULT, **patches), \
                    mock.patch("builtins.print"):
                code = deploy.main(["apply"])
            return code, output.read_text(encoding="utf-8")

    def test_a_deployment_is_reported(self):
        code, output = self.run_apply(check_account=lambda *a: None,
                                      apply_environment=lambda *a: None)
        self.assertEqual((0, "deployed=true\n"), (code, output))

    def test_a_skipped_environment_reports_nothing(self):
        def skip(*arguments):
            raise deploy.Skipped("PERMITIR_DESPLIEGUE_AWS is not true.")

        self.assertEqual((0, ""), self.run_apply(check_account=skip, apply_environment=skip))

    def test_a_failed_deployment_reports_nothing(self):
        def fail(*arguments):
            raise deploy.DeployError("a layer failed")

        self.assertEqual((1, ""), self.run_apply(check_account=lambda *a: None,
                                                 apply_environment=fail))


class SecretsTest(unittest.TestCase):
    class Fake(deploy.Cloud):
        def __init__(self, work, existing):
            super().__init__(settings(), work)
            self.store = dict(existing)

        def secret_arn(self, name):
            return f"arn:{name}" if name in self.store else ""

        def write_secret(self, name, value, arn=""):
            self.store[name] = value
            return f"arn:{name}"

        def read_secret(self, arn):
            name = arn.removeprefix("arn:")
            return self.store.get(name, json.dumps({"url": "rediss://:x@valkey:6379"}))

        def command(self, args, what, stdin=None, env=None):
            return "PEM"

    def run_it(self, env, existing=()):
        cloud = self.Fake(Path("."), existing)
        return cloud, deploy.ensure_secrets(cloud, env)

    def test_the_first_run_needs_the_temporary_password(self):
        for env in ({}, {"FIRST_ADMINISTRATOR_PASSWORD": "short"}):
            with self.subTest(env=env), self.assertRaises(deploy.DeployError):
                self.run_it(env)

    def test_later_runs_keep_the_secrets_and_do_not_need_it(self):
        first, _ = self.run_it({"FIRST_ADMINISTRATOR_PASSWORD": "A-temporary-password"})
        again, secrets = self.run_it({}, first.store)
        self.assertEqual(first.store, again.store)
        self.assertEqual(secrets["MENTORA_IDENTITY_CLIENT_SECRET"], secrets["IDN_KEYCLOAK_CLIENT_SECRET"])

    def test_the_password_of_the_load_tests_is_kept_only_when_it_is_given(self):
        first = {"FIRST_ADMINISTRATOR_PASSWORD": "A-temporary-password"}
        _, without = self.run_it(first)
        self.assertNotIn("IDN_LOAD_TEST_PASSWORD", without)
        cloud, secrets = self.run_it({**first, "LOAD_TEST_PASSWORD": "A-lasting-password"})
        self.assertEqual("A-lasting-password",
                         cloud.store["mp-qa/identity-service/load-test-password"])
        self.assertIn("IDN_LOAD_TEST_PASSWORD", secrets)

    def test_a_password_of_the_load_tests_the_service_would_refuse_stops_the_run(self):
        for value in ("short", "x" * 129, "my-PruebasCarga-password"):
            with self.subTest(value=value[:20]), self.assertRaises(deploy.DeployError):
                self.run_it({"FIRST_ADMINISTRATOR_PASSWORD": "A-temporary-password",
                             "LOAD_TEST_PASSWORD": value})

    def test_a_changed_password_of_the_load_tests_is_reported(self):
        env = {"FIRST_ADMINISTRATOR_PASSWORD": "A-temporary-password",
               "LOAD_TEST_PASSWORD": "A-lasting-password"}
        first, _ = self.run_it(env)
        with mock.patch("builtins.print") as printed:
            again, _ = self.run_it({**env, "LOAD_TEST_PASSWORD": "Another-password-now"},
                                   first.store)
        self.assertEqual(first.store, again.store)
        lines = [call.args[0] for call in printed.call_args_list]
        self.assertTrue(any(line.startswith("::warning::LOAD_PASSWORD") for line in lines))


class OrderTest(unittest.TestCase):
    OUTPUTS = {
        "40-network": NET,
        "57-connectivity": BASTION,
        "66-identity-data": IDENTITY,
        "67-keycloak-data": KEYCLOAK,
        "64-tenant-data": TENANT,
        "63-audit-data": AUDIT,
        "60-platform": {"cluster_name": "cluster", "task_security_group_ids": Secrets(),
                        "services": {name: {"name": f"mp-stg-use1-{name}"} for name in (
                            "identity-service", "tenant-service", "audit-service", "keycloak")},
                        "alb": {"arn": "arn:alb", "dns_name": "alb.internal",
                                "listener_arn": "arn:listener",
                                "security_group_id": "sg-alb"}},
        "70-edge": PUBLIC,
        "62-brokers": {"kafka_bootstrap_servers": KAFKA, "rabbitmq_address": "brokers.internal:5672",
                       "nlb_security_group_id": "sg-brokers", "kafka_security_group_id": "sg-brokers",
                       "eureka_url": "http://brokers.internal:8761/eureka/"},
        "65-n8n": {},
        "68-backups": {},
        "80-modulo-c": {"rds_address": "rds.internal", "rds_port": 5432},
        "81-modulo-c-databases": {},
        "82-modulo-c-topics": {},
        "83-modulo-c-ecs": {"ecs_service_names": {
            "classroom-service": "mp-stg-use1-classroom-service",
            "attendance-service": "mp-stg-use1-attendance-service"}},
    }

    def applied(self, already=(), environment=None, restore=False, module_b_config=None):
        case = self
        self.variables = {}
        self.options = {}

        class Fake(deploy.Cloud):
            applied = []
            existing = set(already)

            def apply(self, layer, variables, **options):
                self.applied.append(layer + (" +keycloak" if "keycloak" in variables.get("services", {}) else ""))
                self.existing.add(layer)
                case.variables[layer] = variables
                case.options[layer] = options
                outputs = case.OUTPUTS[layer]
                if layer in ("63-audit-data", "64-tenant-data", "66-identity-data",
                             "67-keycloak-data", "65-n8n"):
                    outputs = outputs | {"database_arn": f"arn:{layer}"}
                return outputs

            def outputs(self, layer):
                return case.OUTPUTS[layer] if layer in self.existing else {}

        silenced = ["resolve_images", "running_images", "ensure_secrets", "ensure_web_bucket",
                    "ensure_logs_bucket", "replicate_secrets", "latest_backups",
                    "wait_for_bastion", "create_database_roles", "wait_for_services",
                    "check_institution_state", "configure_console", "check_public_api",
                    "check_module_c", "bastion_image", "verify_module_b_platform", "deploy_module_b"]
        with tempfile.TemporaryDirectory() as temp:
            # autospec: a call that the real function would refuse fails here too.
            with mock.patch.multiple(deploy, autospec=True,
                                     **{name: mock.DEFAULT for name in silenced}) as fakes, \
                    mock.patch.object(deploy, "tunnel",
                                      side_effect=lambda *args, **kwargs: contextlib.nullcontext()), \
                    mock.patch.object(deploy, "to_tunnel",
                                      return_value=(["--network", "host"], "127.0.0.1")):
                fakes["resolve_images"].return_value = IMAGES
                fakes["ensure_secrets"].return_value = Secrets()
                fakes["bastion_image"].return_value = "ami-1"
                fakes["latest_backups"].return_value = {name: f"arn:copy:{name}"
                                                        for name in layers.DATABASES}
                self.fakes = fakes
                with mock.patch.object(deploy.urllib.request, "urlopen") as download:
                    download.return_value.__enter__.return_value.read.return_value = b"PEM"
                    deploy.apply_environment(
                        Fake(environment or settings(), Path(temp)),
                        {"RESTAURAR_RESPALDOS": "true" if restore else ""}, module_b_config)
        return Fake.applied

    def test_enabled_b_is_dispatched_after_platform_verification(self):
        config = {"synthetic": True}
        self.applied(module_b_config=config)
        self.fakes["verify_module_b_platform"].assert_called_once()
        self.fakes["deploy_module_b"].assert_called_once()
        self.assertIs(self.fakes["deploy_module_b"].call_args.args[1], config)

    def test_the_gateway_of_a_published_environment_changes_after_the_new_services_are_stable(self):
        self.applied(already=("60-platform", "70-edge", "62-brokers"))
        self.assertEqual(2, self.fakes["wait_for_services"].call_count)
        before_the_gateway = self.fakes["wait_for_services"].call_args_list[0].args[2]
        self.assertEqual(IMAGES["identity-service"], before_the_gateway["mp-stg-use1-identity-service"])
        self.assertEqual(4, len(before_the_gateway))
        self.applied()
        self.assertEqual(1, self.fakes["wait_for_services"].call_count)

    def test_disabled_b_is_not_dispatched(self):
        self.applied()
        self.fakes["verify_module_b_platform"].assert_not_called()
        self.fakes["deploy_module_b"].assert_not_called()

    def test_a_first_start_goes_twice_through_the_platform(self):
        self.assertEqual(
            ["40-network", "57-connectivity", "66-identity-data", "67-keycloak-data",
             "64-tenant-data", "63-audit-data", "60-platform", "70-edge",
             "60-platform +keycloak", "70-edge", "62-brokers", "60-platform +keycloak", "65-n8n",
             "80-modulo-c", "81-modulo-c-databases", "82-modulo-c-topics", "83-modulo-c-ecs"],
            self.applied())
        services = self.variables["60-platform"]["services"]
        self.assertEqual(KAFKA, services["audit-service"]["environment"]["AUD_KAFKA_BOOTSTRAP_SERVERS"])
        self.assertEqual("brokers.internal",
                         services["identity-service"]["environment"]["IDN_RABBITMQ_HOST"])

    def test_module_c_follows_the_brokers_and_reaches_them_through_the_tunnel(self):
        self.applied()
        self.assertTrue(self.options["81-modulo-c-databases"]["network_host"])
        self.assertTrue(self.options["82-modulo-c-topics"]["network_host"])
        self.assertEqual({"kafka.internal": "127.0.0.1"},
                         self.options["82-modulo-c-topics"]["hosts"])
        self.assertEqual(KAFKA, self.variables["82-modulo-c-topics"]
                         ["kafka_bootstrap_brokers"])
        self.assertEqual(15432, self.variables["81-modulo-c-databases"]["database_port"])
        module_c = self.variables["83-modulo-c-ecs"]
        self.assertEqual(["AUL", "ATT"], module_c["enabled_services"])
        aul = module_c["service_profiles"]["AUL"]["environment"]
        self.assertNotIn("ATT_GRPC_HOST", aul)
        self.assertEqual("9095", aul["ATT_GRPC_PORT"])
        self.assertEqual("true", module_c["common_environment"]["EUREKA_ENABLED"])
        self.assertEqual("http://brokers.internal:8761/eureka/",
                         module_c["common_environment"]["EUREKA_URL"])
        self.assertEqual("sg-brokers", module_c["eureka_security_group_id"])
        self.assertEqual(8761, module_c["eureka_port"])

    def test_module_c_receives_every_variable_its_composition_requires(self):
        self.applied()
        composition = Path(__file__).parents[3] / "infra/terraform/compositions/83-modulo-c-ecs"
        blocks = re.findall(r'(?ms)^variable "(\w+)" \{(.*?)(?=^variable |\Z)',
                            (composition / "variables.tf").read_text(encoding="utf-8"))
        required = {name for name, body in blocks if not re.search(r"\bdefault\s*=", body)}
        self.assertIn("authorization_valkey_secret_arn", required)
        self.assertEqual(set(), required - set(self.variables["83-modulo-c-ecs"]))

    def test_module_c_opens_the_bastion_to_the_private_endpoints_it_tunnels(self):
        self.applied()
        self.assertEqual(["sg-bastion"],
                         self.variables["80-modulo-c"]["postgres_client_security_group_ids"])
        self.assertEqual("sg-bastion",
                         self.variables["62-brokers"]["client_security_group_ids"]["bastion"])

    def test_production_keeps_module_c_out_until_its_network_has_three_zones(self):
        applied = self.applied(environment=settings("prod"))
        self.assertNotIn("80-modulo-c", applied)
        self.assertEqual("68-backups", applied[-1])
        self.assertEqual(["arn:66-identity-data", "arn:67-keycloak-data", "arn:65-n8n",
                          "arn:64-tenant-data", "arn:63-audit-data"],
                         self.variables["68-backups"]["database_arns"])
        self.assertEqual("us-west-2", self.variables["68-backups"]["copy_region"])
        self.fakes["replicate_secrets"].assert_called_once()
        self.assertNotIn("database_snapshot_identifier", self.variables["66-identity-data"])

    def test_n8n_gets_the_way_to_the_brokers(self):
        self.applied()
        self.assertEqual("sg-brokers", self.variables["65-n8n"]["broker_security_group_id"])

    def test_a_recovery_creates_the_databases_from_their_copies(self):
        applied = self.applied(environment=regional("prod", "us-west-2"), restore=True)
        # The fake never gives the password of the administrator, so each database is applied twice.
        self.assertEqual(2, applied.count("66-identity-data"))
        self.assertEqual(
            ["arn:copy:identity", "arn:copy:keycloak", "arn:copy:n8n", "arn:copy:tenant",
             "arn:copy:audit"],
            [self.variables["66-identity-data"]["database_snapshot_identifier"],
             self.variables["67-keycloak-data"]["database_snapshot_identifier"],
             self.variables["65-n8n"]["db_snapshot_identifier"],
             self.variables["64-tenant-data"]["database_snapshot_identifier"],
             self.variables["63-audit-data"]["database_snapshot_identifier"]])
        self.fakes["replicate_secrets"].assert_not_called()
        self.assertNotIn("copy_region", self.variables["68-backups"])
        self.assertTrue(self.fakes["configure_console"].call_args.args[-1].endswith(
            "/v1/redirect-sign-ins/callback"))

    def test_later_runs_never_remove_keycloak_on_the_way(self):
        self.assertEqual(
            ["40-network", "57-connectivity", "66-identity-data", "67-keycloak-data",
             "64-tenant-data", "63-audit-data", "60-platform +keycloak", "70-edge", "62-brokers",
             "65-n8n", "80-modulo-c", "81-modulo-c-databases", "82-modulo-c-topics",
             "83-modulo-c-ecs"],
            self.applied(already=("60-platform", "70-edge", "62-brokers")))


class ConsoleTest(unittest.TestCase):
    ADDRESS = "http://localhost:8180/auth"

    def run_it(self, issuer):
        calls = []

        def send(url, method="GET", **extra):
            calls.append((method, url.removeprefix(self.ADDRESS)))
            if url.endswith("openid-configuration"):
                return {"issuer": issuer}
            return {"access_token": "token"}

        return deploy.set_console_address("secret", self.ADDRESS, send), calls

    def test_sets_the_address_of_the_tunnel_once(self):
        changed, calls = self.run_it("https://api.example/qa/auth/realms/master")
        self.assertTrue(changed)
        self.assertEqual(("PUT", "/admin/realms/master"), calls[-1])

    def test_does_not_sign_in_when_it_is_already_so(self):
        changed, calls = self.run_it(f"{self.ADDRESS}/realms/master")
        self.assertFalse(changed)
        self.assertEqual(1, len(calls))


if __name__ == "__main__":
    unittest.main()


class JobSummaryTest(unittest.TestCase):
    def test_a_fake_deployment_does_not_write_into_the_summary_of_the_job(self):
        with tempfile.TemporaryDirectory() as temp:
            summary = Path(temp) / "summary.md"
            result = subprocess.run(
                [sys.executable, "-m", "unittest",
                 "test_deploy_environment.OrderTest.test_a_first_start_goes_twice_through_the_platform"],
                cwd=Path(__file__).parent, capture_output=True, text=True,
                env={**os.environ, "GITHUB_STEP_SUMMARY": str(summary)})
            self.assertEqual(0, result.returncode, result.stderr)
            self.assertFalse(summary.exists() and summary.read_text(encoding="utf-8"))


class TerraformContainerTest(unittest.TestCase):
    def test_mounts_the_repository_so_compositions_read_contracts(self):
        calls = []

        def runner(args, **options):
            calls.append(args)
            return subprocess.CompletedProcess(args, 0, "{}", "")

        with tempfile.TemporaryDirectory() as temp:
            cloud = deploy.Cloud(settings(), Path(temp), runner=runner)
            cloud.terraform("80-modulo-c", "plan")
        command = calls[0]
        self.assertIn(f"{deploy.ROOT}:/repo", command)
        self.assertIn("/repo/infra/terraform/compositions/80-modulo-c", command)
        self.assertNotIn("/src", command)

