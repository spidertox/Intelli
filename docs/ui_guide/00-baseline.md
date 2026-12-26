# Phase 0 · Baseline and compatibility findings

[Plan](README.md) · [Progress](PROGRESS.md) · [Next · Appearance](01-appearance.md)

This document records Intelli's Android build requirements, UI baseline geometry, action inventory, and release safety guards supporting the Miuix/Eta design system.

## Build & compatibility baseline

| Setting | Intelli value | Why it matters |
| --- | --- | --- |
| Kotlin | `2.5.0` ([libs.versions.toml](../../gradle/libs.versions.toml)) | Miuix `0.9.5-rc06` and its stdlib carry Kotlin `2.5.0` metadata; older compilers (e.g., `2.3.20`) fail to read it. |
| AGP | `9.5.1` | Pairs with Gradle wrapper and Compose BOM `2026.11.01`. |
| `compileSdk` | `37`, `compileSdkMinor = 2` ([app/build.gradle.kts](../../app/build.gradle.kts)) | Miuix UI, symbols, material, glass, blur, and squircle AARs all require `37.2`. |
| `minSdk` / `targetSdk` | `24` / `28` | Retained for Termux/legacy Android compatibility. `top.yukonga.miuix.kmp.blur` declares API 33 and requires a narrowly scoped `tools:overrideLibrary` entry; all shader calls must stay behind runtime API 33+ checks. |
| JVM memory | `-Xmx6144m` ([gradle.properties](../../gradle.properties)) | Both `org.gradle.jvmargs` and `kotlin.daemon.jvmargs` must stay at `6144m`; lower heaps (such as `2048m`) OOM during `:app:minifyReleaseWithR8`. |
| R8 & DEX safety | `-dontoptimize` + `@Composable` keeps, `ChatScreen` decomposition | Prevents Android's 255-register method limit launch crash and protects Compose bytecode in release builds. |

## Core geometry baseline

Source measurements at default `100%` app and chat text scales:

| Surface | Key file | Geometry & behavior |
| --- | --- | --- |
| Chat frame | [ChatScreen.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatScreen.kt), [ChatFrame.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatFrame.kt) | Full-height scrolling feed under floating header and footer; wide screens center content within an `820 dp` column. |
| Header | [ChatHeader.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatHeader.kt), [ChatHeaderFrame.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatHeaderFrame.kt) | Safe top inset + `60 dp` row; `40 dp` circular controls in `48 dp` touch slots; centered title + project & agent status dot line. |
| Jump button | [JumpButtonSetting.kt](../../app/src/main/java/ai/intelli/data/preferences/JumpButtonSetting.kt), [ChatJumpButton.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatJumpButton.kt) | Default `40 dp` glass circle with `18 dp` arrow, `8 dp` above measured footer. User-saved side, offsets, and opacities are preserved. |
| Composer | [ChatInputBar.kt](../../app/src/main/java/ai/intelli/ui/components/ChatInputBar.kt) | Preserves Intelli's taller one-line baseline (`~120 dp` excluding queue, agent strips, IME, and margins vs Eta's `~88 dp`), `24 dp` glass shape, `48 dp` action row, expands from line 3 to 6 then scrolls internally. |
| History drawer | [ChatHistoryDrawer.kt](../../app/src/main/java/ai/intelli/ui/drawer/ChatHistoryDrawer.kt) | Material modal drawer (`82%` width, `24 dp` end corners), solid surface in both blur modes, instant close on chat selection. |

## Action inventory to preserve across UI changes

- **Before sending:** Draft title transitions, project picker tap, agent status dot tap, fresh-chat agent picker (including `ACP` and `DSH`), draft handoff across agents, sign-in/offline banners.
- **Active chat:** Status dot labels per agent, title long-press **Add to home screen**, screen-awake explanation, running-command indicator, telemetry dialog where enabled.
- **Header variants:** Default `New chat` shortcut beside `More`; optional IDE, Terminal, Browser, Notes, Files, and Run shortcuts; `Back` for nested conversations; minimize/full-screen in floating window; read-only note when editing is disabled.
- **All 7 agents (`AgentKind`):**
  - `AGY` — permissions, context, thinking, cloud projects, voice notes, live call
  - `CLAUDE` — subagents, plan usage, control strip, provider endpoints
  - `OPENCODE` — provider accounts, server status, approvals, MCP/skills
  - `CODEX` — OpenSSL refresh, paginated plugin catalog, usage limits, custom providers
  - `DSH` — DeepSeek Harness server, custom endpoints, browser access, plugins
  - `ACP` — universal Agent Client Protocol profiles, status, permissions, custom CLIs
  - `LOCAL` — on-device LiteRT-LM runtime, model downloads, sampling defaults
- **While running:** Stop confirmation, persistent message queue (`pause`/`edit`/`reorder`), disabled-send reasons, upload progress, pending approvals/questions, draft selection, and manual scroll offset.

## Performance measurement

Use [ChatPerf.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatPerf.kt) to capture cold/warm tap-to-first-frame, row parses, and memory during controlled runs:

1. Use a synthetic conversation containing headings, prose, code blocks, lists, and enough turns to exercise [WindowedChatFeed.kt](../../app/src/main/java/ai/intelli/ui/chat/WindowedChatFeed.kt).
2. Match system font scale, display density, orientation, locale, navigation mode, and animation scale across comparisons.
3. Capture Light & Dark with blur off first, then blur on, across: initial header, mid-scroll, bottom row, keyboard open, More menu, and history drawer.
4. Keep chat IDs, prompts, and secrets out of shared logs and benchmark files.

## Provenance

Track upstream license obligations in [app/src/main/assets/licenses/](../../app/src/main/assets/licenses/). Keep Eta GPLv3 (`0fbbd4b`), Miuix Apache 2.0, and JetBrains Mono OFL 1.1 notices intact wherever derived files are updated. Do not include any external upstream app branding or service code.
