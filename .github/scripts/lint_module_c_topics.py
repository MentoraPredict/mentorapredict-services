"""Validate the Module C Kafka topic catalogue against the general DOC-ARQ-05."""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]
CATALOG_PATH = ROOT / "libs" / "contracts" / "events" / "module-c-topics.json"
SERVICE_CATALOG_PATH = ROOT / "libs" / "contracts" / "events" / "module-c-service-topics.json"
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


def validate_service_catalog(
    topic_catalog: dict[str, Any], service_catalog: dict[str, Any]
) -> int:
    """Validate exact producer/consumer permissions against the owned topic set."""
    if not isinstance(service_catalog, dict):
        raise ValueError("service catalogue root must be a JSON object")

    services = service_catalog.get("services")
    if not isinstance(services, dict) or not services:
        raise ValueError("service catalogue must contain a non-empty services object")

    topic_owners = {
        entry["topic"]: entry["producer"] for entry in topic_catalog.get("topics", [])
    }
    allowed_prefixes = service_catalog.get("allowedExternalPrefixes", [])
    if not isinstance(allowed_prefixes, list) or not all(
        isinstance(prefix, str) and prefix.startswith("mp.") for prefix in allowed_prefixes
    ):
        raise ValueError("allowedExternalPrefixes must contain valid topic prefixes")

    published_by: dict[str, str] = {}
    for code, service in services.items():
        if not isinstance(code, str) or not re.fullmatch(r"[a-z]{3}", code):
            raise ValueError(f"invalid service code: {code!r}")
        if not isinstance(service, dict) or not isinstance(service.get("name"), str):
            raise ValueError(f"services.{code} must define a service name")

        for field in ("produces", "consumes"):
            topics = service.get(field)
            if not isinstance(topics, list) or not all(
                isinstance(topic, str) and topic and "*" not in topic for topic in topics
            ):
                raise ValueError(f"services.{code}.{field} must be an explicit topic list")
            if len(topics) != len(set(topics)):
                raise ValueError(f"services.{code}.{field} contains duplicate topics")

        for topic in service["produces"]:
            if topic not in topic_owners:
                raise ValueError(
                    f"services.{code} produces {topic!r}, which is not owned by Module C"
                )
            if topic_owners[topic] != code:
                raise ValueError(
                    f"services.{code} cannot produce {topic!r}; owner is {topic_owners[topic]!r}"
                )
            if topic in published_by:
                raise ValueError(f"{topic!r} has more than one producer")
            published_by[topic] = code

        for topic in service["consumes"]:
            if topic not in topic_owners and not any(
                topic.startswith(prefix) for prefix in allowed_prefixes
            ):
                raise ValueError(
                    f"services.{code} consumes {topic!r}, outside the owned and allowed external catalogues"
                )

    restricted_reads = service_catalog.get("restrictedReads", {})
    lake_ingestion = service_catalog.get("lakeIngestion", {})
    if not isinstance(restricted_reads, dict) or not isinstance(lake_ingestion, dict):
        raise ValueError("restrictedReads and lakeIngestion must be JSON objects")

    for topic, readers in restricted_reads.items():
        if topic not in topic_owners:
            raise ValueError(f"restrictedReads references unknown topic {topic!r}")
        if not isinstance(readers, list) or not readers:
            raise ValueError(f"restrictedReads.{topic} must list at least one direct reader")
        for reader in readers:
            if reader not in services or topic not in services[reader]["consumes"]:
                raise ValueError(
                    f"restricted reader {reader!r} must be a declared consumer of {topic!r}"
                )
        for code, service in services.items():
            if (
                topic in service["consumes"]
                and code not in readers
                and topic not in lake_ingestion.get(code, [])
            ):
                raise ValueError(
                    f"services.{code} cannot directly consume restricted topic {topic!r}"
                )

    for code, topics in lake_ingestion.items():
        if code not in services or not isinstance(topics, list):
            raise ValueError(f"lakeIngestion.{code} must reference a known service and topic list")
        for topic in topics:
            if topic not in services[code]["consumes"] or topic not in restricted_reads:
                raise ValueError(
                    f"lakeIngestion.{code} may only include topics declared as restricted consumes"
                )

    missing_producers = set(topic_owners).difference(published_by)
    if missing_producers:
        raise ValueError(
            "topics without an explicit service producer: "
            + ", ".join(sorted(missing_producers))
        )

    return len(services)


def main() -> int:
    try:
        with CATALOG_PATH.open(encoding="utf-8") as catalog_file:
            catalog = json.load(catalog_file)
        with SERVICE_CATALOG_PATH.open(encoding="utf-8") as service_catalog_file:
            service_catalog = json.load(service_catalog_file)
        count = validate_catalog(catalog)
        service_count = validate_service_catalog(catalog, service_catalog)
    except (OSError, json.JSONDecodeError, ValueError) as error:
        print(f"Module C topic validation failed: {error}", file=sys.stderr)
        return 1

    print(
        f"Validated {count} Module C topics and explicit access for "
        f"{service_count} services."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
