"""MPC-570: local contract checks; no broker or running services required.

Requires PyYAML, openapi-spec-validator and fastavro in the Python environment.
Pass paths to avpr files generated with Avro Tools from the three IDLs.
"""
import argparse
import io
import json
import subprocess
import tempfile
from pathlib import Path

import yaml
from fastavro import parse_schema, schemaless_reader, schemaless_writer
from fastavro.read import SchemaResolutionError
from openapi_spec_validator import validate_spec


def records(path):
    protocol = json.loads(Path(path).read_text(encoding="utf-8"))
    return {item["name"]: item for item in protocol["types"] if item["type"] == "record"}


def transfer(writer, reader, data):
    buf = io.BytesIO()
    schemaless_writer(buf, writer, data)
    buf.seek(0)
    return schemaless_reader(buf, writer, reader)


def incompatible(writer, reader, data):
    try:
        transfer(writer, reader, data)
    except (SchemaResolutionError, ValueError, TypeError, EOFError):
        return
    raise AssertionError("incompatible schemas unexpectedly accepted")


def check_active_names(avro_tools):
    """Compile every active IDL and reject differing definitions of a full name."""
    schemas = {}
    def visit(node, namespace, source):
        if isinstance(node, list):
            for item in node:
                visit(item, namespace, source)
        elif isinstance(node, dict):
            kind = node.get("type")
            if kind in ("record", "enum", "fixed"):
                name = node["name"]
                ns = node.get("namespace", namespace)
                full = name if "." in name else f"{ns}.{name}" if ns else name
                definition = {k: v for k, v in node.items() if k != "doc"}
                if full in schemas and schemas[full][0] != definition:
                    raise AssertionError(f"Conflicting Avro name {full}: {schemas[full][1]} and {source}")
                schemas[full] = (definition, source)
                namespace = full.rpartition(".")[0]
            for key, value in node.items():
                if key not in ("doc", "default"):
                    visit(value, namespace, source)
    with tempfile.TemporaryDirectory() as tmp:
        for path in sorted(Path("libs/contracts/avro").rglob("*.avdl")):
            output = Path(tmp) / (path.name + ".json")
            subprocess.run(["java", "-jar", avro_tools, "idl", str(path), str(output)], check=True)
            protocol = json.loads(output.read_text(encoding="utf-8"))
            visit(protocol["types"], protocol.get("namespace", ""), str(path))
        for path in sorted(Path("libs/contracts/avro").rglob("*.avsc")):
            schema = json.loads(path.read_text(encoding="utf-8"))
            parse_schema(schema)
            visit(schema, "", str(path))
    print(f"PASS active Avro IDLs compiled and AVSC validated; {len(schemas)} named schemas checked for collisions")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("peo")
    parser.add_argument("aca")
    parser.add_argument("idn")
    parser.add_argument("--avro-tools", required=True, help="Path to Avro Tools jar")
    args = parser.parse_args()
    check_active_names(args.avro_tools)
    spec = yaml.safe_load(Path("libs/contracts/openapi/people-service.yaml").read_text(encoding="utf-8"))
    validate_spec(spec)
    operations = [(path, operation["operationId"]) for path, methods in spec["paths"].items()
                  for method, operation in methods.items()
                  if method in {"get", "post", "put", "patch", "delete"}]
    identifiers = [identifier for _, identifier in operations]
    assert len(identifiers) == len(set(identifiers)) == 30
    assert sum(path.startswith("/v1/personas") for path, _ in operations) == 9
    assert sum(path.startswith("/v1/academico/") for path, _ in operations) == 21
    print("PASS OpenAPI validation and 30 unique PEO/ACA operation IDs")

    peo, aca, idn = records(args.peo), records(args.aca), records(args.idn)
    sample = {"personaId": "00000000-0000-4000-8000-000000000001", "estado": "ACTIVA"}
    p = peo["PersonaRegistrada"]
    assert transfer(p, p, sample) == sample
    period = {"periodoId": "00000000-0000-4000-8000-000000000002", "anioId": "00000000-0000-4000-8000-000000000003", "anioLectivo": 2026, "tipo": "REGULAR", "iniciaEn": None, "terminaEn": None}
    assert transfer(aca["PeriodoAbierto"], aca["PeriodoAbierto"], period) == period
    print("PASS PEO and active ACA period synthetic Avro round trips")

    # A new reader field with a default supports reading old writer data.
    new_reader = {**p, "fields": p["fields"] + [{"name": "optionalNote", "type": ["null", "string"], "default": None}]}
    assert transfer(p, new_reader, sample)["optionalNote"] is None
    print("PASS additive reader field with default")
    incompatible(p, idn["PersonaRegistroActualizado"], sample)
    changed = {**p, "fields": [{"name": "personaId", "type": "long"}, p["fields"][1]]}
    incompatible(p, changed, sample)
    required = {**p, "fields": p["fields"] + [{"name": "revision", "type": "long"}]}
    incompatible(p, required, sample)
    print("PASS negative checks: IDN record, incompatible type, missing required field")


if __name__ == "__main__":
    main()
