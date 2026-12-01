"""MPC-570: local contract checks; no broker or running services required.

Requires PyYAML, openapi-spec-validator and fastavro in the Python environment.
Pass paths to avpr files generated with Avro Tools from the three IDLs.
"""
import argparse
import io
import json
from pathlib import Path

import yaml
from fastavro import schemaless_reader, schemaless_writer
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


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("peo")
    parser.add_argument("aca")
    parser.add_argument("idn")
    args = parser.parse_args()
    spec = yaml.safe_load(Path("libs/contracts/openapi/people-service.yaml").read_text(encoding="utf-8"))
    validate_spec(spec)
    operations = [operation["operationId"] for path in spec["paths"].values()
                  for method, operation in path.items()
                  if method in {"get", "post", "put", "patch", "delete"}]
    assert len(operations) == len(set(operations)) == 9
    print("PASS OpenAPI validation and nine unique operation IDs")

    peo, aca, idn = records(args.peo), records(args.aca), records(args.idn)
    sample = {"personaId": "00000000-0000-4000-8000-000000000001", "estado": "ACTIVA"}
    p = peo["PersonaRegistrada"]
    assert transfer(p, p, sample) == sample
    period = {"periodoId": "00000000-0000-4000-8000-000000000002", "fechaInicio": "2026-01-01", "fechaFin": "2026-12-31"}
    assert transfer(aca["PeriodoAbierto"], aca["PeriodoAbierto"], period) == period
    print("PASS PEO and ACA synthetic Avro round trips")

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
