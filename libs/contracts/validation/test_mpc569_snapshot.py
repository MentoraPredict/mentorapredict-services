"""Contract checks for the PEO–Identity snapshot; no broker or services are started.

Requires jsonschema. These checks do not prove consumer or producer interoperability.
"""
from copy import deepcopy
import json
from pathlib import Path
import re
import unittest

from jsonschema import Draft202012Validator, FormatChecker

ROOT = Path(__file__).resolve().parents[3]


class PersonSnapshotContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        path = ROOT / "libs/contracts/identity/person-registration-snapshot-v1.schema.json"
        cls.schema = json.loads(path.read_text(encoding="utf-8"))
        Draft202012Validator.check_schema(cls.schema)
        cls.validator = Draft202012Validator(cls.schema, format_checker=FormatChecker())
        cls.example = cls.schema["examples"][0]

    def test_existing_snapshot_and_compatible_additive_fields(self):
        self.validator.validate(self.example)
        event = deepcopy(self.example)
        event["data"]["registered"] = False
        event["data"]["revision"] = 9223372036854775807
        event["data"]["optionalFutureField"] = "ignored by current IDN reader"
        self.validator.validate(event)

    def test_invalid_snapshots(self):
        for field, value in (("revision", 0), ("revision", -1),
                             ("revision", 9223372036854775808),
                             ("registered", "true"), ("personId", "INVALID")):
            event = deepcopy(self.example)
            event["data"][field] = value
            with self.subTest(field=field, value=value):
                self.assertFalse(self.validator.is_valid(event))
        for field in ("specversion", "id", "type", "source", "tenantid", "time", "data"):
            event = deepcopy(self.example)
            del event[field]
            with self.subTest(missing=field):
                self.assertFalse(self.validator.is_valid(event))
        event = deepcopy(self.example)
        event["type"] = "EVT-PEO-PersonaRegistrada"
        self.assertFalse(self.validator.is_valid(event))

    def test_avro_payload_matches_existing_record(self):
        text = (ROOT / "libs/contracts/avro/mp.b.persona.v1.avdl").read_text(encoding="utf-8")
        match = re.search(r"record\s+PersonaRegistroActualizado\s*\{([^}]*)\}", text)
        self.assertIsNotNone(match)
        fields = re.findall(r"\b(string|long|boolean)\s+(\w+)\s*;", match.group(1))
        self.assertEqual(fields, [("string", "personId"), ("long", "revision"),
                                  ("boolean", "registered")])
        self.assertEqual(set(self.schema["properties"]["data"]["required"]),
                         {name for _, name in fields})

    def test_aca_historical_records_remain_separate_from_classroom_contracts(self):
        historical = (ROOT / "docs/contracts/mpc-569-aca-estructura-historica.md").read_text(encoding="utf-8")
        for filename, record in (("mp.aca.periodo.v1.avdl", "PeriodoAbierto"),
                                 ("mp.aca.paralelo.v1.avdl", "ParaleloCreado")):
            existing = (ROOT / "libs/contracts/avro" / filename).read_text(encoding="utf-8")
            def fields(text):
                body = re.search(r"record\s+" + record + r"\s*\{(.*?)\n  \}",
                                 text, re.DOTALL).group(1)
                return set(re.findall(r"(?:string|int|long)\s+(\w+)\s*;", body))
            with self.subTest(record=record):
                self.assertNotEqual(fields(historical), fields(existing))
                self.assertIn("anioId", fields(existing))



if __name__ == "__main__":
    unittest.main()
