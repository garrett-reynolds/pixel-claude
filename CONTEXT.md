# Context

Glossary for this project. What our terms mean, so that humans and agents use the same
words for the same things.

A glossary and nothing else — no specs, no implementation detail, no decisions. Those live
in `DECISIONS.md` and `docs/adr/`.

## Chat

One continuing conversation with Claude on the watch: a first Question, any Follow-ups, and
their Answers. Claude remembers everything earlier in the same Chat. A New chat forgets it.
_Avoid_: session, thread, conversation

## Question

One spoken turn from the wearer, sent to Claude as text.
_Avoid_: prompt, query, message

## Follow-up

A Question that builds on earlier turns in the same Chat ("why?", "tell me more").
_Avoid_: reply

## Answer

The text the watch shows for one Question, whoever wrote it: a Claude reply or a skill's
one-line confirmation such as "Logged.". Short by design: about 1 to 3 sentences.
_Avoid_: response, reply, completion

## New chat

The wearer's action that ends the current Chat and starts an empty one.
_Avoid_: reset, clear

## Retry

Sending the same Question again after it failed to get an Answer. Not a Follow-up: the failed
turn never joined the Chat.
_Avoid_: resend, try again

## Fast start

The wearer's quickest way from the watch face to speaking a Question: one tap, and the app is
already listening. Does not by itself start a New chat.
_Avoid_: shortcut, launcher
