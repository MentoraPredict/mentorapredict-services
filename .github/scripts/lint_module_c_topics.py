"""Validate the Module C Kafka topic catalogue against the general DOC-ARQ-05."""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]
CATALOG_PATH = ROOT / "libs" / "contracts" / "events" / "module-c-topics.json"
TOPIC_PATTERN = re.compile(
    r"^mp\.(?P<producer>aul|cnt|asg|cue|grd|att|atc|anl|rpt|rsk)"
    r"\.(?P<aggregate>[a-z][a-z0-9]*)\.v(?P<version>[1-9][0-9]*)$"
)
EXPECTED_TOPICS = {
    "mp.aul.aula.v1",
    "mp.aul.unidad.v1",
    "mp.aul.anuncio.v1",
    "mp.aul.actividad.v1",
    "mp.cnt.contenido.v1",
    "mp.asg.tarea.v1",
    "mp.asg.entrega.v1",
    "mp.cue.cuestionario.v1",
    "mp.cue.intento.v1",
    "mp.grd.nota.v1",
    "mp.grd.periodo.v1",
    "mp.att.asistencia.v1",
    "mp.att.justificacion.v1",
    "mp.atc.cumplimiento.v1",
    "mp.anl.tablero.v1",
    "mp.rpt.reporte.v1",
    "mp.rsk.riesgo.v1",
}


def parse_topic_name(topic: str) -> re.Match[str]:
    """Return parsed topic components or reject a non-canonical name."""
    if not isinstance(topic, str):
        raise ValueError("topic must be a string")

    match = TOPIC_PATTERN.fullmatch(topic)
    if match is None:
        raise ValueError(
            f"invalid topic name {topic!r}; expected mp.<svc>.<aggregate>.v<N>"
        )
    return match


def validate_catalog(catalog: dict[str, Any]) -> int:
    """Validate the expected topic set, names, ownership and partition metadata."""
    if not isinstance(catalog, dict):
        raise ValueError("catalogue root must be a JSON object")

    source_document = catalog.get("sourceDocument")
    if not isinstance(source_document, str) or "DOC-ARQ-05" not in source_document:
        raise ValueError(
            "catalogue sourceDocument must reference the general DOC-ARQ-05"
        )

    topics = catalog.get("topics")
    if not isinstance(topics, list) or not topics:
        raise ValueError("catalogue must contain a non-empty topics array")

    seen: set[str] = set()
    for index, entry in enumerate(topics):
        location = f"topics[{index}]"
        if not isinstance(entry, dict):
            raise ValueError(f"{location} must be an object")

        required = {
            "topic",
            "producer",
            "aggregate",
            "partitionKey",
            "partitions",
            "retentionDays",
        }
        missing = required.difference(entry)
        if missing:
            raise ValueError(f"{location} is missing: {', '.join(sorted(missing))}")

        match = parse_topic_name(entry["topic"])
        if entry["topic"] in seen:
            raise ValueError(f"duplicate topic name: {entry['topic']}")
        seen.add(entry["topic"])

        if entry["producer"] != match.group("producer"):
            raise ValueError(
                f"{location}.producer does not match topic producer "
                f"{match.group('producer')!r}"
            )
        if entry["aggregate"] != match.group("aggregate"):
            raise ValueError(f"{location}.aggregate does not match topic aggregate")

        partition_key = entry["partitionKey"]
        if not isinstance(partition_key, str) or not partition_key.strip():
            raise ValueError(f"{location}.partitionKey must be a non-empty string")
        if partition_key.casefold() == "tenantid":
            raise ValueError(
                f"{location}.partitionKey cannot be tenantId; "
                "partition by the aggregate identifier"
            )

        for field in ("partitions", "retentionDays"):
            value = entry[field]
            if isinstance(value, bool) or not isinstance(value, int) or value <= 0:
                raise ValueError(f"{location}.{field} must be a positive integer")

    missing_topics = EXPECTED_TOPICS.difference(seen)
    unexpected_topics = seen.difference(EXPECTED_TOPICS)
    if missing_topics or unexpected_topics:
        details = []
        if missing_topics:
            details.append(f"missing: {', '.join(sorted(missing_topics))}")
        if unexpected_topics:
            details.append(f"unexpected: {', '.join(sorted(unexpected_topics))}")
        message = "; ".join(details)
        raise ValueError(f"catalogue does not match the 17 documented topics ({message})")

    return len(topics)


def main() -> int:
    try:
        with CATALOG_PATH.open(encoding="utf-8") as catalog_file:
            catalog = json.load(catalog_file)
        count = validate_catalog(catalog)
    except (OSError, json.JSONDecodeError, ValueError) as error:
        print(f"Module C topic validation failed: {error}", file=sys.stderr)
        return 1

    print(f"Validated {count} Module C Kafka topic definitions.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
