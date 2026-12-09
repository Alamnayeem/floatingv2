# Release checklist

## Before you upload
- [ ] `gradle assembleDebug` passes (or the GitHub Action is green).
- [ ] Open **My friends** and confirm all four built-in friends animate.
- [ ] Import `sample-packs/starter-sprite-pack.zip`, preview it, install it.
- [ ] Import `sample-packs/paper-butterfly-frames.zip` to test PNG frame playback.
- [ ] Change size, speed, tint and effect, then kill and reopen the app: settings persist.
- [ ] Start floating, drag the friend, tap, double-tap, long-press, stop from the notification.
- [ ] Reboot the phone with floating enabled and confirm it restores (some ROMs block this).
- [ ] Turn on airplane mode: library, overlay and installed packs still work.
- [ ] Optional: deploy `backend/`, sign in to the dashboard, publish a pack, order it, approve it.

## Known limits of this build
- The APK was **not compiled in the authoring environment** (no Android SDK there).
  Build it once with GitHub Actions before sharing; fix any compile error the log reports.
- The release build is signed with the debug key so it installs without a keystore.
  Create your own keystore before publishing to Google Play.
- Premium approval needs the optional backend. Without it, orders cannot be approved.
- Boot restore and long-running overlays are restricted by some phone manufacturers.
