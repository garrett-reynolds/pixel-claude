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

## 2026-10-04 Conversation shape: short Answers in a continuing Chat

A Chat continues across Follow-ups (Claude sees earlier turns). Answers are short, about 1 to 3
sentences (~50 words), set by an instruction to Claude plus a hard token cap. No saved history:
only the current Chat is kept. A Chat ends on "New chat" or after 15 minutes with no Question.
Ruled out: one-off questions (no natural voice follow-ups) and a list of past Chats (a watch is a
poor place to read them; can add later). Terms are in `CONTEXT.md`. Detail: GitHub issue #6.

## 2026-10-04 Watch screens: voice first, no home screen

Picked variant C of three browser prototypes. The app opens straight into listening; only the
latest Answer shows; tap anywhere for a Follow-up; crown press for New chat, with long-press on
the Answer as the backup if apps can't use the crown press (unverified; research ticket open).
Ruled out: a big-mic home screen (extra tap per Question) and a scrolling transcript (hard to
read on a small round screen). Prototype on branch `prototype/watch-screens`. Detail: GitHub issue #7.

## 2026-10-04 New chat is a long-press, not a crown press

Research found apps most likely cannot receive the crown press on Pixel Watch 2 (the system
uses it for the app list; not documented as available to apps; untested on the device). Crown
rotation is available to apps. So the agreed backup applies: long-press on the Answer starts a
New chat. Detail: GitHub issue #8.

## 2026-10-04 Spend limit: Console workspace cap only

The app adds no spend limit of its own. The USD $10 (about CAD $14) monthly limit on the key's
Console workspace is the only cap. Ruled out: a daily Question count in the app (extra build
work for one user with short Answers, and one more way to get blocked). What the user sees when
the cap is hit is decided with the error screen. Detail: GitHub issue #9.

## 2026-10-04 Error screen: one screen, one reason line, tap to Retry

When an Answer can't arrive, the app shows one error screen with a short reason line: no
network, words not caught, Claude error or too slow (no first word in 20 s), or monthly limit
reached. Tap = Retry: resends the same Question (or reopens the mic if no words were caught);
does nothing when the limit is reached. Long-press is still New chat. The heard Question is
kept for Retry; a failed turn is not added to the Chat. A cut-off Answer keeps its partial
text, marked "(cut off)"; tap retries the full Question. No automatic retry. Ruled out: one
generic "something went wrong" message (gives no hint what to fix) and automatic retry (extra
logic, hides what is happening). Detail: GitHub issue #12.

## 2026-10-04 Fast start: a tile, plus the app icon

The first build adds a tile. One tap on the tile opens the app, and the app starts listening.
The app icon stays as the fallback and also starts listening. If a Chat is still open (under
15 min idle), the new Question is a Follow-up in that Chat; only long-press or the idle timeout
starts a New chat. Ruled out for now: a complication (unverified on stock Pixel watch faces;
test on the device later) and a hardware button remap (not offered on Pixel Watch 2). Ruled
out: a tile tap that always starts a New chat (two rules for ending a Chat). Detail: GitHub
issue #13.

## 2026-10-04 Screen sleep mid-Answer: keep the screen on, no notification

From send until the Answer ends (30 s at most), the app keeps the screen on, so a wrist drop
does not hide the Answer. If the wearer leaves the app, the Answer still finishes and waits in
the app; there is no "Answer ready" notification in the first build. When the app opens again
with an unseen Answer and the Chat is still open, it shows that Answer first instead of
listening (an exception to the Fast start rule); tap asks a Follow-up as usual. A foreground
service is added only if a test on the watch shows Answers dying. Ruled out for now: a
done-notification (extra code and a permission prompt; leaving the app is the wearer's choice)
and letting the screen sleep (the Answer may go unseen). Detail: GitHub issue #14.

## 2026-10-04 Build toolchain versions

JDK 21, Gradle 9.8.0, Android Gradle Plugin 9.4.1, Kotlin 2.4.20, Compose for Wear OS
Material 3 1.7.0 (with Compose BOM 2026.09.00 and activity-compose 1.13.0), JUnit 6.1.3
(JUnit Jupiter) for the JVM modules. compileSdk 37, targetSdk 36, minSdk 30 (Wear OS 3). Each
is the latest stable release seen on 2026-10-04. compileSdk is 37 because the current Compose
libraries require it; targetSdk stays at 36 so runtime behaviour is unchanged. Ruled out: older
versions (no reason to start behind).

## 2026-10-04 Libraries and API settings

Libraries: OkHttp 5.5.0 (HTTP and streaming, MockWebServer for tests), kotlinx-serialization-json
1.11.0, kotlinx-coroutines 1.11.0, Wear Tiles 1.6.2 with protolayout 1.4.0 and Guava
33.5.0-android (the tile's future type), lifecycle-viewmodel-compose 2.11.0. API settings:
`max_tokens` = 200 (about 50 words with headroom; a `max_tokens` stop is a normal, complete
Answer) and `anthropic-version` 2023-06-01.
Spend-limit mapping: HTTP 429 with `error_code` `enforced_spend_limit_reached`, or HTTP 400
`invalid_request_error` whose message starts "You have reached your specified", shows
"Monthly limit reached." Every other HTTP error status is a Claude error.

## 2026-10-05 On-watch checks passed: no foreground service

Checked on the Pixel Watch 2 (API level 37) with a sideloaded debug build. Passed: speech input
(Gboard), a real Answer, a Follow-up, crown scroll, New chat by long-press, the tile opening
the app listening, an Answer kept after leaving mid-Answer with the crown and after a
swipe-to-dismiss, an Answer kept with the screen off, and "No network." then Retry.
Decision: no foreground service. Answers finish in a few seconds, and the app process kept
the Chat in every leave and screen-off check. Doze was not forced by hand: an Answer ends long
before the watch can enter Doze. Revisit only if Answers die on the watch.
Finding: in Airplane mode the watch keeps Bluetooth on and reaches the internet through the
phone. "No network." shows only with Bluetooth off too.

## 2026-10-05 The watch talks to Hermes, not straight to Anthropic

Every Question goes to Gaz's self-hosted Hermes agent on the VPS through its OpenAI-style API
(`/v1/chat/completions`). Hermes answers with Claude and runs the two Notion skills (gut check-in,
new task). Reached by public HTTPS on a Caddy subdomain, with the API server bound to localhost and
a long random key built into the app. Tailscale was ruled out: poor Wear OS support, and watch
traffic through the phone does not reliably use the phone's VPN. Each request sends the short-Answer
system message plus the whole open Chat; skill confirmations join the history like any Answer.
"Monthly limit reached." is dropped: Hermes reports Claude limits only as free text. Detail: spec
#33 and the closed map #22.

## 2026-10-05 Notion writes: an integration token and a small Hermes plugin

Notion is reached with an internal integration token (Read + Insert, two databases only) and the
REST API, not the hosted Notion MCP: a static token needs no browser login on a headless server.
Watch requests get only skills, web and a `watch_notion` plugin that can only create pages in the
Quick Check-in and Tasks data sources; no shell, code runner, file writes or MCP. Ruled out: a
sandboxed shell (the setting is global) and a local MCP server (one more program). claude.ai stays
the master copy of each skill; the Hermes copy differs only in a marked write step, checked by a
drift script.

## 2026-10-05 Agent skill writes need Gaz's approval

Found in the final review of the deploy branch: a leaked watch key could have used `skill_manage`
to plant a skill that Hermes on Telegram (which has a terminal) would run. Set
`skills.write_approval: true` and `skills.guard_agent_created: true`; staged writes wait for Gaz on
Telegram or the CLI. Root-owning the whole skills tree was the alternative; rejected because it
blocks skill creation on Telegram entirely.

## 2026-10-05 Built-in Hermes `notion` skill stays off

Hermes ships a `notion` skill that calls the Notion API with `curl`, so it needs the terminal tool.
Watch requests have no terminal (`platform_toolsets.api_server` is skills, web, `watch_notion`,
`no_mcp`), so on the watch that skill can only fail, and Claude might pick it over the
`watch_notion` plugin. Set `skills.disabled: [notion]`. The Notion token is limited to the Quick
Check-in and Tasks databases with read and insert only, so the skill was never a whole-workspace
risk. To use Notion from the Hermes CLI later (it has a terminal), take `notion` out of
`skills.disabled`.

## 2026-10-05 Short-reply rule lives on the VPS, not in the watch app

On the watch, "new task, water the plants" got follow-up questions and no Notion row. Hermes
appends a client system message after its own prompt and skill index, so the app's "reply in 1 to
3 short sentences" rule outranked the skills: 4 of 4 task requests with it failed, 3 of 3 without
it worked. Hermes also shows only the first 57 characters of each skill description, so the task
skill fired 1 time in 3 even without the app rule. The app now sends no system message.
`platform_hints.api_server.append` on the VPS holds the short-reply rule and names the skill to load
for "new task" and "add to my log". Laptop and watch tests then passed: tasks, check-ins, short
answers, Follow-ups.

## 2026-11-01 The 90 s cap is also checked by the clock

The cap was only a `delay()`, which pauses while the CPU sleeps, and Hermes keepalives stop the read
timeout. So a stuck stream could outlive 90 s of real time, and reopening the app went back to the
same screen (#43). Opening, showing or tapping the app now ends a stream past 90 s by
`elapsedRealtime` with "Took too long." The `delay()` stays for the awake case. Blank text also no
longer replaces "Thinking…". Ruled out for now: a foreground service or alarm to fire the cap while
asleep; nothing is on screen then, so the check on the next look is enough.

## 2026-11-01 Console keys `hermes-vps` and `pixel-watch` left to expire

Both had a Nov 4, 2026 end date. Neither is in use: Hermes on the VPS authenticates with
`ANTHROPIC_TOKEN` (an `sk-ant-oat01-` sign-in token, not a Console key), and `pixel-watch` was only
in `config/claude.local.properties` for the old direct build. Gaz deletes both. The sign-in token's
end date cannot be read from the VPS.

## 2026-11-25 Watch tasks go to the Brain Wrangler; check-ins off for now

Notion was turned off on 2026-11-18. Gaz's task list is now the Brain Wrangler
(`tasks.brainbutbetter.com`). Hermes stays the middleman: it cleans the spoken words and splits
several tasks. A new Hermes plugin `watch_tasks` posts each task to a new Brain Wrangler route,
`POST /api/watch/task` (branch `watch/task-route` in that repo), with its own watch key. The task is
title only: the Brain Wrangler saves it Unsorted, and its own sort sets group, project and dates.
Ruled out: Hermes using the Brain Wrangler's MCP connector (an OAuth sign-in that needs a person,
and far more tools than the watch needs), and reusing the triage key (making a new triage key
deletes the old one, so the two would knock each other out). Check-ins have no home in the Brain
Wrangler, so they are off: "add to my log" gets "Check-ins are off for now." Gaz wants them back
later.

## 2026-11-29 The watch plugin names itself to Cloudflare

Cloudflare in front of `tasks.brainbutbetter.com` refused the plugin's default `Python-urllib`
client name with 403 "error code: 1010", so every watch task failed from the first use on
2026-11-26. The plugin now sends `User-Agent: hermes-watch-tasks/0.1`. Not chosen: a Cloudflare rule
that lets Python clients in, because it would open the site to every script, not only the watch.
