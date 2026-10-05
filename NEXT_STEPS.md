# Next steps

Where the project stands and what happens next. Human-facing — this is what gets read when
picking the project back up after two weeks away.

Keep it current. A stale NEXT_STEPS.md is worse than none, because it is believed.

## Current state

The first build (#16 to #21) is done. It is on `main`, sideloaded on the Pixel Watch 2, and
passed the on-watch checks. No foreground service is needed (see `DECISIONS.md`).

## Next

1. Use the app day to day. File each problem as a GitHub issue.
2. Pick a parked item below if it becomes worth doing.

## Blocked

- Nothing.

## Parked

- Watch-face complication: untested on stock Pixel faces. Test on the watch after the first build.
- "Answer ready" notification: not needed while the screen stays on during an Answer.
- Foreground service: not needed in the on-watch checks. Add only if Answers die in daily use.
- Claude Code helper on the watch: out of scope for this app.
