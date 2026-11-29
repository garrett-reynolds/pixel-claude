"""Tests for the watch_tasks plugin, against a fake Brain Wrangler on localhost.

Run from deploy/hermes:  .venv\\Scripts\\python -m pytest tests
"""

import importlib.util
import json
import threading
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

import pytest

PLUGIN_INIT = Path(__file__).resolve().parents[1] / "plugins" / "watch_tasks" / "__init__.py"
spec = importlib.util.spec_from_file_location("watch_tasks", PLUGIN_INIT)
watch_tasks = importlib.util.module_from_spec(spec)
spec.loader.exec_module(watch_tasks)

KEY = "watch_test_key"


class FakeBrainWrangler:
    """Records requests and replies with a queued (status, body) or a default success."""

    def __init__(self):
        self.requests = []
        self.next_reply = None

    def reply(self, body):
        if self.next_reply is not None:
            reply, self.next_reply = self.next_reply, None
            return reply
        return 200, {"task": "created", "task_id": "t-1", "task_url": "https://tasks.example/#task=t-1"}


@pytest.fixture
def server():
    fake = FakeBrainWrangler()

    class Handler(BaseHTTPRequestHandler):
        def do_POST(self):
            raw = self.rfile.read(int(self.headers.get("Content-Length", 0)))
            body = json.loads(raw)
            fake.requests.append({
                "path": self.path,
                "auth": self.headers.get("Authorization"),
                "agent": self.headers.get("User-Agent"),
                "body": body,
            })
            status, data = fake.reply(body)
            payload = json.dumps(data).encode()
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)

        def log_message(self, *args):
            pass

    httpd = HTTPServer(("127.0.0.1", 0), Handler)
    thread = threading.Thread(target=httpd.serve_forever, daemon=True)
    thread.start()
    fake.url = f"http://127.0.0.1:{httpd.server_port}"
    yield fake
    httpd.shutdown()


def handler_for(server, key=KEY, **kwargs):
    return watch_tasks.make_handler(watch_tasks.BrainWranglerClient(lambda: key, base_url=server.url, **kwargs))


def test_add_sends_title_and_key_to_the_watch_route(server):
    result = json.loads(handler_for(server)({"title": "  Call the dentist "}))
    assert result == {"task_id": "t-1", "url": "https://tasks.example/#task=t-1"}
    [request] = server.requests
    assert request["path"] == "/api/watch/task"
    assert request["auth"] == "Bearer " + KEY
    # Cloudflare refuses the default Python-urllib client name with 403 (error code 1010).
    assert request["agent"] == "hermes-watch-tasks/0.1"
    assert set(request["body"]) == {"request_id", "title"}
    assert request["body"]["title"] == "Call the dentist"
    assert request["body"]["request_id"].startswith("watch-")


def test_each_call_gets_a_new_request_id(server):
    add = handler_for(server)
    add({"title": "Buy tape"})
    add({"title": "Book the car in"})
    ids = [r["body"]["request_id"] for r in server.requests]
    assert len(set(ids)) == 2


def test_missing_key_saves_nothing(server):
    result = json.loads(handler_for(server, key=None)({"title": "Buy tape"}))
    assert "BRAIN_WRANGLER_WATCH_KEY is not set" in result["error"]
    assert server.requests == []


@pytest.mark.parametrize("args", [{}, {"title": ""}, {"title": "   "}, {"title": 5}, {"title": "x" * 10001}])
def test_bad_title_is_refused_without_a_request(server, args):
    assert "error" in json.loads(handler_for(server)(args))
    assert server.requests == []


def test_http_error_is_an_error_result(server):
    server.next_reply = (401, {"detail": "Send the watch key as a Bearer token."})
    result = json.loads(handler_for(server)({"title": "Buy tape"}))
    assert result == {"error": "Brain Wrangler returned HTTP 401: Send the watch key as a Bearer token."}


def test_reply_without_task_id_is_an_error(server):
    server.next_reply = (200, {"task": "created"})
    assert "unexpected response" in json.loads(handler_for(server)({"title": "Buy tape"}))["error"]


def test_network_failure_retries_once_with_the_same_request_id():
    calls = []

    def flaky(url, headers, body):
        calls.append(json.loads(body))
        if len(calls) == 1:
            raise TimeoutError()
        return 200, json.dumps({"task": "created", "task_id": "t-9", "task_url": None}).encode()

    add = watch_tasks.make_handler(watch_tasks.BrainWranglerClient(lambda: KEY, transport=flaky))
    assert json.loads(add({"title": "Buy tape"})) == {"task_id": "t-9", "url": None}
    assert len(calls) == 2 and calls[0] == calls[1]


def test_two_network_failures_are_an_error():
    def down(url, headers, body):
        raise ConnectionRefusedError()

    add = watch_tasks.make_handler(watch_tasks.BrainWranglerClient(lambda: KEY, transport=down))
    assert json.loads(add({"title": "Buy tape"})) == {"error": "Brain Wrangler network error: ConnectionRefusedError"}


def test_register_adds_one_tool():
    registered = []

    class Ctx:
        def register_tool(self, **kwargs):
            registered.append(kwargs)

    watch_tasks.register(Ctx())
    assert [r["name"] for r in registered] == ["watch_tasks_add"]
    assert registered[0]["toolset"] == "watch_tasks"
    assert registered[0]["schema"]["parameters"]["required"] == ["title"]
