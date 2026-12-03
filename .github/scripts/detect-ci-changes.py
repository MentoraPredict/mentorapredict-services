"""Select the Gradle services and images affected by a pull request or workflow call."""

import importlib.util
import json
import os
from pathlib import Path
import re
import subprocess
import sys


def select(paths: list[str], root: Path) -> list[str]:
    shared = ("libs/", "build-logic/", "gradle/", "config/")
    shared_files = {
        "settings.gradle.kts", "build.gradle.kts", "gradle.properties",
        "gradlew", "gradlew.bat", ".github/workflows/ci.yml",
        ".github/scripts/detect-ci-changes.py",
        ".github/scripts/verify-quality-gates.py",
    }
    selected: set[str] = set()
    for path in paths:
        # A README is not part of any build. Other Markdown files can be contracts that tests read.
        if path.rsplit("/", 1)[-1] == "README.md":
            continue
        if path.startswith(shared) or path in shared_files:
            return ["ALL-SERVICES"]
        parts = path.split("/")
        if len(parts) >= 3 and parts[0] == "services":
            name = parts[1]
            if name == "sample-service":
                continue
            if not re.fullmatch(r"[a-z0-9][a-z0-9-]*", name):
                raise ValueError(f"Invalid service name: {name!r}")
            if not (root / "services" / name / "build.gradle.kts").is_file():
                return ["ALL-SERVICES"]
            selected.add(name)
    return sorted(selected)


# Gradle tasks of the static analysis, one group per step. The first three are the quick checks of
# a pull request to dev; "completo" is run with the unit tests excluded.
CHECKS = {
    "formato": ("spotlessCheck",),
    "compilacion": ("testClasses", "integrationTestClasses"),
    "lint": ("checkstyleMain", "checkstyleTest", "checkstyleIntegrationTest"),
    "completo": ("check", "testClasses", "integrationTestClasses"),
}


def check_tasks(projects: list[str], check: str) -> list[str]:
    """Gradle tasks of one check for the selected projects."""
    tasks = CHECKS[check]
    if projects == ["ALL-SERVICES"]:
        return list(tasks)
    return [f":services:{name}:{task}" for name in projects for task in tasks]


def select_images(paths: list[str], root: Path) -> list[str]:
    """Services whose image must be built and started because the way it is built changed."""
    with_image = sorted(path.parent.name for path in root.glob("services/*/Dockerfile"))
    shared = ("build-logic/", "gradle/")
    shared_files = {
        "settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradlew",
        ".dockerignore", "compose.yml", ".github/workflows/ci.yml",
        ".github/scripts/detect-ci-changes.py", ".github/scripts/smoke-test-image.py",
    }
    own_files = ("Dockerfile", "Dockerfile.dockerignore", "build.gradle.kts")
    selected: set[str] = set()
    for path in paths:
        if path.rsplit("/", 1)[-1] == "README.md":
            continue
        library_build = path.startswith("libs/") and path.endswith("/build.gradle.kts")
        if path.startswith(shared) or path in shared_files or library_build:
            return with_image
        parts = path.split("/")
        if len(parts) == 3 and parts[0] == "services" and parts[2] in own_files:
            if parts[1] in with_image:
                selected.add(parts[1])
    return sorted(selected)


def published_images(paths: list[str], root: Path) -> list[str]:
    """Services that the image workflow selects once these changes reach qa."""
    spec = importlib.util.spec_from_file_location(
        "detect_image_services", Path(__file__).with_name("detect-image-services.py"))
    selection = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(selection)
    selection.ROOT = root
    return [name for name in selection.select(paths)
            if (root / "services" / name / "Dockerfile").is_file()]


def pull_request_images(paths: list[str], root: Path, branch: str) -> list[str]:
    """Images to build and start before merging into a branch.

    dev: only when the way an image is built changes. qa: also every image that will be built after
    the merge. Other branches: none, images are not built from them.
    """
    if branch not in ("dev", "qa"):
        return []
    selected = set(select_images(paths, root))
    if branch == "qa":
        selected.update(published_images(paths, root))
    return sorted(selected)


def main() -> None:
    root = Path.cwd()
    service = os.environ.get("SERVICIO", "")
    images: list[str] = []
    if service == "ALL-SERVICES":
        projects = ["ALL-SERVICES"]
    elif service:
        if not re.fullmatch(r"[a-z0-9][a-z0-9-]*", service):
            raise ValueError("Invalid service name")
        if service == "sample-service":
            raise ValueError("sample-service is excluded from CI selection")
        if not (root / "services" / service / "build.gradle.kts").is_file():
            raise ValueError(f"Unknown service: {service}")
        projects = [service]
    elif os.environ.get("EVENTO") == "pull_request":
        base = os.environ["BASE"]
        paths = subprocess.check_output(
            ["git", "diff", "--name-only", "--no-renames", "-z", base, "HEAD"],
        ).decode("utf-8").split("\0")
        projects = select(paths, root)
        images = pull_request_images(paths, root, os.environ["RAMA"])
    else:
        projects = ["ALL-SERVICES"]
    print("proyectos=" + json.dumps(projects, separators=(",", ":")))
    for check in CHECKS:
        print(f"{check}=" + " ".join(check_tasks(projects, check)))
    print("imagenes=" + json.dumps(images, separators=(",", ":")))


if __name__ == "__main__":
    try:
        main()
    except (OSError, subprocess.CalledProcessError, ValueError, KeyError) as error:
        print(f"Cannot select CI projects: {error}", file=sys.stderr)
        sys.exit(1)
