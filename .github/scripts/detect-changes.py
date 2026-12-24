"""Select the Gradle services and images that a change affects.

Usage:
  detect-changes.py ci       ci.yml: services to check and images to build before a merge
  detect-changes.py images   cd.yml: images that the CD can build
  detect-changes.py reuse    cd.yml: of those, the images that a laboratory still lacks

Prints key=value lines for $GITHUB_OUTPUT. The ci command also adds to $GITHUB_STEP_SUMMARY what
it selected and, for a pull request, what each changed file did to the selection.

ci.yml checks only what a change can affect: the changed services and libraries, the projects that
depend on them or that use a changed entry of the version catalog, and the services whose tests
read a changed folder of infra/local. When that cannot be determined, it checks everything.

Environment:
  EVENTO    github.event_name
  BASE      commit to compare with: base of the pull request, or previous tip of the branch
  RAMA      base branch of the pull request (ci)
  SERVICIO  a service name or ALL-SERVICES: selects it without comparing
  CANDIDATES, EXISTING_FOLDER  reuse: the images the CD can build (JSON list) and the folder with
            the missing.<lab>.json that each laboratory wrote (deploy-environment.py images)
  GITHUB_STEP_SUMMARY  file where the summary of the step is added (set by GitHub Actions)
"""

import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tomllib


ALL = "ALL-SERVICES"
PLATFORM = "PLATFORM"
PLATFORM_IMAGES = ("identity-service", "eureka-server", "keycloak")
# The only image that is not a service of services/: its folder is infra/keycloak.
KEYCLOAK = "keycloak"
SERVICE_NAME = re.compile(r"[a-z0-9][a-z0-9-]*")

CATALOG = "gradle/libs.versions.toml"
LOCAL_FOLDER = "infra/local/"
# One entry of the test matrix that runs several projects in a single job.
AFFECTED = "AFECTADOS"
LIBRARY_PREFIX = "libs:"
# A dependency declared on a library, such as: testImplementation(project(":libs:testing"))
LIBRARY_DEPENDENCY = re.compile(
    r'''^[ \t]*"?(\w+)"?\(.*?project\(\s*":libs:([a-z0-9-]+)"\s*\)''', re.MULTILINE
)
# Dependencies of these configurations do not reach the projects that depend on the library.
TEST_CONFIGURATIONS = ("test", "integrationTest")

# What every service is built from. The selections below start from these lists.
SHARED_FOLDERS = ("libs/", "build-logic/", "gradle/", "config/")
BUILD_FILES = {"settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradlew"}
GRADLE_FILES = BUILD_FILES | {"gradlew.bat"}
THIS_SCRIPT = ".github/scripts/detect-changes.py"
SMOKE_TEST = ".github/scripts/smoke-test-image.py"
MODULE_B_CA = "infra/rds/global-bundle.crt"
MODULE_B_SERVICES = {"people-service", "academic-service"}

# A change in one of these files affects every service:
# in the checks of ci.yml, together with the folders that define the rules of every project (a
# change in libs/ or in the version catalog is followed to the projects that use it),
CHECK_FOLDERS = ("build-logic/", "gradle/", "config/")
CHECK_FILES = GRADLE_FILES | {
    THIS_SCRIPT, ".github/workflows/ci.yml", ".github/scripts/verify-quality-gates.py",
}
# in the images that cd.yml builds and publishes,
PUBLISH_FILES = GRADLE_FILES | {
    THIS_SCRIPT, SMOKE_TEST, ".dockerignore", ".github/workflows/cd.yml",
}
# and in the images that ci.yml builds to prove that they can still be built. Sources do not
# count here, so the shared folders are only those that define the build.
IMAGE_FOLDERS = ("build-logic/", "gradle/")
IMAGE_FILES = BUILD_FILES | {
    THIS_SCRIPT, SMOKE_TEST, ".dockerignore", "compose.yml", ".github/workflows/ci.yml",
}
OWN_IMAGE_FILES = ("Dockerfile", "Dockerfile.dockerignore", "build.gradle.kts")

# Checks of ci.yml that are not about Gradle projects. Each one runs when one of its files changes,
# and when the whole repository is checked.
TERRAFORM_FOLDER = "infra/terraform/"
OPENAPI_FOLDER = "libs/contracts/openapi/"
TERRAFORM_FILES = {".github/scripts/check-terraform.sh", ".github/workflows/ci.yml"}
OPENAPI_FILES = {".github/redocly.yaml", ".github/workflows/ci.yml"}
OTHER_CHECKS = {"terraform": "Terraform", "openapi": "los contratos OpenAPI"}

# Gradle tasks of the static analysis, one group per step. The first three are the quick checks of
# a pull request to dev; "completo" is run with the unit tests excluded.
CHECKS = {
    "formato": ("spotlessCheck",),
    "compilacion": ("testClasses", "integrationTestClasses"),
    "lint": ("checkstyleMain", "checkstyleTest", "checkstyleIntegrationTest"),
    "completo": ("check", "testClasses", "integrationTestClasses"),
}
# Libraries have no integration tests.
SERVICE_ONLY_TASKS = ("integrationTestClasses", "checkstyleIntegrationTest", "integrationTest")


def other_checks(paths: list[str] | None) -> dict[str, bool]:
    """Which checks that are not about Gradle projects run: Terraform and the OpenAPI contracts.

    `paths` is None when there is nothing to compare with, and then they all run.
    """
    if paths is None:
        return {name: True for name in OTHER_CHECKS}
    return {
        "terraform": any(p.startswith(TERRAFORM_FOLDER) or p in TERRAFORM_FILES for p in paths),
        "openapi": any(p.startswith(OPENAPI_FOLDER) or p in OPENAPI_FILES for p in paths),
    }


def without_readmes(paths: list[str]) -> list[str]:
    # A README is not part of any build. Other Markdown files can be contracts that tests read.
    return [path for path in paths if path.rsplit("/", 1)[-1] != "README.md"]


def candidates(root: Path) -> list[str]:
    """Every service of the repository."""
    if not (root / "services").is_dir():
        return []
    services = sorted(
        item.name for item in (root / "services").iterdir()
        if item.is_dir() and (item / "build.gradle.kts").is_file()
    )
    invalid = [name for name in services if not SERVICE_NAME.fullmatch(name)]
    if invalid:
        raise ValueError(f"Invalid service directories: {', '.join(invalid)}")
    return services


def with_dockerfile(names: list[str], root: Path) -> list[str]:
    return [name for name in names if (root / "services" / name / "Dockerfile").is_file()]


def build_files(root: Path) -> dict[str, str]:
    """Build script of every service and library, without its comment lines."""
    files = {}
    for group, prefix in (("services", ""), ("libs", LIBRARY_PREFIX)):
        for file in sorted((root / group).glob("*/build.gradle.kts")):
            files[prefix + file.parent.name] = without_comments(file.read_text(encoding="utf-8"))
    return files


def without_comments(script: str) -> str:
    return "\n".join(line for line in script.splitlines() if not line.lstrip().startswith("//"))


def convention_scripts(root: Path) -> str:
    """Every Gradle script of build-logic, whose use of a library reaches every project."""
    return "\n".join(
        without_comments(file.read_text(encoding="utf-8"))
        for file in sorted((root / "build-logic").rglob("*.kts"))
        if "build" not in file.relative_to(root / "build-logic").parts[:-1]
    )


def with_dependents(libraries: set[str], root: Path) -> set[str] | None:
    """The libraries plus every project that depends on them. None when it cannot be determined."""
    if not libraries:
        return set()
    if ":libs:" in convention_scripts(root):
        return None
    declared = []
    for project, script in build_files(root).items():
        found = LIBRARY_DEPENDENCY.findall(script)
        # A reference written in another way would be missed.
        if len(found) != script.count(":libs:"):
            return None
        declared += [(project, how, LIBRARY_PREFIX + name) for how, name in found]
    affected = set(libraries)
    pending = list(libraries)
    followed = set(libraries)
    while pending:
        library = pending.pop()
        for project, configuration, target in declared:
            if target != library:
                continue
            affected.add(project)
            if (project.startswith(LIBRARY_PREFIX) and project not in followed
                    and not configuration.startswith(TEST_CONFIGURATIONS)):
                followed.add(project)
                pending.append(project)
    return affected


def usage(accessor: str, method: str, name: str) -> re.Pattern[str]:
    """How a Gradle script names an entry of the catalog: libs.a.b or findLibrary("a-b")."""
    dotted = re.escape(re.sub(r"[-_]", ".", name))
    return re.compile(
        rf"\b{accessor}\.{dotted}(?![A-Za-z0-9])(?!\.(?!get\b)[A-Za-z0-9])"
        rf'|{method}\("{re.escape(name)}"\)'
    )


def catalog_users(previous: str | None, root: Path) -> set[str] | None:
    """Projects that use what changed in the version catalog. None when it cannot be determined."""
    if previous is None or not (root / CATALOG).is_file():
        return None
    old = tomllib.loads(previous)
    new = tomllib.loads((root / CATALOG).read_text(encoding="utf-8"))
    # Only versions and libraries are followed; plugins and bundles would reach any project.
    if any(old.get(key) != new.get(key) for key in (old.keys() | new.keys())
           - {"versions", "libraries"}):
        return None

    def changed(section: str) -> set[str]:
        before, after = old.get(section, {}), new.get(section, {})
        return {name for name in before.keys() | after.keys() if before.get(name) != after.get(name)}

    scripts = build_files(root)
    conventions = convention_scripts(root)
    libraries = changed("libraries")
    users: set[str] = set()
    for version in changed("versions"):
        pattern = usage("libs\\.versions", "findVersion", version)
        if pattern.search(conventions):
            return None
        direct = {project for project, script in scripts.items() if pattern.search(script)}
        referring = {
            name for catalog in (old, new) for name, entry in catalog.get("libraries", {}).items()
            if isinstance(entry, dict) and isinstance(entry.get("version"), dict)
            and entry["version"].get("ref") == version
        }
        if not direct and not referring:
            return None
        users |= direct
        libraries |= referring
    for library in libraries:
        pattern = usage("libs", "findLibrary", library)
        if pattern.search(conventions):
            return None
        found = {project for project, script in scripts.items() if pattern.search(script)}
        if not found:
            return None
        users |= found
    return users


def local_readers(folder: str, root: Path) -> set[str]:
    """Services whose build or sources name a folder of infra/local."""
    mention = re.compile(rf"{LOCAL_FOLDER}{re.escape(folder)}(?![A-Za-z0-9_-])")
    readers = set()
    for name in candidates(root):
        service = root / "services" / name
        files = [service / "build.gradle.kts", *(service / "src").rglob("*")]
        if any(
            file.suffix in (".java", ".kts", ".yml", ".yaml", ".properties") and file.is_file()
            and mention.search(file.read_text(encoding="utf-8", errors="replace"))
            for file in files
        ):
            readers.add(name)
    return readers


def select_projects(paths: list[str], root: Path, previous_catalog: str | None = None) -> list[str]:
    """Services and libraries that ci.yml checks. Libraries are written as libs:<name>."""
    selected: set[str] = set()
    libraries: set[str] = set()
    for path in without_readmes(paths):
        parts = path.split("/")
        if path == CATALOG:
            users = catalog_users(previous_catalog, root)
            if users is None:
                return [ALL]
            libraries |= {user for user in users if user.startswith(LIBRARY_PREFIX)}
            selected |= users
        elif path.startswith(CHECK_FOLDERS) or path in CHECK_FILES:
            return [ALL]
        elif parts[0] == "libs":
            # A file outside a library, or a removed library, can affect anything.
            if len(parts) < 3 or not (root / "libs" / parts[1] / "build.gradle.kts").is_file():
                return [ALL]
            libraries.add(LIBRARY_PREFIX + parts[1])
            if parts[1] == "contracts" and len(parts) == 4:
                # The code of a service is generated from its OpenAPI contract.
                if parts[2] == "openapi" and parts[3].endswith(".yaml"):
                    service = parts[3].removesuffix(".yaml")
                    if (root / "services" / service / "build.gradle.kts").is_file():
                        selected.add(service)
            # Tests of identity-service read these contracts.
            if parts[1:3] == ["contracts", "identity"]:
                selected.add("identity-service")
        elif len(parts) >= 3 and parts[0] == "services":
            name = parts[1]
            if not SERVICE_NAME.fullmatch(name):
                raise ValueError(f"Invalid service name: {name!r}")
            # A removed or renamed service can break the others.
            if not (root / "services" / name / "build.gradle.kts").is_file():
                return [ALL]
            selected.add(name)
        elif path.startswith(LOCAL_FOLDER) and len(parts) >= 4:
            selected |= local_readers(parts[2], root)
    affected = with_dependents(libraries, root)
    if affected is None:
        return [ALL]
    return sorted(selected | affected)


# What a changed file does to the selection, in the words of the summary of the step. The rows that
# check the most come first, so the cause of ALL-SERVICES is never hidden below the table cut.
EVERYTHING = "revisa todo"
SELECTS = "revisa "
SUMMARY_ROWS = 20


def why_everything(path: str, root: Path) -> str:
    """Why a changed path makes ci.yml check everything, in the order of select_projects."""
    parts = path.split("/")
    if path == CATALOG:
        return "cambió el catálogo de versiones y no se puede seguir hasta los proyectos que lo usan"
    if path.startswith(CHECK_FOLDERS) or path in CHECK_FILES:
        return "define las reglas o la construcción de todos los proyectos"
    if parts[0] == "libs" and (
            len(parts) < 3 or not (root / "libs" / parts[1] / "build.gradle.kts").is_file()):
        return "es un archivo fuera de una librería, o una librería borrada, y puede afectar a cualquiera"
    if parts[0] == "services" and len(parts) >= 3 and not (
            root / "services" / parts[1] / "build.gradle.kts").is_file():
        return "es un servicio borrado o renombrado, y puede romper a los demás"
    return "una dependencia de librería no se puede seguir hasta los proyectos que dependen de ella"


def path_effect(path: str, root: Path, previous_catalog: str | None) -> str:
    """What one changed path does to the selection of ci.yml."""
    if not without_readmes([path]):
        return "se ignora: un README no forma parte de ninguna construcción"
    selected = select_projects([path], root, previous_catalog)
    if selected == [ALL]:
        return f"{EVERYTHING}: {why_everything(path, root)}"
    if not selected:
        runs = other_checks([path])
        names = [label for name, label in OTHER_CHECKS.items() if runs[name]]
        if names:
            return "revisa " + " y ".join(names)
        return "no revisa nada: ningún servicio ni librería lo usa"
    return SELECTS + ", ".join(selected)


def effect_rank(effect: str) -> int:
    if effect.startswith(EVERYTHING):
        return 0
    return 1 if effect.startswith(SELECTS) else 2


def explain(paths: list[str], root: Path, previous_catalog: str | None = None) -> list[tuple[str, str]]:
    """What each changed path does to the selection, the ones that check the most first.

    Each path is explained alone, so the selection itself is not touched. The files of one folder of
    infra/local share their answer, which needs a read of the sources of every service.
    """
    known: dict[str, str] = {}
    rows = []
    for path in paths:
        if not path:
            continue
        parts = path.split("/")
        shared = "/".join(parts[:3]) if path.startswith(LOCAL_FOLDER) and len(parts) >= 4 else path
        if shared not in known:
            known[shared] = path_effect(path, root, previous_catalog)
        rows.append((path, known[shared]))
    return sorted(rows, key=lambda row: effect_rank(row[1]))


def quoted(names: list[str]) -> str:
    return ", ".join(f"`{name}`" for name in names)


def summary(projects: list[str], rows: list[tuple[str, str]], root: Path, images: list[str],
            reason: str = "", others: dict[str, bool] | None = None) -> str:
    """Markdown for the summary of the step: what was selected, why, and from which files."""
    everything = projects == [ALL]
    reviewed = sorted(build_files(root)) if everything else projects
    forcing = [path for path, effect in rows if effect.startswith(EVERYTHING)]
    if reason:
        headline = reason
    elif everything and len(forcing) == 1:
        headline = f"**Se revisa todo.** Lo forzó un solo archivo: `{forcing[0]}`."
    elif everything:
        headline = f"**Se revisa todo.** Lo forzaron {len(forcing)} archivos, entre ellos {quoted(forcing[:3])}."
    elif projects:
        headline = "**Se revisa solo lo que el cambio puede afectar.**"
    else:
        headline = "**Nada que revisar:** ningún archivo cambiado afecta a un servicio ni a una librería."
    lines = ["## Detectar cambios", "", headline]
    if reviewed:
        lines += ["", f"Proyectos revisados ({len(reviewed)}): {quoted(reviewed)}."]
    lines += ["", f"Imágenes a comprobar: {quoted(images) if images else 'ninguna'}."]
    if others is not None:
        chosen = [label for name, label in OTHER_CHECKS.items() if others[name]]
        lines += ["", f"Otras comprobaciones: {', '.join(chosen) if chosen else 'ninguna'}."]
    if rows:
        # Folded: a large change would hide the summaries below it.
        lines += ["", f"<details><summary>Archivos cambiados ({len(rows)})</summary>",
                  "", "| Archivo | Efecto |", "| --- | --- |"]
        lines += [f"| `{path}` | {effect} |" for path, effect in rows[:SUMMARY_ROWS]]
        if len(rows) > SUMMARY_ROWS:
            lines += ["", f"Y {len(rows) - SUMMARY_ROWS} archivos más."]
        lines += ["", "</details>"]
    return "\n".join(lines)


def write_summary(text: str) -> None:
    """Adds to the summary of the step. It is only information, so a failure does not stop the CI."""
    path = os.environ.get("GITHUB_STEP_SUMMARY")
    if not path:
        return
    try:
        with open(path, "a", encoding="utf-8") as file:
            file.write(text + "\n")
    except OSError as error:
        print(f"Cannot write the summary of the step: {error}", file=sys.stderr)


def select_published(paths: list[str], root: Path) -> list[str]:
    """Services that these changes affect once published, with or without a Dockerfile."""
    services = candidates(root)
    paths = without_readmes(paths)
    if any(path.startswith(SHARED_FOLDERS) or path in PUBLISH_FILES for path in paths):
        return services
    selected = {
        parts[1] for path in paths if len(parts := path.split("/")) >= 3
        and parts[0] == "services" and parts[1] in services
    }
    if MODULE_B_CA in paths:
        selected.update(MODULE_B_SERVICES.intersection(services))
    return sorted(selected)


def select_images(paths: list[str], root: Path) -> list[str]:
    """Services whose image must be built and started because the way it is built changed."""
    with_image = sorted(path.parent.name for path in root.glob("services/*/Dockerfile"))
    selected: set[str] = set()
    for path in without_readmes(paths):
        if path == MODULE_B_CA:
            selected.update(MODULE_B_SERVICES.intersection(with_image))
            continue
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


def gradle_tasks(project: str, tasks: tuple[str, ...]) -> list[str]:
    """Paths of the tasks that a service or a library has."""
    library = project.startswith(LIBRARY_PREFIX)
    path = f":{project}" if library else f":services:{project}"
    return [f"{path}:{task}" for task in tasks if not (library and task in SERVICE_ONLY_TASKS)]


def check_tasks(projects: list[str], check: str, root: Path) -> list[str]:
    """Gradle tasks of one check for the selected projects."""
    tasks = CHECKS[check]
    if projects == [ALL]:
        # Only the convention plugin of the services has integration tests, and Gradle fails when
        # no project has a task of that name. A repository that has only libraries (qa while it is
        # being promoted) must not ask for them.
        return [task for task in tasks if candidates(root) or task not in SERVICE_ONLY_TASKS]
    return [path for project in projects for path in gradle_tasks(project, tasks)]


def plan_tests(projects: list[str], root: Path) -> dict[str, dict[str, str]]:
    """The entries of the test matrix of ci.yml, with what each one runs.

    Services that changed get a job each. A change that reaches a library runs everything it
    affects in a single job, so Java and Gradle are not prepared once per dependent service.
    """
    def entry(unit: list[str], functional: list[str], services: list[str]) -> dict[str, str]:
        return {
            "unitarias": " ".join(unit),
            "funcionales": " ".join(functional),
            "servicios": " ".join(services),
        }

    def run(selected: list[str]) -> dict[str, str]:
        return entry(
            [path for project in selected for path in gradle_tasks(project, ("test",))],
            [path for project in selected for path in gradle_tasks(project, ("integrationTest",))],
            [project for project in selected if not project.startswith(LIBRARY_PREFIX)],
        )

    if projects == [ALL] and not candidates(root):
        # Libraries only: as in a selection of libraries, there is nothing functional to run and
        # no service to measure.
        return {ALL: entry(["test"], [], [])}
    if projects == [ALL]:
        return {ALL: entry(
            ["test"],
            ["integrationTest"],
            [ALL],
        )}
    if any(project.startswith(LIBRARY_PREFIX) for project in projects):
        return {AFFECTED: run(projects)}
    return {project: run([project]) for project in projects}


def changed_paths(base: str) -> list[str]:
    return subprocess.check_output(
        ["git", "diff", "--name-only", "--no-renames", "-z", base, "HEAD"]
    ).decode("utf-8").split("\0")


def previous_file(base: str, path: str) -> str | None:
    """Content that a file had in the commit to compare with, or None when it did not exist."""
    try:
        return subprocess.check_output(["git", "show", f"{base}:{path}"]).decode("utf-8")
    except subprocess.CalledProcessError:
        return None


def output(key: str, value: list[str] | dict[str, dict[str, str]]) -> None:
    print(f"{key}=" + json.dumps(value, separators=(",", ":")))


def ci(root: Path) -> None:
    service = os.environ.get("SERVICIO", "")
    images: list[str] = []
    rows: list[tuple[str, str]] = []
    reason = ""
    others = other_checks(None)
    if service == ALL:
        projects = [ALL]
        reason = "**Se revisa todo.** Se pidió así en una ejecución manual."
    elif service:
        if not SERVICE_NAME.fullmatch(service):
            raise ValueError("Invalid service name")
        if not (root / "services" / service / "build.gradle.kts").is_file():
            raise ValueError(f"Unknown service: {service}")
        projects = [service]
        others = {name: False for name in OTHER_CHECKS}
        reason = f"**Se revisa solo `{service}`.** Se pidió así en una ejecución manual."
    elif os.environ.get("EVENTO") == "pull_request":
        base = os.environ["BASE"]
        paths = changed_paths(base)
        previous = previous_file(base, CATALOG) if CATALOG in paths else None
        projects = select_projects(paths, root, previous)
        images = pull_request_images(paths, root, os.environ["RAMA"])
        others = other_checks(paths)
        rows = explain(paths, root, previous)
    else:
        projects = [ALL]
        reason = "**Se revisa todo.** No hay un cambio con el que comparar."
    plan = plan_tests(projects, root)
    output("proyectos", list(plan))
    output("seleccion", projects)
    output("pruebas", plan)
    for check in CHECKS:
        print(f"{check}=" + " ".join(check_tasks(projects, check, root)))
    output("imagenes", images)
    for name, runs in others.items():
        print(f"{name}={str(runs).lower()}")
    write_summary(summary(projects, rows, root, images, reason, others))


def images(root: Path) -> None:
    requested = os.environ.get("SERVICIO", "")
    services = candidates(root)
    keycloak = [KEYCLOAK] if (root / "infra" / KEYCLOAK / "Dockerfile").is_file() else []
    every_image = with_dockerfile(services, root) + keycloak
    if requested == PLATFORM:
        if (os.environ.get("EVENTO") != "workflow_dispatch" or
                os.environ.get("GITHUB_REF") != "refs/heads/qa" or os.environ.get("LAB") != "B"):
            raise ValueError("PLATFORM requires a manual QA run for laboratory B")
        missing = [name for name in PLATFORM_IMAGES if name not in every_image]
        if missing:
            raise ValueError("PLATFORM requires Dockerfiles for: " + ", ".join(missing))
        selected, buildable = [], list(PLATFORM_IMAGES)
    elif requested == KEYCLOAK and keycloak:
        selected, buildable = [], keycloak
    elif requested:
        if requested == ALL:
            selected, buildable = services, every_image
        elif requested in services:
            selected, buildable = [requested], with_dockerfile([requested], root)
        else:
            raise ValueError(f"Unknown or excluded service: {requested}")
    else:
        base = os.environ.get("BASE", "")
        pushed = os.environ.get("EVENTO") == "push" and base and set(base) != {"0"}
        selected = select_published(changed_paths(base), root) if pushed else services
        # A merge deploys the whole environment, which may be a new laboratory without any image:
        # all of them are built.
        buildable = every_image
    output("servicios", buildable)
    output("sin_dockerfile", [name for name in selected if name not in buildable])


def reuse(root: Path) -> None:
    """Of the images that the CD can build, the ones that some laboratory still lacks.

    A laboratory that answered lists the images it has no copy of this code for. The union of those
    lists is built. A laboratory that is off, or whose session ended, does not answer and does not
    count. When none answered, or when someone asked for a service by hand, everything that was
    selected is built, as before: nothing is skipped on a guess.
    """
    candidates = json.loads(os.environ.get("CANDIDATES") or "[]")
    folder = Path(os.environ.get("EXISTING_FOLDER") or "")
    reports = sorted(folder.glob("missing.*.json")) if folder.is_dir() else []
    if os.environ.get("SERVICIO") or not reports:
        selected = candidates
        write_summary("- Se construye todo lo seleccionado: " + (
            "se pidió a mano." if os.environ.get("SERVICIO")
            else "ningún laboratorio respondió qué imágenes tiene."))
    else:
        lacking = set()
        for report in reports:
            lab = report.name.split(".")[1]
            missing = json.loads(report.read_text(encoding="utf-8"))
            write_summary(f"- Laboratorio {lab} no tiene: `{missing}`")
            lacking.update(missing)
        selected = [name for name in candidates if name in lacking]
        reused = [name for name in candidates if name not in lacking]
        write_summary(f"- Se construye: `{selected}`")
        write_summary(f"- Ya existen en todos los laboratorios que respondieron: `{reused}`")
    output("servicios", selected)


COMMANDS = {"ci": (ci, "CI projects"), "images": (images, "image builds"),
            "reuse": (reuse, "images to build")}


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
