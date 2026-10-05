# Next steps

Where the project stands and what happens next. Human-facing — this is what gets read when
picking the project back up after two weeks away.

Keep it current. A stale NEXT_STEPS.md is worse than none, because it is believed.

## Current state

The first build (#16 to #21) is on `main` and works on the Pixel Watch 2. It calls Anthropic directly.

The Hermes switch (spec #33) is built and reviewed but not merged:
- App: branch `hermes-app`, worktree `C:\Users\garrett.reynolds\Projects\Personal\Electronics\pixel-claude-wt\hermes-app` (#35, #36).
- Server side: branch `hermes-deploy`, worktree `C:\Users\garrett.reynolds\Projects\Personal\Electronics\pixel-claude-wt\hermes-deploy` (#37, #38, #39).
Both branches are pushed to GitHub as a backup.

## Next

1. #34: turn on the Hermes API server and the Caddy subdomain on the VPS (Gaz, with an agent).
2. Make the Notion token, then follow `deploy/hermes/VPS-STEPS.md` on the `hermes-deploy` branch.
3. Paste the skill edits from `deploy/hermes/claude-ai-edits/` into claude.ai.
4. On-watch checks for #35 to #38, one at a time; close each ticket when it passes.
5. #40: regenerate the README and docs, then merge both branches to `main` and push.

## Blocked

- Watch checks wait on #34.
- Merge waits on #40: the README on `main` names old files and error lines.

## Parked

- Watch-face complication: untested on stock Pixel faces. Test on the watch after the first build.
- "Answer ready" notification: not needed while the screen stays on during an Answer.
- Foreground service: not needed in the on-watch checks. Add only if Answers die in daily use.
- Claude Code helper on the watch: out of scope for this app.
