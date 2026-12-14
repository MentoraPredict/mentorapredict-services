#!/usr/bin/env python3
"""Writes for the summary of the job what SonarQube answered, with the fields of the report that the
course asks for: the quality gate condition by condition, the measures and the findings behind them,
each with its file and line."""

import base64
import datetime
import json
import os
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROWS = 50
SEVERITIES = ["BLOCKER", "HIGH", "MEDIUM", "LOW"]
# Sonar names most measures twice: as in the current mode of the server and as in the old one.
NAMES = {
    "new_violations": "Issues nuevos",
    "new_security_hotspots_reviewed": "Security hotspots revisados (%)",
    "new_coverage": "Cobertura (%)",
    "new_duplicated_lines_density": "Líneas duplicadas (%)",
    "software_quality_blocker_issues": "Issues de severidad Blocker",
    "blocker_violations": "Issues de severidad Blocker",
    "software_quality_high_issues": "Issues de severidad High",
    "critical_violations": "Issues de severidad High",
    "coverage": "Cobertura (%)",
    "duplicated_lines_density": "Líneas duplicadas (%)",
    "software_quality_maintainability_rating": "Maintainability Rating",
    "sqale_rating": "Maintainability Rating",
    "software_quality_reliability_rating": "Reliability Rating",
    "reliability_rating": "Reliability Rating",
    "software_quality_security_rating": "Security Rating",
    "security_rating": "Security Rating",
}
MEASURES = ["ncloc", "coverage", "duplicated_lines_density"]
# Security, reliability and maintainability: the current names and the old ones.
RATINGS = [["software_quality_security_rating", "software_quality_reliability_rating",
            "software_quality_maintainability_rating"],
           ["security_rating", "reliability_rating", "sqale_rating"]]
# Title of each list and what it asks api/issues/search for.
LISTS = [("Hallazgos Blocker y High de todo el código", {"impactSeverities": "BLOCKER,HIGH"}),
         ("Issues del código nuevo", {"inNewCodePeriod": "true"})]


def value(metric: str, raw) -> str:
    """A measure as the server shows it: the ratings are letters."""
    if raw is None:
        return "–"
    if metric.endswith("_rating"):
        return "ABCDE"[int(float(raw)) - 1]
    return str(raw)


def name(metric: str) -> str:
    return NAMES.get(metric, metric)


def conditions(status: dict) -> str:
    """The Markdown of the answer of api/qualitygates/project_status, new code apart."""
    lines = []
    for title, new in (("Código nuevo", True), ("Todo el código", False)):
        rows = [c for c in status.get("conditions", []) if c.get("metricKey", "").startswith("new_") == new]
        if not rows:
            continue
        lines += ["", f"### {title}", "", "| Condición | Medido | Límite | Resultado |",
                  "| --- | ---: | ---: | --- |"]
        for condition in rows:
            metric = condition.get("metricKey", "")
            limit = "mínimo" if condition.get("comparator") == "LT" else "máximo"
            lines.append(f"| {name(metric)} | {value(metric, condition.get('actualValue'))} | "
                         f"{limit} {value(metric, condition.get('errorThreshold'))} | "
                         f"{'✅' if condition.get('status') == 'OK' else '❌'} |")
    return "\n".join(lines)


def failed(status: dict) -> str:
    names = []
    for condition in status.get("conditions", []):
        if condition.get("status") != "OK":
            metric = condition.get("metricKey", "")
            names.append(name(metric) + (" (código nuevo)" if metric.startswith("new_") else ""))
    return ", ".join(names) or "Ninguna"


def report(version: str, date: str, status: dict, measures: dict, severities: dict) -> str:
    """The table of the report of the course. What the token could not read is left to the server."""
    missing = "ver en el servidor"

    def measure(*metrics: str) -> str:
        for metric in metrics:
            if metric in measures:
                return value(metric, measures[metric])
        return missing

    counts = " / ".join(str(severities.get(s, 0)) for s in SEVERITIES) if severities else missing
    ratings = " / ".join(measure(current, old) for current, old in zip(*RATINGS))
    rows = [("Fecha y versión del escaneo", f"{date}, versión {version}"),
            ("Estado del Quality Gate", "✅ Passed" if status.get("status") == "OK" else "❌ Failed"),
            ("Condición(es) que fallaron", failed(status)),
            ("Líneas de código", measure("ncloc")),
            ("Issues (Blocker / High / Medium / Low)", counts),
            ("Ratings (Security / Reliability / Maintainability)", ratings),
            ("Cobertura (%)", measure("coverage")),
            ("Duplicación (%)", measure("duplicated_lines_density"))]
    return "\n".join(["| Elemento | Resultado |", "| --- | --- |"] + [f"| {k} | {v} |" for k, v in rows])


def cell(text: str) -> str:
    """A value that cannot break the row of a Markdown table."""
    return " ".join(text.split()).replace("|", "\\|")


def findings(title: str, answer: dict) -> str:
    """The Markdown of the answer of api/issues/search."""
    issues = answer.get("issues", [])
    total = answer.get("paging", {}).get("total", answer.get("total", len(issues)))
    lines = [f"### {title}: {total}", ""]
    if not issues:
        return "\n".join(lines + ["Ninguno."])
    lines += ["| Severidad | Archivo y línea | Regla (OWASP / CWE) | Problema |", "| --- | --- | --- | --- |"]
    for issue in issues[:ROWS]:
        place = issue.get("component", "").split(":", 1)[-1]
        if issue.get("line"):
            place += f":{issue['line']}"
        impacts = issue.get("impacts") or [{}]
        severity = impacts[0].get("severity") or issue.get("severity", "–")
        rule = issue.get("rule", "")
        tags = [tag for tag in issue.get("tags", []) if tag.startswith(("cwe", "owasp"))]
        if tags:
            rule += f" ({', '.join(tags)})"
        lines.append(f"| {severity.capitalize()} | `{cell(place)}` | {cell(rule)} | "
                     f"{cell(issue.get('message', ''))} |")
    if total > len(issues[:ROWS]):
        lines += ["", f"Se muestran {len(issues[:ROWS])}; el resto está en el servidor."]
    return "\n".join(lines)


def get(url: str, path: str, query: dict) -> dict:
    credentials = base64.b64encode(f"{os.environ['SONAR_TOKEN']}:".encode()).decode()
    request = urllib.request.Request(f"{url}/{path}?{urllib.parse.urlencode(query)}",
                                     headers={"Authorization": f"Basic {credentials}"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def read_measures(url: str, project: str) -> dict:
    """A server that does not know a measure answers 404, so the old names are tried afterwards."""
    for ratings in RATINGS:
        try:
            answer = get(url, "api/measures/component",
                         {"component": project, "metricKeys": ",".join(MEASURES + ratings)})
        except urllib.error.HTTPError:
            continue
        return {m["metric"]: m["value"] for m in answer["component"]["measures"] if "value" in m}
    return {}


def read_severities(url: str, project: str) -> dict:
    try:
        answer = get(url, "api/issues/search", {"components": project, "issueStatuses": "OPEN,CONFIRMED",
                                                "ps": "1", "facets": "impactSeverities"})
    except urllib.error.HTTPError:
        return {}
    for facet in answer.get("facets", []):
        if facet.get("property") == "impactSeverities":
            return {item["val"]: item["count"] for item in facet["values"]}
    return {}


def version() -> str:
    """The version that the analysis was given, the one that each delivery raises."""
    properties = Path("sonar-project.properties")
    if properties.is_file():
        for line in properties.read_text(encoding="utf-8").splitlines():
            if line.startswith("sonar.projectVersion="):
                return line.split("=", 1)[1].strip()
    return "sin dato"


def main() -> None:
    url = os.environ["SONAR_HOST_URL"].rstrip("/")
    project = os.environ["SONAR_PROJECT_KEY"]
    member = os.environ.get("SONAR_LAB")
    dashboard = f"{url}/dashboard?id={project}"
    print(f"## SonarQube{f' MOD-{member}' if member else ''}: `{project}`")
    print()
    try:
        status = get(url, "api/qualitygates/project_status", {"projectKey": project})["projectStatus"]
    except urllib.error.HTTPError as error:
        print(f"No se pudo leer el quality gate (HTTP {error.code}); míralo en {dashboard}")
        return
    date = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    print(report(version(), date, status, read_measures(url, project), read_severities(url, project)))
    print(conditions(status))
    for title, asked in LISTS:
        query = {"components": project, "issueStatuses": "OPEN,CONFIRMED", "ps": str(ROWS),
                 "s": "SEVERITY", "asc": "false", **asked}
        print()
        try:
            print(findings(title, get(url, "api/issues/search", query)))
        except urllib.error.HTTPError as error:
            print(f"### {title}\n\nNo se pudo leer el detalle (HTTP {error.code}). Agrega el secreto "
                  "`SONAR_READ_TOKEN` con un User Token, o míralo en el servidor.")
    print(f"\nDashboard: {dashboard}")


if __name__ == "__main__":
    main()
