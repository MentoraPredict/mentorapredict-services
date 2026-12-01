"""Unit tests for the Module C topic catalogue validator."""

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from lint_module_c_topics import parse_topic_name, validate_catalog  # noqa: E402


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
    def valid_entry(self):
        return {
            "topic": "mp.aul.aula.v1",
            "producer": "aul",
            "aggregate": "aula",
            "partitionKey": "aulaId",
            "partitions": 12,
            "retentionDays": 7,
        }

    def test_accepts_valid_catalogue(self):
        self.assertEqual(1, validate_catalog({"topics": [self.valid_entry()]}))

    def test_rejects_tenant_id_as_partition_key(self):
        entry = self.valid_entry()
        entry["partitionKey"] = "tenantId"
        with self.assertRaisesRegex(ValueError, "cannot be tenantId"):
            validate_catalog({"topics": [entry]})

    def test_rejects_duplicate_topic_names(self):
        entry = self.valid_entry()
        with self.assertRaisesRegex(ValueError, "duplicate topic"):
            validate_catalog({"topics": [entry, entry.copy()]})

    def test_rejects_owner_mismatch(self):
        entry = self.valid_entry()
        entry["producer"] = "cnt"
        with self.assertRaisesRegex(ValueError, "does not match"):
            validate_catalog({"topics": [entry]})

    def test_rejects_non_positive_partition_count(self):
        entry = self.valid_entry()
        entry["partitions"] = 0
        with self.assertRaisesRegex(ValueError, "positive integer"):
            validate_catalog({"topics": [entry]})


if __name__ == "__main__":
    unittest.main()
