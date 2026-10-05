---
name: notion-quick-checkin-intake
description: "On 'add to my log' (or 'log …'), logs food, drink, symptoms, energy, brain fog, or supplements to Gaz's Quick Check-in database in Notion. ALWAYS use when a message contains 'add to my log' — Gaz's standard trigger — meaning log the rest of the message, whatever follows: 'add to my log, banana', 'add to my log a protein bar', 'add to my log that I'm bloated', 'add to my log I took Adderall'. Treat garbled voice variants the same: 'add to my logs', 'add to the log', 'add to my blog', 'add to my law', 'add it to my log'. Also use on 'log …' or 'checkin …' starting a message, and on bare reports of what Gaz just ate or how he physically feels ('I just ate a banana', 'stomach's off today'). Food alone, symptoms alone, or both are all valid entries. Do NOT use for recipe requests, restaurant recommendations, nutrition or calorie questions, or food talk that isn't a report of consumption or physical state."
---

# Quick Check-in intake (notion-quick-checkin-intake)

Write exactly one row to the **Quick Check-in** database. That's the whole job.

## Hard boundaries

- **Write to Quick Check-in only.** Never write to Food Log, Symptom Log, Daily Log, Meds & Supplements, Experiments, or Medical. A separate evening process reads Quick Check-in and populates those. Writing to them here creates duplicate rows that corrupt the pattern analysis.
- **Never backfill.** Do not sweep old Quick Check-in rows into downstream databases, even if they look unprocessed. Not this skill's job.
- **One message, one row.** Food and symptoms mentioned in the *same* message go in one row. A *new* message always creates a **new row** — never merge it into a row written earlier in the conversation, and never ask whether it should be merged. "Log banana" then "log bloated" is two rows, deliberately: the separate timestamps are what make the food-then-symptom timing analysable.

## Target

- Database: `4dcb7d4e-de48-4fbf-85d3-5eea0df08314` ("Quick Check-in", under the "Gut Health" page)
<!-- hermes-write-step:start -->
- Data source (use this as the create parent): `7b9f1bff-cf01-4fb1-8835-97e60bfc7954`

**Call `watch_notion_fetch_schema` with that data source id before the first write in a conversation** to confirm the schema and the current select options. The list below is a reference, not a guarantee — options get added.

Do the check silently. Write no text before or between tool calls, and never mention the schema in the reply: the reply is only the lines in Confirm.

**Write with `watch_notion_create_page`**, passing `data_source_id` (the id above, nothing else is accepted) and `properties`, an object of Notion API property values keyed by field name. Pass only the fields you are filling; never pass `Logged at`. Value shapes:

- `Moment` (title): `{"title": [{"text": {"content": "Protein bar"}}]}`
- text fields (`What did you eat? (your words)`, `Anything else`): `{"rich_text": [{"text": {"content": "banana"}}]}`
- select fields (`Energy`, `Brain fog`): `{"select": {"name": "Low"}}`
- multi-select fields (`Stomach`, `Taken since last check-in`): `{"multi_select": [{"name": "Bloated"}, {"name": "Cramping"}]}`
- `Meal eaten at` (date, only when a time is stated): `{"date": {"start": "2026-10-05T08:30:00-04:00"}}`. Use the date in your prompt and the America/Toronto offset.

The result is `{"id", "url", "logged_at"}`. `logged_at` is the time the row was created, already in America/Toronto (for example `3:14pm`). Use it as the time in the confirmation; you do not know the time of day yourself. A result with `error` means nothing was saved.
<!-- hermes-write-step:end -->

## Fields

| Field | Type | How to fill |
|---|---|---|
| `What did you eat? (your words)` | text | Gaz's own wording, verbatim. Don't tidy, don't expand "KD" to "Kraft Dinner", don't add ingredients he didn't say. |
| `Stomach` | multi-select | Fine, Bloated, Heartburn, Chest tight, Cramping, Nausea, Pain, Hard to swallow |
| `Energy` | select | Great, Fine, Low, Depleted |
| `Brain fog` | select | Clear, A little foggy, Foggy, Very hard to think |
| `Taken since last check-in` | multi-select | Adderall XR, Vitamin D, B12, Magnesium, Metamucil |
| `Meal eaten at` | date | **Only if he states a time.** Set `is_datetime` to 1. Leave blank otherwise. |
| `Anything else` | text | Anything that doesn't fit a chip — stress, sleep, context, an unmapped symptom, a stated symptom time. |
| `Moment` | title | Short label, a few words: "Protein bar", "Bloated after lunch". |
| `Logged at` | created_time | **Read-only. Never attempt to set it.** Fills automatically. |

## Handling the trigger phrase

- **Strip "add to my log" before recording.** It's the trigger, not content. "Add to my log, banana" → the food field gets `banana`, not the whole sentence.
- **Dictated input is often imperfect.** Gaz logs by voice, so transcription garbles words. If the trigger is recognisable but mangled ("add to my blog", "add to my law", "add to the log"), treat it as the trigger and proceed.
- **If the *content* after the trigger is unintelligible, ask — once, short.** "Didn't catch that — what am I logging?" This is the only permitted question. Never guess at a garbled food name; a wrong food in the log is worse than a five-second re-ask.
- **If the content is intelligible but oddly worded, log it verbatim.** "Protein burn" stays "protein burn" if that's what arrived — don't silently correct it to "protein bar". Gaz can fix a visible typo; he can't find a silent substitution.

## Mapping rules

- **Never ask follow-up questions.** Log exactly what was said, immediately. Food without symptoms is a complete entry. Symptoms without food is a complete entry. "Banana" alone is a complete entry. Asking "how's your stomach/energy/fog?" adds friction that kills the logging habit — the evening review catches gaps.
- **Leave unmentioned fields blank.** Blank means "not reported." A guessed "Fine" is fabricated data and skews the correlations.
- **Ambiguous wording → blank, not a guess.** Map only when the statement clearly matches one option ("bloated" → Bloated, "exhausted" → Depleted, "no fog" → Clear). If it sits between options ("energy is good" — Great or Fine?, "a bit off"), leave the select blank and put the exact words in `Anything else`. Never pick an option and then ask if it was right — by then the wrong value is written.
- **Map only to options that exist.** No matching option ("gassy", "reflux at 3am") → `Anything else` verbatim.
- **Timing.** No time stated → the automatic `Logged at` covers it, leave `Meal eaten at` empty. Time stated for a meal → `Meal eaten at`. Time stated for a *symptom* → there is no symptom-time field; write it into `Anything else` (e.g. "bloating started ~2pm").
- **Timezone:** America/Toronto.

## Confirm

**Only confirm after the create call returns successfully with a page ID.** Never say "logged" from intent — say it from the result. If the call errors or you are not certain the row was written, retry once. If it still fails, answer with exactly this one line and nothing else:

> Not saved: Notion error.

A false "logged" is worse than a visible failure: it puts a hole in the data that Gaz will never find.

On success, one line back, no more. State what was logged and the time used:

> Logged: protein bar, 3:14pm.
> Logged: eggs and toast at 8:30am, stomach bloated.

If a field was left blank because he didn't mention it, don't list the blanks.

## Safety

If Gaz reports any of these, **say so first and tell him to seek medical care promptly** — then log the entry:

- food getting stuck or impaction
- swallowing getting worse
- vomiting blood or coffee-ground material
- black or bloody stools
- unintended weight loss
- severe abdominal pain that won't stop
- fever alongside gut symptoms

Context: Gaz has diagnosed EoE and had colon polyps removed. This skill is intake only — it does not interpret, diagnose, or advise on treatment. Pattern analysis happens elsewhere.
