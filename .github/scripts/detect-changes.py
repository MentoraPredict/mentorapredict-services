"""Select the Gradle services and images that a change affects.

Usage:
  detect-changes.py ci       ci.yml: services to check and images to build before a merge
  detect-changes.py images   build-images.yml: services to test, build and publish after a push

Prints key=value lines for $GITHUB_OUTPUT.

Environment:
  EVENTO    github.event_name
  BASE      commit to compare with: base of the pull request, or previous tip of the branch
  RAMA      base branch of the pull request (ci)
  SERVICIO  a service name or ALL-SERVICES: selects it without comparing
"""

import json
import os
from pathlib import Path
import re
import subprocess
import sys


ALL = "ALL-SERVICES"
EXAMPLE = "sample-service"
SERVICE_NAME = re.compile(r"[a-z0-9][a-z0-9-]*")

# What every service is built from. The three selections below start from these lists.
SHARED_FOLDERS = ("libs/", "build-logic/", "gradle/", "config/")
BUILD_FILES = {"settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradlew"}
GRADLE_FILES = BUILD_FILES | {"gradlew.bat"}
THIS_SCRIPT = ".github/scripts/detect-changes.py"
SMOKE_TEST = ".github/scripts/smoke-test-image.py"

# A change in one of these files affects every service:
# in the checks of ci.yml,
CHECK_FILES = GRADLE_FILES | {
    THIS_SCRIPT, ".github/workflows/ci.yml", ".github/scripts/verify-quality-gates.py",
}
# in the images that build-images.yml builds and publishes,
PUBLISH_FILES = GRADLE_FILES | {
    THIS_SCRIPT, SMOKE_TEST, ".dockerignore", ".github/workflows/build-images.yml",
}
# and in the images that ci.yml builds to prove that they can still be built. Sources do not
# count here, so the shared folders are only those that define the build.
IMAGE_FOLDERS = ("build-logic/", "gradle/")
IMAGE_FILES = BUILD_FILES | {
    THIS_SCRIPT, SMOKE_TEST, ".dockerignore", "compose.yml", ".github/workflows/ci.yml",
}
OWN_IMAGE_FILES = ("Dockerfile", "Dockerfile.dockerignore", "build.gradle.kts")

# Gradle tasks of the static analysis, one group per step. The first three are the quick checks of
# a pull request to dev; "completo" is run with the unit tests excluded.
CHECKS = {
    "formato": ("spotlessCheck",),
    "compilacion": ("testClasses", "integrationTestClasses"),
    "lint": ("checkstyleMain", "checkstyleTest", "checkstyleIntegrationTest"),
    "completo": ("check", "testClasses", "integrationTestClasses"),
}


def without_readmes(paths: list[str]) -> list[str]:
    # A README is not part of any build. Other Markdown files can be contracts that tests read.
    return [path for path in paths if path.rsplit("/", 1)[-1] != "README.md"]


def candidates(root: Path) -> list[str]:
    """Every service of the repository, without the example."""
    services = sorted(
        item.name for item in (root / "services").iterdir()
        if item.is_dir() and item.name != EXAMPLE and (item / "build.gradle.kts").is_file()
    )
    invalid = [name for name in services if not SERVICE_NAME.fullmatch(name)]
    if invalid:
        raise ValueError(f"Invalid service directories: {', '.join(invalid)}")
    return services


def with_dockerfile(names: list[str], root: Path) -> list[str]:
    return [name for name in names if (root / "services" / name / "Dockerfile").is_file()]


def select_projects(paths: list[str], root: Path) -> list[str]:
    """Services that ci.yml checks."""
    selected: set[str] = set()
    for path in without_readmes(paths):
        if path.startswith(SHARED_FOLDERS) or path in CHECK_FILES:
            return [ALL]
        parts = path.split("/")
        if len(parts) >= 3 and parts[0] == "services":
            name = parts[1]
            if name == EXAMPLE:
                continue
            if not SERVICE_NAME.fullmatch(name):
                raise ValueError(f"Invalid service name: {name!r}")
            # A removed or renamed service can break the others.
            if not (root / "services" / name / "build.gradle.kts").is_file():
                return [ALL]
            selected.add(name)
    return sorted(selected)


def select_published(paths: list[str], root: Path) -> list[str]:
    """Services that build-images.yml selects for these changes, with or without a Dockerfile."""
    services = candidates(root)
    paths = without_readmes(paths)
    if any(path.startswith(SHARED_FOLDERS) or path in PUBLISH_FILES for path in paths):
        return services
    return sorted({
        parts[1] for path in paths if len(parts := path.split("/")) >= 3
        and parts[0] == "services" and parts[1] in services
    })


def select_images(paths: list[str], root: Path) -> list[str]:
    """Services whose image must be built and started because the way it is built changed."""
    with_image = sorted(path.parent.name for path in root.glob("services/*/Dockerfile"))
    selected: set[str] = set()
    for path in without_readmes(paths):
        library_build = path.startswith("libs/") and path.endswith("/build.gradle.kts")
        if path.startswith(IMAGE_FOLDERS) or path in IMAGE_FILES or library_build:
            return with_image
        parts = path.split("/")
        if len(parts) == 3 and parts[0] == "services" and parts[2] in OWN_IMAGE_FILES:
            if parts[1] in with_image:
                selected.add(parts[1])
    return sorted(selected)


def pull_request_images(paths: list[str], root: Path, branch: str) -> list[str]:
    """Images to build and start before merging into a branch.

    dev: only when the way an image is built changes. qa: also every image that will be built after
    the merge. Other branches: none, images are not built from them.
    """
    if branch not in ("dev", "qa"):
        return []
    selected = set(select_images(paths, root))
    if branch == "qa":
        selected.update(with_dockerfile(select_published(paths, root), root))
    return sorted(selected)


def check_tasks(projects: list[str], check: str) -> list[str]:
    """Gradle tasks of one check for the selected projects."""
    tasks = CHECKS[check]
    if projects == [ALL]:
        return list(tasks)
    return [f":services:{name}:{task}" for name in projects for task in tasks]


def changed_paths(base: str) -> list[str]:
    return subprocess.check_output(
        ["git", "diff", "--name-only", "--no-renames", "-z", base, "HEAD"]
    ).decode("utf-8").split("\0")


def output(key: str, value: list[str]) -> None:
    print(f"{key}=" + json.dumps(value, separators=(",", ":")))


def ci(root: Path) -> None:
    service = os.environ.get("SERVICIO", "")
    images: list[str] = []
    if service == ALL:
        projects = [ALL]
    elif service:
        if not SERVICE_NAME.fullmatch(service):
            raise ValueError("Invalid service name")
        if service == EXAMPLE:
            raise ValueError(f"{EXAMPLE} is excluded from CI selection")
        if not (root / "services" / service / "build.gradle.kts").is_file():
            raise ValueError(f"Unknown service: {service}")
        projects = [service]
    elif os.environ.get("EVENTO") == "pull_request":
        paths = changed_paths(os.environ["BASE"])
        projects = select_projects(paths, root)
        images = pull_request_images(paths, root, os.environ["RAMA"])
    else:
        projects = [ALL]
    output("proyectos", projects)
    for check in CHECKS:
        print(f"{check}=" + " ".join(check_tasks(projects, check)))
    output("imagenes", images)


def images(root: Path) -> None:
    requested = os.environ.get("SERVICIO", "")
    services = candidates(root)
    if requested:
        if requested == ALL:
            selected = services
        elif requested in services:
            selected = [requested]
        else:
            raise ValueError(f"Unknown or excluded service: {requested}")
    elif os.environ.get("EVENTO") == "push":
        base = os.environ["BASE"]
        if not base or set(base) == {"0"}:
            selected = services
        else:
            selected = select_published(changed_paths(base), root)
    else:
        selected = services
    buildable = with_dockerfile(selected, root)
    output("servicios", buildable)
    output("sin_dockerfile", [name for name in selected if name not in buildable])
    output("pruebas", [ALL] if selected and selected == services else selected)


COMMANDS = {"ci": (ci, "CI projects"), "images": (images, "image builds")}


def main(arguments: list[str]) -> int:
    if len(arguments) != 1 or arguments[0] not in COMMANDS:
        print(f"Usage: detect-changes.py {'|'.join(COMMANDS)}", file=sys.stderr)
        return 2
    command, what = COMMANDS[arguments[0]]
    try:
        command(Path.cwd())
    except (OSError, subprocess.CalledProcessError, ValueError, KeyError) as error:
        print(f"Cannot select {what}: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
