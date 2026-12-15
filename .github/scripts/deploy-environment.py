"""Create or update one environment in an AWS laboratory, layer by layer, and deploy its images.

Usage:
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
                  if "delete" in change["change"]["actions"] and change["type"] in PROTECTED)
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
        command = ["docker", "run", "--rm", "--user", user, *network, *aliases, *cache,
                   "-e", "AWS_ACCESS_KEY_ID", "-e", "AWS_SECRET_ACCESS_KEY",
                   "-e", "AWS_SESSION_TOKEN", "-e", "TF_IN_AUTOMATION=1",
                   "-e", f"TF_DATA_DIR=/work/data/{layer}",
                   "-v", f"{TERRAFORM_ROOT}:/src", "-v", f"{self.work}:/work",
                   "-w", f"/src/compositions/{layer}", TERRAFORM_IMAGE, *args]
        return self.command(command, f"terraform {args[0]} of {layer}", on_line=on_line)

    def init(self, layer: str, network_host=False, hosts: dict | None = None) -> None:
        if layer in self.initialized:
            return
        s = self.settings
        lock = TERRAFORM_ROOT / "compositions" / layer / ".terraform.lock.hcl"
        self.terraform(
            layer, "init", "-input=false", "-no-color",
            *(["-lockfile=readonly"] if lock.is_file() else []),
            f"-backend-config=bucket={s.bucket}", f"-backend-config=key={layers.STATE_KEYS[layer]}",
            f"-backend-config=region={s.region}", "-backend-config=encrypt=true",
            f"-backend-config=kms_key_id={s.key_alias}", "-backend-config=use_lockfile=true",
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


def create_bucket(cloud: Cloud, bucket: str) -> None:
    region = cloud.settings.region
    extra = [] if region == "us-east-1" else [
        "--create-bucket-configuration", f"LocationConstraint={region}"]
    cloud.aws("s3api", "create-bucket", "--bucket", bucket, *extra)


def ensure_repositories(cloud: Cloud) -> None:
    """The image repositories. QA and production in one account share them."""
    managed = {resource.get("index") for resource in cloud.resources("15-shared")
               if resource["type"] == "aws_ecr_repository"}
    wanted = [name for name in sorted(layers.IMAGE_SOURCES)
              if name in managed or cloud.find(
                  "ecr", "describe-repositories", "--repository-names", name) is None]
    # Applied before anything is published: only images pushed afterwards are copied.
    if wanted or cloud.settings.replicates:
        cloud.apply("15-shared", layers.shared(cloud.settings, wanted))


# --- Images ----------------------------------------------------------------------------------

def same_source(commit: str, service: str, runner=run) -> bool:
    return runner(["git", "-C", str(ROOT), "diff", "--quiet", commit, "HEAD", "--",
                   *layers.IMAGE_SOURCES[service], ":(exclude,glob)**/README.md"]).returncode == 0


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
                          secrets: dict) -> None:
    databases = (
        (identity, layers.IDENTITY_DATABASE, "identity-roles.sql",
         {"__APP__": "DB_PASSWORD", "__MIGRATION__": "DB_MIGRATION_PASSWORD"}),
        (keycloak, "keycloak", "keycloak-roles.sql", {"__PASSWORD__": "KC_DB_PASSWORD"}),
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


def load_institution_state(cloud: Cloud, bastion: str, identity: dict, secrets: dict) -> None:
    """Marks the institution ACTIVE: until tenant-service writes it, the authorizer needs it."""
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
        cloud.command(
            ["docker", "run", "--rm", *network, "-e", "REDISCLI_AUTH", VALKEY_IMAGE,
             "valkey-cli", "--tls", "--insecure", "-e", "-h", host, "-p", "16379", *user,
             "SET", f"mp:authz:v1:institution:{institution}", "ACTIVE"],
            "writing the state of the institution",
            env=os.environ | {"REDISCLI_AUTH": cloud.hide(urllib.parse.unquote(url.password))})
    say("The institution is marked as active.")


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
    arns = cloud.aws("ecs", "list-services", "--cluster", cluster,
                     "--query", "serviceArns", "--output", "text").split()
    say(f"Waiting for {len(arns)} services to be stable.")

    def stable():
        for start in range(0, len(arns), 10):
            cloud.aws("ecs", "wait", "services-stable", "--cluster", cluster,
                      "--services", *arns[start:start + 10])
        return True
    # One wait of ECS lasts ten minutes; a first start can need more.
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


def apply_environment(cloud: Cloud, env) -> None:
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
    step(4, "secrets, bucket of the web and database roles")
    secrets, api_key_id = ensure_secrets(cloud, env, identity["valkey_secret_arn"])
    if s.replicates:
        replicate_secrets(cloud, secrets)
    ensure_web_bucket(cloud)
    wait_for_bastion(cloud, instance)
    create_database_roles(cloud, instance, identity, keycloak, secrets)

    def platform(public=None, alb_dns=None):
        return cloud.apply("60-platform", layers.platform(
            s, net, bastion, identity, keycloak, images, secrets, public, alb_dns))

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
    kafka = cloud.apply("62-brokers",
                        layers.brokers(s, net, cluster, images["eureka-server"], secrets,
                                       bastion["security_group_id"]))
    certificate = cloud.work / "rds-ca.pem"
    with urllib.request.urlopen(f"https://truststore.pki.rds.amazonaws.com/{s.region}/"
                                f"{s.region}-bundle.pem", timeout=60) as response:
        certificate.write_bytes(response.read())
    automation = cloud.apply("65-n8n", layers.n8n(s, net, bastion, cluster, n8n_image(), secrets,
                                                  "/work/rds-ca.pem", saved.get("n8n", "")))

    # Module C is promoted to QA first; production keeps its current layers until its network
    # offers the three zones that 80-modulo-c requires.
    module_c = {}
    if not s.production:
        step(7, "Module C: data, databases, topics and services")
        module_c = deploy_module_c(cloud, s, net, instance, cluster, kafka, images,
                                   bastion["security_group_id"])

    step(8, "waiting for the services to be stable, up to 15 minutes")
    expected = {name: images[name] for name in ("identity-service", "keycloak")}
    expected.update({module_c["ecs_service_names"][service["service"]]: images[service["service"]]
                     for service in layers.MODULE_C.values()} if module_c else {})
    wait_for_services(cloud, cluster["cluster_name"], expected)
    step(9, "institution, console of Keycloak and public check")
    load_institution_state(cloud, instance, identity, secrets)
    configure_console(cloud, instance, cluster["alb"]["dns_name"], secrets,
                      f"{public['public_url']}/v1/redirect-sign-ins/callback" if restore else "")
    check_public_api(public["public_url"])
    if module_c:
        check_module_c(public["public_url"])
    # Last: the environment already works if the account does not allow the backups.
    if s.production:
        cloud.apply("68-backups", layers.backups(s, [
            identity["database_arn"], keycloak["database_arn"], automation["database_arn"]]))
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
    if arguments not in (["registry"], ["apply"]):
        print("Usage: deploy-environment.py registry|apply", file=sys.stderr)
        return 2
    try:
        settings = settings_from(os.environ)
        with tempfile.TemporaryDirectory() as temp:
            cloud = Cloud(settings, Path(temp))
            check_account(os.environ, cloud)
            ensure_state(cloud)
            # QA prepares the repositories in a job of its own, before publishing to them.
            if arguments == ["registry"] or settings.production:
                ensure_repositories(cloud)
            if arguments == ["apply"]:
                apply_environment(cloud, os.environ)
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
