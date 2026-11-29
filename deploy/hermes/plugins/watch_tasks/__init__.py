"""watch_tasks: Hermes plugin that saves Pixel Watch tasks to the Brain Wrangler.

One tool, ``watch_tasks_add``: it sends one cleaned task title to
``POST https://tasks.brainbutbetter.com/api/watch/task`` with the watch key.
The Brain Wrangler saves it title only, Unsorted; its own sort sets group,
project and dates later.

Plugin API relied on (Hermes v0.21.3 source; re-check against the installed version at deploy):
  - A directory plugin is plugin.yaml + __init__.py exposing ``register(ctx)``.
    hermes_cli/plugins.py:5-8
  - Default ``kind: standalone`` loads only if listed in ``plugins.enabled``.
    hermes_cli/plugins_manifest.py:334-338, hermes_cli/plugins_discovery.py:220-223
  - ``ctx.register_tool(name, toolset, schema, handler, ...)``.
    hermes_cli/plugins.py:460-464; example call plugins/spotify/__init__.py:31
  - Schema is ``{"name", "description", "parameters": {JSON schema}}``.
  - Handler is ``handler(args: dict, **kwargs) -> str`` returning JSON text.
  - Error body shape is ``{"error": "<message>"}``. tools/registry.py:999-1002

Only the standard library is used, so the plugin needs nothing from the Hermes venv.

The key is read from ``os.environ`` (``BRAIN_WRANGLER_WATCH_KEY``), right for a
single-profile install such as the VPS.

A retry never doubles a task: each tool call makes one request id, and the plugin
retries a network failure once with that same id. The Brain Wrangler returns the
first result for a repeated id and writes nothing.
"""

from __future__ import annotations

import json
import os
import urllib.error
import urllib.request
import uuid
from typing import Any, Callable

TOOLSET = "watch_tasks"
BASE_URL = "https://tasks.brainbutbetter.com"
ROUTE = "/api/watch/task"
KEY_ENV = "BRAIN_WRANGLER_WATCH_KEY"
REQUEST_TIMEOUT_SECONDS = 20
MAX_TITLE = 10000
# Cloudflare in front of the Brain Wrangler refuses the default "Python-urllib/3.x" client name
# with HTTP 403, "error code: 1010" (seen 2026-11-26). A named client gets through.
USER_AGENT = "hermes-watch-tasks/0.1"

Transport = Callable[[str, dict, bytes], tuple[int, bytes]]


class TaskSaveError(Exception):
    """A failure that becomes a tool error result. The message is safe to show the model."""


def _error(message: str) -> str:
    return json.dumps({"error": message}, ensure_ascii=False)


def _urllib_transport(url: str, headers: dict, body: bytes) -> tuple[int, bytes]:
    """Default transport: POST. Returns (status, body) for any HTTP status; raises on network failure."""
    request = urllib.request.Request(url, data=body, headers=headers, method="POST")
    try:
        with urllib.request.urlopen(request, timeout=REQUEST_TIMEOUT_SECONDS) as response:
            return response.status, response.read()
    except urllib.error.HTTPError as err:
        return err.code, err.read()


class BrainWranglerClient:
    """Sends one task to the watch route. ``transport``, ``base_url`` and ``new_id`` are injectable for tests."""

    def __init__(
        self,
        key_provider: Callable[[], str | None],
        base_url: str = BASE_URL,
        transport: Transport = _urllib_transport,
        new_id: Callable[[], str] = lambda: "watch-" + uuid.uuid4().hex,
    ) -> None:
        self._key_provider = key_provider
        self._base_url = base_url.rstrip("/")
        self._transport = transport
        self._new_id = new_id

    def add_task(self, title: str) -> dict:
        key = self._key_provider()
        if not key:
            raise TaskSaveError(f"{KEY_ENV} is not set")
        headers = {
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
            "User-Agent": USER_AGENT,
        }
        body = json.dumps({"request_id": self._new_id(), "title": title}).encode("utf-8")
        url = self._base_url + ROUTE
        for attempt in (1, 2):
            try:
                status, raw = self._transport(url, headers, body)
                break
            except (OSError, TimeoutError) as err:  # urllib.error.URLError is an OSError
                if attempt == 2:
                    raise TaskSaveError(f"Brain Wrangler network error: {type(err).__name__}") from err
        try:
            data = json.loads(raw.decode("utf-8")) if raw else {}
        except (UnicodeDecodeError, json.JSONDecodeError):
            data = {}
        if not 200 <= status < 300:
            detail = data.get("detail") if isinstance(data, dict) else None
            raise TaskSaveError(f"Brain Wrangler returned HTTP {status}: {detail or 'no detail'}")
        if not isinstance(data, dict) or not data.get("task_id"):
            raise TaskSaveError("Brain Wrangler returned an unexpected response")
        return data


def make_handler(client: BrainWranglerClient) -> Callable[..., str]:
    """Build the ``watch_tasks_add`` handler bound to ``client``."""

    def add(args: dict, **_kwargs: Any) -> str:
        title = args.get("title")
        if not isinstance(title, str) or not title.strip():
            return _error("title must be non-empty text")
        title = title.strip()
        if len(title) > MAX_TITLE:
            return _error(f"title must be at most {MAX_TITLE} characters")
        try:
            data = client.add_task(title)
        except TaskSaveError as err:
            return _error(str(err))
        return json.dumps({"task_id": data["task_id"], "url": data.get("task_url")}, ensure_ascii=False)

    return add


ADD_SCHEMA = {
    "name": "watch_tasks_add",
    "description": "Save one new task, title only, to Gaz's task list (the Brain Wrangler). "
                   "One call per task. Returns task_id and url. An error result means nothing was saved. "
                   "Do not retry: the tool already retries a network failure once.",
    "parameters": {
        "type": "object",
        "properties": {
            "title": {
                "type": "string",
                "description": "The task in Gaz's own words, trigger words removed, first letter capitalised.",
            },
        },
        "required": ["title"],
    },
}


def _key_from_env() -> str | None:
    return os.environ.get(KEY_ENV)


def register(ctx) -> None:
    """Called once by the Hermes plugin loader."""
    ctx.register_tool(name=ADD_SCHEMA["name"], toolset=TOOLSET, schema=ADD_SCHEMA,
                      handler=make_handler(BrainWranglerClient(_key_from_env)))
