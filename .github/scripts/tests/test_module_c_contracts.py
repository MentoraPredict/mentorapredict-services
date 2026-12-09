"""Unit tests for the Module C Avro contract and envelope validator."""

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from lint_module_c_contracts import (  # noqa: E402
    CONDITIONAL_ENVELOPE_ATTRIBUTES,
    REQUIRED_ENVELOPE_ATTRIBUTES,
    SERVICE_CODES,
    ContractError,
    assert_backward_compatible,
    validate_catalog,
    validate_envelope,
    validate_schemas,
    validate_service_matrix,
)

TOPIC = "mp.aul.aula.v1"
NAMESPACE = "ec.mentora.modulec.aul.v1"


def record(name="AulaCreada", fields=None, namespace=NAMESPACE):
    if fields is None:
        fields = [
            {"name": "aulaId", "type": {"type": "string", "logicalType": "uuid"}},
            {"name": "ocurridoEn", "type": {"type": "long", "logicalType": "timestamp-millis"}},
        ]
    return {
        "type": "record",
        "name": name,
        "namespace": namespace,
        "fields": fields,
    }


def entry(**overrides):
    value = {
        "topic": TOPIC,
        "producer": "aul",
        "aggregate": "aula",
        "partitionKey": "aulaId",
        "partitions": 12,
        "retentionDays": 7,
        "eventTypes": ["AulaCreada"],
        "schema": "libs/contracts/avro/module-c/aul/mp.aul.aula.v1.avsc",
        "schemaStatus": "registered",
        "compatibility": "BACKWARD_TRANSITIVE",
        "dataClassification": "identifiers",
        "sensitiveFields": [],
    }
    value.update(overrides)
    return value


def versions_for(schema, version=1):
    return {TOPIC: [(version, Path(f"{TOPIC}.avsc"), schema)]}


def envelope():
    return {
        "standard": "CloudEvents 1.0",
        "owner": "Module A",
        "contentType": "application/avro",
        "schemaSubjectSuffix": "-value",
        "transport": "Kafka headers and envelope",
        "payload": "data",
        "requiredAttributes": sorted(REQUIRED_ENVELOPE_ATTRIBUTES),
        "conditionalAttributes": sorted(CONDITIONAL_ENVELOPE_ATTRIBUTES),
    }


class EnvelopeTests(unittest.TestCase):
    def test_accepts_the_shared_cloud_events_envelope(self):
        validate_envelope(envelope())

    def test_rejects_missing_required_attribute(self):
        value = envelope()
        value["requiredAttributes"].remove("traceparent")
        with self.assertRaisesRegex(ContractError, "requiredAttributes"):
            validate_envelope(value)

    def test_rejects_extra_envelope_attribute(self):
        value = envelope()
        value["requiredAttributes"].append("tenantId")
        with self.assertRaisesRegex(ContractError, "requiredAttributes"):
            validate_envelope(value)

    def test_rejects_alternative_serialization(self):
        value = envelope()
        value["contentType"] = "application/json"
        with self.assertRaisesRegex(ContractError, "application/avro"):
            validate_envelope(value)


class PayloadTests(unittest.TestCase):
    def test_accepts_a_payload_with_partition_key_and_timestamp(self):
        schema = [record()]
        self.assertEqual(
            (1, 1),
            validate_schemas({TOPIC: entry()}, versions_for(schema)),
        )

    def test_rejects_a_payload_that_redeclares_the_envelope(self):
        fields = [
            {"name": "aulaId", "type": {"type": "string", "logicalType": "uuid"}},
            {"name": "tenantId", "type": {"type": "string", "logicalType": "uuid"}},
            {"name": "ocurridoEn", "type": {"type": "long", "logicalType": "timestamp-millis"}},
        ]
        with self.assertRaisesRegex(ContractError, "CloudEvents attribute"):
            validate_schemas({TOPIC: entry()}, versions_for([record(fields=fields)]))

    def test_rejects_a_payload_without_a_timestamp(self):
        fields = [{"name": "aulaId", "type": {"type": "string", "logicalType": "uuid"}}]
        with self.assertRaisesRegex(ContractError, "timestamp-millis"):
            validate_schemas({TOPIC: entry()}, versions_for([record(fields=fields)]))

    def test_rejects_a_payload_without_its_partition_key(self):
        fields = [
            {"name": "otroId", "type": {"type": "string", "logicalType": "uuid"}},
            {"name": "ocurridoEn", "type": {"type": "long", "logicalType": "timestamp-millis"}},
        ]
        with self.assertRaisesRegex(ContractError, "partition key"):
            validate_schemas({TOPIC: entry()}, versions_for([record(fields=fields)]))

    def test_rejects_records_that_do_not_match_the_event_types(self):
        with self.assertRaisesRegex(ContractError, "eventTypes"):
            validate_schemas(
                {TOPIC: entry(eventTypes=["OtroEvento"])},
                versions_for([record()]),
            )


class CompatibilityTests(unittest.TestCase):
    def test_accepts_a_new_optional_field(self):
        previous = [record()]
        current = [record()]
        current[0]["fields"].append(
            {"name": "detalle", "type": ["null", "string"], "default": None}
        )
        assert_backward_compatible(
            TOPIC, 1, previous, 2, current, Path("v1.avsc"), Path("v2.avsc")
        )

    def test_rejects_a_new_required_field(self):
        previous = [record()]
        current = [record()]
        current[0]["fields"].append({"name": "detalle", "type": "string"})
        with self.assertRaisesRegex(ContractError, "needs a default"):
            assert_backward_compatible(
                TOPIC, 1, previous, 2, current, Path("v1.avsc"), Path("v2.avsc")
            )

    def test_rejects_an_incompatible_type_change(self):
        previous = [record()]
        current = [record()]
        current[0]["fields"][0]["type"] = "int"
        with self.assertRaisesRegex(ContractError, "not readable as"):
            assert_backward_compatible(
                TOPIC, 1, previous, 2, current, Path("v1.avsc"), Path("v2.avsc")
            )

    def test_rejects_removing_an_enum_symbol_without_default(self):
        def enum_record(symbols):
            fields = [
                {"name": "aulaId", "type": {"type": "string", "logicalType": "uuid"}},
                {
                    "name": "estado",
                    "type": {
                        "type": "enum",
                        "name": "EstadoAula",
                        "symbols": symbols,
                    },
                },
                {"name": "ocurridoEn", "type": {"type": "long", "logicalType": "timestamp-millis"}},
            ]
            return record(fields=fields)

        with self.assertRaisesRegex(ContractError, "enum no longer accepts"):
            assert_backward_compatible(
                TOPIC,
                1,
                [enum_record(["ACTIVA", "CERRADA"])],
                2,
                [enum_record(["ACTIVA"])],
                Path("v1.avsc"),
                Path("v2.avsc"),
            )


class CatalogTests(unittest.TestCase):
    def catalog(self, topics):
        return {
            "version": 2,
            "sourceDocument": "DOC-ARQ-05 v1.4.0 section 3",
            "envelope": envelope(),
            "topics": topics,
        }

    def test_accepts_a_pending_topic_without_a_schema(self):
        pending = entry(schemaStatus="pending-owner-schema", schema=None)
        entries, registered = validate_catalog(self.catalog([pending]), {})
        self.assertEqual({TOPIC}, set(entries))
        self.assertEqual(set(), registered)

    def test_rejects_a_schema_for_a_pending_topic(self):
        pending = entry(schemaStatus="pending-owner-schema", schema=None)
        with self.assertRaisesRegex(ContractError, "placeholder schema"):
            validate_catalog(self.catalog([pending]), versions_for([record()]))

    def test_rejects_a_registered_topic_without_a_schema_pointer(self):
        registered = entry(schema=None)
        with self.assertRaisesRegex(ContractError, "schema must point"):
            validate_catalog(self.catalog([registered]), versions_for([record()]))


class AclTests(unittest.TestCase):
    def matrix(self):
        topics = {code: f"mp.{code}.{code}.v1" for code in SERVICE_CODES}
        entries = {
            topic: {"producer": code}
            for code, topic in topics.items()
        }
        services = {
            code: {"name": f"{code}-service", "produces": [topics[code]], "consumes": []}
            for code in SERVICE_CODES
        }
        return entries, services

    def test_accepts_a_least_privilege_acl(self):
        entries, services = self.matrix()
        services["anl"]["consumes"].append("mp.aul.aul.v1")
        matrix = {
            "services": services,
            "allowedExternalPrefixes": [],
            "restrictedReads": {},
            "lakeIngestion": {},
        }
        validate_service_matrix(matrix, entries)

    def test_rejects_a_consumer_outside_the_restricted_acl(self):
        entries, services = self.matrix()
        services["anl"]["consumes"].append("mp.aul.aul.v1")
        matrix = {
            "services": services,
            "allowedExternalPrefixes": [],
            "restrictedReads": {"mp.aul.aul.v1": ["rsk"]},
            "lakeIngestion": {},
        }
        with self.assertRaisesRegex(ContractError, "restricted read access"):
            validate_service_matrix(matrix, entries)

    def test_rejects_a_service_that_does_not_own_its_produced_topic(self):
        entries, services = self.matrix()
        services["cnt"]["produces"] = ["mp.aul.aul.v1"]
        matrix = {
            "services": services,
            "allowedExternalPrefixes": [],
            "restrictedReads": {},
            "lakeIngestion": {},
        }
        with self.assertRaisesRegex(ContractError, "cannot produce"):
            validate_service_matrix(matrix, entries)


if __name__ == "__main__":
    unittest.main()
