# Changelog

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