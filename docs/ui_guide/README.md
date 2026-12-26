# Intelli UI Guide

**Architecture & design reference · Android · [Chat & history](#phases) · [Settings redesign](08-settings.md) · [Settings design rules](08-settings/design.md) · [8.alpha](08-settings/alpha.md)**

This guide documents Intelli's visual and interaction design system on Android — built on [Miuix](https://github.com/compose-miuix-ui/miuix) `0.9.5-rc06` with appearance and typography adapted from [Eta by Mangi-11](https://github.com/Mangi-11/Eta/tree/0fbbd4b0b1a3559815bbc3f2cb830db529775e95) (revision `0fbbd4b`, GPLv3) — while preserving Intelli's own coding agents, workflows, and features.

Open a conversation on any supported Android phone: prose wraps cleanly with generous reading rhythm, text softens progressively behind floating header controls when glass effects are enabled, menus expand from their trigger anchor, and all project, diff, approval, queue, ACP, and support features remain right where users expect them.

> **Status:** The core UI architecture described here is already implemented in Intelli (`v2.0.18-beta.4` / `v2.0.18-beta.5` and later). See [PROGRESS.md](PROGRESS.md) for what is shipped and which physical-device checks remain open.

## What matches Eta vs what stays Intelli

| Area | Visual / interaction standard | Intelli features preserved |
| --- | --- | --- |
| Header | Floating circular glass controls, centered title, smaller second line, progressive blur | Project name + agent status dot on line 2, configurable shortcuts, floating-window controls |
| Navigation | Sidebar symbol, More menu, New chat symbol, anchored transitions | Conversation back stack, subagent return, home shortcuts, full-screen/minimize |
| Feed | Clean user bubble silhouette, open readable answers, spacing, work summaries, compact action row | Windowed paging (`FeedWindow`, `ChatTails`), selection (`FeedSelectionLayer`), diffs, approvals, STEM/Mermaid, read aloud |
| Footer | Glass capsule, edge stroke, shadow, bottom fade, smooth action motion | Taller editor, model & quota picker, pause/edit/reorder queue, voice, slash commands, 7-agent controls (including `ACP`) |
| History | Selected row treatment, header & bottom search dock geometry | Solid Material drawer over a stationary chat, instant close on chat switch, Titles-only default, agent/project filters, Teams, Jarvis, deep search |
| Appearance | Classic light & dark, Monet palettes & accents, pure black option | Independent app/chat font scaling, custom fonts, Intelli Pets (`spidertox/Intelli-pets`), language & accessibility |
| Settings | Collapsing glass header, unboxed outline icons, title-only grouped cards, opaque push | Split `ui/settings/` architecture, `ACP`, `GitLab`, `AgentUpdateSettings`, `SupportCoffee` (UPI), PostHog opt-out, beta updater toggle |

## Modules & key versions

Intelli uses Kotlin `2.5.0`, AGP `9.5.1`, Compose BOM `2026.11.01`, `minSdk = 24`, `targetSdk = 28`, and `compileSdk = 37` (minor `2`). Both `org.gradle.jvmargs` and `kotlin.daemon.jvmargs` require `-Xmx6144m` in [gradle.properties](../../gradle.properties).

Multi-module layout from [settings.gradle.kts](../../settings.gradle.kts):
- `:app` — Android UI, services, agent wiring, Settings
- `:wire-proto` — Wire protobuf definitions (`7.0.4`)
- `:i18n-core` — Localization engine backing [en.json](../../app/src/main/assets/i18n/en.json)
- `:chat-models` — Shared models including [`AgentKind`](../../chat-models/src/main/java/ai/intelli/domain/model/AgentKind.kt) (`AGY`, `CLAUDE`, `OPENCODE`, `CODEX`, `DSH`, `ACP`, `LOCAL`)
- `:chat-engine` — Chat feed/trajectory core
- `:pet-engine` — Pet animation & behavior engine
- `:termux-terminal-emulator` & `:termux-am` — Terminal JNI (16 KB aligned, NDK `27.1.12297006`) and `am` helper

Shared UI dependencies are grouped in `libs.bundles.eta.chat` inside [libs.versions.toml](../../gradle/libs.versions.toml): `miuix-core`, `miuix-ui`, `miuix-icons-symbol`, `miuix-squircle`, `miuix-material`, `miuix-glass`, `miuix-blur` (`0.9.5-rc06`), and `androidx-navigationevent-compose` (`1.2.0`).

## Open-source attribution

License notices ship in [app/src/main/assets/licenses/](../../app/src/main/assets/licenses/):
- [`eta-ui.txt`](../../app/src/main/assets/licenses/eta-ui.txt) & [`eta-GPL-3.0.txt`](../../app/src/main/assets/licenses/eta-GPL-3.0.txt) — adapted appearance, colors, typography, and Settings layout patterns from Mangi-11/Eta `0fbbd4b` (GPLv3)
- [`miuix-Apache-2.0.txt`](../../app/src/main/assets/licenses/miuix-Apache-2.0.txt) — Miuix UI (Apache 2.0)
- [`jetbrains-mono-OFL.txt`](../../app/src/main/assets/licenses/jetbrains-mono-OFL.txt) — JetBrains Mono NL (SIL OFL 1.1)

## Phases

| Guide | Scope | Primary exit condition |
| --- | --- | --- |
| [0 · Baseline](00-baseline.md) | Toolchain, SDK/Kotlin compatibility, build protections, baseline metrics | Reproducible build & geometry reference |
| [1 · Appearance & typography](01-appearance.md) | Classic & Monet palettes, pure black, type scale, font scaling, theme handoff | Exact colors and wrapping in Light & Dark |
| [2 · Glass & interactions](02-glass-and-interactions.md) | Global blur switch, progressive bands, anchored popups, haptics, API 24 fallback | Blur off disables all live sampling immediately |
| [3 · Chat frame & header](03-chat-frame.md) | Underlapping feed, centered title, project/status row, header shortcuts, jump button | First/last rows legible at rest with keyboard & cutouts |
| [4 · Message rendering](04-messages.md) | Prompt bubble, open answers, block gaps, code/diffs/tools, streaming reveal, read aloud | Stable keys, sharp text, smooth reveal, no anchor jumps |
| [5 · Composer & footer](05-composer.md) | Taller glass input, bottom fade, model/effort pickers, queue, attachments, voice | Drafts, uploads, Stop, Queue & ACP work at all heights |
| [6 · Conversation sidebar](06-sidebar.md) | Solid Material drawer, bottom search dock, filters, markers, anchored row actions | Instant close on switch, Titles-only default, zero blur |
| [7 · Verification](07-verification.md) | Device test matrix, Light/Dark & blur captures, regression & perf checklists | Visual, fallback, accessibility & perf results recorded |
| [8 · Settings redesign](08-settings.md) | Split Settings host, design rules, navigation/Back, search, all subpages & Intelli additions | All routes reachable, localized, zero monolith |

## Working rules

1. **Read [PROGRESS.md](PROGRESS.md) first** before starting any UI change.
2. **Follow [08-settings/design.md](08-settings/design.md)** for every Settings screen, dialog, or preview, including Intelli-only screens (`ACP`, `SupportCoffee`, `AboutHelp`).
3. **Localize every string** through `L.…` in [en.json](../../app/src/main/assets/i18n/en.json) — never hardcode English labels or TalkBack descriptions.
4. **Tag static Settings controls** with `SearchableSetting` / `Modifier.searchableSetting` per [AGENTS.md](../../AGENTS.md) and [08-settings/foundation.md](08-settings/foundation.md#82--search--index-contract).
5. **Preserve Intelli branding & custom features** across every edit — zero external upstream branding anywhere in code, resources, docs, or tests.
