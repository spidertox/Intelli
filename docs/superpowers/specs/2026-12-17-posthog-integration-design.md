# Intelli AI — PostHog Full Observability & Feature Flag Design

**Date:** 2026-12-17
**Target Repo:** `/data/user/0/ai.intelli/files/home/projects/Intelli` (`spidertox/Intelli`, post-`v2.0.10`)
**Scope:** Replace TelemetryDeck with PostHog Android SDK (`com.posthog:posthog-android:4.3.12`) on PostHog US Cloud (`https://us.i.posthog.com`) with lifecycle, screen views, UI autocapture, custom domain events, feature flags, scrubbed error tracking, and masked mobile session replay.

---

## 1. Intent & Why

Intelli currently relies solely on **TelemetryDeck** (`com.telemetrydeck:kotlin-sdk:6.0.1`) in [IntelliApplication.kt](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/java/ai/intelli/IntelliApplication.kt#L134-L173) for two lifetime signals (`App.installed` and `App.updated`), while uncaught crashes stay local in [CrashActivity.kt](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/java/ai/intelli/crash/CrashActivity.kt) until users manually open GitHub Issues.

Moving to **PostHog US Cloud** gives Intelli unified observability across standard releases (`arm64`, `-chroot`, `-x86_64`):
- Feature adoption & failure funnels across multi-agent backends (`AGY`, `CLAUDE`, `CODEX`, `OPENCODE`, `ACP`, `LOCAL`), terminal/chroot, browser, netcap, and mini apps
- Remote **Feature Flags & Experiments** without cutting a full APK release
- Automated, scrubbed **Error Tracking** linked to R8 mapping files and replay context
- Visual **Session Replay & UI Interaction** diagnostics (`$autocapture`, `$rageclick`, `$dead_click`) while enforcing hard privacy boundaries around Private Space, credentials, chat content, and terminal views

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals
1. **Replace TelemetryDeck completely** — remove `com.telemetrydeck:kotlin-sdk`, `TelemetryDeckInitProvider`, `TelemetryDeck` ProGuard keep rules, and legacy `SafeSignalCache` / `NoSessionTracking` scaffolding once migrated.
2. **Full PostHog client tracking suite (US Cloud)** on authorized builds:
   - Application lifecycle events (`Application Installed`, `Updated`, `Opened`, `Backgrounded`) + deep link capture
   - Activity + Compose destination `$screen` tracking across Intelli's single-activity navigation modes and Settings sections
   - UI interactions (`captureElementInteractions`, `captureRageClicks`, `captureDeadClicks`)
   - Privacy-safe custom domain events (metadata only — never prompt/message text, API keys, passwords, SSH hosts, or OAuth tokens)
   - Feature flags & remote config (`preloadFeatureFlags`, `sendFeatureFlagEvent`)
   - Scrubbed crash/error tracking (`errorTrackingConfig.autoCapture`, `captureNativeCrashes`, manual `captureException`)
   - Mobile Session Replay (`sessionReplay = true`) masking sensitive secrets, Private Space, Chat content, and Terminal views while keeping IDE, Notes, Files, Run, Network Interceptor, and UI chrome visible
3. **Quarantine Debug & Unofficial builds cleanly** — `BuildConfig.DEBUG` stays OFF unless a developer explicitly supplies a separate `POSTHOG_DEBUG_PROJECT_TOKEN` in `local.properties`/env; release telemetry runs only when `BuildConfig.POSTHOG_PROJECT_TOKEN` is non-blank and provenance checks pass.
4. **Preserve Intelli's crash UX & process isolation** — `:crash` process (`CrashActivity`) continues to work identically on fatal errors, and PostHog captures + delegates cleanly to [CrashHandler.kt](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/java/ai/intelli/crash/CrashHandler.kt).
5. **Honest privacy controls & documentation** — expose an opt-out toggle in Settings, update both [README.md](file:///data/user/0/ai.intelli/files/home/projects/Intelli/README.md#L468-L470) and [docs/privacy.html](file:///data/user/0/ai.intelli/files/home/projects/Intelli/docs/privacy.html), and register new UI strings via `scripts/i18n/add_text.py`.

### Non-Goals
- **Surveys UI (`posthog-android-surveys-compose`):** excluded from this integration (`surveys = false`).
- **Indus Appstore workflow (`indus-store.yml` / `build_indus_bundle.sh`):** explicitly out of scope (paused/stopped per project decision; release secret injection targets `.github/workflows/release.yml` only).
- **LLM Observability / prompt logging:** Intelli never captures user prompts or AI replies via event properties.
- **Go bridge (`agy_ide_bridge`) direct PostHog SDK:** telemetry flows through the Android app layer; Go/bridge errors surfaced to Android can be forwarded via scrubbed `captureException` or domain events.

### Anti-Goals (Unacceptable Failure Modes)
- Initializing PostHog inside the `:crash` process (`CrashHandler.isCrashProcess(this)` must return before telemetry starts).
- Initializing PostHog in `BuildConfig.DEBUG` against the production `POSTHOG_PROJECT_TOKEN`, or on unauthorized APK repacks without matching `BUILD_PROVENANCE` and `RELEASE_CERT_SHA256`.
- Breaking `CrashActivity` launch or losing local `last_crash.txt` reports when a fatal crash happens.
- Recording or transmitting unmasked Private Space screens, passwords/API keys/SSH secrets, Chat message content, Terminal views, OAuth redirect URL query params, or Android Logcat output (`captureLogcat = true` is forbidden).

---

## 3. Constraints in the Intelli Codebase

1. **Open-source build provenance & dual token resolution ([IntelliApplication.kt](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/java/ai/intelli/IntelliApplication.kt#L135-L240)):**
   - Gradle generates:
     - `BuildConfig.POSTHOG_PROJECT_TOKEN`: resolved from Gradle property / `local.properties` / env `POSTHOG_PROJECT_TOKEN`, defaulting to `""`.
     - `BuildConfig.POSTHOG_DEBUG_PROJECT_TOKEN`: resolved from Gradle property / `local.properties` / env `POSTHOG_DEBUG_PROJECT_TOKEN`, defaulting to `""`.
     - `BuildConfig.POSTHOG_HOST`: `"https://us.i.posthog.com"`.
   - Runtime gate before setup:
     - In `BuildConfig.DEBUG`: initialize **only** if `BuildConfig.POSTHOG_DEBUG_PROJECT_TOKEN` is non-blank (otherwise dormant — zero events/replays hit production).
     - In release: require `originSignature() == BuildConfig.BUILD_PROVENANCE`, `RELEASE_CERT_SHA256.isNotBlank()`, `isOfficialRelease()`, and `BuildConfig.POSTHOG_PROJECT_TOKEN.isNotBlank()`.
   - [release.yml](file:///data/user/0/ai.intelli/files/home/projects/Intelli/.github/workflows/release.yml) passes `POSTHOG_PROJECT_TOKEN: ${{ secrets.POSTHOG_PROJECT_TOKEN }}` to APK build steps; until the repository secret is populated, release builds still succeed with PostHog safely dormant.
2. **Process & Startup safety ([AndroidManifest.xml](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/AndroidManifest.xml#L68-L85)):**
   - `posthog-android` `4.3.12` does not register an auto-init `ContentProvider` in its manifest, so manual `PostHogAndroid.setup(context, config)` in `IntelliApplication.onCreate()` (after `isCrashProcess` and signature/token checks) controls exact initialization order.
3. **Single-Activity Navigation ([MainActivity.kt](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/java/ai/intelli/MainActivity.kt#L465-L845)):**
   - Intelli uses one `MainActivity` (`launchMode="singleTask"`) rendering persistent Compose views (`AppViewMode`) and modal `SettingsDialog` sections. Explicit screen calls must hook into `currentViewMode` and `SettingsSection` transitions (plus `FloatingChatActivity`, `TerminalActivity`, `InterceptorActivity`, `MiniAppActivity` where applicable).
   - `MainActivity.onNewIntent(intent)` must call `setIntent(intent)` right after `super.onNewIntent(intent)` so PostHog's `captureDeepLinks` inspects warm intents accurately.
4. **Release APK variants ([app/build.gradle.kts](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/build.gradle.kts#L155-L204)):**
   - Standard (`arm64`), `-chroot`, and `-x86_64` share `applicationId = "ai.intelli"` and the same `versionCode`/`versionName`, yet produce distinct R8 `mapping.txt` files. Each variant gets a distinct `releaseIdentifier` (`"${BuildConfig.APPLICATION_ID}${BuildConfig.APK_SUFFIX}${sdkSuffix}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"`, where `sdkSuffix` is `""` for default `appTargetSdk == 28` or `"-sdk$appTargetSdk"` if overridden).
5. **Localization & `minSdk = 24`:**
   - All new user-facing Settings strings must be added to `app/src/main/assets/i18n/en.json` via `python3 scripts/i18n/add_text.py` and read through `ai.intelli.i18n.L.*`.
   - `com.posthog:posthog-android:4.3.12` targets Android `minSdk = 23` and Java 8 bytecode, matching Intelli's `minSdk = 24`, `compileSdk = 37`, Java 17 setup cleanly.

---

## 4. Approaches Considered

| Approach | Summary | Trade-offs | Decision |
|---|---|---|---|
| **A. `@posthog/wizard` CLI (`npx @posthog/wizard`)** | External interactive TUI + AI agent edits Gradle/Kotlin after browser OAuth | Cannot run non-interactively cleanly without pre-minted Personal API Key + risks bypassing Intelli's `:crash` guard, provenance checks, dual debug/release tokens, `AppViewMode` navigation, 3-variant R8 mapping IDs, and `CrashReportScrubber` | Rejected |
| **B. Minimal Analytics + Flags only** | Only custom events and feature flags, skipping Error Tracking & Session Replay | Lower privacy surface & binary footprint, but misses automated deobfuscated crash telemetry and replay/rage-click UX debugging requested by owner | Rejected per owner choice |
| **C. Direct Kotlin/Gradle Full Suite with Privacy Layer** | Native `posthog-android:4.3.12` inside a thin `IntelliTelemetry` facade enforcing `CrashReportScrubber` `beforeSend`, scoped Compose/View replay masking, `captureLogcat = false`, separate debug token gate, deterministic hashed ID, and CI R8 symbolication support | Complete observability across crashes, UX interactions, flags, and replays with explicit isolation on sensitive surfaces (Private Space, Credentials, Chat, Terminal) while keeping IDE/Notes/Files/Run/Network Inspector visible | **Selected** |

---

## 5. Architecture & Detailed Design

### 5.1 Gradle & Manifest Changes
- Remove `implementation("com.telemetrydeck:kotlin-sdk:6.0.1")` from `app/build.gradle.kts` and add `implementation("com.posthog:posthog-android:4.3.12")` (using Gradle Version Catalog `gradle/libs.versions.toml` or `app/build.gradle.kts` matching project style).
- Add helper in `app/build.gradle.kts` reading `POSTHOG_PROJECT_TOKEN` and `POSTHOG_DEBUG_PROJECT_TOKEN` from Gradle properties, `local.properties`, or environment variables (defaulting to `""`) and emit `BuildConfig.POSTHOG_PROJECT_TOKEN`, `BuildConfig.POSTHOG_DEBUG_PROJECT_TOKEN`, and `BuildConfig.POSTHOG_HOST = "https://us.i.posthog.com"`. Also expose `BuildConfig.TARGET_SDK` / release identifier suffix cleanly.
- Remove `<provider android:name="com.telemetrydeck.sdk.TelemetryDeckInitProvider" ... />` from [AndroidManifest.xml](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/AndroidManifest.xml#L68-L72).
- Replace TelemetryDeck ProGuard lines in [app/proguard-rules.pro](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/proguard-rules.pro#L25-L27) with any needed PostHog reflection/model keeps beyond PostHog's AAR `consumer-rules.pro`.

### 5.2 `IntelliTelemetry` Facade & Scrubber (`ai.intelli.telemetry`)
Create `app/src/main/java/ai/intelli/telemetry/`:
1. **`IntelliTelemetry.kt`**
   - Guarded `init(application: Application)`:
     - Selects token based on `BuildConfig.DEBUG` (`POSTHOG_DEBUG_PROJECT_TOKEN`) vs official release (`POSTHOG_PROJECT_TOKEN`); skips setup if token is blank.
     - Deterministic anonymous UUID derived from [SimpleTelemetryId.getUniqueUserId(application)](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/java/ai/intelli/SimpleTelemetryId.kt#L22-L47) (`UUID.nameUUIDFromBytes(...)`) supplied via `config.getAnonymousId`, with `reuseAnonymousId = true` and `personProfiles = PersonProfiles.IDENTIFIED_ONLY`.
     - PostHog config:
       - `host = BuildConfig.POSTHOG_HOST` (`https://us.i.posthog.com`)
       - `debug = BuildConfig.DEBUG`
       - `optOut = !TelemetryPreference.isEnabled(application)`
       - `captureApplicationLifecycleEvents = true`
       - `captureDeepLinks = true`
       - `captureScreenViews = true`
       - `captureElementInteractions = true`, `captureRageClicks = true`, `captureDeadClicks = true`
       - `preloadFeatureFlags = true`, `sendFeatureFlagEvent = true`
       - `surveys = false`
       - `errorTrackingConfig.autoCapture = true`, `errorTrackingConfig.captureNativeCrashes = true`
       - `sessionReplay = true` with:
         - `sessionReplayConfig.maskAllTextInputs = true`
         - `sessionReplayConfig.maskAllImages = true`
         - `sessionReplayConfig.captureLogcat = false`
         - `sessionReplayConfig.captureTouches = true`
         - `sessionReplayConfig.throttleDelayMs = 1000L`
         - `sessionReplayConfig.screenshotCompressionQuality = 30`
       - `releaseIdentifier` set per build variant/targetSdk
       - `addBeforeSend(IntelliBeforeSendSanitizer(application))`
   - Public wrappers (safe no-ops when uninitialized or opted out):
     - `capture(event: String, properties: Map<String, Any> = emptyMap())`
     - `screen(screenName: String, properties: Map<String, Any> = emptyMap())`
     - `captureException(throwable: Throwable, properties: Map<String, Any> = emptyMap())`
     - `addBreadcrumb(message: String, metadata: Map<String, Any> = emptyMap())`
     - `isFeatureEnabled(key: String, defaultValue: Boolean = false): Boolean`
     - `getFeatureFlag(key: String): Any?`
     - `setEnabled(enabled: Boolean)` -> persists `TelemetryPreference` + calls `PostHog.optIn()` / `PostHog.optOut()`

2. **`IntelliTelemetrySanitizer.kt` (pure Kotlin logic + Android `PostHogBeforeSend` adapter)**
   - Strips URL query parameters and fragments (`?...` / `#...`) from deep-link & URL properties (`$current_url`, `$deeplink_url`, `url`, `referrer`, `$referrer`) so OAuth tokens or callback URLs never leave the device.
   - Scrubs `$exception_list` messages/frames-metadata, `$exception_personURL`, breadcrumbs, and custom string properties using [CrashReportScrubber.scrub(context, value)](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/java/ai/intelli/crash/CrashReportScrubber.kt#L21) patterns (removing app/storage paths, IPv4/IPv6, hostnames, emails, bearer/API keys/secret tokens).
   - Extracted pure-Kotlin helper so JVM unit tests verify stripping & scrubbing deterministically without Android framework dependencies.

### 5.3 Crash Handler Chaining & ANR Reporting
- Order in `IntelliApplication.onCreate()`:
  1. `CrashHandler.install(this)` registers `CrashHandler` first.
  2. `if (CrashHandler.isCrashProcess(this)) return` exits `:crash` process before any telemetry starts.
  3. Provenance & token check -> `IntelliTelemetry.init(this)` registers `PostHogErrorTrackingAutoCaptureIntegration` **on top of** `CrashHandler`.
- Fatal crash path: PostHog intercepts first, queues & flushes scrubbed `$exception`, then delegates down the handler chain to `CrashHandler`, which writes `last_crash.txt`, starts `:crash` `CrashActivity`, and terminates the dying process.
- Also forward `AnrDiagnostics` stalls and `CrashBreadcrumbs` transitions cleanly via `IntelliTelemetry.captureException` / `addBreadcrumb`.

### 5.4 Navigation, Custom Events & Replay Masking Scope
- **Screen tracking:**
  - `LaunchedEffect(currentViewMode)` in `MainActivity.kt` emits `IntelliTelemetry.screen("Main/${currentViewMode.name}")`.
  - When `SettingsDialog` is open, `LaunchedEffect(currentSection)` emits `IntelliTelemetry.screen("Settings/${currentSection.name}")`.
  - Secondary activities (`FloatingChatActivity`, `TerminalActivity`, `InterceptorActivity`, `MiniAppActivity`) emit clean screen names on start/resume without dynamic file paths or URLs.
- **High-value privacy-safe domain events:**
  - Agent switch / message dispatched / mid-turn stopped / cross-agent handoff (`agent_kind`, `mid_turn_mode`, `has_attachments`, never message content)
  - ACP agent install/probe outcome (`preset_id`, `success`), Local model load/inference outcome (`status`, never prompt or file name), Chroot install/enter, Network Interceptor toggle, App update check / download triggered, Settings search usage (`has_query`, `result_count`, never raw search query text).
- **Scoped Session Replay & Autocapture Masking (Builder decision on exact wrapper boundaries):**
  - **Masked (`Modifier.postHogMask()` + `Modifier.postHogAutocaptureNoCapture()`, and `android:tag="ph-no-capture"` on Android `View` hosts):**
    1. **`PrivateSpaceScreen`** (keeps existing `FLAG_SECURE` + modifier defense-in-depth).
    2. **Secrets & Credential Forms** (`ServersSettingsScreen`, `ClaudeProvidersPage`, `OpenCodeProvidersPage`, `GitHubScreen`, `ChatBackupsDialog`, `ChrootSetupScreen`, `ChrootSettingsScreens`, API key/SSH password/token dialogs).
    3. **Chat Message Content** across both `ChatScreen` and `FloatingChatActivity`: `UserMessageBubble`, `MessageBubble`, `MarkdownBlockView`, `ThinkingAccordion`, and `ActiveContextSummaryCard` (including chat input/attachments where sensitive).
    4. **Terminal Views**: persistent `TerminalView` host in `MainActivity`, `TerminalActivity`, and `LocalTerminalDialog`.
  - **Visible in Session Replay (not extra-masked beyond SDK defaults):**
    - `IdeScreen` (`CodeEditorView`), `NotesScreen`, `FileExplorer`, `RunScreen`, `NetworkScreen` / `InterceptorActivity`, and non-sensitive navigation bars, top bars, drawers, buttons, tabs, and dialogs — per owner choice (`maskAllTextInputs = true` and `maskAllImages = true` remain enabled at SDK config level as PostHog defaults; no custom canvas masking is added to IDE/Notes/Files/Run/Network).

### 5.5 Settings Opt-Out & Lockstep Privacy Disclosures
- Add `TelemetryPreference` (stored in `anti_gem_sync_prefs`, default `true`) with a reactive `StateFlow<Boolean>` toggle shown in **Settings → About** (and indexed in `SettingsSearch.kt` under `"telemetry"`, `"analytics"`, `"privacy"`, `"crash"`). Toggle immediately invokes `IntelliTelemetry.setEnabled(enabled)`.
- Update `app.antiGemApplication.unofficialBuildAnalyticsDisabled` and add Settings/Privacy strings via `python3 scripts/i18n/add_text.py`.
- Update **both**:
  1. [README.md](file:///data/user/0/ai.intelli/files/home/projects/Intelli/README.md#L468-L470) (`## Analytics`)
  2. [docs/privacy.html](file:///data/user/0/ai.intelli/files/home/projects/Intelli/docs/privacy.html) (Summary, Section 3, and Section 6)
  so public docs accurately state PostHog US Cloud usage, anonymous hashed device ID, scrubbed error tracking, masked session replay boundaries, debug-token isolation, and Settings opt-out control.

### 5.6 CI R8 `mapping.txt` Symbolication ([release.yml](file:///data/user/0/ai.intelli/files/home/projects/Intelli/.github/workflows/release.yml))
- Inject `POSTHOG_PROJECT_TOKEN: ${{ secrets.POSTHOG_PROJECT_TOKEN }}` into the release build steps (`Build Release APKs`, `Build chroot Release APK`, `Build x86_64 Release APK`).
- After each variant builds, add a conditional upload step (`if: env.POSTHOG_CLI_API_KEY != '' && env.POSTHOG_PROJECT_ID != ''`) invoking `posthog-cli exp proguard upload` with that variant's `mapping.txt` and matching `--map-id` (`ai.intelli<suffix>@<versionName>+<versionCode>`). Without secrets set, the workflow stays green and continues attaching mapping zips to GitHub Releases.

---

## 6. Builder Decisions Recorded (Calls Made)

The following minor/implementation-level calls are recorded in this spec for clarity during review:
1. **`indus-store.yml` out of scope:** Left untouched per project decision stopping Indus Appstore builds; `releaseIdentifier` still includes `-sdk$appTargetSdk` if `-PtargetSdk` differs from `28` so variant IDs cannot collide.
2. **Lockstep web policy (`docs/privacy.html`):** Updated alongside `README.md` (`## Analytics`) in the same implementation PR so the website privacy policy matches app behavior.
3. **Settings placement & SDK opt-out storage:** Telemetry opt-out toggle placed in **Settings → About** backed by `TelemetryPreference` in `anti_gem_sync_prefs` (passed cleanly via `config.optOut = !TelemetryPreference.isEnabled(app)` + `PostHog.optIn()`/`optOut()`).
4. **Release CI non-blocking symbolication:** `posthog-cli exp proguard upload` runs conditionally only when `POSTHOG_CLI_API_KEY` and `POSTHOG_PROJECT_ID` secrets are configured.

---

## 7. Verification Scope
- Pure-Kotlin JVM unit tests for `IntelliTelemetrySanitizer` (URL query stripping, `$exception` property scrubbing, key/token redaction via shared scrub patterns, debug vs release token/provenance gating, release identifier formatting) + `TelemetryPreference` toggle behavior.
- Full CI `.github/workflows/ci.yml`: Go unit tests, Browser Extension tests, `:app:testDebugUnitTest`, and `:app:assembleDebug` (also verifying `DEBUG` builds compile cleanly when `POSTHOG_DEBUG_PROJECT_TOKEN` is blank).
- ProGuard / R8 verification: check `consumer-rules.pro` and run `:app:testDebugUnitTest` / release minify check on CI before next tagged release.
