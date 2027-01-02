# Forgeyn Studio — Android shell v2.1.0 (the Capacitor fallback)

> **Owner decision, 2027-01-02:** the native Kotlin/Compose rewrite (v2.0.0) is retired —
> its code lives in `main`'s history (commits `1a060f8`..`3d2b014`, replaced by the
> Capacitor fallback). `main` is the **Capacitor 9 shell** again. It loads the live UI from
> `https://forgeyn.com/app` (`capacitor.config.ts`), so every deploy of forgeyn.com reaches every
> install instantly — that remote-URL architecture **is** the OTA lane (Capgo live-updates are
> not supported together with `server.url`). Build: `npm ci && npx cap sync android`, then
> `cd android && ./gradlew assembleRelease` (release keystore via the gitignored
> `keystore.properties`). `versionCode 4` upgrades over v1.1.0 (2) and v2.0.0 (3) in place.

# Forgeyn Studio — The Android App

The Capacitor 9 native shell. The live UI is served from
https://forgeyn.com/app (the app's OWN screen — auth-first, the
bottom-docked chat bar, native feel); the bundled www/ is the native
shell's own surfaces (the offline screen + the boot page).

## The build

- minSdk 30 (Android 11 — the owner's floor), targetSdk 35 (Google
  Play's API 35+ requirement), compileSdk 37 (the SDK platform package
  is `platforms;android-37.0` — Android 17; plain `android-37` does
  not exist in Google's repository).
- The release keystore lives OUTSIDE this repo
  (`forgeyn-studio-release.keystore` — the identity that signed
  v1.1.0 and v2.0.0; see the delivery notes);
  `android/keystore.properties` (gitignored) carries the credentials.
- `npm run apk` → the signed APK (the direct download from
  forgeyn.com/get-app).
- `npm run aab` → the signed AAB (the Play Store artifact).

### GitHub Actions (the build lane since 2027-01-02)

`.github/workflows/android.yml` builds the shell on every change to the Android project,
the web shell or its dependencies (and on demand from the Actions tab). It always proves
the toolchain with a debug APK; it produces the **signed** APK and AAB as artifacts once these
repository secrets exist: `ANDROID_KEYSTORE_BASE64` (base64 of `forgeyn-studio-release.keystore`),
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. The keystore and its
credentials are never committed. Publishing a release to the `app-releases` storage bucket
(the OTA manifest) remains a deliberate manual step.

## OTA updates

Two lanes, both live:

- **The web UI (instant):** the shell loads `https://forgeyn.com/app`
  (`server.url`), so every deploy of forgeyn.com ships to every
  installed app on its next launch — no store release, no bundle
  download. This is the lane that carries all product UI.
- **The native shell (an APK install):** the app-releases bucket's
  `update-manifest.json` is served by `https://forgeyn.com/api/app/update`
  (`{version, url}` — the APK download); a newer manifest version than
  the installed build = an update prompt that installs the new APK
  over the old one (the same signing key, an in-place upgrade). The
  native Google sign-in plugin and every other native-code change ride
  this lane.

## Authentication

Email/password works today; Google signs in NATIVELY through Android
Credential Manager (the app-module `GoogleSignInPlugin` — the page
hands Google's ID token to the platform's own `auth-session` lane),
with the Chrome Custom-Tab OAuth flows kept as the fallback for
devices where Credential Manager cannot run and for the browser;
GitHub still rides the Custom Tab. Push notifications are deliberately
absent (no Firebase project is configured; a push plugin without
google-services.json crashes natively).
