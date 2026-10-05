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

#34 is done (2026-10-05): Hermes answers at `https://hermy.brainbutbetter.com`. The watch key file is in the `hermes-app` worktree at `config/hermes.local.properties`; copy it to the main checkout after the merge.

`VPS-STEPS.md` is done (2026-10-05): the Notion plugin and both skills work on the VPS. A check-in and a task were logged through the public address, and a bad Notion token gives `Not saved: Notion error.`

## Next

1. Paste the skill edits from `deploy/hermes/claude-ai-edits/` into claude.ai.
2. #41: the watch must show only the text after the last tool call. Skill wording did not stop Claude narrating its schema check, so the fix is in the app (`hermes-app`).
3. On-watch checks for #35 to #38, one at a time; close each ticket when it passes.
4. #40: regenerate the README and docs, then merge both branches to `main` and push.

## Blocked

- Merge waits on #40: the README on `main` names old files and error lines.

## Parked

- Watch-face complication: untested on stock Pixel faces. Test on the watch after the first build.
- "Answer ready" notification: not needed while the screen stays on during an Answer.
- Foreground service: not needed in the on-watch checks. Add only if Answers die in daily use.
- Claude Code helper on the watch: out of scope for this app.
