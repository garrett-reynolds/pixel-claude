"""Tests for the watch_notion plugin, against a fake Notion server on localhost.

Run from deploy/hermes:  .venv\\Scripts\\python -m pytest tests
"""

import importlib.util
import json
import threading
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

import pytest

PLUGIN_INIT = Path(__file__).resolve().parents[1] / "plugins" / "watch_notion" / "__init__.py"
spec = importlib.util.spec_from_file_location("watch_notion", PLUGIN_INIT)
watch_notion = importlib.util.module_from_spec(spec)
spec.loader.exec_module(watch_notion)

QUICK_CHECKIN = "7b9f1bff-cf01-4fb1-8835-97e60bfc7954"
TASKS = "963795ad-3ce8-4e79-a189-917e244ea5ff"
TOKEN = "secret_test_token"


class FakeNotion:
    """Records requests and replies with a queued (status, body) or a default success."""

    def __init__(self):
        self.requests = []
        self.next_reply = None
        self.created_time = "2026-01-15T20:14:00.000Z"

        fake = self

        class Handler(BaseHTTPRequestHandler):
            def _handle(self):
                length = int(self.headers.get("Content-Length") or 0)
                raw = self.rfile.read(length) if length else b""
                fake.requests.append({
                    "method": self.command,
                    "path": self.path,
                    "headers": dict(self.headers),
                    "body": json.loads(raw) if raw else None,
                })
                status, body = fake.next_reply or fake._default_reply(self.command, self.path)
                payload = body if isinstance(body, bytes) else json.dumps(body).encode()
                self.send_response(status)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(payload)))
                self.end_headers()
                self.wfile.write(payload)

            do_GET = do_POST = _handle

            def log_message(self, *args):  # keep test output quiet
                pass

        self.server = HTTPServer(("127.0.0.1", 0), Handler)
        self.thread = threading.Thread(
            target=self.server.serve_forever, kwargs={"poll_interval": 0.02}, daemon=True)
        self.thread.start()

    @property
    def base_url(self):
        return f"http://127.0.0.1:{self.server.server_port}"

    def _default_reply(self, method, path):
        if method == "POST":
            return 200, {"id": "page-123", "url": "https://www.notion.so/page123",
                         "created_time": self.created_time}
        return 200, {"title": [{"plain_text": "Quick Check-in"}],
                     "properties": {"Moment": {"type": "title"}}}

    def close(self):
        self.server.shutdown()
        self.server.server_close()


@pytest.fixture
def fake():
    server = FakeNotion()
    yield server
    server.close()


def handlers_for(fake, token=TOKEN):
    client = watch_notion.NotionClient(lambda: token, base_url=fake.base_url)
    return watch_notion.make_handlers(client)


PROPS = {"Moment": {"title": [{"text": {"content": "Banana"}}]}}


@pytest.mark.parametrize("data_source_id", [QUICK_CHECKIN, TASKS])
def test_create_on_each_allowed_data_source(fake, data_source_id):
    _, create_page = handlers_for(fake)

    result = json.loads(create_page({"data_source_id": data_source_id, "properties": PROPS}))

    assert result["id"] == "page-123"
    assert result["url"] == "https://www.notion.so/page123"
    assert len(fake.requests) == 1
    request = fake.requests[0]
    assert request["method"] == "POST"
    assert request["path"] == "/v1/pages"
    assert request["headers"]["Authorization"] == f"Bearer {TOKEN}"
    assert request["headers"]["Notion-Version"] == "2025-09-03"
    assert request["body"] == {
        "parent": {"type": "data_source_id", "data_source_id": data_source_id},
        "properties": PROPS,
    }


def test_collection_prefix_and_undashed_id_are_accepted(fake):
    _, create_page = handlers_for(fake)

    create_page({"data_source_id": f"collection://{QUICK_CHECKIN}", "properties": PROPS})
    create_page({"data_source_id": TASKS.replace("-", "").upper(), "properties": PROPS})

    parents = [r["body"]["parent"]["data_source_id"] for r in fake.requests]
    assert parents == [QUICK_CHECKIN, TASKS]


@pytest.mark.parametrize("bad_id", [
    "00000000-0000-0000-0000-000000000000",
    "4dcb7d4e-de48-4fbf-85d3-5eea0df08314",  # the Quick Check-in database id, not its data source
    "", None, 42, "not-an-id", f"{QUICK_CHECKIN}/../x",
])
def test_refused_id_makes_no_request(fake, bad_id):
    fetch_schema, create_page = handlers_for(fake)

    created = json.loads(create_page({"data_source_id": bad_id, "properties": PROPS}))
    fetched = json.loads(fetch_schema({"data_source_id": bad_id}))

    assert "error" in created and "not allowed" in created["error"]
    assert "error" in fetched and "not allowed" in fetched["error"]
    assert fake.requests == []


def test_schema_fetch_on_allowed_id(fake):
    fetch_schema, _ = handlers_for(fake)

    result = json.loads(fetch_schema({"data_source_id": f"collection://{TASKS}"}))

    assert result["data_source_id"] == TASKS
    assert result["properties"] == {"Moment": {"type": "title"}}
    request = fake.requests[0]
    assert request["method"] == "GET"
    assert request["path"] == f"/v1/data_sources/{TASKS}"
    assert request["headers"]["Authorization"] == f"Bearer {TOKEN}"
    assert request["headers"]["Notion-Version"] == "2025-09-03"


@pytest.mark.parametrize("created_utc, expected", [
    ("2026-01-15T20:14:00.000Z", "3:14pm"),    # EST, UTC-5
    ("2026-01-15T04:30:00.000Z", "11:30pm"),   # crosses midnight backwards (previous day)
    ("2026-01-15T05:00:00.000Z", "12:00am"),   # exactly local midnight
    ("2026-01-15T17:05:00.000Z", "12:05pm"),   # local noon hour
    ("2026-07-15T03:05:00.000Z", "11:05pm"),   # EDT, UTC-4, crosses midnight
    ("2026-03-08T06:59:00.000Z", "1:59am"),    # last minute before spring-forward (EST)
    ("2026-03-08T07:00:00.000Z", "3:00am"),    # first minute after spring-forward (EDT)
    ("2026-11-01T05:30:00.000Z", "1:30am"),    # EDT, before fall-back
    ("2026-11-01T06:30:00.000Z", "1:30am"),    # EST, same wall time after fall-back
])
def test_logged_at_is_toronto_time(fake, created_utc, expected):
    fake.created_time = created_utc
    _, create_page = handlers_for(fake)

    result = json.loads(create_page({"data_source_id": QUICK_CHECKIN, "properties": PROPS}))

    assert result["logged_at"] == expected


def test_time_zone_failure_after_write_keeps_the_page_id(fake, monkeypatch):
    class NoTzData(KeyError):  # stands in for zoneinfo.ZoneInfoNotFoundError
        pass

    def broken_zone_info(name):
        raise NoTzData(name)

    monkeypatch.setattr(watch_notion, "ZoneInfo", broken_zone_info)
    _, create_page = handlers_for(fake)

    raw = create_page({"data_source_id": QUICK_CHECKIN, "properties": PROPS})

    result = json.loads(raw)
    assert "error" not in result
    assert result["id"] == "page-123"
    assert result["logged_at"] is None
    assert len(fake.requests) == 1


@pytest.mark.parametrize("status", [400, 401, 404, 429, 500, 503])
def test_notion_error_status_becomes_tool_error(fake, status):
    fake.next_reply = (status, {"object": "error", "message": "Something went wrong"})
    fetch_schema, create_page = handlers_for(fake)

    created = json.loads(create_page({"data_source_id": QUICK_CHECKIN, "properties": PROPS}))
    fetched = json.loads(fetch_schema({"data_source_id": QUICK_CHECKIN}))

    for result in (created, fetched):
        assert str(status) in result["error"]
        assert "Something went wrong" in result["error"]
        assert "id" not in result
        assert TOKEN not in result["error"]


def test_non_json_error_body_still_becomes_tool_error(fake):
    fake.next_reply = (502, b"<html>Bad gateway</html>")
    _, create_page = handlers_for(fake)

    result = json.loads(create_page({"data_source_id": TASKS, "properties": PROPS}))

    assert "502" in result["error"]


def test_network_error_becomes_tool_error():
    closed = HTTPServer(("127.0.0.1", 0), BaseHTTPRequestHandler)
    port = closed.server_port
    closed.server_close()  # nothing listens on this port now
    client = watch_notion.NotionClient(lambda: TOKEN, base_url=f"http://127.0.0.1:{port}")
    fetch_schema, create_page = watch_notion.make_handlers(client)

    created = json.loads(create_page({"data_source_id": TASKS, "properties": PROPS}))
    fetched = json.loads(fetch_schema({"data_source_id": TASKS}))

    assert "network error" in created["error"]
    assert "network error" in fetched["error"]


def test_missing_token_is_a_tool_error_and_makes_no_request(fake):
    _, create_page = handlers_for(fake, token=None)

    result = json.loads(create_page({"data_source_id": TASKS, "properties": PROPS}))

    assert "NOTION_API_KEY" in result["error"]
    assert fake.requests == []


@pytest.mark.parametrize("properties", [None, {}, [], "not json", 5])
def test_bad_properties_is_a_tool_error_and_makes_no_request(fake, properties):
    _, create_page = handlers_for(fake)

    result = json.loads(create_page({"data_source_id": TASKS, "properties": properties}))

    assert "properties" in result["error"]
    assert fake.requests == []


def test_properties_given_as_json_string_are_parsed(fake):
    _, create_page = handlers_for(fake)

    create_page({"data_source_id": TASKS, "properties": json.dumps(PROPS)})

    assert fake.requests[0]["body"]["properties"] == PROPS


def test_register_adds_two_tools_under_one_toolset():
    calls = []

    class Ctx:
        def register_tool(self, **kwargs):
            calls.append(kwargs)

    watch_notion.register(Ctx())

    assert [c["name"] for c in calls] == ["watch_notion_fetch_schema", "watch_notion_create_page"]
    assert {c["toolset"] for c in calls} == {"watch_notion"}
    for call in calls:
        assert call["schema"]["name"] == call["name"]
        assert callable(call["handler"])


# --- Hermes copy of notion-quick-checkin-intake -----------------------------

SKILL_DIR = Path(__file__).resolve().parents[1] / "skills" / "productivity"
# (skill folder, data source id, trigger phrase, marked write-step pairs)
SKILLS = [
    ("notion-quick-checkin-intake", QUICK_CHECKIN, "add to my log", 1),
    ("notion-tasks-intake", TASKS, "new task", 2),
]
SKILL_IDS = [name for name, *_ in SKILLS]


def skill_text(name):
    return (SKILL_DIR / name / "SKILL.md").read_text(encoding="utf-8")


@pytest.mark.parametrize("name, data_source_id, trigger, pairs", SKILLS, ids=SKILL_IDS)
def test_skill_has_marked_write_steps_using_plugin_tools(name, data_source_id, trigger, pairs):
    text = skill_text(name)

    assert text.count("<!-- hermes-write-step:start -->") == pairs
    assert text.count("<!-- hermes-write-step:end -->") == pairs
    start = text.index("<!-- hermes-write-step:start -->")
    end = text.rindex("<!-- hermes-write-step:end -->")
    marked = text[start:end]
    assert data_source_id in marked
    assert "watch_notion_fetch_schema" in marked and "watch_notion_create_page" in marked
    assert "collection://" not in text
    assert "notion-create-pages" not in text and "notion-fetch" not in text


@pytest.mark.parametrize("name, data_source_id, trigger, pairs", SKILLS, ids=SKILL_IDS)
def test_skill_description_is_trigger_first_and_within_limits(name, data_source_id, trigger, pairs):
    line = next(l for l in skill_text(name).splitlines() if l.startswith("description:"))
    description = line[len("description:"):].strip().strip('"')

    assert trigger in description[:55]
    assert len(description) <= 1024


@pytest.mark.parametrize("name, data_source_id, trigger, pairs", SKILLS, ids=SKILL_IDS)
def test_skill_failure_line_is_fixed(name, data_source_id, trigger, pairs):
    text = skill_text(name)

    assert "> Not saved: Notion error." in text
    assert "Write failed" not in text
