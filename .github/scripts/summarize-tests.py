"""Summarise the JUnit reports that the test jobs of CI leave as artifacts, in a Markdown table.

Usage: python3 summarize-tests.py <folder>

The folder holds one subfolder per artifact, named `resultados-<type>-<project>` (for example
`resultados-unitarias-identity-service`), with the `TEST-*.xml` files that Gradle wrote. The
table has one row per type and project, so unit and functional tests are told apart. The script
only reports: it never fails because of the numbers, as the jobs that ran the tests already do.
"""

from dataclasses import dataclass
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

PREFIX = "resultados-"
TYPES = {"unitarias": "Unitarias", "funcionales": "Funcionales e integración"}


@dataclass
class Counts:
    tests: int = 0
    failed: int = 0
    skipped: int = 0
    seconds: float = 0.0
    unreadable: int = 0

    @property
    def passed(self) -> int:
        return max(self.tests - self.failed - self.skipped, 0)


def split_name(folder: str) -> tuple[str, str] | None:
    """Return the type and the project of an artifact folder, or None if it is not ours."""
    if not folder.startswith(PREFIX):
        return None
    kind, _, project = folder[len(PREFIX):].partition("-")
    if kind not in TYPES or not project:
        return None
    return kind, project


def count(folder: Path) -> Counts:
    """Add up the test suites of every report under `folder`."""
    total = Counts()
    for report in sorted(folder.rglob("TEST-*.xml")):
        try:
            suite = ET.parse(report).getroot()
            total.tests += int(suite.get("tests", 0))
            total.failed += int(suite.get("failures", 0)) + int(suite.get("errors", 0))
            total.skipped += int(suite.get("skipped", 0))
            total.seconds += float(suite.get("time", 0))
        except (ET.ParseError, ValueError):
            total.unreadable += 1
    return total


def summarize(root: Path) -> str:
    """Return the table, or a sentence when no test job left a report."""
    rows = []
    if root.is_dir():
        for folder in sorted(root.iterdir()):
            name = split_name(folder.name)
            if name and folder.is_dir():
                rows.append((name, count(folder)))
    if not rows:
        return "No quedó ningún reporte de pruebas: los trabajos no se ejecutaron o no escribieron ninguno.\n"
    # Unit tests first, then functional ones, and the projects in order.
    rows.sort(key=lambda row: (list(TYPES).index(row[0][0]), row[0][1]))
    lines = [
        "| Tipo | Proyecto | Pruebas | Correctas | Fallidas | Omitidas | Tiempo |",
        "| --- | --- | ---: | ---: | ---: | ---: | ---: |",
    ]
    for (kind, project), counts in rows:
        note = f" (reportes ilegibles: {counts.unreadable})" if counts.unreadable else ""
        lines.append(
            f"| {TYPES[kind]} | {project}{note} | {counts.tests} | {counts.passed} | "
            f"{counts.failed} | {counts.skipped} | {counts.seconds:.1f} s |"
        )
    return "\n".join(lines) + "\n"


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print("Usage: summarize-tests.py <folder>", file=sys.stderr)
        return 2
    print(summarize(Path(argv[1])), end="")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
