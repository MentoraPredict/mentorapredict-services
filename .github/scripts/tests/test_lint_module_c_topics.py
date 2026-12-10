"""Tests for the canonical Module C topic and service-access contracts."""

from __future__ import annotations

import copy
import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / ".github" / "scripts"))

import lint_module_c_topics  # noqa: E402


class ModuleCTopicContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        with lint_module_c_topics.CATALOG_PATH.open(encoding="utf-8") as stream:
            cls.topic_catalog = json.load(stream)
        with lint_module_c_topics.SERVICE_CATALOG_PATH.open(encoding="utf-8") as stream:
            cls.service_catalog = json.load(stream)

    def test_canonical_topic_catalogue_has_seventeen_topics(self) -> None:
        self.assertEqual(lint_module_c_topics.validate_catalog(self.topic_catalog), 17)

    def test_all_services_have_explicit_topic_access(self) -> None:
        self.assertEqual(
            lint_module_c_topics.validate_service_catalog(
                self.topic_catalog, self.service_catalog
            ),
            10,
        )

    def test_aul_and_att_permissions_match_the_contract(self) -> None:
        services = self.service_catalog["services"]
        self.assertEqual(
            services["aul"]["produces"],
            [
                "mp.aul.aula.v1",
                "mp.aul.unidad.v1",
                "mp.aul.anuncio.v1",
                "mp.aul.actividad.v1",
            ],
        )
        self.assertEqual(
            services["att"]["produces"],
            ["mp.att.asistencia.v1", "mp.att.justificacion.v1"],
        )

    def test_wildcard_permissions_are_rejected(self) -> None:
        service_catalog = copy.deepcopy(self.service_catalog)
        service_catalog["services"]["att"]["consumes"].append("mp.*")
        with self.assertRaisesRegex(ValueError, "explicit topic list"):
            lint_module_c_topics.validate_service_catalog(
                self.topic_catalog, service_catalog
            )

    def test_unowned_produced_topic_is_rejected(self) -> None:
        service_catalog = copy.deepcopy(self.service_catalog)
        service_catalog["services"]["att"]["produces"].append("mp.aul.aula.v1")
        with self.assertRaisesRegex(ValueError, "owner is"):
            lint_module_c_topics.validate_service_catalog(
                self.topic_catalog, service_catalog
            )

    def test_restricted_topic_is_not_granted_as_direct_access(self) -> None:
        service_catalog = copy.deepcopy(self.service_catalog)
        service_catalog["services"]["anl"]["consumes"].append("mp.aul.actividad.v1")
        with self.assertRaisesRegex(ValueError, "cannot directly consume restricted topic"):
            lint_module_c_topics.validate_service_catalog(
                self.topic_catalog, service_catalog
            )


if __name__ == "__main__":
    unittest.main()
