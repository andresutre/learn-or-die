"""Local Windows credentials for the direct Sign in with ChatGPT flow."""

import base64
import ctypes
import ctypes.wintypes
import errno
import hashlib
import http.client
import http.server
import json
import os
import re
import secrets
import socket
import time
import uuid
from contextlib import contextmanager
from dataclasses import asdict, dataclass, field, replace
from pathlib import Path
from urllib.parse import parse_qs, urlencode, urlsplit


_ISSUER = "https://auth.openai.com"
_HOST = "auth.openai.com"
_AUTHORIZE = "/api/accounts/authorize"
_TOKEN = "/api/accounts/oauth/token"
_REVOKE = _ISSUER + "/api/accounts/oauth/revoke"
_DISCOVERY = "/.well-known/openid-configuration"
_JWKS = "/.well-known/jwks.json"
_RESOURCE = "https://api.openai.com/v1"
_SCOPES = "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"
_PLAN_SCOPES = {"resource.invoke", "chatgpt.tokens.use.direct"}
_DYNAMIC = "dynamic_agent_client"
_CRYPTPROTECT_UI_FORBIDDEN = 1
_CALLBACK = "/auth/callback"
_MAX_ACCOUNTS = 32
_MAX_RESPONSE = 1 << 20
_MAX_STORE = 8 << 20
_LOGIN_SECONDS = 175
_TOKEN_PATTERN = re.compile(r"[!-~]{1,65536}")
_CLIENT_PATTERN = re.compile(r"[A-Za-z0-9._~-]{1,256}")
_EXPIRED = {
    "invalid_grant", "invalid_refresh_token", "token_expired",
    "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused",
}


class Problem(Exception):
    def __init__(self, code: str):
        super().__init__(code)
        self.code = code


@dataclass(frozen=True, repr=False)
class _Session:
    access_token: str
    refresh_token: str
    id_token: str
    expires_at: int
    scopes: str

    @property
    def authorized(self):
        return _PLAN_SCOPES.issubset(self.scopes.split())


@dataclass(frozen=True, repr=False)
class _Registration:
    client_id: str
    subject: str
    email: str
    consent_required: bool
    session: _Session | None

    @property
    def id(self):
        identity = "\0".join((_ISSUER, self.subject, self.client_id))
        return hashlib.sha256(identity.encode("utf-8")).hexdigest()

    @property
    def label(self):
        identity = self.email or "ChatGPT"
        if len(identity) > 23:
            identity = identity[:22] + "…"
        return f"{identity} · {self.id[:6]}"


@dataclass(repr=False)
class _Store:
    host: str = ""
    active: str = ""
    welcomed: bool = False
    accounts: dict[str, _Registration] = field(default_factory=dict)

    def status(self):
        return {
            "active": self.active,
            "accounts": [
                {"id": account.id, "label": account.label}
                for account in self.accounts.values()
            ],
            "welcome": bool(self.active) and not self.welcomed,
        }

    def update(self, account):
        self.accounts[account.id] = account
        if self.active == account.id and (
            account.session is None or not account.session.authorized
        ):
            self.active = ""


def _directory():
    local = os.environ.get("LOCALAPPDATA")
    if os.name != "nt" or not local or not Path(local).is_absolute():
        raise Problem("unavailable")
    install = os.path.normcase(str(Path(__file__).resolve().parent))
    install_id = hashlib.sha256(install.encode("utf-8")).hexdigest()[:32]
    return Path(local) / "EverydayMandarin" / install_id


@contextmanager
def _locked(name="store", wait=2):
    directory = _directory()
    try:
        import msvcrt

        directory.mkdir(parents=True, exist_ok=True)
        lock_file = (directory / (name + ".lock")).open("a+b")
    except (OSError, ImportError):
        raise Problem("unavailable") from None
    deadline = time.monotonic() + wait
    try:
        while True:
            try:
                lock_file.seek(0)
                msvcrt.locking(lock_file.fileno(), msvcrt.LK_NBLCK, 1)
                break
            except OSError as exc:
                if exc.errno not in (errno.EACCES, errno.EAGAIN):
                    raise Problem("unavailable") from None
                if time.monotonic() >= deadline:
                    raise Problem("busy") from None
                time.sleep(0.05)
        yield directory / "accounts.dpapi"
    finally:
        lock_file.close()


class _DataBlob(ctypes.Structure):
    _fields_ = [
        ("size", ctypes.wintypes.DWORD),
        ("pointer", ctypes.c_void_p),
    ]


def _dpapi(data, protect):
    crypt32 = ctypes.WinDLL("crypt32", use_last_error=True)
    kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
    operation = crypt32.CryptProtectData if protect else crypt32.CryptUnprotectData
    operation.argtypes = [
        ctypes.POINTER(_DataBlob), ctypes.c_void_p, ctypes.c_void_p,
        ctypes.c_void_p, ctypes.c_void_p, ctypes.wintypes.DWORD,
        ctypes.POINTER(_DataBlob),
    ]
    operation.restype = ctypes.wintypes.BOOL
    kernel32.LocalFree.argtypes = [ctypes.c_void_p]
    kernel32.LocalFree.restype = ctypes.c_void_p
    buffer = ctypes.create_string_buffer(data)
    source = _DataBlob(len(data), ctypes.addressof(buffer))
    target = _DataBlob()
    try:
        if not operation(ctypes.byref(source), None, None, None, None,
                         _CRYPTPROTECT_UI_FORBIDDEN, ctypes.byref(target)):
            raise Problem("unavailable")
        try:
            return ctypes.string_at(target.pointer, target.size)
        finally:
            if not protect:
                ctypes.memset(target.pointer, 0, target.size)
            kernel32.LocalFree(target.pointer)
    finally:
        if protect:
            ctypes.memset(source.pointer, 0, source.size)


def _read(path):
    try:
        with path.open("rb") as stream:
            protected = stream.read(_MAX_STORE + 1)
    except FileNotFoundError:
        return _Store()
    except OSError:
        raise Problem("unavailable") from None
    if len(protected) > _MAX_STORE:
        raise Problem("unavailable")
    try:
        data = json.loads(_dpapi(protected, False))
        if data.pop("version") != 1:
            raise ValueError
        accounts = {}
        for key, record in data.pop("accounts").items():
            saved_session = record.pop("session")
            session = _Session(**saved_session) if saved_session is not None else None
            accounts[key] = _Registration(session=session, **record)
        return _Store(accounts=accounts, **data)
    except (AttributeError, KeyError, TypeError, ValueError, RecursionError):
        raise Problem("unavailable") from None


def _write(path, store):
    data = json.dumps({"version": 1, **asdict(store)}, ensure_ascii=True).encode("ascii")
    protected = _dpapi(data, True)
    if len(protected) > _MAX_STORE:
        raise Problem("unavailable")
    temporary = path.with_suffix(".pending")
    try:
        with temporary.open("wb") as stream:
            stream.write(protected)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, path)
    except OSError:
        raise Problem("unavailable") from None
    finally:
        try:
            temporary.unlink(missing_ok=True)
        except OSError:
            pass


def _request(path, form=None):
    body = None if form is None else urlencode(form).encode("ascii")
    headers = {"Accept": "application/json"}
    if body is not None:
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    connection = http.client.HTTPSConnection(_HOST, timeout=8)
    try:
        connection.request("GET" if body is None else "POST", path, body=body, headers=headers)
        with connection.getresponse() as response:
            status = response.status
            raw = response.read(_MAX_RESPONSE + 1)
    except TimeoutError:
        raise Problem("timeout") from None
    except (OSError, http.client.HTTPException):
        raise Problem("unavailable") from None
    finally:
        connection.close()
    if len(raw) > _MAX_RESPONSE:
        raise Problem("invalid")
    try:
        data = json.loads(raw) if raw else {}
    except (ValueError, RecursionError):
        data = {}
    return status, data if isinstance(data, dict) else {}


def _exchange(client_id, **form):
    status, data = _request(_TOKEN, {"client_id": client_id, "resource": _RESOURCE, **form})
    if status == 200:
        return data, ""
    error = data.get("error")
    if isinstance(error, dict):
        error = error.get("code")
    return {}, error if 400 <= status < 500 and isinstance(error, str) else ""


def _token_value(value):
    return isinstance(value, str) and _TOKEN_PATTERN.fullmatch(value) is not None


def _client_id(value):
    return (
        isinstance(value, str) and value != _DYNAMIC
        and _CLIENT_PATTERN.fullmatch(value) is not None
    )


def _session(response, previous=None):
    access = response.get("access_token")
    refresh = response.get("refresh_token", "")
    identity = previous.id_token if previous is not None else response.get("id_token")
    expires = response.get("expires_in")
    scopes = response.get("scope", previous.scopes if previous is not None else None)
    token_type = response.get("token_type")
    if (
        not _token_value(access) or not _token_value(identity)
        or (refresh != "" and not _token_value(refresh))
        or type(expires) is not int or not 1 <= expires <= 86_400
        or not isinstance(scopes, str) or len(scopes) > 2048
        or not isinstance(token_type, str) or token_type.lower() != "bearer"
        or ((previous is not None or "offline_access" in scopes.split()) and not refresh)
    ):
        raise Problem("invalid")
    return _Session(access, refresh, identity, int(time.time()) + expires, scopes)


def _identity(id_token, client_id, nonce):
    try:
        import jwt
    except ImportError:
        raise Problem("unavailable") from None
    try:
        header = jwt.get_unverified_header(id_token)
        kid = header.get("kid")
        if header.get("alg") != "RS256" or not isinstance(kid, str) or not kid:
            raise Problem("invalid")
        status, document = _request(_JWKS)
        keys = document.get("keys")
        if status != 200 or not isinstance(keys, list):
            raise Problem("unavailable")
        matches = [key for key in keys if isinstance(key, dict) and key.get("kid") == kid]
        if len(matches) != 1:
            raise Problem("invalid")
        jwk = matches[0]
        if (
            jwk.get("kty") != "RSA"
            or jwk.get("use", "sig") != "sig"
            or jwk.get("alg", "RS256") != "RS256"
            or ("key_ops" in jwk and jwk["key_ops"] != ["verify"])
        ):
            raise Problem("invalid")
        key = jwt.PyJWK.from_dict(jwk, algorithm="RS256").key
        if key.key_size < 2048:
            raise Problem("invalid")
        claims = jwt.decode(
            id_token, key, algorithms=["RS256"], issuer=_ISSUER, audience=client_id,
            options={"require": ["iss", "aud", "sub", "exp", "iat", "nonce"]},
            leeway=5,
        )
        if (
            claims["aud"] not in (client_id, [client_id])
            or claims.get("azp", client_id) != client_id
            or type(claims["iat"]) is not int
            or type(claims["exp"]) is not int
            or not isinstance(claims["nonce"], str)
            or not secrets.compare_digest(claims["nonce"].encode(), nonce.encode())
            or not isinstance(claims["sub"], str)
            or not claims["sub"].strip()
            or len(claims["sub"]) > 256
            or "\0" in claims["sub"]
        ):
            raise Problem("invalid")
        email = claims.get("email") if claims.get("email_verified") is True else ""
        if (
            not isinstance(email, str) or len(email) > 254 or "@" not in email
            or not email.isprintable() or "§" in email
        ):
            email = ""
        return claims["sub"], email
    except (jwt.PyJWTError, ValueError, TypeError, OverflowError):
        raise Problem("invalid") from None


@dataclass(frozen=True, repr=False)
class _Callback:
    code: str = ""
    client_id: str = ""
    error: str = ""


class _CallbackServer(http.server.HTTPServer):
    allow_reuse_address = False

    def __init__(self, state, client_id):
        self.state = state
        self.client_id = client_id
        self.result = None
        super().__init__(("127.0.0.1", 0), _CallbackHandler)

    def server_bind(self):
        self.socket.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        super().server_bind()

    def get_request(self):
        peer, address = super().get_request()
        peer.settimeout(1)
        return peer, address

    def handle_error(self, request, client_address):
        pass


class _CallbackHandler(http.server.BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        pass

    def do_GET(self):
        result = self._callback()
        if result is None:
            self._reply(400, b"Invalid sign-in callback.")
            return
        self.server.result = result
        self._reply(200, b"Return to Everyday Mandarin to finish signing in.")

    def _callback(self):
        if self.headers.get_all("Host") != [f"127.0.0.1:{self.server.server_port}"]:
            return None
        try:
            url = urlsplit(self.path)
            if url.scheme or url.netloc or url.path != _CALLBACK or url.fragment:
                return None
            query = parse_qs(url.query, keep_blank_values=True, max_num_fields=16, errors="strict")
        except ValueError:
            return None
        if any(len(values) != 1 for values in query.values()):
            return None
        fields = {name: values[0] for name, values in query.items()}
        if not secrets.compare_digest(fields.get("state", "").encode(), self.server.state.encode()):
            return None
        if "error" in fields:
            return _Callback(error="denied" if fields["error"] == "access_denied" else "unavailable")
        code = fields.get("code")
        client = fields.get("client_id", self.server.client_id)
        if not _token_value(code) or not _client_id(client):
            return _Callback(error="invalid")
        if self.server.client_id != _DYNAMIC and client != self.server.client_id:
            return _Callback(error="invalid")
        return _Callback(code=code, client_id=client)

    def _reply(self, status, message):
        self.send_response(status)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Content-Length", str(len(message)))
        self.end_headers()
        self.wfile.write(message)


def _authorize(host, client_id, previous, deadline):
    if time.monotonic() >= deadline:
        raise Problem("timeout")
    state, nonce, verifier = (secrets.token_urlsafe(32) for _ in range(3))
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip("=")
    try:
        server = _CallbackServer(state, client_id)
    except (OSError, AttributeError):
        raise Problem("unavailable") from None
    with server:
        redirect = f"http://127.0.0.1:{server.server_port}{_CALLBACK}"
        params = {
            "client_id": client_id, "ext_agent_host_id": host, "response_type": "code",
            "redirect_uri": redirect, "scope": _SCOPES, "resource": _RESOURCE,
            "state": state, "nonce": nonce, "code_challenge_method": "S256",
            "code_challenge": challenge,
        }
        if client_id == _DYNAMIC:
            params["agent_name_hint"] = "Everyday Mandarin"
        if previous is not None:
            if previous.email:
                params["login_hint"] = previous.email
            if previous.session is not None:
                params["id_token_hint"] = previous.session.id_token
            if previous.consent_required:
                params["prompt"] = "consent"
        try:
            os.startfile(_ISSUER + _AUTHORIZE + "?" + urlencode(params))
        except OSError:
            raise Problem("unavailable") from None
        while server.result is None:
            server.timeout = deadline - time.monotonic()
            if server.timeout <= 0:
                raise Problem("timeout")
            server.handle_request()
        if server.result.error:
            raise Problem(server.result.error)
        return server.result, redirect, verifier, nonce


def status() -> dict:
    with _locked() as path:
        return _read(path).status()


def dismiss(account: str) -> dict:
    with _locked() as path:
        store = _read(path)
        if not account or account != store.active:
            raise Problem("signin")
        store.welcomed = True
        _write(path, store)
        return store.status()


def login(account: str) -> dict:
    with _locked("login", wait=0):
        with _locked() as path:
            store = _read(path)
            previous = store.accounts.get(account)
            if account and previous is None:
                raise Problem("signin")
            if not account and len(store.accounts) >= _MAX_ACCOUNTS:
                raise Problem("unavailable")
            if not store.host:
                store.host = uuid.uuid4().urn
                _write(path, store)
            host = store.host

        deadline = time.monotonic() + _LOGIN_SECONDS
        client = previous.client_id if previous is not None else _DYNAMIC
        for attempt in range(2):
            callback, redirect, verifier, nonce = _authorize(host, client, previous, deadline)
            client = callback.client_id
            response, error = _exchange(
                client, grant_type="authorization_code", code=callback.code,
                code_verifier=verifier, redirect_uri=redirect,
            )
            if response:
                break
            if error == "access_denied":
                raise Problem("denied")
            if error != "invalid_grant" or attempt:
                raise Problem("signin" if error == "invalid_grant" else "unavailable")
            if time.monotonic() >= deadline:
                raise Problem("timeout")

        session = _session(response)
        subject, email = _identity(session.id_token, client, nonce)
        if previous is not None and subject != previous.subject:
            raise Problem("invalid")
        registration = _Registration(
            client, subject, email or (previous.email if previous else ""),
            not session.authorized, session,
        )
        with _locked() as path:
            store = _read(path)
            if previous is not None and store.accounts.get(account) != previous:
                raise Problem("busy")
            if any(saved.client_id == client and saved.id != registration.id for saved in store.accounts.values()):
                raise Problem("invalid")
            store.update(registration)
            if session.authorized:
                store.active = registration.id
            _write(path, store)
            if not session.authorized:
                raise Problem("denied")
            return store.status()


def _revoke(registration):
    for delay in (0, 0.3, 0.9):
        if delay:
            time.sleep(delay)
        try:
            status, discovery = _request(_DISCOVERY)
            if status >= 500:
                continue
            if status != 200 or discovery.get("issuer") != _ISSUER or discovery.get("revocation_endpoint") != _REVOKE:
                return False
            status, _ = _request(urlsplit(_REVOKE).path, {
                "client_id": registration.client_id, "token_type_hint": "refresh_token",
                "token": registration.session.refresh_token,
            })
            if status < 500:
                return status == 200
        except Problem as exc:
            if exc.code not in ("timeout", "unavailable"):
                return False
    return False


def logout(account: str) -> dict:
    with _locked() as path:
        store = _read(path)
        account = account or store.active
        registration = store.accounts.get(account)
        if registration is None or registration.session is None:
            return store.status()
        confirmed = not registration.session.refresh_token or _revoke(registration)
        store.update(replace(registration, session=None))
        _write(path, store)
        if not confirmed:
            raise Problem("unavailable")
        return store.status()


def token(account: str, force=False) -> str:
    with _locked() as path:
        store = _read(path)
        registration = store.accounts.get(account)
        if registration is None or registration.session is None or account != store.active:
            raise Problem("signin")
        session = registration.session
        if not session.authorized:
            raise Problem("denied")
        refresh_margin = 45 if session.refresh_token else 0
        if not force and session.expires_at > time.time() + refresh_margin:
            return session.access_token
        if not session.refresh_token:
            store.update(replace(registration, session=None))
            _write(path, store)
            raise Problem("signin")
        response, error = _exchange(
            registration.client_id, grant_type="refresh_token", refresh_token=session.refresh_token,
        )
        if error in _EXPIRED:
            store.update(replace(registration, session=None))
            _write(path, store)
            raise Problem("signin")
        if not response:
            raise Problem("unavailable")
        replacement = _session(response, previous=session)
        store.update(replace(
            registration, session=replacement, consent_required=not replacement.authorized,
        ))
        _write(path, store)
        if not replacement.authorized:
            raise Problem("denied")
        return replacement.access_token
