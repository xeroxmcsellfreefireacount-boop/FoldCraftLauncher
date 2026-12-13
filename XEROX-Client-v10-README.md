# XEROX Client v10 — Source Build

This is the complete Android source tree based on FoldCraftLauncher 1.3.5.2 with the XEROX v9 engineering overlay and the v10 branding / features in this package.

## Included in v10

- App identity changed to **XEROX Client** (the application remains a Minecraft launcher, as requested).
- Android home-screen dynamic shortcuts: **Play MC** (starts the currently selected Minecraft profile), **Mods** (opens XEROX Mod Center), **HUD Edit** (opens the controller/HUD editor), and **AI Help** (opens the XEROX assistant). Long-press the app icon to view shortcuts; Android may expose them differently by launcher.
- The existing download/mod browser is branded **XEROX Mod Center** in its main navigation title. Existing mod and modpack workflows are retained.
- XEROX Performance Engine profiles: Adaptive, Maximum FPS, Balanced, and Battery Saver, plus restore-original. Presets only modify settings already present in the user's `options.txt` and keep `.xerox.bak` backups.
- XEROX AI Assistant: an offline, device-aware rules-based helper that reads basic Android device/RAM information locally and gives starting recommendations. It is not a cloud generative AI service and does not upload device information.
- Existing XEROX floating Quick Settings and in-game control edit-bar work from the v9 overlay are preserved.

## Important technical limits

- Adaptive performance is a conservative heuristic based mainly on Android low-RAM status and total RAM. It does not claim to measure in-game FPS or GPU temperature, and it does not automatically switch renderers. Renderer compatibility must be tested against the actual GPU, driver, Minecraft version, and mods.
- Play MC launches the selected Minecraft profile. It cannot directly select/open a particular save world from Android without a supported in-game integration.
- HUD Edit opens the launcher's existing controller/HUD editing page. It does not add an in-game client mod.
- The requested future in-game Client architecture is not bundled as a Minecraft mod; this package remains the Android launcher app branded as XEROX Client.

## Build

Requirements from the project configuration:

- JDK 17 or newer (JDK 21 is suitable)
- Gradle 8.14.4 via the included wrapper
- Android SDK matching the configured compile SDK
- Android NDK `27.0.12077973`

From the project root:

```bash
./gradlew assembleDebug
```

or, after configuring the signing environment and Android SDK:

```bash
./gradlew assembleRelease
```

APK output is under `FCL/build/outputs/apk/`.

## Validation status

- XML resources were parsed successfully.
- Source-level integration and resource references were reviewed.
- An Android Gradle compile/APK build could not be completed in the build environment because the Gradle 8.14.4 distribution could not be downloaded (`services.gradle.org` was unreachable) and no Android SDK was installed. Therefore this source package must be compiled and tested on an Android build machine before treating it as an installable release.
