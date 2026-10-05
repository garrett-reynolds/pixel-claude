# Is there an official Claude app for Wear OS / Pixel Watch 2? (ticket #2)

Researched 2026-10-04. All pages accessed 2026-10-04.

## Answer

- No official Wear OS Claude app, tile, or complication from Anthropic was found in any Anthropic source checked.
- Gemini on Wear OS is Google-only. No Google document checked mentions routing it to Claude or any third-party model.
- The only Claude-on-Wear-OS projects found are unofficial GitHub projects (below).
- The Claude Play Store listing (updated Oct 2, 2026) offers only Phone and Tablet device views, with no Watch option and no mention of "Wear" (finding 7).
- This is absence of evidence from the pages checked, not proof of absence. See "What could not be verified".

## Findings

1. **Anthropic release notes: no watch or wearable support.** The mobile entries mention iOS app intents/shortcuts/widgets, an Android widget, voice mode and dictation. The newest mobile entry the fetch showed was 2026-03-25. [https://support.claude.com/en/articles/12138966-release-notes, accessed 2026-10-04]. The fetch may have been truncated, so later entries may be missing.
2. **Claude with Android apps help page (updated 2026-08-25 per fetch):** integrates with messaging, email, calendar, Clock (alarms/timers), Maps, Health Connect and system apps. No mention of Wear OS or smartwatch. [https://support.claude.com/en/articles/11869629-use-claude-with-android-apps, 2026-08-25, accessed 2026-10-04]
3. **Claude Android widget** is a phone home-screen widget (new chat, image capture, voice dictation), Android 8.0+. Not a watch tile. [https://support.claude.com/en/articles/10534883-use-the-claude-widget-on-android, date not shown, accessed 2026-10-04; seen in search snippet]
4. **Gemini on Wear OS needs Wear OS 4 or later and is tied to the phone.** Gemini must be the digital assistant on the connected Android phone. The page does not discuss alternative or third-party assistants. [https://support.google.com/wearos/answer/16401122?hl=en-GB, no content date shown, accessed 2026-10-04]
5. **Wear OS 7 announcement (Google I/O 2026) covers Gemini Intelligence only** ("Create My Widget", multi-step app automation, select Wear OS 7 devices later in 2026). No mention of Claude, Anthropic, or third-party LLMs. [https://blog.google/products-and-platforms/platforms/wear-os/google-io-2026-wear-os/, 2026-06-16, accessed 2026-10-04]
6. **Pixel Watch Gemini page:** a search snippet says "Chat with Gemini" is only on Pixel Watch 5. Not fetched in full. [https://support.google.com/googlepixelwatch/answer/16393978?hl=en, accessed 2026-10-04, snippet only]
7. **Google Play listing for com.anthropic.claude: phone and tablet only.** I fetched the raw HTML with curl (en_US/US, not signed in). The device selector has only "Phone" and "Tablet" buttons. Play adds a Watch selector for apps that ship a Wear OS build, but that rule comes from general knowledge of the Play UI and was not checked in a Google document. "Updated on: Oct 2, 2026". The string "wear" appears 0 times. The description says "right from your phone" and lists microphone use for "voice input & conversation" on the phone. [https://play.google.com/store/apps/details?id=com.anthropic.claude, updated 2026-10-02, accessed 2026-10-04]. Note: a sentence on the page about replacing Google Assistant as the phone's primary assistant belongs to the *Gemini* app in the "similar apps" block, not to Claude.
8. **Phone-side route:** Claude on Android can act on phone apps (finding 2). Whether Claude can be set as the Android default assistant, or whether its notifications mirror to the watch, was not checked in a primary source. Standard Wear OS notification bridging is generic Android behaviour, not a Claude feature, and is unverified here.

## Unofficial / third-party options (NOT from Anthropic)

- **ClawWatch** (ThinkOff). Native watch app with offline speech-to-text (Vosk) and the NullClaw agent runtime. It calls Claude through the Anthropic API and needs the user's API key; it also supports 22+ other providers. It targets Samsung Galaxy Watch 7 or newer, not Pixel Watch. A phone is needed for ADB setup only; afterward it runs standalone. AGPL-3.0, no Anthropic affiliation stated. Last-commit date not shown. [https://github.com/ThinkOffApp/ClawWatch, accessed 2026-10-04]
- **claude-watch-approve** (adriarroyo08). Wear OS 3.0+ companion that pushes Claude Code task-completion summaries to the watch via FCM through a paired Android phone. It has an optional query feature. Last-commit date not shown. [https://github.com/adriarroyo08/claude-watch-approve, accessed 2026-10-04]
- **claude-usage-companion** (gahingwoo). Wear OS tile and app showing Claude Code 5-hour/7-day usage. It states it is "not affiliated with Anthropic". 3 commits. [https://github.com/gahingwoo/claude-usage-companion, accessed 2026-10-04]
- **Rover** (iOS). Apple Watch only, so not relevant here. [https://apps.apple.com/us/app/rover/id6760636208, from search snippet]
- **Claude for Pebble/Rebble** (Ilia Breitburg). Pebble watches only, so not relevant here. [https://forum.rebble.io/t/watchapp-claude-by-ilia-breitburg/323, from search snippet]
- No unofficial Play Store listings were identified. Only GitHub projects were found. The Play Store itself was not searched directly.

## What could not be verified

- The Play Store check was a signed-out web fetch from one locale. The watch's own Play Store was not checked. To confirm on hardware, open Play Store on the Pixel Watch 2 and search "Claude". A pass means no Anthropic result.
- Release-notes coverage after 2026-03-25 may be missing from the fetched text.
- https://www.anthropic.com/news and https://claude.com/download (claude.ai/download returned the same 553,515-byte page) were curl-fetched on 2026-10-04. Neither contains "Wear OS", "smartwatch", "Pixel Watch" or "Apple Watch". Both are JavaScript-heavy, and the news page lists only recent posts, so older posts or content loaded by script may have been missed.
- The Gemini-on-watch support page was fetched, but the Pixel Watch 2 entry was not confirmed individually. PW2 shipping with Wear OS 4 is background knowledge, not a fetched fact.
- Whether Claude can be set as the Android default assistant, or whether its notifications mirror to the watch.
- Last-commit dates for all three GitHub projects.

## Implication for pixel-claude

Based on the sources checked, there is nothing official to adopt, so building our own Wear OS client (or using an unofficial one) is still needed to talk to Claude from a Pixel Watch 2. Gemini on the watch will not reach Claude. A custom app would likely use the Anthropic API, on-watch or relayed via the phone, as ClawWatch and claude-watch-approve do. ClawWatch is Galaxy-Watch-oriented and would need porting or testing on PW2. A quick search of the watch's Play Store before committing to the build closes the last gap.

## Sources

- https://support.claude.com/en/articles/12138966-release-notes (accessed 2026-10-04)
- https://support.claude.com/en/articles/11869629-use-claude-with-android-apps (2026-08-25)
- https://support.claude.com/en/articles/10534883-use-the-claude-widget-on-android (snippet)
- https://support.google.com/wearos/answer/16401122?hl=en-GB (accessed 2026-10-04)
- https://blog.google/products-and-platforms/platforms/wear-os/google-io-2026-wear-os/ (2026-06-16)
- https://support.google.com/googlepixelwatch/answer/16393978?hl=en (snippet)
- https://play.google.com/store/apps/details?id=com.anthropic.claude (updated 2026-10-02; Phone/Tablet only)
- https://www.anthropic.com/news (accessed 2026-10-04)
- https://claude.com/download (accessed 2026-10-04)
- https://github.com/ThinkOffApp/ClawWatch
- https://github.com/adriarroyo08/claude-watch-approve
- https://github.com/gahingwoo/claude-usage-companion
