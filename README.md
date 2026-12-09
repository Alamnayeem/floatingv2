# Floating Friends V2

A lightweight Android floating-companion app with downloadable character packs,
real GIF/PNG animation, customization and an optional self-hosted backend.

## What is in this folder

```
.
├── app/                     Android app (Kotlin, no Compose, no heavy libraries)
├── .github/workflows/       GitHub Actions: builds the APK for you
├── admin-dashboard/         Web admin panel (plain HTML/CSS/JS + small Node server)
├── backend/                 Free-tier Node/Express + SQLite API
├── docs/                    Pack format, backend setup, release checklist
├── sample-packs/            Example character packs to test the importer
├── prebuilt/                APK produced from this source (debug-signed)
└── tools/                   Helper script that builds a character pack
```

## Build the APK with GitHub (beginner steps)

1. Create a new **empty** GitHub repository.
2. Upload the **contents of this folder** (not the folder itself) to the repository.
3. Open the **Actions** tab, choose **Build Floating Friends V2 APK**, press **Run workflow**.
4. When it finishes, open the run and download **floating-friends-v2-debug-apk**.
5. Unzip that download and install the `.apk` on your phone. Allow "install unknown apps" when asked.

No SDK, keystore or secret file is needed. The release build uses the debug signing key,
so it installs directly; replace it with your own keystore before publishing to Play.

**Already built for you:** `prebuilt/FloatingFriends-v2.0.0-debug.apk` is the APK produced
by a real local build of this exact source. You can install it right away and skip GitHub
for the first try. See `docs/VERIFICATION.md` for what was and was not tested.

## Tests

```bash
gradle :app:testDebugUnitTest        # 28 JVM unit tests: pack validation, movement, timing
```

Results are summarised in `docs/VERIFICATION.md`.

## Build locally (optional)

```bash
export ANDROID_SDK_ROOT=$HOME/Android/Sdk
./gradlew assembleDebug        # or: gradle assembleDebug
```

Requires JDK 17 and Android SDK platform 34. The wrapper (script + JAR) is committed, and
the GitHub workflow uses the Gradle action, so either path works.

## First run

1. Open the app, press **Start floating**, allow "display over other apps".
2. Drag the friend to move it, tap to say hi, double-tap to play, long-press for options.
3. **My friends → Import** installs a `.zip` character pack (see `docs/PACK_FORMAT.md`).
4. **Customize** changes size, speed, tint and effects; everything saves automatically.

## Offline first

The app is fully usable with no server: the four bundled friends, pack import,
customization, overlay and orders history all work locally. Only the remote catalog,
premium approval and announcements need the backend. Configure it in **Settings → Set backend URL**
or by setting `DEFAULT_BACKEND_URL` in `app/build.gradle.kts`.

## Premium and payments

Premium content is unlocked **only** by a server response from an administrator-approved
order. The app never unlocks anything from a transaction ID, a screenshot or a local flag.
See `docs/BACKEND.md` for the manual payment workflow and the legal note about using a
personal bKash number for commercial payments.

## Licence

App code: MIT. Artwork in `app/src/main/assets/characters` is original to this project.
