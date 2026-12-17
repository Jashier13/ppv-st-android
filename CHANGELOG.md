# Changelog

## Unreleased

### Added
- **Favorites / follow streams** — heart toggle on every stream card (home + streams lists) and in the player's top overlay; followed streams persist in a new Room table (`favorite_streams`, schema v3 with migration) with a name/poster/tag snapshot so they survive offline or schedule churn. The Streams screen gains a "Favorites" filter chip (with an empty state) and the heart state updates live across all lists.
- **Stream-start reminders** — every scheduled stream with a known start time gets a one-shot WorkManager notification 15 minutes before it goes live (re-armed on every schedule refresh; streams that drop off the schedule have their reminder cancelled). Tap opens the stream's player. Master toggle in Settings → "Stream reminders"; off cancels all recorded reminders, on re-arms from the cached schedule.
- **In-app self-update from GitHub Releases** — the app checks `Jashier13/ppv-st-android`'s latest release on launch (and via About → "Check for updates"), compares the release tag against the installed version, and offers to download + install the newer APK through the system installer (FileProvider + `ACTION_VIEW`). Optional `PPVS_GITHUB_TOKEN` (env or `keystore.properties`) is attached if the repo ever goes private; public repos need none.

## 1.0.0 — 2026-12-16

First public release. Unofficial Android client for **ppv.st**.

### Added
- **Live & VOD browsing** — home screen with jump chips, live-now hero and per-category grids; stream listing with search; pull-to-refresh with Room offline fallback; dark-first theme with persisted dark/light/system mode.
- **Player** — native HLS playback via Media3 (background audio, MediaSession/notification, PiP) with a WebView fallback for iframe embeds; known-host SSL policy; fullscreen and orientation handling; Change Stream switcher over substreams.
- **Ad blocking** — Edsuns ad-filter engine with AdGuard Base + EasyList subscriptions and a bundled ppv.st custom list; master toggle and report-an-ad hook in settings.
- **Live chat** — WebSocket with reconnect resume and capped exponential backoff, Room-persisted history, polls with optimistic votes, viewer count, guest join gate, styled/badged/Discord-linked usernames.
- **Auth** — email register/login/recover/verify with Turnstile challenge; Discord & Twitch OAuth via Custom Tabs (`ppvs://` fallback); Keystore AES-GCM session storage; account, DMs, blocks and VIP screens.
- **Extras** — multiview (two panes), stream requests, IPTV M3U export, BlurHash placeholders, Plausible analytics with opt-out, about/licenses screen (LGPL-2.1 ad-filter + EasyList attribution).

### Engineering
- 151 unit tests (148 executed in CI, 3 device-only skips), lint clean; Compose E2E smoke test in `androidTest`.
- GitHub Actions CI (unit tests + lint) on every push/PR.
- Signed release builds (self-signed key, sideload distribution); MIT license.

### Known limits
- Firebase config is a documented placeholder — Crashlytics is inert until a real `google-services.json` is swapped in.
- Instrumented tests require a device/emulator (skipped in CI).