# Next steps

Where the project stands and what happens next. Human-facing — this is what gets read when
picking the project back up after two weeks away.

Keep it current. A stale NEXT_STEPS.md is worse than none, because it is believed.

## Current state

Tickets #16 to #20 are built on branch `feature/first-build`. The branch is not yet merged to
`main`. The app builds and its unit tests pass on the PC. Nothing has run on the watch yet.
The README has the build and sideload steps.

## Next

1. Garrett runs the On-watch checks ticket (#21). Build, sideload over wireless ADB, then
   check: speech input, a real Answer, the tile start, screen sleep mid-Answer.
2. Merge `feature/first-build` to `main` once the checks pass.

## Blocked

- Nothing.

## Parked

- Watch-face complication: untested on stock Pixel faces. Test on the watch after the first build.
- "Answer ready" notification: not needed while the screen stays on during an Answer.
- Foreground service: add only if on-watch tests show Answers dying.
- Claude Code helper on the watch: out of scope for this app.
