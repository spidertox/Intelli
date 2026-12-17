# PostHog Full Observability & Feature Flag Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace TelemetryDeck with PostHog Android SDK (`com.posthog:posthog-android:4.3.12`) configured for US Cloud (`https://us.i.posthog.com`) with lifecycle tracking, screen views, UI autocapture, privacy-safe domain events, feature flags, scrubbed error tracking, and scoped mobile session replay.

**Architecture:** Extract pure-Kotlin configuration policy (`TelemetryConfigPolicy`) and shared text/URL sanitization (`TextScrubber` + `IntelliTelemetrySanitizer`) so JVM unit tests verify token isolation, provenance gates, variant release identifiers, URL query stripping, and `$exception` secret redaction deterministically. Wrap `PostHogAndroid` behind a single `IntelliTelemetry` facade initialized in `IntelliApplication` after `:crash` process bailout and provenance verification, while gating replay masking cleanly via shared `Modifier.maskSensitiveTelemetry()` helpers.

**Tech Stack:** Kotlin 2.3.20, Android Gradle Plugin 9.5.1, Jetpack Compose BOM 2026.11.01, `com.posthog:posthog-android:4.3.12`, JUnit 4, Python 3 (`scripts/i18n/add_text.py`), GitHub Actions (`ci.yml`, `release.yml`).

**Spec:** [docs/superpowers/specs/2026-12-17-posthog-integration-design.md](file:///data/user/0/ai.intelli/files/home/projects/Intelli/docs/superpowers/specs/2026-12-17-posthog-integration-design.md)

## Global Constraints

- `minSdk = 24`, `appTargetSdk = 28` default, `compileSdk = 37`, Java 17 toolchain (`com.posthog:posthog-android:4.3.12` targets `minSdk = 23` and Java 8 bytecode).
- Dual token isolation: `BuildConfig.DEBUG` builds stay OFF unless `POSTHOG_DEBUG_PROJECT_TOKEN` is non-blank; official release builds use `POSTHOG_PROJECT_TOKEN` only when `BUILD_PROVENANCE`, `RELEASE_CERT_SHA256`, and `isOfficialRelease()` all pass.
- `:crash` isolation: `CrashHandler.install(this)` runs before telemetry, `if (CrashHandler.isCrashProcess(this)) return` executes before `IntelliTelemetry.init(this)`, and fatal crashes delegate cleanly down the handler chain to `CrashHandler`.
- Scoped Session Replay privacy: `maskAllTextInputs = true`, `maskAllImages = true`, `captureLogcat = false`; explicit masking applied **only** to Private Space, Secrets/Credentials, Chat message content (`ChatScreen` + `FloatingChatActivity`), and Terminal views — keeping IDE, Notes, Files, Run, and Network Inspector visible.
- All user-visible strings must be registered in `app/src/main/assets/i18n/en.json` via `python3 scripts/i18n/add_text.py` and read through `ai.intelli.i18n.L.*`.
- Indus Appstore workflow (`indus-store.yml`) is out of scope and left untouched; local Kotlin/Android builds are verified via GitHub Actions `.github/workflows/ci.yml` (`ANDROID_HOME`/Gradle cache are absent in local Termux).

## Review Focus

1. **OAuth/deep-link query token leakage:** URLs with credentials, query strings, or fragments (`intelli://oauth?code=secret#frag`, `https://user:pass@host/p?token=x`) passed in `$current_url`, `$deeplink_url`, `url`, or `$referrer` must strip userinfo, `?query`, and `#fragment`.
2. **Secret leakage inside exceptions or custom properties:** `$exception_list` messages, breadcrumb text, or event strings containing `Bearer ...`, `api_key=...`, e-mail addresses, local `/data/user/0/ai.intelli/...` paths, or IPs must be scrubbed by the shared sanitizer before caching/sending.
3. **Debug build leaking into Production PostHog project:** `isDebug = true` with blank `debugToken` and non-blank `releaseToken` must resolve to disabled (`null`) so developer builds never touch Production quotas or replays.
4. **Repackaged unofficial release APK bypassing gating:** `isDebug = false` with non-blank `releaseToken` but `isOfficialRelease = false` or `provenanceMatched = false` must resolve to disabled (`null`).
5. **Variant R8 mapping collisions:** standard `arm64`, `-chroot`, `-x86_64`, and `-PtargetSdk=35` builds with identical `applicationId`, `versionName`, and `versionCode` must yield distinct `releaseIdentifier` strings.

---

### Task 1: Gradle Dependencies, Dual Token Config Policy & Manifest / ProGuard Migration

**Files:**
- Create: `app/src/main/java/ai/intelli/telemetry/TelemetryConfigPolicy.kt`
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/proguard-rules.pro`
- Test: `app/src/test/java/ai/intelli/telemetry/IntelliTelemetryConfigPolicyTest.kt`

**Interfaces:**
- Produces:
  - `data class ResolvedTelemetryConfig(val projectToken: String, val host: String, val releaseIdentifier: String, val isDebugBuild: Boolean)` in `ai.intelli.telemetry`
  - `object TelemetryConfigPolicy` with `fun resolveConfig(isDebug: Boolean, provenanceMatched: Boolean, releaseCertConfigured: Boolean, isOfficialRelease: Boolean, releaseToken: String, debugToken: String, host: String, applicationId: String, apkSuffix: String, targetSdk: Int, versionName: String, versionCode: Int): ResolvedTelemetryConfig?`
  - `fun formatReleaseIdentifier(applicationId: String, apkSuffix: String, targetSdk: Int, versionName: String, versionCode: Int): String`
  - `BuildConfig.POSTHOG_PROJECT_TOKEN`, `BuildConfig.POSTHOG_DEBUG_PROJECT_TOKEN`, `BuildConfig.POSTHOG_HOST`, `BuildConfig.APP_TARGET_SDK`

- [ ] **Step 1: Write failing unit tests for `TelemetryConfigPolicy` in `IntelliTelemetryConfigPolicyTest.kt`**

```kotlin
package ai.intelli.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntelliTelemetryConfigPolicyTest {
    @Test
    fun `debug build stays disabled when debug token is blank even if release token exists`() {
        val resolved = TelemetryConfigPolicy.resolveConfig(
            isDebug = true,
            provenanceMatched = true,
            releaseCertConfigured = true,
            isOfficialRelease = false,
            releaseToken = "phc_prod_123",
            debugToken = "   ",
            host = "https://us.i.posthog.com",
            applicationId = "ai.intldev",
            apkSuffix = "",
            targetSdk = 28,
            versionName = "2.0.10",
            versionCode = 155
        )
        assertNull(resolved)
    }

    @Test
    fun `debug build uses debug token when explicitly configured`() {
        val resolved = TelemetryConfigPolicy.resolveConfig(
            isDebug = true,
            provenanceMatched = true,
            releaseCertConfigured = true,
            isOfficialRelease = false,
            releaseToken = "phc_prod_123",
            debugToken = " phc_stage_456 ",
            host = "https://us.i.posthog.com",
            applicationId = "ai.intldev",
            apkSuffix = "",
            targetSdk = 28,
            versionName = "2.0.10",
            versionCode = 155
        )
        assertEquals("phc_stage_456", resolved?.projectToken)
        assertEquals(true, resolved?.isDebugBuild)
    }

    @Test
    fun `unofficial release build stays disabled even when release token exists`() {
        assertNull(
            TelemetryConfigPolicy.resolveConfig(
                isDebug = false,
                provenanceMatched = true,
                releaseCertConfigured = true,
                isOfficialRelease = false,
                releaseToken = "phc_prod_123",
                debugToken = "",
                host = "https://us.i.posthog.com",
                applicationId = "ai.intelli",
                apkSuffix = "",
                targetSdk = 28,
                versionName = "2.0.10",
                versionCode = 155
            )
        )
        assertNull(
            TelemetryConfigPolicy.resolveConfig(
                isDebug = false,
                provenanceMatched = false,
                releaseCertConfigured = true,
                isOfficialRelease = true,
                releaseToken = "phc_prod_123",
                debugToken = "",
                host = "https://us.i.posthog.com",
                applicationId = "ai.intelli",
                apkSuffix = "",
                targetSdk = 28,
                versionName = "2.0.10",
                versionCode = 155
            )
        )
    }

    @Test
    fun `official release formats variant-specific releaseIdentifier values without collisions`() {
        val normal = TelemetryConfigPolicy.formatReleaseIdentifier("ai.intelli", "", 28, "2.0.10", 155)
        val chroot = TelemetryConfigPolicy.formatReleaseIdentifier("ai.intelli", "-chroot", 28, "2.0.10", 155)
        val x86 = TelemetryConfigPolicy.formatReleaseIdentifier("ai.intelli", "-x86_64", 28, "2.0.10", 155)
        val sdk35 = TelemetryConfigPolicy.formatReleaseIdentifier("ai.intelli", "", 35, "2.0.10", 155)
        assertEquals("ai.intelli@2.0.10+155", normal)
        assertEquals("ai.intelli-chroot@2.0.10+155", chroot)
        assertEquals("ai.intelli-x86_64@2.0.10+155", x86)
        assertEquals("ai.intelli-sdk35@2.0.10+155", sdk35)
    }
}
```

- [ ] **Step 2: Implement pure-Kotlin `TelemetryConfigPolicy` in `app/src/main/java/ai/intelli/telemetry/TelemetryConfigPolicy.kt`**
  - Signatures: `ResolvedTelemetryConfig` and `TelemetryConfigPolicy.resolveConfig(...)`, `formatReleaseIdentifier(...)`.
  - When `!provenanceMatched || !releaseCertConfigured`, return `null`.
  - When `isDebug`, select trimmed `debugToken`; when `!isDebug`, require `isOfficialRelease` and select trimmed `releaseToken`. If selected token or `host.trim()` is blank, return `null`.

- [ ] **Step 3: Wire PostHog dependency, `BuildConfig` token fields, Manifest & ProGuard cleanup**
  - In `gradle/libs.versions.toml`: add `posthogAndroid = "4.3.12"` and `posthog-android = { module = "com.posthog:posthog-android", version.ref = "posthogAndroid" }`.
  - In `app/build.gradle.kts`:
    - Add helper `resolveConfigProp(name: String): String` reading `findProperty(name)`, `rootProject.file("local.properties")` (UTF-8 `java.util.Properties` if present), then `System.getenv(name)`, escaping double-quotes/backslashes cleanly, defaulting to `""`.
    - Emit `buildConfigField` for `POSTHOG_PROJECT_TOKEN`, `POSTHOG_DEBUG_PROJECT_TOKEN`, `POSTHOG_HOST` (`"https://us.i.posthog.com"`), and `int APP_TARGET_SDK = $appTargetSdk`.
    - Replace `implementation("com.telemetrydeck:kotlin-sdk:6.0.1")` with `implementation(libs.posthog.android)`.
  - In `app/src/main/AndroidManifest.xml`: remove the `<provider android:name="com.telemetrydeck.sdk.TelemetryDeckInitProvider" ... />` entry and its obsolete comment (PostHog 4.3.12 has no auto-init manifest provider).
  - In `app/proguard-rules.pro`: replace `# TelemetryDeck Kotlin SDK (release minify)` block with `-dontwarn com.posthog.**` (AAR `consumer-rules.pro` ships PostHog keep rules automatically; keep explicit attributes check `#-keepattributes SourceFile,LineNumberTable` note or enable `-keepattributes LineNumberTable,SourceFile` if missing — check `app/proguard-rules.pro` lines 81-124 first so stack traces preserve line numbers!).

- [ ] **Step 4: Commit Task 1**
  - `git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/AndroidManifest.xml app/proguard-rules.pro app/src/main/java/ai/intelli/telemetry/TelemetryConfigPolicy.kt app/src/test/java/ai/intelli/telemetry/IntelliTelemetryConfigPolicyTest.kt`
  - `git commit -m "build(telemetry): configure posthog-android SDK, dual token BuildConfig, and config policy tests"`

---

### Task 2: Shared Scrubber Extraction, PostHog `BeforeSend` Sanitizer & `TelemetryPreference`

**Files:**
- Create: `app/src/main/java/ai/intelli/crash/TextScrubber.kt`
- Modify: `app/src/main/java/ai/intelli/crash/CrashReportScrubber.kt`
- Create: `app/src/main/java/ai/intelli/telemetry/IntelliTelemetrySanitizer.kt`
- Create: `app/src/main/java/ai/intelli/telemetry/TelemetryPreference.kt`
- Test: `app/src/test/java/ai/intelli/telemetry/IntelliTelemetrySanitizerTest.kt`

**Interfaces:**
- Consumes: `CrashReportScrubber.scrub(context, report)`
- Produces:
  - `object TextScrubber` with `fun scrub(text: String, packageName: String? = null): String` and `fun stripUrlSecrets(rawUrl: String): String` (pure Kotlin, zero Android framework dependency)
  - `object IntelliTelemetrySanitizer` with `fun sanitizeProperties(properties: MutableMap<String, Any>, packageName: String? = null)` and `class IntelliBeforeSend(private val packageName: String) : PostHogBeforeSend`
  - `object TelemetryPreference` (`init(context: Context)`, `val enabled: StateFlow<Boolean>`, `fun isEnabled(context: Context): Boolean`, `fun setEnabled(context: Context, enabled: Boolean)`)

- [ ] **Step 1: Write failing unit tests in `IntelliTelemetrySanitizerTest.kt`**

```kotlin
package ai.intelli.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelliTelemetrySanitizerTest {
    @Test
    fun `stripUrlSecrets removes userinfo, query params, and fragments`() {
        assertEquals(
            "intelli://oauth",
            TextScrubber.stripUrlSecrets("intelli://oauth?code=secret123&state=xyz#access_token=abc")
        )
        assertEquals(
            "https://example.com/callback",
            TextScrubber.stripUrlSecrets("https://alice:hunter2@example.com/callback?token=phc_123")
        )
    }

    @Test
    fun `sanitizeProperties strips url keys and scrubs tokens, emails, and app paths in strings and exception maps`() {
        val props = mutableMapOf<String, Any>(
            "\$current_url" to "intelli://auth?code=super_secret",
            "\$deeplink_url" to "https://user:pw@app.example.com/open?session=xyz",
            "\$exception_list" to listOf(
                mapOf(
                    "type" to "IllegalStateException",
                    "value" to "Bearer eyJhbGciOiJIUzI1NiJ9.payload_123 at /data/user/0/ai.intelli/files/home/secret.txt user@example.com 192.168.1.44"
                )
            ),
            "custom_note" to "api_key=sk_live_secret_value_123456",
            "agent_kind" to "ACP",
            "attachment_count" to 2
        )

        IntelliTelemetrySanitizer.sanitizeProperties(props, packageName = "ai.intelli")

        assertEquals("intelli://auth", props["\$current_url"])
        assertEquals("https://app.example.com/open", props["\$deeplink_url"])
        assertEquals("ACP", props["agent_kind"])
        assertEquals(2, props["attachment_count"])

        val custom = props["custom_note"] as String
        assertFalse(custom.contains("sk_live_secret_value"))

        @Suppress("UNCHECKED_CAST")
        val excList = props["\$exception_list"] as List<Map<String, Any?>>
        val value = excList.first()["value"] as String
        assertFalse(value.contains("eyJhbGciOi"))
        assertFalse(value.contains("ai.intelli"))
        assertFalse(value.contains("user@example.com"))
        assertFalse(value.contains("192.168.1.44"))
        assertTrue(value.contains("~/secret.txt"))
    }
}
```

- [ ] **Step 2: Extract pure-Kotlin `TextScrubber` and refactor `CrashReportScrubber`**
  - Move regex constants and scrub logic into `app/src/main/java/ai/intelli/crash/TextScrubber.kt`, parameterized on nullable `packageName: String?`. Keep `stripUrlSecrets(rawUrl: String): String` returning scheme/authority (without `userinfo@`) + path without `?query` or `#fragment`.
  - Update `CrashReportScrubber.scrub(context: Context, report: String): String` to delegate directly to `TextScrubber.scrub(report, context.packageName)`.

- [ ] **Step 3: Implement `IntelliTelemetrySanitizer.kt` & `TelemetryPreference.kt`**
  - In `IntelliTelemetrySanitizer.kt`:
    - Sanitize URL keys (`$current_url`, `$deeplink_url`, `$referrer`, `$referring_domain`, `url`, `referrer`) via `TextScrubber.stripUrlSecrets(...)`.
    - Recursively sanitize `String` values, `Map<*, *>`, and `List<*>` inside `properties` (especially `$exception_list`, `$exception_steps`, `message`, error metadata) using `TextScrubber.scrub(..., packageName)`.
    - Implement `IntelliBeforeSend(private val packageName: String) : PostHogBeforeSend` calling `event.properties?.let { sanitizeProperties(it, packageName) }` and returning `event` (also sanitizing `\$set` or dropping empty string leaks).
  - In `TelemetryPreference.kt`:
    - Follow [ReplyCostSetting.kt](file:///data/user/0/ai.intelli/files/home/projects/Intelli/app/src/main/java/ai/intelli/data/preferences/ReplyCostSetting.kt) pattern on `anti_gem_sync_prefs`, key `"telemetry_enabled"`, default `true`, exposing `val enabled: StateFlow<Boolean>`, `init(context)`, `isEnabled(context)`, and `setEnabled(context, enabled)`.

- [ ] **Step 4: Commit Task 2**
  - `git add app/src/main/java/ai/intelli/crash/TextScrubber.kt app/src/main/java/ai/intelli/crash/CrashReportScrubber.kt app/src/main/java/ai/intelli/telemetry/IntelliTelemetrySanitizer.kt app/src/main/java/ai/intelli/telemetry/TelemetryPreference.kt app/src/test/java/ai/intelli/telemetry/IntelliTelemetrySanitizerTest.kt`
  - `git commit -m "feat(telemetry): add shared TextScrubber, PostHog beforeSend sanitizer, and TelemetryPreference"`

---

### Task 3: `IntelliTelemetry` Facade & `IntelliApplication` Migration (Replacing TelemetryDeck)

**Files:**
- Create: `app/src/main/java/ai/intelli/telemetry/IntelliTelemetry.kt`
- Modify: `app/src/main/java/ai/intelli/IntelliApplication.kt`
- Modify: `app/src/main/java/ai/intelli/crash/AnrDiagnostics.kt`
- Modify: `app/src/main/java/ai/intelli/crash/CrashBreadcrumbs.kt`

**Interfaces:**
- Consumes: `TelemetryConfigPolicy.resolveConfig(...)`, `IntelliBeforeSend`, `TelemetryPreference`, `SimpleTelemetryId.getUniqueUserId`
- Produces:
  - `object IntelliTelemetry` with:
    - `fun init(application: Application, isOfficialRelease: Boolean, provenanceMatched: Boolean, releaseCertConfigured: Boolean)`
    - `fun capture(event: String, properties: Map<String, Any> = emptyMap())`
    - `fun screen(screenName: String, properties: Map<String, Any> = emptyMap())`
    - `fun captureException(throwable: Throwable, properties: Map<String, Any> = emptyMap())`
    - `fun addBreadcrumb(message: String, metadata: Map<String, Any> = emptyMap())`
    - `fun isFeatureEnabled(key: String, defaultValue: Boolean = false): Boolean`
    - `fun getFeatureFlag(key: String): Any?`
    - `fun setEnabled(context: Context, enabled: Boolean)`

- [ ] **Step 1: Implement `IntelliTelemetry` in `app/src/main/java/ai/intelli/telemetry/IntelliTelemetry.kt`**
  - Maintain `@Volatile private var initialized = false` (guards every method against calling `PostHog.*` when dormant or inside `:crash`).
  - Inside `init(...)`:
    - Always call `TelemetryPreference.init(application)`.
    - Call `TelemetryConfigPolicy.resolveConfig(...)` with `BuildConfig.DEBUG`, `provenanceMatched`, `releaseCertConfigured`, `isOfficialRelease`, `BuildConfig.POSTHOG_PROJECT_TOKEN`, `BuildConfig.POSTHOG_DEBUG_PROJECT_TOKEN`, `BuildConfig.POSTHOG_HOST`, `BuildConfig.APPLICATION_ID`, `BuildConfig.APK_SUFFIX`, `BuildConfig.APP_TARGET_SDK`, `BuildConfig.VERSION_NAME`, `BuildConfig.VERSION_CODE`; return immediately if `null`.
    - Derive anonymous UUID: `val hashedId = SimpleTelemetryId.getUniqueUserId(application); val stableUuid = UUID.nameUUIDFromBytes(hashedId.toByteArray(Charsets.UTF_8))`.
    - Build `PostHogAndroidConfig(projectToken = resolved.projectToken, host = resolved.host)`:
      - `debug = BuildConfig.DEBUG`
      - `optOut = !TelemetryPreference.isEnabled(application)`
      - `captureApplicationLifecycleEvents = true`
      - `captureDeepLinks = true`
      - `captureScreenViews = true`
      - `captureElementInteractions = true`
      - `captureRageClicks = true`
      - `captureDeadClicks = true`
      - `preloadFeatureFlags = true`
      - `sendFeatureFlagEvent = true`
      - `surveys = false`
      - `reuseAnonymousId = true`
      - `getAnonymousId = { stableUuid }`
      - `personProfiles = PersonProfiles.IDENTIFIED_ONLY`
      - `setDefaultPersonProperties = true`
      - `errorTrackingConfig.autoCapture = true`
      - `errorTrackingConfig.captureNativeCrashes = true`
      - `sessionReplay = true`
      - `sessionReplayConfig.maskAllTextInputs = true`
      - `sessionReplayConfig.maskAllImages = true`
      - `sessionReplayConfig.captureLogcat = false`
      - `sessionReplayConfig.captureTouches = true`
      - `sessionReplayConfig.throttleDelayMs = 1000L`
      - `sessionReplayConfig.screenshotCompressionQuality = 30`
      - `releaseIdentifier = resolved.releaseIdentifier`
      - `addBeforeSend(IntelliBeforeSend(application.packageName))`
    - Call `PostHogAndroid.setup(application, config)`, set `initialized = true`, and if `!TelemetryPreference.isEnabled(application)` call `PostHog.optOut()` cleanly (otherwise if `BuildConfig.DEBUG` register static super-property `is_debug = true` via `PostHog.register("is_debug", true)`).

- [ ] **Step 2: Replace TelemetryDeck in `app/src/main/java/ai/intelli/IntelliApplication.kt`**
  - Keep `CrashHandler.install(this)` first and `if (CrashHandler.isCrashProcess(this)) return` second.
  - Replace lines 134-215 (`TelemetryDeck.start(...)`, `reportInstallOrUpdate()`, `NoSessionTracking`, `SafeSignalCache`) and TelemetryDeck imports with `IntelliTelemetry.init(this, isOfficialRelease = isOfficialRelease(), provenanceMatched = originSignature() == BuildConfig.BUILD_PROVENANCE, releaseCertConfigured = RELEASE_CERT_SHA256.isNotBlank())`.

- [ ] **Step 3: Forward ANRs and breadcrumbs to `IntelliTelemetry`**
  - In `CrashBreadcrumbs.add(event: String)`: forward `IntelliTelemetry.addBreadcrumb(event)` cleanly (`runCatching`).
  - In `AnrDiagnostics.captureLatestAnr(context: Context)`: after persisting a newly discovered ANR report (`anrFile`), emit a non-fatal exception/event via `IntelliTelemetry.captureException(RuntimeException("ANR detected in ${latest.processName}"), mapOf("process" to latest.processName, "importance" to latest.importance, "reason" to (latest.description ?: "ANR")))` (scrubbed automatically by `BeforeSend`).

- [ ] **Step 4: Commit Task 3**
  - `git add app/src/main/java/ai/intelli/telemetry/IntelliTelemetry.kt app/src/main/java/ai/intelli/IntelliApplication.kt app/src/main/java/ai/intelli/crash/CrashBreadcrumbs.kt app/src/main/java/ai/intelli/crash/AnrDiagnostics.kt`
  - `git commit -m "feat(telemetry): replace TelemetryDeck with PostHog IntelliTelemetry facade"`

---

### Task 4: Screen Views, Warm Deep Links & Domain Event Instrumentation

**Files:**
- Modify: `app/src/main/java/ai/intelli/MainActivity.kt`
- Modify: `app/src/main/java/ai/intelli/ui/bubble/FloatingChatActivity.kt`
- Modify: `app/src/main/java/ai/intelli/TerminalActivity.kt`
- Modify: `app/src/main/java/ai/intelli/InterceptorActivity.kt`
- Modify: `app/src/main/java/ai/intelli/ui/miniapps/MiniAppActivity.kt`
- Modify: `app/src/main/java/ai/intelli/ui/settings/SettingsDialog.kt`
- Modify: `app/src/main/java/ai/intelli/ui/chat/ChatViewModel.kt`
- Modify: `app/src/main/java/ai/intelli/data/updater/AppUpdateManager.kt`

**Interfaces:**
- Consumes: `IntelliTelemetry.screen(...)`, `IntelliTelemetry.capture(...)`, `IntelliTelemetry.addBreadcrumb(...)`

- [ ] **Step 1: Track single-activity Compose screens & warm intents**
  - In `MainActivity.kt`:
    - Call `setIntent(intent)` inside `onNewIntent(intent)` immediately after `super.onNewIntent(intent)` so PostHog's `captureDeepLinks` processes warm links.
    - Add `LaunchedEffect(currentViewMode) { IntelliTelemetry.screen("Main/${currentViewMode.name}") }` alongside existing screen-change tracking.
  - In `FloatingChatActivity.kt`: add `LaunchedEffect(currentViewMode) { IntelliTelemetry.screen("FloatingChat/${currentViewMode.name}") }`.
  - In `SettingsDialog.kt`: add `LaunchedEffect(currentSection) { IntelliTelemetry.screen("Settings/${currentSection.name}") }` when open, and track Settings search engagement cleanly (`settings_search_used`, only boolean `has_results` / `result_count`, never raw search query text).
  - In `TerminalActivity.kt`, `InterceptorActivity.kt`, `MiniAppActivity.kt`: call `IntelliTelemetry.screen("Activity/<Name>")` once in `onResume` / `LaunchedEffect(Unit)`.

- [ ] **Step 2: Instrument privacy-safe domain events**
  - In `ChatViewModel.kt`: emit `IntelliTelemetry.capture(...)` (metadata only — **never** message text, titles, file paths, or prompts):
    - `agent_selected` (`agent_kind`)
    - `chat_message_dispatched` (`agent_kind`, `mid_turn_mode`, `has_attachments`, `attachment_count`)
    - `chat_turn_stopped` (`agent_kind`)
    - `cross_agent_handoff_triggered` (`from_agent`, `to_agent`, `manual`)
    - `acp_agent_install_result` / backend error events where already handled cleanly (`agent_kind`, `success`)
  - In `AppUpdateManager.kt`: emit `app_update_checked` (`update_available`, `remote_version_code`, `is_critical`) and `app_update_download_started` / `app_update_download_failed` (`version_code`).

- [ ] **Step 3: Commit Task 4**
  - `git add app/src/main/java/ai/intelli/MainActivity.kt app/src/main/java/ai/intelli/ui/bubble/FloatingChatActivity.kt app/src/main/java/ai/intelli/TerminalActivity.kt app/src/main/java/ai/intelli/InterceptorActivity.kt app/src/main/java/ai/intelli/ui/miniapps/MiniAppActivity.kt app/src/main/java/ai/intelli/ui/settings/SettingsDialog.kt app/src/main/java/ai/intelli/ui/chat/ChatViewModel.kt app/src/main/java/ai/intelli/data/updater/AppUpdateManager.kt`
  - `git commit -m "feat(telemetry): add Compose screen tracking, warm intent hook, and privacy-safe domain events"`

---

### Task 5: Scoped Session Replay & Autocapture Masking (Secrets, Private Space, Chat, Terminal)

**Files:**
- Create: `app/src/main/java/ai/intelli/telemetry/TelemetryModifiers.kt`
- Modify: `app/src/main/java/ai/intelli/ui/privatespace/PrivateSpaceScreen.kt`
- Modify: `app/src/main/java/ai/intelli/ui/settings/ServersSettingsScreen.kt`
- Modify: `app/src/main/java/ai/intelli/ui/claude/ClaudeProvidersPage.kt`
- Modify: `app/src/main/java/ai/intelli/ui/opencode/OpenCodeProvidersPage.kt`
- Modify: `app/src/main/java/ai/intelli/ui/settings/GitHubScreen.kt`
- Modify: `app/src/main/java/ai/intelli/ui/settings/ChatBackupsDialog.kt`
- Modify: `app/src/main/java/ai/intelli/ui/settings/chroot/ChrootSetupScreen.kt`
- Modify: `app/src/main/java/ai/intelli/ui/settings/chroot/ChrootSettingsScreens.kt`
- Modify: `app/src/main/java/ai/intelli/ui/chat/ChatScreen.kt`
- Modify: `app/src/main/java/ai/intelli/ui/components/ChatInputBar.kt`
- Modify: `app/src/main/java/ai/intelli/ui/components/LocalTerminalDialog.kt`
- Modify: `app/src/main/java/ai/intelli/ui/components/LocalServerOutputDialog.kt`

**Interfaces:**
- Produces: `fun Modifier.maskSensitiveTelemetry(): Modifier` in `ai.intelli.telemetry` applying both `postHogMask()` and `postHogAutocaptureNoCapture()`, plus `fun View.markTelemetrySensitive()` setting `tag = "ph-no-capture"` and `setTag(com.posthog.android.R.id.posthog_autocapture_no_capture, true)` on Android native views (`TerminalView`).

- [ ] **Step 1: Create `TelemetryModifiers.kt` helper**
  - Encapsulate `.postHogMask()` + `.postHogAutocaptureNoCapture()` inside `Modifier.maskSensitiveTelemetry()` and native `View.markTelemetrySensitive()` so call sites have zero duplicated PostHog modifier imports/boilerplate.

- [ ] **Step 2: Apply masking to Private Space & all credential / secret entry forms**
  - Apply `Modifier.maskSensitiveTelemetry()` on `PrivateSpaceScreen` root container (reinforcing `WindowManager.LayoutParams.FLAG_SECURE`).
  - Apply `Modifier.maskSensitiveTelemetry()` to API key, password, token, and passphrase sections in `ServersSettingsScreen`, `ClaudeProvidersPage`, `OpenCodeProvidersPage`, `GitHubScreen`, `ChatBackupsDialog`, `ChrootSetupScreen`, and `ChrootSettingsScreens`.

- [ ] **Step 3: Apply masking to Chat message content & Terminal views (keeping IDE, Notes, Files, Run, Network visible)**
  - In `ChatScreen.kt`: wrap the chat message `LazyColumn` (or message item card container covering `ActiveContextSummaryCard`, `UserMessageBubble`, `ThinkingAccordion`, `MarkdownBlockView`, and `MessageBubble`) with `Modifier.maskSensitiveTelemetry()`, leaving top app bar, cross-agent handoff button, model selector, and starter/drawer navigation chrome interactive & unmasked. Covers both `MainActivity` and `FloatingChatActivity`.
  - In `ChatInputBar.kt`: apply `Modifier.maskSensitiveTelemetry()` on the text editor & attachment strip inside the composer (keeping trailing Stop / Send / Voice buttons outside the masked box if desired, or masking the editor container cleanly while leaving button click ergonomics intact).
  - In `LocalTerminalDialog.kt` (`LocalTerminalDialog` & `LocalTerminalContent`) and `LocalServerOutputDialog.kt`: apply `Modifier.maskSensitiveTelemetry()` on the `AndroidView` modifier and call `markTelemetrySensitive()` inside the `TerminalView` factory block. Covers `MainActivity`, `FloatingChatActivity`, and `TerminalActivity`.

- [ ] **Step 4: Commit Task 5**
  - `git add app/src/main/java/ai/intelli/telemetry/TelemetryModifiers.kt ...` (all 13 files by exact path)
  - `git commit -m "feat(telemetry): mask Private Space, credentials, chat content, and terminal views in Session Replay"`

---

### Task 6: i18n Strings, Settings Opt-Out Toggle, Privacy Docs, CI Release Symbolication & Verification

**Files:**
- Modify: `app/src/main/assets/i18n/en.json`
- Modify: `app/src/main/java/ai/intelli/ui/settings/SettingsDialog.kt`
- Modify: `app/src/main/java/ai/intelli/ui/settings/SettingsSearch.kt`
- Modify: `README.md`
- Modify: `docs/privacy.html`
- Modify: `.github/workflows/release.yml`

**Interfaces:**
- Consumes: `TelemetryPreference.enabled`, `IntelliTelemetry.setEnabled(context, enabled)`

- [ ] **Step 1: Register localized UI strings via `scripts/i18n/add_text.py`**
  - Register concise user-facing strings under `settings.dialog.*` for the Telemetry / Crash Reporting toggle in Settings → About (title, subtitle explaining anonymous usage + scrubbed crash diagnostics + masking, and "analytics" label) and update `app.antiGemApplication.unofficialBuildAnalyticsDisabled` cleanly to mention `POSTHOG_PROJECT_TOKEN` & `RELEASE_CERT_SHA256` instead of TelemetryDeck.
  - Validate JSON with `python3 -m json.tool app/src/main/assets/i18n/en.json > /dev/null`.

- [ ] **Step 2: Wire Telemetry Opt-Out Toggle into `SettingsDialog.kt` (`ABOUT`) and `SettingsSearch.kt`**
  - Add a clean `Switch` card row in `SettingsSection.ABOUT` (below Info / Updates or alongside Diagnostics) observing `TelemetryPreference.enabled.collectAsState()` and toggling `IntelliTelemetry.setEnabled(context, checked)`.
  - Add `"telemetry"`, `"analytics"`, `"posthog"`, `"privacy"`, `"crash"` keywords under `"ABOUT"` in `SettingsSearch.kt`.

- [ ] **Step 3: Update `README.md` & `docs/privacy.html` in lockstep**
  - Update `README.md` (`## Analytics`) and `docs/privacy.html` (Summary, Effective Date, Section 3, and Section 6) to describe:
    - PostHog US Cloud usage (`us.i.posthog.com`) on official release builds (`isOfficialRelease()` + `RELEASE_CERT_SHA256`), debug builds isolated (`DEBUG` off unless a separate debug token is set).
    - Anonymous SHA-256-hashed device UUID (never raw Android ID or account email).
    - Lifecycle, screen views, UI interaction events, feature flags, scrubbed crash/error tracking (`CrashReportScrubber` + query-string stripping), and mobile session replay with masking on Private Space (`FLAG_SECURE`), credentials, chat messages, and terminal output (`captureLogcat = false`).
    - In-app opt-out control under Settings → About.

- [ ] **Step 4: Add token env & conditional R8 symbolication upload to `.github/workflows/release.yml`**
  - Pass `POSTHOG_PROJECT_TOKEN: ${{ secrets.POSTHOG_PROJECT_TOKEN }}` in env of `Build Release APKs`, `Build chroot Release APK`, and `Build x86_64 Release APK` steps.
  - After each variant's APK build + mapping save, add an optional `if: env.POSTHOG_CLI_API_KEY != '' && env.POSTHOG_PROJECT_ID != ''` step installing/running `posthog-cli exp proguard upload` with that variant's `app/build/outputs/mapping/release/mapping.txt` and matching `--map-id` (`ai.intelli<suffix>@<versionName>+<versionCode>`).
  - Add `ai.intelli.telemetry.*` to `Run Core Kotlin Unit Tests` `--tests` filter in `release.yml` too.

- [ ] **Step 5: Commit Task 6, Push & Run Full CI Verification**
  - `git add app/src/main/assets/i18n/en.json app/src/main/java/ai/intelli/ui/settings/SettingsDialog.kt app/src/main/java/ai/intelli/ui/settings/SettingsSearch.kt README.md docs/privacy.html .github/workflows/release.yml`
  - `git commit -m "feat(telemetry,docs): add Settings telemetry opt-out toggle, update privacy docs, and wire CI release symbolication"`
  - Push `main` (`git push origin main`) and run `gh workflow run ci.yml --repo spidertox/Intelli --ref main`.
  - Verify CI run completes with `conclusion == "success"` across `Run Go Unit Tests`, `Run Browser Extension Workflow Tests`, `Run All Kotlin Unit Tests` (confirming `IntelliTelemetryConfigPolicyTest` and `IntelliTelemetrySanitizerTest` execute & pass), and `Build Standard Debug APK`, plus inspect compiler logs for zero errors or unexpected warnings.
