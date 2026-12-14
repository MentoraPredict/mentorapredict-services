#!/usr/bin/env python3
"""Writes for the summary of the job the result of the quality gate, condition by condition, and the
findings behind it: each vulnerability and each problem of the new code, with its file and line."""

import base64
import json
import os
import urllib.error
import urllib.parse
import urllib.request

PROJECT = "mentorapredict-services"
ROWS = 50
SEVERITIES = {"BLOCKER": "Bloqueante", "CRITICAL": "Crítica", "MAJOR": "Mayor", "MINOR": "Menor",
              "INFO": "Informativa"}
# Title of each list and what it asks api/issues/search for. Vulnerabilities are listed wherever they
# are; the rest only in new code, which is what the gate judges.
LISTS = [("Vulnerabilidades abiertas", {"types": "VULNERABILITY"}),
         ("Errores y deuda del código nuevo", {"types": "BUG,CODE_SMELL", "inNewCodePeriod": "true"})]
CONDITIONS = {
    "new_coverage": ("Cobertura del código nuevo (%)", "mínimo"),
    "new_duplicated_lines_density": ("Duplicación en el código nuevo (%)", "máximo"),
    "new_vulnerabilities": ("Vulnerabilidades nuevas", "máximo"),
    "new_blocker_violations": ("Bloqueantes nuevos, como la complejidad ciclomática", "máximo"),
    "new_reliability_rating": ("Fiabilidad del código nuevo (1 = A)", "máximo"),
    "new_maintainability_rating": ("Mantenibilidad del código nuevo (1 = A)", "máximo"),
}


def table(status: dict, url: str) -> str:
    """The Markdown of the answer of api/qualitygates/project_status."""
    passed = status.get("status") == "OK"
    lines = ["## Quality gate de SonarQube", "",
             "**✅ Se cumple.**" if passed else f"**❌ No se cumple** ({status.get('status', 'sin estado')}).", "",
             "| Condición | Medido | Límite | Resultado |", "| --- | ---: | ---: | --- |"]
    for condition in status.get("conditions", []):
        metric = condition.get("metricKey", "")
        name, limit = CONDITIONS.get(metric, (metric, ""))
        lines.append(f"| {name} | {condition.get('actualValue', '–')} | "
                     f"{limit} {condition.get('errorThreshold', '–')} | "
                     f"{'✅' if condition.get('status') == 'OK' else '❌'} |")
    lines += ["", f"Detalle: {url.rstrip('/')}/dashboard?id={PROJECT}"]
    return "\n".join(lines)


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
    lines += ["| Severidad | Archivo y línea | Regla | Problema |", "| --- | --- | --- | --- |"]
    for issue in issues[:ROWS]:
        place = issue.get("component", "").split(":", 1)[-1]
        if issue.get("line"):
            place += f":{issue['line']}"
        severity = issue.get("severity", "")
        lines.append(f"| {SEVERITIES.get(severity, severity or '–')} | `{cell(place)}` | "
                     f"`{cell(issue.get('rule', ''))}` | {cell(issue.get('message', ''))} |")
    if total > len(issues[:ROWS]):
        lines += ["", f"Se muestran {len(issues[:ROWS])}; el resto está en el servidor."]
    return "\n".join(lines)


def get(url: str, path: str, query: dict) -> dict:
    credentials = base64.b64encode(f"{os.environ['SONAR_TOKEN']}:".encode()).decode()
    request = urllib.request.Request(f"{url}/{path}?{urllib.parse.urlencode(query)}",
                                     headers={"Authorization": f"Basic {credentials}"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def main() -> None:
    url = os.environ["SONAR_HOST_URL"].rstrip("/")
    print(table(get(url, "api/qualitygates/project_status", {"projectKey": PROJECT})["projectStatus"], url))
    for title, asked in LISTS:
        query = {"components": PROJECT, "issueStatuses": "OPEN,CONFIRMED", "ps": str(ROWS),
                 "s": "SEVERITY", "asc": "false", **asked}
        print()
        try:
            print(findings(title, get(url, "api/issues/search", query)))
        except urllib.error.HTTPError as error:
            print(f"### {title}\n\nNo se pudo leer el detalle (HTTP {error.code}); míralo en el servidor.")


if __name__ == "__main__":
    main()
