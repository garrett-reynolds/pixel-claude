# Pixel Watch 2: can a foreground app receive crown press / side button / crown rotation?

Access date for all sources: 2026-10-04.

## Question
On a Pixel Watch 2 (Wi-Fi) on current Wear OS, can a third-party foreground app receive the CROWN press (primary stem) and, separately, the SIDE BUTTON press, via onKeyDown with KEYCODE_STEM_PRIMARY / STEM_1 / STEM_2? Or does the system always take them? Is crown ROTATION available to apps?

## Short answer
- Crown press (primary stem): the docs do not document app delivery, and the evidence points to it NOT being available. Confidence: medium-low that apps cannot get it. KeyEvent defines KEYCODE_STEM_PRIMARY as "Main power/reset button on watch", and the Wear physical-buttons page lists only STEM_1/2/3 as app-handleable. Google Help says a crown press opens the app list. No primary source states "apps can't receive it", and I could not test on a device.
- Side button press: not verifiable. Google Help gives it system roles (press and hold = Assistant/Gemini; "Power button ends call" option; triple-tap for TalkBack during setup). Whether PW2 exposes it to apps as STEM_1 is not documented. Confidence: low either way. Needs an on-device test.
- Crown rotation: yes. Confidence: high. Docs say rotary input (rotating side button, bezels) is available to apps, with Compose APIs (onRotaryScrollEvent; built-in support in ScalingLazyColumn / TransformingLazyColumn / ScreenScaffold).

## Findings

### 1. Keycode meanings (KeyEvent reference, "Last updated 2026-08-03 UTC")
- KEYCODE_STEM_PRIMARY: "Primary stem key for Wear. Main power/reset button on watch." Value 264, API 24.
- KEYCODE_STEM_1/2/3: "Generic stem key 1/2/3 for Wear." Values 265/266/267, API 24.
- The reference does not say whether STEM_PRIMARY is reserved or withheld from apps. The description ("power/reset") only implies a system role.
- Source: https://developer.android.com/reference/android/view/KeyEvent

### 2. What the Wear docs say apps can handle (physical buttons page, "Last updated 2026-09-22 UTC")
- It says "There are a number of possible button keycodes that your app can handle" and lists KEYCODE_STEM_1 and KEYCODE_STEM_2 in prose. A metadata table maps STEM_1/2/3 to multifunction buttons 1/2/3, so the page is inconsistent on STEM_3. STEM_PRIMARY is not named as handleable anywhere on the page.
- The sample onKeyDown handles only STEM_1 and STEM_2 (checks repeatCount == 0).
- WearableButtons.getButtonCount(): "This method includes the power button"; "subtract one from the count, since the first button is always the power button." The page also says "Wear OS devices always have, at minimum, one button: the power button. Beyond that, zero or more multifunction buttons might be present" and "you can assign multifunction buttons to actions for when your app is in foreground." Only multifunction buttons are offered to apps; the power button is not.
- The page does not say STEM_PRIMARY is blocked; it just never names it for apps.
- Source: https://developer.android.com/training/wearables/user-input/physical-buttons
- Verification: the quotes in this section were checked against the raw HTML of the page (curl + grep, 2026-10-04). The raw text confirms "KEYCODE_STEM_PRIMARY" does not appear anywhere on the page.

### 3. Pixel Watch 2 controls and system assignments (Google Pixel Watch Help)
- PW2 has a crown and a side button next to it. Google does not state which is the "primary stem" in Android terms. KeyEvent's "main power/reset" and Help's "press and hold the crown for about 3 seconds" (power on / restart) suggest the crown maps to STEM_PRIMARY. This is an inference, not documented.
- Crown: press = open app list; press and hold ~3 s = power on / restart; rotate = wake (accessibility gesture list). https://support.google.com/googlepixelwatch/answer/12651780 and https://support.google.com/googlepixelwatch/answer/12658379 (no last-updated date shown on either).
- Side button: press and hold = Google Assistant/Gemini (https://support.google.com/googlepixelwatch/answer/12677020, no date shown). The "Power button ends call" accessibility option ends a call on side-button press; triple-tap during setup turns on TalkBack (answer/12658379).
- Naming conflict: Help calls the side-button call-ending setting "Power button ends call", which hints the system treats the side button as a power-type key. That conflicts with the crown-as-power inference, so the mapping must be tested.
- Crown double-press (Google Pay) and side-button press (recent apps) appeared only in carrier guides (O2, Vodafone, EE), which are not primary sources and cover the Wear OS 4 launch build. I did not find them on Google pages. Do not rely on them.
- Customizable buttons: I found no Google Help page confirming the crown or side button is user-customizable on PW2. Not verified, so the effect on app delivery is unknown.

### 3b. getButtonCount on PW2
Not verifiable from primary sources. Docs describe only the contract (power button counted first). No Google page lists the PW2 value.

### 4. Rotation (rotary input page, "Last updated 2026-10-01 UTC")
- "Rotary input refers to input from pieces of your watch that spin or rotate"; sources: rotating side button (RSB), physical bezel, touch bezel. The PW2 crown is a rotating crown, i.e. the RSB class (my inference from Help's "Rotate crown to wake").
- Compose: onRotaryScrollEvent modifier with focusRequester/focusable(); built-in rotary support in ScalingLazyColumn, TransformingLazyColumn, Picker, AppScaffold/ScreenScaffold.
- Source: https://developer.android.com/training/wearables/user-input/rotary-input
- MotionEvent AXIS_SCROLL: NOT confirmed on the fetched page. I did not check the MotionEvent reference or View-based rotary docs. Unverified.
- Delivery on a real PW2 was not tested, but this is the documented standard path.

## Implications for the watch-screen design
- Do not make crown press the only way to start New chat. Plan for the system consuming it (app list). Keep an on-screen New chat control.
- Long-press on Answer as the backup is the right design: touch-only, no dependence on stem keys.
- The side button is also a poor primary trigger (Assistant/Gemini on hold, call-ending role). Treat any STEM_1 delivery as a bonus after testing.
- Crown rotation is safe to use for scrolling the transcript/answer (ScalingLazyColumn / TransformingLazyColumn rotary support).

## Unverified items and on-device test
Unverified: (a) whether STEM_PRIMARY reaches apps on PW2; (b) which physical control maps to STEM_PRIMARY vs STEM_1; (c) side-button delivery and customizability; (d) getButtonCount value; (e) AXIS_SCROLL specifics.

Test on a PW2 over adb, with a minimal Activity:
1. Override onKeyDown and onKeyUp; log `Log.d("KEYTEST", "down keyCode=$keyCode name=${KeyEvent.keyCodeToString(keyCode)} repeat=${event?.repeatCount}")` and return true. In onCreate log WearableButtons.getButtonCount(this) and getButtonInfo(this, KEYCODE_STEM_1/2/3/PRIMARY) (androidx.wear:wear-input).
2. On the PC run `adb logcat -s KEYTEST`. Press crown short, crown long (release before 3 s, which restarts the watch), side button short, side button long, and double presses. Note which events reach the app and whether the system also acts.
3. Raw events: `adb shell getevent -l` while pressing each control. This shows the kernel sends events but does not prove framework delivery to the app.
4. Rotation: log onGenericMotionEvent (ACTION_SCROLL, AXIS_SCROLL) and a Compose onRotaryScrollEvent handler.
Success: STEM_PRIMARY logs down/up while foreground means crown press is usable. Nothing logged while getevent shows events means the system consumes it.

## Sources (accessed 2026-10-04)
- https://developer.android.com/training/wearables/user-input/physical-buttons (last updated 2026-09-22 UTC)
- https://developer.android.com/training/wearables/user-input/rotary-input (last updated 2026-10-01 UTC)
- https://developer.android.com/reference/android/view/KeyEvent (last updated 2026-08-03 UTC)
- https://support.google.com/googlepixelwatch/answer/12651780 (no date shown)
- https://support.google.com/googlepixelwatch/answer/12658379 (no date shown)
- https://support.google.com/googlepixelwatch/answer/12677020 (no date shown)
- Not relied on (non-primary): carrier guides at o2.co.uk, deviceguides.vodafone.co.uk, deviceguides.ee.co.uk
