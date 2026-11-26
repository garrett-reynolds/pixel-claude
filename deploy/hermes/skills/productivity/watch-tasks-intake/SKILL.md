---
name: watch-tasks-intake
description: "On 'new task', saves a new task to Gaz's task list (the Brain Wrangler, tasks.brainbutbetter.com), title only. ALWAYS use when a message contains 'new task' — Gaz's spoken trigger — meaning capture what follows as a task: 'new task, call the dentist', 'new task order more filament', 'new task email Sam about the quote'. Treat garbled voice variants the same: 'new tasks', 'knew task', 'new ask', 'new tusk', 'a new task'. One message can hold several tasks ('new task X, new task Y'). Do NOT use for questions about tasks, or for reviewing, updating, completing, or listing existing tasks."
---

# Tasks intake (watch-tasks-intake)

Save one task per call with `watch_tasks_add`. Capture only — sorting happens later.

## Hard boundaries

- **Capture only.** Send the title and nothing else. The Brain Wrangler saves it Unsorted, and its own sort sets group, project and dates later. Setting them here would fight that sort.
- **Never touch existing tasks.** No edits, no status changes, no dedup against old tasks.
- **Never ask follow-up questions.** Dictation happens on the move. Capture what was said.
- **Check-ins are off.** Any part of the message after "add to my log" (or its voice variants) is not a task. Do not save it.

## Title

Gaz's own words with the trigger stripped. Verbatim — don't reword, expand abbreviations, or add detail. Drop filler words ("um", "uh") at the start or end; keep any in the middle. Capitalise the first letter.

If Gaz states a date ("call the dentist by Friday"), keep the date words in the title. The Brain Wrangler sort decides what the date means.

## Parsing the message

- **Strip the trigger.** "New task, call the dentist" → `Call the dentist`.
- **Voice variants count as the trigger:** "new tasks", "knew task", "new ask", "new tusk", "a new task".
- **Each trigger = one task.** "New task buy tape, new task book the car in" → two calls: `Buy tape`, `Book the car in`.
- **One trigger followed by "and" does not split.** "New task buy tape and glue" → one call: `Buy tape and glue`.
- **Mixed with a check-in:** "Add to my log banana, new task call the dentist" → save `Call the dentist` only.
- **Empty task** ("new task" and nothing after): save nothing, reply "Nothing after 'new task' — say it again with the task."

## Write

Call `watch_tasks_add` with `title`, one call per task, in the order spoken. Write no text before or between tool calls.

The result is `{"task_id", "url"}`. A result with `error` means that task was not saved. Do not call again for that task: the tool already retried.

## Confirm

**Only after the call returns a `task_id`,** reply in one line per task:

`Task added: <title>`

For a task whose call returned `error`, reply with exactly this line for that task:

> Not saved: task list error.

If the message also held a check-in, add this last line:

> Check-ins are off for now.

Never confirm a task that wasn't saved.
