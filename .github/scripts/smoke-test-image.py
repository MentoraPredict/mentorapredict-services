"""Start a service image with its dependencies of compose.yml and wait until it is ready.

The service must be declared in compose.yml under the name of its directory. The test runs in its
own Compose project, which is removed at the end together with its data.
"""

import argparse
import http.client
import json
import os
from pathlib import Path
import re
import secrets
import hashlib
import subprocess
import sys
import tempfile
import time
import urllib.request
import uuid


READINESS = "/actuator/health/readiness"


def compose_service(config: dict, service: str) -> tuple[str, int]:
    """Image name and container port of a service in the resolved Compose configuration."""
    definition = config.get("services", {}).get(service)
    if not definition:
        raise ValueError(f"{service} must be declared in compose.yml with its dependencies")
    image = definition.get("image")
    ports = definition.get("ports") or []
    if not image or not ports:
        raise ValueError(f"{service} needs an image name and a published port in compose.yml")
    return image, int(ports[0]["target"])


def dependencies_to_build(config: dict, service: str, present) -> list[str]:
    """Dependencies of the service, direct or not, that Compose builds and whose image is missing.

    The image under test is the one of the build; the others (Eureka, for example) are only
    dependencies, and `up --no-build` would fail on them if nobody built them first.
    """
    services = config.get("services", {})
    pending, seen, missing = [service], {service}, []
    while pending:
        for name in services.get(pending.pop(), {}).get("depends_on") or {}:
            if name in seen:
                continue
            seen.add(name)
            pending.append(name)
            definition = services.get(name, {})
            if definition.get("build") and not present(definition.get("image", "")):
                missing.append(name)
    return missing


def is_ready(url: str) -> bool:
    try:
        with urllib.request.urlopen(url, timeout=5) as response:
            return json.load(response).get("status") == "UP"
    except (OSError, ValueError, http.client.HTTPException):
        # Not listening yet, answering 503 or still starting.
        return False


def wait_until_ready(ready, running, timeout: float, clock=time.monotonic, sleep=time.sleep):
    """Return when ready; fail as soon as the container stops or the time runs out."""
    deadline = clock() + timeout
    while not ready():
        if not running():
            raise RuntimeError("The container stopped before it was ready")
        if clock() >= deadline:
            raise RuntimeError(f"The service was not ready after {timeout:.0f} seconds")
        sleep(3)


def output(*command: str) -> str:
    return subprocess.check_output(command, text=True, encoding="utf-8").strip()


def load_archive(archive: Path, image: str) -> None:
    """Load the OCI archive of the build into Docker without rebuilding it."""
    with tempfile.TemporaryDirectory() as directory:
        converted = Path(directory) / "image.tar"
        subprocess.check_call(
            ["skopeo", "copy", f"oci-archive:{archive}", f"docker-archive:{converted}:{image}"])
        subprocess.check_call(["docker", "load", "--input", str(converted)])


def smoke_test(service: str, archive: Path | None, timeout: float) -> None:
    if service in {"people-service", "academic-service"}:
        return smoke_module_b(service, archive, timeout)
    # Every profile: an optional service must be found, and also removed at the end.
    compose = ["docker", "compose", "--project-name", f"smoke-{service}", "--file", "compose.yml",
               "--profile", "*"]
    config = json.loads(output(*compose, "config", "--format", "json"))
    image, port = compose_service(config, service)
    if archive:
        load_archive(archive, image)
    # Never test an image that Compose would build or download instead.
    subprocess.check_call(["docker", "image", "inspect", image], stdout=subprocess.DEVNULL)
    missing = dependencies_to_build(
        config, service, lambda name: bool(name) and subprocess.call(
            ["docker", "image", "inspect", name],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL) == 0)
    if missing:
        print(f"Building the dependencies without an image: {', '.join(missing)}.")
        subprocess.check_call([*compose, "build", *missing])
    try:
        subprocess.check_call([*compose, "up", "--detach", "--no-build", service])
        address = output(*compose, "port", service, str(port))
        url = f"http://127.0.0.1:{address.rsplit(':', 1)[1]}{READINESS}"
        wait_until_ready(
            lambda: is_ready(url),
            lambda: bool(output(*compose, "ps", "--status", "running", "--quiet", service)),
            timeout)
        print(f"{service} is ready: {url}")
    except (RuntimeError, subprocess.CalledProcessError):
        subprocess.call([*compose, "logs", "--no-color", "--tail", "150"])
        raise
    finally:
        subprocess.call([*compose, "down", "--volumes", "--remove-orphans"])


def smoke_module_b(service: str, archive: Path | None, timeout: float) -> None:
    """Use two uniquely named CI-only projects and delete only their own resources."""
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("CI") != "true":
        raise RuntimeError("Module B smoke test requires an isolated GitHub Actions runner")
    is_peo = service == "people-service"
    code = "PEO" if is_peo else "ACA"
    role = "peo" if is_peo else "aca"
    database = "people" if is_peo else "academic"
    profile = "peo" if is_peo else "aca"
    project = "mpc574ci" + uuid.uuid4().hex
    infra_name = project + "infra"
    network = infra_name + "_default"
    app_pass, migration_pass, admin_pass = (secrets.token_hex(24) for _ in range(3))
    env = os.environ.copy()
    env.update({"B_SHARED_NETWORK": network, code + "_DB_PASSWORD": app_pass,
                code + "_DB_MIGRATION_PASSWORD": migration_pass,
                code + "_DB_NAME": database, code + "_DB_USER": role + "_app",
                code + "_DB_MIGRATION_USER": role + "_migrator", "B_SPRING_PROFILE": "dev",
                "PEO_PORT": "0", "ACA_PORT": "0",
                "ACA_FLYWAY_LOCATIONS": "classpath:db/aca-fresh,classpath:db/aca-common"})
    # An explicit local image may be used for isolated operator validation. CI archives always
    # retain their own fixed destination and cannot be replaced by this setting.
    image = (os.environ.get("MODULE_B_SMOKE_IMAGE") if archive is None else None) or \
        f"mentorapredict/{service}:local"
    env[code + "_IMAGE"] = image
    env["MPC573_APP_PASSWORD"] = app_pass
    env["MPC573_MIGRATOR_PASSWORD"] = migration_pass
    env["PGPASSWORD"] = app_pass
    if archive:
        load_archive(archive, image)
    subprocess.check_call(["docker", "image", "inspect", image], stdout=subprocess.DEVNULL)
    # Run as the image's configured UID: composition 84 passes this path to pgJDBC.
    ca_hash = hashlib.sha256(Path("infra/rds/global-bundle.crt").read_bytes()).hexdigest()
    subprocess.check_call(["docker", "run", "--rm", "--entrypoint", "sh", image, "-c",
                           f"test -r /app/rds-ca.pem && echo '{ca_hash}  /app/rds-ca.pem' | sha256sum -c -"])
    with tempfile.TemporaryDirectory(prefix="mpc574-ci-") as directory:
        infra_file = Path(directory) / "infra.json"
        infra_file.write_text(json.dumps({"services": {"db": {
            "image": "postgres:17-alpine",
            "environment": {"POSTGRES_USER": "ci_admin", "POSTGRES_PASSWORD": admin_pass,
                            "POSTGRES_DB": "postgres"},
            "healthcheck": {"test": ["CMD-SHELL", "pg_isready -h 127.0.0.1 -U ci_admin -d postgres"],
                            "interval": "5s", "timeout": "3s", "retries": 30},
            "networks": {"default": {"aliases": ["people-postgres" if is_peo else "academic-postgres"]}},
            "volumes": ["db-data:/var/lib/postgresql/data"]}},
            "volumes": {"db-data": {}}}), encoding="utf-8")
        infra = ["docker", "compose", "--project-name", infra_name, "-f", str(infra_file)]
        app = ["docker", "compose", "--project-name", project, "-f", "compose.modulo-b.yml",
               "-f", f"compose.modulo-b.{profile}.yml", "--profile", profile]
        try:
            subprocess.check_call([*infra, "up", "-d", "--wait"], env=env)
            sql = Path("infra/local/modulo-b/provision-database.sql").read_text(encoding="utf-8")
            subprocess.run([*infra, "exec", "-T", "-e", "MPC573_APP_PASSWORD",
                            "-e", "MPC573_MIGRATOR_PASSWORD", "db", "psql", "-X", "-q",
                            "-U", "ci_admin", "-d", "postgres", "-v", f"db_name={database}",
                            "-v", f"app_role={role}_app", "-v", f"migrator_role={role}_migrator"],
                           input=sql, text=True, env=env, check=True, stdout=subprocess.DEVNULL)
            subprocess.check_call([*app, "up", "-d", "--no-build", "--no-deps", service], env=env)
            address = subprocess.check_output([*app, "port", service, "8080"], env=env,
                                              text=True, encoding="utf-8").strip()
            url = f"http://127.0.0.1:{address.rsplit(':', 1)[1]}{READINESS}"
            wait_until_ready(lambda: is_ready(url),
                             lambda: bool(subprocess.check_output(
                                 [*app, "ps", "--status", "running", "--quiet", service],
                                 env=env, text=True).strip()), timeout)
            if not is_peo:
                seed = Path("infra/local/modulo-b/seed-aca-tenant.sql").read_text(encoding="utf-8")
                subprocess.run([*infra, "exec", "-T", "-e", "PGPASSWORD", "db",
                                "psql", "-X", "-h", "127.0.0.1", "-U", "aca_app", "-d", database,
                                "-v", "ON_ERROR_STOP=1", "-v",
                                "tenant=018f0000-0000-7000-8000-000000000001"],
                               input=seed, text=True, env=env, check=True, stdout=subprocess.DEVNULL)
            print(f"{service} readiness passed with isolated PostgreSQL")
        finally:
            subprocess.call([*app, "down", "--volumes"], env=env)
            subprocess.call([*infra, "down", "--volumes"], env=env)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("service")
    parser.add_argument("--archive", type=Path, help="OCI archive to load before the test")
    parser.add_argument("--timeout", type=float, default=240, help="seconds to wait")
    args = parser.parse_args()
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]*", args.service):
        raise ValueError("Invalid service name")
    if args.archive and not args.archive.is_file():
        raise ValueError(f"Archive not found: {args.archive}")
    smoke_test(args.service, args.archive, args.timeout)


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, ValueError, KeyError, subprocess.CalledProcessError) as error:
        print(f"Smoke test failed: {error}", file=sys.stderr)
        sys.exit(1)
