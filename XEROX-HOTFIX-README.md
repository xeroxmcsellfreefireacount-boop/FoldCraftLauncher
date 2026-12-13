# XEROX Launcher – v9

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

- Android `versionCode`: 1380
- Android `versionName`: `1.3.5.2-XEROX-v8`

## Build status

The source changes and XML resources were statically checked. An Android APK was
not built in this environment: the Gradle wrapper could not download Gradle
8.14.4 because network access to `services.gradle.org` was unavailable, and no
Android SDK installation was present. Do not treat this package as an installable
APK until it is built and tested on Android devices.


v9 engineering update:
- Reworked floating Quick Settings placement to wait for real game-window and menu-view measurements.
- Removed the premature one-shot fallback that could mark placement complete while the view was still 0x0.
- Added a safe 48dp fallback size only when the parent window is measured but the menu view is not.
- Re-clamps the floating menu after real layout/resize events and preserves the explicit Hide Menu View preference.
- Position initialization for the menu ball, FPS label, and memory label now happens after valid measurements.

Validation limitation:
- This ZIP is a patch overlay, not a complete Android project. It does not include the Gradle wrapper, full FCL source tree, Android SDK, or all dependency modules.
- The updated Java source was inspected and structurally checked, but it has not been compiled or exercised on a phone. Do not install it as an APK.
