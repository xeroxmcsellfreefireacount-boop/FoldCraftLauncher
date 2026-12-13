# XEROX Launcher – v7

This source package merges the user's `XEROX-v4.zip` changes into the complete
`FoldCraftLauncher-1.3.5.2` source tree and adds the manual device-layout profile
and floating control edit-bar positioning fixes.

## Changes in this hotfix

- No first-launch prompt: one build for both phone and tablet (Default profile, behavior unchanged).
- Optional profile (Default / Mobile / Tablet) is saved in the `launcher` SharedPreferences under `xerox_device_mode`.
  `xerox_device_mode`; there is no automatic device-type detection.
- Change it from Launcher Settings > Performance profile; the choice applies immediately on tap.
- The in-game control edit bar waits for a valid measured size before positioning.
- The edit bar is re-positioned when the live game window changes size and is
  clamped/scaled against the current game window bounds.
- Mobile and tablet profiles use different edit-bar button density.

## Version

- Android `versionCode`: 1370
- Android `versionName`: `1.3.5.2-XEROX-v7`

## Build status

The source changes and XML resources were statically checked. An Android APK was
not built in this environment: the Gradle wrapper could not download Gradle
8.14.4 because network access to `services.gradle.org` was unavailable, and no
Android SDK installation was present. Do not treat this package as an installable
APK until it is built and tested on Android devices.
