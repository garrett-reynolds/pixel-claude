"""watch_notion: Hermes plugin that lets the agent write to two Notion data sources.

Plugin API relied on (Hermes v0.21.3 source; re-check against v0.21.5 at deploy):
  - A directory plugin is plugin.yaml + __init__.py exposing ``register(ctx)``.
    hermes_cli/plugins.py:5-8
  - Default ``kind: standalone`` loads only if listed in ``plugins.enabled``.
    hermes_cli/plugins_manifest.py:334-338, hermes_cli/plugins_discovery.py:220-223
  - ``ctx.register_tool(name, toolset, schema, handler, ...)``.
    hermes_cli/plugins.py:460-464; example call plugins/spotify/__init__.py:31
  - Schema is ``{"name", "description", "parameters": {JSON schema}}``.
    plugins/spotify/tools.py:288-289
  - Handler is ``handler(args: dict, **kwargs) -> str`` returning JSON text; an
    uncaught exception is turned into an error result by the registry.
    tools/registry.py:874-898, plugins/spotify/tools.py:203
  - Error body shape is ``{"error": "<message>"}``. tools/registry.py:999-1002

Only the standard library is used, so the plugin needs nothing from the Hermes venv.

The token is read straight from ``os.environ`` (``NOTION_API_KEY``). That is right for a
single-profile install such as the VPS. Under Hermes profile multiplexing, secrets come from
``set_secret_scope`` and ``os.environ`` is not reloaded (gateway/run.py:1567-1574), so a
multi-profile host would need Hermes's ``get_secret`` here instead.
"""

from __future__ import annotations

import json
import os
import re
import urllib.error
import urllib.request
from datetime import datetime
from typing import Any, Callable
from zoneinfo import ZoneInfo

TOOLSET = "watch_notion"

NOTION_BASE_URL = "https://api.notion.com"
# data_source_id parents and GET /v1/data_sources/{id} arrive in 2025-09-03.
# https://developers.notion.com/docs/upgrade-guide-2025-09-03
NOTION_VERSION = "2025-09-03"
TOKEN_ENV = "NOTION_API_KEY"
TIMEZONE = "America/Toronto"
REQUEST_TIMEOUT_SECONDS = 20

# The only data sources this plugin may touch (from the claude.ai skills
# notion-quick-checkin-intake and notion-tasks-intake, `collection://` prefix dropped).
ALLOWED_DATA_SOURCES = {
    "7b9f1bff-cf01-4fb1-8835-97e60bfc7954": "Quick Check-in",
    "963795ad-3ce8-4e79-a189-917e244ea5ff": "Tasks",
}

_COLLECTION_PREFIX = "collection://"
_HEX_ID = re.compile(r"^[0-9a-f]{32}$")


class NotionError(Exception):
    """A failure that becomes a tool error result. The message is safe to show the model."""


# ---------------------------------------------------------------------------
# Result helpers (same JSON shapes as tools.registry.tool_error / tool_result)
# ---------------------------------------------------------------------------

def _error(message: str) -> str:
    return json.dumps({"error": message}, ensure_ascii=False)


def _result(data: dict) -> str:
    return json.dumps(data, ensure_ascii=False)


# ---------------------------------------------------------------------------
# Pure helpers
# ---------------------------------------------------------------------------

def normalize_data_source_id(raw: Any) -> str | None:
    """Return the dashed lowercase id if ``raw`` names an allowed data source, else None."""
    if not isinstance(raw, str):
        return None
    value = raw.strip().lower()
    if value.startswith(_COLLECTION_PREFIX):
        value = value[len(_COLLECTION_PREFIX):]
    compact = value.replace("-", "")
    if not _HEX_ID.match(compact):
        return None
    dashed = f"{compact[:8]}-{compact[8:12]}-{compact[12:16]}-{compact[16:20]}-{compact[20:]}"
    return dashed if dashed in ALLOWED_DATA_SOURCES else None


def format_logged_at(created_time: str) -> str:
    """Convert a Notion ISO-8601 UTC time to America/Toronto, formatted like "3:14pm"."""
    moment = datetime.fromisoformat(created_time.replace("Z", "+00:00"))
    local = moment.astimezone(ZoneInfo(TIMEZONE))
    hour = local.hour % 12 or 12
    suffix = "am" if local.hour < 12 else "pm"
    return f"{hour}:{local.minute:02d}{suffix}"


# ---------------------------------------------------------------------------
# HTTP layer
# ---------------------------------------------------------------------------

def _urllib_transport(method: str, url: str, headers: dict, body: bytes | None) -> tuple[int, bytes]:
    """Default transport. Returns (status, body) for any HTTP status; raises on network failure."""
    request = urllib.request.Request(url, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=REQUEST_TIMEOUT_SECONDS) as response:
            return response.status, response.read()
    except urllib.error.HTTPError as err:
        return err.code, err.read()


class NotionClient:
    """Minimal Notion REST client. ``transport`` and ``base_url`` are injectable for tests."""

    def __init__(
        self,
        token_provider: Callable[[], str | None],
        base_url: str = NOTION_BASE_URL,
        transport: Callable[[str, str, dict, bytes | None], tuple[int, bytes]] = _urllib_transport,
    ) -> None:
        self._token_provider = token_provider
        self._base_url = base_url.rstrip("/")
        self._transport = transport

    def request(self, method: str, path: str, payload: dict | None = None) -> dict:
        token = self._token_provider()
        if not token:
            raise NotionError(f"{TOKEN_ENV} is not set")
        headers = {
            "Authorization": f"Bearer {token}",
            "Notion-Version": NOTION_VERSION,
            "Content-Type": "application/json",
        }
        body = json.dumps(payload).encode("utf-8") if payload is not None else None
        try:
            status, raw = self._transport(method, f"{self._base_url}{path}", headers, body)
        except (OSError, TimeoutError) as err:  # urllib.error.URLError is an OSError
            raise NotionError(f"Notion network error: {type(err).__name__}") from err
        try:
            data = json.loads(raw.decode("utf-8")) if raw else {}
        except (UnicodeDecodeError, json.JSONDecodeError):
            data = {}
        if not 200 <= status < 300:
            detail = data.get("message") if isinstance(data, dict) else None
            raise NotionError(f"Notion returned HTTP {status}: {detail or 'no detail'}")
        if not isinstance(data, dict):
            raise NotionError("Notion returned an unexpected response")
        return data


# ---------------------------------------------------------------------------
# Tool handlers
# ---------------------------------------------------------------------------

def _refusal() -> str:
    allowed = ", ".join(f"{name} ({ds_id})" for ds_id, name in ALLOWED_DATA_SOURCES.items())
    return _error(f"data_source_id is not allowed. Allowed data sources: {allowed}")


def make_handlers(client: NotionClient) -> tuple[Callable[..., str], Callable[..., str]]:
    """Build (fetch_schema, create_page) handlers bound to ``client``."""

    def fetch_schema(args: dict, **_kwargs) -> str:
        data_source_id = normalize_data_source_id(args.get("data_source_id"))
        if data_source_id is None:
            return _refusal()
        try:
            data = client.request("GET", f"/v1/data_sources/{data_source_id}")
        except NotionError as err:
            return _error(str(err))
        return _result({
            "data_source_id": data_source_id,
            "title": data.get("title"),
            "properties": data.get("properties"),
        })

    def create_page(args: dict, **_kwargs) -> str:
        data_source_id = normalize_data_source_id(args.get("data_source_id"))
        if data_source_id is None:
            return _refusal()
        properties = args.get("properties")
        if isinstance(properties, str):
            try:
                properties = json.loads(properties)
            except json.JSONDecodeError:
                properties = None
        if not isinstance(properties, dict) or not properties:
            return _error("properties must be a non-empty object of Notion property values")
        payload = {
            "parent": {"type": "data_source_id", "data_source_id": data_source_id},
            "properties": properties,
        }
        try:
            page = client.request("POST", "/v1/pages", payload)
        except NotionError as err:
            return _error(str(err))
        created_time = page.get("created_time")
        try:
            logged_at = format_logged_at(created_time) if created_time else None
        except Exception:  # noqa: BLE001 - the row is already written; never turn that into an error
            # e.g. ZoneInfoNotFoundError (a KeyError) on a host without tz data.
            logged_at = None
        return _result({"id": page.get("id"), "url": page.get("url"), "logged_at": logged_at})

    return fetch_schema, create_page


# ---------------------------------------------------------------------------
# Registration
# ---------------------------------------------------------------------------

_DATA_SOURCE_ID_SCHEMA = {
    "type": "string",
    "description": "Notion data source id (the id after collection:// in the skill). "
                   "Only the Quick Check-in and Tasks data sources are accepted.",
}

FETCH_SCHEMA = {
    "name": "watch_notion_fetch_schema",
    "description": "Fetch the current schema (property names, types, select options) of the "
                   "Quick Check-in or Tasks Notion data source. Call before the first write in a conversation.",
    "parameters": {
        "type": "object",
        "properties": {"data_source_id": _DATA_SOURCE_ID_SCHEMA},
        "required": ["data_source_id"],
    },
}

CREATE_SCHEMA = {
    "name": "watch_notion_create_page",
    "description": "Create one row (page) in the Quick Check-in or Tasks Notion data source. "
                   "Returns the page id, url and logged_at, the time the row was created in "
                   "America/Toronto (for example 3:14pm). An error result means nothing was saved.",
    "parameters": {
        "type": "object",
        "properties": {
            "data_source_id": _DATA_SOURCE_ID_SCHEMA,
            "properties": {
                "type": "object",
                "description": "Notion API property values keyed by property name, "
                               "for example {\"Moment\": {\"title\": [{\"text\": {\"content\": \"Banana\"}}]}}.",
            },
        },
        "required": ["data_source_id", "properties"],
    },
}


def _token_from_env() -> str | None:
    return os.environ.get(TOKEN_ENV)


def register(ctx) -> None:
    """Called once by the Hermes plugin loader."""
    fetch_schema, create_page = make_handlers(NotionClient(_token_from_env))
    ctx.register_tool(name=FETCH_SCHEMA["name"], toolset=TOOLSET, schema=FETCH_SCHEMA,
                      handler=fetch_schema)
    ctx.register_tool(name=CREATE_SCHEMA["name"], toolset=TOOLSET, schema=CREATE_SCHEMA,
                      handler=create_page)
