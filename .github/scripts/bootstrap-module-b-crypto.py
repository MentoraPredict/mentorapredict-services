"""One-time QA initialization; never resume a key after a database restore."""
import argparse
import base64
import importlib.util
import json
import os
from pathlib import Path
import re
import shutil
import sys
import tempfile
import uuid

spec = importlib.util.spec_from_file_location("deploy_environment", Path(__file__).with_name("deploy-environment.py"))
deploy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(deploy)


def initialize(cloud, host, bastion, migration_arn, secret_name, limit, *, writers_stopped, new_installation, kms_key_arn=""):
    """Create a fresh authority once. On any partial failure, do not reuse it."""
    if (deploy.WINDOWS or not writers_stopped or not new_installation or
            not deploy.module_b.DNS.fullmatch(host) or
            not re.fullmatch(r"i-[a-f0-9]+", bastion) or
            not deploy.module_b.SECRET.fullmatch(migration_arn) or
            migration_arn.split(":")[3:5] != [cloud.settings.region, cloud.settings.account] or
            not re.fullmatch(r"[A-Za-z0-9/_+=.@-]{1,400}", secret_name) or
            type(limit) is not int or not 1 <= limit <= 1_000_000 or
            (kms_key_arn and not re.fullmatch(rf"arn:aws:kms:{re.escape(cloud.settings.region)}:{cloud.settings.account}:key/[A-Za-z0-9-]+", kms_key_arn))):
        raise deploy.DeployError("Invalid inputs or missing explicit new-installation and writer-stop attestations.")
    migration = json.loads(cloud.read_secret(migration_arn))
    if not isinstance(migration.get("password"), str) or not migration["password"]:
        raise deploy.DeployError("Migration secret has no password.")
    password = cloud.hide(migration["password"])
    bundle = deploy.ROOT / "infra" / "rds" / "global-bundle.crt"
    import hashlib
    if hashlib.sha256(bundle.read_bytes()).hexdigest() != "90a6f1a7978a1b1b096dca6c57511ca48d3b8cf052f8e704baf358f34ea2f21b":
        raise deploy.DeployError("RDS CA bundle does not match the reviewed version.")
    shutil.copyfile(bundle, cloud.work / "module-b-rds-ca.pem")
    with deploy.socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    with deploy.tunnel(cloud, bastion, host, 5432, port):
        deploy.verify_module_b_tls(host, port, cloud.work / "module-b-rds-ca.pem")
        psql = ["docker", "run", "--rm", "-i", "--network", "host", "--add-host", f"{host}:127.0.0.1",
                "-v", f"{cloud.work}:/work:ro", "-e", "PGPASSWORD", "-e", "PGSSLMODE=verify-full",
                "-e", "PGSSLROOTCERT=/work/module-b-rds-ca.pem", deploy.POSTGRES_IMAGE,
                "psql", "-v", "ON_ERROR_STOP=1", "-tA", "-h", host, "-p", str(port),
                "-U", "peo_migrator", "-d", "people"]
        env = os.environ | {"PGPASSWORD": password}
        # The migration owner must have applied V5 through Flyway; never synthesize its history.
        check = "SELECT count(*) FROM public.flyway_schema_history WHERE version = '5' AND success;"
        if cloud.command(psql, "Flyway V5 check", stdin=check, env=env).strip() != "1":
            raise deploy.DeployError("PEO Flyway V5 is not applied; initialize nothing.")
        key_id = "qa-" + uuid.uuid4().hex
        epoch = str(uuid.uuid4())
        key = cloud.hide(base64.b64encode(os.urandom(32)).decode("ascii"))
        authority = {"write_enabled": False, "active_id": key_id, "active_version": 1,
                     "epoch": epoch, "max_encryptions": limit, "keys": {f"{key_id}:1": key}}

        def request(operation, data):
            body = json.dumps(data)
            cloud.hide(body)
            result = cloud.command(["aws", "--region", cloud.settings.region, "--no-cli-pager",
                                    "secretsmanager", operation, "--cli-input-json", "file:///dev/stdin",
                                    "--output", "json"], "Module B authority operation", stdin=body)
            return json.loads(result)

        # CreateSecret must fail if the name already exists; no update/retry of an old authority.
        create = {"Name": secret_name, "SecretString": json.dumps(authority)}
        if kms_key_arn:
            create["KmsKeyId"] = kms_key_arn
        created = request("create-secret", create)
        arn = created.get("ARN", "")
        if not deploy.module_b.SECRET.fullmatch(arn) or arn.split(":")[3:5] != [cloud.settings.region, cloud.settings.account]:
            raise deploy.DeployError("Unexpected authority ARN; leave writers stopped and investigate.")
        sql = ("BEGIN; LOCK TABLE public.peo_clave_uso IN ACCESS EXCLUSIVE MODE; "
               "DO $$ BEGIN IF EXISTS (SELECT 1 FROM public.peo_clave_uso) THEN "
               "RAISE EXCEPTION 'Counter table is not empty'; END IF; END $$; "
               f"INSERT INTO public.peo_clave_uso (clave_id,version,epoca,usos,limite,habilitada) "
               f"VALUES ('{key_id}',1,'{epoch}'::uuid,0,{limit},true); COMMIT;")
        cloud.command(psql, "Initialize fresh cryptographic counter", stdin=sql, env=env)
        authority["write_enabled"] = True
        request("put-secret-value", {"SecretId": arn, "SecretString": json.dumps(authority),
                                     "VersionStages": ["AWSCURRENT"]})
        return arn


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("account", "region", "host", "bastion", "migration-secret-arn", "secret-name"):
        parser.add_argument("--" + name, required=True)
    parser.add_argument("--limit", type=int, required=True)
    parser.add_argument("--kms-key-arn", default="")
    parser.add_argument("--writers-stopped", action="store_true")
    parser.add_argument("--new-installation", action="store_true")
    args = parser.parse_args()
    if not re.fullmatch(r"[0-9]{12}", args.account) or args.region not in deploy.REGIONS:
        parser.error("invalid account or region")
    try:
        with tempfile.TemporaryDirectory() as temp:
            settings = deploy.layers.Settings("qa", args.account, args.region, "unused", "unused")
            cloud = deploy.Cloud(settings, Path(temp))
            identity = json.loads(cloud.aws("sts", "get-caller-identity", "--output", "json"))
            if identity.get("Account") != args.account:
                raise deploy.DeployError("AWS account mismatch.")
            arn = initialize(cloud, args.host, args.bastion, args.migration_secret_arn, args.secret_name,
                             args.limit, writers_stopped=args.writers_stopped, new_installation=args.new_installation,
                             kms_key_arn=args.kms_key_arn)
            print("New authority ARN:", arn)
    except (deploy.DeployError, OSError, ValueError, KeyError) as error:
        print(f"Initialization failed; keep all writers stopped. {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
