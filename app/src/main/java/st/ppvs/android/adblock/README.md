# `adblock/` — ad-blocking notes (Phase 4)

## What ships in v1

- **Engine**: Edsuns/AdblockAndroid `ad-filter` 0.9.1 (LGPL-2.1) via JitPack,
  wrapped behind the `AdFilterEngine` interface (`AdFilterEngine.kt`). The
  player only ever sees the interface (`PlayerView.setAdFilter`), so the
  implementation is swappable.
  - Version note: the task list said "1.0"; the repo's latest tag is 0.9.1
    (JitPack has v0.9.0/v0.9.1 only).
- **Filter lists** (`AdFilterSeeder.kt`, seeded once per install, then
  refreshed by the library's WorkManager pipeline):
  - AdGuard Base — `filters.adtidy.org/extension/chromium/filters/2.txt`
    (bundles EasyList),
  - EasyList proper — `easylist.to/easylist/easylist.txt`,
  - bundled ppv.st custom list — `assets/filters/ppv-st.txt` (rotating
    embed/ad-host patterns; extended by the "Report an ad" hook in Settings,
    which appends ABP-syntax rules to the engine's custom filter).
- **Wiring**: `WebViewPlayer.shouldInterceptRequest` → `shouldIntercept`
  (never blocks the main frame — the embed document is API-provided and
  rotates); `onPageStarted` → `performScript` (serialized off the UI thread,
  hopped back for JS evaluation). Blocked requests get an empty 204.
- **Media exemption (QA-01)**: `MediaRequestPolicy.isMediaRequest` — media
  -element requests (`Sec-Fetch-Dest: media/video/audio`) and media-extension
  URLs (`.m3u8`, `.ts`, `.mp4`, …) bypass the filter regardless of host, so
  rotating stream CDNs' manifests/segments are never 204'd (hosted-list rules
  matching a CDN host used to kill playback with `manifestLoadError`).
  Blocked URLs are logged (`ad-filter blocked: <url>`) so over-blocking is
  diagnosable instead of silent.
- **Master switch**: Settings toggle → `SettingsRepository.adBlockEnabled`
  (DataStore) → `AdFilterEngine.setEnabled`; re-applied at app start.
- **Fail-soft contract**: every engine entry point is `runCatching`-wrapped —
  a broken rule or missing native lib degrades to "nothing blocked", never
  crashes the player.

## Testing

- JVM (`testDebugUnitTest`): `WebViewPlayerAdFilterTest` (real WebViewClient
  + fake engine: 204-on-block, main-frame exemption, media-exemption bypass
  for manifests/segments, performScript wiring), `MediaRequestPolicyTest`
  (the QA-01 media exemption as a pure function) and
  `EdsunsAdFilterEngineTest` (mocked library: delegation, idempotent
  seeding, master switch, never-throws contract).
- Native engine (`AdFilterEngineIntegrationTest` + instrumented mirror
  `androidTest/.../AdFilterNativeTest.kt`): the adblock-client core is
  Android-bionic-only, so the JVM copies skip on the desktop host; run
  `./gradlew connectedDebugAndroidTest` on a device/emulator for the real
  match/scriptlet assertions (including the bundled ppv.st list).

## adblock-rust swap path (see also Phase 9 of the tasklist)

brave/adblock-rust (MPL-2.0) speaks the same ABP rule lineage. Migration =
implement `AdFilterEngine` over adblock-rust's matcher + scriptlet runtime and
replace `AdBlockModule`'s provider; nothing outside `adblock/` + `di/`
references Edsuns types. The custom-filter store (bundled list + user-reported
rules) should carry over unchanged.

## User-facing complement: DNS-level blocking (optional extra, documented)

App-internal filtering covers what the embed loads **inside the player**.
Users who want broader coverage (apps, other browsers on the same device) can
complement it with a DNS-level blocker — this is strictly a user-side option,
never an app dependency:

- **AdGuard DNS** — family/pro filters at `https://adguard-dns.io/`
  (private resolver; free tier with default filtering).
- **NextDNS** — per-user configurable filtering/logging at
  `https://nextdns.io/` (free tier; can whitelist the embed hosts if a stream
  ever breaks).

Caveats to state in any user-facing copy: DNS blocking cannot see
same-domain ad paths or scriptlet-injected ads (that is what the in-player
filter is for), and aggressive DNS filters can break DDoS-Guard-protected
embeds — advise users to allowlist the embed host if playback stalls.