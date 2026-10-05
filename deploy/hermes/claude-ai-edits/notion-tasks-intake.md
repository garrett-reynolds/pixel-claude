# Edits to paste into the claude.ai skill `notion-tasks-intake`

claude.ai is the master. The Hermes copy already carries both edits below. Until you paste
them on claude.ai, a drift check between the two reports a difference. That is expected.

In claude.ai, open the skill `notion-tasks-intake` for editing and replace the old
text with the new text exactly. Nothing else changes.

## Edit 1: trigger-first description

Why: Hermes cuts its skill index at 60 characters, so the trigger must sit in the first
~55. The new line starts with `On 'new task', captures` and then continues unchanged.

Find the line starting `description:` in the frontmatter (line 3). Old text, whole line:

```
description: "Captures a new task into Gaz's Tasks database in Notion as a title-only Inbox row. ALWAYS use when a message contains 'new task' — Gaz's spoken trigger — meaning capture what follows as a task: 'new task, call the dentist', 'new task order more filament', 'new task email Sam about the quote'. Treat garbled voice variants the same: 'new tasks', 'knew task', 'new ask', 'new tusk', 'a new task'. One message can hold several tasks ('new task X, new task Y') and can also hold a gut check-in ('add to my log banana, new task call the dentist') — capture only the task parts here. Do NOT use for questions about tasks or Notion, for reviewing, updating, completing, or listing existing tasks, or for the phrase 'add to my log' (that is the Quick Check-in skill)."
```

New text, whole line:

```
description: "On 'new task', captures a new task into Gaz's Tasks database in Notion as a title-only Inbox row. ALWAYS use when a message contains 'new task' — Gaz's spoken trigger — meaning capture what follows as a task: 'new task, call the dentist', 'new task order more filament', 'new task email Sam about the quote'. Treat garbled voice variants the same: 'new tasks', 'knew task', 'new ask', 'new tusk', 'a new task'. One message can hold several tasks ('new task X, new task Y') and can also hold a gut check-in ('add to my log banana, new task call the dentist') — capture only the task parts here. Do NOT use for questions about tasks or Notion, for reviewing, updating, completing, or listing existing tasks, or for the phrase 'add to my log' (that is the Quick Check-in skill)."
```

## Edit 2: one fixed line when the Notion write fails

Why: the watch shows the reply, so a failure must be one short fixed line. In the
`## Confirm` section, replace the last paragraph.

Old text:

```
If the call fails, say so plainly with the error — never confirm a row that wasn't written.
```

New text:

```
If a call errors or you are not certain the row was written, retry that task once. If it still fails, answer for that task with exactly this one line and nothing else:

> Not saved: Notion error.

Never confirm a row that wasn't written.
```
