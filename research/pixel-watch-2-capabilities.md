# Pixel Watch 2 (Wi-Fi) capabilities for pixel-claude (GitHub issue #3)

Date: 2026-10-04

## Summary

The Pixel Watch 2 is on Wear OS 7 (based on Android 17), rolled out in the June 2026 update and carried on in the September 2026 build CP3A.260905.002.E1 (rollout facts from secondary sources; confirm on the watch). Google's published guarantee is software updates "until at least October 2026", which is now. On-watch speech input is documented via the system `RecognizerIntent` activity (`ACTION_RECOGNIZE_SPEECH`), with `SpeechRecognizer` and on-device APIs available from API 31, but whether they work offline on this watch can only be confirmed on the device. A third-party app can reach the internet directly over Wi-Fi when the phone is unavailable, and normally proxied through the phone over Bluetooth when it is connected; `ConnectivityManager.requestNetwork` with `TRANSPORT_WIFI` is the documented way to force Wi-Fi for high bandwidth. The current toolchain is Android Studio Rabbit 1 (2026.2.1), Kotlin 2.4.20, `androidx.wear.compose` 1.7.0; Play requires Wear OS apps to target API 35+, and sideloading uses Wireless debugging with `adb pair` / `adb connect`.

## 1. Wear OS version on Pixel Watch 2

- Wear OS 6 is based on Android 16, API level 36 ([Wear OS 6 behavior changes](https://developer.android.com/training/wearables/versions/6/changes); accessed 2026-10-04).
- Pixel Watch 2 got Wear OS 6 in the October 2025 update, build BP3A.250905.014.W3, both Wi-Fi/Bluetooth and LTE models ([9to5Google, 2025-10-08](https://9to5google.com/2025/10/08/pixel-watch-wear-os-6-update/); secondary source, not a Google page).
- December 2025 update was labelled Wear OS 6.1 (build BP4A.251205.005.W7) for Pixel Watch 2, 3, 4 ([9to5Google, 2025-12-09](https://9to5google.com/2025/12/09/pixel-watch-december-2025-update/); secondary).
- Wear OS 7 is based on Android 17; it ships with Compose for Wear OS 1.6, Wear Widgets, Live Updates and AppFunctions, and a Wear OS 7 emulator is available ([Android Developers Blog, "What's New in Wear OS 7", 2026-05-19](https://android-developers.googleblog.com/2026/05/whats-new-wear-os-7.html)).
- Google rolled out Wear OS 7 (build CP2A.260603.001) to Pixel Watch 2, 3 and 4, both Bluetooth/Wi-Fi and LTE models, in June 2026 ([9to5Google, 2026-06-16](https://9to5google.com/2026/06/16/wear-os-7-pixel-watch/); secondary, via search summary). Google's consumer announcement is [blog.google, Google I/O 2026 Wear OS 7](https://blog.google/products-and-platforms/platforms/wear-os/google-io-2026-wear-os/) (not fetched).
- Latest found: September 2026 update, Pixel Watch 2 build CP3A.260905.002.E1, described as Wear OS 7-based and released 2026-09-05 ([9to5Google, 2026-09-15](https://9to5google.com/2026/09/15/pixel-watch-september-2026-update/); [jetstream.blog](https://jetstream.blog/?p=224180); both secondary). No Google page found that names the version for this build.
- Update support: "at least 3 years from when your device first became available on the Google Store in the US"; for Pixel Watch 2 (launched October 2023) the guaranteed end date is October 2026 ([Google Pixel Watch software update policy](https://support.google.com/product-documentation/answer/12799779?hl=en); accessed 2026-10-04). The 9to5Google September 2026 article does not mention end of support.
- Precedent: the original Pixel Watch did not get Wear OS 6 after its guarantee ended ([9to5Google, 2025-10-27](https://9to5google.com/2025/10/27/pixel-watch-october-update/); secondary, via search snippet).
- Check on the watch: Settings > System > About > Versions (per the Google Pixel Watch help search snippet, [source](https://support.google.com/product-documentation/answer/12799779?hl=en); accessed 2026-10-04).

## 2. On-watch speech-to-text for a third-party app

Documented:
- Wear OS docs say to get free-form speech by calling the system Speech Recognizer activity with `ACTION_RECOGNIZE_SPEECH` (sample uses `EXTRA_LANGUAGE_MODEL = LANGUAGE_MODEL_FREE_FORM`, `EXTRA_PROMPT`, result in `EXTRA_RESULTS`). Every Wear OS device has a microphone ([Voice input on Wear OS](https://developer.android.com/training/wearables/user-input/voice); updated 2024-11-12).
- Same page: Voice Actions and Assistant App Actions are not supported on Wear OS except in China (2024-11-12).
- `RecognizerIntent` docs: launching can throw `ActivityNotFoundException` if no recognizer activity exists, so guard it ([RecognizerIntent reference](https://developer.android.com/reference/android/speech/RecognizerIntent); accessed 2026-10-04).
- `EXTRA_PREFER_OFFLINE` is a boolean hint that the recognizer should prefer offline recognition when available (same reference; accessed 2026-10-04). It is a preference only; the fetch did not confirm its API level, so that is Not verified.
- `SpeechRecognizer`: `createSpeechRecognizer`, `isRecognitionAvailable`; `createOnDeviceSpeechRecognizer` and `isOnDeviceRecognitionAvailable` are API 31+; `RECORD_AUDIO` runtime permission required ([SpeechRecognizer reference](https://developer.android.com/reference/android/speech/SpeechRecognizer); accessed 2026-10-04). The watch is at least API 36 (Wear OS 6; Wear OS 7 is Android 17, whose API level was not verified here), so the API 31 requirement is met.

Only confirmable on the real device:
- Whether a recognizer activity (for `RecognizerIntent`) and a recognition service (for `SpeechRecognizer`) are present and working on this Pixel Watch 2 build.
- Whether `isOnDeviceRecognitionAvailable()` returns true, and whether an offline language pack is installed, so that recognition works with no Wi-Fi. Nothing fetched documents offline dictation on Pixel Watch 2.
- Whether recognition with Wi-Fi only (phone away) works through the system recognizer.
- RemoteInput / Wear text input: I could not fetch a Wear text-input page (both candidate URLs returned 404), so what keyboard/voice options the Wear IME offers is Not verified. The packaging page lists "Missing notifications/RemoteInput" as a Play rejection reason ([Package Wear OS apps](https://developer.android.com/training/wearables/packaging); accessed 2026-10-04), which says nothing about voice.

## 3. How a third-party app reaches the internet

- Direct Wi-Fi: when a phone is unavailable the watch uses Wi-Fi (and cellular, if hardware supports) directly; HTTP, TCP, UDP supported; `android.webkit` APIs (incl. `CookieManager`) not available ([Network access on Wear OS](https://developer.android.com/training/wearables/data/network-access); updated 2026-09-22).
- Bluetooth proxy: when a phone is connected via Bluetooth, traffic is "typically proxied through it"; the platform handles transitions automatically (same page, 2026-09-22).
- LTE: N/A for this Wi-Fi model.
- High-bandwidth: call `ConnectivityManager.requestNetwork` with a `NetworkRequest` for `TRANSPORT_WIFI`; in `onAvailable` use `bindProcessToNetwork(network)`; release with `bindProcessToNetwork(null)` and `unregisterNetworkCallback` to save battery (same page, 2026-09-22).
- No saved Wi-Fi: launch the Wi-Fi add-network settings via action `com.google.android.clockwork.settings.connectivity.wifi.ADD_NETWORK_SETTINGS`; needs `CHANGE_WIFI_STATE` (same page, 2026-09-22).
- Background work: use WorkManager with network constraints; account for Doze (same page, 2026-09-22).
- Data Layer API: syncs data with a paired Android phone only; does not work with iOS or when no paired phone is connected. Docs advise not relying on it as the primary mechanism and to use standard network APIs ([Data Layer overview](https://developer.android.com/training/wearables/data/data-layer); updated 2026-09-28).
- Manifest: standalone apps declare `com.google.android.wearable.standalone` = true ([Package Wear OS apps](https://developer.android.com/training/wearables/packaging); accessed 2026-10-04).
- Not documented in fetched pages: exact behaviour of a plain HTTP call with phone disconnected and Wi-Fi off, and the power cost of the Wi-Fi radio on this watch; test on device.

## 4. Toolchain

- Android Studio: latest stable is Android Studio Rabbit 1 | 2026.2.1, released 2026-04-28 ([Studio releases](https://developer.android.com/studio/releases); accessed 2026-10-04; also [download page](https://developer.android.com/studio), accessed 2026-10-04). Rabbit 2 (2026.2.2) is Canary only on the preview page ([Preview](https://developer.android.com/studio/preview); accessed 2026-10-04). That page also still listed Rabbit 1 RC 2, so it appears stale; the releases page is taken as authoritative.
- Kotlin: latest stable 2.4.20, released 2026-09-07 ([Kotlin releases](https://kotlinlang.org/docs/releases.html); accessed 2026-10-04). Whether Rabbit 1 and its Android Gradle Plugin pair cleanly with Kotlin 2.4.20 is Not verified.
- Compose for Wear OS: `androidx.wear.compose` 1.7.0 stable (2026-09-23), pre-release 1.7.0-rc01 (2026-09-09); artifacts include compose-foundation, compose-material3, compose-navigation, compose-navigation3, compose-ui-tooling. `compose-material` is superseded by `compose-material3` ([androidx wear-compose releases](https://developer.android.com/jetpack/androidx/releases/wear-compose); accessed 2026-10-04).
- Target/min SDK: Play requires new apps and updates for Wear OS to target API 35 or higher (standard apps API 36), effective August 31, 2026; extension to November 1, 2026 available ([Play target API requirements](https://developer.android.com/google/play/requirements/target-sdk); updated 2026-10-01). To target Wear OS 6 use `compileSdk = 36`, `targetSdk = 36` ([Wear OS 6 setup](https://developer.android.com/training/wearables/versions/6/setup); updated 2026-03-05). Play does not apply to sideloading, so these are not blockers here. A minSdk requirement for Wear apps was not found; Pixel Watch 2 runs API 36, so minSdk is your choice. Not verified: what minSdk is sensible for compatibility.
- Wear OS 5 = Android 14 (API 34) ([Wear OS 5 changes](https://developer.android.com/training/wearables/versions/5/changes); updated 2026-03-05).
- ADB over Wi-Fi ([Debug Wear OS over Wi-Fi](https://developer.android.com/training/wearables/get-started/debug-wifi); updated 2026-09-08):
  1. Needs ADB 30.0.0 or higher; PC and watch on the same Wi-Fi network (enterprise AP isolation may block it; use a hotspot).
  2. On watch: enable developer options, then Settings > Developer options > ADB debugging on, Wireless debugging on, choose Allow / Always allow on this network.
  3. Pair once: Settings > Developer options > Wireless debugging > Pair new device; note code, IP, port; run `adb pair ip-address:pairing-port` and enter the code.
  4. Connect: use the IP and (different) connection port shown under Wireless debugging; run `adb connect ip-address:connection-port`; verify with `adb devices`.
  5. Reconnect after restarting wireless debugging or changing networks. Troubleshooting: `adb kill-server`, `adb start-server`, toggle wireless debugging.
  - Bluetooth debugging has not been supported since Wear OS 3 ([Debugging a Wear OS app](https://developer.android.com/training/wearables/get-started/debugging); updated 2026-08-25).
- Did Wear OS 5/6 change the setup? The current debug-over-Wi-Fi page lists no version-specific differences, and the Wear OS 5 and 6 behavior-change pages (links above) list no ADB/debugging changes. Menu labels on this watch's build still need on-device confirmation.
- Enabling developer options on the watch (tap build number) is linked from the page to [dev-options](https://developer.android.com/studio/debug/dev-options#enable); I did not fetch it, so the exact steps are Not verified.

## Implications for pixel-claude

- Voice: start with `RecognizerIntent` (documented Wear pattern) and handle `ActivityNotFoundException`; treat `SpeechRecognizer` / on-device as an experiment gated by `isOnDeviceRecognitionAvailable`.
- Network: call the Claude API directly over HTTPS; on this Wi-Fi-only watch, expect the phone Bluetooth proxy when paired and nearby and Wi-Fi otherwise; request Wi-Fi via `requestNetwork` only for heavy transfers and release it.
- Do not rely on the Data Layer for core function (needs a paired Android phone).
- Target API 36 and Material 3 for Wear (`androidx.wear.compose:compose-material3:1.7.0`); sideload via Wireless debugging.
- The update guarantee ends October 2026; the watch may stop receiving new OS versions, but the installed one remains usable.

## Not verified / test on device

- Whether system `RecognizerIntent` works on the Pixel Watch 2 and what UI it shows.
- Whether on-device/offline recognition works (`isOnDeviceRecognitionAvailable`, language pack, `EXTRA_PREFER_OFFLINE` effect).
- Wear text input (RemoteInput / keyboard) voice options; no fetchable Wear text-input page found.
- `EXTRA_PREFER_OFFLINE` API level (fetch was non-specific).
- Exact Wear OS version label currently on the watch (secondary sources say Wear OS 7 since June 2026, Sept 2026 build CP3A.260905.002.E1; Android 17 API level not verified). Pixel Watch build and version facts came from secondary sources (9to5Google), not Google pages.
- Behaviour with phone disconnected, Wi-Fi radio power, Wi-Fi reconnect behaviour.
- Kotlin 2.4.20 / Android Studio Rabbit 1 / AGP compatibility.
- Whether Google extends Pixel Watch 2 support past October 2026.
- Developer options enable steps (build-number tap) and exact menu names on this build.

## Sources

- https://developer.android.com/training/wearables/versions/6/changes (accessed 2026-10-04)
- https://developer.android.com/training/wearables/versions/6/setup (2026-03-05)
- https://developer.android.com/training/wearables/versions/5/changes (2026-03-05)
- https://support.google.com/product-documentation/answer/12799779?hl=en (accessed 2026-10-04)
- https://9to5google.com/2025/10/08/pixel-watch-wear-os-6-update/ (2025-10-08, secondary)
- https://9to5google.com/2025/12/09/pixel-watch-december-2025-update/ (2025-12-09, secondary)
- https://9to5google.com/2025/10/27/pixel-watch-october-update/ (2025-10-27, secondary)
- https://9to5google.com/2026/09/15/pixel-watch-september-2026-update/ (2026-09-15, secondary)
- https://android-developers.googleblog.com/2026/05/whats-new-wear-os-7.html (2026-05-19)
- https://9to5google.com/2026/06/16/wear-os-7-pixel-watch/ (2026-06-16, secondary)
- https://jetstream.blog/?p=224180 (Sept 2026, secondary)
- https://developer.android.com/studio (Rabbit 1 2026.2.1, dated 2026-04-28; re-checked 2026-10-04)
- https://developer.android.com/training/wearables/user-input/voice (2024-11-12)
- https://developer.android.com/reference/android/speech/RecognizerIntent (accessed 2026-10-04)
- https://developer.android.com/reference/android/speech/SpeechRecognizer (accessed 2026-10-04)
- https://developer.android.com/training/wearables/data/network-access (2026-09-22)
- https://developer.android.com/training/wearables/data/data-layer (2026-09-28)
- https://developer.android.com/training/wearables/packaging (accessed 2026-10-04)
- https://developer.android.com/studio/releases (accessed 2026-10-04)
- https://developer.android.com/studio (accessed 2026-10-04)
- https://developer.android.com/studio/preview (accessed 2026-10-04)
- https://kotlinlang.org/docs/releases.html (accessed 2026-10-04)
- https://developer.android.com/jetpack/androidx/releases/wear-compose (accessed 2026-10-04)
- https://developer.android.com/google/play/requirements/target-sdk (2026-10-01)
- https://developer.android.com/training/wearables/get-started/debug-wifi (2026-09-08)
- https://developer.android.com/training/wearables/get-started/debugging (2026-08-25)
