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
BASTION = {"security_group_id": "sg-bastion", "instance_ids": {"us-east-1a": "i-1"}}
PUBLIC = {"public_url": "https://api.example/qa", "origin": "https://api.example",
          "keycloak_url": "https://api.example/qa/auth"}
IMAGES = {name: f"registry/{name}@sha256:{'a' * 64}" for name in layers.IMAGE_SOURCES}


class Secrets(dict):
    def __missing__(self, name):
        return f"arn:{name}"


def platform(public=None, name="qa"):
    return layers.platform(settings(name), NET, BASTION, IDENTITY, KEYCLOAK, IMAGES, Secrets(),
                           public, "alb.internal" if public else None)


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
        written = set(re.findall(r"^\s+((?:IDN|DB|KC|MENTORA|SPRING)_[A-Z_]+)\s*=", example, re.M))
        services = platform(PUBLIC)["services"]
        generated = {name for service in services.values()
                     for group in ("environment", "secrets") for name in service[group]}
        self.assertEqual(written, generated)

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


def regional(name, region):
    return layers.Settings(name=name, account=ACCOUNT, region=region, bucket="state",
                           web_bucket="web")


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
        incomplete = [point("identity", 7), point("keycloak", 7)]
        with mock.patch.object(deploy, "say"), self.assertRaisesRegex(deploy.DeployError, "n8n"):
            deploy.latest_backups(FakeCloud(self.secrets, incomplete))
        with self.assertRaisesRegex(deploy.DeployError, "signing-key"):
            deploy.latest_backups(FakeCloud(self.secrets[1:], incomplete))

    def test_every_secret_of_an_environment_is_one_a_recovery_asks_for(self):
        cloud = FakeCloud()
        cloud.settings = regional("prod", "us-east-1")
        cloud.hide = lambda value: value
        cloud.read_secret = lambda arn: json.dumps({"url": "rediss://x"})
        cloud.aws = lambda *args: "key"
        cloud.write_secret = lambda name, value, arn="": f"arn:{name}"
        deploy.ensure_secrets(cloud, {}, "arn:valkey")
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

        def aws(self, *args):
            return "key-id" if args[1] == "get-api-keys" else "key-value"

        def command(self, args, what, stdin=None, env=None):
            return "PEM"

    def run_it(self, env, existing=()):
        cloud = self.Fake(Path("."), existing)
        return cloud, deploy.ensure_secrets(cloud, env, "arn:valkey")

    def test_the_first_run_needs_the_temporary_password(self):
        for env in ({}, {"FIRST_ADMINISTRATOR_PASSWORD": "short"}):
            with self.subTest(env=env), self.assertRaises(deploy.DeployError):
                self.run_it(env)

    def test_later_runs_keep_the_secrets_and_do_not_need_it(self):
        first, _ = self.run_it({"FIRST_ADMINISTRATOR_PASSWORD": "A-temporary-password"})
        again, (secrets, key_id) = self.run_it({}, first.store)
        self.assertEqual(first.store, again.store)
        self.assertEqual("key-id", key_id)
        self.assertEqual(secrets["MENTORA_IDENTITY_CLIENT_SECRET"], secrets["IDN_KEYCLOAK_CLIENT_SECRET"])

    def test_the_password_of_the_load_tests_is_kept_only_when_it_is_given(self):
        first = {"FIRST_ADMINISTRATOR_PASSWORD": "A-temporary-password"}
        _, (without, _) = self.run_it(first)
        self.assertNotIn("IDN_LOAD_TEST_PASSWORD", without)
        cloud, (secrets, _) = self.run_it({**first, "LOAD_TEST_PASSWORD": "A-lasting-password"})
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
        "60-platform": {"cluster_name": "cluster", "task_security_group_ids": Secrets(),
                        "alb": {"arn": "arn:alb", "dns_name": "alb.internal",
                                "listener_arn": "arn:listener",
                                "security_group_id": "sg-alb"}},
        "70-edge": PUBLIC,
        "62-brokers": {"kafka_bootstrap_servers": "nlb.internal:9092",
                       "kafka_security_group_id": "sg-kafka"},
        "65-n8n": {},
        "68-backups": {},
        "80-modulo-c": {"rds_address": "rds.internal", "rds_port": 5432},
        "81-modulo-c-databases": {},
        "82-modulo-c-topics": {},
        "83-modulo-c-ecs": {"ecs_service_names": {
            "classroom-service": "mp-stg-use1-classroom-service",
            "attendance-service": "mp-stg-use1-attendance-service"}},
    }

    def applied(self, already=(), environment=None, restore=False):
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
                if layer in ("66-identity-data", "67-keycloak-data", "65-n8n"):
                    outputs = outputs | {"database_arn": f"arn:{layer}"}
                return outputs

            def outputs(self, layer):
                return case.OUTPUTS[layer] if layer in self.existing else {}

        silenced = ["resolve_images", "running_images", "ensure_secrets", "ensure_web_bucket",
                    "replicate_secrets", "latest_backups",
                    "wait_for_bastion", "create_database_roles", "wait_for_services",
                    "load_institution_state", "configure_console", "check_public_api",
                    "check_module_c", "bastion_image"]
        with tempfile.TemporaryDirectory() as temp:
            package = Path(temp) / "package.zip"
            package.write_bytes(b"zip")
            with mock.patch.multiple(deploy, **{name: mock.DEFAULT for name in silenced}) as fakes, \
                    mock.patch.object(deploy, "tunnel",
                                      side_effect=lambda *args, **kwargs: contextlib.nullcontext()), \
                    mock.patch.object(deploy, "to_tunnel",
                                      return_value=(["--network", "host"], "127.0.0.1")):
                fakes["resolve_images"].return_value = IMAGES
                fakes["ensure_secrets"].return_value = (Secrets(), "key-id")
                fakes["bastion_image"].return_value = "ami-1"
                fakes["latest_backups"].return_value = {name: f"arn:copy:{name}"
                                                        for name in layers.DATABASES}
                self.fakes = fakes
                with mock.patch.object(deploy.urllib.request, "urlopen") as download:
                    download.return_value.__enter__.return_value.read.return_value = b"PEM"
                    deploy.apply_environment(
                        Fake(environment or settings(), Path(temp)),
                        {"AUTHORIZER_PACKAGE": str(package),
                         "RESTAURAR_RESPALDOS": "true" if restore else ""})
        return Fake.applied

    def test_a_first_start_goes_twice_through_the_platform(self):
        self.assertEqual(
            ["40-network", "57-connectivity", "66-identity-data", "67-keycloak-data",
             "60-platform", "70-edge", "60-platform +keycloak", "70-edge", "62-brokers", "65-n8n",
             "80-modulo-c", "81-modulo-c-databases", "82-modulo-c-topics", "83-modulo-c-ecs"],
            self.applied())

    def test_module_c_follows_the_brokers_and_reaches_them_through_the_tunnel(self):
        self.applied()
        self.assertTrue(self.options["81-modulo-c-databases"]["network_host"])
        self.assertTrue(self.options["82-modulo-c-topics"]["network_host"])
        self.assertEqual({"nlb.internal": "127.0.0.1"},
                         self.options["82-modulo-c-topics"]["hosts"])
        self.assertEqual("nlb.internal:9092", self.variables["82-modulo-c-topics"]
                         ["kafka_bootstrap_brokers"])
        self.assertEqual(15432, self.variables["81-modulo-c-databases"]["database_port"])
        self.assertEqual(["AUL", "ATT"], self.variables["83-modulo-c-ecs"]["enabled_services"])
        self.assertEqual("attendance-service-grpc", self.variables["83-modulo-c-ecs"]
                         ["service_profiles"]["AUL"]["environment"]["ATT_GRPC_HOST"])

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
        self.assertEqual(["arn:66-identity-data", "arn:67-keycloak-data", "arn:65-n8n"],
                         self.variables["68-backups"]["database_arns"])
        self.assertEqual("us-west-2", self.variables["68-backups"]["copy_region"])
        self.fakes["replicate_secrets"].assert_called_once()
        self.assertNotIn("database_snapshot_identifier", self.variables["66-identity-data"])

    def test_a_recovery_creates_the_databases_from_their_copies(self):
        applied = self.applied(environment=regional("prod", "us-west-2"), restore=True)
        # The fake never gives the password of the administrator, so each database is applied twice.
        self.assertEqual(2, applied.count("66-identity-data"))
        self.assertEqual(
            ["arn:copy:identity", "arn:copy:keycloak", "arn:copy:n8n"],
            [self.variables["66-identity-data"]["database_snapshot_identifier"],
             self.variables["67-keycloak-data"]["database_snapshot_identifier"],
             self.variables["65-n8n"]["db_snapshot_identifier"]])
        self.fakes["replicate_secrets"].assert_not_called()
        self.assertNotIn("copy_region", self.variables["68-backups"])
        self.assertTrue(self.fakes["configure_console"].call_args.args[-1].endswith(
            "/v1/redirect-sign-ins/callback"))

    def test_later_runs_never_remove_keycloak_on_the_way(self):
        self.assertEqual(
            ["40-network", "57-connectivity", "66-identity-data", "67-keycloak-data",
             "60-platform +keycloak", "70-edge", "62-brokers", "65-n8n",
             "80-modulo-c", "81-modulo-c-databases", "82-modulo-c-topics", "83-modulo-c-ecs"],
            self.applied(already=("60-platform", "70-edge")))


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
