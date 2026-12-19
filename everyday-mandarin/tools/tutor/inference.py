import http.client
import json
from contextlib import closing
from itertools import chain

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
DIAGNOSTIC_FIELDS = {
    "code": ERROR_CODES.keys() | {
        "subscription_sharing_unsupported_capability", "invalid_request_error", "invalid_json_schema",
        "invalid_type", "invalid_value", "unsupported_value", "unknown_parameter", "unsupported_parameter",
        "missing_required_parameter", "server_error",
    },
    "type": {"invalid_request_error", "server_error", "rate_limit_error", "authentication_error", "permission_error"},
    "param": {
        "model", "input", "inputs", "input[0]", "input[0].role", "input[0].content", "input[0].type",
        "input.role", "role", "roles", "instructions", "store", "stream", "tools", "tool_choice",
        "text", "text.format", "text.format.type", "text.format.name", "text.format.strict", "text.format.schema",
        "text.format.schema.properties", "text.format.schema.required", "text.format.schema.additionalProperties",
    },
}


class Problem(Exception):
    def __init__(self, code: str, stage: str, error=None, *, status=None):
        super().__init__(code)
        self.code = code
        self.diagnostic = {"stage": stage}
        if isinstance(error, dict):
            for key, allowed in DIAGNOSTIC_FIELDS.items():
                value = error.get(key)
                if isinstance(value, str) and value in allowed:
                    self.diagnostic[key] = value
        self.set_status(status)

    def set_status(self, status):
        if type(status) is int and 100 <= status <= 599:
            self.diagnostic["http_status"] = status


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

    status = None
    try:
        for attempt in range(2):
            status = None
            with closing(http.client.HTTPSConnection(HOST, timeout=30)) as connection:
                connection.request(method, path, body=data, headers=headers)
                with closing(connection.getresponse()) as response:
                    status = response.status
                    if status == 200:
                        return read(response)
                    error = http_error(response)
                    code = error_code(error, status)
                    if status != 401 or code != "signin" or attempt:
                        raise Problem(code, "http", error)

            headers["Authorization"] = "Bearer " + auth.token(account, force=True)
    except Problem as failure:
        failure.set_status(status)
        raise
    except TimeoutError:
        raise Problem("timeout", "transport", status=status) from None
    except (OSError, http.client.HTTPException):
        raise Problem("network", "transport", status=status) from None


def read_catalog(response):
    raw = response.read(MAX_BODY_BYTES + 1)
    if len(raw) > MAX_BODY_BYTES:
        raise Problem("unavailable", "catalog")
    try:
        catalog = json.loads(raw)
    except (ValueError, RecursionError):
        raise Problem("unavailable", "catalog") from None
    if not isinstance(catalog, dict) or not isinstance(catalog.get("models"), list):
        raise Problem("unavailable", "catalog")
    models = {}
    for entry in catalog["models"]:
        if not isinstance(entry, dict) or entry.get("visibility") != "list":
            continue
        slug, label = entry.get("slug"), entry.get("display_name")
        if isinstance(slug, str) and isinstance(label, str):
            if 0 < len(slug) <= 128 and 0 < len(label) <= 100 and slug.isprintable() and label.isprintable():
                models.setdefault(slug, {"id": slug, "label": label})
    if not models:
        raise Problem("model", "catalog")
    return list(models.values())


def models(account):
    try:
        return request(account, "/v1/models", None, read_catalog)
    except (ValueError, RecursionError):
        raise Problem("unavailable", "companion_exception") from None


def stream_problem(reason, error=None):
    code = "network" if reason == "interrupted" else error_code(error)
    failure = Problem(code, "stream", error)
    failure.diagnostic["reason"] = reason
    if not isinstance(error, dict):
        return failure
    message = error.get("message")
    if isinstance(message, str):
        message = message.lower()
        for marker, hint in (
            ("user message", "user_message"), ("user input", "user_message"),
            ("schema", "schema"), ("text.format", "text_format"), ("response_format", "text_format"),
            ("unsupported model", "model"), ("model is not supported", "model"),
            ("authorization", "authorization"), ("permission", "authorization"),
            ("usage limit", "usage_limit"), ("rate limit", "rate_limit"), ("server error", "server_error"),
        ):
            if marker in message:
                failure.diagnostic["hint"] = hint
                break
    return failure


def incomplete_problem(result):
    error = result.get("error") if isinstance(result, dict) else None
    failure = stream_problem("incomplete", error)
    details = result.get("incomplete_details") if isinstance(result, dict) else None
    if isinstance(details, dict) and details.get("reason") in ("max_output_tokens", "content_filter"):
        failure.diagnostic["hint"] = details["reason"]
    return failure


def events(lines, remaining):
    data = []
    for line in lines:
        remaining -= len(line)
        if remaining < 0:
            raise stream_problem("stream_limit")
        if len(line) > MAX_LINE_BYTES:
            raise stream_problem("line_limit")
        line = line.rstrip(b"\r\n")
        if line.startswith(b"data:"):
            data.append(line[5:].removeprefix(b" "))
        elif not line and data:
            payload = b"\n".join(data)
            data.clear()
            if payload == b"[DONE]":
                return
            try:
                event = json.loads(payload)
            except (ValueError, RecursionError):
                raise stream_problem("invalid_event_json") from None
            if not isinstance(event, dict):
                raise stream_problem("invalid_event")
            yield event


def read_event_output(lines, remaining):
    parts = []
    size = 0
    for event in events(lines, remaining):
        kind = event.get("type")
        if kind == "response.output_text.delta":
            delta = event.get("delta")
            if not isinstance(delta, str):
                raise stream_problem("invalid_delta")
            size += len(delta)
            if size > MAX_TEXT_CHARS:
                raise stream_problem("text_limit")
            parts.append(delta)
        elif kind == "response.completed":
            return "".join(parts)
        elif kind == "response.failed":
            result = event.get("response")
            error = result.get("error") if isinstance(result, dict) else None
            raise stream_problem("failed", error)
        elif kind == "error":
            error = event.get("error", event)
            raise stream_problem("error", error)
        elif kind == "response.incomplete":
            raise incomplete_problem(event.get("response"))

    raise stream_problem("interrupted")


def unsupported_response(media):
    failure = Problem("invalid", "stream")
    failure.diagnostic.update(reason="content_type", media=media)
    return failure


def read_json_output(raw, media):
    try:
        result = json.loads(raw)
    except (ValueError, RecursionError):
        raise unsupported_response(media) from None
    if not isinstance(result, dict):
        raise unsupported_response(media)

    error = result.get("error")
    if result.get("object") == "response":
        status = result.get("status")
        if status == "failed":
            raise stream_problem("failed", error)
        if status == "incomplete":
            raise incomplete_problem(result)
        output = result.get("output")
    else:
        status, output = None, None
    if isinstance(error, dict):
        raise stream_problem("error", error)
    if error is not None or status != "completed" or not isinstance(output, list):
        raise unsupported_response(media)

    parts = []
    size = 0
    for item in output:
        if not isinstance(item, dict):
            raise unsupported_response(media)
        if item.get("type") != "message" or item.get("role") != "assistant":
            continue
        content = item.get("content")
        if item.get("status") != "completed" or not isinstance(content, list):
            raise unsupported_response(media)
        for part in content:
            if not isinstance(part, dict) or part.get("type") != "output_text" or not isinstance(part.get("text"), str):
                raise unsupported_response(media)
            text = part["text"]
            size += len(text)
            if size > MAX_TEXT_CHARS:
                raise stream_problem("text_limit")
            parts.append(text)
    if not parts:
        raise unsupported_response(media)
    return "".join(parts)


def read_output(response):
    content_type = response.getheader("Content-Type", "").split(";", 1)[0].strip().lower()
    media = {
        "": "missing", "text/event-stream": "event-stream", "application/json": "json",
        "text/html": "html", "application/xhtml+xml": "html",
    }.get(content_type, "other")
    remaining = MAX_BODY_BYTES
    lines = iter(lambda: response.readline(MAX_LINE_BYTES + 1), b"")
    for line in lines:
        if len(line) > remaining:
            raise stream_problem("stream_limit")
        content = line.lstrip(b" \t\r\n")
        if not content:
            if len(line) > MAX_LINE_BYTES:
                raise stream_problem("line_limit")
            remaining -= len(line)
            continue
        if content.startswith(b"{"):
            raw = line + response.read(remaining - len(line) + 1)
            if len(raw) > remaining:
                raise stream_problem("stream_limit")
            return read_json_output(raw, media)
        if not content.startswith(b"<") and (
            media == "event-stream" or line.startswith((b":", b"data:", b"event:", b"id:", b"retry:"))
        ):
            return read_event_output(chain((line,), lines), remaining)
        break
    else:
        if media == "event-stream":
            raise stream_problem("interrupted")
    raise unsupported_response(media)


def respond(account, model, instructions, messages, schema):
    if not model:
        model = models(account)[0]["id"]
    body = {"model": model, "instructions": instructions, "input": messages, "store": False, "stream": True}
    body["text"] = {"format": {"type": "json_schema", "name": "mandarin_turn", "strict": True, "schema": schema}}
    try:
        output = request(account, "/v1/responses", body, read_output)
    except (ValueError, RecursionError):
        raise Problem("unavailable", "companion_exception") from None
    try:
        return json.loads(output)
    except (ValueError, RecursionError):
        raise Problem("unavailable", "invalid_json", status=200) from None
