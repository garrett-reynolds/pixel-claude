# Coding standards

What `/code-review`'s **Standards** axis checks this repo against.

wonderMakr does not write its own coding standards. Each section below **anchors** to a
published standard maintained by someone else, and adds a local rule only where a
wonderMakr constraint isn't covered by it. A reviewer can look any anchored rule up; you
inherit its maintenance rather than owning it.

**Nothing here is linter-enforced.** A survey of all 24 project repos on 2026-08-25 found
no `.eslintrc`, no `.prettierrc`, no `pyproject.toml` — no formatter or linter config of
any kind. `/code-review` is therefore the only thing enforcing any of this and cannot skip
a rule on the grounds that tooling covers it. Adopting the linter named in each anchor
below is strictly better than reviewing by hand; until that happens, this file is it.

## How to read a rule

- **Anchored** rules come from the named standard. Cite them as hard violations, naming
  the standard and the rule.
- **Local** rules are wonderMakr's own, and exist only where the anchor is silent. Each
  says why. Cite them as hard violations too — they are settled here.
- **Consensus** rules have no published standard behind them, only long-standing community
  practice. Raise them as judgement calls, never as blockers.

Delete any section for a language this project doesn't use.

---

## Every wonderMakr repo

Local, all of them — these are structural rules about repos, which no language standard
covers. Source: `docs/adr/0002-one-repo-structure-for-every-project.md` in the `wM AI Usage`
repo, and the `wonder-init` templates.

- **Firmware folders are named for the device's role**, never the board (`esp32_main/`) and
  never the iteration (`flute_note_debounce_timeout/`). The `.ino` filename matches its
  folder — Arduino requires it. This rule exists to kill one observed pattern: four
  directories holding one sketch, inside a git repo.
- **Build output is not committed.** The one exception is the binary currently running in
  a deployed installation, under `deploy/firmware-releases/<device-role>-YYYY-MM-DD.bin`.
- **No `Backup/` or `*.bak` of your own.** That is what git is for. TouchDesigner's own
  backups are gitignored separately.
- **No credentials in the repo.** Commit `config/config.example.*`; the real file is
  ignored.
- **Prices are in CAD and labelled** (`CAD $80`) wherever they appear — `BOM.csv`,
  `DECISIONS.md`, comments.
- **A directory exists only when something is in it.**
- **Setup instructions go in the README's Setup section.** There is no `SETUP.md`, and a
  new setup doc in a change is a finding.
- **The README is regenerated with `create-readme`, not patched by hand**, whenever
  purpose, setup, features, hardware, or quickstart change.

---

## Where this doesn't apply

- Vendor code, `node_modules/`, `vendor/`, and anything generated.
- Everything under `assets/` — delivered media, not code.
- **`app/touchdesigner/*.toe`.** The `.toe` is binary: it cannot be diffed, merged, or
  line-commented, so there is nothing for a review to read. `/code-review` should say so
  and move on rather than guess. (This repo has no TouchDesigner coding standard; 52 `.toe`
  files across 11 repos are currently unreviewable by any means.)
