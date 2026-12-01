"""Validate Module C Avro contracts with the Apache Avro parser."""

from __future__ import annotations

import json
import sys
from pathlib import Path

import avro.errors
import avro.schema

ROOT = Path(__file__).resolve().parent
EXPECTED = {
    "mp.aul.aula.v1": "aulaId",
    "mp.aul.unidad.v1": "aulaId",
    "mp.aul.anuncio.v1": "aulaId",
    "mp.aul.actividad.v1": "aulaId",
    "mp.att.asistencia.v1": "sesionId",
    "mp.att.justificacion.v1": "justificacionId",
    "mp.cnt.contenido.v1": "contenidoId",
    "mp.asg.tarea.v1": "aulaId",
    "mp.asg.entrega.v1": "entregaId",
    "mp.cue.cuestionario.v1": "cuestionarioId",
    "mp.cue.intento.v1": "intentoId",
    "mp.grd.nota.v1": "estudianteId",
    "mp.grd.periodo.v1": "aulaId",
    "mp.atc.cumplimiento.v1": "estudianteId",
    "mp.anl.tablero.v1": "tableroId",
    "mp.rpt.reporte.v1": "reporteId",
    "mp.rsk.riesgo.v1": "casoId",
}


def fail(message: str) -> None:
    print(f"ERROR: {message}", file=sys.stderr)
    raise SystemExit(1)


def main() -> None:
    found: dict[str, Path] = {}
    full_names: set[str] = set()
    record_count = 0

    for schema_path in ROOT.glob("*/*.avsc"):
        topic = schema_path.stem
        if topic in found:
            fail(f"Duplicate topic schema: {topic}")

        try:
            raw_schema = schema_path.read_text(encoding="utf-8")
            schema = json.loads(raw_schema)
            avro.schema.parse(raw_schema)
        except (OSError, json.JSONDecodeError, avro.errors.AvroException) as error:
            fail(f"Cannot parse {schema_path} as JSON and Avro: {error}")

        if not isinstance(schema, list) or not schema:
            fail(f"{schema_path} must contain a non-empty top-level Avro union")

        for branch in schema:
            if branch.get("type") != "record":
                fail(f"{schema_path} contains a non-record union branch")

            namespace = branch.get("namespace")
            name = branch.get("name")
            if not namespace or not name:
                fail(f"{schema_path} contains an unnamed Avro record")

            full_name = f"{namespace}.{name}"
            if full_name in full_names:
                fail(f"Duplicate Avro record name: {full_name}")
            full_names.add(full_name)

            fields = {item.get("name"): item for item in branch.get("fields", [])}
            if "tenantId" not in fields:
                fail(f"{full_name} is missing tenantId")

            has_timestamp = any(
                isinstance(item.get("type"), dict)
                and item["type"].get("logicalType") == "timestamp-millis"
                for item in fields.values()
            )
            if not has_timestamp:
                fail(f"{full_name} is missing a UTC timestamp-millis field")

            record_count += 1

        found[topic] = schema_path

    if set(found) != set(EXPECTED):
        missing = sorted(set(EXPECTED) - set(found))
        unexpected = sorted(set(found) - set(EXPECTED))
        fail(f"Topic catalogue mismatch. Missing: {missing}; unexpected: {unexpected}")

    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    for topic, partition_key in EXPECTED.items():
        if f"`{topic}`" not in readme:
            fail(f"README does not document {topic}")
        if partition_key == "tenantId":
            fail(f"{topic} must not use tenantId as its partition key")

    activity = json.loads(
        (ROOT / "aul" / "mp.aul.actividad.v1.avsc").read_text(encoding="utf-8")
    )
    forbidden = {"ip", "ipaddress", "device", "deviceid", "text", "body", "message"}
    for branch in activity:
        names = {item.get("name", "").lower() for item in branch.get("fields", [])}
        if names & forbidden:
            fail(f"Activity schema contains forbidden fields: {sorted(names & forbidden)}")

    print(
        f"Validated {len(found)} Module C topic files "
        f"and {record_count} event records."
    )


if __name__ == "__main__":
    main()
