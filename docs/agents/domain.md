# Domain docs

How the engineering skills should consume this repo's domain documentation.

## Before exploring, read these

- **`CONTEXT.md`** at the repo root — the glossary.
- **`docs/adr/`** — read the ADRs that touch the area you're about to work in.

This is a **single-context** repo. There is no `CONTEXT-MAP.md` and no per-directory
`CONTEXT.md`; if a project ever grows to need one, that itself is an ADR.

If either file doesn't exist, **proceed silently**. Don't flag the absence and don't propose
creating them upfront — `/domain-modeling` creates them lazily, when a term or a decision
actually resolves.

## File structure

```
/
├── CONTEXT.md          ← glossary
├── DECISIONS.md        ← dated log of parts, drivers, libraries, methods
├── docs/
│   ├── adr/            ← architectural decisions only (most projects: zero)
│   └── agents/         ← this file and its siblings; never edited per-project
└── <modules>/          ← firmware, app, hardware, assets, manuals, db, deploy
```

Module layouts are in `CLAUDE.md`. Add one with `/wonder-init add <module>` rather than by
hand, so it lands in the same shape it would have had on day one.

## docs/adr/ vs DECISIONS.md

The skills reach for ADRs by default. In this repo most of what they'd write belongs in
`DECISIONS.md` instead.

- *"We picked the VL53L1X over the HC-SR04 because…"* → **`DECISIONS.md`**
- *"The Pi owns state; the ESP32s are dumb renderers"* → **an ADR**

An ADR is for a decision that is hard to reverse, surprising without context, and the result
of a real trade-off. **Part selection is never an ADR.** When in doubt, `DECISIONS.md`.

## Use the glossary's vocabulary

When your output names a domain concept — an issue title, a refactor proposal, a hypothesis,
a test name — use the term as `CONTEXT.md` defines it. Don't drift to synonyms the glossary
explicitly avoids.

A concept that isn't in the glossary is a signal: either you're inventing language the project
doesn't use (reconsider), or there's a real gap (note it for `/domain-modeling`).

## Flag ADR conflicts

If your output contradicts an existing ADR, surface it rather than silently overriding:

> *Contradicts ADR-0007 (Pi owns state), but worth reopening because…*
