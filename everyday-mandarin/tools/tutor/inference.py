import http.client
import json
from contextlib import closing

import auth

HOST = "api.openai.com"
MAX_BODY_BYTES = 1024 * 1024
MAX_LINE_BYTES = 64 * 1024
MAX_TEXT_CHARS = 4096

ERROR_CODES = {
    "subscription_sharing_user_not_eligible": "plan",
    "subscription_sharing_usage_limit_exceeded": "limit",
    "subscription_sharing_usage_unavailable": "unavailable",
    "subscription_sharing_route_not_supported": "unavailable",
    "subscription_sharing_invalid_user": "signin",
    "subscription_sharing_user_unavailable": "unavailable",
    "chatpass_v2_scope_not_authorized": "permission",
    "chatpass_v2_invalid_authorization_context": "permission",
    "insufficient_scope": "permission",
    "model_not_found": "model",
    "model_not_available": "model",
    "unsupported_model": "model",
    "invalid_model": "model",
    "rate_limit_exceeded": "limit",
    "invalid_api_key": "signin",
    "invalid_token": "signin",
    "token_expired": "signin",
}


class Problem(Exception):
    def __init__(self, code: str):
        super().__init__(code)
        self.code = code


def error_code(error, status=0):
    if isinstance(error, dict):
        code = error.get("code")
        if isinstance(code, str) and code in ERROR_CODES:
            return ERROR_CODES[code]
        if error.get("param") in ("model", "text", "text.format", "text.format.type"):
            return "model"
    return {401: "signin", 403: "permission", 408: "timeout", 429: "limit", 504: "timeout"}.get(
        status, "unavailable"
    )


def http_error(response):
    try:
        raw = response.read(MAX_BODY_BYTES + 1)
        if len(raw) > MAX_BODY_BYTES:
            return None
        body = json.loads(raw)
        if isinstance(body, dict):
            return body.get("error")
    except (ValueError, RecursionError):
        pass
    return None


def request(account, path, body, read):
    access = auth.token(account)
    headers = {
        "Authorization": "Bearer " + access,
        "Accept": "application/json" if body is None else "text/event-stream",
    }
    method, data = "GET", None
    if body is not None:
        method, data = "POST", json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"

    try:
        for attempt in range(2):
            with closing(http.client.HTTPSConnection(HOST, timeout=30)) as connection:
                connection.request(method, path, body=data, headers=headers)
                with closing(connection.getresponse()) as response:
                    if response.status == 200:
                        return read(response)
                    error = error_code(http_error(response), response.status)
                    if response.status != 401 or error != "signin" or attempt:
                        raise Problem(error)

            headers["Authorization"] = "Bearer " + auth.token(account, force=True)
    except TimeoutError:
        raise Problem("timeout") from None
    except (OSError, http.client.HTTPException):
        raise Problem("network") from None


def read_catalog(response):
    raw = response.read(MAX_BODY_BYTES + 1)
    if len(raw) > MAX_BODY_BYTES:
        raise Problem("unavailable")
    catalog = json.loads(raw)
    if not isinstance(catalog, dict) or not isinstance(catalog.get("models"), list):
        raise Problem("unavailable")
    models = {}
    for entry in catalog["models"]:
        if not isinstance(entry, dict) or entry.get("visibility") != "list":
            continue
        slug, label = entry.get("slug"), entry.get("display_name")
        if isinstance(slug, str) and isinstance(label, str):
            if 0 < len(slug) <= 128 and 0 < len(label) <= 100 and slug.isprintable() and label.isprintable():
                models.setdefault(slug, {"id": slug, "label": label})
    if not models:
        raise Problem("model")
    return list(models.values())


def models(account):
    try:
        return request(account, "/v1/models", None, read_catalog)
    except (ValueError, RecursionError):
        raise Problem("unavailable") from None


def events(response):
    data = []
    remaining = MAX_BODY_BYTES
    while line := response.readline(MAX_LINE_BYTES + 1):
        remaining -= len(line)
        if remaining < 0 or len(line) > MAX_LINE_BYTES:
            raise Problem("unavailable")
        line = line.rstrip(b"\r\n")
        if line.startswith(b"data:"):
            data.append(line[5:].removeprefix(b" "))
        elif not line and data:
            payload = b"\n".join(data)
            data.clear()
            if payload == b"[DONE]":
                return
            event = json.loads(payload)
            if not isinstance(event, dict):
                raise Problem("unavailable")
            yield event


def read_output(response):
    if response.getheader("Content-Type", "").split(";", 1)[0].strip().lower() != "text/event-stream":
        raise Problem("unavailable")

    parts = []
    size = 0
    for event in events(response):
        kind = event.get("type")
        if kind == "response.output_text.delta":
            delta = event.get("delta")
            if not isinstance(delta, str):
                raise Problem("unavailable")
            size += len(delta)
            if size > MAX_TEXT_CHARS:
                raise Problem("unavailable")
            parts.append(delta)
        elif kind == "response.completed":
            return "".join(parts)
        elif kind == "response.failed":
            result = event.get("response")
            raise Problem(error_code(result.get("error") if isinstance(result, dict) else None))
        elif kind == "error":
            raise Problem(error_code(event.get("error", event)))
        elif kind == "response.incomplete":
            raise Problem("unavailable")

    raise Problem("network")


def respond(account, model, instructions, messages, schema):
    if not model:
        model = models(account)[0]["id"]
    body = {"model": model, "instructions": instructions, "input": messages, "store": False, "stream": True}
    body["text"] = {"format": {"type": "json_schema", "name": "mandarin_turn", "strict": True, "schema": schema}}
    try:
        return json.loads(request(account, "/v1/responses", body, read_output))
    except (ValueError, RecursionError):
        raise Problem("unavailable") from None
