"""Check real PEO-generated JSON data using the repository's Avro tooling.

Compatibility changes in this test are synthetic; they are not historical versions.
"""

import importlib.util
import json
import subprocess
import sys
import tempfile
from pathlib import Path

from fastavro.validation import validate


def main():
    avro_tools, fixture = sys.argv[1:]
    spec = importlib.util.spec_from_file_location(
        "module_b_check", "libs/contracts/validation/module-b-check.py"
    )
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    with tempfile.TemporaryDirectory(prefix="peo-avro-") as directory:
        protocol = Path(directory) / "people.avpr"
        subprocess.run(
            ["java", "-jar", avro_tools, "idl", "libs/contracts/avro/mp.b.persona.v1.avdl", str(protocol)],
            check=True,
        )
        records = module.records(protocol)
        cases = json.loads(Path(fixture).read_text(encoding="utf-8"))
        accepted = []
        for case in cases:
            name = case["tipo"].removeprefix("EVT-PEO-")
            schema = records[name]
            data = case["data"]
            fields = {field["name"] for field in schema["fields"]}
            # Avro ignores extra writer fields. PEO deliberately disallows them for privacy.
            matches = set(data) == fields and validate(data, schema, raise_errors=False, strict=True)
            assert case["javaAcepta"] == matches, (name, data, case["javaAcepta"], matches)
            if matches:
                assert module.transfer(schema, schema, data) == data
                accepted.append((schema, data))
        assert len(cases) == 40 and len(accepted) == 6
        print("PASS six real PEO payloads and 34 mutations agree with IDL and Java validation")
        for schema, data in accepted:
            new_reader = {
                **schema,
                "fields": schema["fields"] + [{"name": "syntheticOptional", "type": ["null", "string"], "default": None}],
            }
            assert module.transfer(schema, new_reader, data)["syntheticOptional"] is None
            assert module.transfer(new_reader, schema, {**data, "syntheticOptional": None}) == data
            required = {**schema, "fields": schema["fields"] + [{"name": "syntheticRequired", "type": "long"}]}
            module.incompatible(schema, required, data)
            changed = {**schema, "fields": [{**schema["fields"][0], "type": "long"}] + schema["fields"][1:]}
            module.incompatible(schema, changed, data)
        print("PASS synthetic backward/forward optional-field and incompatible-change cases; no historical version used")


if __name__ == "__main__":
    main()
