# Forgeyn Studio — the native Android app

**v2.0.0 — THE NATIVE REWRITE.** Kotlin + Jetpack Compose + Material 3.
This replaces the Capacitor shell lineage (v1.0.0–v1.1.0) with a real
mobile application: no WebView, no bundled website — every screen is
native, every byte flows through the platform's own edge functions.

## What it is

The Forgeyn Studio app: sign in (Google / GitHub / email), the greeting
home with AI-powered suggestions and recent chats, the full streaming
chat console (the forgevi engine lane, SSE), the tier-aware model
catalog, usage & credits, Paystack upgrades, and OTA self-updates.

## Architecture (the platform's security law, native)

```
App (Kotlin/Compose)  →  Supabase Edge Functions  →  Arcforge Backend  →  Supabase
     the ONLY network surface        (the carrier)      (the only DB writer)
```

- **The app talks ONLY to the edge functions** (`tier-ops`, `chat-ops`,
  `db-ops`, `auth-session`, `auth-oauth`) — exactly the browser's law.
  It never dials the backend, the engine, or Supabase directly.
- **Endpoints are never hardcoded**: `FORGEYN_EDGE_BASE_URL` /
  `FORGEYN_SITE_URL` are injected from the build environment (see
  `gradle.properties.example`); a release build without them fails.
- **Storage**: no sqlite, no plaintext preferences — the session and UI
  state live in `EncryptedSharedPreferences` (Android Keystore, AES-256),
  the native equivalent of the platform's HttpOnly secured cookies.
  Backups are disabled; no WebView exists in this app at all.
- **OAuth lands in the app, never on the web** (the owner's order):
  provider sign-in opens a Chrome Custom Tab; the registered deep link
  `forgeyn://auth-callback` (allowed in the backend's
  `signin-app-redirects` allow-list and Supabase's `uri_allow_list`)
  hands the result to the app, which runs the device-confirm gate.
- **One account per device**: the device fingerprint is
  `android:<ANDROID_ID>` (UUID fallback in the encrypted store) — the
  same judge lane the web's ThumbmarkJS feeds.

## OTA (a native app's honest update channel)

On launch (and on demand in Settings) the app fetches the platform's
manifest — `GET https://forgeyn.com/api/app/update` — which answers the
platform's own protocol `{version, url, breaking?, message?}` (or 204 =
no update). When the version is newer it banners in Settings, the user
taps Download (progress shown), then Install — Android's system
installer confirms, never silently. The APK is the platform-signed build
(the same `forgeyn-studio-release.keystore` since v1.0.0, so updates
install in place).

## Build

```bash
# 1) endpoints (build machine, never committed — ~/.gradle/gradle.properties):
FORGEYN_EDGE_BASE_URL=https://<ref>.supabase.co/functions/v1
FORGEYN_SITE_URL=https://forgeyn.com

# 2) signing (keystore.properties at the repo root, gitignored):
storeFile=/absolute/path/to/forgeyn-studio-release.keystore
storePassword=… / keyAlias=forgeyn-studio / keyPassword=…

# 3) build:
./gradlew test            # JVM unit tests (SSE parser, OTA law, session law…)
./gradlew assembleRelease # → app/build/outputs/apk/release/app-release.apk
./gradlew bundleRelease   # → app/build/outputs/bundle/release/app-release.aab
```

- `applicationId com.forgeyn.studio`, `versionCode 3`, `versionName 2.0.0`
- `minSdk 30` (Android 11, the owner's floor), `targetSdk 35`, `compileSdk 37.2`
- Signing: the permanent RSA-4096 identity (certificate SHA-256
  `28c65c97c799580ec4fb3073594ee7caf2a17bafb1fef5da6fb1afbbdd6e70e3`).
- Toolchain: Gradle 9.8.2, AGP 9.4.1 (built-in Kotlin, KGP 2.5.0),
  Compose BOM 2026.12.00, JDK 17 target on a JDK 21 toolchain.

## Design system (the arcforge repo's own)

The exact tokens from the website: pure-white canvas / warm-charcoal
`#161514` dark mode, Google Blue `#1A73E8` action color, the 3-step ink
ladder, 4dp action radius + 20dp cards, Google Sans Flex (the bundled
brand font), Space Grotesk wordmark, Material Symbols Rounded (wght 300,
FILL 0; filled for active states), and the official Velocity-Slice F
logo (never a letter glyph) on every identity surface.

## Source map

```
app/src/main/java/com/forgeyn/studio/
├── ForgeynApp.kt            # the DI container (one object, every repo)
├── MainActivity.kt          # single activity + the forgeyn:// deep-link lane
├── core/    AppBuildConfig EdgeClient SessionManager SecureStore DeviceIdentity
├── data/    AuthRepository ChatRepository TiersRepository SettingsRepository
│            SuggestionsRepository OtaRepository
├── chat/    SseParser       # the engine's frame contract (meta/delta/done…)
├── ota/     OtaInstaller   # the system-installer handoff
└── ui/      AppRoot AppViewModel theme/ components/ screens/
             (Auth, Home, Chat, Settings, ModelSheet)
```
