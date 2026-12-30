# Forgeyn Studio — The Android App

The Capacitor 9 native shell. The live UI is served from
https://forgeyn.com/app (the app's OWN screen — auth-first, the
bottom-docked chat bar, native feel); the bundled www/ is the native
shell's own surfaces (the offline screen + the boot page).

## The build

- minSdk 30 (Android 11 — the owner's floor), targetSdk 35 (Google
  Play's API 35+ requirement), compileSdk 37.2.
- The release keystore lives OUTSIDE this repo
  (`forgeyn-release.keystore` — see the delivery notes);
  `android/keystore.properties` (gitignored) carries the credentials.
- `npm run apk` → the signed APK (the direct download from
  forgeyn.com/get-app).
- `npm run aab` → the signed AAB (the Play Store artifact).

## OTA updates

@capgo/capacitor-updater (autoUpdate) checks
https://forgeyn.com/api/app/update on launch; the manifest (the
version + bundle zip URL) lives in the app-releases storage bucket.
Shipping a shell update: bump `www/`, zip it, upload to the bucket's
bundles/ + update `update-manifest.json`.

## Push notifications

@capacitor/push-notifications is installed and wired. Live delivery
needs the owner's Firebase project (google-services.json + the
google-services gradle plugin — 2 lines in android/app/build.gradle
uncomment when ready). Email/password and the Custom-Tab OAuth flows
work today.
