# Decisions

Dated log of what was chosen, switched, or ruled out — parts, chips, drivers, libraries,
architectures, algorithms, fabrication methods.

Written **as decisions happen**, never back-filled at session end. Failed attempts stay;
never delete or tidy away an abandoned approach.

Mode: **General** — see `CLAUDE.md`. Entry formats are in the `decision-log` skill.

Architectural decisions go in `docs/adr/` instead. Part selection never does.

---

## 2026-10-04 Build our own watch app

No official Claude app exists for Wear OS / Pixel Watch 2 (checked 2026-10-04), so we build our
own. Detail: GitHub issue #2.

## 2026-10-04 Watch calls the Claude API directly, no relay

The watch app calls the Claude API itself. The API key lives in its own Console workspace with a
USD $10 (about CAD $14) monthly spend limit, goes into the app at build time from a gitignored
local file, answers stream, default model Sonnet 5.5. Ruled out: a server relay (safer, but a
second program to host for a one-user, sideloaded app; revisit if the app is ever shared) and a
phone relay (key still on a carried device). Haiku 4.5 passed over because retirement is "not
sooner than 2026-10-15". Detail: GitHub issue #5.
