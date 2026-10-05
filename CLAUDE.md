# CLAUDE.md

A Pixel Watch app to interact with Claude. Personal build, no client.

**Repo kind:** personal build — informational; it forbids nothing.

## Decision logging

Mode: **General** — set once, never asked again.
See the `decision-log` skill for entry formats.

## Where things go

Agents and humans both get this wrong without a rule, so here it is.

| Content | Goes in |
| --- | --- |
| What this is, how to set it up, how to run it, show-day procedure, troubleshooting | `README.md` |
| Dated log of parts, drivers, libraries, fabrication methods chosen | `DECISIONS.md` |
| Where the project stands and what's next | `NEXT_STEPS.md` |
| How code in this repo must be written | `CODING_STANDARDS.md` |
| Domain vocabulary — what our terms mean | `CONTEXT.md` |
| Architectural decisions only (rare) | `docs/adr/NNNN-slug.md` |
| How agents read this repo — tracker, labels, domain docs | `docs/agents/` |
| Filed issues | GitHub Issues (`gh`) |
| Agent working material — specs, issue drafts | `.scratch/` (gitignored) |

There is **no `SETUP.md`**. Toolchain versions, driver installs, flashing procedure and
gotchas go in the README's Setup section. One document, one place to look.

### DECISIONS.md vs docs/adr/

- *"We picked the VL53L1X over the HC-SR04 because…"* → **`DECISIONS.md`**
- *"The Pi owns state; the ESP32s are dumb renderers"* → **an ADR**

ADRs are for decisions that are hard to reverse, surprising without context, and the result
of a real trade-off. Most projects have zero. **Part selection is never an ADR.**

### NEXT_STEPS.md vs .scratch/

`NEXT_STEPS.md` is the human-facing roadmap. `.scratch/` is disposable per-feature agent
material and is gitignored. `.scratch/` never becomes the roadmap.

## Module layouts

Only the modules this project actually uses exist. **Add a new one with
`/wonder-init add <module>`** so it lands in the same shape it would have on day one. If
you are creating one by hand, match these exactly:

| Module | Layout |
| --- | --- |
| `firmware/` | `firmware/<device-role>/<device-role>.ino`, shared code in `firmware/lib/` |
| `app/` | `app/web/`, `app/touchdesigner/`, `app/unity/`, `app/processing/` — one per runtime |
| `hardware/` | `BOM.csv` plus `wiring/`, `schematic/`, `pcb/`, `cad/`, `fab/`, `datasheets/` |
| `assets/` | delivered media only — images, video, audio, fonts |
| `manuals/` | client-facing training manuals |
| `db/` | schema, migrations, seed data |
| `deploy/` | provisioning scripts, plus `deploy/firmware-releases/` |

### firmware/ — name the role, never the iteration

`firmware/door_master/door_master.ino`. The folder is named for **what the device does**.
Never `firmware/esp32_main/` (breaks when the board changes) and never
`firmware/flute_note_debounce_timeout/` (that is version control by folder name — it goes
in a commit).

Arduino requires the sketch file to match its folder name. That constraint is why this
rule exists rather than being a preference.

### app/touchdesigner/ — binary, never merge

The `.toe` is committed and lives at `app/touchdesigner/<project>.toe`. It is **binary**:
it cannot be diffed or merged, so two people editing it in parallel will lose work.
Coordinate before opening it. TouchDesigner writes its own `Backup/` folders — those are
gitignored, deliberately.

### deploy/firmware-releases/ — the exception to ignoring build output

Build output is gitignored. The single exception is the binary **currently running in a
deployed installation**, committed here with the date it was flashed. The reason is
operational: when a piece is in a mall and the machine that can rebuild it is 400km away,
you want the known-good binary, not a toolchain.

## Directory conventions

- Create a directory only when there is something to put in it.
- **No `Backup/` directories** of your own. That is what git is for. (TouchDesigner's are
  its own and are ignored.)
- `config/` — commit a `config.example.*`, never real credentials.

## Working with other people

Trunk-based. Everyone commits to `main`; there are no long-lived branches.

- **Pull before you push.** `git pull --rebase`, then `git push`. A merge commit for a
  two-line doc edit is noise; rebasing keeps the history readable.
- **Claim work before starting it.** `gh issue edit <n> --add-assignee @me`. An assignee is
  the signal that someone is already on it — `/wayfinder` skips assigned issues when it
  picks the next ticket, and so should you.
- **Say so before you open a binary.** `app/touchdesigner/*.toe`, CAD and `.psd` files
  cannot be merged: two people editing in parallel means one of them loses the work. Git
  cannot warn you about it. Telling the other person is the only lock that exists.
- **`.scratch/` is yours alone.** It is gitignored, so nothing in it reaches anyone else.
  Anything a teammate needs to see gets promoted to a GitHub issue.
- **The root docs are shared files.** `NEXT_STEPS.md`, `DECISIONS.md` and `README.md` are
  edited by everyone, so pull first and keep each edit small. `DECISIONS.md` is append-only
  by date, which makes its conflicts trivial — never reorder or rewrite old entries.

Branch and open a PR only when a change is big enough to be worth reviewing before it
lands. That is the exception, not the workflow.

## Agent skills

### Issue tracker

GitHub Issues, driven with `gh`. See `docs/agents/issue-tracker.md`.

### Triage labels

The five canonical roles, each label string equal to its name. Create them once per repo —
the command is in `docs/agents/triage-labels.md`, along with the `wayfinder:*` labels.

### Domain docs

Single-context: `CONTEXT.md` and `docs/adr/` at the repo root. If either doesn't exist,
proceed silently — they're created lazily when a term or decision actually resolves. See
`docs/agents/domain.md`.

**`docs/agents/` is identical in every wonderMakr repo and is never regenerated.** Do not
run `/setup-matt-pocock-skills` here — it would re-ask conventions that are already settled
company-wide and fork them.

### /wayfinder and /code-review

Both ship in `mattpocock-skills@claude-plugins-official`, not in `wonder-skills`. They read
the `docs/agents/` files above, so they work in this repo as-is once that plugin is
installed. When either says "run `/setup-matt-pocock-skills`" because something is missing,
it is wrong here — the tracker doc exists; fix the actual gap instead.

- `/wayfinder` also needs the `wayfinder:*` labels created (`docs/agents/triage-labels.md`)
  and uses GitHub sub-issues and issue dependencies where the repo has them, falling back
  to `Part of #<map>` / `Blocked by: #<n>` body lines where it doesn't.
- `/code-review` reads `CODING_STANDARDS.md` for its Standards axis. **Anchored** and
  **Local** rules there are hard violations; **Consensus** rules are judgement calls. Every
  anchored rule names a published standard, so a finding can be looked up rather than
  argued about.

## Documentation rules

- `README.md` is generated via the `create-readme` skill, never hand-rolled. Regenerate it
  when purpose, setup, features, hardware, or quickstart change.
- Update docs in the same session as the change that motivated them.
- Troubleshooting knowledge starts life as a GitHub issue. Once solved, distil it into the
  README's Troubleshooting section — on site, nobody reads closed issues.
