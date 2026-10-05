# Edits to paste into the claude.ai skill `notion-quick-checkin-intake`

claude.ai is the master. The Hermes copy already carries both edits below. Until you paste
them on claude.ai, a drift check between the two reports a difference. That is expected.

In claude.ai, open the skill `notion-quick-checkin-intake` for editing and replace the old
text with the new text exactly. Nothing else changes.

## Edit 1: trigger-first description

Why: Hermes cuts its skill index at 60 characters, so the trigger must sit in the first
~55. The new line starts with `On 'add to my log' (or 'log …'),` and then continues
unchanged.

Find the line starting `description:` in the frontmatter (line 3). Old text, whole line:

```
description: "Logs food, drink, symptoms, energy, brain fog, or supplements to Gaz's Quick Check-in database in Notion. ALWAYS use when a message contains 'add to my log' — Gaz's standard trigger — meaning log the rest of the message, whatever follows: 'add to my log, banana', 'add to my log a protein bar', 'add to my log that I'm bloated', 'add to my log I took Adderall'. Treat garbled voice variants the same: 'add to my logs', 'add to the log', 'add to my blog', 'add to my law', 'add it to my log'. Also use on 'log …' or 'checkin …' starting a message, and on bare reports of what Gaz just ate or how he physically feels ('I just ate a banana', 'stomach's off today'). Food alone, symptoms alone, or both are all valid entries. Do NOT use for recipe requests, restaurant recommendations, nutrition or calorie questions, or food talk that isn't a report of consumption or physical state."
```

New text, whole line:

```
description: "On 'add to my log' (or 'log …'), logs food, drink, symptoms, energy, brain fog, or supplements to Gaz's Quick Check-in database in Notion. ALWAYS use when a message contains 'add to my log' — Gaz's standard trigger — meaning log the rest of the message, whatever follows: 'add to my log, banana', 'add to my log a protein bar', 'add to my log that I'm bloated', 'add to my log I took Adderall'. Treat garbled voice variants the same: 'add to my logs', 'add to the log', 'add to my blog', 'add to my law', 'add it to my log'. Also use on 'log …' or 'checkin …' starting a message, and on bare reports of what Gaz just ate or how he physically feels ('I just ate a banana', 'stomach's off today'). Food alone, symptoms alone, or both are all valid entries. Do NOT use for recipe requests, restaurant recommendations, nutrition or calorie questions, or food talk that isn't a report of consumption or physical state."
```

## Edit 2: one fixed line when the Notion write fails

Why: the watch shows the reply, so a failure must be one short fixed line. In the
`## Confirm` section, replace this paragraph and its two quoted lines.

Old text:

```
If the call errors or you are not certain the row was written, say so plainly and retry once:

> Write failed — retrying.
> Write failed twice. Nothing was logged. Try again or use the Notion tap form.
```

New text:

```
If the call errors or you are not certain the row was written, retry once. If it still fails, answer with exactly this one line and nothing else:

> Not saved: Notion error.
```
