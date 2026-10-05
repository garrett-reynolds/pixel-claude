"""Tests for check_skill_drift.py, using small sample skill pairs in temp folders."""

import importlib.util
from pathlib import Path

import pytest

SCRIPT = Path(__file__).resolve().parents[1] / "check_skill_drift.py"
spec = importlib.util.spec_from_file_location("check_skill_drift", SCRIPT)
drift = importlib.util.module_from_spec(spec)
spec.loader.exec_module(drift)

CLAUDE_TEXT = """---
name: sample
description: "Logs things."
---

## Target

- Database: `abc`
- Data source: `collection://123`

**Fetch the data source before the first write.**

## Fields

| Field | Type |
|---|---|
| `Moment` | title |
"""

HERMES_TEXT = """---
name: sample
description: "Logs things."
---

## Target

- Database: `abc`
<!-- hermes-write-step:start -->
- Data source: `123`

**Call `watch_notion_fetch_schema` before the first write.**
<!-- hermes-write-step:end -->

## Fields

| Field | Type |
|---|---|
| `Moment` | title |
"""


def write_pair(root, claude=CLAUDE_TEXT, hermes=HERMES_TEXT):
    claude_dir, hermes_dir = root / "claude", root / "hermes"
    for name in drift.SKILLS:
        for folder, text in ((claude_dir, claude), (hermes_dir, hermes)):
            if text is not None:
                (folder / name).mkdir(parents=True, exist_ok=True)
                (folder / name / "SKILL.md").write_text(text, encoding="utf-8")
    return ["--claude-dir", str(claude_dir), "--hermes-dir", str(hermes_dir)]


def test_identical_outside_write_step_exits_0(tmp_path, capsys):
    assert drift.main(write_pair(tmp_path)) == 0
    assert "clean" in capsys.readouterr().out


def test_change_outside_write_step_exits_1_and_shows_the_line(tmp_path, capsys):
    changed = HERMES_TEXT.replace("| `Moment` | title |", "| `Moment` | text |")
    assert drift.main(write_pair(tmp_path, hermes=changed)) == 1
    out = capsys.readouterr().out
    assert "-| `Moment` | title |" in out
    assert "+| `Moment` | text |" in out


def test_change_inside_write_step_only_exits_0(tmp_path):
    changed = HERMES_TEXT.replace("`123`", "`999`").replace("Call `watch_notion_fetch_schema`", "Do the other thing")
    assert drift.main(write_pair(tmp_path, hermes=changed)) == 0


def test_claude_edit_inside_replaced_text_is_ignored(tmp_path):
    changed = CLAUDE_TEXT.replace("collection://123", "collection://456")
    assert drift.main(write_pair(tmp_path, claude=changed)) == 0


def test_change_in_claude_outside_write_step_exits_1(tmp_path, capsys):
    changed = CLAUDE_TEXT.replace('"Logs things."', '"Logs more things."')
    assert drift.main(write_pair(tmp_path, claude=changed)) == 1
    assert "Logs more things." in capsys.readouterr().out


def test_hermes_line_added_beside_the_markers_is_drift(tmp_path, capsys):
    changed = HERMES_TEXT.replace("<!-- hermes-write-step:start -->", "- Extra line\n<!-- hermes-write-step:start -->")
    assert drift.main(write_pair(tmp_path, hermes=changed)) == 1
    assert "+- Extra line" in capsys.readouterr().out


def test_missing_hermes_file_exits_2(tmp_path, capsys):
    args = write_pair(tmp_path, hermes=None)
    assert drift.main(args) == 2
    assert "missing file" in capsys.readouterr().err


def test_missing_claude_file_exits_2(tmp_path):
    assert drift.main(write_pair(tmp_path, claude=None)) == 2


def test_hermes_copy_without_markers_exits_2(tmp_path):
    unmarked = HERMES_TEXT.replace("<!-- hermes-write-step:start -->\n", "")
    assert drift.main(write_pair(tmp_path, hermes=unmarked)) == 2


def test_two_marked_pairs_are_ignored_and_text_between_is_compared(tmp_path, capsys):
    claude = "\n".join(["# T", "## A", "old a", "## B", "keep b", "## C", "old c", "## D", "end"]) + "\n"
    hermes = "\n".join([
        "# T", "## A", "<!-- hermes-write-step:start -->", "new a", "<!-- hermes-write-step:end -->",
        "## B", "keep b", "## C", "<!-- hermes-write-step:start -->", "new c",
        "<!-- hermes-write-step:end -->", "## D", "end",
    ]) + "\n"
    assert drift.main(write_pair(tmp_path, claude=claude, hermes=hermes)) == 0
    drifted = hermes.replace("keep b", "changed b")
    assert drift.main(write_pair(tmp_path, claude=claude, hermes=drifted)) == 1
    assert "+changed b" in capsys.readouterr().out

