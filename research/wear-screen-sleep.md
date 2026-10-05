# Keeping a streaming Claude answer alive on Pixel Watch 2 (Wear OS 5/6/7)

Accessed 2026-10-04. Source pages were fetched through a summarising tool, so details are paraphrased, not verbatim. Confidence: H/M/L. "Stated" = in the docs; "Inferred" = my reasoning.

## Short answer

For a ~50-word answer that finishes in a few seconds, you probably need nothing special. A coroutine in a ViewModel on an app that is still in memory will usually finish before the system acts (inferred, M). Ambient mode on Wear OS 6+ does not pause a running app (stated, H). The risk is the timeout that hides the app and shows the watch face, and the process being frozen or killed once the app is backgrounded (inferred, M; no primary doc gives exact times). Cheapest insurance: a `FLAG_KEEP_SCREEN_ON`/`keepScreenOn` for the few seconds of streaming, plus a "reply ready" notification if the app is no longer visible. A foreground service or Ongoing Activity is only worth it if you want the answer to survive the user leaving. Do not use `dataSync` or WorkManager for this unless you accept their costs below.

## What happens when the wrist drops / screen dims / user leaves

- Two inactivity timeouts: first to ambient, second may hide the app and show the watch face. (Stated, H; always-on page, updated 2026-09-23.)
- Wear OS 5 and lower: ambient shows a blurred screenshot with a time overlay. Wear OS 6+ (targeting SDK 36+): the app keeps running, dimmed, updating about once a minute; apps do not pause in ambient. (Stated, H.)
- That page does not say whether the process or network is cut in ambient or after the app is hidden. Leaving the app puts it in the background; an ordinary background process has no network guarantee. (Inferred, M.)
- Doze: network is suspended when the device is unplugged, stationary, screen off, and idle for a while. It is not instant after screen-off (stated, H; doze-standby page, updated 2026-08-18). The doc gives no minutes. Watches often have their own aggressive power management (inferred, L).
- App Standby: idle apps get network about once a day (stated, H). Not relevant to a just-used app.
- Foreground services are not a shortcut to avoid being treated as idle; only legitimately user-expected work qualifies (stated, H).

## Option 1: Keep screen on (`FLAG_KEEP_SCREEN_ON` / Compose `keepScreenOn`)

- Stated (H): docs list it as the way to prevent ambient state, with "extreme battery impact".
- Cost: screen stays lit; fine for ~5 s, bad if left on. Needs no permission, no notification.
- Limit: only holds while the activity is visible. Does not help if the user leaves the app. Set it at send, clear it on stream end or error (inferred, H).
- Wear OS 5 and lower may still hide the app after the second timeout; keep-screen-on should prevent that during the hold (inferred, M).

## Option 2: Ambient mode / AmbientLifecycleObserver

- Stated (H): Compose uses `LocalAmbientModeManager`/`AmbientTickEffect`; the older `AmbientLifecycleObserver` is the View-era equivalent (not re-verified this session, M).
- Purpose is drawing a low-power UI, not keeping the network alive. On Wear OS 6+, the app keeps running in ambient anyway. Use it to render the final answer dimly, not to hold the connection.
- Cost: you must design the ambient UI (at most ~15% lit pixels, no animation; stated, H).

## Option 3: Ongoing Activity API

- Stated (H; page updated 2026-09-23): needs a foreground service plus an ongoing notification (`setOngoing(true)`, small icon, content intent). Shows a tappable icon on the watch face and an entry in Recents. Docs say it keeps the app visible and prevents return to the watch face during inactivity. Wear OS 5+; Wear OS 7 adds Live Updates as an alternative.
- Cost: user-visible chip and notification for the whole session; extra code. Overkill for seconds-long answers.
- Does not itself keep the network alive; the foreground service does that (inferred, M).

## Option 4: Foreground service

- Stated (H; service-types page, updated 2026-10-01): Android 14+ requires a declared `foregroundServiceType`, matching `FOREGROUND_SERVICE_<TYPE>` permission, and a Play Console declaration. Posting its notification is required.
- `dataSync`: for upload/download/sync. Android 15+ gives a 6 hours per 24 h cap; user bringing the app to the foreground resets it (stated, H; timeout page). Cannot be started from BOOT_COMPLETED. Fits an API call only loosely (inferred, M).
- `shortService`: about 3 minutes, no extra permission beyond `FOREGROUND_SERVICE`, must implement `onTimeout()`, not sticky. Best match for a seconds-long answer on paper (stated, H). Caveat: it cannot be used for background audio on Android 17 (stated, H; irrelevant here).
- `specialUse`: needs a Play justification. `remoteMessaging` is for cross-device text transfer, not this. (Stated H.)
- Starting a foreground service from the background is restricted on Android 12+ (`ForegroundServiceStartNotAllowedException`; stated in WorkManager page, H). Start it while the activity is visible, when the user sends the prompt.
- Wear-specific limits beyond the above: not found in the pages I read (open).
- Cost: notification and permissions, plus code to stop it promptly. Battery cost is small for a few seconds.

## Option 5: WorkManager expedited work

- Stated (H; page updated 2026-10-01): starts immediately if quota allows, less affected by Doze/Battery Saver, supports network constraints. Quota applies only in the background; in the foreground there is no limit. Out-of-quota policy: run as normal work or drop.
- WorkManager/JobScheduler acquire wake locks for you (stated, H; awake page).
- Limits: it is for "short tasks within minutes". It is built around retryable jobs; a streaming SSE with live UI updates fits it poorly (inferred, M). Result must reach the UI via a Flow or the DB. A job restarted from scratch re-bills the API call (inferred, H).
- Pre-Android 12 it shows a foreground notification; Wear OS 5+ is Android 14+, so no (stated, H).

## Wake locks

- Docs: use only if no alternative; hold as briefly as possible; prefer WorkManager. A partial wake lock alone does not prove network access in Doze (docs I read did not address it; M).

## Notifications when the answer finishes

- Posting a local notification from the watch app is supported; they show as cards in the notification stream (stated, H; notifications page, updated 2026-09-22).
- `POST_NOTIFICATIONS`: that page does not mention it. Android 13+ standard rules apply, so expect a runtime prompt (inferred, M; confirm on device). Wear OS 4+ is Android 13+.
- Full-screen intents are not supported on Wear OS (stated, H). A notification will not force the app open; the user taps it.
- Whether a notification wakes the screen or buzzes depends on the channel importance and user settings (inferred, L).
- Requires the process to still be alive and connected to post it. A foreground service or expedited work covers that; a bare coroutine does not (inferred, M).

## Wear OS 7 notes

- Behaviour-changes page (updated 2026-05-19) lists background-audio hardening and `ACCESS_LOCAL_NETWORK` only. Neither affects an HTTPS call to api.anthropic.com. No FGS or return-to-watch-face change was listed (stated, M; the summary may have omitted items).
- Wear OS 6+ ambient behaviour requires targeting SDK 36+ (stated, H).

## Recommended approach for this app

1. Stream from the ViewModel with a coroutine scope that survives configuration changes. Do not add a service at first.
2. On send, turn on keep-screen-on (`keepScreenOn` modifier or `FLAG_KEEP_SCREEN_ON`); turn it off when the stream ends, errors, or after a hard cap such as 30 s. This covers a wrist drop.
3. Target SDK 36+ so ambient does not freeze the app on Wear OS 6+. Render the final text with an ambient-friendly UI.
4. If the user leaves mid-stream: post a notification "Answer ready" on completion, only if the app is not visible. Ask for `POST_NOTIFICATIONS` at a sensible moment, not at launch.
5. Only if step 2-4 prove unreliable: wrap the call in a short-lived foreground service of type `shortService` (no extra permission, ~3 min cap) started while the activity is visible. Add Ongoing Activity only if you want a watch-face chip. Skip `dataSync` and WorkManager unless you need retries after a process death.

## Open questions / settle on device

- Does the stream survive screen-off? Start a prompt, sleep the screen (palm cover or the adb key below), check logcat for OkHttp completion:
  `adb -s <watch> shell input keyevent KEYCODE_SLEEP` then `adb logcat -s OkHttp:*`
- How long until the app is hidden? Time it with default timeouts, with and without keep-screen-on.
- Is the process frozen on leaving the app? `adb shell dumpsys activity processes | findstr <pkg>` and `adb shell dumpsys deviceidle`.
- Force Doze: `adb shell dumpsys deviceidle force-idle` (undo with `unforce`); check stream fails.
- App standby: `adb shell am set-inactive <pkg> true`.
- Does Wear OS show the POST_NOTIFICATIONS prompt, and does the notification wake the screen? Test with `adb shell dumpsys notification | findstr <pkg>`.
- Is `shortService` accepted on Wear OS and is its Play declaration needed? Test and check Play Console.
- Pixel Watch 2 actual OS version (Wear OS 5 vs 6): `adb shell getprop ro.build.version.release`.

## Sources (all accessed 2026-10-04; "last updated" as shown)

- https://developer.android.com/develop/background-work/services/fgs/service-types (2026-10-01)
- https://developer.android.com/develop/background-work/services/fgs/timeout (date not shown)
- https://developer.android.com/training/wearables/ongoing-activity (2026-09-23)
- https://developer.android.com/training/wearables/views/always-on (2026-09-23)
- https://developer.android.com/training/monitoring-device-state/doze-standby (2026-08-18)
- https://developer.android.com/training/wearables/notifications (2026-09-22)
- https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work (2026-10-01)
- https://developer.android.com/develop/background-work/background-tasks/awake (date not shown)
- https://developer.android.com/develop/background-work/background-tasks/awake/wakelock (2026-10-01)
- https://developer.android.com/training/wearables/versions/7/changes (2026-05-19)
