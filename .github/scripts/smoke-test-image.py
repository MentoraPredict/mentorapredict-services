"""Start a service image with its dependencies of compose.yml and wait until it is ready.

The service must be declared in compose.yml under the name of its directory. The test runs in its
own Compose project, which is removed at the end together with its data.
"""

import argparse
import http.client
import json
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time
import urllib.request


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
    # Every profile: an optional service must be found, and also removed at the end.
    compose = ["docker", "compose", "--project-name", f"smoke-{service}", "--file", "compose.yml",
               "--profile", "*"]
    image, port = compose_service(json.loads(output(*compose, "config", "--format", "json")),
                                  service)
    if archive:
        load_archive(archive, image)
    # Never test an image that Compose would build or download instead.
    subprocess.check_call(["docker", "image", "inspect", image], stdout=subprocess.DEVNULL)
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
