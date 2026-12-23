# Design Spec: Sync Upstream AntiGem v2.0.9 into Intelli AI

- **Date:** 2026-12-23
- **Baseline in Intelli:** `v2.0.12` (`version_code: 157`), last synced with upstream at commit `630bba5` (AntiGem `v2.0.6`)
- **Upstream Target:** `v2.0.9` (`version_code: 169`), encompassing upstream `v2.0.7`, `v2.0.8`, and `v2.0.9` (`703` files changed upstream: `450` Kotlin source files, `24` test files, `116` Go bridge files, `netcap`, `termux-terminal-emulator`, Gradle build tasks, resources, and assets)
- **Target Integration Branch:** `sync/v2.0.9` (released as next Intelli `version_code: 158+` / `v2.0.13` after all 4 phases pass CI and user confirmation)
- **Branding Rule (User Mandate):** NEVER use the word `antigem` / `AntiGem` in ANY Intelli UI string (`en.json`), resource/log/notification text, repository/catalog index/format, branch name, commit message, or code comments — always use `Intelli` / `Intelli AI` / `intelli` (`sync/v2.0.9`).

---

## 1. Intent & Why

Intelli AI diverged intentionally after syncing upstream AntiGem `v2.0.6` (`630bba5`), shipping Intelli-exclusive features across `v2.0.8`–`v2.0.12` (ACP Universal Agent Adapter, Cross-Agent Handoff, PostHog Analytics & Session Replay masking, M3 Settings Search & Composer controls, Browser Privacy Shields/Downloads/Find-in-Page, Laya `docs/` site, and the 3D Glass Brand Kit).

Meanwhile upstream AntiGem shipped its final `v2` stable releases (`v2.0.7`, `v2.0.8`, `v2.0.9`) before pivoting to `v3.0.0-beta.*`. Bringing full `v2.0.9` feature, reliability, security, and 16 KB compatibility parity into Intelli establishes a rock-solid `v2` baseline before evaluating any `v3` beta changes later.

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals
Bring complete upstream `v2.0.7`–`v2.0.9` functionality into Intelli AI without regressing any Intelli-exclusive feature:
1. **Build, Security & Native Tooling:**
   - Go `1.26.12` toolchain alignment for both `agy_ide_bridge` and `netcap`.
   - Security hardening in Go bridge (`git` argument injection & diff path traversal guards, 2 GB archive cap & staged extraction for plugins/restores, WebProxy / TelemetryProxy / `HttpReason` ASCII hardening).
   - `netcap` version `1.1.1` pointing to `spidertox/Intelli` release publishing/download pipeline (`scripts/netcap_release/netcap_release.sh`).
   - `16 KB` ELF segment alignment for Termux terminal JNI (`termux-terminal-emulator` submodule + `termux-terminal-emulator-build/` + NDK `27.1.12297006`).
2. **Memory & Crash Reliability:**
   - Windowed long-chat memory pagination (`MemoryPage`, `PagedTurns`, `FeedWindow`, `ChatPerf`, `ChatTails`), shortened tool outputs expanded on demand, background image thumbnail loading (`ChatImageSource`), and `MemorySync` delta saves.
   - Foreground service startup guards (`ForegroundServiceCrash`, `BackgroundRecovery`), file picker fallbacks, malformed settings recovery, WebView crash/startup fixes, and ProGuard/R8 rules (`ViewPager$SavedState`, `VScreenService`, `VScreenMain`).
3. **New Agents, Providers, Search & DevTools:**
   - DeepSeek Harness (`AgentKind.DSH`) (`agy_ide_bridge/pkg/dsh/`, `ui/dsh/`, pnpm install/update, 24 built-in providers, `backup_chats.sh` / `restore_chats.sh` support).
   - Custom Providers for Codex & OpenCode (OpenAI Responses API, `Official Codex client identity`, account naming/renaming, per-provider `Response timeout`, model thinking/reasoning effort fixes, `opencode` in terminal, CLI Uninstall across built-in CLI agents preserving chats/settings/logins).
   - `ripgrep` (`rg`) installation in built-in environment, Custom Terminal Fonts (`~/.termux/font.ttf`, `colors.properties`, GUI font picker, swipe hint toggle), and `termux-toast -b/-c/-g`.
   - Browser uploads (`<input type="file">`/camera), Playwright/Puppeteer DevTools Automation Endpoint (`CdpEndpoint`, `CdpBrowserMux`, `pkg/nativehost`), Browser MCP Markdown/link reader + `ResourceBlocker`, and secret REA URL (`ReaSetupTerminal`).
   - Compile-time Settings Search index (`GenerateSettingsIndexTask` + `ui/settings/search/`) merged with Intelli Settings pages (scroll-to-row & flash highlight), plus Developer Options (`7x` tap version in About, live log, perf meter, beta toggle).
   - Community plugin/mini-app/pet review details page & GitHub hash pinning, plus `agy_web_access` / AGY telemetry opt-out & CLI update prompt.
4. **Chat UX, Attention, Notifications & Onboarding:**
   - Universal app-managed Message Queue (`AppQueueCard`, pause/edit/reorder/delay/restart persistence) merged cleanly with Intelli's mid-turn `Stop` button, draft preservation, Cross-Agent Handoff, and starter chips.
   - `ChatReadAloud` (0.5x–2x speed, full-screen sentence/word-highlight reader) and `ChatUrlOpener` (`Open chat links in`).
   - Actionable chat notifications (`AgentNotifier`, `AttentionActionReceiver`, `AttentionHub`), swipeable `AttentionBanner`, haptic attention buzz.
   - Customizable Jump-to-Bottom (`JumpButtonSetting`), Navigation Pills (`lock`, right-edge resize/drag, keyboard positioning), Chat menu (`⋮`), soft borderless token usage pill, `0+` step grouping, Agent Logos, expandable multi-line composer box, and TalkBack / per-app RTL layout direction fixes.
   - Unified first-time onboarding wizard (`ui/onboarding/`, removing `GemmyIntroDialog`) + Security Review quiz.
5. **Teams, Virtual Screen & Pets Ecosystem:**
   - `Teams` (`data/teams/`, `ui/teams/`, `crew.go`): SQLite DB, AI colleague members & templates, 1:1 DMs (respecting New Chat agent/model), group & team chats in sidebar/New Chat, `TeamHistory` recall, routines/tasks/approvals, and retry UI on DB error.
   - `Android Virtual Screen` (`data/vscreen/`, `ui/vscreen/`, `VScreenBinderProvider`, `VScreenActivity`): hidden virtual display via ADB/Shizuku/root + draggable live preview button.
   - `Pets Ecosystem`: Picture Pets (`GIF`/`APNG`/`SVG`/sprite packs), `Pets MCP`, `Pet Store` (`antigem_pets`), floating pet badge/glance panel & swipe/reboot recovery.

### Non-Goals
- **No AntiGem `v3` features:** All `v3.0.0-alpha.*` and `v3.0.0-beta.*` work is out of scope until evaluated separately after this `v2.0.9` sync.
- **No Upstream Donation UI or Prompt:** Omit `ui/donate/` (`Donate`, `DonateArt`, `DonateAsk`, `DonatePage`, `buymemomo.com/antigem`, and associated i18n keys/calls) completely.
- **No Paused Migrations / Deprecated Channels:** Do not modify rootfs-v2 URLs (paused per `rootfs-v2-migration.md`) or re-enable/alter `indus-store.yml` (`indus-store-stopped.md`).
- **No Docs Website Overwrite:** Keep Intelli's Laya Liquid Glass `docs/` site and `.github/workflows/pages.yml` untouched (skip upstream's `.github/workflows/website.yml`, `antigem/antigem_website` refs, and upstream marketing `README.md` branding rewrites, except useful developer scripts like `changelog_history.py` if adapted cleanly).

### Anti-Goals (Unacceptable Failure Modes)
- Removing or disabling PostHog (`IntelliTelemetry`, `TelemetryPreference`, `TextScrubber`, `IntelliBeforeSend`, Session Replay masking, or CI R8 mapping upload) or reintroducing `com.telemetrydeck`.
- Breaking `AgentKind.ACP` chat/settings/tools or Cross-Agent Handoff.
- Overwriting Intelli's `v2.0.12` 3D Glass Brand Kit (`#0A0C1E` adaptive/monochrome/legacy/widget icons, splash screen & wordmark, `ic_stat_intelli` status-bar icon).
- Pointing self-updates, APK release downloads, X11 APK, Render Bundle, or `netcap` binary downloads away from `spidertox/Intelli`, or leaving upstream `ai.antigem` / `ai.antidev` / `.antigem_bridge` runtime identifiers un-rewritten.

---

## 3. Constraints & Technical Translation Rules

### 3.1 Identity, Package & Path Translation Map
Every upstream file ported into Intelli MUST apply these exact substitutions:

| Upstream AntiGem Identifier | Intelli AI Identifier | Notes |
|---|---|---|
| `package ai.antigem` / `ai.antigem.*` | `package ai.intelli` / `ai.intelli.*` | Applies across Kotlin main, test, Proguard, Manifest, and Gradle codegen tasks |
| `applicationId "ai.antidev"` | `"ai.intldev"` | Preserves exact 10-char `com.termux` relocation length for debug builds |
| `AntiGemApplication` | `IntelliApplication` | Preserve PostHog init, WorkManager config, Session Replay hooks |
| `AntiGemFileProvider` | `IntelliFileProvider` | Preserve `ai.intelli.fileprovider` |
| `AntiGemService` | `IntelliService` | Keep existing foreground service contract + upstream FGS crash guards |
| `BuildConfig.BUILD_PROVENANCE` | `"KRISHNA"` | Keep Intelli provenance field & header comments |
| `R.drawable.ic_notif_antigem` | `R.drawable.ic_stat_intelli` | Reuse Intelli's `v2.0.12` status-bar silhouette icon on all notifications; add `ic_notif_attention` for attention alerts |
| `~/.antigem_bridge`, `.antigem/`, `.antigem-state` | `~/.intelli_bridge`, `.intelli/`, `.intelli-state` | Keep full consistency with Intelli Go bridge & shell scripts (`Main`, `dsh`, `opencode`, `chrootctl.sh`, `backup/restore_chats.sh`) |
| `SafeActivity` / `VScreen*` Manifest entries | `${applicationId}.*` / `ai.intelli.*` | Preserve `Theme.Gemini` style name if already used in Intelli's `themes.xml`, matching existing Manifest activities |
| Browser extension exclude `"google-flow/**"` | Keep exclude `"google-flow/**"` in `app/build.gradle.kts` | Keep `.intelli-state/**` exclude already in Intelli |

### 3.2 External Repository URLs, Community Catalogs & Extension API Policy
Per user requirement (*all ecosystems belong to Intelli; create what does not exist yet for Intelli*):
- **Intelli-Owned Infrastructure (keep `spidertox/Intelli`):**
  - `AppUpdateManager`, `UpdateCheckWorker` (`https://github.com/spidertox/Intelli/...`, `Intelli-v<version><suffix>.apk`)
  - `netcap` URL in `app/build.gradle.kts` (`spidertox/Intelli/releases/download/netcap-v1.1.1/...`), `netcap/go.mod` (`module intelli/netcap`), `scripts/netcap_release/netcap_release.sh` (`spidertox/Intelli`, `-X intelli/netcap/cli.Version=$VERSION`)
  - `X11DesktopManager` (`spidertox/Termux-x12`), `RenderBundle`, `ChrootInstaller`, `About` links (`spidertox/Intelli`), and existing `LocalEnvironmentManager` rootfs URL (unchanged)
- **Existing Intelli Catalog Repos (Keep `spidertox/Intelli-*` as Primary):**
  - `PluginRepositories.kt` & `agy_ide_bridge/pkg/plugins/repo.go`: keep `spidertox/Intelli-plugins` and `"intelli-plugins.json"` as built-in default (do NOT add `antigem/antigem_plugins` or `dipeshkrydv/antigem_plugins` as built-in defaults; omit `antigem-plugins.json` requirement for built-in store while safely parsing third-party repos if a user manually adds one). Keep `app/src/main/assets/browser-runtime/` (`chrome.intelli.*`, `"intelliFiles"`).
  - `MiniAppStore.kt`: keep `spidertox/Intelli-mini-apps`, `"intelli-mini-apps.json"`, and Intelli's existing `SIGNER` fingerprint.
  - `LanguageRepo.kt`: keep `spidertox/Intelli-languages` and existing dual index format support (`"intelli-language-index"` / `"antigem-language-index"`).
- **New Intelli Pets Repo (`spidertox/Intelli-pets`) Built & Seeded in Phase 4:**
  - `PetStore.kt`: configure `DEFAULT_REPO = "spidertox/Intelli-pets"` and `"intelli-pet-index"` ONLY (never embed upstream `antigem` words/strings/URLs as fallbacks) plus Intelli hash/commit pinning rules.
  - During Phase 4 (before release), create & publish **`spidertox/Intelli-pets`** on GitHub seeded cleanly with reviewed starter pet packs & `intelli-pet-index` index generator so `Settings → Pets → Pet Store` works out of the box from Intelli's own repository.

### 3.3 Exhaustive `AgentKind` & Intelli-Exclusive Module Matrix
Intelli's `AgentKind` enum becomes:
`AGY`, `CLAUDE`, `OPENCODE`, `CODEX`, `LOCAL`, `DSH`, `ACP`.

Rules for builders across all new/updated `when (kind)` and capability checks:
- **Universal Chat UX & Message Queue (ALL 7 `AgentKind` values including `DSH`, `LOCAL`, and `ACP`):**
  - App-managed Message Queue (`AppQueueCard` / queue store): enabled for **all agents including `LOCAL` and `ACP`** whenever the Message Queue setting is enabled; when disabled in Settings, `LOCAL` and `ACP` fall back cleanly to `MidTurnSendMode.BLOCKED` (`ChatComposerBehavior` + `ChatComposerBehaviorTest` updated to parameterize `queueEnabled`).
  - Phase 3 extends `AcpChatBackend` (`QueueDelivery?` parameter, `store.onTurnEnded` on turn finish/error/stop, `store.onThreadMoved` when `new_...` resolves to `sessionId`) and wires `AgentKind.ACP` into `ChatViewModel.queueTarget()` / `backendOf()`.
  - Windowed Chat Memory Pagination (`FeedWindow`, `PagedTurns` where applicable, `ChatTails`, `ChatPerf`), `ChatReadAloud`, `ChatUrlOpener`, `JumpButtonSetting`, `NavigationPills`, `0+` step grouping, starter chips, draft protection, and Cross-Agent Handoff work across all agents.
  - `AgentLogo` & Drawer filters: map `AgentKind.ACP` cleanly with a dedicated vector/Compose badge/icon alongside upstream's 6 PNG agent logo drawables so `ACP` renders cleanly in New Chat, drawer filters, and Settings.
- **Notifications & Attention Banner (`AgentNotifier`, `AttentionHub`):**
  - Native bridge agents (`CLAUDE`, `CODEX`, `OPENCODE`, `DSH`, `AGY`): full `pkg/attention` + `AttentionActionReceiver` + `JarvisDriver` Approve/Deny/Answer/Reply support.
  - `AgentKind.ACP` *(Architect call in Intelli's favor — Option B)*: Android-side live turn/status observation emitting completion/error/attention notifications and top in-app `AttentionBanner` with **tap-to-open chat**, without mutating `agy_ide_bridge/pkg/acp` or `JarvisDriver` off-screen instantiation mid-sync (preserving working ACP isolation).
- **DeepSeek Harness (`DSH`) Chroot / x86_64 Guard:**
  - Preserve upstream's pnpm Termux-mode install flow in `agy_ide_bridge/pkg/dsh/` and `ui/dsh/`. Where upstream restricts `DSH` on chroot or x86_64 builds (`BuildConfig.HAS_CHROOT` / `BuildConfig.TARGET_ABI == "x86_64"`), mirror upstream's exact availability guard cleanly so users get clear feedback instead of broken installs.
- **Teams (`data/teams/`, `ui/teams/`):**
  - `Teams` `EngineRunner` drives native private sessions (`AGY`, `CLAUDE`, `OPENCODE`, `CODEX`, `DSH`) using agent-specific flags (`team_mcp` identity & tool limits) that generic external ACP presets do not standardize.
  - Explicitly exclude both `AgentKind.LOCAL` and `AgentKind.ACP` from Teams member assignment (`filter { it != AgentKind.LOCAL && it != AgentKind.ACP && it in enabled }`) and handle `AgentKind.ACP -> error("Unsupported Teams agent")` alongside `AgentKind.LOCAL` in `EngineRunner.historyPages` / session creation.
- **CLI Uninstall (`AgentUninstallUi`, `pkg/cliutil/uninstall.go`):**
  - Support uninstalling `AGY`, `CLAUDE`, `CODEX`, `OPENCODE`, `DSH` (matching upstream). `ACP` binary management continues through Intelli's existing `pkg/acp/install.go` + `AcpSettingsScreen`.
- **Settings Search (`GenerateSettingsIndexTask` + `ui/settings/search/`):**
  - Adopt upstream's compile-time `searchableSetting` / `SearchableSetting` AST task (`GenerateSettingsIndexTask` in `app/build.gradle.kts`, generating `ai.intelli.ui.settings.search.GeneratedSettingsIndex`).
  - Annotate Intelli-exclusive settings rows — **`Settings → About → Anonymous analytics` (`TelemetryPreference` PostHog toggle)** and **`Settings → ACP Agents` (`AcpSettingsScreen`)** — with `searchableSetting(...)` so they appear in global settings search with deep row navigation & flash highlight. Replace Intelli's partial `MainSettingsMenu`-only `SettingsSearch.kt` / `SettingsSearchTest.kt` once the new deep index covers all sections and passes unit tests.

### 3.4 PostHog Telemetry & Session Replay Preservation Rule
- Keep `com.posthog:posthog-android` (`4.3.12`), `POSTHOG_PROJECT_TOKEN`, `POSTHOG_DEBUG_PROJECT_TOKEN`, `POSTHOG_HOST`, and `release.yml` R8 symbol upload intact.
- Keep `SimpleTelemetryId.kt` and all `ai/intelli/telemetry/*` files (`IntelliTelemetry`, `TelemetryPreference`, `TextScrubber`, `IntelliTelemetrySanitizer`, `TelemetryConfigPolicy`, `TelemetryModifiers`). (Skip upstream's deletion of `SimpleTelemetryId.kt` and remove nothing from `telemetry/`.)
- Apply `.maskSensitiveTelemetry()` (or equivalent modifier) cleanly on new sensitive surfaces introduced in `v2.0.9` (e.g., Team member custom API keys/tokens, `DSH` API keys/custom endpoints, Playwright automation secret URL/token sheet `CdpEndpointSheet`, Custom Provider API key fields).

### 3.5 Browser Feature Merge Rule
Preserve all Intelli `v2.0.10` browser features (`BrowserDownloads.kt`, `BrowserPrivacy.kt`, find-in-page, long-press context tools, `@Volatile pendingChooser`) while merging upstream `v2.0.7`–`v2.0.9` browser additions cleanly:
- File upload support (`onShowFileChooser` single/multi/accept-type/camera capture + "File uploads" toggle + fallback when no picker exists) merged cleanly with `@Volatile pendingChooser`.
- Three-line menu icon (`Icons.Rounded.Menu` / equivalent).
- Playwright/Puppeteer DevTools Automation Endpoint (`CdpEndpoint`, `CdpBrowserMux`, `CdpEndpointSheet`, secret-token auth, `pkg/nativehost/`).
- Browser MCP Markdown/link reading + `ResourceBlocker` (`skip loading images, media, fonts and trackers`), plus `ReaSetupTerminal` secret URL connection.

### 3.6 Message Queue & Chat Composer Merge Rule
Replace Intelli's simpler queue card with upstream's universal persistent editable/reorderable/pauseable **Message Queue** (`AppQueueCard` + persistence/delay prefs), while preserving Intelli's `v2.0.10` composer ergonomics:
- Keep the **Stop** button visible alongside **Send / Queue** while any turn is active.
- Keep rejected-send **draft protection** (don't wipe typed text or attachments on transient rejection; merge cleanly with upstream's New Chat per-conversation draft retention).
- Keep the **Cross-Agent Handoff** action and **Starter Chips** cleanly integrated with the updated `ChatScreen` / `ChatInputBar` / `AgentLogo` layout.

### 3.7 Build Environment, Submodules & CI Verification Constraints
- **Local environment (Termux on Android):** Lacks `go` binary and Android SDK (`local.properties`); therefore local edits are validated by static/script sanity checks where available, and full compilation + unit test verification for every phase runs on **GitHub Actions** via `.github/workflows/ci.yml` (`pull_request` to `main` / `workflow_dispatch`).
- **Git submodules & NDK:** Adding `termux-terminal-emulator` (`https://github.com/termux/termux-app.git` pinned at `43317b78c920a48254f8846f5e14b5f873faa271`) + `termux-terminal-emulator-build/` + `androidNdk = "27.1.12297006"` requires updating BOTH `.github/workflows/ci.yml` and `.github/workflows/release.yml` to run:
  `git submodule update --init --depth 1 termux-am termux-terminal-emulator`
  while keeping Intelli's local 11-line patch to `app/src/main/java/com/termux/view/TerminalView.java`.
- **i18n (`app/src/main/assets/i18n/en.json`):** Every user-facing string in `v2.0.9` uses `L.*` keys generated by `generateStrings` from `en.json`. Register new keys incrementally per phase (removing `donate.*` keys cleanly so no dead keys remain).

---

## 4. Approaches Considered & Picked

### Alternatives Evaluated
1. **Phased 4-Batch Integration on `sync/v2.0.9` (Selected):**
   - Port the ~700 upstream files in 4 cohesive, dependency-ordered batches onto `sync/v2.0.9` (opened via Draft/Feature PR against `main` or stacked branches merged into `sync/v2.0.9`), running `.github/workflows/ci.yml` (`go test ./...`, node browser extension tests, `:app:testDebugUnitTest`, `:app:assembleDebug`) after every batch before proceeding to the next.
   - *Trade-off:* 4 separate CI cycles (~5–10 min each), much faster debugging, isolated conflict resolution across the 108 overlapping files, zero risk of an uncompilable mega-diff.
2. **Single Big-Bang Branch (Rejected):**
   - Copy/merge all ~700 files in one pass and debug all Go, Kotlin, KSP/Gradle codegen, i18n, and merge conflicts together at the end.
   - *Trade-off:* Faster to write initially, but diagnosing cascaded errors across NDK + Gradle codegen + Room/SQLite + Go bridge + UI without intermediate green builds wastes time and risks missing subtle overlaps.

---

## 5. Phased Execution Architecture (4 Batches)

Each batch leaves the branch compiling and passing `ci.yml` cleanly:

### Phase 1 — Toolchain, Security Hardening, Core Stability & Memory Pagination
- **Build & Submodules:** `.gitmodules` (`termux-terminal-emulator`), `termux-terminal-emulator-build/`, `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml` (`androidNdk`, `android-library`), `app/build.gradle.kts` (`termux-terminal-emulator` project dep, `work-runtime-ktx:2.10.5`, exclude `google-flow/**`, preserve PostHog & `spidertox/Intelli` config), `.github/workflows/ci.yml` & `release.yml` (add `termux-terminal-emulator` submodule checkout + upstream SHA-pinned actions/security fixes if desired + `netcap` `1.1.1`).
- **Go Bridge & Netcap Security:** `netcap/go.mod`, `netcap/go.sum`, `netcap/release.json` (`1.1.1`), `agy_ide_bridge/go.mod` (`1.26.12`), `pkg/security`, `pkg/procgroup`, `pkg/git`, `pkg/handlers/restore_limits_test.go`, `pkg/hub/telemetry_proxy.go`, `pkg/hub/terminate_*.go`, `pkg/localllm/download.go`, `pkg/memory/blocks.go`, `history*.go`, `pkg/handlers/agy_memory.go`.
- **Android Core & Long-Chat Pagination:** `SafeActivity.kt`, `ForegroundServiceCrash.kt`, `CrashReportScrubber.kt`, `HttpReason.kt`, `BackgroundRecovery.kt` / `IntelliService.kt`, `app/proguard-rules.pro`, `AndroidManifest.xml` (Manifest base + `MODIFY_AUDIO_SETTINGS`, `BackgroundRecoveryReceiver`), `data/local/` (`LocalEnvironmentManager`, `LocalServerManager`, `Chroot*` DNS/network fixes, `ChatBackups`), `data/memory/` (`MemoryPage.kt`, `PagedTurns.kt`, `MemorySync.kt`), `ui/chat/` pagination core (`FeedWindow.kt`, `ChatPerf.kt`, `ChatTails.kt`, `ChatImageSource.kt`, `ChatFeedCache.kt`, `AgentMemoryScreen.kt`), plus `en.json` keys for Phase 1.

### Phase 2 — Agents (`DSH`, Custom Providers, Uninstall), Browser DevTools, Terminal & Deep Settings Search
- **DeepSeek Harness (`DSH`) & Agent Upgrades:** `agy_ide_bridge/pkg/dsh/*`, `pkg/cliutil/uninstall.go`, `pkg/*/uninstall*.go`, `pkg/claude/*`, `pkg/codex/*`, `pkg/opencode/*`, `pkg/plugins/*`, `data/agent/dsh/*`, `data/agent/codex/*`, `data/agent/claude/*`, `data/agent/opencode/*`, `data/agent/agy/*` (`AgyWebAccess`), `ui/dsh/*`, `ui/claude/*`, `ui/codex/*`, `ui/opencode/*`, `ui/agents/*` (`AgentTimeoutCard`, `AgentUninstallUi`, `AgyBrowserAccessCard`, `AgyTelemetryCard`, `AgyBrowserDialog`), `scripts/backup_chats.sh` & `restore_chats.sh`, `data/skills/`, `ui/settings/SkillsAndPluginsSubScreen`, `PluginBridge`, `PluginRepositories`, `PluginUi`.
- **Browser & Terminal:** Merge `ui/browser/` (`CdpEndpoint`, `CdpBrowserMux`, `CdpEndpointSheet`, `ResourceBlocker`, file upload chooser + camera capture, `WebViewCdp`, `BrowserMcp` markdown/links, `agy_ide_bridge/pkg/nativehost`), `data/rea/` (`ReaSetupTerminal`, secret URL), terminal font picker & `colors.properties` & `TerminalView.java` swipe fix (`pkg/term/`, `ui/settings/ThemeTerminal` / `TerminalSettings`, `assets/chroot/chrootctl.sh`, `ripgrep (rg)` install hooks, `TermuxApiReceiver` `-b/-c/-g`).
- **Deep Settings Search & Dev Options:** `GenerateSettingsIndexTask` + `ui/settings/search/*`, `AboutEasterEgg`, `DeveloperOptions`, `PerfMeter`, `DeveloperLogScreen`, `SettingsDialog` merge (keeping PostHog About toggle + ACP indexed!), `AgentKind.ACP` alignment cleanly verified, and Phase 2 `en.json` keys + unit tests.

### Phase 3 — Chat UX, Universal Message Queue, Read Aloud, Notifications & Onboarding
- **Message Queue & Composer Merge:** `AppQueueCard.kt` + queue persistence/delay settings merged seamlessly with Intelli's active-turn `Stop`, rejected-send draft preservation, starter chips, and `Cross-Agent Handoff`. Refactor `AcpChatBackend` (`QueueDelivery?`, `store.onTurnEnded`, `store.onThreadMoved`), wire `AgentKind.ACP` in `ChatViewModel.queueTarget()` / `backendOf()`, and update `ChatComposerBehavior` + `ChatComposerBehaviorTest` so `LOCAL` & `ACP` queue when Message Queue is on and fall back to `MidTurnSendMode.BLOCKED` when disabled.
- **Chat Reader & Navigation UX:** `ChatReadAloud.kt` (full-screen reader, 0.5x–2x, sentence/word highlight), `ChatUrlOpener.kt`, expandable composer box, soft borderless token usage pill, `StepGroupPill.kt` (`0+`), multi-block selection / `MarkdownContent` / `MarkdownSelection`, `JumpButtonSetting.kt`, `NavigationPills` & `FloatingAppSwitcher` settings, Chat `⋮` menu, per-app RTL direction (`LanguageManager`, `LanguageScreen`), `AgentLogo.kt` + `drawable-nodpi/agent_logo_*.png` (+ `ACP` logo handling), drawer filters (`ChatHistoryFilters.kt`), `ThemeWallpaper` optimizations (`ThemeGallery.kt`, `ChatWallpaperCard.kt`).
- **Attention, Notifications & Unified Onboarding:** `data/attention/*`, `ui/attention/*`, `ic_notif_attention.xml` (using `R.drawable.ic_stat_intelli` everywhere upstream used `ic_notif_antigem`), Android-side status observation for `AgentKind.ACP` into `AgentNotifier` & `AttentionBanner` (tap-to-open chat), `ui/onboarding/*` (Full Setup Wizard + Security Review quiz, removing `GemmyIntroDialog`), Home-screen Shortcut Icon picker (`ShortcutIconDialog`), `Files` Favorites, and Phase 3 `en.json` keys + unit tests.

### Phase 4 — Teams, Android Virtual Screen, Pets Ecosystem & Final Release Verification
- **Teams:** `agy_ide_bridge/pkg/claude/crew.go`, `pkg/opencode/crew.go`, `agy_ide_bridge/pkg/handlers/agy_step*.go`, `data/teams/*`, `ui/teams/*`, `TeamDmHandoff.kt`, `data/agent/AgentTeamLinks.kt`, `HiddenChats.kt`, Manifest `RoutineAlarmReceiver`, Sidebar & New Chat Teams shortcuts, `MemberEditor` / `PlanUi` (`LOCAL` & `ACP` excluded cleanly), sensitive field masking (`TeamSecret` / API fields).
- **Android Virtual Screen:** `data/vscreen/*`, `ui/vscreen/*`, Manifest `VScreenActivity` / `VScreenStopReceiver` / `VScreenBinderProvider`, Proguard `VScreenService` / `VScreenMain` keep rules, draggable preview button, ADB/Shizuku/root helper fixes (`ShizukuShell`, `AdbConnectManager`, `AndroidAutomation`).
- **Pets Ecosystem & `spidertox/Intelli-pets`:** Picture Pets (`GIF`/`APNG`/`SVG`/sprite import/export/editor), `Pets MCP`, create & seed **`spidertox/Intelli-pets`** (`intelli-pet-index` + reviewed starter packs) on GitHub and configure `PetStore` (`spidertox/Intelli-pets` + `intelli-pet-index`), floating pet badge/glance panel/double-tap action, `BackgroundRecovery` reboot/swipe restoration, `FloatingChatActivity` startup fix, `Jarvis` custom avatar/task fixes.
- **Final Sweep & Release Prep:**
  - Verify zero leftover upstream-brand identifiers (`antigem`, `antidev`, `com.telemetrydeck`, `.antigem_bridge`, `ui/donate`) in source, resources, UI strings, branches, or commits.
  - Run full CI verification (`ci.yml`: Go tests, Node browser extension tests, Kotlin unit tests, Debug APK build; plus release dry-check for NDK / `netcap` pin readiness).
  - Merge `sync/v2.0.9` → `main` and bump `version.json` (`v2.0.13`, `version_code: 158+`) once approved by user so `release.yml` publishes `netcap-v1.1.1` + arm64/chroot/x86_64 APKs + PostHog R8 symbols.

---

## 6. What's Left to the Builder

- Exact file-by-file decomposition during `writing-plans` (grouping edits cleanly inside each phase so no single task mixes unrelated subsystems).
- Exact `en.json` key cleanup / translation ordering (ensuring every `L.*` reference resolves cleanly at compile time and unused upstream `donate.*` keys are excluded).
- Writing/updating JVM & Go unit tests for newly synced modules (DSH, queue state, HTTP reason, git/archive security, pagination windowing, Settings search index, Teams DB/router guards) and ensuring all existing Intelli unit tests (PostHog telemetry policy/sanitizer, ACP transcript/manager, Browser downloads/privacy) stay green.
