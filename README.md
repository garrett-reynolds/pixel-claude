# Pixel Claude

Pixel Claude is a Wear OS app for the Pixel Watch 2. It sends a spoken Question straight to the Claude API and shows the streamed Answer. It is a personal build with no client and no relay server.

**Status: prototype. Unit tested on the PC and checked by hand on a Pixel Watch 2.**

[Next steps](NEXT_STEPS.md) | [Decisions](DECISIONS.md) | [Glossary](CONTEXT.md)

![Pixel Claude signal chain: Wearer, speech input, Chat logic, Claude connection, Claude API, Answer screen](docs/pixel-claude.png)

## ⚙️ How It Works

1. **Open the app.** The app starts listening at once. There is no home screen.
2. **Speak a Question.** Android speech input turns the words into text.
3. **Send to Claude.** The app sends the Chat so far to the Claude API over HTTPS. The key is built into the app.
4. **Read the Answer.** The Answer streams onto the screen. The screen stays on while it streams.
5. **Follow up or start again.** Tap the Answer to ask a Follow-up. Long-press for about 1 second to start a New chat.
6. **Chat ends.** A Chat ends after 15 idle minutes. The next Question then starts a New chat.

If something fails, one error screen shows one reason line. Tap it to Retry.

## ✨ Features

- **Voice first.** Opening the app starts listening.
- **Fast start.** The "Ask Claude" tile opens the app from the watch face carousel.
- **Short Answers.** The system instruction asks for about 1 to 3 sentences.
- **Cut off marker.** A broken stream shows the partial Answer ending in "(cut off)".
- **Hidden app.** An Answer can finish while the app is hidden. The tile or the app icon shows it first while the Chat is still open.
- **Error screen.** The reason line is one of: no network, words not caught, Claude error, Claude took too long, "Monthly limit reached."

## 🔩 Hardware

| Part | Choice |
| --- | --- |
| Watch | Pixel Watch 2 |
| Model | `claude-sonnet-5-5` through the Claude API |

- **Spend limit.** The key comes from its own Claude Console workspace. That workspace has a USD $10 (about CAD $14) monthly spend limit.
- **PC.** A Windows PC builds the app and sideloads it over wireless ADB.

## 🧰 Setup

Run every command in Windows PowerShell. There is no separate `SETUP.md`.

### Requirements

| Thing | Version | Notes |
| --- | --- | --- |
| JDK | 21 | `C:\Users\garrett.reynolds\AppData\Local\Programs\jdk\jdk-21.0.12.1+1` |
| Android SDK | platform 36 and 37, build-tools 36 and 37, platform-tools | `C:\Users\garrett.reynolds\AppData\Local\Android\Sdk` |
| Gradle | 9.8.0 | The wrapper `app\wearos\gradlew.bat` downloads it. |
| Android Gradle Plugin / Kotlin | 9.4.1 / 2.4.20 | Full list in `DECISIONS.md`. |
| Watch | Pixel Watch 2 | Same Wi-Fi network as the PC. |

### Steps

1. Set `JAVA_HOME` and `ANDROID_HOME`. Open a new terminal after you set them:

   ```powershell
   setx JAVA_HOME "C:\Users\garrett.reynolds\AppData\Local\Programs\jdk\jdk-21.0.12.1+1"
   setx ANDROID_HOME "C:\Users\garrett.reynolds\AppData\Local\Android\Sdk"
   ```

2. Copy the key template. Run this in the repo root:

   ```powershell
   Copy-Item config\config.example.properties config\claude.local.properties
   ```

3. Open `config\claude.local.properties`. Set `claude.apiKey=` to your key. Git ignores this file. Never commit a real key.
4. Run the tests:

   ```powershell
   cd app\wearos
   .\gradlew.bat :chat:test :claude:test
   ```

   You are now in `app\wearos`. Stay there for the next steps.

5. Build the app:

   ```powershell
   .\gradlew.bat :watch:assembleDebug
   ```

   The APK is `watch\build\outputs\apk\debug\watch-debug.apk`, relative to `app\wearos`.
6. On the watch, open Settings > Developer options > Wireless debugging. Turn it on. Tap Pair new device. The watch shows an IP address, a pairing port and a code.
7. Pair the PC with the watch. Enter the code when adb asks:

   ```powershell
   & "C:\Users\garrett.reynolds\AppData\Local\Android\Sdk\platform-tools\adb.exe" pair <ip>:<pair-port>
   ```

8. Connect. Use the port on the main Wireless debugging screen. It differs from the pairing port:

   ```powershell
   & "C:\Users\garrett.reynolds\AppData\Local\Android\Sdk\platform-tools\adb.exe" connect <ip>:<port>
   ```

9. Install the APK:

   ```powershell
   & "C:\Users\garrett.reynolds\AppData\Local\Android\Sdk\platform-tools\adb.exe" install -r watch\build\outputs\apk\debug\watch-debug.apk
   ```

### Verifying it worked

```text
Performing Streaming Install
Success
```

Open Pixel Claude from the watch app list. The watch starts listening. Speak a Question and read the Answer.

### Gotchas

- **No key.** The build and tests pass without the key file. Every Question then fails with the Claude error line.
- **Key changes.** Edit the key file, then build and install again. The key is fixed at build time.
- **Environment variables.** `JAVA_HOME` and `ANDROID_HOME` show only in new terminals. An old terminal fails to find the JDK.
- **Wireless debugging port.** The watch picks a new port each time you turn Wireless debugging on. Run `adb connect` again with the new port.
- **Sleep.** The watch screen stays on for at most 30 seconds while an Answer streams.

## ⚡ Quickstart

Run from `app\wearos` after setup:

```powershell
.\gradlew.bat :chat:test :claude:test
.\gradlew.bat :watch:assembleDebug
& "C:\Users\garrett.reynolds\AppData\Local\Android\Sdk\platform-tools\adb.exe" install -r watch\build\outputs\apk\debug\watch-debug.apk
```

## 🚨 Troubleshooting

| Symptom | Fix |
| --- | --- |
| Every Question shows a Claude error | Set `claude.apiKey` in `config\claude.local.properties`. Build and install again. |
| Gradle cannot find Java | Open a new terminal. Check that `JAVA_HOME` is set. |
| `adb connect` is refused | Read the port again on the Wireless debugging screen. Pair again if needed. |
| "Monthly limit reached." | The Console workspace spend limit is used up. Raise it or wait for next month. |
| "Words not caught" | Speak again. Tap the screen to Retry. |
| Answers still come in Airplane mode | The watch uses the phone over Bluetooth. Turn Bluetooth off too to test "No network." |

## 📁 Project structure

| Path | Contents |
| --- | --- |
| `app/wearos/chat/` | Chat logic. Pure Kotlin. Unit tested. |
| `app/wearos/claude/` | Connection to the Claude API. Unit tested. |
| `app/wearos/watch/` | Wear OS app and the Fast start tile. |
| `config/` | Key template `config.example.properties`. |
| `docs/` | Signal chain diagram. `docs/agents/` says how agents read this repo. |

## 📚 Documentation

- [DECISIONS.md](DECISIONS.md): dated log of choices and versions.
- [NEXT_STEPS.md](NEXT_STEPS.md): where the project stands.
- [CONTEXT.md](CONTEXT.md): what the terms mean.
- [CODING_STANDARDS.md](CODING_STANDARDS.md): how code is written here.
- [docs/pixel-claude.html](docs/pixel-claude.html): interactive signal chain diagram.

<!-- create-readme v0.2.5 -->
