# Changelog

## 1.3.0 — 2026-12-21

### Changed
- **Renamed to Umbral Theater** — user-facing name only: `app_name`, home wordmark, About, README and Gradle project name. Package/applicationId stays `st.ppvs.android` (Firebase, deep links, Room and the signing keystore are untouched), so updates install over the old build.
- **Vice City UI makeover** — full Material 3 re-theme in `ui/theme/Theme.kt`: neon-pink primary, cyan secondary, sunset-orange tertiary over deep violet-black dark surfaces (warm Miami-cream light scheme), ExtraBold display/title type, 16–28dp shapes, and `ViceCity` sunset/neon brushes. Launcher/splash recolored to match (pink ring, cyan play, orange live dot). Bottom bar gets a pink indicator + cyan selected icon; home wordmark uses the sunset gradient; section headers, stream cards (16dp, elevated, outlined), LIVE/24-7 badges, favorite hearts, player badge and chat ADMIN badge all moved from flat grey/red to the neon palette.

## 1.2.0 — 2026-12-21

### Added
- **VOD playback** — the VOD tab's posters are now tappable: new `VodPlayerScreen` + `vod-player/{vodId}` route mirror the live player's native/iframe split (MediaController → `PpvsPlaybackService`, quality sheet, PiP, keep-screen-on, load-failure overlay, WebView history back) minus chat/favorites/substreams; the info area shows name/tag/views/description plus a recommended rows section (joined to playable ids by `uri_name` via `VodRepository.findIdByUriName`). Verified live: `GET /api/vods/76` returns `source.type=playlist`.
- **Stream deep links + share** — `https://ppv.st/live/<uri_name>` opens the app (ACTION_VIEW/BROWSABLE filter on `ppv.st` pathPrefix `/live`; no autoVerify — ppv.st has no hostable assetlinks.json, so the browser chooser picks the app once). `DeepLinkParser` accepts https + `ppv.st` + `/live/` only — OAuth callbacks and unknown hosts never parse as streams; nested slugs (`nfl/2026-12-19/chi-buf`) preserved, percent-decoded. Resolution goes through the Room schedule cache then a schedule refresh, handing off like a reminder tap (`PendingStreamNavigation`); the player gains a share button sending the same link as `text/plain`.
- **Following row on Home** — favorites joined to the current schedule (`FollowingPlanner`, pure), ordered live (always-live or started-not-ended) → starting soonest → ended/unscheduled, duplicates collapsed; cards carry the live hearts and unfavoriting drops the card live. Section hidden when no favorite is in the current schedule.
- **Starting soon row on Home** — schedules starting within the next 24 hours (`UpcomingPlanner`, pure), soonest first, deduped, live/always-live excluded (the Live Now hero owns them); cards keep countdown chips + heart toggles. Placed after Following, above Recently watched.
- **Chat emotes + @mentions** — 7TV emotes render inline: `EmotesRepository` fetches the site's `/assets/7tv.json` (225 entries) once per process (failover retargets to api hosts; empty on failure), `ChatTextParser` splits emote tokens (longest-first, case-sensitive, as the site parses) and @mentions; emotes render as foundation `InlineTextContent` (18sp centred placeholder, Coil from `cdn.7tv.app`), mentions in primary semibold. Unknown tokens stay text; messages before the table loads render tokens as text, then swap to images.

## 1.1.1 — 2026-12-18

### Added
- **Firebase Crashlytics activated** — the real `google-services.json` (project `ppv-st`, Android app `st.ppvs.android`) replaces the v1 placeholder; release builds upload the R8 mapping and native symbols so crash reports are readable on a minified build. Collection follows the Settings analytics opt-out (applied at startup in `PpvsApplication` and live from the toggle) and is disclosed on the About screen.

### Fixed (QA-REPORT-2026-12-18)
- **Player top bar sat under the status bar** — the activity is edge-to-edge but the player's top overlay Row had no status-bar inset, so the whole bar (back / title / follow / chat / change-stream / fullscreen) occupied y=0–147 px beneath the 142 px status bar: every icon was unclickable (taps were absorbed by the status-bar window — the reported "chat icon no-op") and the bar overlapped the clock/battery glyphs. The overlay now carries `statusBarsPadding()`. Verified on-device: bar at y=185–248, chat toggle opens the panel (live header, foul-language warning, guest join gate, input after "Enter chat"). The "empty black pane" below the info card was this bar's invisible controls plus empty layout space, not a broken chat render.
- **Stale `00:00:00` badge on live streams** — `Countdown.format(startsAt, now)` clamped a past start time to zero, so a live stream whose scheduled start had passed (49ers@Chargers) rendered a `00:00:00` chip instead of LIVE/24/7. The `starts_at` overload now returns null once the start has passed and callers fall back to their LIVE/24/7 badge; regression test added (`CountdownGoldenTest`).
- **Live badge could wrap to two lines** — in the player info card a cramped row squeezed the badge into "24/\n7". The badge is now `maxLines = 1, softWrap = false` and the source tag yields width first (`weight(1f, fill = false)`).
- **Player load diagnosability** — one Timber line per load/quality-switch logs the resolved source URL; the embed's own hls.js error carries no URL, so this is the first place to look when playback fails.
- **HLS `manifestLoadError` (QA repro step 1–4)** — not reproducible on the current build: the manifest URL (`…/NFLN/index.m3u8`) is ad-filter-exempt (media extension), its TLS chain verifies, and playback runs end-to-end on the emulator (verified with request-level logging). The QA failure was a transient CDN-side fault; manifest URL handling needed no change, and the new load log makes any future occurrence traceable.
- **WebView remote debugging in release builds** — `WebView.setWebContentsDebuggingEnabled(true)` was unconditional, exposing the embed DOM to anyone with `adb`. It is now gated on `BuildConfig.DEBUG` only.

## 1.1.0 — 2026-12-17

### Fixed (QA-REPORT-2026-12-16)
- **QA-01 (High)** — ad filter no longer eats stream media: `WebViewPlayer.shouldInterceptRequest` now bypasses interception for media requests (new `adblock/MediaRequestPolicy`: `Sec-Fetch-Dest: media|video|audio` or media extensions m3u8/m3u/ts/mp4/m4s/m4v/mkv/webm/mov/mpd/aac, host-agnostic), so hls.js manifests/segments survive even when hosted lists match the CDN. Blocked URLs are now logged (Timber) so over-blocking is diagnosable. Covered by 12 new JVM tests (`MediaRequestPolicyTest`, two new `WebViewPlayerAdFilterTest` bypass cases).
- **In-app update installer handoff (found in 1.1.0 flow test)** — the manifest now declares `<queries>` for `ACTION_VIEW` + `application/vnd.android.package-archive`. On Android 11+ package visibility, `ApkInstaller`'s `startActivity` couldn't see the system installer and threw `ActivityNotFoundException` ("No Activity found to handle Intent"), breaking the update handoff on every modern device. Verified end-to-end on an API 36 emulator: check → download → installer → Play Protect scan → 1.0.9 → 1.1.0 install.
- **QA-02 (Medium)** — removed the dead band under the status bar: the shell `Scaffold` in `PpvsNavHost` set `contentWindowInsets = WindowInsets(0,0,0,0)`; each tab's own `TopAppBar` owns the status-bar inset (material3 pads content by the raw top inset when the topBar slot is empty). Verified on-device: header now starts at the status bar (title moved up 142 px).
- **QA-04 (Low)** — lint hygiene: `WebViewClientOnReceivedSslError` documented + suppressed at the intentional fail-soft override; `IntentReset` → `setDataAndType` in `ApkInstaller`; `PictureInPictureIssue` → `setSourceRectHint` + API-31-guarded `setAutoEnterEnabled`; `ConstantLocale`/`DefaultLocale` → per-call `Locale`/`Locale.US`; `ModifierParameter` ×2; `ConfigurationScreenWidthHeight` ×2 → `BoxWithConstraints`; `AutoboxingStateCreation` ×3 → `mutableLongStateOf`; `LogNotTimber` ×17 → Timber (debug tree planted in `PpvsApplication`); `UseKtx` ×4 → `Uri.toUri()`; `EmptySuperCall`; `ObsoleteSdkInt` → `mipmap-anydpi`; duplicate app-level buildscript classpath removed. Lint: 0 errors, 21 warnings (was 54 + 3 hints); remaining are dependency/tooling upgrades and the third-party `libadblock-client.so` 16 KB alignment.
- **QA-03** — informational (site-side embed ad-script noise); no app change. The new block logging makes the filtered ad hosts visible in debug builds.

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