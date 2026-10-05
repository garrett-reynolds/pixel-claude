---
name: notion-tasks-intake
description: "On 'new task', captures a new task into Gaz's Tasks database in Notion as a title-only Inbox row. ALWAYS use when a message contains 'new task' — Gaz's spoken trigger — meaning capture what follows as a task: 'new task, call the dentist', 'new task order more filament', 'new task email Sam about the quote'. Treat garbled voice variants the same: 'new tasks', 'knew task', 'new ask', 'new tusk', 'a new task'. One message can hold several tasks ('new task X, new task Y') and can also hold a gut check-in ('add to my log banana, new task call the dentist') — capture only the task parts here. Do NOT use for questions about tasks or Notion, for reviewing, updating, completing, or listing existing tasks, or for the phrase 'add to my log' (that is the Quick Check-in skill)."
---

# Tasks intake (notion-tasks-intake)

Write one row per task to the **Tasks** database. Capture only — sorting happens later.

## Hard boundaries

- **Capture only.** Set `Task` and `Status` — nothing else. The hourly Inbox sweep and 7am triage assign Tag, Size, Group, Project, Due, and Snooze until under the canonical Scheduling Model. Setting them here bypasses those rules (must-start parking, the three-tier Due rule).
- **Never touch existing rows.** No edits, no status changes, no dedup against old tasks. The triage handles duplicates.
- **Never ask follow-up questions.** Dictation happens on the move. Capture what was said.
- **Gut check-in text is not yours.** Any part of the message after "add to my log" (or its voice variants) belongs to `notion-quick-checkin-intake`. Handle only the task parts.

## Target

<!-- hermes-write-step:start -->
- Database: Tasks
- Data source (use this as the create parent): `963795ad-3ce8-4e79-a189-917e244ea5ff`

**Call `watch_notion_fetch_schema` with that data source id before the first write in a conversation** to confirm `Task` is still the title property and `Inbox` is still a `Status` option. Schemas drift.

Do the check silently. Write no text before or between tool calls, and never mention the schema in the reply: the reply is only the lines in Confirm.

<!-- hermes-write-step:end -->

## Fields

| Field | Type | How to fill |
|---|---|---|
| `Task` | title | Gaz's own words with the trigger stripped. Verbatim — don't reword, expand abbreviations, or add detail. Drop filler words ("um", "uh") at the start or end; keep any in the middle. Capitalise the first letter. |
| `Status` | select | Always `Inbox`. |

Everything else stays blank. If Gaz states a date ("call the dentist by Friday"), keep the date words in the title and leave `Due` blank — the triage decides whether it's a real deadline or a target.

## Parsing the message

- **Strip the trigger.** "New task, call the dentist" → `Call the dentist`.
- **Voice variants count as the trigger:** "new tasks", "knew task", "new ask", "new tusk", "a new task".
- **Each trigger = one row.** "New task buy tape, new task book the car in" → two rows: `Buy tape`, `Book the car in`.
- **One trigger followed by "and" does not split.** "New task buy tape and glue" → one row: `Buy tape and glue`.
- **Mixed with a gut check-in:** "Add to my log banana, new task call the dentist" → this skill writes `Call the dentist` only.
- **Empty task** ("new task" and nothing after): write nothing, reply "Nothing after 'new task' — say it again with the task."

## Write

<!-- hermes-write-step:start -->
**Write with `watch_notion_create_page`**, passing `data_source_id` (the id above, nothing else is accepted) and `properties`, an object of Notion API property values keyed by field name. It creates one page per call, so make one call per task, in the order spoken. Pass only these two fields:

- `Task` (title): `{"title": [{"text": {"content": "Call the dentist"}}]}`
- `Status`: `{"select": {"name": "Inbox"}}` when the schema says its type is `select`, or `{"status": {"name": "Inbox"}}` when it says `status`. Use the type the schema reports.

The result is `{"id", "url", "logged_at"}`. A result with `error` means that task was not saved.
<!-- hermes-write-step:end -->

## Confirm

**Only after the create call returns a page URL,** reply in one line per task:

`Task added to Inbox: <title>`

If a call errors or you are not certain the row was written, retry that task once. If it still fails, answer for that task with exactly this one line and nothing else:

> Not saved: Notion error.

Never confirm a row that wasn't written.
