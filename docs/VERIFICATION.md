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

## Automated unit tests (executed)

```bash
gradle :app:testDebugUnitTest --no-daemon   # BUILD SUCCESSFUL
```

| Suite | Tests | Result |
| --- | --- | --- |
| `CharacterParserTest` | 14 | passed |
| `MovementEngineTest` | 6 | passed |
| `AnimationTimingTest` | 8 | passed |
| **Total** | **28** | **28 passed, 0 failed** |

Raw JUnit XML is written to `app/build/test-results/testDebugUnitTest/` after a run.

What these tests actually prove:

- Pack metadata parsing: valid sprite-sheet packs load with correct id, version, premium
  flag, movement style, speed, size and FPS; missing optional fields fall back to
  documented defaults.
- Rejection rules: wrong format version, invalid/unsafe ids, missing sprite sheet,
  frame grid larger than the frame count, missing name, unknown animation type,
  malformed JSON, and path traversal (`../`, absolute paths, backslashes, `~`, `.exe`).
- Built-in `meta.properties` parsing, including clamping of out-of-range FPS and size.
- Movement for all five styles stays fully on screen over 600 simulated frames;
  `placeAt` clamps; crawl settles low; zero/huge frame deltas are ignored; hop rises;
  crawl changes facing in both directions.
- Animation timing: frame advances at the expected FPS step, loops correctly, holds the
  last frame when not looping, ignores negative time, clamps FPS, and never returns an
  index outside the frame range.

Two real defects were found by these tests and fixed:

1. `AnimationTiming` wrapped to frame 0 at the end of a non-looping animation instead of
   holding the final frame (the old code applied the modulo before clamping).
2. `Character.file()` was asserted wrongly by the test; the method itself was correct and
   the test now checks that an installed character resolves a real file.

## Errors found and fixed during verification

1. `MovementEngine` compared `Long` time against `Float` fields (two sites).
2. `Ui.card()` assigned to `MaterialCardView` properties that are setter-only
   (`radius`, `cardBackgroundColor`, `strokeColor`, `strokeWidth`, `cardElevation`).

## Emulator attempt (not completed)

A headless Android 14 emulator was prepared to run the app. The sandbox allowed KVM but
the device never left `offline` state and the container memory limit killed the process,
so **no on-device test result exists**. Nothing was changed in the app afterwards.

## What is still not verified

- **Runtime behaviour on a device**: no emulator/phone was available. Overlay drag,
  GIF playback, boot restore and permission flows must be tried on hardware.
- **The two sample packs**: validated by the installer at runtime, not by the build.
- **iOS/Play Store signing**: the APK is debug-signed so it installs directly; make a
  keystore before publishing to Google Play.
