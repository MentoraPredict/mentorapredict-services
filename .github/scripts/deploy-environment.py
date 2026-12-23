"""Create or update one environment in an AWS laboratory, layer by layer, and deploy its images.

Usage:
  deploy-environment.py images     which images of this code the laboratory does not have (read only)
  deploy-environment.py registry   Terraform state and image repositories, before publishing
  deploy-environment.py apply      every other layer, secrets, database roles and checks

Both can be run again: what exists is kept. See .github/DEPLOY.md.
The workflow runs it on Linux; it also runs on Windows with Docker Desktop.

Environment variables:
  ENTORNO                        qa or prod
  PERMITIR_DESPLIEGUE_AWS        "true" lets it change the account; otherwise nothing happens
  AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, AWS_SESSION_TOKEN, AWS_ACCOUNT_ID, AWS_REGION
  FIRST_ADMINISTRATOR_PASSWORD   temporary password of the first administrator; read only while
                                 its secrets do not exist
  LOAD_TEST_PASSWORD             optional: password of the account of the load tests, which
                                 identity-service creates; kept as first written
  AUTHORIZER_PACKAGE             ZIP of the Lambda authorizer (apply)
  RESTAURAR_RESPALDOS            "true" creates production in us-west-2 from the last backups of
                                 us-east-1 (infra/guides/recovery.md)
  TF_STATE_BUCKET, WEB_BUCKET, COST_CENTER   optional
  SOURCE_AWS_*                   prod: the registry of QA, where its images come from
  CANDIDATES, MISSING_IMAGES_FILE   images: the images the CD can build (JSON list) and the file
                                 where the ones this laboratory lacks are written
"""

import base64
import contextlib
import importlib.util
import json
import os
from pathlib import Path
import re
import secrets as random_source
import shutil
import signal
import socket
import ssl
import struct
import uuid
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request


ROOT = Path(__file__).resolve().parents[2]
TERRAFORM_ROOT = ROOT / "infra" / "terraform"
SQL = TERRAFORM_ROOT / "scripts" / "sql"
# The version of the laboratory machines, pinned by content.
TERRAFORM_IMAGE = ("hashicorp/terraform:1.17.2"
                   "@sha256:6e9c1e647c31a960dc9b59e13272f9111d90010c10b717f77ffb324767660475")
POSTGRES_IMAGE = "postgres:17-alpine"
VALKEY_IMAGE = "valkey/valkey:8-alpine"
REGIONS = ("us-east-1", "us-west-2")
MODULE_B_IMAGES = ("academic-service", "people-service")
# Replacing or destroying one of these loses data or changes an address that others keep.
PROTECTED = {"aws_api_gateway_rest_api", "aws_backup_vault", "aws_db_instance", "aws_ebs_volume",
             "aws_ecr_repository",
             "aws_elasticache_replication_group", "aws_kms_key", "aws_lb", "aws_rds_cluster",
             "aws_s3_bucket", "aws_secretsmanager_secret", "aws_vpc"}
# Every secret of an environment, below its prefix; the one of the authorizer is written apart,
# because it holds the address of a cache of one region.
SECRET_NAMES = (
    "identity-service/signing-key", "identity-service/emergency-key",
    "identity-service/provider-secrets-key", "identity-service/db-app-password",
    "identity-service/db-migration-password", "identity-service/first-administrator-password",
    "tenant-service/db-app-password", "tenant-service/db-migration-password",
    "audit-service/db-app-password", "audit-service/db-migration-password",
    "audit-service/signing-key", "audit-service/signing-public-key",
    "keycloak/db-password", "keycloak/console-password", "keycloak/identity-client-secret",
    "keycloak/first-administrator-password", "rabbitmq/user", "rabbitmq/password",
    "rabbitmq/erlang-cookie", "n8n/encryption-key", "n8n/db-password")
PASSWORD_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
STEPS = 9
# A line of terraform apply about one resource. What follows it can hold identifiers.
PROGRESS = re.compile(r"(?P<address>\S+): (?P<what>(Still )?(Creating|Modifying|Destroying|creating|"
                      r"modifying|destroying)\.\.\.|(Creation|Modifications|Destruction) complete)"
                      r"(?P<rest>.*)")
WINDOWS = os.name == "nt"


def load(name: str, file: str):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(file))
    module = importlib.util.module_from_spec(spec)
    # A dataclass looks up its own module while it is being defined.
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


layers = load("environment_layers", "environment_layers.py")
promotion = load("promote_image", "promote-image.py")
module_b = load("module_b_preflight", "module_b_preflight.py")


class DeployError(Exception):
    pass


class Skipped(Exception):
    """Nothing is wrong, and nothing is changed."""


def say(line: str) -> None:
    print(f"[{time.strftime('%H:%M:%S')}] {line}", flush=True)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as stream:
            stream.write(f"- {line}\n")


def step(number: int, title: str) -> None:
    say(f"Step {number}/{STEPS}: {title}.")


def progress_of(line: str) -> str | None:
    """What of a line of terraform apply can be shown: never an identifier or an address."""
    if line.startswith("Apply complete!"):
        return line
    found = PROGRESS.fullmatch(line)
    if not found:
        return None
    shown = f"{found['address']}: {found['what']}"
    if found["what"].startswith("Still"):
        elapsed = re.search(r"([0-9hm]*m0{1,2}s) elapsed", found["rest"])
        return f"{shown} {elapsed[1]}" if elapsed else None
    after = re.match(r" after ([0-9hms]+)", found["rest"])
    return f"{shown} after {after[1]}" if after else shown


def run(args: list[str], stdin: str | None = None, env: dict | None = None, on_line=None):
    text = {"text": True, "encoding": "utf-8", "errors": "replace"}
    if on_line is None:
        return subprocess.run(args, input=stdin, env=env, capture_output=True, check=False, **text)
    # Line by line, to show the progress while the command works.
    lines = []
    with subprocess.Popen(args, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                          **text) as process:
        for line in process.stdout:
            lines.append(line)
            on_line(line.rstrip("\n"))
    return subprocess.CompletedProcess(args, process.returncode, "".join(lines), "")


def password(length: int = 32) -> str:
    # Letters and digits only, so it never needs quoting in SQL or in an address.
    return "".join(random_source.choice(PASSWORD_ALPHABET) for _ in range(length))


def check_plan(layer: str, plan: dict) -> None:
    lost = sorted(change["address"] for change in plan.get("resource_changes", [])
                  if "delete" in change["change"]["actions"] and
                  (change["type"] in PROTECTED or layer == "79-modulo-b-databases"))
    if lost:
        raise DeployError(f"{layer} would destroy or replace {', '.join(lost)}. Nothing of this "
                          "layer was applied: review it and apply it by hand.")


class Cloud:
    """The commands of AWS and Terraform. What they print is shown only when they fail."""

    def __init__(self, settings, work: Path, runner=run):
        self.settings = settings
        self.work = work
        self.runner = runner
        self.hidden = {settings.account}
        self.initialized = set()

    def hide(self, value: str) -> str:
        if value:
            self.hidden.add(value)
            if os.environ.get("GITHUB_ACTIONS") and "\n" not in value:
                print(f"::add-mask::{value}", flush=True)
        return value

    def redact(self, text: str) -> str:
        for value in sorted(self.hidden, key=len, reverse=True):
            text = text.replace(value, "***")
        return text

    def report(self, line: str) -> None:
        shown = progress_of(line)
        if shown:
            print(f"    {self.redact(shown)}", flush=True)

    def command(self, args: list[str], what: str, stdin: str | None = None,
                env: dict | None = None, on_line=None) -> str:
        extra = {"on_line": on_line} if on_line else {}
        result = self.runner(args, stdin=stdin, env=env, **extra)
        if result.returncode:
            detail = "\n".join((result.stderr or result.stdout).strip().splitlines()[-30:])
            raise DeployError(f"{what} failed with exit code {result.returncode}:\n"
                              f"{self.redact(detail)}")
        return result.stdout.strip()

    def aws(self, *args: str) -> str:
        return self.command(["aws", "--region", self.settings.region, "--no-cli-pager", *args],
                            f"aws {args[0]} {args[1]}")

    def find(self, *args: str) -> str | None:
        """Like aws, for a question whose answer may be that it does not exist."""
        try:
            return self.aws(*args)
        except DeployError as error:
            if re.search(r"NotFound|NoSuch|Not Found|\(404\)", str(error)):
                return None
            raise

    def document(self, name: str, content: dict) -> str:
        path = self.work / name
        path.write_text(json.dumps(content), encoding="utf-8")
        # Not path.as_uri(): the AWS CLI reads what follows file:// as it is.
        return f"file://{path}"

    # --- Terraform ---------------------------------------------------------------------------

    def terraform(self, layer: str, *args: str, on_line=None, network_host=False,
                  hosts: dict | None = None) -> str:
        # The files Terraform writes belong to whoever runs the job.
        user = f"{os.getuid()}:{os.getgid()}" if hasattr(os, "getuid") else "0:0"
        # A runner starts empty; on a machine, the providers are downloaded once and kept.
        cache = (["-v", "mp-tf-plugins:/plugins", "-e", "TF_PLUGIN_CACHE_DIR=/plugins"]
                 if WINDOWS else [])
        # A tunnel listens on this machine: Linux needs its network and Windows host.docker.internal.
        network = ["--network", "host"] if network_host else []
        aliases = [item for name, address in (hosts or {}).items()
                   for item in ("--add-host", f"{name}:{address}")]
        # Module B reaches its isolated database through the bastion with the same alias.
        tunnel_host = getattr(self, "module_b_tunnel_host", None) if layer == "79-modulo-b-databases" else None
        if tunnel_host:
            network = ["--network", "host"]
            aliases = [*aliases, "--add-host", f"{tunnel_host}:127.0.0.1"]
        command = ["docker", "run", "--rm", "--user", user, *network, *aliases, *cache,
                   "-e", "AWS_ACCESS_KEY_ID", "-e", "AWS_SECRET_ACCESS_KEY",
                   "-e", "AWS_SESSION_TOKEN", "-e", "TF_IN_AUTOMATION=1",
                   "-e", f"TF_DATA_DIR=/work/data/{layer}",
                   # The whole repository is mounted: compositions read contracts outside infra/terraform.
                   "-v", f"{ROOT}:/repo", "-v", f"{self.work}:/work",
                   "-w", f"/repo/infra/terraform/compositions/{layer}", TERRAFORM_IMAGE, *args]
        return self.command(command, f"terraform {args[0]} of {layer}", on_line=on_line)

    def init(self, layer: str, network_host=False, hosts: dict | None = None) -> None:
        if layer in self.initialized:
            return
        s = self.settings
        backend = getattr(self, "module_b_backend", None) if layer == "79-modulo-b-databases" else None
        if layer == "79-modulo-b-databases" and not isinstance(backend, dict):
            raise DeployError("The isolated Module B database backend has not been verified.")
        lock = TERRAFORM_ROOT / "compositions" / layer / ".terraform.lock.hcl"
        extra = []
        bucket, key_id = s.bucket, s.key_alias
        if backend:
            bucket, key_id = backend["bucket"], backend["key_arn"]
            if backend.get("role_arn"):
                path = self.work / "module-b-backend.tfbackend"
                path.write_text("assume_role = { role_arn = " + json.dumps(backend["role_arn"]) + " }\n",
                                encoding="utf-8")
                extra = ["-backend-config=/work/module-b-backend.tfbackend"]
        self.terraform(
            layer, "init", "-input=false", "-no-color",
            *(["-lockfile=readonly"] if lock.is_file() else []),
            f"-backend-config=bucket={bucket}", f"-backend-config=key={layers.STATE_KEYS[layer]}",
            f"-backend-config=region={s.region}", "-backend-config=encrypt=true",
            f"-backend-config=kms_key_id={key_id}", "-backend-config=use_lockfile=true", *extra,
            network_host=network_host, hosts=hosts)
        self.initialized.add(layer)

    def outputs(self, layer: str, network_host=False, hosts: dict | None = None) -> dict:
        self.init(layer, network_host, hosts)
        found = json.loads(self.terraform(
            layer, "output", "-json", "-no-color",
            network_host=network_host, hosts=hosts) or "{}")
        return {name: entry["value"] for name, entry in found.items()}

    def apply(self, layer: str, variables: dict, network_host=False,
              hosts: dict | None = None) -> dict:
        self.init(layer, network_host, hosts)
        say(f"Applying {layer}.")
        (self.work / f"{layer}.tfvars.json").write_text(json.dumps(variables), encoding="utf-8")
        self.terraform(layer, "plan", "-input=false", "-no-color",
                       f"-var-file=/work/{layer}.tfvars.json", f"-out=/work/{layer}.tfplan",
                       network_host=network_host, hosts=hosts)
        check_plan(layer, json.loads(self.terraform(
            layer, "show", "-json", f"/work/{layer}.tfplan")))
        self.terraform(layer, "apply", "-input=false", "-no-color", f"/work/{layer}.tfplan",
                       on_line=self.report, network_host=network_host, hosts=hosts)
        return self.outputs(layer, network_host, hosts)

    def resources(self, layer: str) -> list[dict]:
        self.init(layer)
        state = json.loads(self.terraform(layer, "show", "-json") or "{}")
        pending = [state.get("values", {}).get("root_module", {})]
        found = []
        while pending:
            module = pending.pop()
            found += module.get("resources", [])
            pending += module.get("child_modules", [])
        return found

    # --- Secrets Manager ---------------------------------------------------------------------

    def secret_arn(self, name: str) -> str:
        found = self.aws("secretsmanager", "list-secrets", "--filters", f"Key=name,Values={name}",
                         "--query", f"SecretList[?Name=='{name}'].ARN", "--output", "text")
        return "" if found == "None" else found

    def read_secret(self, arn: str) -> str:
        return self.hide(self.aws("secretsmanager", "get-secret-value", "--secret-id", arn,
                                  "--query", "SecretString", "--output", "text"))

    def write_secret(self, name: str, value: str, arn: str = "") -> str:
        self.hide(value)
        path = self.work / "secret.txt"
        path.write_text(value, encoding="utf-8", newline="")
        try:
            if arn:
                self.aws("secretsmanager", "put-secret-value", "--secret-id", arn,
                         "--secret-string", f"file://{path}")
                return arn
            return self.aws("secretsmanager", "create-secret", "--name", name,
                            "--secret-string", f"file://{path}", "--query", "ARN",
                            "--output", "text")
        finally:
            path.unlink()

    def secret(self, name: str, make) -> str:
        """The ARN of a secret; it is created only when it does not exist."""
        return self.secret_arn(name) or self.write_secret(name, make())


# --- Registry --------------------------------------------------------------------------------

def check_account(env, cloud: Cloud) -> None:
    if env.get("PERMITIR_DESPLIEGUE_AWS", "").strip().lower() != "true":
        raise Skipped("PERMITIR_DESPLIEGUE_AWS is not true.")
    try:
        caller = cloud.aws("sts", "get-caller-identity", "--query", "Account", "--output", "text")
    except DeployError as error:
        raise Skipped("The credentials do not work: the session probably ended.") from error
    if caller != cloud.settings.account:
        raise DeployError("The credentials belong to another account than AWS_ACCOUNT_ID.")


def ensure_state(cloud: Cloud) -> None:
    """The KMS key and the bucket of the Terraform state, as bootstrap-learner-lab.ps1 does."""
    s = cloud.settings
    key = cloud.find("kms", "describe-key", "--key-id", s.key_alias,
                     "--query", "KeyMetadata.Arn", "--output", "text")
    if not key:
        created = cloud.aws("kms", "create-key", "--description", "Terraform state",
                            "--query", "KeyMetadata.KeyId", "--output", "text")
        cloud.aws("kms", "create-alias", "--alias-name", s.key_alias, "--target-key-id", created)
        key = cloud.aws("kms", "describe-key", "--key-id", s.key_alias,
                        "--query", "KeyMetadata.Arn", "--output", "text")
    if cloud.find("s3api", "head-bucket", "--bucket", s.bucket) is None:
        create_bucket(cloud, s.bucket)
    versioning = cloud.aws("s3api", "get-bucket-versioning", "--bucket", s.bucket,
                           "--query", "Status", "--output", "text")
    if versioning == "Enabled":
        return
    say("Preparing the bucket of the Terraform state.")
    cloud.aws("s3api", "put-public-access-block", "--bucket", s.bucket,
              "--public-access-block-configuration",
              "BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,"
              "RestrictPublicBuckets=true")
    cloud.aws("s3api", "put-bucket-encryption", "--bucket", s.bucket,
              "--server-side-encryption-configuration", cloud.document("encryption.json", {
                  "Rules": [{"ApplyServerSideEncryptionByDefault": {
                      "SSEAlgorithm": "aws:kms", "KMSMasterKeyID": key},
                      "BucketKeyEnabled": True}]}))
    cloud.aws("s3api", "put-bucket-policy", "--bucket", s.bucket, "--policy",
              cloud.document("state-policy.json", {"Version": "2012-10-17", "Statement": [{
                  "Sid": "DenyInsecureTransport", "Effect": "Deny", "Principal": "*",
                  "Action": "s3:*",
                  "Resource": [f"arn:aws:s3:::{s.bucket}", f"arn:aws:s3:::{s.bucket}/*"],
                  "Condition": {"Bool": {"aws:SecureTransport": "false"}}}]}))
    # Last: it marks the bucket as ready.
    cloud.aws("s3api", "put-bucket-versioning", "--bucket", s.bucket,
              "--versioning-configuration", "Status=Enabled")


def _values(value) -> set:
    if isinstance(value, str):
        return {value}
    if isinstance(value, list) and all(isinstance(item, str) for item in value):
        return set(value)
    return set()


def _deny(policy: dict, action: str, resources: set[str], condition: dict) -> bool:
    """Accept only an unconditional wildcard-principal deny with the exact expected condition."""
    statements = policy.get("Statement", [])
    if not isinstance(statements, list):
        return False
    def same_condition(actual):
        if "StringNotEquals" in condition and isinstance(actual, dict) and set(actual) == {"StringNotEquals"}:
            actual_roles = actual["StringNotEquals"]
            expected_roles = condition["StringNotEquals"]
            return (isinstance(actual_roles, dict) and set(actual_roles) == {"aws:PrincipalArn"} and
                    _values(actual_roles["aws:PrincipalArn"]) == _values(expected_roles["aws:PrincipalArn"]))
        return actual == condition
    return any(isinstance(item, dict) and item.get("Effect") == "Deny" and
               item.get("Principal") == "*" and "NotAction" not in item and "NotResource" not in item and
               action in _values(item.get("Action")) and resources <= _values(item.get("Resource")) and
               same_condition(item.get("Condition")) for item in statements)


def lab_qa_enabled(settings, env):
    value = env.get("MODULE_B_LAB_QA_APPROVED", "").strip().lower()
    if value not in ("", "false", "true"):
        raise DeployError("MODULE_B_LAB_QA_APPROVED must be true or false.")
    if value == "true" and settings.name != "qa":
        raise DeployError("Learner Lab exception is restricted to synthetic QA.")
    return value == "true"


def validate_module_b_state_backend(cloud: Cloud, env) -> dict:
    """Verify a pre-existing state boundary using a separately assumed IAM role; never provision it."""
    bucket = env.get("MODULE_B_STATE_BUCKET", "").strip()
    key_arn = env.get("MODULE_B_STATE_KMS_KEY_ARN", "").strip()
    role_arn = env.get("MODULE_B_STATE_ROLE_ARN", "").strip()
    recovery_arn = env.get("MODULE_B_STATE_RECOVERY_ROLE_ARN", "").strip()
    s = cloud.settings
    lab = lab_qa_enabled(s, env)
    if lab:
        role_arn = env.get("MODULE_B_LAB_DEPLOY_ROLE_ARN", "").strip()
        recovery_arn = ""
    role_pattern = rf"arn:aws:iam::{s.account}:role/[A-Za-z0-9_+=,.@/-]+"
    key_pattern = rf"arn:aws:kms:{re.escape(s.region)}:{s.account}:key/[A-Za-z0-9-]+"
    if (not re.fullmatch(r"[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]", bucket) or
            ".." in bucket or bucket == s.bucket or not re.fullmatch(key_pattern, key_arn) or
            not re.fullmatch(role_pattern, role_arn) or
            (not lab and (not re.fullmatch(role_pattern, recovery_arn) or role_arn == recovery_arn)) or
            (lab and role_arn == s.lab_role)):
        raise DeployError("Module B requires a separate state bucket, KMS key, state role and recovery role.")
    try:
        source = json.loads(cloud.aws("sts", "get-caller-identity", "--output", "json"))
        caller = source["Arn"]
        if source.get("Account") != s.account or not re.fullmatch(
                rf"arn:aws:sts::{s.account}:assumed-role/[^/]+/[^/]+", caller):
            raise DeployError("Module B requires a distinct assumed deployment role.")
        source_name = caller.split("/")[1]
        if lab and role_arn != f"arn:aws:iam::{s.account}:role/{source_name}":
            raise DeployError("The lab state principal must match the deployment identity.")
        if not lab and source_name in (role_arn.rsplit("/", 1)[-1], recovery_arn.rsplit("/", 1)[-1]):
            raise DeployError("The deployment role must differ from both isolated state roles.")
        shared_key = cloud.aws("kms", "describe-key", "--key-id", s.key_alias,
                               "--query", "KeyMetadata.Arn", "--output", "text")
        if shared_key == key_arn or not re.fullmatch(key_pattern, shared_key):
            raise DeployError("Module B state must use a different KMS key from the shared backend.")
        role_env = None
        if not lab:
            assumed = json.loads(cloud.aws("sts", "assume-role", "--role-arn", role_arn,
                                            "--role-session-name", "module-b-state-preflight", "--output", "json"))
            credentials = assumed["Credentials"]
            role_env = os.environ | {"AWS_ACCESS_KEY_ID": cloud.hide(credentials["AccessKeyId"]),
                                     "AWS_SECRET_ACCESS_KEY": cloud.hide(credentials["SecretAccessKey"]),
                                     "AWS_SESSION_TOKEN": cloud.hide(credentials["SessionToken"])}

        def query(*args):
            output = cloud.command(["aws", "--region", s.region, "--no-cli-pager", *args, "--output", "json"],
                                   "Module B state backend check", env=role_env)
            return json.loads(output)

        identity = query("sts", "get-caller-identity")
        if identity.get("Account") != s.account or not identity.get("Arn", "").startswith(
                f"arn:aws:sts::{s.account}:assumed-role/{role_arn.rsplit('/', 1)[-1]}/"):
            raise DeployError("Module B state role identity does not match.")
        location = query("s3api", "get-bucket-location", "--bucket", bucket).get("LocationConstraint") or "us-east-1"
        versioning = query("s3api", "get-bucket-versioning", "--bucket", bucket)
        block = query("s3api", "get-public-access-block", "--bucket", bucket)["PublicAccessBlockConfiguration"]
        encryption = query("s3api", "get-bucket-encryption", "--bucket", bucket)["ServerSideEncryptionConfiguration"]["Rules"]
        if (location != s.region or versioning.get("Status") != "Enabled" or
                not all(block.get(name) is True for name in ("BlockPublicAcls", "IgnorePublicAcls", "BlockPublicPolicy", "RestrictPublicBuckets")) or
                len(encryption) != 1 or encryption[0].get("ApplyServerSideEncryptionByDefault") !=
                {"SSEAlgorithm": "aws:kms", "KMSMasterKeyID": key_arn} or
                encryption[0].get("BucketKeyEnabled") is not True):
            raise DeployError("Module B state bucket encryption, versioning, region or public access is unsafe.")
        bucket_policy = json.loads(query("s3api", "get-bucket-policy", "--bucket", bucket)["Policy"])
        key_info = query("kms", "describe-key", "--key-id", key_arn)["KeyMetadata"]
        key_policy = json.loads(query("kms", "get-key-policy", "--key-id", key_arn, "--policy-name", "default")["Policy"])
        expected_roles = {role_arn} if lab else {role_arn, recovery_arn}
        resource_arns = {f"arn:aws:s3:::{bucket}", f"arn:aws:s3:::{bucket}/*"}
        role_condition = {"StringNotEquals": {"aws:PrincipalArn": sorted(expected_roles)}}
        tls_condition = {"Bool": {"aws:SecureTransport": "false"}}
        if (key_info.get("Arn") != key_arn or key_info.get("KeyState") != "Enabled" or
                key_info.get("KeyManager") != "CUSTOMER" or
                not _deny(bucket_policy, "s3:*", resource_arns, role_condition) or
                not _deny(bucket_policy, "s3:*", resource_arns, tls_condition) or
                not _deny(key_policy, "kms:*", {"*"}, role_condition)):
            raise DeployError("Module B state bucket or KMS key policy does not enforce isolation and TLS.")
        state_key = layers.STATE_KEYS["79-modulo-b-databases"]
        checks = [(["s3:ListBucket"], f"arn:aws:s3:::{bucket}"),
                  (["s3:GetObject", "s3:PutObject"], f"arn:aws:s3:::{bucket}/{state_key}"),
                  (["s3:GetObject", "s3:PutObject", "s3:DeleteObject"], f"arn:aws:s3:::{bucket}/{state_key}.tflock"),
                  (["kms:DescribeKey", "kms:Encrypt", "kms:Decrypt", "kms:GenerateDataKey"], key_arn)]
        for actions, resource in checks:
            context = ["ContextKeyName=aws:SecureTransport,ContextKeyValues=true,ContextKeyType=boolean",
                       f"ContextKeyName=aws:PrincipalArn,ContextKeyValues={role_arn},ContextKeyType=string"]
            if resource == key_arn:
                context += [f"ContextKeyName=kms:ViaService,ContextKeyValues=s3.{s.region}.amazonaws.com,ContextKeyType=string",
                            f"ContextKeyName=kms:EncryptionContext:aws:s3:arn,ContextKeyValues=arn:aws:s3:::{bucket},ContextKeyType=string"]
            simulated = json.loads(cloud.aws("iam", "simulate-principal-policy", "--policy-source-arn", role_arn,
                                             "--action-names", *actions, "--resource-arns", resource,
                                             "--context-entries", *context, "--output", "json"))
            decisions = simulated.get("EvaluationResults", [])
            if len(decisions) != len(actions) or any(item.get("EvalDecision") != "allowed" for item in decisions):
                raise DeployError("The Module B state role lacks required S3 locking or KMS permissions.")
    except (KeyError, TypeError, ValueError, json.JSONDecodeError) as error:
        raise DeployError(f"Cannot validate Module B state backend: {type(error).__name__}.") from None
    return {"bucket": bucket, "key_arn": key_arn, "role_arn": "" if lab else role_arn}


def create_bucket(cloud: Cloud, bucket: str) -> None:
    region = cloud.settings.region
    extra = [] if region == "us-east-1" else [
        "--create-bucket-configuration", f"LocationConstraint={region}"]
    cloud.aws("s3api", "create-bucket", "--bucket", bucket, *extra)


def ensure_repositories(cloud: Cloud, module_b_enabled: bool = False) -> None:
    """The image repositories. QA and production in one account share them."""
    managed = {resource.get("index") for resource in cloud.resources("15-shared")
               if resource["type"] == "aws_ecr_repository"}
    if any(not isinstance(name, str) for name in managed):
        raise DeployError("The shared registry state contains an invalid repository key.")
    # Retain already-managed B repositories after disabling B; do not alter the
    # existing A/C selection or attempt to destroy an image repository.
    names = set(layers.IMAGE_SOURCES) | (managed & set(MODULE_B_IMAGES))
    if module_b_enabled:
        names.update(name for name in MODULE_B_IMAGES if (ROOT / "services" / name / "Dockerfile").is_file())
    wanted = [name for name in sorted(names)
              if name in managed or cloud.find(
                  "ecr", "describe-repositories", "--repository-names", name) is None]
    # Applied before anything is published: only images pushed afterwards are copied.
    if wanted or cloud.settings.replicates:
        cloud.apply("15-shared", layers.shared(cloud.settings, wanted))


# --- Images ----------------------------------------------------------------------------------

def same_source(commit: str, service: str, runner=run) -> bool:
    module_b_sources = {name: (f"services/{name}", "infra/rds/global-bundle.crt") + layers.SHARED_SOURCES
                        for name in MODULE_B_IMAGES}
    paths = layers.IMAGE_SOURCES.get(service) or module_b_sources[service]
    return runner(["git", "-C", str(ROOT), "diff", "--quiet", commit, "HEAD", "--",
                   *paths, ":(exclude,glob)**/README.md"]).returncode == 0


def built_from_this_code(details: list[dict], service: str, running: str = "",
                         matches=same_source) -> tuple[str, str] | None:
    """Digest and tag of an image of this code: the one running if it still is, else the newest."""
    found = []
    for image in sorted(details, key=lambda item: str(item.get("imagePushedAt")), reverse=True):
        for tag in image.get("imageTags", []):
            commit = re.fullmatch(r"sha-([0-9a-f]{7})", tag)
            if commit and matches(commit[1], service):
                found.append((image["imageDigest"], tag))
                break
    return next((item for item in found if item[0] == running), found[0] if found else None)


def images_of(ask, service: str) -> list[dict]:
    answer = ask("ecr", "describe-images", "--repository-name", service, "--output", "json")
    return json.loads(answer).get("imageDetails", [])


def missing_images(cloud: Cloud, candidates: list[str], module_b: bool = False,
                   matches=same_source) -> list[str]:
    """The candidates that this laboratory has no image of this code for, so they must be built.

    Read only. An image counts when ECR holds one tagged sha-<commit> whose commit has the same
    sources as this one, the same rule that the deployment follows to choose what to run.
    """
    missing = []
    for service in candidates:
        if service in MODULE_B_IMAGES and not module_b:
            continue  # Not published to this laboratory, so it cannot lack it.
        if service not in layers.IMAGE_SOURCES and service not in MODULE_B_IMAGES:
            missing.append(service)  # Its sources are unknown: build it, as before.
            say(f"{service}: its sources are not registered, so it is built.")
            continue
        answer = cloud.find("ecr", "describe-images", "--repository-name", service,
                            "--output", "json")
        found = (built_from_this_code(json.loads(answer).get("imageDetails", []), service,
                                      matches=matches) if answer else None)
        if found:
            say(f"{service}: {found[1]} already exists, it is not built again.")
        else:
            missing.append(service)
            say(f"{service}: no image of this code, it is built.")
    return missing


def report_missing_images(cloud: Cloud, env) -> None:
    """Writes the images this laboratory lacks. If it cannot tell, it says that it lacks them all."""
    candidates = json.loads(env.get("CANDIDATES") or "[]")
    module_b = env.get("MODULE_B_DEPLOY", "").strip().lower() == "true"
    try:
        missing = missing_images(cloud, candidates, module_b)
    except (DeployError, ValueError, KeyError) as error:
        print(f"::warning::Could not ask ECR, so every image is built: {error}")
        missing = [name for name in candidates if module_b or name not in MODULE_B_IMAGES]
    path = env.get("MISSING_IMAGES_FILE")
    if path:
        Path(path).parent.mkdir(parents=True, exist_ok=True)
        Path(path).write_text(json.dumps(missing), encoding="utf-8")
    say(f"Images to build for this laboratory: {missing or 'none'}.")


def resolve_images(cloud: Cloud, env, running: dict) -> dict:
    """The image of each service for this code. Production copies those of QA, never builds."""
    chosen = {}
    for service in layers.IMAGE_SOURCES:
        current = running.get(service, "").rpartition("@")[2]
        found = built_from_this_code(images_of(cloud.aws, service), service, current)
        if not found and cloud.settings.production:
            source = promotion.Registry(dict(env), "SOURCE_")
            target = promotion.Registry(dict(env), "")
            tested = built_from_this_code(images_of(source.aws, service), service)
            if tested:
                promotion.promote(source, target, service, tested[1])
                say(f"Copied {service}:{tested[1]} from QA.")
                found = tested
        if not found:
            raise DeployError(
                f"There is no image of {service} built from this code. "
                + ("Merge it into qa and let it be published there first."
                   if cloud.settings.production else
                   "Run the workflow CD on qa again so that it is published."))
        chosen[service] = cloud.settings.image(service, found[0])
        say(f"{service}: {found[1]}.")
    return chosen


# --- Secrets ---------------------------------------------------------------------------------

def administrator_password(env):
    def read() -> str:
        value = env.get("FIRST_ADMINISTRATOR_PASSWORD", "")
        if len(value) < 12 or layers.ADMINISTRATOR in value:
            raise DeployError("Add the secret FIRST_ADMINISTRATOR_PASSWORD to the GitHub "
                              "environment: 12 characters or more, without the user name.")
        return value
    return read


def load_test_password(env):
    def read() -> str:
        value = env.get("LOAD_TEST_PASSWORD", "")
        if not 12 <= len(value) <= 128 or layers.LOAD_TEST_ACCOUNT in value.lower():
            raise DeployError("The secret LOAD_PASSWORD needs 12 to 128 characters, without "
                              f"the user name {layers.LOAD_TEST_ACCOUNT}.")
        return value
    return read


def add_load_test_password(cloud: Cloud, env, secrets: dict) -> None:
    """Only when the GitHub environment has the password."""
    value = env.get("LOAD_TEST_PASSWORD", "")
    if not value:
        return
    arn = cloud.secret(f"{cloud.settings.secret_prefix}/identity-service/load-test-password",
                       load_test_password(env))
    secrets["IDN_LOAD_TEST_PASSWORD"] = arn
    # The account was created with the first value and keeps it: say so instead of failing later.
    if cloud.read_secret(arn) != value:
        print("::warning::LOAD_PASSWORD differs from the password the account of the load tests "
              "was created with: unless the account was changed too, they cannot sign in. See "
              ".github/ENVIRONMENT-SETUP.md.", flush=True)


def signing_key(cloud: Cloud):
    return lambda: cloud.command(["openssl", "genpkey", "-algorithm", "RSA",
                                  "-pkeyopt", "rsa_keygen_bits:3072"], "openssl genpkey") + "\n"


def audit_signing_key(cloud: Cloud):
    return lambda: cloud.command(["openssl", "genpkey", "-algorithm", "ED25519"],
                                 "openssl genpkey") + "\n"


def public_key_of(cloud: Cloud, private_key_arn: str):
    """Taken from the stored private key, so the two secrets always belong together."""
    return lambda: cloud.command(["openssl", "pkey", "-pubout"], "openssl pkey",
                                 stdin=cloud.read_secret(private_key_arn) + "\n") + "\n"


def random_key() -> str:
    return base64.b64encode(random_source.token_bytes(32)).decode()


def ensure_secrets(cloud: Cloud, env, valkey_secret_arn: str) -> tuple[dict, str]:
    """The secrets of the environment, with the names the scripts of QA use, and the API key."""
    prefix = cloud.settings.secret_prefix
    first = administrator_password(env)
    secrets = {
        "IDN_SIGNING_KEY": cloud.secret(f"{prefix}/identity-service/signing-key",
                                        signing_key(cloud)),
        "IDN_EMERGENCY_KEY": cloud.secret(f"{prefix}/identity-service/emergency-key", random_key),
        "IDN_PROVIDER_SECRETS_KEY": cloud.secret(
            f"{prefix}/identity-service/provider-secrets-key", random_key),
        "DB_PASSWORD": cloud.secret(f"{prefix}/identity-service/db-app-password", password),
        "DB_MIGRATION_PASSWORD": cloud.secret(
            f"{prefix}/identity-service/db-migration-password", password),
        "IDN_FIRST_ADMINISTRATOR_PASSWORD": cloud.secret(
            f"{prefix}/identity-service/first-administrator-password", first),
        "TEN_DB_PASSWORD": cloud.secret(f"{prefix}/tenant-service/db-app-password", password),
        "TEN_DB_MIGRATION_PASSWORD": cloud.secret(
            f"{prefix}/tenant-service/db-migration-password", password),
        "KC_DB_PASSWORD": cloud.secret(f"{prefix}/keycloak/db-password", password),
        "KC_BOOTSTRAP_ADMIN_PASSWORD": cloud.secret(f"{prefix}/keycloak/console-password",
                                                    password),
        "MENTORA_IDENTITY_CLIENT_SECRET": cloud.secret(
            f"{prefix}/keycloak/identity-client-secret", password),
        "MENTORA_ADMINISTRATOR_PASSWORD": cloud.secret(
            f"{prefix}/keycloak/first-administrator-password", first),
        "rabbitmq_user": cloud.secret(f"{prefix}/rabbitmq/user", lambda: "mp" + password(10)),
        "rabbitmq_password": cloud.secret(f"{prefix}/rabbitmq/password", password),
        # What lets the nodes of a RabbitMQ cluster trust each other.
        "rabbitmq_cookie": cloud.secret(f"{prefix}/rabbitmq/erlang-cookie", password),
        "n8n_encryption_key": cloud.secret(f"{prefix}/n8n/encryption-key", lambda: password(48)),
        "n8n_db_password": cloud.secret(f"{prefix}/n8n/db-password", password),
    }
    secrets["IDN_KEYCLOAK_CLIENT_SECRET"] = secrets["MENTORA_IDENTITY_CLIENT_SECRET"]
    secrets["AUD_DB_PASSWORD"] = cloud.secret(
        f"{prefix}/audit-service/db-app-password", password)
    secrets["AUD_DB_MIGRATION_PASSWORD"] = cloud.secret(
        f"{prefix}/audit-service/db-migration-password", password)
    secrets["AUD_SIGNING_KEY"] = cloud.secret(
        f"{prefix}/audit-service/signing-key", audit_signing_key(cloud))
    secrets["AUD_SIGNING_PUBLIC_KEY"] = cloud.secret(
        f"{prefix}/audit-service/signing-public-key",
        public_key_of(cloud, secrets["AUD_SIGNING_KEY"]))
    add_load_test_password(cloud, env, secrets)

    name = f"{prefix}-installation"
    key_id = cloud.aws("apigateway", "get-api-keys", "--name-query", name,
                       "--query", f"items[?name=='{name}'].id", "--output", "text")
    if key_id in ("", "None"):
        key_id = cloud.aws("apigateway", "create-api-key", "--name", name, "--enabled",
                           "--query", "id", "--output", "text")
    usage = cloud.hide(cloud.aws("apigateway", "get-api-key", "--api-key", key_id,
                                 "--include-value", "--query", "value", "--output", "text"))
    # Written again when it changes: a Valkey created again has another address and password.
    content = json.dumps({"valkeyUrl": json.loads(cloud.read_secret(valkey_secret_arn))["url"],
                          "usageKey": usage})
    arn = cloud.secret_arn(f"{prefix}/api-authorizer")
    if not arn or cloud.read_secret(arn) != content:
        arn = cloud.write_secret(f"{prefix}/api-authorizer", content, arn)
    secrets["authorizer"] = arn
    return secrets, key_id


def replicate_secrets(cloud: Cloud, secrets: dict) -> None:
    """Copies to the recovery region what a restored database cannot work without."""
    region = layers.RECOVERY_REGION
    for arn in sorted({arn for name, arn in secrets.items() if name != "authorizer"}):
        found = cloud.aws("secretsmanager", "describe-secret", "--secret-id", arn, "--query",
                          f"ReplicationStatus[?Region=='{region}'].Region", "--output", "text")
        if found in ("", "None"):
            cloud.aws("secretsmanager", "replicate-secret-to-regions", "--secret-id", arn,
                      "--add-replica-regions", f"Region={region}")
    say(f"The secrets are replicated in {region}.")


# --- Recovery --------------------------------------------------------------------------------

def restoring(env, settings) -> bool:
    if env.get("RESTAURAR_RESPALDOS", "").strip().lower() != "true":
        return False
    if not settings.production or settings.region != layers.RECOVERY_REGION:
        raise DeployError(f"RESTAURAR_RESPALDOS is only for prod in {layers.RECOVERY_REGION}.")
    return True


def latest_backups(cloud: Cloud) -> dict:
    """The newest copy of each database, checked before anything is created."""
    missing = [name for name in SECRET_NAMES
               if not cloud.secret_arn(f"{cloud.settings.secret_prefix}/{name}")]
    if missing:
        raise DeployError(f"The secrets {', '.join(missing)} were not replicated here. With new "
                          "ones the restored data could not be read.")
    answer = cloud.aws("backup", "list-recovery-points-by-backup-vault", "--backup-vault-name",
                       layers.RECOVERY_VAULT, "--output", "json")
    points = [point for point in json.loads(answer).get("RecoveryPoints", [])
              if point.get("Status") == "COMPLETED"]
    chosen = {}
    for name, ending in layers.DATABASES.items():
        found = [point for point in points if point.get("ResourceArn", "").endswith(ending)]
        if not found:
            raise DeployError(f"{layers.RECOVERY_VAULT} has no backup of the database of {name}.")
        newest = max(found, key=lambda point: str(point["CreationDate"]))
        chosen[name] = newest["RecoveryPointArn"]
        say(f"Database of {name}: backup of {newest['CreationDate']}.")
    return chosen


def ensure_web_bucket(cloud: Cloud) -> None:
    """The public website of the web, as scripts/qa-web-bucket.ps1 does."""
    bucket = cloud.settings.web_bucket
    if cloud.find("s3api", "head-bucket", "--bucket", bucket) is None:
        create_bucket(cloud, bucket)
    cloud.aws("s3api", "put-public-access-block", "--bucket", bucket,
              "--public-access-block-configuration",
              "BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=false,"
              "RestrictPublicBuckets=false")
    cloud.aws("s3api", "put-bucket-policy", "--bucket", bucket, "--policy",
              cloud.document("web-policy.json", {"Version": "2012-10-17", "Statement": [{
                  "Sid": "PublicReadOfTheWeb", "Effect": "Allow", "Principal": "*",
                  "Action": "s3:GetObject", "Resource": f"arn:aws:s3:::{bucket}/*"}]}))
    cloud.aws("s3api", "put-bucket-website", "--bucket", bucket, "--website-configuration",
              cloud.document("website.json", {"IndexDocument": {"Suffix": "index.html"},
                                              "ErrorDocument": {"Key": "index.html"}}))


LOGS_RETENTION_DAYS = 30


def ensure_logs_bucket(cloud: Cloud) -> None:
    """The bucket of the access logs of the load balancer. Not in Terraform: the laboratory denies
    reading the Object Lock setting, which aws_s3_bucket needs."""
    bucket = cloud.settings.logs_bucket
    if cloud.find("s3api", "head-bucket", "--bucket", bucket) is None:
        create_bucket(cloud, bucket)
    cloud.aws("s3api", "put-public-access-block", "--bucket", bucket,
              "--public-access-block-configuration",
              "BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,"
              "RestrictPublicBuckets=true")
    # The load balancer only writes to buckets with SSE-S3, not with a KMS key.
    cloud.aws("s3api", "put-bucket-encryption", "--bucket", bucket,
              "--server-side-encryption-configuration", cloud.document("logs-encryption.json", {
                  "Rules": [{"ApplyServerSideEncryptionByDefault": {"SSEAlgorithm": "AES256"}}]}))
    # The logs delete themselves, so the bucket does not grow without end.
    cloud.aws("s3api", "put-bucket-lifecycle-configuration", "--bucket", bucket,
              "--lifecycle-configuration", cloud.document("logs-lifecycle.json", {"Rules": [{
                  "ID": "expire-access-logs", "Status": "Enabled", "Filter": {"Prefix": ""},
                  "Expiration": {"Days": LOGS_RETENTION_DAYS}}]}))
    cloud.aws("s3api", "put-bucket-policy", "--bucket", bucket, "--policy",
              cloud.document("logs-policy.json", {"Version": "2012-10-17", "Statement": [{
                  "Sid": "LoadBalancerLogDelivery", "Effect": "Allow",
                  "Principal": {"Service": "logdelivery.elasticloadbalancing.amazonaws.com"},
                  "Action": "s3:PutObject",
                  "Resource": f"arn:aws:s3:::{bucket}/AWSLogs/{cloud.settings.account}/*"}, {
                  "Sid": "DenyInsecureTransport", "Effect": "Deny", "Principal": "*",
                  "Action": "s3:*",
                  "Resource": [f"arn:aws:s3:::{bucket}", f"arn:aws:s3:::{bucket}/*"],
                  "Condition": {"Bool": {"aws:SecureTransport": "false"}}}]}))


# --- Through the bastion ---------------------------------------------------------------------

def until(what: str, attempt, seconds: int, pause: float = 5):
    """Repeats attempt until it returns something. Errors count as not yet."""
    deadline = time.monotonic() + seconds
    told = time.monotonic()
    while True:
        try:
            result = attempt()
            if result:
                return result
            last = ""
        except (DeployError, OSError, ValueError) as error:
            last = f" Last error: {error}"
        if time.monotonic() >= deadline:
            raise DeployError(f"Timed out waiting for {what}.{last}")
        if time.monotonic() - told >= 60:
            say(f"Still waiting for {what}.")
            told = time.monotonic()
        time.sleep(pause)


def wait_for_bastion(cloud: Cloud, instance: str) -> None:
    until("the bastion in Systems Manager", lambda: cloud.aws(
        "ssm", "describe-instance-information",
        "--filters", f"Key=InstanceIds,Values={instance}",
        "--query", "InstanceInformationList[0].PingStatus", "--output", "text") == "Online", 600, 10)


@contextlib.contextmanager
def tunnel(cloud: Cloud, instance: str, host: str, port: int, local: int):
    """Forwards a local port to a private address through the bastion."""
    parameters = cloud.document(f"tunnel-{local}.json", {
        "host": [host], "portNumber": [str(port)], "localPortNumber": [str(local)]})
    process = subprocess.Popen(
        ["aws", "--region", cloud.settings.region, "ssm", "start-session", "--target", instance,
         "--document-name", "AWS-StartPortForwardingSessionToRemoteHost",
         "--parameters", parameters],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True)
    try:
        def listening():
            if process.poll() is not None:
                raise DeployError("The tunnel closed. Check the Session Manager plugin.")
            with socket.create_connection(("127.0.0.1", local), timeout=2):
                return True
        until(f"the tunnel to {host}:{port}", listening, 60, 1)
        yield
    finally:
        if process.poll() is None:
            end_tree(process)


def end_tree(process) -> None:
    """aws starts the Session Manager plugin as a child: end both."""
    if WINDOWS:
        subprocess.run(["taskkill", "/T", "/F", "/PID", str(process.pid)],
                       capture_output=True, check=False)
    else:
        os.killpg(process.pid, signal.SIGTERM)
    process.wait(timeout=30)


def to_tunnel() -> tuple[list[str], str]:
    """How a container reaches a port of this machine: Docker options and host name."""
    if WINDOWS:
        return [], "host.docker.internal"
    return ["--network", "host"], "127.0.0.1"


def psql(cloud: Cloud, user: str, secret: str, port: int, database: str, sql: str) -> str:
    network, host = to_tunnel()
    return cloud.command(
        ["docker", "run", "--rm", "-i", *network, "-e", "PGPASSWORD", POSTGRES_IMAGE,
         "psql", "-v", "ON_ERROR_STOP=1", "-tA",
         f"host={host} port={port} dbname={database} user={user} sslmode=require"],
        f"psql as {user}", stdin=sql, env=os.environ | {"PGPASSWORD": secret})


def create_database_roles(cloud: Cloud, bastion: str, identity: dict, keycloak: dict,
                          services: dict, secrets: dict) -> None:
    """services: the outputs of the database layers of tenant-service and audit-service."""
    databases = (
        (identity, layers.IDENTITY_DATABASE, "identity-roles.sql",
         {"__APP__": "DB_PASSWORD", "__MIGRATION__": "DB_MIGRATION_PASSWORD"}),
        (keycloak, "keycloak", "keycloak-roles.sql", {"__PASSWORD__": "KC_DB_PASSWORD"}),
        (services["tenant"], layers.TENANT_DATABASE, "tenant-roles.sql",
         {"__APP__": "TEN_DB_PASSWORD", "__MIGRATION__": "TEN_DB_MIGRATION_PASSWORD"}),
        (services["audit"], layers.AUDIT_DATABASE, "audit-roles.sql",
         {"__APP__": "AUD_DB_PASSWORD", "__MIGRATION__": "AUD_DB_MIGRATION_PASSWORD"}),
    )
    for data, database, file, placeholders in databases:
        master = json.loads(cloud.read_secret(data["database_master_secret_arn"]))
        cloud.hide(master["password"])
        sql = (SQL / file).read_text(encoding="utf-8")
        for placeholder, name in placeholders.items():
            sql = sql.replace(placeholder, cloud.read_secret(secrets[name]))
        with tunnel(cloud, bastion, data["database_address"], 5432, 15432):
            until(f"the database {database}", lambda: psql(
                cloud, master["username"], master["password"], 15432, database, sql), 300, 10)
        say(f"Roles of the database {database} are in place.")


def check_institution_state(cloud: Cloud, bastion: str, identity: dict, secrets: dict) -> None:
    """Waits until tenant-service has written the state the authorizer needs. Writes nothing."""
    app = cloud.read_secret(secrets["DB_PASSWORD"])
    with tunnel(cloud, bastion, identity["database_address"], 5432, 15432):
        institution = until("identity-service to create the installation", lambda: psql(
            cloud, "idn_app", app, 15432, layers.IDENTITY_DATABASE,
            "select institution_id from idn.installation;"), 600, 15)
    if not re.fullmatch(r"[0-9a-f-]{36}", institution):
        raise DeployError("identity-service has not created the installation.")
    url = urllib.parse.urlsplit(
        json.loads(cloud.read_secret(identity["valkey_secret_arn"]))["url"])
    user = ["--user", url.username] if url.username else []
    with tunnel(cloud, bastion, identity["valkey_endpoint"], 6379, 16379):
        # The certificate names the private address, not the end of the tunnel, so it is not
        # verified here; the tunnel itself is encrypted up to the bastion.
        network, host = to_tunnel()
        secret = cloud.hide(urllib.parse.unquote(url.password))
        state = until("tenant-service to write the state of the institution", lambda: cloud.command(
            ["docker", "run", "--rm", *network, "-e", "REDISCLI_AUTH", VALKEY_IMAGE,
             "valkey-cli", "--tls", "--insecure", "-e", "-h", host, "-p", "16379", *user,
             "GET", f"mp:authz:v1:institution:{institution}"],
            "reading the state of the institution",
            env=os.environ | {"REDISCLI_AUTH": secret}), 300, 10)
    if state not in ("ACTIVE", "SUSPENDED"):
        raise DeployError("The state of the institution is not one the authorizer knows.")
    say(f"tenant-service keeps the institution as {state}.")


def request(url: str, method: str = "GET", form: dict | None = None, body: dict | None = None,
            token: str = "") -> dict:
    headers, data = {}, None
    if form is not None:
        data = urllib.parse.urlencode(form).encode()
    if body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = f"Bearer {token}"
    call = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(call, timeout=30) as response:
        content = response.read()
    return json.loads(content) if content.startswith((b"{", b"[")) else {}


def set_console_address(console_password: str, address: str, send=request) -> bool:
    """Gives the master realm the address of the tunnel, or its console cannot sign in.

    Does nothing when it is already so, which also covers a deleted user admin.
    """
    discovery = send(f"{address}/realms/master/.well-known/openid-configuration")
    if discovery.get("issuer") == f"{address}/realms/master":
        return False
    token = send(f"{address}/realms/master/protocol/openid-connect/token", "POST", form={
        "grant_type": "password", "client_id": "admin-cli", "username": "admin",
        "password": console_password})["access_token"]
    send(f"{address}/admin/realms/master", "PUT", body={"attributes": {"frontendUrl": address}},
         token=token)
    return True


def set_redirect_uri(console_password: str, address: str, uri: str, send=request) -> None:
    """A restored realm still returns people to the public address of the region that failed."""
    token = send(f"{address}/realms/master/protocol/openid-connect/token", "POST", form={
        "grant_type": "password", "client_id": "admin-cli", "username": "admin",
        "password": console_password})["access_token"]
    clients = f"{address}/admin/realms/{layers.REALM}/clients"
    client = send(f"{clients}?clientId={layers.KEYCLOAK_CLIENT}", token=token)[0]
    # What is not sent, as the secret of the client, stays as it is.
    send(f"{clients}/{client['id']}", "PUT", token=token,
         body={"clientId": layers.KEYCLOAK_CLIENT, "redirectUris": [uri]})


def configure_console(cloud: Cloud, bastion: str, alb_dns: str, secrets: dict,
                      redirect_uri: str = "") -> None:
    console = cloud.read_secret(secrets["KC_BOOTSTRAP_ADMIN_PASSWORD"])
    address = f"http://localhost:{layers.CONSOLE_PORT}/auth"
    with tunnel(cloud, bastion, alb_dns, 80, layers.CONSOLE_PORT):
        until("Keycloak behind the load balancer",
              lambda: request(f"{address}/realms/master/.well-known/openid-configuration"), 300, 10)
        if set_console_address(console, address):
            say("The console of Keycloak signs in through the tunnel.")
        if redirect_uri:
            try:
                set_redirect_uri(console, address, redirect_uri)
                say("Keycloak returns sign-ins to the new public address.")
            except (urllib.error.URLError, KeyError, IndexError):
                # The user admin may have been replaced by a personal one.
                say("Keycloak was NOT updated: set the address of return of its client by hand "
                    "(infra/guides/recovery.md).")


# --- Checks ----------------------------------------------------------------------------------

def wait_for_services(cloud: Cloud, cluster: str, expected: dict) -> None:
    """`expected` maps each ECS service name to the image it must be running: the services carry
    the prefix of the environment, while the images are named by container."""
    arns = cloud.aws("ecs", "list-services", "--cluster", cluster,
                     "--query", "serviceArns", "--output", "text").split()
    say(f"Waiting for {len(arns)} services to be stable.")

    def stable():
        for start in range(0, len(arns), 10):
            batch = arns[start:start + 10]
            described = json.loads(cloud.aws(
                "ecs", "describe-services", "--cluster", cluster,
                "--services", *batch, "--output", "json"))
            services = described.get("services", [])
            if len(services) != len(batch):
                return False
            for service in services:
                deployments = service.get("deployments", [])
                if (service.get("status") != "ACTIVE"
                        or service.get("runningCount") != service.get("desiredCount")
                        or service.get("pendingCount", 0) != 0
                        or not deployments
                        or any(d.get("rolloutState") != "COMPLETED" for d in deployments)):
                    return False
        return True
    # ECS only waits for runningCount == desiredCount with one deployment, so a deployment that is
    # still rolling out or waiting for its ALB health checks passes that wait. Requiring every
    # deployment to be COMPLETED keeps the next steps from running against services still starting.
    until("the services to be stable", stable, 900)
    # ECS rolls a failed deployment back and stays stable, so the running image is compared.
    for service, image in expected.items():
        definition = cloud.aws("ecs", "describe-services", "--cluster", cluster,
                               "--services", service,
                               "--query", "services[0].taskDefinition", "--output", "text")
        running = cloud.aws("ecs", "describe-task-definition", "--task-definition", definition,
                            "--query", "taskDefinition.containerDefinitions[0].image",
                            "--output", "text")
        if running != image:
            raise DeployError(f"{service} was rolled back: read its stopped tasks and its log.")


def check_public_api(public_url: str) -> None:
    # The gateway publishes what is below the realm, never the address of the realm itself.
    for path in ("/v1/login-methods",
                 f"/auth/realms/{layers.REALM}/.well-known/openid-configuration"):
        until(f"{path} through API Gateway",
              lambda path=path: request(public_url + path) is not None, 600, 10)
    say("The API and the sign-in of Keycloak answer through API Gateway.")


def check_module_c(public_url: str) -> None:
    """The authorizer answers 401 before the ALB, which proves the route is published.

    The running image and the health of the target group already prove that AUL started.
    """
    def answers(path: str) -> bool:
        try:
            request(public_url + path)
            return True
        except urllib.error.HTTPError as error:
            return error.code in (401, 403)

    until("/v1/aulas through API Gateway", lambda: answers("/v1/aulas"), 600, 10)
    say("The routes of Module C are published through API Gateway.")


# --- Order -----------------------------------------------------------------------------------

def running_images(cloud: Cloud) -> dict:
    found = {}
    for resource in cloud.resources("60-platform"):
        if resource["type"] == "aws_ecs_task_definition":
            for container in json.loads(resource["values"]["container_definitions"]):
                found[container["name"]] = container["image"]
    return found


def n8n_image() -> str:
    example = (TERRAFORM_ROOT / "compositions" / "65-n8n" / "qa.tfvars.example").read_text(
        encoding="utf-8")
    return re.search(r'^image\s*=\s*"([^"]+)"', example, re.MULTILINE)[1]


def bastion_image(cloud: Cloud) -> str:
    """The one the bastion has, so that a new release does not replace it on every run."""
    for resource in cloud.resources("57-connectivity"):
        if resource["type"] == "aws_instance":
            return resource["values"]["ami"]
    return cloud.aws("ssm", "get-parameter", "--name",
                     "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64",
                     "--query", "Parameter.Value", "--output", "text")


def deploy_module_c(cloud: Cloud, s, net: dict, instance: str, cluster: dict,
                    kafka: dict, images: dict, bastion_security_group_id: str) -> dict:
    """Layers 80 to 83 of Module C, in order, with the bastion where they cannot be reached."""
    data = cloud.apply("80-modulo-c",
                       layers.module_c_data(s, net, kafka, bastion_security_group_id))
    network, host = to_tunnel()
    # The databases only accept connections from inside the VPC.
    with tunnel(cloud, instance, data["rds_address"], 5432, 15432):
        cloud.apply("81-modulo-c-databases",
                    layers.module_c_databases(s, host, 15432),
                    network_host=bool(network))
    # Kafka advertises the NLB name, so the tunnel keeps its port and the name is aliased to it.
    # Only a Linux runner shares its network with the container, which is what the alias needs.
    if not network:
        raise DeployError("The Module C topics need host networking: run the deployment on Linux.")
    broker, _, port = kafka["kafka_bootstrap_servers"].rpartition(":")
    with tunnel(cloud, instance, broker, int(port), int(port)):
        cloud.apply("82-modulo-c-topics", layers.module_c_topics(s, kafka["kafka_bootstrap_servers"]),
                    network_host=True, hosts={broker: host})
    return cloud.apply("83-modulo-c-ecs", layers.module_c_ecs(s, net, cluster, kafka, images))


def verify_module_b_secret_permissions(cloud: Cloud, config: dict) -> None:
    checks = [(config["task_role_arns"]["PEO"], config["crypto_secret_arn"])]
    checks += [(config["execution_role_arns"][code], config["service_secret_arns"][code][kind])
               for code in ("PEO", "ACA") for kind in ("runtime", "migration")]
    for role, arn in checks:
        result = json.loads(cloud.aws("iam", "simulate-principal-policy", "--policy-source-arn", role,
                                      "--action-names", "secretsmanager:GetSecretValue",
                                      "--resource-arns", arn, "--output", "json"))
        decisions = result.get("EvaluationResults", [])
        if len(decisions) != 1 or decisions[0].get("EvalDecision") != "allowed":
            raise DeployError("Module B IAM cannot read a required secret.")
        metadata = json.loads(cloud.aws("secretsmanager", "describe-secret", "--secret-id", arn,
                                        "--output", "json"))
        if metadata.get("KmsKeyId"):
            key = json.loads(cloud.aws("kms", "describe-key", "--key-id", metadata["KmsKeyId"],
                                       "--output", "json"))["KeyMetadata"]
            if key.get("KeyManager") != "AWS":
                result = json.loads(cloud.aws(
                    "iam", "simulate-principal-policy", "--policy-source-arn", role,
                    "--action-names", "kms:Decrypt", "--resource-arns", key["Arn"],
                    "--context-entries",
                    f"ContextKeyName=kms:ViaService,ContextKeyValues=secretsmanager.{cloud.settings.region}.amazonaws.com,ContextKeyType=string",
                    f"ContextKeyName=kms:EncryptionContext:SecretARN,ContextKeyValues={arn},ContextKeyType=string",
                    "--output", "json"))
                decisions = result.get("EvaluationResults", [])
                if len(decisions) != 1 or decisions[0].get("EvalDecision") != "allowed":
                    raise DeployError("Module B IAM cannot decrypt a required secret.")


def prepare_module_b(cloud: Cloud, env) -> dict | None:
    """Read-only checks before any state or infrastructure changes."""
    cloud.module_b_lab_qa = lab_qa_enabled(cloud.settings, env)
    requested = env.get("MODULE_B_DEPLOY", "").lower()
    if requested in ("", "false"):
        return None
    if requested != "true":
        raise DeployError("MODULE_B_DEPLOY must be true or false.")
    if cloud.settings.production:
        raise DeployError("Composition 84 is QA-only; Module B production is not enabled.")
    try:
        config = json.loads(env.get("MODULE_B_CONFIG", ""))
        bootstrap = config.get("bootstrap")
        if bootstrap is not None:
            if not isinstance(bootstrap, dict) or bootstrap.get("new_installation") is not True or bootstrap.get("writers_stopped") is not True:
                raise DeployError("Initial Module B deployment requires explicit new-installation and stopped-writer attestations.")
            names = bootstrap.get("service_secret_names", {})
            try:
                secret_names = [names[code][kind] for code in ("PEO", "ACA") for kind in ("runtime", "migration")]
                secret_names.append(bootstrap["crypto_secret_name"])
            except (KeyError, TypeError):
                raise DeployError("Initial Module B secret names are incomplete.") from None
            if (len(set(secret_names)) != 5 or not all(isinstance(name, str) and
                    re.fullmatch(r"[A-Za-z0-9/_+=.@-]{1,400}", name) for name in secret_names) or
                    type(bootstrap.get("max_encryptions")) is not int or
                    not 1 <= bootstrap["max_encryptions"] <= 1_000_000):
                raise DeployError("Invalid initial Module B secret names or encryption limit.")
            # Validate infrastructure before creating secrets. These identifiers are never sent to AWS.
            fake = lambda name: f"arn:aws:secretsmanager:{cloud.settings.region}:{cloud.settings.account}:secret:{name}"
            config["service_secret_arns"] = {code: {kind: fake(names[code][kind]) for kind in ("runtime", "migration")}
                                             for code in ("PEO", "ACA")}
            config["crypto_secret_arn"] = fake(bootstrap["crypto_secret_name"])
        module_b.validate_config(config, lab_account=cloud.settings.account if cloud.module_b_lab_qa else None)
        with urllib.request.urlopen(config["oidc_jwk_set_uri"], timeout=15) as response:
            if not module_b.https(response.geturl()):
                raise DeployError("Module B JWKS redirected to an insecure URL.")
            jwks = json.loads(response.read(1_048_577))
        if not isinstance(jwks, dict) or not isinstance(jwks.get("keys"), list) or not jwks["keys"]:
            raise DeployError("Module B JWKS does not contain signing keys.")
        for name in ("name_prefix", "cluster_arn", "vpc_id", "vpc_cidr_block",
                     "database_security_group_id", "alb_listener_arn", "alb_security_group_id"):
            if not isinstance(config.get(name), str) or not config[name].strip():
                raise DeployError(f"Missing Module B input: {name}.")
        region, account = cloud.settings.region, cloud.settings.account
        if (not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,39}", config["name_prefix"]) or
                not re.fullmatch(r"vpc-[a-f0-9]+", config["vpc_id"]) or
                not all(re.fullmatch(r"sg-[a-f0-9]+", config[name]) for name in
                        ("database_security_group_id", "alb_security_group_id")) or
                not re.fullmatch(rf"arn:aws:ecs:{re.escape(region)}:{account}:cluster/[A-Za-z0-9_-]+", config["cluster_arn"]) or
                not re.fullmatch(rf"arn:aws:elasticloadbalancing:{re.escape(region)}:{account}:listener/app/[A-Za-z0-9-]+/[a-f0-9]+/[a-f0-9]+", config["alb_listener_arn"])):
            raise DeployError("Invalid Module B platform identifier.")
        subnets = config.get("private_subnet_ids")
        if not isinstance(subnets, list) or len(set(subnets)) < 2 or not all(
                isinstance(value, str) and re.fullmatch(r"subnet-[a-f0-9]+", value) for value in subnets):
            raise DeployError("Module B requires two distinct private subnets.")
        vpcs = json.loads(cloud.aws("ec2", "describe-vpcs", "--vpc-ids", config["vpc_id"],
                                     "--output", "json")).get("Vpcs", [])
        if len(vpcs) != 1 or vpcs[0].get("CidrBlock") != config["vpc_cidr_block"]:
            raise DeployError("Module B VPC CIDR does not match AWS.")
        groups = json.loads(cloud.aws("ec2", "describe-security-groups", "--group-ids",
                                       config["database_security_group_id"], config["alb_security_group_id"],
                                       "--output", "json")).get("SecurityGroups", [])
        if (len(groups) != 2 or {group.get("GroupId") for group in groups} !=
                {config["database_security_group_id"], config["alb_security_group_id"]} or
                any(group.get("VpcId") != config["vpc_id"] for group in groups)):
            raise DeployError("Module B security groups do not belong to the configured VPC.")
        secret_arns = [config["master_secret_arn"]] + [
            config["service_secret_arns"][code][kind]
            for code in ("PEO", "ACA") for kind in ("runtime", "migration")]
        for index, arn in enumerate(secret_arns[:1] if bootstrap is not None else secret_arns):
            secret = json.loads(cloud.read_secret(arn))
            if not isinstance(secret, dict) or not isinstance(secret.get("password"), str) or not secret["password"]:
                raise DeployError("Module B database secret is missing its password.")
            cloud.hide(secret["password"])
            if index == 0 and (not isinstance(secret.get("username"), str) or not secret["username"]):
                raise DeployError("Module B master secret is missing its username.")
        all_secrets = secret_arns + [config["crypto_secret_arn"]]
        if any(arn.split(":")[3:5] != [cloud.settings.region, cloud.settings.account] for arn in all_secrets):
            raise DeployError("Module B secrets must belong to the target account and region.")
        all_roles = list(config["execution_role_arns"].values()) + list(config["task_role_arns"].values())
        if any(role.split(":")[4] != cloud.settings.account for role in all_roles):
            raise DeployError("Module B roles must belong to the target account.")
        if bootstrap is None:
            verify_module_b_secret_permissions(cloud, config)
        for code, service in (("PEO", "people-service"), ("ACA", "academic-service")):
            repositories = json.loads(cloud.aws("ecr", "describe-repositories", "--repository-names",
                                                service, "--output", "json"))["repositories"]
            if len(repositories) != 1 or repositories[0].get("imageTagMutability") != "IMMUTABLE":
                raise DeployError(f"{service} requires an immutable ECR repository.")
            images = json.loads(cloud.aws("ecr", "describe-images", "--repository-name", service,
                                          "--image-ids", f"imageDigest={config['image_digests'][code]}",
                                          "--output", "json"))["imageDetails"]
            if len(images) != 1 or images[0].get("imageDigest") != config["image_digests"][code]:
                raise DeployError(f"Missing image digest for {service}.")
            if not built_from_this_code(images, service, matches=same_source):
                raise DeployError(f"The image of {service} was not built from this code.")
        return config
    except (KeyError, TypeError, json.JSONDecodeError, module_b.PreflightError) as error:
        raise DeployError(f"Invalid Module B configuration: {type(error).__name__}.") from None


def verify_module_b_tls(host: str, port: int, ca: Path) -> None:
    """Negotiate PostgreSQL TLS through SSM, verifying the original writer hostname."""
    with socket.create_connection(("127.0.0.1", port), timeout=10) as connection:
        connection.sendall(struct.pack("!II", 8, 80877103))
        if connection.recv(1) != b"S":
            raise DeployError("Module B database refused TLS.")
        context = ssl.create_default_context(cafile=str(ca))
        with context.wrap_socket(connection, server_hostname=host):
            pass


def migrate_module_b(cloud: Cloud, config: dict, port: int) -> None:
    """Run each scanned service image's Flyway entry point, without starting either service."""
    registry = f"{cloud.settings.account}.dkr.ecr.{cloud.settings.region}.amazonaws.com"
    token = cloud.hide(cloud.aws("ecr", "get-login-password"))
    if not token:
        raise DeployError("ECR did not provide a login token for migrations.")
    with tempfile.TemporaryDirectory(dir=cloud.work) as auth:
        base_env = os.environ | {"DOCKER_CONFIG": auth}
        cloud.command(["docker", "login", "--username", "AWS", "--password-stdin", registry],
                      "ECR migration login", stdin=token + "\n", env=base_env)
        for code, service, database, username, main in (
            ("PEO", "people-service", "people", "peo_migrator", "ec.edu.mentora.peo.FlywayStandalone"),
            ("ACA", "academic-service", "academic", "aca_migrator", "ec.edu.mentora.aca.FlywayStandalone"),
        ):
            secret = json.loads(cloud.read_secret(config["service_secret_arns"][code]["migration"]))
            if not isinstance(secret, dict) or not isinstance(secret.get("password"), str) or not secret["password"]:
                raise DeployError(f"Missing {code} migration password.")
            password_value = cloud.hide(secret["password"])
            host = config["database_host"]
            image = cloud.settings.image(service, config["image_digests"][code])
            cloud.command(["docker", "pull", image], f"Pull scanned {code} image", env=base_env)
            environment = base_env | {"DB_MIGRATION_USER": username, "DB_MIGRATION_PASSWORD": password_value,
                "DB_MIGRATION_URL": f"jdbc:postgresql://{host}:{port}/{database}?sslmode=verify-full&sslrootcert=/work/module-b-rds-ca.pem",
                "LOADER_MAIN": main}
            cloud.command(["docker", "run", "--rm", "--network", "host", "--add-host", f"{host}:127.0.0.1",
                           "--read-only", "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
                           "--tmpfs", "/tmp:rw,noexec,nosuid,size=64m", "-v", f"{cloud.work}:/work:ro",
                           "-e", "DB_MIGRATION_USER", "-e", "DB_MIGRATION_PASSWORD", "-e", "DB_MIGRATION_URL",
                           "-e", "LOADER_MAIN", "--entrypoint", "java", image, "-cp", "/app/app.jar",
                           "org.springframework.boot.loader.launch.PropertiesLauncher"],
                          f"Run {code} Flyway migrations", env=environment)


def verify_module_b_counter(cloud: Cloud, config: dict, port: int) -> str:
    """Require an explicitly provisioned authority row, without changing it."""
    try:
        authority_value = cloud.read_secret(config["crypto_secret_arn"])
        authority = json.loads(authority_value)
        module_b.validate(config, authority, lab_account=cloud.settings.account if getattr(cloud, "module_b_lab_qa", False) is True else None)
        migration = json.loads(cloud.read_secret(config["service_secret_arns"]["PEO"]["migration"]))
        name = authority["active_id"]
        version = authority["active_version"]
        epoch = str(uuid.UUID(authority["epoch"]))
        limit = authority["max_encryptions"]
        password_value = cloud.hide(migration["password"])
        sql = ("SELECT count(*) FROM public.peo_clave_uso WHERE clave_id = "
               f"'{name}' AND version = {version} AND epoca = '{epoch}'::uuid "
               f"AND habilitada AND limite = {limit} AND usos < limite;")
        output = cloud.command(
            ["docker", "run", "--rm", "-i", "--network", "host", "--add-host",
             f"{config['database_host']}:127.0.0.1", "-v", f"{cloud.work}:/work:ro",
             "-e", "PGPASSWORD", "-e", "PGSSLMODE=verify-full", "-e", "PGSSLROOTCERT=/work/module-b-rds-ca.pem",
             POSTGRES_IMAGE, "psql", "-v", "ON_ERROR_STOP=1", "-tA", "-h", config["database_host"],
             "-p", str(port), "-U", "peo_migrator", "-d", "people"],
            "Module B cryptographic counter check", stdin=sql,
            env=os.environ | {"PGPASSWORD": password_value})
        if output.strip() != "1":
            raise DeployError("Module B encryption counter is absent, disabled or inconsistent.")
        return authority_value
    except (KeyError, TypeError, json.JSONDecodeError, module_b.PreflightError) as error:
        raise DeployError(f"Invalid Module B encryption authority: {type(error).__name__}.") from None


def verify_module_b_ready(cloud: Cloud, config: dict, outputs: dict) -> None:
    arns = outputs["service_arns"]
    if set(arns) != {"PEO", "ACA"}:
        raise DeployError("Module B did not return both service ARNs.")
    cluster = config["cluster_arn"]
    cloud.aws("ecs", "wait", "services-stable", "--cluster", cluster, "--services", arns["PEO"], arns["ACA"])
    descriptions = json.loads(cloud.aws("ecs", "describe-services", "--cluster", cluster,
                                         "--services", arns["PEO"], arns["ACA"], "--output", "json"))
    services = descriptions.get("services", [])
    if descriptions.get("failures") or len(services) != 2:
        raise DeployError("Module B ECS services are unavailable.")
    expected = {arns["PEO"]: ("people-service", config["image_digests"]["PEO"]),
                arns["ACA"]: ("academic-service", config["image_digests"]["ACA"])}
    if {service.get("serviceArn") for service in services} != set(expected):
        raise DeployError("Module B ECS returned unexpected services.")
    for service in services:
        if service.get("runningCount", 0) < 1 or service.get("runningCount") != service.get("desiredCount"):
            raise DeployError("Module B ECS service is not ready.")
        definition = json.loads(cloud.aws("ecs", "describe-task-definition", "--task-definition",
                                           service["taskDefinition"], "--output", "json"))
        containers = definition["taskDefinition"]["containerDefinitions"]
        name, digest = expected[service["serviceArn"]]
        expected_image = cloud.settings.image(name, digest)
        if len(containers) != 1 or containers[0].get("name") != name or containers[0].get("image") != expected_image:
            raise DeployError("Module B ECS rolled back or is running unexpected images.")
        listed = json.loads(cloud.aws("ecs", "list-tasks", "--cluster", cluster, "--service-name",
                                      service["serviceArn"], "--desired-status", "RUNNING", "--output", "json"))
        task_arns = listed.get("taskArns", [])
        if len(task_arns) != service["runningCount"]:
            raise DeployError("Module B task count does not match ECS.")
        tasks = json.loads(cloud.aws("ecs", "describe-tasks", "--cluster", cluster, "--tasks",
                                     *task_arns, "--output", "json"))
        if tasks.get("failures") or len(tasks.get("tasks", [])) != len(task_arns) or any(
                task.get("healthStatus") != "HEALTHY" for task in tasks["tasks"]):
            raise DeployError("Module B task health check is not healthy.")
    targets = json.loads(cloud.aws("elbv2", "describe-target-health", "--target-group-arn",
                                   outputs["peo_target_group_arn"], "--output", "json"))
    health = targets.get("TargetHealthDescriptions", [])
    if not health or any(item["TargetHealth"]["State"] != "healthy" for item in health):
        raise DeployError("PEO target group is not healthy.")


def prepare_module_b_initial_secrets(cloud: Cloud, config: dict) -> bool:
    """Create only absent DB secrets. Return whether an authority already exists."""
    bootstrap = config["bootstrap"]
    names = bootstrap["service_secret_names"]
    existing = cloud.secret_arn(bootstrap["crypto_secret_name"])
    if not existing and cloud.resources("84-modulo-b-ecs"):
        raise DeployError("Existing Module B ECS state requires recovery, not initial key generation.")
    found = {(code, kind): cloud.secret_arn(names[code][kind])
             for code in ("PEO", "ACA") for kind in ("runtime", "migration")}
    if any(not arn for arn in found.values()) and (existing or cloud.resources("79-modulo-b-databases")):
        raise DeployError("A database secret is missing after initialization; automatic replacement is forbidden.")
    arns = {}
    for code in ("PEO", "ACA"):
        arns[code] = {}
        for kind in ("runtime", "migration"):
            arn = found[code, kind] or cloud.write_secret(names[code][kind], json.dumps({"password": password()}))
            secret = json.loads(cloud.read_secret(arn))
            if not isinstance(secret, dict) or not isinstance(secret.get("password"), str) or not secret["password"]:
                raise DeployError("Existing Module B database secret is invalid; it will not be replaced.")
            cloud.hide(secret["password"])
            arns[code][kind] = arn
    config["service_secret_arns"] = arns
    if existing:
        config["crypto_secret_arn"] = existing
    else:
        # Never manufacture a new authority for an already-managed ECS deployment.
        config["crypto_secret_arn"] = ""
    check = dict(config)
    if not existing:
        check["crypto_secret_arn"] = (f"arn:aws:secretsmanager:{cloud.settings.region}:"
                                      f"{cloud.settings.account}:secret:{bootstrap['crypto_secret_name']}")
    module_b.validate_config(check, lab_account=cloud.settings.account if getattr(cloud, "module_b_lab_qa", False) is True else None)
    all_arns = [config["master_secret_arn"], check["crypto_secret_arn"]] + list(found_arn for service in arns.values() for found_arn in service.values())
    if any(arn.split(":")[3:5] != [cloud.settings.region, cloud.settings.account] for arn in all_arns):
        raise DeployError("Module B secrets must belong to the target account and region.")
    return bool(existing)


def initialize_module_b_authority(cloud: Cloud, config: dict, bastion: str) -> None:
    """Initialize only a genuinely new deployment with a stopped-writer attestation."""
    name = config["name_prefix"] + "-people-service"
    result = json.loads(cloud.aws("ecs", "describe-services", "--cluster", config["cluster_arn"],
                                  "--services", name, "--output", "json"))
    failures = result.get("failures", [])
    if any(item.get("reason") != "MISSING" for item in failures):
        raise DeployError("Cannot verify whether PEO writers are stopped.")
    services = result.get("services", [])
    if len(services) + len(failures) != 1:
        raise DeployError("Cannot establish PEO service state.")
    for service in services:
        if service.get("status") != "INACTIVE" or service.get("runningCount", 0) or service.get("pendingCount", 0):
            raise DeployError("PEO writers must be stopped before initial key provisioning.")
    bootstrap = config["bootstrap"]
    helper = load("module_b_crypto_bootstrap", "bootstrap-module-b-crypto.py")
    try:
        arn = helper.initialize(cloud, config["database_host"], bastion,
                                config["service_secret_arns"]["PEO"]["migration"],
                                bootstrap["crypto_secret_name"], bootstrap["max_encryptions"],
                                writers_stopped=True, new_installation=True,
                                kms_key_arn=config.get("crypto_kms_key_arn", ""))
    except Exception:
        raise DeployError("Initial authority provisioning failed; keep writers stopped and review recovery.") from None
    config["crypto_secret_arn"] = arn


def snapshot_module_b_tasks(cloud: Cloud, config: dict) -> dict:
    names = [config["name_prefix"] + "-" + service for service in ("people-service", "academic-service")]
    result = json.loads(cloud.aws("ecs", "describe-services", "--cluster", config["cluster_arn"],
                                  "--services", *names, "--output", "json"))
    services, failures = result.get("services", []), result.get("failures", [])
    if len(services) + len(failures) != 2 or any(f.get("reason") != "MISSING" for f in failures):
        raise DeployError("Cannot capture previous Module B services for rollback.")
    snapshot = {}
    for service in services:
        name = service.get("serviceName")
        if name not in names or name in snapshot or service.get("status") != "ACTIVE" or not service.get("taskDefinition"):
            raise DeployError("Unexpected Module B service state before deployment.")
        if name == names[0]:
            definition = json.loads(cloud.aws("ecs", "describe-task-definition", "--task-definition",
                                               service["taskDefinition"], "--output", "json"))
            containers = definition["taskDefinition"]["containerDefinitions"]
            if len(containers) != 1:
                raise DeployError("Cannot safely roll back the previous PEO task.")
            env = {item.get("name"): item.get("value") for item in containers[0].get("environment", [])}
            if env.get("PEO_CRYPTO_AWS_ENABLED") != "true" or env.get("PEO_CRYPTO_AWS_SECRET_ARN") != config["crypto_secret_arn"]:
                raise DeployError("Previous PEO task uses a different cryptographic authority.")
        snapshot[name] = service["taskDefinition"]
    return snapshot


def rollback_module_b_tasks(cloud: Cloud, config: dict, snapshot: dict, authority: str) -> None:
    names = [config["name_prefix"] + "-" + service for service in ("people-service", "academic-service")]
    if snapshot:
        if cloud.read_secret(config["crypto_secret_arn"]) != authority:
            raise DeployError("Authority changed; automatic application rollback is unsafe.")
        for name, task_definition in snapshot.items():
            cloud.aws("ecs", "update-service", "--cluster", config["cluster_arn"],
                      "--service", name, "--task-definition", task_definition, "--output", "json")
    if len(snapshot) < len(names):
        result = json.loads(cloud.aws("ecs", "describe-services", "--cluster", config["cluster_arn"],
                                      "--services", *names, "--output", "json"))
        if any(item.get("reason") != "MISSING" for item in result.get("failures", [])):
            raise DeployError("Cannot determine which new Module B services must be stopped.")
        services = result.get("services", [])
        if len(services) + len(result.get("failures", [])) != 2:
            raise DeployError("Incomplete Module B service state during rollback.")
        for service in services:
            if service.get("serviceName") not in names:
                raise DeployError("Unexpected service during Module B rollback.")
            if service["serviceName"] not in snapshot:
                cloud.aws("ecs", "update-service", "--cluster", config["cluster_arn"],
                          "--service", service["serviceName"], "--desired-count", "0", "--output", "json")


def deploy_module_b(cloud: Cloud, config: dict, bastion: str) -> None:
    """Apply B states in dependency order; 78 is deliberately not used."""
    if WINDOWS:
        raise DeployError("Module B RDS forwarding requires Linux host networking.")
    s = cloud.settings
    ca = cloud.work / "module-b-rds-ca.pem"
    bundle = ROOT / "infra" / "rds" / "global-bundle.crt"
    import hashlib
    if hashlib.sha256(bundle.read_bytes()).hexdigest() != "90a6f1a7978a1b1b096dca6c57511ca48d3b8cf052f8e704baf358f34ea2f21b":
        raise DeployError("Module B RDS CA bundle does not match the reviewed version.")
    shutil.copyfile(bundle, ca)
    initial = "bootstrap" in config
    existing_authority = prepare_module_b_initial_secrets(cloud, config) if initial else True
    roles = config["execution_role_arns"]
    security_variables = {
        "region": s.region, "secret_arns": config["service_secret_arns"],
        "execution_roles": {code: arn.rsplit("/", 1)[-1] for code, arn in roles.items()},
        "task_role_arns": config["task_role_arns"], "peo_crypto_secret_arn": config["crypto_secret_arn"],
        "peo_crypto_kms_key_arn": config.get("crypto_kms_key_arn", ""),
        "attach_execution_policies": False, "attach_peo_crypto_policy": False,
        "allow_shared_lab_role": getattr(cloud, "module_b_lab_qa", False) is True,
        "lab_environment": "qa" if getattr(cloud, "module_b_lab_qa", False) is True else "",
    }
    security = cloud.apply("77-modulo-b-security", security_variables)
    with socket.socket() as reservar:
        reservar.bind(("127.0.0.1", 0))
        local_port = reservar.getsockname()[1]
    host = config["database_host"]
    with tunnel(cloud, bastion, host, 5432, local_port):
        verify_module_b_tls(host, local_port, ca)
        cloud.module_b_tunnel_host = host
        try:
            cloud.apply("79-modulo-b-databases", {
                "region": s.region, "database_host": host, "database_port": local_port,
                "database_ca_path": "/work/module-b-rds-ca.pem",
                "master_secret_arn": config["master_secret_arn"],
                "service_secret_arns": config["service_secret_arns"],
            })
            migrate_module_b(cloud, config, local_port)
            if initial and not existing_authority:
                initialize_module_b_authority(cloud, config, bastion)
                security_variables["peo_crypto_secret_arn"] = config["crypto_secret_arn"]
                security = cloud.apply("77-modulo-b-security", security_variables)
            if initial:
                module_b.validate_config(config, lab_account=s.account if getattr(cloud, "module_b_lab_qa", False) is True else None)
                verify_module_b_secret_permissions(cloud, config)
            verified_authority = verify_module_b_counter(cloud, config, local_port)
        finally:
            cloud.module_b_tunnel_host = None
    variables = {name: config[name] for name in (
        "name_prefix", "cluster_arn", "vpc_id", "vpc_cidr_block", "private_subnet_ids",
        "database_host", "database_security_group_id", "alb_listener_arn", "alb_security_group_id",
        "oidc_issuer_uri", "oidc_jwk_set_uri", "oidc_audience", "https_egress_cidr")}
    variables.update({"region": s.region, "database_ca_path": "/app/rds-ca.pem",
                      "execution_role_arns": roles, "service_configuration": security["service_configuration"],
                      "image_uris": {code: s.image(service, config["image_digests"][code])
                                     for code, service in (("PEO", "people-service"), ("ACA", "academic-service"))}})
    previous = snapshot_module_b_tasks(cloud, config)
    authority = cloud.read_secret(config["crypto_secret_arn"])
    if authority != verified_authority:
        raise DeployError("The encryption authority changed after the counter check.")
    try:
        outputs = cloud.apply("84-modulo-b-ecs", variables)
        until("Module B readiness", lambda: verify_module_b_ready(cloud, config, outputs) or True, 900, 10)
    except Exception as original:
        try:
            rollback_module_b_tasks(cloud, config, previous, authority)
        except Exception:
            raise DeployError("Module B deployment failed and application rollback needs operator intervention.") from None
        raise original


def verify_module_b_platform(config: dict, net: dict, cluster: dict) -> None:
    alb = cluster.get("alb") or {}
    if (config["vpc_id"] != net["vpc_id"] or
            set(config["private_subnet_ids"]) != set(net["subnet_ids_by_tier"]["aplicacion"]) or
            config["alb_listener_arn"] != alb.get("listener_arn") or
            config["alb_security_group_id"] != alb.get("security_group_id") or
            not config["cluster_arn"].endswith("/" + cluster["cluster_name"])):
        raise DeployError("Module B inputs do not match the shared platform outputs.")


def apply_environment(cloud: Cloud, env, module_b_config=None) -> None:
    s = cloud.settings
    package = Path(env.get("AUTHORIZER_PACKAGE", ""))
    if not package.is_file():
        raise DeployError("AUTHORIZER_PACKAGE does not name the ZIP of the authorizer.")
    shutil.copy(package, cloud.work / "api-authorizer.zip")
    restore = restoring(env, s)
    step(1, "images of this code")
    # Before anything is created: without images there is nothing to deploy.
    images = resolve_images(cloud, env, running_images(cloud))
    saved = latest_backups(cloud) if restore else {}

    step(2, "network and bastion")
    net = cloud.apply("40-network", layers.network(s))
    bastion = cloud.apply("57-connectivity",
                          layers.connectivity(s, net, bastion_image(cloud)))
    instance = sorted(bastion["instance_ids"].values()
                      if isinstance(bastion["instance_ids"], dict) else bastion["instance_ids"])[0]
    step(3, "databases and Valkey")
    def database(layer, variables):
        outputs = cloud.apply(layer, variables)
        # A restored database gets the password of its administrator only on the next apply.
        if restore and not outputs.get("database_master_secret_arn"):
            outputs = cloud.apply(layer, variables)
        return outputs

    identity = database("66-identity-data",
                        layers.identity_data(s, net, bastion, saved.get("identity", "")))
    keycloak = database("67-keycloak-data",
                        layers.keycloak_data(s, net, bastion, saved.get("keycloak", "")))
    tenant = database("64-tenant-data",
                      layers.tenant_data(s, net, bastion, saved.get("tenant", "")))
    audit = database("63-audit-data",
                     layers.audit_data(s, net, bastion, saved.get("audit", "")))
    step(4, "secrets, buckets of the web and of the logs, and database roles")
    secrets, api_key_id = ensure_secrets(cloud, env, identity["valkey_secret_arn"])
    if s.replicates:
        replicate_secrets(cloud, secrets)
    ensure_web_bucket(cloud)
    ensure_logs_bucket(cloud)
    wait_for_bastion(cloud, instance)
    create_database_roles(cloud, instance, identity, keycloak,
                          {"tenant": tenant, "audit": audit}, secrets)
    # Empty on a first start: the brokers need the security groups that 60-platform creates.
    known = cloud.outputs("62-brokers")
    kafka, rabbitmq = known.get("kafka_bootstrap_servers"), known.get("rabbitmq_address")
    eureka = known.get("eureka_url")

    def platform(public=None, alb_dns=None):
        return cloud.apply("60-platform", layers.platform(
            s, net, bastion, identity, keycloak, tenant, audit, images, secrets, public, alb_dns,
            kafka, rabbitmq, eureka))

    def edge(alb):
        return cloud.apply("70-edge", layers.edge(
            s, net, alb, identity, secrets, api_key_id, "/work/api-authorizer.zip"))

    step(5, "services, load balancer and API Gateway")
    cluster = cloud.outputs("60-platform")
    public = cloud.outputs("70-edge")
    if not public.get("public_url"):
        # First start: the gateway needs the load balancer, and Keycloak needs the gateway.
        if not cluster.get("alb"):
            cluster = platform()
        public = edge(cluster["alb"])
    cluster = platform(public, cluster["alb"]["dns_name"])
    public = edge(cluster["alb"])

    step(6, "Kafka, RabbitMQ, Eureka and n8n")
    brokers = cloud.apply(
        "62-brokers", layers.brokers(s, net, cluster, images["eureka-server"], secrets,
                                     bastion["security_group_id"]))
    found = (brokers["kafka_bootstrap_servers"], brokers["rabbitmq_address"],
             brokers.get("eureka_url"))
    if found != (kafka, rabbitmq, eureka):
        kafka, rabbitmq, eureka = found
        cluster = platform(public, cluster["alb"]["dns_name"])
    certificate = cloud.work / "rds-ca.pem"
    with urllib.request.urlopen(f"https://truststore.pki.rds.amazonaws.com/{s.region}/"
                                f"{s.region}-bundle.pem", timeout=60) as response:
        certificate.write_bytes(response.read())
    automation = cloud.apply("65-n8n", layers.n8n(s, net, bastion, cluster, n8n_image(), secrets,
                                                  "/work/rds-ca.pem",
                                                  brokers["nlb_security_group_id"],
                                                  saved.get("n8n", "")))

    # Module C is promoted to QA first; production keeps its current layers until its network
    # offers the three zones that 80-modulo-c requires.
    module_c = {}
    if not s.production:
        step(7, "Module C: data, databases, topics and services")
        module_c = deploy_module_c(cloud, s, net, instance, cluster, brokers, images,
                                   bastion["security_group_id"])

    step(8, "waiting for the services to be stable, up to 15 minutes")
    # The ECS services carry the prefix of the environment; the images are named by container.
    expected = {cluster["services"][name]["name"]: images[name]
                for name in ("identity-service", "tenant-service", "audit-service", "keycloak")}
    expected.update({module_c["ecs_service_names"][service["service"]]: images[service["service"]]
                     for service in layers.MODULE_C.values()} if module_c else {})
    wait_for_services(cloud, cluster["cluster_name"], expected)
    step(9, "institution, console of Keycloak and public check")
    check_institution_state(cloud, instance, identity, secrets)
    configure_console(cloud, instance, cluster["alb"]["dns_name"], secrets,
                      f"{public['public_url']}/v1/redirect-sign-ins/callback" if restore else "")
    check_public_api(public["public_url"])
    if module_c:
        check_module_c(public["public_url"])
    if module_b_config is not None:
        verify_module_b_platform(module_b_config, net, cluster)
        deploy_module_b(cloud, module_b_config, instance)
    # Last: the environment already works if the account does not allow the backups.
    if s.production:
        cloud.apply("68-backups", layers.backups(s, [
            identity["database_arn"], keycloak["database_arn"], automation["database_arn"],
            tenant["database_arn"], audit["database_arn"]]))
    say(f"Environment {s.name} is deployed.")


def settings_from(env):
    name = env.get("ENTORNO", "")
    account = env.get("AWS_ACCOUNT_ID", "")
    region = env.get("AWS_REGION", "")
    if name not in ("qa", "prod"):
        raise DeployError("ENTORNO must be qa or prod.")
    if not re.fullmatch(r"[0-9]{12}", account) or region not in REGIONS:
        if env.get("PERMITIR_DESPLIEGUE_AWS", "").strip().lower() != "true":
            raise Skipped("PERMITIR_DESPLIEGUE_AWS is not true.")
        raise DeployError("Set AWS_ACCOUNT_ID and a supported AWS_REGION.")
    tag = run(["git", "-C", str(ROOT), "describe", "--tags", "--abbrev=0"])
    return layers.Settings(
        name=name, account=account, region=region,
        bucket=env.get("TF_STATE_BUCKET") or f"mentora-{name}-state-{account}-{region}",
        web_bucket=env.get("WEB_BUCKET") or f"mentora-{name}-web-{account}-{region}",
        cost_center=env.get("COST_CENTER") or "academico",
        version=tag.stdout.strip() if tag.returncode == 0 else "cd")


def report_deployed(env) -> None:
    """Tells the workflow that something was deployed: a skipped environment ends green too."""
    path = env.get("GITHUB_OUTPUT")
    if path:
        with open(path, "a", encoding="utf-8") as output:
            output.write("deployed=true\n")


def main(arguments: list[str]) -> int:
    if arguments not in (["images"], ["registry"], ["apply"]):
        print("Usage: deploy-environment.py images|registry|apply", file=sys.stderr)
        return 2
    try:
        settings = settings_from(os.environ)
        lab_qa_enabled(settings, os.environ)
        with tempfile.TemporaryDirectory() as temp:
            cloud = Cloud(settings, Path(temp))
            check_account(os.environ, cloud)
            if arguments == ["images"]:
                report_missing_images(cloud, os.environ)
                return 0
            b_config = prepare_module_b(cloud, os.environ) if arguments == ["apply"] else None
            if b_config is not None:
                cloud.module_b_backend = validate_module_b_state_backend(cloud, os.environ)
            enabled = os.environ.get("MODULE_B_DEPLOY", "").lower()
            if enabled not in ("", "false", "true"):
                raise DeployError("MODULE_B_DEPLOY must be true or false.")
            if enabled == "true" and settings.production:
                raise DeployError("Module B deployment is blocked in production.")
            ensure_state(cloud)
            # QA prepares the repositories in a job of its own, before publishing to them.
            if arguments == ["registry"] or settings.production:
                ensure_repositories(cloud, enabled == "true")
            if arguments == ["apply"]:
                if b_config is None:
                    apply_environment(cloud, os.environ)
                else:
                    apply_environment(cloud, os.environ, b_config)
                report_deployed(os.environ)
    except Skipped as reason:
        print(f"::warning::Nothing was changed. {reason}")
        say(f"Nothing was changed. {reason}")
    except (DeployError, promotion.PromotionError, OSError, ValueError, KeyError) as error:
        print(f"::error::Deployment failed: {error}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
