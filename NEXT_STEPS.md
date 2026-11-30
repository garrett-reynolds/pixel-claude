# Next steps

Where the project stands and what happens next. Human-facing — this is what gets read when
picking the project back up after two weeks away.

Keep it current. A stale NEXT_STEPS.md is worse than none, because it is believed.

## Current state

The first build (#16 to #21) is on `main` and works on the Pixel Watch 2. It calls Anthropic directly.

The Hermes switch (spec #33) is built and reviewed but not merged:
- App: branch `hermes-app`, worktree `C:\Users\garrett.reynolds\Projects\Personal\pixel-claude\.claude\worktrees\hermes-app` (#35, #36).
- Server side: branch `hermes-deploy`, worktree `C:\Users\garrett.reynolds\Projects\Personal\pixel-claude\.claude\worktrees\hermes-deploy` (#37, #38, #39).

Notion is off since 2026-11-18. On 2026-11-25 `hermes-deploy` (b2a9e50) moved watch tasks to the Brain Wrangler (`tasks.brainbutbetter.com`): plugin `watch_tasks`, skill `watch-tasks-intake`. Check-ins are off for now. Live since 2026-11-29: the Brain Wrangler host runs commit a1310ed (watch route), the VPS runs `watch_tasks` with the watch key (`hermes-deploy` 8ee4116 adds a named User-Agent, because Cloudflare refused Python-urllib with 403 error 1010). A "new task" sent to the public Hermes address saved a task and Gaz confirmed it in the Brain Wrangler.
Both branches are pushed to GitHub as a backup.

#34 is done (2026-10-05): Hermes answers at `https://hermy.brainbutbetter.com`. The watch key file is in the `hermes-app` worktree at `config/hermes.local.properties`; copy it to the main checkout after the merge.

`VPS-STEPS.md` is done (2026-10-05): the Notion plugin and both skills work on the VPS. A check-in and a task were logged through the public address, and a bad Notion token gives `Not saved: Notion error.`

On-watch checks (2026-10-05), new `hermes-app` build installed: a normal Question, a Follow-up, a check-in, a Follow-up check-in and a new task all pass. The app no longer sends a system message; the short-reply rule and skill routing are in `platform_hints.api_server` on the VPS (`API-SERVER-STEPS.md` step 3).

## Next

0. #43 black screen after a "record" Question. Fix on `hermes-app` (d92ebfb, abd4ba0), installed on the watch 2026-11-01 16:34. A "record" Question passed after the install, but the bug did not show before it either. Close #43 after some days of use with no black screen. If it comes back: do not reboot the watch; read logcat tag `PixelClaude`.
0b. #44 the Fast start tile shows black; a tile tap once opened the app without voice input. Debug build `hermes-app` 4392e8d (`[DEBUG-t44]` logs) is on the watch since 2026-11-12 10:15. Next: connect ADB, record logcat, use the tile 2 or 3 times (tap, swipe away, back to the tile), read the `DEBUG-t44` lines. The office Wi-Fi blocks ADB auto-discovery: the watch IP and port must be typed, and the watch needed pairing again there. Until fixed, open the app from the app list.
1a. Code review of `hermes-app` (2026-11-01) left 3 points: 400/403/404/429 show "Claude error." (#36 named only 5xx); the #33 body still says the app sends a system message; a long-press on an Answer screen is lost if the finger drifts (the list takes it). Decide each before the merge.
1. Brain Wrangler repo: fast-forward `implement/first-version` to `watch/task-route` (a1310ed, worktree `C:\Users\garrett.reynolds\projects\personal\brain-wrangeler-wt\watch-task-route`). The host already runs a1310ed; a deploy from `implement/first-version` without it removes the watch route. Session `brain-wrangeler-7d` was told on 2026-11-25. Then remove that worktree.
1b. Open the GitHub issue "Add check-ins back" (the `gh issue create` was blocked in auto mode on 2026-11-25); link #42 to it.
1c. claude.ai still has the Notion skills `notion-tasks-intake`, `notion-quick-checkin-intake` and `notion-tasks`. Decide: remove them or not.
2. Remaining on-watch checks, one at a time: Hermes stopped gives `Hermes unreachable.` (#36); wrong key gives `Wrong Hermes key.` (#36, needs a build with a bad key); a bad watch key on the VPS gives `Not saved: task list error.` (#37). Then close #35 to #38.
3. #41: the watch must show only the text after the last tool call. Skill wording did not stop Claude narrating its schema check, so the fix is in the app (`hermes-app`).
4. #40: regenerate the README and docs, then merge both branches to `main` and push.

## Blocked

- Merge waits on #40: the README on `main` names old files and error lines.

## Parked

- Check-ins (2026-11-25): off since the move from Notion. Gaz wants them back. They need a home in the Brain Wrangler first, then a route, a Hermes tool and a skill. #42 (remind what else to log after a food-only check-in) waits on this.
- Watch-face complication: untested on stock Pixel faces. Test on the watch after the first build.
- "Answer ready" notification: not needed while the screen stays on during an Answer.
- Foreground service: not needed in the on-watch checks. Add only if Answers die in daily use.
- Claude Code helper on the watch: out of scope for this app.
