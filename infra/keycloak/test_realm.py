"""The deployed realm stays in step with the local one, without what only a developer machine has."""

import json
from pathlib import Path
import unittest

INFRA = Path(__file__).resolve().parent.parent


def load(path):
    return json.loads((INFRA / path).read_text(encoding="utf-8"))


LOCAL = load("local/keycloak/mentora-realm.json")
DEPLOYED = load("keycloak/realm/mentora-realm.json")


def client(realm, name):
    return next(entry for entry in realm["clients"] if entry["clientId"] == name)


class DeployedRealmTest(unittest.TestCase):
    def test_has_the_roles_of_an_institution_and_none_of_the_platform(self):
        # A role that does not exist cannot be granted with a stolen client secret.
        expected = [role for role in LOCAL["roles"]["realm"] if not role["name"].startswith("PLT_")]
        self.assertEqual(expected, DEPLOYED["roles"]["realm"])
        self.assertNotIn("PLT_", json.dumps(DEPLOYED))

    def test_has_only_the_client_of_identity_service_as_the_local_one(self):
        self.assertEqual(["identity-service"], [entry["clientId"] for entry in DEPLOYED["clients"]])
        own = dict(client(DEPLOYED, "identity-service"))
        expected = dict(client(LOCAL, "identity-service"))
        self.assertEqual("${MENTORA_IDENTITY_CLIENT_SECRET}", own.pop("secret"))
        self.assertEqual(["${MENTORA_IDENTITY_REDIRECT_URI}"], own.pop("redirectUris"))
        expected.pop("redirectUris")
        self.assertEqual(expected, own)

    def test_keeps_the_user_profile_and_the_permissions_of_the_service_account(self):
        self.assertEqual(LOCAL["components"], DEPLOYED["components"])
        self.assertEqual(LOCAL["clientScopeMappings"], DEPLOYED["clientScopeMappings"])
        self.assertEqual(LOCAL["users"][0], DEPLOYED["users"][0])

    def test_asks_the_administrator_only_for_a_new_password(self):
        _, administrator = DEPLOYED["users"]
        # The second factor comes back with MPC-84.
        self.assertEqual(["UPDATE_PASSWORD"], administrator["requiredActions"])
        self.assertEqual("${MENTORA_ADMINISTRATOR_PASSWORD}", administrator["credentials"][0]["value"])
        self.assertNotIn("realmRoles", administrator)
        self.assertNotIn("clientRoles", administrator)

    def test_names_no_developer_machine(self):
        text = json.dumps(DEPLOYED)
        self.assertNotIn("localhost", text)
        self.assertNotIn("127.0.0.1", text)


if __name__ == "__main__":
    unittest.main()
