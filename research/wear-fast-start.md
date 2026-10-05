# Pixel Watch 2: can a tile or complication open the app straight into voice input?

Access date for all sources: 2026-10-04.

## Question

Ticket #11. On a Pixel Watch 2 (Wear OS 5/6/7), can a tile, a complication, or a hardware-button binding open our Kotlin/Compose app in one tap and go straight into system speech input? What does each cost to build?

## Short answer

- **Tile, one tap to our activity: yes.** `launchAction(ComponentName, extras)` launches an activity immediately; the activity must be exported; custom Intent flags are not possible. Confidence: high (documented).
- **Complication, one tap to our activity: yes in practice, thinly documented.** `tapAction` is a `PendingIntent` on `ComplicationData`. The pages I fetched did not spell out launch behaviour or background-start limits. Confidence: medium (inference plus standard API).
- **Our complication on stock Pixel Watch faces: unverified.** No Pixel Help page found on adding other apps' complications. WFF faces do support third-party data sources in the slot model. Confidence: low for "stock faces list our app".
- **Hardware button bound to our app without code: not documented for Pixel Watch 2.** Pixel Watch Help shows only press-and-hold = assistant/Gemini. A "Customize keys/hardware buttons" setting is documented on the generic Wear OS help page only. Confidence: medium that PW2 lacks it; low for newer versions.
- **System speech input on Wear OS: documented.** `ACTION_RECOGNIZE_SPEECH` via `startActivityForResult`. Not tested on PW2. Confidence: high (docs), medium (PW2 specifically).
- **Starting speech at onCreate: no restriction found.** Our activity is launched by a user tap, so it is foreground. Confidence: medium (inference).

## Findings

### 1. Tile launching an activity (documented)

"If a user tap should immediately launch an activity, use `launchAction()`. Provide a `ComponentName` to identify the activity. The activity must be exported." Also: "it's not possible to set custom `Intent` flags." Extras are supported via `mapOf("name" to ActionBuilders.stringExtra(...))`, read back with `intent.getStringExtra()`.
Source: https://developer.android.com/training/wearables/tiles/interactions (last updated 2026-09-22 UTC).

Inference: the target is our own package; no restriction found, and we want that anyway. Add an extra such as `start_voice=true` so the activity can tell tile launches from launcher launches.

### 2. Complication tap (partly documented)

Manifest uses `android:permission="com.google.android.wearable.permission.BIND_COMPLICATION_PROVIDER"`, action `android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST`, and meta-data `SUPPORTED_TYPES` (example "SHORT_TEXT,SMALL_IMAGE") and `UPDATE_PERIOD_SECONDS`. The code sample only says "Add further optional details here such as icon, tap action, and title." The page gave no detail on `PendingIntent` launch rules.
Source: https://developer.android.com/training/wearables/complications/exposing-data (last updated 2026-10-01 UTC).

The ComplicationData reference documents `tapAction: PendingIntent?` as "The PendingIntent to send when the complication is tapped on." (checked in raw HTML; https://developer.android.com/reference/kotlin/androidx/wear/watchface/complications/data/ComplicationData, last updated 2026-08-06 UTC). I found no official sentence on background-activity-start limits for complication taps. Inference: the system sends the PendingIntent on a user tap, so the usual background-start block should not apply. Verify on device (below). Use `PendingIntent.getActivity` with `FLAG_IMMUTABLE`.

Types: `SMALL_IMAGE` or `MONOCHROMATIC_IMAGE` for an icon-only slot; `SHORT_TEXT` needs text. The page above does not detail these types, and which types a given face slot accepts is unverified.

### 3. Build cost

Tile (documented; https://developer.android.com/training/wearables/tiles/get_started, last updated 2026-09-23 UTC):
- Deps: `androidx.wear.tiles:tiles:1.6.2`, `androidx.wear.protolayout:protolayout:1.4.2`, plus `protolayout-material` and `-expression` 1.4.2.
- Manifest: `<service exported="true" permission="com.google.android.wearable.permission.BIND_TILE_PROVIDER">`, intent-filter `androidx.wear.tiles.action.BIND_TILE_PROVIDER`, meta-data `androidx.wear.tiles.PREVIEW` (a drawable).
- Code: the doc's minimal `Material3TileService` is about 10 lines. Ours also needs a clickable with `launchAction`, so roughly 30 to 50 lines (inference). The page's dependency list shows `protolayout-material`; check which artifact provides `Material3TileService`.

Complication (documented; page above):
- Dep: `androidx.wear.watchface:watchface-complications-data-source-ktx:1.2.1`.
- Manifest as in finding 2, plus a service class of roughly 30 to 40 lines (inference). Needs an icon drawable.

Simpler alternatives:
- Launcher icon: apps show in the Wear OS app launcher; zero extra code. Voice-on-open still needs the activity to start speech itself.
- Launcher shortcuts / "app shortcuts" on Wear: not found in the primary docs I fetched. Unverified.

### 4. Third-party complications on stock and WFF faces

- WFF: "Each space on the watch face for a complication is defined as a `ComplicationSlot`"; the default-provider policy lets you "optionally specify non-system providers, such as third-party providers to use by default, if they are already installed." Source: https://developer.android.com/training/wearables/wff/complications (last updated 2026-09-22 UTC). Documented: WFF slots can show third-party sources.
- Overview: "Watch faces receive data from complication data sources... Watch faces retain control over how the data is rendered." Source: https://developer.android.com/training/wearables/complications (last updated 2026-08-25 UTC).
- Pixel Help says only "Add complications if you want to display information beyond the time, like weather or step count." No mention of other apps. Source: https://support.google.com/googlepixelwatch/answer/12662644 (no date shown).
- Not confirmed: whether Google's own faces offer third-party sources in the picker. Test on device.

### 5. Hardware button without code

- Generic Wear OS Help: Wear 3 "Settings > Advanced features > Customise keys > choose button > Select an app"; Wear 2 "Settings > Personalisation > Customise hardware buttons". Source: https://support.google.com/wearos/answer/6056785?hl=en-GB (no date shown). Search snippet says it applies "if your watch has more than one button"; the Pixel Watch has one button plus crown.
- Pixel Watch Gemini page: press and hold the button above the crown activates Gemini; no option to change the button action is described. Source: https://support.google.com/googlepixelwatch/answer/16393978?hl=en (no date shown). A search snippet says side-button Gemini is Pixel Watch 5 only; not confirmed in the fetched text.
- Hand gestures: Pixel Watch 3, 4, 5 on Wear OS 6.1+ only; no custom app launch. Source: https://support.google.com/googlepixelwatch/answer/16788035?hl=en (no date shown). Not relevant to PW2.
- Net: no documented no-code button binding for PW2. Check watch Settings.

### 6. Speech input

"Call the system's built-in Speech Recognizer activity... call `startActivityForResult()` using the `ACTION_RECOGNIZE_SPEECH` action... handle the result in `onActivityResult()`." Sample sets `EXTRA_LANGUAGE_MODEL` = `LANGUAGE_MODEL_FREE_FORM` and `EXTRA_PROMPT`. Source: https://developer.android.com/training/wearables/user-input/voice (last updated 2024-11-12 UTC). Inference: use `ActivityResultContracts.StartActivityForResult` (non-deprecated); the page predates parts of the Wear OS 5 to 7 range.

## Implications for the design

- A tile with one big tap target is the primary fast start: documented path, no flag limits to design around.
- The launched activity reads an extra and calls the speech intent in `onCreate` (or first composition). Do not depend on Intent flags.
- A complication is a useful extra (always on the face) but optional until the device test passes.
- The launcher icon is the fallback; the app must work when opened normally.
- Do not design around a button remap on PW2.

## Unverified items and on-device test

1. Recogniser handler exists: `adb -s <watch> shell cmd package resolve-activity -a android.speech.action.RECOGNIZE_SPEECH`.
2. Recogniser opens: `adb -s <watch> shell am start -a android.speech.action.RECOGNIZE_SPEECH`.
3. Exported activity with extra: `adb -s <watch> shell am start -n <pkg>/.MainActivity --ez start_voice true`; confirm it opens and voice starts.
4. Install a debug build with the tile; add it in the tile editor; tap; run `adb -s <watch> logcat -s ActivityTaskManager` and look for a blocked "background activity start".
5. Repeat for the complication on a stock face and a WFF face; note which types the picker offers.
6. Check Settings for any button customisation entry; record the version with `adb -s <watch> shell getprop ro.build.version.release`.

## Sources (accessed 2026-10-04)

- https://developer.android.com/training/wearables/tiles/interactions (2026-09-22)
- https://developer.android.com/training/wearables/tiles/get_started (2026-09-23)
- https://developer.android.com/training/wearables/complications/exposing-data (2026-10-01)
- https://developer.android.com/training/wearables/complications (2026-08-25)
- https://developer.android.com/reference/kotlin/androidx/wear/watchface/complications/data/ComplicationData (2026-08-06)
- https://developer.android.com/training/wearables/wff/complications (2026-09-22)
- https://developer.android.com/training/wearables/user-input/voice (2024-11-12)
- https://support.google.com/googlepixelwatch/answer/12662644 (no date)
- https://support.google.com/googlepixelwatch/answer/16393978?hl=en (no date)
- https://support.google.com/googlepixelwatch/answer/16788035?hl=en (no date)
- https://support.google.com/wearos/answer/6056785?hl=en-GB (no date)

Not relied on (non-primary): none fetched. Facts marked "search snippet" or "search-result summary" came from search-engine summaries of primary pages and need a direct re-read.
