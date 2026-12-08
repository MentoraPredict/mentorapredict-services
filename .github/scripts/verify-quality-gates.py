"""Check the architecture and domain coverage gates of the services that CI has just built.

Run it after `./gradlew build integrationTest`: it reads the reports Gradle left in
`services/<name>/build`. It never runs the build itself.
"""

import os
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ARCHITECTURE_SUITE = "ArquitecturaHexagonalTest"
MINIMUM_DOMAIN_COVERAGE = 80.0
EXCLUDED = {"sample-service"}


def services(root: Path, selection: str) -> list[str]:
    """Return the services to check: all of them, or those named in `selection`, by spaces."""
    if selection == "ALL-SERVICES":
        return sorted(
            path.parent.name
            for path in (root / "services").glob("*/build.gradle.kts")
            if path.parent.name not in EXCLUDED
        )
    names = selection.split()
    if not names:
        raise ValueError("No service is named")
    for name in names:
        if not re.fullmatch(r"[a-z0-9][a-z0-9-]*", name):
            raise ValueError(f"Invalid service name: {name!r}")
        if name in EXCLUDED:
            raise ValueError(f"{name} is excluded from the quality gates")
        if not (root / "services" / name / "build.gradle.kts").is_file():
            raise ValueError(f"Unknown service: {name}")
    return names


def check_architecture(root: Path, service: str) -> str | None:
    """Return a failure message, or None when the ArchUnit suite ran and executed tests."""
    report_dir = root / "services" / service / "build" / "test-results" / "test"
    matching: list[Path] = []
    for report in sorted(report_dir.glob("TEST-*.xml")):
        try:
            suite = ET.parse(report).getroot()
        except ET.ParseError as error:
            return f"invalid JUnit XML in {report}: {error}"
        if ARCHITECTURE_SUITE in suite.attrib.get("name", "") or ARCHITECTURE_SUITE in report.name:
            matching.append(report)
    if not matching:
        return f"the architecture gate did not run: no JUnit report for {ARCHITECTURE_SUITE} in {report_dir}"
    executed = 0
    for report in matching:
        suite = ET.parse(report).getroot()
        executed += int(suite.attrib.get("tests", "0")) - int(suite.attrib.get("skipped", "0"))
    if executed == 0:
        return f"{ARCHITECTURE_SUITE} reported no executed tests (all skipped or empty)"
    return None


def domain_coverage(root: Path, service: str) -> tuple[int, int] | str:
    """Return (covered, missed) domain lines, or a failure message when the report is missing."""
    report = (root / "services" / service / "build" / "reports" / "jacoco" / "test"
              / "jacocoTestReport.xml")
    if not report.is_file():
        return f"JaCoCo XML report not found: {report}"
    covered = missed = 0
    for package in ET.parse(report).getroot().findall("package"):
        if "/domain/" not in f"/{package.attrib.get('name', '')}/":
            continue
        for counter in package.findall("counter"):
            if counter.attrib.get("type") == "LINE":
                covered += int(counter.attrib["covered"])
                missed += int(counter.attrib["missed"])
    return covered, missed


def check_coverage(root: Path, service: str) -> tuple[str | None, str]:
    """Return (failure or None, one-line summary) for the domain line coverage."""
    result = domain_coverage(root, service)
    if isinstance(result, str):
        return result, result
    covered, missed = result
    total = covered + missed
    if total == 0:
        return None, "no executable domain lines yet; the threshold is not applicable"
    percentage = covered * 100.0 / total
    summary = (f"domain line coverage {percentage:.2f}% ({covered}/{total} lines; "
               f"minimum {MINIMUM_DOMAIN_COVERAGE:.2f}%)")
    if percentage < MINIMUM_DOMAIN_COVERAGE:
        return f"domain coverage is below the required {MINIMUM_DOMAIN_COVERAGE:.0f}%", summary
    return None, summary


def main() -> int:
    root = Path.cwd()
    try:
        selected = services(root, os.environ.get("PROYECTO", "ALL-SERVICES"))
    except ValueError as error:
        print(f"Cannot select the services to check: {error}", file=sys.stderr)
        return 1
    failures: list[str] = []
    for service in selected:
        print(f"{service}:")
        problem = check_architecture(root, service)
        if problem:
            failures.append(f"{service}: {problem}")
            print(f"  FAIL architecture: {problem}")
        else:
            print(f"  ok   architecture: {ARCHITECTURE_SUITE} ran")
        problem, summary = check_coverage(root, service)
        if problem:
            failures.append(f"{service}: {problem}")
            print(f"  FAIL coverage: {summary if problem == summary else problem + '; ' + summary}")
        else:
            print(f"  ok   coverage: {summary}")
    if failures:
        print("\nQuality gates failed:", file=sys.stderr)
        for failure in failures:
            print(f"- {failure}", file=sys.stderr)
        return 1
    print(f"\nQuality gates passed for {len(selected)} service(s).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
