"""Drift check: claude.ai master skills versus the Hermes copies.

Run (PowerShell, from the repo root):
    deploy\\hermes\\.venv\\Scripts\\python deploy\\hermes\\check_skill_drift.py

Exit codes: 0 clean, 1 drift (unified diff printed), 2 a file is missing or
the Hermes copy lacks its write-step markers.

claude.ai is the master. A Hermes copy equals the claude.ai text except for
the Notion write step, which sits between the marker lines
``<!-- hermes-write-step:start -->`` and ``<!-- hermes-write-step:end -->``.
A copy may have several marked pairs. Those sections are ignored on both
sides; keep each pair tight, because nothing inside it is compared.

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
    """Return (claude_lines, hermes_lines) with every marked section removed."""
    starts = [i for i, line in enumerate(hermes) if line == START]
    ends = [i for i, line in enumerate(hermes) if line == END]
    if not starts or len(starts) != len(ends) or any(
        s >= e or (k + 1 < len(starts) and e >= starts[k + 1])
        for k, (s, e) in enumerate(zip(starts, ends))
    ):
        raise MissingInput(f"{hermes_path}: need matching, non-nested {START} / {END} pairs")

    claude_out, hermes_out = [], []
    claude_pos = hermes_pos = 0
    for start, end in zip(starts, ends):
        before = hermes[hermes_pos:start]
        start_anchor = next(
            (line for line in reversed(before) if line.strip() and line in claude[claude_pos:]), None
        )
        if start_anchor is None:
            raise AnchorsNotFound("no line before a write step also appears in claude.ai")
        claude_start = claude.index(start_anchor, claude_pos)
        after = hermes[end + 1:]
        end_anchor = next(
            (line for line in after if line.strip() and line in claude[claude_start + 1:]), None
        )
        if end_anchor is None:
            raise AnchorsNotFound("no line after a write step also appears in claude.ai")
        claude_end = claude.index(end_anchor, claude_start + 1)

        while before and not before[-1].strip():
            before.pop()
        if hermes_pos > 0:
            while before and not before[0].strip():
                before.pop(0)
        claude_out += claude[claude_pos:claude_start + 1]
        hermes_out += before
        claude_pos, hermes_pos = claude_end, end + 1
    tail = hermes[hermes_pos:]
    while tail and not tail[0].strip():
        tail.pop(0)
    return claude_out + claude[claude_pos:], hermes_out + tail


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
