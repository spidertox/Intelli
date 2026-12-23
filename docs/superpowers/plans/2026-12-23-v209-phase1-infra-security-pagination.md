# Upstream v2.0.9 Sync (Phase 1: Infrastructure, Go Security, Crash Safety & Memory Pagination) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver Phase 1 of the upstream `v2.0.9` sync on branch `sync/v2.0.9`: 16 KB-aligned Termux terminal NDK build, `netcap 1.1.1`, Go `1.26.12` bridge & security hardening, Android crash/FGS/HTTP safety guards, Chroot DNS auto-refresh, and windowed long-chat memory pagination with shortened tool previews, passing `.github/workflows/ci.yml` with zero upstream branding words.

**Architecture:** Port bottom-up across 6 dependency-ordered tasks onto a dedicated `sync/v2.0.9` branch (leaving `main` clean until all 4 phases finish). Upstream sources live read-only in `$TMPDIR/antigem-upstream` (`v2.0.6..v2.0.9`); every ported file is translated cleanly into Intelli's packages/paths/brand before commit while preserving Intelli's PostHog (`IntelliTelemetry`), `AgentKind.ACP`, Cross-Agent Handoff, Browser Shields/Downloads, Composer Stop/Draft/StarterChips, paused rootfs URL, and 3D Glass Brand Kit (`ic_stat_intelli`).

**Tech Stack:** Gradle 9 / AGP 9.5.1, Kotlin 2.3.20 (Compose BOM `2026.11.01`, NDK `27.1.12297006`), Go `1.26.12`, Termux `termux-app` submodule (`v0.118.1`), Wire gRPC/WebSocket, GitHub Actions CI (`ubuntu-latest`).

**Spec:** [2026-12-23-antigem-v209-sync-design.md](file:///data/user/0/ai.intelli/files/home/projects/Intelli/docs/superpowers/specs/2026-12-23-antigem-v209-sync-design.md)

## Global Constraints

- **Zero upstream-brand wording:** Never write `antigem`, `AntiGem`, or `antidev` in any UI copy, `en.json` string, notification, log, JSON key, URL/query parameter, branch name, commit message, or code comments. Translate:
  - `ai.antigem` -> `ai.intelli`; `ai.antidev` -> `ai.intldev` (10 chars); `AntiGemApplication` -> `IntelliApplication`; `AntiGemFileProvider` -> `IntelliFileProvider`; `AntiGemService` -> `IntelliService`; `BuildConfig.BUILD_PROVENANCE = "KRISHNA"`.
  - `.antigem_bridge` -> `.intelli_bridge`; `.antigem/` -> `.intelli/`; `.antigem-state` -> `.intelli-state`.
  - `antigem-memory` -> `intelli-memory` (`pkg/memory/blocks.go` `BlockLang = "intelli-memory"`, `MemorySync`, tests).
  - `"antigem_full_size"` -> `"intelli_full_size"` (`pkg/preview/preview.go` `FullSizeKey`, `history_preview*`, `turns_preview*`, `messages_preview*`, `ClaudeTranscript`, `CodexTranscript`, `OpenCodeTranscript`).
  - `"antigem_preview"` -> `"intelli_preview"` (`pkg/opencode/manager.go`, `OpenCodeChatBackend.kt`).
  - `R.drawable.ic_notif_antigem` -> `R.drawable.ic_stat_intelli`.
  - GitHub infrastructure (`AppUpdateManager`, `CrashActivity.ISSUES_URL`, `netcapUrl`, `scripts/netcap_release/netcap_release.sh`, `ChrootInstaller`, `LocalEnvironmentManager` except paused rootfs URL which stays untouched) -> `spidertox/Intelli` (`module intelli/netcap`).
- **Preserve Intelli-exclusive Phase 1+ modules:** Keep `ai.intelli.telemetry.*` (PostHog SDK, `SimpleTelemetryId`, Session Replay masking, `release.yml` R8 upload), `AgentKind.ACP`, Cross-Agent Handoff, `QueuedMessagesCard`, `SettingsSearch.kt` (until Phase 2 deep search replaces it cleanly), `BrowserDownloads.kt` / `BrowserPrivacy.kt`, and `app/src/main/java/com/termux/view/TerminalView.java` local behavior.
- **No Phase 2/3/4 forward-imports in Phase 1:** Omit `BackgroundRecovery` (imports Phase 4 `PetFloating`), omit `@searchableSetting` (Phase 2), omit `ProvideAppLanguageDirection` (Phase 3), omit `AgentKind.DSH` enum usages (Phase 2), and omit `MessageQueueManager` / `QueueDelivery` / `AppQueueCard` (Phase 3).
- **Local vs CI Verification:** Termux on Android has `python3`, `git`, `node`, `gh`, and lacks `go` / Android SDK (`local.properties`). Local steps run unit-level static/script checks & brand-leak scans; full `go test ./...`, `workflows.test.mjs`, `:app:testDebugUnitTest`, and `:app:assembleDebug` run on GitHub Actions via `.github/workflows/ci.yml`.

## Review Focus

- **Non-ASCII / translated HTTP reason phrases (`HttpReason`):** Calling `WebResourceResponse` with Chinese/Romanian/Russian/Greek reason phrases must normalize back to standard ASCII phrases via `HttpReason.safe(...)` without throwing `IllegalArgumentException`. (Pinned by `HttpReasonTest` in Task 4.)
- **FGS crash scrubbing with Intelli package IDs (`ForegroundServiceCrash`, `CrashReportScrubber`):** `ai.intelli` / `ai.intldev` service crash lines must extract `<ServiceName>\nForegroundServiceDidNotStartInTimeException` and scrub secrets WITHOUT masking `ForegroundServiceDidNotStartInTimeException` into `<hidden>`. (Pinned by `ForegroundServiceCrashTest` in Task 4.)
- **Git & archive traversal/zip-bomb defenses (`pkg/git`, `pkg/handlers`):** Malicious `diff` flags (`--output=...`), path traversal (`../`), >10,000 ZIP entries, or oversized restore archives must be rejected cleanly with HTTP `413`/`400` and zero partial extraction outside staging. (Pinned by `pkg/git/service_test.go` & `pkg/handlers/restore_limits_test.go` in Task 2.)
- **`intelli-memory` fence & `AgentKind.ACP` handling in pagination (`MemorySync`):** `MemorySync.syncWindow` with disabled history must sync ONLY replies containing ` ```intelli-memory` blocks (ignoring `<thinking>`), and iterate all `AgentKind.entries` including `ACP` cleanly without skipping `ACP` memory sync. (Pinned by `MemorySyncTest` in Task 6.)
- **Debug `ai.intldev` relocation & `netcap`/`termux-terminal-emulator` CI wiring:** Building debug APK in `ci.yml` must resolve NDK `27.1.12297006`, compile `libtermux.so` with 16 KB ELF flags, bundle `netcap 1.1.1`, and pass with zero `antigem`/`antidev` identifier leaks. (Pinned by CI build & Task 7 audit.)

---

### Task 1: Branch Setup, 16 KB Termux Emulator Submodule, `netcap 1.1.1`, ProGuard & CI Workflows

**Files:**
- Modify: `.gitmodules`
- Modify: `.gitignore`
- Create: `termux-terminal-emulator-build/build.gradle.kts`, `termux-terminal-emulator-build/README.md`, `termux-terminal-emulator-build/LICENSE-APACHE-2.0.txt`, `termux-terminal-emulator-build/src/main/AndroidManifest.xml`
- Git submodule add/pin: `termux-terminal-emulator` (`https://github.com/termux/termux-app.git` @ `43317b78c920a48254f8846f5e14b5f873faa271`)
- Modify: `gradle/libs.versions.toml`, `build.gradle.kts`, `settings.gradle.kts`, `app/build.gradle.kts`, `app/proguard-rules.pro`
- Modify: `netcap/go.mod`, `netcap/go.sum`, `netcap/release.json`
- Modify: `.github/workflows/ci.yml`, `.github/workflows/release.yml`

**Interfaces:**
- Consumes: existing `app/build.gradle.kts` (`ai.intelli`, `ai.intldev`, PostHog tokens, `netcapUrl` on `spidertox/Intelli`, `generateStrings`, `generateChangelog`).
- Produces: Gradle project `:termux-terminal-emulator` (`compileSdk = 37`, `ndkVersion = "27.1.12297006"`, `16 KB` `APP_LDFLAGS`), `netcap` `1.1.1` / Go `1.26.12` (`module intelli/netcap`), `work-runtime-ktx:2.10.5`, and updated `.github/workflows/ci.yml` & `release.yml` checking out both `termux-am` and `termux-terminal-emulator`.

- [ ] **Step 1: Create branch `sync/v2.0.9` from clean `main`**

```bash
git checkout -b sync/v2.0.9
```
Expected: switched to new branch `sync/v2.0.9`.

- [ ] **Step 2: Add `termux-terminal-emulator` submodule & build wrapper**

Pin `termux-terminal-emulator` in `.gitmodules` (at commit `43317b78c920a48254f8846f5e14b5f873faa271` via `git submodule add` / `--depth 1` + `git update-index --cacheinfo 160000,43317b78c920a48254f8846f5e14b5f873faa271,termux-terminal-emulator` if shallow locally, and check out clean), copy `termux-terminal-emulator-build/*` from `$TMPDIR/antigem-upstream` `v2.0.9` replacing any upstream branding text in `README.md` with `"Intelli"` and adding `termux-terminal-emulator-build/build/` to `.gitignore`.

- [ ] **Step 3: Update Gradle build & `netcap` module**

- In `gradle/libs.versions.toml`: add `androidNdk = "27.1.12297006"` and `android-library = { id = "com.android.library", version.ref = "androidGradlePlugin" }`.
- In `build.gradle.kts`: add `alias(libs.plugins.android.library) apply false`.
- In `settings.gradle.kts`: include `:termux-terminal-emulator` pointing to `termux-terminal-emulator-build` (comments using `Intelli`, zero upstream brand words).
- In `app/build.gradle.kts`:
  - Add `ndkVersion = libs.versions.androidNdk.get()` inside `android { ... }`.
  - Bump `androidx.work:work-runtime-ktx` from `2.10.0` to `2.10.5`.
  - Replace `implementation("com.github.termux.termux-app:terminal-emulator:v0.118.1")` with `implementation(project(":termux-terminal-emulator"))`.
  - In `bundleBrowserExtensions`: add `"google-flow/**"` to `exclude(...)` (keeping `.intelli-state/**`).
  - Preserve ALL Intelli identity, `POSTHOG_*` `BuildConfig` fields, `posthog-android`, `ai.intldev`, `BUILD_PROVENANCE = "KRISHNA"`, and `spidertox/Intelli` `netcapUrl`.
- In `app/proguard-rules.pro`: add keep rule for `androidx.viewpager.widget.ViewPager$SavedState` `CREATOR` (keep PostHog & Intelli rules intact; defer `VScreen*` rules to Phase 4).
- In `netcap/go.mod`, `netcap/go.sum`, `netcap/release.json`: bump `go 1.26.12`, update `golang.org/x/net v0.65.0`, `golang.org/x/sys v0.51.0`, `golang.org/x/text v0.45.0` from upstream `v2.0.9` **while keeping `module intelli/netcap` on line 1**, and set `netcap/release.json` `{"version": "1.1.1"}`.

- [ ] **Step 4: Update `.github/workflows/ci.yml` & `.github/workflows/release.yml`**

- In BOTH workflows: update submodule fetch step to `git submodule update --init --depth 1 termux-am termux-terminal-emulator`.
- In `.github/workflows/release.yml`: keep PostHog R8 symbol upload, `spidertox/Intelli` naming, and add upstream's env-var secret quoting (`RELEASE_KEYSTORE_BASE64`, `RELEASE_TAG`) for `Restore Keystore` and `Save * R8 mapping` steps cleanly.

- [ ] **Step 5: Verify static consistency & commit**

Verify `netcap/go.mod` starts with `module intelli/netcap` and `go 1.26.12`, `netcap/release.json` parses as valid JSON `1.1.1`, `app/build.gradle.kts` still contains `posthog` & `ai.intldev` & zero upstream brand words, then:
```bash
git add .gitmodules .gitignore termux-terminal-emulator termux-terminal-emulator-build gradle/libs.versions.toml build.gradle.kts settings.gradle.kts app/build.gradle.kts app/proguard-rules.pro netcap/go.mod netcap/go.sum netcap/release.json .github/workflows/ci.yml .github/workflows/release.yml
git commit -m "build(v2.0.9): add 16KB termux-terminal-emulator, netcap 1.1.1, and Gradle/CI updates"
```

---

### Task 2: Go Bridge Toolchain (`1.26.12`), Process Groups, Git & Archive Security Hardening (`agy_ide_bridge`)

**Files:**
- Modify: `agy_ide_bridge/go.mod`, `agy_ide_bridge/go.sum`
- Create: `agy_ide_bridge/pkg/procgroup/doc.go`, `procgroup_unix.go`, `procgroup_windows.go`
- Create: `agy_ide_bridge/pkg/security/mmap_other.go`, `mmap_unix.go`
- Modify: `agy_ide_bridge/pkg/security/security.go`
- Modify: `agy_ide_bridge/pkg/git/service.go`
- Test (Create): `agy_ide_bridge/pkg/git/service_test.go`
- Modify: `agy_ide_bridge/pkg/handlers/handlers.go`, `agy_ide_bridge/pkg/handlers/remote_handlers.go`
- Test (Create): `agy_ide_bridge/pkg/handlers/restore_limits_test.go`
- Create: `agy_ide_bridge/pkg/hub/terminate_unix.go`, `terminate_windows.go`, `telemetry_proxy.go`
- Test (Create): `agy_ide_bridge/pkg/hub/telemetry_proxy_test.go`
- Modify: `agy_ide_bridge/pkg/hub/manager.go`, `agy_ide_bridge/pkg/localllm/download.go`

**Interfaces:**
- Consumes: Go `1.26.12` stdlib, existing `agy_ide_bridge/pkg/acp` & `pkg/config` & `pkg/models`.
- Produces: `procgroup.Setup(*exec.Cmd)` & `procgroup.HideConsole(*exec.Cmd)`, hardened `pkg/git` flag/path sanitization, `handlers` archive/restore size caps (`maxRestoreArchiveBytes`, `maxRestoreEntryBytes`, `maxRestoreTotalBytes`, `maxRestoreEntries`) & staged extraction, `hub` graceful termination + `telemetry_proxy`.

- [ ] **Step 1: Verify Go test cases from upstream (`Review Focus` pinned tests)**

Port `pkg/git/service_test.go`, `pkg/handlers/restore_limits_test.go`, and `pkg/hub/telemetry_proxy_test.go` cleanly from upstream `v2.0.9`. Ensure zero upstream brand strings in test fixtures/comments (substitute `.intelli` / `Intelli` where needed). Note: tests target `TestDiffFlagInjection` / path traversal in `service_test.go`, restore entry/total byte limit rejection (`413`) & atomic staging rollback in `restore_limits_test.go`, and `telemetry_proxy_test.go`.

- [ ] **Step 2: Update `agy_ide_bridge/go.mod`, `go.sum`, `pkg/procgroup`, `pkg/security`, `pkg/git`, `pkg/localllm`**

- Merge `go 1.26.12` and bumped dependency versions from upstream `v2.0.9` into `agy_ide_bridge/go.mod` & `go.sum` while retaining all dependencies required by `pkg/acp` (and `pkg/checkpoint` from Intelli `952723d`).
- Port `pkg/procgroup/*`, `pkg/security/*`, `pkg/git/service.go`, and `pkg/localllm/download.go` diffs from upstream `v2.0.9`.

- [ ] **Step 3: Port `pkg/handlers` archive/restore hardening & `pkg/hub` process termination / telemetry proxy**

- Apply upstream `v2.0.6..v2.0.9` diffs for restore caps (`maxRestoreArchiveBytes = 2 << 30`, etc.), staged ZIP extraction, `procgroup.HideConsole(cmd)` in `handlers.go` & `remote_handlers.go` (do NOT add Phase 2 `rgJSONSearch` route/handler until `rg` lands in Phase 2, keeping Phase 1 green cleanly).
- Port `pkg/hub/terminate_*.go`, `pkg/hub/telemetry_proxy.go`, and `pkg/hub/manager.go` diffs cleanly (rewriting any `.antigem*` paths to `.intelli*`).

- [ ] **Step 4: Run Go static checks locally & commit**

Verify Go package declarations/imports across `agy_ide_bridge` and zero `"antigem"` strings in changed Go files:
```bash
grep -rni "antigem" agy_ide_bridge/pkg/security agy_ide_bridge/pkg/procgroup agy_ide_bridge/pkg/git agy_ide_bridge/pkg/handlers/restore_limits_test.go agy_ide_bridge/pkg/hub agy_ide_bridge/pkg/localllm || true
git add agy_ide_bridge/go.mod agy_ide_bridge/go.sum agy_ide_bridge/pkg/procgroup agy_ide_bridge/pkg/security agy_ide_bridge/pkg/git agy_ide_bridge/pkg/handlers/handlers.go agy_ide_bridge/pkg/handlers/remote_handlers.go agy_ide_bridge/pkg/handlers/restore_limits_test.go agy_ide_bridge/pkg/hub agy_ide_bridge/pkg/localllm
git commit -m "security(bridge): upgrade Go 1.26.12, procgroup, git/restore hardening, and hub proxy"
```

---

### Task 3: Go Bridge Memory Engine & Paginated Agent Transcript APIs (`agy_ide_bridge`)

**Files:**
- Create: `agy_ide_bridge/pkg/preview/preview.go`
- Create: `agy_ide_bridge/pkg/handlers/agy_memory.go`
- Modify: `agy_ide_bridge/pkg/handlers/agy_step.go`, `agy_ide_bridge/pkg/handlers/agy_step_test.go`
- Modify: `agy_ide_bridge/pkg/memory/blocks.go`, `history.go`, `http.go`, `store.go`, `memory_test.go`
- Create: `agy_ide_bridge/pkg/memory/history_state.go`, `history_stream.go`, `history_reliability_test.go`
- Create: `agy_ide_bridge/pkg/claude/history_preview.go`, `history_preview_test.go`, `history_tail_test.go`, `subagents_by_session.go`
- Modify: `agy_ide_bridge/pkg/claude/handlers.go`, `transcripts.go`, `history_media_test.go`
- Create: `agy_ide_bridge/pkg/codex/turns_preview.go`, `turns_preview_test.go`
- Modify: `agy_ide_bridge/pkg/codex/handlers.go`, `manager.go`
- Create: `agy_ide_bridge/pkg/opencode/messages_preview.go`, `messages_preview_test.go`
- Modify: `agy_ide_bridge/pkg/opencode/manager.go`

**Interfaces:**
- Consumes: `pkg/preview.FullSizeKey` (`"intelli_full_size"`), `pkg/memory.BlockLang` (`"intelli-memory"`).
- Produces:
  - `GET /api/claude/sessions/{id}/history?tail_bytes=...&before_off=...&preview=1` & `GET /api/claude/sessions/{id}/tool-result?tool_use_id=...`
  - `thread/turns/list?preview=1` in `pkg/codex`
  - `GET /session/{id}/message?intelli_preview=1` in `pkg/opencode`
  - `agyMemorySteps(*bufio.Reader)` projection in `pkg/handlers/agy_step.go` & `agy_memory.go`
  - Incremental `pkg/memory` history state & streaming sync.

- [ ] **Step 1: Add unit tests for preview cutting, tail pagination, `agyMemorySteps`, and `pkg/memory` reliability**

Port `agy_step_test.go` additions, `history_reliability_test.go` / `memory_test.go` additions, `claude/history_preview_test.go` & `history_tail_test.go`, `codex/turns_preview_test.go`, and `opencode/messages_preview_test.go`. Replace `"antigem_full_size"` -> `"intelli_full_size"` and `"antigem-memory"` -> `"intelli-memory"` consistently across tests.

- [ ] **Step 2: Implement `pkg/preview`, `pkg/handlers/agy_memory.go`, and `pkg/memory/*`**

- In `pkg/preview/preview.go`: define `const FullSizeKey = "intelli_full_size"`.
- In `pkg/memory/*`: apply upstream `v2.0.9` incremental state/stream updates **while preserving `const BlockLang = "intelli-memory"`** and Intelli's `~/.intelli` paths!
- Port `pkg/handlers/agy_memory.go` and update `pkg/handlers/agy_step.go`.

- [ ] **Step 3: Implement paginated tail & tool-preview handlers in `pkg/claude`, `pkg/codex`, `pkg/opencode`**

- In `pkg/claude`: add `history_preview.go`, `subagents_by_session.go`, and update `transcripts.go` (`historyPlan.tail`, `firstOff`, `pageBytes`, `prevTurnBytes`) & `handlers.go` (`tail_bytes`, `before_off`, `preview=1`, `tool-result`). Preserve existing non-pagination functionality cleanly (defer `mcp_device_id` & `uninstall` to Phase 2).
- In `pkg/codex`: add `turns_preview.go`, update `handlers.go` (`preview=1`) and `manager.go` tail/reliability improvements cleanly (defer `providers.go` & `base_instructions.md` to Phase 2).
- In `pkg/opencode`: add `messages_preview.go` and update `manager.go` to intercept `r.URL.Query().Get("intelli_preview") == "1"` cleanly.

- [ ] **Step 4: Run Go test sanity check & commit**

Ensure zero `"antigem"` strings remain in Go files added/modified, verify brace/package hygiene, and commit:
```bash
grep -rni "antigem" agy_ide_bridge/pkg/preview agy_ide_bridge/pkg/memory agy_ide_bridge/pkg/handlers/agy_memory.go agy_ide_bridge/pkg/claude agy_ide_bridge/pkg/codex agy_ide_bridge/pkg/opencode || true
git add agy_ide_bridge/pkg/preview agy_ide_bridge/pkg/handlers/agy_memory.go agy_ide_bridge/pkg/handlers/agy_step.go agy_ide_bridge/pkg/handlers/agy_step_test.go agy_ide_bridge/pkg/memory agy_ide_bridge/pkg/claude agy_ide_bridge/pkg/codex agy_ide_bridge/pkg/opencode
git commit -m "feat(bridge): add paginated history tailing, tool output previews, and incremental memory sync"
```

---

### Task 4: Android Crash Safety, `SafeActivity`, `HttpReason` & `IntelliService` FGS Hardening

**Files:**
- Create: `app/src/main/java/ai/intelli/SafeActivity.kt` (`SafeComponentActivity`, `SafeActivity`)
- Create: `app/src/main/java/ai/intelli/crash/ForegroundServiceCrash.kt`
- Test (Create): `app/src/test/java/ai/intelli/crash/ForegroundServiceCrashTest.kt`
- Create: `app/src/main/java/ai/intelli/data/http/HttpReason.kt`
- Test (Create): `app/src/test/java/ai/intelli/data/http/HttpReasonTest.kt`
- Modify: `app/src/main/java/ai/intelli/crash/CrashActivity.kt`, `app/src/main/java/ai/intelli/crash/CrashReportScrubber.kt`
- Modify: `app/src/main/java/ai/intelli/IntelliApplication.kt`
- Modify: `app/src/main/java/ai/intelli/data/service/IntelliService.kt`, `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/java/ai/intelli/data/miniapps/MiniAppNet.kt`, `app/src/main/java/ai/intelli/ui/cloud/CloudPreview.kt`, `app/src/main/java/ai/intelli/ui/components/InteractiveUiSite.kt`
- Modify: Launcher activities (`data/homescreen/HomeLaunchActivity.kt`, `data/jarvis/JarvisTalkActivity.kt`, `data/receiver/TermuxOpenActivity.kt`, `data/voice/VoiceCallLaunchActivity.kt`, `ui/miniapps/MiniAppLaunchActivity.kt`)

**Interfaces:**
- Consumes: `IntelliApplication` PostHog setup (`IntelliTelemetry`, `TelemetryPreference`).
- Produces: `SafeComponentActivity` / `SafeActivity`, `ForegroundServiceCrash.summary(errorLine): String?`, `HttpReason.of(code): String` & `HttpReason.safe(reason, code): String`.

- [ ] **Step 1: Add failing JVM tests first (`ForegroundServiceCrashTest`, `HttpReasonTest`)**

Port `ForegroundServiceCrashTest.kt` and `HttpReasonTest.kt` into `app/src/test/java/ai/intelli/...` using **`ai.intelli`** and **`ai.intldev`** in `ForegroundServiceCrashTest` (pinning both **Review Focus #1** and **Review Focus #2** — zero `antigem`/`antidev` test fixtures!).

- [ ] **Step 2: Create `SafeActivity.kt`, `ForegroundServiceCrash.kt`, and `HttpReason.kt`**

Port clean implementations under `package ai.intelli...`, updating `SafeComponentActivity` & `SafeActivity` usage across `CrashActivity` and launcher/open activities (`HomeLaunchActivity`, `JarvisTalkActivity`, `TermuxOpenActivity`, `VoiceCallLaunchActivity`, `MiniAppLaunchActivity`). In `CrashActivity.kt`: compute `val summary = ForegroundServiceCrash.summary(errorLine) ?: errorLine`, keep `ISSUES_URL = "https://github.com/spidertox/Intelli/issues/new"`, and defer `ProvideAppLanguageDirection` to Phase 3.

- [ ] **Step 3: Update `CrashReportScrubber.kt`, `MiniAppNet.kt`, `CloudPreview.kt`, `InteractiveUiSite.kt`, `IntelliApplication.kt`, `IntelliService.kt`, `AndroidManifest.xml`**

- Update `CrashReportScrubber.scrub` to take `packageName: String` overload (`internal`) and preserve `ForegroundServiceCrash.EXCEPTION` when scrubbing long secrets.
- Route `WebResourceResponse` status reason phrases in `MiniAppNet`, `CloudPreview`, and `InteractiveUiSite` through `HttpReason.of(...)` / `HttpReason.safe(...)`.
- In `IntelliApplication.kt`: apply upstream's `WorkManager` / `WebView` / startup robustness fixes **while strictly keeping PostHog `IntelliTelemetry` initialization and `TelemetryPreference`**.
- In `IntelliService.kt` & `AndroidManifest.xml`: add upstream's FGS startup guards & `android.permission.MODIFY_AUDIO_SETTINGS`, using `R.drawable.ic_stat_intelli` on every notification and omitting Phase 4's `PetFloating` hook until Phase 4.

- [ ] **Step 4: Commit cleanly**

```bash
grep -rni "antigem\|antidev" app/src/main/java/ai/intelli/SafeActivity.kt app/src/main/java/ai/intelli/crash app/src/main/java/ai/intelli/data/http app/src/test/java/ai/intelli/crash app/src/test/java/ai/intelli/data/http || true
git add app/src/main/java/ai/intelli/SafeActivity.kt app/src/main/java/ai/intelli/crash app/src/main/java/ai/intelli/data/http app/src/main/java/ai/intelli/IntelliApplication.kt app/src/main/java/ai/intelli/data/service/IntelliService.kt app/src/main/AndroidManifest.xml app/src/main/java/ai/intelli/data/miniapps/MiniAppNet.kt app/src/main/java/ai/intelli/ui/cloud/CloudPreview.kt app/src/main/java/ai/intelli/ui/components/InteractiveUiSite.kt app/src/main/java/ai/intelli/data/homescreen/HomeLaunchActivity.kt app/src/main/java/ai/intelli/data/jarvis/JarvisTalkActivity.kt app/src/main/java/ai/intelli/data/receiver/TermuxOpenActivity.kt app/src/main/java/ai/intelli/data/voice/VoiceCallLaunchActivity.kt app/src/main/java/ai/intelli/ui/miniapps/MiniAppLaunchActivity.kt app/src/test/java/ai/intelli/crash app/src/test/java/ai/intelli/data/http
git commit -m "fix(android): add SafeActivity, HttpReason ASCII guard, and FGS crash safety"
```

---

### Task 5: Local Environment, Chroot DNS Auto-Refresh & Backup Stability

**Files:**
- Modify: `app/src/main/java/ai/intelli/data/local/LocalEnvironmentManager.kt`
- Modify: `app/src/main/java/ai/intelli/data/local/LocalServerManager.kt`
- Modify: `app/src/main/java/ai/intelli/data/local/LocalTerminalManager.kt`
- Modify: `app/src/main/java/ai/intelli/data/local/ChatBackups.kt`
- Modify: `app/src/main/java/ai/intelli/data/local/chroot/ChrootManager.kt`
- Modify: `app/src/main/java/ai/intelli/data/local/chroot/ChrootSetup.kt`
- Modify: `app/src/main/assets/i18n/en.json` (register any missing Phase 1 `L.*` keys in `strings`)

**Interfaces:**
- Consumes: `AuthPreferences`, `R.drawable.ic_stat_intelli`.
- Produces: `ChrootManager.watchDns(Context)` & `ChrootManager.refreshDns(Context)`, `ChrootSetup.rootTerminalArgs(...)`, guarded `LocalEnvironmentManager.ensureClaudeWrapper` using `"# Claude Code launcher written by Intelli"`, and Phase 1 `en.json` keys.

- [ ] **Step 1: Merge `LocalEnvironmentManager.kt`, `LocalServerManager.kt`, `LocalTerminalManager.kt`, and `ChatBackups.kt`**

- In `LocalEnvironmentManager.kt`: **KEEP** Intelli's paused `HARDCODED_ROOTFS_URL` & `GITHUB_ROOTFS_PAGE` untouched (do NOT switch to upstream org URL), **KEEP** `R.drawable.ic_stat_intelli`, and port `CLAUDE_WRAPPER_MARKER = "# Claude Code launcher written by Intelli"` + symlink/binary deletion guards (`hasNative`, `hasNpm`) + upstream non-branding reliability fixes.
- Merge upstream diffs in `LocalServerManager.kt`, `LocalTerminalManager.kt`, and `ChatBackups.kt` (skip `L.common.deepseekHarness` reference in `ChatBackups.kt` until `DSH` lands in Phase 2).

- [ ] **Step 2: Merge `ChrootManager.kt` & `ChrootSetup.kt`**

Port `ChrootManager.watchDns` / `scheduleDnsRefresh` / `refreshDns` (`ConnectivityManager.NetworkCallback` DNS rewrite across Wi-Fi/Cellular/VPN, keeping max 3 nameservers `androidDns.take(2) + public`) and `ChrootSetup.rootTerminalArgs` (`xterm-256color`). Keep `ChrootInstaller.PREBUILT_REPO = "spidertox/Intelli"` untouched.

- [ ] **Step 3: Add Phase 1 `en.json` string keys**

Validate JSON syntax after adding `"chat.feedWindow.loadingEarlierMessages"`, `"chat.feedWindow.tooMuchLoaded"`, and any missing `"chat.trajectoryEngine.*"` / `"service.*"` / `"crash.*"` strings referenced in Phase 1 (verify NO `antigem` wording in values; use `"Intelli"` if any app name appears):
```bash
python3 -c 'import json; json.load(open("app/src/main/assets/i18n/en.json"))'
```

- [ ] **Step 4: Commit cleanly**

```bash
git add app/src/main/java/ai/intelli/data/local app/src/main/assets/i18n/en.json
git commit -m "fix(local,chroot): add chroot DNS network watch, claude wrapper cleanup, and Phase 1 i18n keys"
```

---

### Task 6: Windowed Long-Chat Memory Pagination, Shortened Tool Cards & Thumbnail Preloader

**Files:**
- Create: `app/src/main/java/ai/intelli/data/memory/MemoryPage.kt`, `PagedTurns.kt`
- Modify: `app/src/main/java/ai/intelli/data/memory/MemoryBridgeClient.kt`, `MemorySync.kt`
- Test (Create): `app/src/test/java/ai/intelli/data/memory/MemorySyncTest.kt`
- Modify: `app/src/main/java/ai/intelli/domain/chat/NumberedLines.kt`, `TrajectoryEngine.kt`
- Test (Create): `app/src/test/java/ai/intelli/domain/chat/NumberedLinesTest.kt`, `TrajectoryIdleTest.kt`
- Modify: `app/src/main/java/ai/intelli/data/remote/AgyHubClient.kt`, `data/remote/services/AgyConversationService.kt`, `data/remote/core/hubws/WebSocketGrpcClient.kt`
- Create: `app/src/main/java/ai/intelli/ui/chat/FeedWindow.kt`, `ChatPerf.kt`, `ChatTails.kt`, `app/src/main/java/ai/intelli/ui/components/ChatImageSource.kt`
- Modify: `app/src/main/java/ai/intelli/ui/chat/ChatFeedCache.kt`, `ui/components/AgentToolCallCard.kt`, `ui/components/FullScreenImageDialog.kt`, `ui/components/MessageBubble.kt` (image source/preloading only)
- Modify: `app/src/main/java/ai/intelli/data/agent/AgentChatBackend.kt`, `agy/AgyChatBackend.kt`, `claude/ClaudeBridgeClient.kt`, `claude/ClaudeChatBackend.kt`, `claude/ClaudeTranscript.kt`, `codex/CodexBridgeClient.kt`, `codex/CodexChatBackend.kt`, `codex/CodexTranscript.kt`, `opencode/OpenCodeBridgeClient.kt`, `opencode/OpenCodeChatBackend.kt`, `opencode/OpenCodeTranscript.kt`, `local/LocalChatBackend.kt`, `acp/AcpChatBackend.kt`
- Modify: `app/src/main/java/ai/intelli/ui/chat/ChatViewModel.kt`, `ChatScreen.kt`, `PromptNavigator.kt`, `ui/settings/AgentMemoryScreen.kt`

**Interfaces:**
- Consumes: `ToolDetailRequests` in `Models.kt`, Task 3 Go bridge endpoints (`tail_bytes`/`before_off`/`tool-result`/`preview=1`/`intelli_preview=1`).
- Produces:
  - `AgentChatBackend`: default `hasOlderHistory(id: String): Boolean = false`, `loadOlder()`, `trimToNewest()`, `requestToolDetail(toolCall: ToolCall)`.
  - `ChatViewModel`: `hasOlderMessages(id)`, `hasOlderToLoad(id)`, `loadOlderMessages(id)`, `trimToNewestMessages(id)`, `memoryPages(c, tailOnly, consume)`, universal `ToolDetailRequests.handler`.
  - `FeedWindowState`, `ChatTails`, `ChatPerf`, `chatImageSource` / `chatData`.

- [ ] **Step 1: Add failing pagination & memory unit tests (`MemorySyncTest`, `NumberedLinesTest`, `TrajectoryIdleTest`)**

Port `MemorySyncTest.kt`, `NumberedLinesTest.kt`, and `TrajectoryIdleTest.kt` into `app/src/test/java/ai/intelli/...`.
CRITICAL checks in `MemorySyncTest.kt` (**Review Focus #4**):
- Replace `"```antigem-memory"` with `"```intelli-memory"`.
- Cover all `AgentKind.entries.filterNot { it == AgentKind.LOCAL }` (including `AgentKind.ACP`!) in `disabledHistoryNeverReadsOpenChatOrSendsOrdinaryText`.

- [ ] **Step 2: Port `MemoryPage`, `PagedTurns`, `MemoryBridgeClient`, `MemorySync` & `NumberedLines`, `TrajectoryEngine`**

- Translate `ai.antigem` -> `ai.intelli`, `"antigem-memory"` -> `"intelli-memory"` (`MemorySync.kt`), support `AgentKind.ACP` in `MemorySync.read` (`vm.memoryPages`), and keep `ChatViewModel.memoryPages` cleanly delegating per agent (`else -> Unit` or empty for `LOCAL`/`ACP` when tail-paged via memory).
- Update `NumberedLines.kt`, `TrajectoryEngine.kt` (`toolPreviews`, `initialPage`, `activeStepsMap`/`stepBlocksCache` cleanup on idle), `AgyHubClient`, `AgyConversationService`, and `WebSocketGrpcClient` for slice pagination.

- [ ] **Step 3: Port UI pagination components (`FeedWindow`, `ChatPerf`, `ChatTails`, `ChatFeedCache`, `ChatImageSource`)**

- Create `FeedWindow.kt`, `ChatPerf.kt`, `ChatTails.kt`, `ChatImageSource.kt`, and merge `ChatFeedCache.kt`.
- Update `ClaudeTranscript.kt`, `CodexTranscript.kt`, `OpenCodeTranscript.kt` using `"intelli_full_size"` consistently with Task 3 Go bridge!
- Update `AgentToolCallCard.kt` & `FullScreenImageDialog.kt` & `MessageBubble.kt` image rendering (`chatImageSource` / `chatData`) **without bringing Phase 3's `feedselect`/`AppColors` yet**.

- [ ] **Step 4: Wire pagination methods cleanly into `AgentChatBackend`, backends, `ChatViewModel`, `ChatScreen`, `PromptNavigator`, `AgentMemoryScreen`**

- Add `hasOlderHistory`, `loadOlder`, `trimToNewest`, `requestToolDetail` to `AgentChatBackend` and implement them in `AgyChatBackend`, `ClaudeBridgeClient`/`ClaudeChatBackend`, `CodexBridgeClient`/`CodexChatBackend`, `OpenCodeBridgeClient`/`OpenCodeChatBackend`, and `LocalChatBackend` (for `OpenCodeChatBackend` use `&intelli_preview=1`; leave `sendMessage(content: String)` signature untouched until Phase 3 adds `QueueDelivery?`!).
- Keep `AcpChatBackend` working 100% (`AcpChatBackend.kt` compiles cleanly with default `AgentChatBackend` methods + `ChatPerf` markers if helpful).
- Wire ONLY pagination (`ChatTails.init`/`pick`/`forget`, `FeedWindow.stateFor`/`forget`, `ToolDetailRequests.handler`, `loadOlderMessages`, `trimToNewestMessages`, `hasOlderMessages`, `hasOlderToLoad`, `FeedOlderLoaderRow`, and `ChatPerf.tap`/`frame`) into `ChatViewModel`, `ChatScreen`, `PromptNavigator`, and `AgentMemoryScreen` (keep all Intelli Composer Stop/Queue/Draft/StarterChips/Handoff code intact!).

- [ ] **Step 5: Brand audit & commit Phase 1 pagination**

```bash
grep -rni "antigem\|antidev" app/src/main/java/ai/intelli/data/memory app/src/main/java/ai/intelli/ui/chat/FeedWindow.kt app/src/main/java/ai/intelli/ui/chat/ChatPerf.kt app/src/main/java/ai/intelli/ui/chat/ChatTails.kt app/src/main/java/ai/intelli/ui/components/ChatImageSource.kt app/src/test/java/ai/intelli/data/memory || true
git add app/src/main/java/ai/intelli/data/memory app/src/main/java/ai/intelli/domain/chat app/src/main/java/ai/intelli/data/remote app/src/main/java/ai/intelli/data/agent app/src/main/java/ai/intelli/ui/chat app/src/main/java/ai/intelli/ui/components app/src/main/java/ai/intelli/ui/settings/AgentMemoryScreen.kt app/src/test/java/ai/intelli/data/memory app/src/test/java/ai/intelli/domain/chat
git commit -m "feat(chat,memory): add windowed long-chat pagination, shortened tool previews, and thumbnail loader"
```

---

### Task 7: Phase 1 Whole-Branch Audit & GitHub CI Gate (`ci.yml`)

**Files:**
- Verify only (fix any compilation/test/brand issues discovered on CI).

**Interfaces:**
- Consumes: Commits from Tasks 1–6 on branch `sync/v2.0.9`.
- Produces: Green GitHub Actions `Intelli CI (Tests & Debug Build)` run on PR `sync/v2.0.9` -> `main` (`go test ./...`, `workflows.test.mjs`, `:app:testDebugUnitTest`, `:app:assembleDebug`).

- [ ] **Step 1: Whole-branch brand & integrity audit**

Run local audit across all changed files in `main..sync/v2.0.9`:
```bash
git diff --name-only main..HEAD | xargs grep -niE "antigem|antidev|telemetrydeck" || echo "CLEAN: zero leaked upstream brand identifiers"
node --experimental-vm-modules --test app/src/test/browserextensions/workflows.test.mjs
```
Expected: `CLEAN: zero leaked upstream brand identifiers` (except any historical commit/doc notes if excluded; zero matches inside source/assets/Gradle/Go/Kotlin/CI), and Node browser extension tests pass `100%`.

- [ ] **Step 2: Push `sync/v2.0.9` and open Draft PR to trigger `ci.yml`**

```bash
git push -u origin sync/v2.0.9
gh pr create --draft --base main --head sync/v2.0.9 --title "feat: sync upstream v2.0.9 (Phase 1..4)" --body "Phased sync of upstream v2.0.7-v2.0.9 features, security hardening, and 16 KB Termux compatibility onto Intelli AI."
```

- [ ] **Step 3: Wait for CI verification & fix any failures cleanly**

```bash
gh pr checks --watch
```
Verify every job (`Run Go Unit Tests`, `Run Browser Extension Workflow Tests`, `Run All Kotlin Unit Tests`, `Build Standard Debug APK`) succeeds cleanly (`pass`). If any compile/test failure occurs, fix on `sync/v2.0.9`, push, and re-verify until 100% green before moving to Phase 2 Plan.
