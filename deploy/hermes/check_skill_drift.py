"""Drift check: claude.ai master skills versus the Hermes copies.

Run (PowerShell, from the repo root):
    deploy\\hermes\\.venv\\Scripts\\python deploy\\hermes\\check_skill_drift.py

Exit codes: 0 clean, 1 drift (unified diff printed), 2 a file is missing or
the Hermes copy lacks its write-step markers.

claude.ai is the master. A Hermes copy equals the claude.ai text except for
one section, the Notion write step, which sits between the marker lines
``<!-- hermes-write-step:start -->`` and ``<!-- hermes-write-step:end -->``.
That section is ignored on both sides.

How the claude.ai side of the section is found, by anchor lines:
  * start anchor: walking up from the start marker in the Hermes copy, the
    nearest non-blank line that also appears verbatim in the claude.ai text;
  * end anchor: walking down from the end marker, the nearest non-blank line
    that appears verbatim in the claude.ai text after the start anchor.
Everything on the claude.ai side strictly between the two anchors is the
replaced text. Edits elsewhere in the file cannot move the anchors, and a
Hermes line between an anchor and its marker that claude.ai lacks is reported
as drift. Blank lines directly beside the section are not compared. If the
anchors cannot be found in the claude.ai text, that is reported as drift.
"""

import argparse
import difflib
import sys
from pathlib import Path

SKILLS = ("notion-quick-checkin-intake", "notion-tasks-intake")
START = "<!-- hermes-write-step:start -->"
END = "<!-- hermes-write-step:end -->"
DEFAULT_CLAUDE_DIR = Path(
    r"C:\Users\garrett.reynolds\.claude\skills\synced"
    r"\07468c73-cc78-4784-a71a-a54ca803222f_b4fcb9d7-eab3-43c4-bbb6-2a8d39b5ff26"
)
DEFAULT_HERMES_DIR = Path(__file__).resolve().parent / "skills" / "productivity"


class MissingInput(Exception):
    """A file is missing or a Hermes copy has no usable write-step markers."""


class AnchorsNotFound(Exception):
    """The claude.ai text has no anchors to locate the replaced section."""


def read_lines(path):
    if not path.is_file():
        raise MissingInput(f"missing file: {path}")
    return path.read_text(encoding="utf-8").splitlines()


def strip_write_step(claude, hermes, hermes_path):
    """Return (claude_lines, hermes_lines) with the write step removed."""
    if hermes.count(START) != 1 or hermes.count(END) != 1:
        raise MissingInput(f"{hermes_path}: need exactly one {START} and one {END}")
    start, end = hermes.index(START), hermes.index(END)
    if start > end:
        raise MissingInput(f"{hermes_path}: write-step markers are out of order")
    before, after = hermes[:start], hermes[end + 1:]

    claude_set = set(claude)
    start_anchor = next(
        (line for line in reversed(before) if line.strip() and line in claude_set), None
    )
    if start_anchor is None:
        raise AnchorsNotFound("no line before the write step also appears in claude.ai")
    claude_start = claude.index(start_anchor)
    end_anchor = next(
        (line for line in after if line.strip() and line in claude[claude_start + 1:]), None
    )
    if end_anchor is None:
        raise AnchorsNotFound("no line after the write step also appears in claude.ai")
    claude_end = claude.index(end_anchor, claude_start + 1)

    while before and not before[-1].strip():
        before.pop()
    while after and not after[0].strip():
        after.pop(0)
    return claude[:claude_start + 1] + claude[claude_end:], before + after


def check_skill(name, claude_dir, hermes_dir):
    """Return diff lines for one skill (empty when clean)."""
    claude_path = claude_dir / name / "SKILL.md"
    hermes_path = hermes_dir / name / "SKILL.md"
    claude, hermes = read_lines(claude_path), read_lines(hermes_path)
    try:
        claude, hermes = strip_write_step(claude, hermes, hermes_path)
    except AnchorsNotFound as error:
        return [f"{name}: cannot locate the write step in claude.ai: {error}"]
    return list(
        difflib.unified_diff(
            claude, hermes, fromfile=f"claude.ai/{name}", tofile=f"hermes/{name}", lineterm=""
        )
    )


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--claude-dir", type=Path, default=DEFAULT_CLAUDE_DIR,
                        help="folder holding <skill>/SKILL.md from claude.ai")
    parser.add_argument("--hermes-dir", type=Path, default=DEFAULT_HERMES_DIR,
                        help="folder holding <skill>/SKILL.md for Hermes")
    args = parser.parse_args(argv)

    drift = False
    for name in SKILLS:
        try:
            diff = check_skill(name, args.claude_dir, args.hermes_dir)
        except MissingInput as error:
            print(error, file=sys.stderr)
            return 2
        if diff:
            drift = True
            print("\n".join(diff))
        else:
            print(f"{name}: clean")
    return 1 if drift else 0


if __name__ == "__main__":
    sys.exit(main())
