# Next steps

Where the project stands and what happens next. Human-facing — this is what gets read when
picking the project back up after two weeks away.

Keep it current. A stale NEXT_STEPS.md is worse than none, because it is believed.

## Current state

Planning is done. No code yet. Every decision is on the map "Map: Pixel Watch 2 Claude chat
app" (GitHub issue #1) and in `DECISIONS.md`. The first-build spec is GitHub issue #15,
"Spec: Pixel Watch 2 Claude chat app (first build)".

## Next

1. Split the spec into build tickets with `/to-tickets`. Done when each ticket is one
   build slice on GitHub.
2. Build with `superpowers:subagent-driven-development`. Done when the app answers a spoken
   Question on the watch.
3. Run the on-watch checks: screen sleep mid-Answer, the tile start, speech input.

## Blocked

- Nothing.

## Parked

- Watch-face complication: untested on stock Pixel faces. Test on the watch after the first build.
- "Answer ready" notification: not needed while the screen stays on during an Answer.
- Foreground service: add only if on-watch tests show Answers dying.
- Claude Code helper on the watch: out of scope for this app.
