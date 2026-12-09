"""Unit tests for the Module C topic catalogue validator."""

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from lint_module_c_topics import (  # noqa: E402
    EXPECTED_TOPICS,
    parse_topic_name,
    validate_catalog,
)


class TopicNameTests(unittest.TestCase):
    def test_accepts_canonical_topic_name(self):
        match = parse_topic_name("mp.aul.aula.v1")
        self.assertEqual("aul", match.group("producer"))
        self.assertEqual("aula", match.group("aggregate"))
        self.assertEqual("1", match.group("version"))

    def test_rejects_uppercase_service_code(self):
        with self.assertRaises(ValueError):
            parse_topic_name("mp.AUL.aula.v1")

    def test_rejects_missing_version(self):
        with self.assertRaises(ValueError):
            parse_topic_name("mp.aul.aula")

    def test_rejects_zero_version(self):
        with self.assertRaises(ValueError):
            parse_topic_name("mp.aul.aula.v0")

    def test_rejects_unknown_producer(self):
        with self.assertRaises(ValueError):
            parse_topic_name("mp.xyz.aula.v1")

    def test_rejects_extra_segments(self):
        with self.assertRaises(ValueError):
            parse_topic_name("mp.aul.aula.v1.extra")


class TopicCatalogueTests(unittest.TestCase):
    def valid_catalog(self):
        topics = []
        for topic in sorted(EXPECTED_TOPICS):
            match = parse_topic_name(topic)
            topics.append(
                {
                    "topic": topic,
                    "producer": match.group("producer"),
                    "aggregate": match.group("aggregate"),
                    "partitionKey": f"{match.group('aggregate')}Id",
                    "partitions": 6,
                    "retentionDays": 7,
                }
            )
        return {
            "sourceDocument": "DOC-ARQ-05 v1.4.0 section 3",
            "topics": topics,
        }

    def test_accepts_all_seventeen_documented_topics(self):
        self.assertEqual(17, validate_catalog(self.valid_catalog()))

    def test_rejects_source_document_without_general_reference(self):
        catalog = self.valid_catalog()
        catalog["sourceDocument"] = "DOC-C-ARQ-05 section 3"
        with self.assertRaisesRegex(ValueError, "DOC-ARQ-05"):
            validate_catalog(catalog)

    def test_rejects_tenant_id_as_partition_key(self):
        catalog = self.valid_catalog()
        catalog["topics"][0]["partitionKey"] = "tenantId"
        with self.assertRaisesRegex(ValueError, "cannot be tenantId"):
            validate_catalog(catalog)

    def test_rejects_duplicate_topic_names(self):
        catalog = self.valid_catalog()
        catalog["topics"].append(catalog["topics"][0].copy())
        with self.assertRaisesRegex(ValueError, "duplicate topic"):
            validate_catalog(catalog)

    def test_rejects_owner_mismatch(self):
        catalog = self.valid_catalog()
        catalog["topics"][0]["producer"] = "cnt"
        with self.assertRaisesRegex(ValueError, "does not match"):
            validate_catalog(catalog)

    def test_rejects_non_positive_partition_count(self):
        catalog = self.valid_catalog()
        catalog["topics"][0]["partitions"] = 0
        with self.assertRaisesRegex(ValueError, "positive integer"):
            validate_catalog(catalog)

    def test_rejects_malformed_topic_in_catalogue(self):
        catalog = self.valid_catalog()
        catalog["topics"][0]["topic"] = "mp.AUL.aula.v1"
        with self.assertRaisesRegex(ValueError, "invalid topic name"):
            validate_catalog(catalog)

    def test_rejects_missing_documented_topic(self):
        catalog = self.valid_catalog()
        catalog["topics"].pop()
        with self.assertRaisesRegex(
            ValueError, "does not match the 17 documented topics"
        ):
            validate_catalog(catalog)


if __name__ == "__main__":
    unittest.main()
