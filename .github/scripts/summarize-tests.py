"""Count the tests of the CI jobs and write the summary of a run.

  summarize-tests.py collect <unitarias|funcionales> <out.json>
      In a test job: counts the JUnit reports of Gradle by module, keeps the failed tests and, for the
      unit tests, the architecture tests and the domain coverage.
  summarize-tests.py terraform <log> <out.json>
      In the Terraform job: counts the tests of `terraform test` in the log of check-terraform.sh.
  summarize-tests.py report <results folder> <load tests folder>
      In the last job: prints the summary of the run in Markdown, from the files above, the summary of
      k6 and the result of each job (environment variables).

Each file says inside what it counts. The download of artifacts puts a single artifact straight in
the folder, without one folder per artifact, so nothing is read from the folder names.
The script only reports: it never fails because of the numbers, as the jobs already do.
"""

import importlib.util
import json
import os
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

FILE_NAME = "resumen-pruebas.json"
TASKS = {"unitarias": "test", "funcionales": "integrationTest"}
LABELS = {"unitarias": "Unitarias", "funcionales": "Funcionales e integración", "terraform": "Terraform"}
ARCHITECTURE_SUITE = "ArquitecturaHexagonalTest"
SHOWN_FAILURES = 20
STATES = {"success": "✅ Correcto", "failure": "❌ Falló", "cancelled": "⚠️ Cancelado",
          "skipped": "⚪ Omitido"}


def counts(name: str = "") -> dict:
    return {"name": name, "tests": 0, "failed": 0, "skipped": 0, "seconds": 0.0, "unreadable": 0}


def add(total: dict, part: dict) -> dict:
    for key in ("tests", "failed", "skipped", "seconds", "unreadable"):
        total[key] += part.get(key, 0)
    return total


def passed(total: dict) -> int:
    return max(total["tests"] - total["failed"] - total["skipped"], 0)


def one_line(text: str, limit: int = 160) -> str:
    """Text of a test that is safe inside a Markdown list or table."""
    text = " ".join(text.split()).replace("`", "'").replace("|", "\\|").replace("<", "&lt;")
    return text if len(text) <= limit else text[: limit - 1] + "…"


# In the test jobs -------------------------------------------------------------------------------

def domain_coverage(root: Path) -> list[dict]:
    """Domain line coverage of each service, read as verify-quality-gates.py does."""
    gates = Path(__file__).with_name("verify-quality-gates.py")
    spec = importlib.util.spec_from_file_location("verify_quality_gates", gates)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    rows = []
    for report in sorted(root.glob("services/*/build/reports/jacoco")):
        service = report.parents[1].parent.name
        result = module.domain_coverage(root, service)
        if not isinstance(result, str) and sum(result):
            rows.append({"service": service, "covered": result[0], "total": sum(result),
                         "minimum": module.MINIMUM_DOMAIN_COVERAGE})
    return rows


def collect(kind: str, root: Path) -> dict:
    modules: dict[str, dict] = {}
    architecture = None
    failures = []
    pattern = f"*/*/build/test-results/{TASKS[kind]}/TEST-*.xml"
    for report in sorted(root.glob(pattern)):
        name = report.relative_to(root).parts[1]
        total = modules.setdefault(name, counts(name))
        try:
            suite = ET.parse(report).getroot()
            part = {"tests": int(suite.get("tests", 0)),
                    "failed": int(suite.get("failures", 0)) + int(suite.get("errors", 0)),
                    "skipped": int(suite.get("skipped", 0)),
                    "seconds": float(suite.get("time", 0))}
        except (ET.ParseError, ValueError):
            total["unreadable"] += 1
            continue
        add(total, part)
        if ARCHITECTURE_SUITE in suite.get("name", ""):
            architecture = add(architecture or counts(), part)
        for case in suite.iter("testcase"):
            problem = case.find("failure")
            problem = case.find("error") if problem is None else problem
            if problem is not None:
                test = f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name', '')}"
                failures.append({"module": name, "test": one_line(test),
                                 "message": one_line(problem.get("message", ""))})
    data = {"kind": kind, "modules": list(modules.values()), "failures": failures}
    if kind == "unitarias":
        data["architecture"] = architecture
        data["coverage"] = domain_coverage(root)
    return data


def terraform(log: str) -> dict:
    """The counts `terraform test` printed for each folder of the log of check-terraform.sh."""
    modules, failures, folder = [], [], ""
    for line in log.splitlines():
        if line.startswith("== "):
            folder = line[3:].strip().removeprefix("infra/terraform/")
        elif match := re.match(r"(?:Success|Failure)! (\d+) passed, (\d+) failed(?:, (\d+) skipped)?\.", line):
            good, bad, skipped = (int(value or 0) for value in match.groups())
            modules.append({**counts(folder), "tests": good + bad + skipped, "failed": bad,
                            "skipped": skipped})
        elif match := re.match(r'\s*run "([^"]+)"\.\.\. fail', line):
            failures.append({"module": folder, "test": one_line(match.group(1)), "message": ""})
    return {"kind": "terraform", "modules": modules, "failures": failures}


# In the last job --------------------------------------------------------------------------------

def read_results(root: Path) -> tuple[dict, dict, list, list]:
    """Modules by type and name, architecture, coverage and failures of every file under root."""
    modules: dict[str, dict] = {}
    architecture: dict = {}
    coverage, failures = [], []
    for path in sorted(root.rglob(FILE_NAME)) if root.is_dir() else []:
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
            kind = data["kind"]
        except (ValueError, KeyError):
            continue
        by_name = modules.setdefault(kind, {})
        for part in data.get("modules", []):
            add(by_name.setdefault(part["name"], counts(part["name"])), part)
        if data.get("architecture"):
            add(architecture.setdefault("total", counts()), data["architecture"])
        coverage += data.get("coverage", [])
        failures += [{**failure, "kind": kind} for failure in data.get("failures", [])]
    return modules, architecture.get("total"), coverage, failures


def read_load(root: Path) -> dict | None:
    """The measures of the summaries k6 exported, one per laboratory tested.

    With several laboratories the counts are added and the times are the worst of them.
    """
    measures = []
    for path in sorted(root.rglob("summary.json")) if root.is_dir() else []:
        try:
            measures.append(measures_of(json.loads(path.read_text(encoding="utf-8"))))
        except ValueError:
            continue
    if not measures:
        return None

    def known(key: str) -> list:
        return [measure[key] for measure in measures if measure[key] is not None]

    total = {key: sum(known(key)) if known(key) else None
             for key in ("passes", "fails", "requests", "dropped")}
    worst = {key: max(known(key), default=None) for key in ("failed_rate", "p95", "p99")}
    return {**total, **worst, "laboratories": len(measures)}


def read_module_b(root: Path) -> dict:
    """Combine only fixed, sanitized per-operation metrics without exposing tags or IDs."""
    result = {}
    for path in sorted(root.rglob("summary.json")) if root.is_dir() else []:
        try:
            metrics = json.loads(path.read_text(encoding="utf-8")).get("metrics", {})
        except (ValueError, OSError):
            continue
        for operation in ("query", "list", "isolation", "aca_periods", "aca_structure", "aca_pagination"):
            suffix = "{operation:" + operation + "}"
            count = metrics.get("peo_samples" + suffix, {}).get("count")
            latency = metrics.get("peo_end_to_end_ms" + suffix, {})
            if not isinstance(count, (int, float)) or not isinstance(latency, dict):
                continue
            row = result.setdefault(operation, {"count": 0, "rate": 0, "has_rate": False, "error": None, "med": None, "p95": None, "p99": None})
            row["count"] += count
            rate = metrics.get("peo_samples" + suffix, {}).get("rate")
            if isinstance(rate, (int, float)):
                row["rate"] += rate
                row["has_rate"] = True
            errors = metrics.get("peo_http_5xx" + suffix, {})
            error = errors.get("rate", errors.get("value")) if isinstance(errors, dict) else None
            if isinstance(error, (int, float)):
                row["error"] = max(row["error"], error) if row["error"] is not None else error
            for field in ("med", "p95", "p99"):
                key = {"med": "med", "p95": "p(95)", "p99": "p(99)"}[field]
                value = latency.get(key)
                if isinstance(value, (int, float)):
                    row[field] = max(row[field], value) if row[field] is not None else value
    return result

def measures_of(summary: dict) -> dict:
    metrics = summary.get("metrics", {})

    def value(name: str, *keys: str):
        data = metrics.get(name) or {}
        data = data.get("values") or data
        return next((data[key] for key in keys if key in data), None)

    return {
        "passes": value("checks", "passes") or 0,
        "fails": value("checks", "fails") or 0,
        "requests": value("http_reqs", "count"),
        "failed_rate": value("http_req_failed", "rate", "value"),
        "p95": value("http_req_duration", "p(95)"),
        "p99": value("http_req_duration", "p(99)"),
        "dropped": value("dropped_iterations", "count"),
    }


def skip_reason(job: str, env: dict) -> str:
    if env.get("CAMBIOS") == "failure" or (job != "ESTATICO" and env.get("ESTATICO") == "failure"):
        return "falló un trabajo anterior"
    if env.get("RAPIDO") == "true" and env.get(f"{job}_EN_DEV") != "true" and env.get("PROYECTOS") != "[]":
        return "en PR a dev no se ejecutan"
    return "el cambio no le afecta"


# What the analysis answered when it does not block: the job succeeds and this says what happened.
SAST_STATES = {"": "⚪ Sin análisis: ningún ambiente tiene SONAR_ENABLED",
               "gate": "⚠️ Quality gate no superado (no bloquea)",
               "down": "⚠️ Sin analizar: falta configuración o el servidor no responde (no bloquea)",
               "error": "⚠️ El análisis no llegó al servidor (no bloquea)"}


def state(job: str, env: dict) -> str:
    result = env.get(job, "")
    if job in ("CARGA", "SAST") and not result:
        return "⚪ Todavía no está en el CI de esta rama"
    if result == "skipped":
        if job == "CARGA":
            return "⚪ Omitido: solo en PR a qa o main, o si se pide"
        if job == "SAST":
            return "⚪ Omitido: solo en PR a qa o main y con CI_SONARQUBE"
        return f"⚪ Omitido: {skip_reason(job, env)}"
    if job == "SAST" and result == "success":
        return SAST_STATES.get(env.get("SAST_ESTADO", ""), STATES["success"])
    return STATES.get(result, "⚪ Sin resultado")


def count_row(label: str, job_state: str, total: dict | None, time: bool = True) -> str:
    if not total or not total["tests"]:
        if job_state == STATES["success"]:
            job_state = "✅ Correcto (sin pruebas)"
        return f"| {label} | {job_state} | – | – | – | – | – |"
    seconds = f"{total['seconds']:.1f} s" if time else "–"
    return (f"| {label} | {job_state} | {total['tests']} | {passed(total)} | {total['failed']} | "
            f"{total['skipped']} | {seconds} |")


def sum_of(by_name: dict) -> dict:
    total = counts()
    for part in by_name.values():
        add(total, part)
    return total


JOBS = [("CAMBIOS", "1. Detectar cambios"), ("ESTATICO", "2. Análisis estático"),
        ("UNITARIAS", "3. Pruebas unitarias"), ("FUNCIONALES", "4. Pruebas funcionales"),
        ("IMAGEN", "5. Comprobar imagen"), ("SECRETOS", "6. Escaneo de secretos"),
        ("TERRAFORM", "7. Terraform"), ("OPENAPI", "8. Contratos OpenAPI"),
        ("CARGA", "9. Pruebas de carga"), ("SAST", "10. Análisis SAST")]


def report(results: Path, load_folder: Path, env: dict) -> str:
    modules, architecture, coverage, failures = read_results(results)
    load = read_load(load_folder)
    module_b = read_module_b(load_folder)
    broken = [label for job, label in JOBS if env.get(job) in ("failure", "cancelled")]
    lines = ["## Resumen de CI", "",
             f"**❌ Con fallos:** {', '.join(broken)}." if broken else "**✅ Ningún trabajo falló.**", "",
             "### Pruebas", "",
             "| Tipo | Estado | Total | Correctas | Fallidas | Omitidas | Tiempo |",
             "| --- | --- | ---: | ---: | ---: | ---: | ---: |"]
    for kind, job in (("unitarias", "UNITARIAS"), ("funcionales", "FUNCIONALES")):
        lines.append(count_row(LABELS[kind], state(job, env), sum_of(modules.get(kind, {}))))
        if kind == "unitarias" and architecture:
            outcome = STATES["failure"] if architecture["failed"] else STATES["success"]
            lines.append(count_row("↳ de ellas, de arquitectura", outcome, architecture))
    lines.append(count_row(LABELS["terraform"], state("TERRAFORM", env),
                           sum_of(modules.get("terraform", {})), time=False))
    checks = None
    if load:
        checks = {**counts(), "tests": load["passes"] + load["fails"], "failed": load["fails"]}
    load_state = state("CARGA", env)
    if not load and env.get("ALLOW_EMPTY_QA_PR") == "true" and env.get("CARGA") == "success":
        load_state = "\u26aa No ejecutado: QA sin configurar"
    lines.append(count_row("Carga (k6, verificaciones)", load_state, checks, time=False))
    lines.append("| Extremo a extremo | ⚪ Todavía no hay una suite | – | – | – | – | – |")

    detail = [(kind, part) for kind in LABELS for _, part in sorted(modules.get(kind, {}).items())]
    if detail:
        lines += ["", "### Por proyecto", "",
                  "| Tipo | Proyecto | Total | Correctas | Fallidas | Omitidas |",
                  "| --- | --- | ---: | ---: | ---: | ---: |"]
        for kind, part in detail:
            note = f" (reportes ilegibles: {part['unreadable']})" if part["unreadable"] else ""
            lines.append(f"| {LABELS[kind]} | {part['name']}{note} | {part['tests']} | {passed(part)} | "
                         f"{part['failed']} | {part['skipped']} |")
    if coverage:
        lines += ["", "### Cobertura de líneas del dominio", "",
                  "| Servicio | Cobertura | Líneas | Mínimo |", "| --- | ---: | ---: | ---: |"]
        for row in sorted(coverage, key=lambda row: row["service"]):
            percentage = row["covered"] * 100 / row["total"]
            mark = "✅" if percentage >= row["minimum"] else "❌"
            lines.append(f"| {row['service']} | {mark} {percentage:.2f} % | "
                         f"{row['covered']}/{row['total']} | {row['minimum']:.0f} % |")
    if load:
        def shown(value, pattern: str) -> str:
            return "n/d" if value is None else pattern.format(value)

        failed_rate = None if load["failed_rate"] is None else load["failed_rate"] * 100
        several = load["laboratories"]
        title = "### Carga (k6)" if several == 1 else f"### Carga (k6, {several} laboratorios: sumas y peores tiempos)"
        lines += ["", title, "", "| Medida | Valor |", "| --- | ---: |",
                  f"| Peticiones | {shown(load['requests'], '{:.0f}')} |",
                  f"| Peticiones fallidas | {shown(failed_rate, '{:.2f} %')} |",
                  f"| Duración p95 | {shown(load['p95'], '{:.0f} ms')} |",
                  f"| Duración p99 | {shown(load['p99'], '{:.0f} ms')} |",
                  f"| Iteraciones descartadas | {shown(load['dropped'], '{:.0f}')} |"]
    if module_b:
        lines += ["", "### Modulo B (sumas y peores percentiles por laboratorio)", "", "| Operacion | Muestras | req/s | p50 ms | p95 ms | p99 ms | 5xx % |", "| --- | ---: | ---: | ---: | ---: | ---: | ---: |"]
        for name, data in sorted(module_b.items()):
            def show(value):
                return "n/d" if value is None else f"{value:.1f}"
            lines.append(f"| {name} | {data['count']:.0f} | {show(data['rate'] if data['has_rate'] else None)} | {show(data['med'])} | {show(data['p95'])} | {show(data['p99'])} | {show(data['error'] * 100 if data['error'] is not None else None)} |")
    elif env.get("CARGA") == "failure":
        lines += ["", "La carga no dejó mediciones: el entorno no está listo o k6 no arrancó. "
                      "El motivo está en el resumen del trabajo 9."]
    if failures:
        lines += ["", "### Pruebas fallidas", ""]
        for failure in failures[:SHOWN_FAILURES]:
            message = f": {failure['message']}" if failure["message"] else ""
            lines.append(f"- {LABELS[failure['kind']]}, {failure['module']}: `{failure['test']}`{message}")
        if len(failures) > SHOWN_FAILURES:
            lines.append(f"- y {len(failures) - SHOWN_FAILURES} más, en los reportes del trabajo.")

    lines += ["", "### Trabajos", "", "| Trabajo | Resultado |", "| --- | --- |"]
    lines += [f"| {label} | {state(job, env)} |" for job, label in JOBS]
    lines += ["", f"Proyectos seleccionados: `{env.get('SELECCION') or 'no disponibles'}`. "
                  f"Imágenes a comprobar: `{env.get('IMAGENES') or 'no disponibles'}`."]
    if env.get("RAPIDO") == "true" and env.get("IMAGENES_EN_DEV") != "true" and env.get("IMAGENES") not in (None, "", "[]"):
        lines += ["", "Imágenes no comprobadas: se activa con la variable `CI_IMAGENES_EN_DEV`."]
    return "\n".join(lines) + "\n"


def main(argv: list[str], env: dict) -> int:
    command = argv[1] if len(argv) == 4 else ""
    if command == "collect" and argv[2] in TASKS:
        data = collect(argv[2], Path.cwd())
    elif command == "terraform":
        log = Path(argv[2])
        data = terraform(log.read_text(encoding="utf-8", errors="replace") if log.is_file() else "")
    elif command == "report":
        # The tables have marks and accents, whatever the encoding of the terminal.
        sys.stdout.reconfigure(encoding="utf-8")
        print(report(Path(argv[2]), Path(argv[3]), env), end="")
        return 0
    else:
        print(__doc__, file=sys.stderr)
        return 2
    Path(argv[3]).write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv, dict(os.environ)))
