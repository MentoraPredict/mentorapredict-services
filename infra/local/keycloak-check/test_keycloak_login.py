"""Signs in to the local Keycloak and checks the issued tokens against the token contract.

Needs Keycloak running with the "mentora" realm (see "Keycloak" in README.md). From the repository
root:

    python -m unittest discover -s infra/local/keycloak-check -v

The test creates its own fictitious users with random passwords and deletes them at the end. It
signs in as a browser would, with the real "mentora-web" client and PKCE. It reads the local
administrator from the environment or from .env, never prints passwords or tokens, and refuses to
run against anything that is not this machine. Standard library only.
"""

import base64
import hashlib
import hmac
import json
import os
import secrets
import time
import unittest
import uuid
from html.parser import HTMLParser
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener

ROOT = Path(__file__).resolve().parents[3]
REALM = "mentora"
WEB_CLIENT = "mentora-web"
WEB_REDIRECT = "http://localhost:5173/callback"
MOBILE_CLIENT = "mentora-mobile"
# The installed application, and Expo Go on this machine.
MOBILE_REDIRECTS = ("mentorapredict://sign-in", "exp://127.0.0.1:8082/--/sign-in")
TOKEN_SCHEMA = ROOT / "libs" / "contracts" / "identity" / "access-token-v1.schema.json"
# DER prefix of a SHA-256 DigestInfo (RFC 8017, section 9.2).
SHA256_PREFIX = bytes.fromhex("3031300d060960864801650304020105000420")
PERSONAL_OR_NESTED_CLAIMS = {
    "email",
    "email_verified",
    "name",
    "given_name",
    "family_name",
    "preferred_username",
    "realm_access",
    "resource_access",
}


def read_settings():
    settings = {}
    env_file = ROOT / ".env"
    if env_file.is_file():
        for line in env_file.read_text(encoding="utf-8-sig").splitlines():
            name, separator, value = line.partition("=")
            if separator and not name.lstrip().startswith("#"):
                settings[name.strip()] = value.strip()
    settings.update({k: v for k, v in os.environ.items() if k.startswith("KEYCLOAK_")})
    return settings


SETTINGS = read_settings()
BASE_URL = f"http://localhost:{SETTINGS.get('KEYCLOAK_PORT') or '8180'}"
ISSUER = f"{BASE_URL}/realms/{REALM}"


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


class Response:
    def __init__(self, status, headers, body):
        self.status = status
        self.headers = headers
        self.body = body

    def json(self):
        return json.loads(self.body)


class Browser:
    """Minimal HTTP client that keeps cookies and does not follow redirects.

    Keycloak marks its cookies as Secure. A browser still sends them to localhost over HTTP, but
    http.cookiejar does not, so they are kept here.
    """

    def __init__(self):
        self.opener = build_opener(ProxyHandler({}), NoRedirect())
        self.cookies = {}

    def request(self, url, method="GET", form=None, body=None, bearer=None):
        target = urlsplit(url)
        if target.hostname not in ("localhost", "127.0.0.1"):
            raise AssertionError("This test only talks to Keycloak on this machine")
        # Compose publishes Keycloak on IPv4 only. On Windows, "localhost" tries IPv6 first and
        # waits about two seconds on every request, so connect to 127.0.0.1 and keep the host name.
        headers = {"Accept": "application/json, text/html", "Host": target.netloc}
        url = target._replace(netloc=f"127.0.0.1:{target.port or 80}").geturl()
        data = None
        if form is not None:
            data = urlencode(form).encode()
            headers["Content-Type"] = "application/x-www-form-urlencoded"
        if body is not None:
            data = json.dumps(body).encode()
            headers["Content-Type"] = "application/json"
        if bearer:
            headers["Authorization"] = f"Bearer {bearer}"
        if self.cookies:
            headers["Cookie"] = "; ".join(f"{k}={v}" for k, v in self.cookies.items())
        request = Request(url, data=data, headers=headers, method=method)
        try:
            raw = self.opener.open(request, timeout=30)
        except HTTPError as error:
            raw = error
        with raw:
            for cookie in raw.headers.get_all("Set-Cookie") or []:
                name, _, value = cookie.split(";", 1)[0].partition("=")
                if value:
                    self.cookies[name] = value
                else:
                    self.cookies.pop(name, None)
            return Response(raw.code, raw.headers, raw.read().decode("utf-8", "replace"))


class LoginForm(HTMLParser):
    def __init__(self):
        super().__init__()
        self.action = None

    def handle_starttag(self, tag, attrs):
        attributes = dict(attrs)
        if tag == "form" and attributes.get("id") == "kc-form-login":
            self.action = attributes.get("action")


def b64url_decode(value):
    return base64.urlsafe_b64decode(value + "=" * (-len(value) % 4))


def b64url_encode(value):
    return base64.urlsafe_b64encode(value).rstrip(b"=").decode()


def decode_segment(token, index):
    return json.loads(b64url_decode(token.split(".")[index]))


def has_valid_rs256_signature(token, jwks):
    """RSASSA-PKCS1-v1_5 with SHA-256 against the public key named by the token header."""
    header = decode_segment(token, 0)
    if header.get("alg") != "RS256":
        return False
    key = next((k for k in jwks["keys"] if k["kid"] == header.get("kid")), None)
    if key is None or key["kty"] != "RSA" or key.get("use") != "sig":
        return False
    modulus = int.from_bytes(b64url_decode(key["n"]), "big")
    exponent = int.from_bytes(b64url_decode(key["e"]), "big")
    signing_input, _, signature = token.rpartition(".")
    length = (modulus.bit_length() + 7) // 8
    signature_bytes = b64url_decode(signature)
    if len(signature_bytes) != length:
        return False
    number = int.from_bytes(signature_bytes, "big")
    if number >= modulus:
        return False
    digest = SHA256_PREFIX + hashlib.sha256(signing_input.encode()).digest()
    expected = b"\x00\x01" + b"\xff" * (length - len(digest) - 3) + b"\x00" + digest
    return hmac.compare_digest(pow(number, exponent, modulus).to_bytes(length, "big"), expected)


class SignIn:
    """One authorization code flow with PKCE, step by step."""

    def __init__(self, client_id=WEB_CLIENT, redirect_uri=WEB_REDIRECT):
        self.browser = Browser()
        self.client_id = client_id
        self.redirect_uri = redirect_uri
        self.verifier = b64url_encode(secrets.token_bytes(32))
        self.state = secrets.token_urlsafe(16)

    def authorize(self, pkce=True):
        query = {
            "client_id": self.client_id,
            "redirect_uri": self.redirect_uri,
            "response_type": "code",
            "scope": "openid",
            "state": self.state,
            "nonce": secrets.token_urlsafe(16),
        }
        if pkce:
            query["code_challenge"] = b64url_encode(hashlib.sha256(self.verifier.encode()).digest())
            query["code_challenge_method"] = "S256"
        return self.browser.request(f"{ISSUER}/protocol/openid-connect/auth?{urlencode(query)}")

    def submit_credentials(self, username, password):
        page = self.authorize()
        form = LoginForm()
        form.feed(page.body)
        if page.status != 200 or not form.action:
            raise AssertionError(f"Keycloak did not show the login form (HTTP {page.status})")
        return self.browser.request(
            form.action, "POST", form={"username": username, "password": password}
        )

    def code_from(self, response):
        location = response.headers.get("Location", "")
        if response.status != 302 or not location.startswith(self.redirect_uri):
            raise AssertionError(f"Sign-in did not return to the application ({response.status})")
        query = parse_qs(urlsplit(location).query)
        if query.get("state") != [self.state] or "code" not in query:
            raise AssertionError("The redirect has no code or the state does not match")
        return query["code"][0]

    def refresh(self, refresh_token):
        return self.browser.request(
            f"{ISSUER}/protocol/openid-connect/token",
            "POST",
            form={
                "grant_type": "refresh_token",
                "client_id": self.client_id,
                "refresh_token": refresh_token,
            },
        )

    def exchange(self, code, verifier=None):
        return self.browser.request(
            f"{ISSUER}/protocol/openid-connect/token",
            "POST",
            form={
                "grant_type": "authorization_code",
                "client_id": self.client_id,
                "redirect_uri": self.redirect_uri,
                "code": code,
                "code_verifier": verifier or self.verifier,
            },
        )


class Admin:
    """Keycloak Admin API with the local bootstrap administrator."""

    def __init__(self):
        self.browser = Browser()
        self.url = f"{BASE_URL}/admin/realms/{REALM}"

    def token(self):
        password = SETTINGS.get("KEYCLOAK_ADMIN_PASSWORD")
        if not password:
            raise AssertionError("Set KEYCLOAK_ADMIN_PASSWORD in .env or in the environment")
        response = self.browser.request(
            f"{BASE_URL}/realms/master/protocol/openid-connect/token",
            "POST",
            form={
                "grant_type": "password",
                "client_id": "admin-cli",
                "username": SETTINGS.get("KEYCLOAK_ADMIN_USERNAME") or "admin",
                "password": password,
            },
        )
        if response.status != 200:
            raise AssertionError(f"Administrator sign-in failed (HTTP {response.status})")
        return response.json()["access_token"]

    def call(self, path, method="GET", body=None, expected=(200, 201, 204)):
        response = self.browser.request(self.url + path, method, body=body, bearer=self.token())
        if response.status not in expected:
            raise AssertionError(f"{method} {path} returned HTTP {response.status}")
        return response

    def create_user(self, tenant, role, enabled=True):
        username = f"login-check-{uuid.uuid4().hex[:12]}"
        password = secrets.token_urlsafe(24)
        created = self.call(
            "/users",
            "POST",
            {
                "username": username,
                "enabled": enabled,
                "email": f"{username}@example.test",
                "emailVerified": True,
                "firstName": "Fictitious",
                "lastName": "Account",
                "attributes": {"tid": [tenant]},
                "credentials": [{"type": "password", "value": password, "temporary": False}],
            },
        )
        user = {"id": created.headers["Location"].rsplit("/", 1)[1], "username": username}
        user["password"] = password
        try:
            representation = self.call(f"/roles/{role}").json()
            self.call(f"/users/{user['id']}/role-mappings/realm", "POST", [representation])
        except Exception:
            self.delete_user(user)
            raise
        return user

    def delete_user(self, user):
        self.call(f"/users/{user['id']}", "DELETE", expected=(204, 404))


class KeycloakLoginTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin = Admin()
        cls.tenant = str(uuid.uuid4())
        cls.users = []
        cls.addClassCleanup(cls.delete_users)
        cls.teacher = cls.new_user("DOC")
        sign_in = SignIn()
        redirect = sign_in.submit_credentials(cls.teacher["username"], cls.teacher["password"])
        response = sign_in.exchange(sign_in.code_from(redirect))
        if response.status != 200:
            raise AssertionError(f"The code exchange failed (HTTP {response.status})")
        cls.tokens = response.json()
        cls.access_token = cls.tokens["access_token"]
        cls.claims = decode_segment(cls.access_token, 1)
        cls.jwks = Browser().request(f"{ISSUER}/protocol/openid-connect/certs").json()

    @classmethod
    def new_user(cls, role, enabled=True):
        user = cls.admin.create_user(cls.tenant, role, enabled)
        cls.users.append(user)
        return user

    @classmethod
    def delete_users(cls):
        for user in cls.users:
            cls.admin.delete_user(user)

    # The token

    def test_token_is_a_five_minute_bearer_token(self):
        self.assertEqual(self.tokens["token_type"], "Bearer")
        self.assertEqual(self.claims["exp"] - self.claims["iat"], 300)
        self.assertGreater(self.claims["exp"], time.time())

    def test_signature_is_valid_rs256(self):
        self.assertTrue(has_valid_rs256_signature(self.access_token, self.jwks))

    def test_altered_token_fails_the_signature(self):
        header, _, signature = self.access_token.split(".")
        forged = dict(self.claims, roles=["PLT_ADMIN"])
        altered = f"{header}.{b64url_encode(json.dumps(forged).encode())}.{signature}"
        self.assertFalse(has_valid_rs256_signature(altered, self.jwks))

    def test_claims_have_the_types_of_the_contract(self):
        schema = json.loads(TOKEN_SCHEMA.read_text(encoding="utf-8"))
        self.assertEqual(set(schema["required"]) - set(self.claims), set())
        types = {"string": str, "number": (int, float), "array": list}
        for name, rule in schema["properties"].items():
            if name in self.claims and "type" in rule:
                self.assertIsInstance(self.claims[name], types[rule["type"]], name)

    def test_claims_have_the_values_of_the_user_and_client(self):
        self.assertEqual(self.claims["iss"], ISSUER)
        self.assertEqual(self.claims["aud"], "mentora-api")
        self.assertEqual(self.claims["azp"], WEB_CLIENT)
        self.assertEqual(self.claims["idp"], "propio")
        self.assertEqual(self.claims["tid"], self.tenant)
        self.assertEqual(self.claims["roles"], ["DOC"])
        self.assertEqual(self.claims["sub"], self.teacher["id"])

    def test_token_has_no_personal_data_or_nested_roles(self):
        self.assertEqual(PERSONAL_OR_NESTED_CLAIMS & set(self.claims), set())
        self.assertNotIn(self.teacher["username"], json.dumps(self.claims))

    # Sign-ins that must fail

    def test_wrong_password_gives_no_code(self):
        user = self.new_user("EST")
        response = SignIn().submit_credentials(user["username"], secrets.token_urlsafe(24))
        self.assertEqual(response.status, 200)
        self.assertIsNone(response.headers.get("Location"))

    def test_disabled_account_gives_no_code(self):
        user = self.new_user("EST", enabled=False)
        response = SignIn().submit_credentials(user["username"], user["password"])
        self.assertEqual(response.status, 200)
        self.assertIsNone(response.headers.get("Location"))

    def test_authorization_without_pkce_is_rejected(self):
        response = SignIn().authorize(pkce=False)
        location = response.headers.get("Location", "")
        self.assertEqual(response.status, 302)
        self.assertEqual(parse_qs(urlsplit(location).query).get("error"), ["invalid_request"])

    def test_unregistered_redirect_is_rejected(self):
        response = SignIn(redirect_uri="http://localhost:9999/callback").authorize()
        self.assertEqual(response.status, 400)
        self.assertIsNone(response.headers.get("Location"))

    def test_code_needs_its_verifier(self):
        user = self.new_user("EST")
        sign_in = SignIn()
        code = sign_in.code_from(sign_in.submit_credentials(user["username"], user["password"]))
        response = sign_in.exchange(code, verifier=b64url_encode(secrets.token_bytes(32)))
        self.assertEqual((response.status, response.json()["error"]), (400, "invalid_grant"))

    def test_code_cannot_be_used_twice(self):
        user = self.new_user("EST")
        sign_in = SignIn()
        code = sign_in.code_from(sign_in.submit_credentials(user["username"], user["password"]))
        self.assertEqual(sign_in.exchange(code).status, 200)
        response = sign_in.exchange(code)
        self.assertEqual((response.status, response.json()["error"]), (400, "invalid_grant"))

    def test_web_client_rejects_the_password_grant(self):
        response = Browser().request(
            f"{ISSUER}/protocol/openid-connect/token",
            "POST",
            form={
                "grant_type": "password",
                "client_id": WEB_CLIENT,
                "username": self.teacher["username"],
                "password": self.teacher["password"],
            },
        )
        self.assertEqual(response.status, 400)
        self.assertNotIn("access_token", response.json())

    # The mobile application

    def mobile_sign_in(self, redirect_uri=MOBILE_REDIRECTS[0]):
        user = self.new_user("DOC")
        sign_in = SignIn(MOBILE_CLIENT, redirect_uri)
        redirect = sign_in.submit_credentials(user["username"], user["password"])
        response = sign_in.exchange(sign_in.code_from(redirect))
        self.assertEqual(response.status, 200)
        return user, sign_in, response.json()

    def test_mobile_client_signs_in_with_each_of_its_redirects(self):
        for redirect_uri in MOBILE_REDIRECTS:
            with self.subTest(redirect_uri):
                user, _, tokens = self.mobile_sign_in(redirect_uri)
                claims = decode_segment(tokens["access_token"], 1)
                self.assertEqual(set(claims), set(self.claims))
                self.assertEqual(claims["azp"], MOBILE_CLIENT)
                self.assertEqual(claims["iss"], ISSUER)
                self.assertEqual(claims["aud"], "mentora-api")
                self.assertEqual(claims["tid"], self.tenant)
                self.assertEqual(claims["roles"], ["DOC"])
                self.assertEqual(claims["sub"], user["id"])

    def test_mobile_client_rejects_other_redirects(self):
        for redirect_uri in (WEB_REDIRECT, "exp://192.0.2.10:8082/--/sign-in", "otherapp://sign-in"):
            with self.subTest(redirect_uri):
                response = SignIn(MOBILE_CLIENT, redirect_uri).authorize()
                self.assertEqual(response.status, 400)
                self.assertIsNone(response.headers.get("Location"))

    def test_mobile_client_requires_pkce(self):
        response = SignIn(MOBILE_CLIENT, MOBILE_REDIRECTS[0]).authorize(pkce=False)
        location = response.headers.get("Location", "")
        self.assertEqual(parse_qs(urlsplit(location).query).get("error"), ["invalid_request"])

    def test_reused_refresh_token_ends_the_session(self):
        _, sign_in, first = self.mobile_sign_in()
        second = sign_in.refresh(first["refresh_token"])
        self.assertEqual(second.status, 200)
        self.assertNotEqual(second.json()["refresh_token"], first["refresh_token"])
        reused = sign_in.refresh(first["refresh_token"])
        self.assertEqual((reused.status, reused.json()["error"]), (400, "invalid_grant"))
        newest = sign_in.refresh(second.json()["refresh_token"])
        self.assertEqual((newest.status, newest.json()["error"]), (400, "invalid_grant"))

    # The institution of a user

    def test_user_cannot_read_or_change_their_institution(self):
        user = self.new_user("EST")
        sign_in = SignIn("account-console", f"{ISSUER}/account/")
        code = sign_in.code_from(sign_in.submit_credentials(user["username"], user["password"]))
        token = sign_in.exchange(code).json()["access_token"]
        account_url = f"{ISSUER}/account/"

        before = sign_in.browser.request(account_url, bearer=token)
        self.assertEqual(before.status, 200)
        self.assertNotIn("tid", before.json().get("attributes", {}))

        # A change the user is allowed to make proves that this request can update the account.
        own_data = {
            "username": user["username"],
            "email": f"{user['username']}@example.test",
            "firstName": "Renamed",
            "lastName": "Account",
        }
        allowed = sign_in.browser.request(account_url, "POST", body=own_data, bearer=token)
        self.assertEqual(allowed.status, 204)

        other_tenant = str(uuid.uuid4())
        attempt = dict(own_data, attributes={"tid": [other_tenant]})
        sign_in.browser.request(account_url, "POST", body=attempt, bearer=token)

        stored = self.admin.call(f"/users/{user['id']}").json()
        self.assertEqual(stored["firstName"], "Renamed")
        self.assertEqual(stored["attributes"]["tid"], [self.tenant])


if __name__ == "__main__":
    unittest.main()
