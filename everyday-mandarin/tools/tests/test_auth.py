import base64
import hashlib
import http.client
import io
import os
import sys
import tempfile
import time
import unittest
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from unittest.mock import patch
from urllib.parse import parse_qs, urlencode, urlsplit


sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tutor"))
import auth


ISSUER = "https://auth.openai.com"
RESOURCE = "https://api.openai.com/v1"
AUTH_PATH = "/api/accounts/authorize"
TOKEN_PATH = "/api/accounts/oauth/token"
DISCOVERY_PATH = "/.well-known/openid-configuration"
JWKS_PATH = "/.well-known/jwks.json"
REVOKE_PATH = "/api/accounts/oauth/revoke"
SCOPES = "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"


@unittest.skipUnless(sys.platform == "win32", "Windows DPAPI and loopback")
class AuthTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        import jwt
        from cryptography.hazmat.primitives.asymmetric import rsa

        cls.jwt = jwt
        cls.key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        cls.other_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        cls.jwk = jwt.algorithms.RSAAlgorithm.to_jwk(cls.key.public_key(), as_dict=True)
        cls.jwk.update({"kid": "test-key", "use": "sig", "alg": "RS256"})

    def setUp(self):
        self.directory = self.enterContext(tempfile.TemporaryDirectory())
        self.enterContext(patch.dict(os.environ, {"LOCALAPPDATA": self.directory}))
        self.enterContext(patch.object(auth, "_LOGIN_SECONDS", 4))
        self.pool = self.enterContext(ThreadPoolExecutor(max_workers=3))
        self.browsers = []
        self.authorizations = []
        self.requests = []
        self.codes = {}
        self.callback = {}
        self.bad_callbacks = False
        self.client = "oaiapp_fixture_1"
        self.claims = {}
        self.signing_key = self.key
        self.scopes = SCOPES
        self.expires = 3600
        self.grant_failures = 0
        self.revocation_status = 200
        self.revocation_url = ISSUER + REVOKE_PATH
        self.refresh_error = None
        self.refreshes = 0
        self.enterContext(patch.object(os, "startfile", side_effect=self.open_browser))
        self.enterContext(patch.object(auth, "_request", side_effect=self.openai))

    def tearDown(self):
        for browser in self.browsers:
            browser.result(timeout=3)

    def open_browser(self, url):
        parsed = urlsplit(url)
        self.assertEqual((parsed.scheme, parsed.netloc, parsed.path), ("https", "auth.openai.com", AUTH_PATH))
        params = {name: values[0] for name, values in parse_qs(parsed.query).items()}
        client = self.client if params["client_id"] == "dynamic_agent_client" else params["client_id"]
        self.authorizations.append(params)
        code = f"synthetic_code_{len(self.authorizations)}"
        self.codes[code] = (client, params)
        callback = {"state": params["state"], "code": code, "client_id": client}
        callback.update(self.callback)
        uri = urlsplit(params["redirect_uri"])
        self.assertEqual((uri.scheme, uri.hostname, uri.path), ("http", "127.0.0.1", "/auth/callback"))
        self.browsers.append(self.pool.submit(self.drive_callback, uri, callback, self.bad_callbacks))

    def drive_callback(self, uri, fields, try_bad_callbacks):
        if try_bad_callbacks:
            self.assertEqual(self.notify(uri, urlencode({**fields, "state": "incorrect"})), 400)
            self.assertEqual(self.notify(uri, urlencode(fields) + "&state=duplicate"), 400)
            self.assertEqual(self.notify(uri, urlencode(fields), {"Host": "invalid.local"}), 400)
        self.assertEqual(self.notify(uri, urlencode(fields)), 200)

    def notify(self, uri, query, headers=None):
        browser = http.client.HTTPConnection(uri.hostname, uri.port, timeout=3)
        try:
            browser.request("GET", uri.path + "?" + query, headers=headers or {})
            with browser.getresponse() as response:
                body = response.read()
                self.assertNotIn(b"synthetic_code", body)
                self.assertNotIn(b"state=", body)
                return response.status
        finally:
            browser.close()

    def openai(self, path, form=None):
        self.requests.append((path, form))
        if path == JWKS_PATH:
            return 200, {"keys": [self.jwk]}
        if path == DISCOVERY_PATH:
            return 200, {"issuer": ISSUER, "revocation_endpoint": self.revocation_url}
        if path == REVOKE_PATH:
            return self.revocation_status, {}
        self.assertEqual(path, TOKEN_PATH)
        self.assertEqual(form["resource"], RESOURCE)
        if form["grant_type"] == "authorization_code":
            client, params = self.codes[form["code"]]
            self.assertEqual(form["client_id"], client)
            self.assertEqual(form["redirect_uri"], params["redirect_uri"])
            self.assertEqual(params["code_challenge_method"], "S256")
            challenge = hashlib.sha256(form["code_verifier"].encode()).digest()
            self.assertEqual(params["code_challenge"], base64.urlsafe_b64encode(challenge).decode().rstrip("="))
            if self.grant_failures:
                self.grant_failures -= 1
                return 400, {"error": "invalid_grant"}
            now = int(time.time())
            claims = {
                "iss": ISSUER, "aud": client, "sub": "fixture_subject",
                "email": "example_learner@example.test", "email_verified": True,
                "nonce": params["nonce"], "iat": now, "exp": now + 240,
                **self.claims,
            }
            return 200, {
                "id_token": self.jwt.encode(claims, self.signing_key, algorithm="RS256", headers={"kid": "test-key"}),
                "access_token": f"synthetic_access_{client}", "refresh_token": f"synthetic_refresh_{client}",
                "scope": self.scopes, "expires_in": self.expires, "token_type": "Bearer",
            }
        self.assertEqual(form["grant_type"], "refresh_token")
        self.assertNotIn("scope", form)
        if self.refresh_error is not None:
            return self.refresh_error
        self.refreshes += 1
        return 200, {
            "access_token": f"synthetic_access_rotated_{self.refreshes}",
            "refresh_token": f"synthetic_refresh_rotated_{self.refreshes}",
            "scope": self.scopes, "expires_in": 3600, "token_type": "Bearer",
        }

    def problem(self, expected, operation, *args, **kwargs):
        with self.assertRaises(auth.Problem) as failure:
            operation(*args, **kwargs)
        self.assertEqual(failure.exception.code, expected)

    def test_registration_uses_pkce_and_persists_encrypted_credentials(self):
        self.assertEqual(auth.status(), {"active": "", "accounts": [], "welcome": False})
        self.assertEqual(self.requests, [])
        self.assertEqual(self.authorizations, [])
        self.bad_callbacks = True
        result = auth.login("")
        active = result["active"]
        self.assertTrue(result["welcome"])
        self.assertRegex(active, r"^[0-9a-f]{64}$")
        self.assertEqual(result["accounts"][0]["id"], active)
        label = result["accounts"][0]["label"]
        self.assertTrue(label.startswith("example_learner"))
        self.assertLessEqual(len(label), 32)
        params = self.authorizations[0]
        self.assertEqual(params["client_id"], "dynamic_agent_client")
        self.assertEqual(params["agent_name_hint"], "Everyday Mandarin")
        self.assertEqual(params["scope"], SCOPES)
        self.assertEqual(params["resource"], RESOURCE)
        self.assertRegex(params["ext_agent_host_id"], r"^urn:uuid:")
        self.assertEqual(len({params["state"], params["nonce"], params["code_challenge"]}), 3)
        self.assertEqual(auth.token(active), "synthetic_access_oaiapp_fixture_1")
        self.problem("signin", auth.token, "")
        self.assertEqual(auth.status(), result)
        auth.dismiss(active)
        self.assertEqual(auth.status(), {**result, "welcome": False})
        protected = list(Path(self.directory).rglob("accounts.dpapi"))
        self.assertEqual(len(protected), 1)
        for secret in (b"example_learner", b"fixture_subject", b"synthetic_access", b"synthetic_refresh"):
            self.assertNotIn(secret, protected[0].read_bytes())

    def test_switch_and_logout_do_not_affect_other_registration(self):
        first = auth.login("")
        auth.dismiss(first["active"])
        self.client = "oaiapp_fixture_2"
        second = auth.login("")
        self.assertFalse(second["welcome"])
        self.assertNotEqual(second["active"], first["active"])
        self.assertEqual(len({account["label"] for account in second["accounts"]}), 2)
        auth.logout(first["active"])
        self.assertIn((REVOKE_PATH, {
            "client_id": "oaiapp_fixture_1", "token_type_hint": "refresh_token",
            "token": "synthetic_refresh_oaiapp_fixture_1",
        }), self.requests)
        self.assertEqual(auth.token(second["active"]), "synthetic_access_oaiapp_fixture_2")
        self.problem("signin", auth.token, first["active"])
        self.assertEqual(auth.status(), second)
        self.assertEqual(auth.login(first["active"])["active"], first["active"])
        returning = self.authorizations[-1]
        self.assertEqual(returning["client_id"], "oaiapp_fixture_1")
        self.assertNotIn("agent_name_hint", returning)
        self.assertNotIn("id_token_hint", returning)
        self.assertEqual(returning["ext_agent_host_id"], self.authorizations[0]["ext_agent_host_id"])

    def test_returning_sign_in_cannot_change_client_or_subject(self):
        original = auth.login("")
        self.callback = {"client_id": "oaiapp_other"}
        request_count = len(self.requests)
        self.problem("invalid", auth.login, original["active"])
        self.assertEqual(len(self.requests), request_count)
        self.callback = {}
        self.claims = {"sub": "fixture_other_subject"}
        self.problem("invalid", auth.login, original["active"])
        self.assertIn("id_token_hint", self.authorizations[-1])
        self.assertEqual(auth.status(), original)

    def test_interrupted_first_login_shows_welcome_until_acknowledged_locally(self):
        first = auth.login("")
        self.requests.clear()
        self.problem("signin", auth.dismiss, "another-account")
        self.assertTrue(auth.status()["welcome"])
        self.assertFalse(auth.dismiss(first["active"])["welcome"])
        self.assertFalse(auth.status()["welcome"])
        self.assertEqual(self.requests, [])

    def test_verified_identity_requires_signature_and_bound_claims(self):
        now = int(time.time())
        for changes in (
            {"iss": "https://untrusted.invalid"}, {"aud": "oaiapp_other"},
            {"nonce": "unrelated"}, {"exp": now - 60}, {"sub": ""},
        ):
            with self.subTest(claims=changes):
                self.claims = changes
                self.problem("invalid", auth.login, "")
        self.claims = {}
        self.signing_key = self.other_key
        self.problem("invalid", auth.login, "")
        self.assertEqual(auth.status(), {"active": "", "accounts": [], "welcome": False})

    def test_denial_waits_for_callback_state_and_never_exchanges(self):
        self.bad_callbacks = True
        self.callback = {"error": "access_denied"}
        self.problem("denied", auth.login, "")
        self.assertEqual(self.requests, [])
        self.assertEqual(auth.status()["accounts"], [])

    def test_denied_plan_permission_preserves_registration_and_requests_consent(self):
        self.scopes = "openid profile email offline_access"
        self.problem("denied", auth.login, "")
        saved = auth.status()
        self.assertEqual(saved["active"], "")
        self.assertFalse(saved["welcome"])
        self.assertEqual(len(saved["accounts"]), 1)
        self.scopes = SCOPES
        result = auth.login(saved["accounts"][0]["id"])
        self.assertEqual(self.authorizations[-1]["prompt"], "consent")
        self.assertEqual(self.authorizations[-1]["scope"], SCOPES)
        self.assertTrue(result["welcome"])

    def test_invalid_grant_code_restarts_with_fresh_authorization(self):
        self.grant_failures = 1
        result = auth.login("")
        self.assertTrue(result["welcome"])
        first, retry = self.authorizations
        self.assertEqual(retry["client_id"], "oaiapp_fixture_1")
        self.assertEqual(first["ext_agent_host_id"], retry["ext_agent_host_id"])
        for name in ("state", "nonce", "code_challenge"):
            self.assertNotEqual(first[name], retry[name])
        self.assertNotIn("agent_name_hint", retry)

    def test_refresh_rotates_credentials_once_for_near_expiry(self):
        self.expires = 12
        active = auth.login("")["active"]
        calls = [self.pool.submit(auth.token, active) for _ in range(2)]
        self.assertEqual([call.result(timeout=3) for call in calls], ["synthetic_access_rotated_1"] * 2)
        self.assertEqual(self.refreshes, 1)
        self.assertEqual(auth.token(active, force=True), "synthetic_access_rotated_2")
        self.assertIn((TOKEN_PATH, {
            "client_id": "oaiapp_fixture_1", "resource": RESOURCE, "grant_type": "refresh_token",
            "refresh_token": "synthetic_refresh_rotated_1",
        }), self.requests)

    def test_refresh_transient_failure_preserves_credentials_and_terminal_failure_clears(self):
        active = auth.login("")["active"]
        self.refresh_error = (503, {"error": "invalid_grant"})
        self.problem("unavailable", auth.token, active, force=True)
        self.assertEqual(auth.token(active), "synthetic_access_oaiapp_fixture_1")
        self.refresh_error = (400, {"error": "refresh_token_invalidated"})
        self.problem("signin", auth.token, active, force=True)
        saved = auth.status()
        self.assertEqual(saved["active"], "")
        self.assertEqual(saved["accounts"][0]["id"], active)
        self.problem("signin", auth.token, active)

    def test_revocation_disallows_untrusted_endpoint_and_clears_selected_tokens(self):
        active = auth.login("")["active"]
        self.revocation_url = "https://other.invalid/revoke"
        before = len(self.requests)
        self.problem("unavailable", auth.logout, active)
        self.assertEqual(self.requests[before:], [(DISCOVERY_PATH, None)])
        self.assertEqual(auth.status()["active"], "")
        self.problem("signin", auth.token, active)

    def test_failed_remote_revocation_retries_then_clears_locally(self):
        active = auth.login("")["active"]
        self.revocation_status = 503
        self.problem("unavailable", auth.logout, active)
        self.assertEqual(sum(path == REVOKE_PATH for path, _ in self.requests), 3)
        self.assertEqual(auth.status()["active"], "")
        self.problem("signin", auth.token, active)


class TransportTests(unittest.TestCase):
    def test_redirect_is_never_followed(self):
        response = io.BytesIO(b"")
        response.status = 302
        response.headers = {"Location": "https://other.invalid/collect"}
        with patch.object(http.client, "HTTPSConnection") as https:
            connection = https.return_value
            connection.getresponse.return_value = response
            status, _ = auth._request(TOKEN_PATH, {"refresh_token": "fixture"})
        self.assertEqual(status, 302)
        self.assertEqual(https.call_args.args, ("auth.openai.com",))
        connection.request.assert_called_once()


if __name__ == "__main__":
    unittest.main()
