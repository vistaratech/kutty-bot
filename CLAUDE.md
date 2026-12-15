# KuttyBot: notes for Claude Code

This repo has two parts:

- `app/`: Android app (Kotlin + Jetpack Compose). The phone sits in the robot as its face, and the same app works as a remote.
- `firmware/KuttyBot/KuttyBot.ino`: ESP32-C3 firmware for the self-balancing base (MPU6050 + DRV8833 + 2 TT motors).

The app and firmware build and the unit tests pass (`testDebugUnitTest`), but v2 has not been tried on a real robot yet. Keep the UI design as it is: cream #FEF5E1 background, chunky ink outlines with hard shadows, colourful tiles and pixel eyes.

## Build the APK (Windows, macOS or Linux)

1. **JDK 17.** If Android Studio is installed, use its bundled JBR. Otherwise install Temurin 17 and set `JAVA_HOME`.
2. **Android SDK.**
   - If Android Studio is installed, the SDK is at `%LOCALAPPDATA%\Android\Sdk` on Windows or `~/Library/Android/sdk` on macOS.
   - Otherwise download the "command line tools only" package from developer.android.com/studio, then run:
     ```
     sdkmanager --sdk_root=<SDK> "platform-tools" "platforms;android-36" "build-tools;36.0.0"
     sdkmanager --sdk_root=<SDK> --licenses
     ```
3. **local.properties.** Create this file in the repo root with one line: `sdk.dir=<SDK path>`. On Windows, escape the backslashes (`C\:\\Users\\...`).
4. **Fonts (optional).** The app falls back to system fonts if these files are missing.
   - `app/src/main/assets/fonts/Fredoka.ttf` from https://github.com/google/fonts/raw/main/ofl/fredoka/Fredoka%5Bwdth,wght%5D.ttf
   - `app/src/main/assets/fonts/Silkscreen-Regular.ttf` from https://github.com/google/fonts/raw/main/ofl/silkscreen/Silkscreen-Regular.ttf
5. **Firmware inside the app (optional).** `tools/bundle-firmware.ps1` compiles the firmware and copies it to `app/src/main/assets/firmware/` (git-ignored), so Settings can update robots over Bluetooth.
6. **Build.** `gradlew.bat assembleDebug` (or `./gradlew assembleDebug`). Checks: `testDebugUnitTest lintDebug`. Release: `bundleRelease` (R8 on; signed if `keystore.properties` exists, see `app/build.gradle.kts`).
7. **Output.** `app/build/outputs/apk/debug/app-debug.apk`. Install with `adb install -r` or copy it to the phone.

Pinned versions: AGP 8.12.0, Gradle 8.14.3, Kotlin 2.0.21, Compose BOM 2024.12.01, compileSdk/targetSdk 36, minSdk 26. CameraX 1.4.1 and ML Kit face-detection 16.1.7. Lint lists newer AndroidX versions; upgrade them together and re-test.

## Flash the firmware

arduino-cli with the esp32 core 3.x (tested with 3.3.11). Default partition scheme (it has the two OTA slots).

```
arduino-cli core install esp32:esp32
arduino-cli compile --fqbn esp32:esp32:esp32c3:CDCOnBoot=cdc firmware/KuttyBot
arduino-cli upload  --fqbn esp32:esp32:esp32c3:CDCOnBoot=cdc -p <PORT> firmware/KuttyBot
```

No extra libraries: Wire, Preferences, Update and the ESP32 BLE library from the core. Protocol v2 is documented at the top of the .ino (owner code `H,<code>`, OTA `U,...`, version in the `Q` reply). Bump `FW_VERSION` when the firmware changes; the app offers the update when the bundled version is newer.

## Layout

- `KuttyApp.kt`: app-wide objects (settings, robot link, voice, camera, reminders) and the foreground service switch.
- `MainActivity.kt`: per-app language (wraps the base context, restarts on change), screen switching, owner-code and robot-picker dialogs. FACE is full screen; the others sit inside safe-drawing insets.
- `AppViewModel.kt`: UI state, voice command handling, AI chat and AI action tags, games, beat dance, block-coding runner, timer, reminders, firmware update, delete-all-data.
- `data/Settings.kt`, `data/SecureStore.kt`: prefs; the AI key is encrypted with an Android Keystore key and `kutty_secure` is excluded from backup (`res/xml`).
- `i18n/Lang.kt`: app languages (en, ta = Tanglish, hi, es) and their speech/TTS locales. UI text is in `res/values*/strings.xml`; every key must exist in all four files (lint fails otherwise).
- `robot/Protocol.kt`: pure parsing/formatting of the BLE text protocol. `robot/RobotBle.kt`: robot picker, owner code, retries, legacy 1.x support, OTA. `robot/RobotService.kt`: connectedDevice foreground service.
- `brain/LanguagePacks.kt` + `brain/Brain.kt`: whole-word command parser per language, AI tag extraction, optional Claude/Gemini client with the user's own key (kids mode prompt).
- `voice/Voice.kt`: SpeechRecognizer and TextToSpeech in the app language. `voice/BeatDetector.kt`: mic beat detection for the dance party.
- `vision/FaceTracker.kt`: front camera with ML Kit, used by Follow me, Peekaboo and the desk greeting (opt-in).
- `agent/Reminders.kt`: daily reminders with exact alarms when allowed, re-armed by `BootReceiver`.
- `program/Program.kt`: block-coding model and text codec.
- `ui/*`: Face, Home, Drive, Talk, Games, Agent, Code, Settings, Onboarding, shared robot cards, permission helper, canvas icon set.
- `app/src/test`: JVM unit tests for the pure logic.
- `.github/workflows/ci.yml`: compiles the firmware, bundles it, runs tests + lint, builds the APK and AAB.
