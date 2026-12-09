# Build verification

This build was actually compiled. Results below are from a clean Linux machine with
JDK 17 (Temurin 17.0.21), Android SDK platform 34, build-tools 34.0.0, Gradle 8.7,
AGP 8.5.2 and Kotlin 1.9.24.

## Commands run

```bash
gradle :app:compileDebugKotlin --no-daemon   # BUILD SUCCESSFUL
gradle assembleDebug --no-daemon             # BUILD SUCCESSFUL (19s, warm cache)
```

## Results

| Check | Result |
| --- | --- |
| Kotlin compilation | Passed, 0 errors, 0 warnings in app code |
| Resource linking (aapt2) | Passed |
| DEX / packaging | Passed, 1 `classes.dex`, 910 entries |
| APK output | `app/build/outputs/apk/debug/app-debug.apk` (12.1 MB) |
| APK signature | Valid, debug certificate (`CN=Android Debug`) |
| Manifest package | `com.floatingfriends`, versionCode 2, versionName 2.0.0 |
| SDK levels | minSdk 30, targetSdk 34, compileSdk 34 |
| Bundled assets | 4 characters × (sheet.png, preview.png, meta.properties, character.json) |

A ready-to-install copy is in `prebuilt/FloatingFriends-v2.0.0-debug.apk`.

## Errors found and fixed during verification

1. `MovementEngine` compared `Long` time against `Float` fields (two sites).
2. `Ui.card()` assigned to `MaterialCardView` properties that are setter-only
   (`radius`, `cardBackgroundColor`, `strokeColor`, `strokeWidth`, `cardElevation`).

## What is still not verified

- **Runtime behaviour on a device**: no emulator/phone was available. Overlay drag,
  GIF playback, boot restore and permission flows must be tried on hardware.
- **The two sample packs**: validated by the installer at runtime, not by the build.
- **iOS/Play Store signing**: the APK is debug-signed so it installs directly; make a
  keystore before publishing to Google Play.
