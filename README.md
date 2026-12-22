# Umbral Theater

[![CI](https://github.com/Jashier13/ppv-st-android/actions/workflows/ci.yml/badge.svg)](https://github.com/Jashier13/ppv-st-android/actions/workflows/ci.yml)

**Umbral Theater** — a Vice City–themed, unofficial Android client for **ppv.st**: neon-pink, cyan and sunset-orange over deep violet-black, with live streams, VOD and live chat with built-in ad blocking.

> Renamed from `ppv.st` (repo `ppv-st-android`). The internal identity is unchanged — package/applicationId `st.ppvs.android`, `ppvs://` deep links and the Firebase project `ppv-st` — so existing installs, keystore signing and in-app updates keep working under the new name.

Kotlin + Jetpack Compose, single `:app` module. `minSdk 26` (Android 8.0), `targetSdk 36`.

## Features

- **Live & VOD browsing** — home screen with jump chips, live-now hero and per-category grids; stream listing with search; pull-to-refresh with Room offline fallback.
- **Player** — native HLS playback via Media3 (background audio, MediaSession/notification, PiP) with a WebView fallback for iframe embeds; known-host SSL policy; fullscreen and orientation handling.
- **Ad blocking** — [Edsuns ad-filter](https://github.com/Edsuns/AdblockAndroid) engine with AdGuard Base + EasyList subscriptions and a bundled ppv.st custom list; master toggle in settings.
- **Live chat** — WebSocket (`wss://ws.television.st/chat`) with reconnect resume, capped exponential backoff, Room-persisted history, guest join gate.
- **Auth** — email register/login/recover/verify with Turnstile challenge, Discord & Twitch OAuth via Custom Tabs (`ppvs://` fallback), Keystore AES-GCM session storage.
- **Extras** — multiview (two panes), stream requests, IPTV M3U export, BlurHash placeholders, Plausible analytics with opt-out, Firebase Crashlytics (live, project `ppv-st`).

## Stack

Kotlin 2.5 · Compose (BOM) · Hilt + KSP · Room · Media3 · Retrofit/OkHttp 5 · Coil 3 · Gradle 9.6 / AGP 9.5.3.

## Build

Requires JDK 17+ and the Android SDK (path in `local.properties`, not committed).

```bash
./gradlew assembleDebug   # build
./gradlew test            # unit tests (Robolectric/JVM)
./gradlew connectedDebugAndroidTest  # instrumented tests (device/emulator)
```

## Release signing

Release builds sign from `PPVS_STORE_FILE` / `PPVS_STORE_PASSWORD` / `PPVS_KEY_ALIAS` / `PPVS_KEY_PASSWORD`, read from the environment or a gitignored `keystore.properties` at the repo root. With neither present, `assembleRelease` stays unsigned (fresh clones and CI are unaffected). The keystore itself (`ppv-st.jks`, alias `ppvs`, RSA 2048, valid to ~2056) is gitignored — **back it up**; losing it means no more updates under this identity.

## Notes

- Firebase Crashlytics is **live** (project `ppv-st`, Android app `st.ppvs.android`): release builds upload the R8 mapping + native symbols so crash reports are readable on a minified build; crash reporting follows the Settings analytics opt-out and is disclosed on the About screen.
- QA screenshots and reports live in `qa-output/` (gitignored).