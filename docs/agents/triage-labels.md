# Triage labels

The skills speak in five canonical triage roles. This file maps each role to the actual
GitHub label string used in this repo.

| Role in the skills | Label in this repo | Meaning                                  |
| ------------------ | ------------------ | ---------------------------------------- |
| `needs-triage`     | `needs-triage`     | Nobody has evaluated this yet            |
| `needs-info`       | `needs-info`       | Waiting on the reporter for detail       |
| `ready-for-agent`  | `ready-for-agent`  | Fully specified — an agent can take it   |
| `ready-for-human`  | `ready-for-human`  | Needs hands, hardware, or a judgement call |
| `wontfix`          | `wontfix`          | Will not be actioned                     |

Label strings are kept identical to the role names on purpose: one less mapping to remember,
and it reads the same in every wonderMakr repo.

When a skill mentions a role ("apply the AFK-ready triage label"), use the right-hand column.

## Create the labels — once per repo

GitHub does not ship these. Run this once, in the clone, after `gh auth login`:

```bash
gh label create needs-triage    -c "#EDEDED" -d "Nobody has evaluated this yet"           --force
gh label create needs-info      -c "#FBCA04" -d "Waiting on the reporter for detail"      --force
gh label create ready-for-agent -c "#0E8A16" -d "Fully specified - an agent can take it"  --force
gh label create ready-for-human -c "#1D76DB" -d "Needs hands, hardware, or a judgement call" --force
gh label create wontfix         -c "#B60205" -d "Will not be actioned"                    --force
```

`--force` makes it idempotent — safe to re-run, and safe on a repo that already has `wontfix`.

## ready-for-human is the common case here

Most wonderMakr issues need someone in front of the hardware. An issue an agent genuinely
cannot finish — it needs a meter, a scope, a rigging call, a client decision — is
`ready-for-human`, not `ready-for-agent` with a hopeful note.

## Wayfinder labels

`/wayfinder` (from the `mattpocock-skills` plugin) writes its own labels, which are not
triage roles and never appear on an ordinary issue. They live here so there is one place to
paste, not two. `wayfinder:map` marks the map issue; the other four type a child ticket.

```bash
gh label create wayfinder:map       -c "#5319E7" -d "A wayfinder map issue"                --force
gh label create wayfinder:research  -c "#C5DEF5" -d "Wayfinder ticket - AFK research"      --force
gh label create wayfinder:prototype -c "#C5DEF5" -d "Wayfinder ticket - HITL prototype"    --force
gh label create wayfinder:grilling  -c "#C5DEF5" -d "Wayfinder ticket - HITL conversation" --force
gh label create wayfinder:task      -c "#C5DEF5" -d "Wayfinder ticket - manual unblocking work" --force
```

Without these, `gh issue create --label wayfinder:map` fails and `/wayfinder` cannot chart a
map. Skip them on a repo that will never run `/wayfinder`; re-running is harmless.
