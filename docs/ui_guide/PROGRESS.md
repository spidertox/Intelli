# Intelli UI Guide Progress

[Plan](README.md) · [Verification](07-verification.md) · [Settings acceptance](08-settings/acceptance.md)

**Current status (2026-12-26):** Core UI architecture (Phases 1–6 and Settings redesign 8.0–8.11) is shipped on `main` as part of Intelli `v2.0.18-beta.4` (`166`) and `v2.0.18-beta.5` (`167`). Physical-device calibration, multi-device fallback checks, and Settings 8.12 acceptance remain open.

## Shipped in Intelli

| Milestone | Status | Key evidence in repo |
| --- | --- | --- |
| Toolchain & SDK baseline | Shipped | Kotlin `2.5.0`, AGP `9.5.1`, Miuix `0.9.5-rc06`, `compileSdk = 37` (minor `2`), `minSdk = 24`, `-Xmx6144m` heap in [gradle.properties](../../gradle.properties) |
| Multi-module split | Shipped | `:wire-proto`, `:i18n-core`, `:chat-models`, `:chat-engine`, `:pet-engine` in [settings.gradle.kts](../../settings.gradle.kts) |
| Appearance & typography | Shipped | [EtaAppearance.kt](../../app/src/main/java/ai/intelli/theme/EtaAppearance.kt), [AndroidEtaAppearance.kt](../../app/src/main/java/ai/intelli/theme/AndroidEtaAppearance.kt), [CustomFonts.kt](../../app/src/main/java/ai/intelli/theme/CustomFonts.kt), [ChatType.kt](../../app/src/main/java/ai/intelli/theme/ChatType.kt), [licenses/](../../app/src/main/assets/licenses/) |
| Glass, blur & popups | Shipped | [UiEffects.kt](../../app/src/main/java/ai/intelli/theme/UiEffects.kt), [ModernUi.kt](../../app/src/main/java/ai/intelli/theme/ModernUi.kt), [ChatGlass.kt](../../app/src/main/java/ai/intelli/ui/components/ChatGlass.kt), [ChatMenuHost.kt](../../app/src/main/java/ai/intelli/ui/components/ChatMenuHost.kt), [BouncyOverscroll.kt](../../app/src/main/java/ai/intelli/ui/components/BouncyOverscroll.kt) |
| Chat frame, messages & composer | Shipped | [ChatFrame.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatFrame.kt), [ChatHeader.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatHeader.kt), [MessageBubble.kt](../../app/src/main/java/ai/intelli/ui/components/MessageBubble.kt), [ChatInputBar.kt](../../app/src/main/java/ai/intelli/ui/components/ChatInputBar.kt), [WindowedChatFeed.kt](../../app/src/main/java/ai/intelli/ui/chat/WindowedChatFeed.kt) |
| Solid drawer & search dock | Shipped | [ChatHistoryDrawer.kt](../../app/src/main/java/ai/intelli/ui/drawer/ChatHistoryDrawer.kt), [ChatHistoryFilters.kt](../../app/src/main/java/ai/intelli/ui/drawer/ChatHistoryFilters.kt), [HistoryChrome.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistoryChrome.kt), [HistorySearchDialog.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistorySearchDialog.kt) |
| Split Settings architecture | Shipped | `SettingsDialog.kt` retired; replaced by [SettingsScreen.kt](../../app/src/main/java/ai/intelli/ui/settings/SettingsScreen.kt), [SettingsSection.kt](../../app/src/main/java/ai/intelli/ui/settings/SettingsSection.kt), `ui/settings/home/`, `components/`, `navigation/`, `search/`, `appearance/`, `chat/`, `agents/`, `connections/`, `extensions/`, `terminal/`, `chroot/`, `system/` |
| Intelli-specific additions | Shipped | `ACP` (`AgentKind.ACP`, [AcpSettingsScreen.kt](../../app/src/main/java/ai/intelli/ui/acp/AcpSettingsScreen.kt), [AcpChatUi.kt](../../app/src/main/java/ai/intelli/ui/acp/AcpChatUi.kt)), [SupportCoffee.kt](../../app/src/main/java/ai/intelli/ui/support/SupportCoffee.kt) (`SettingsSection.SUPPORT`), [AgentUpdateSettings.kt](../../app/src/main/java/ai/intelli/ui/settings/AgentUpdateSettings.kt), [GitLabScreen.kt](../../app/src/main/java/ai/intelli/ui/settings/GitLabScreen.kt), PostHog opt-out in [AboutHelp.kt](../../app/src/main/java/ai/intelli/ui/settings/system/AboutHelp.kt), `Intelli-pets` |
| `v2.0.18-beta.5` UI polish | Shipped | Independent full-color/monochrome agent icons for sidebar vs New Chat row, hidden-by-default Mini Apps developer button, aligned button heights, smoother dropdown animations, Codex plugin pagination |
| Release safety guards | Shipped | `ChatScreen` DEX 255-register decomposition (fixed `v2.0.13`–`v2.0.15` launch crash), R8 `-dontoptimize` + `@Composable` keep rules, 6144 MB Gradle/Kotlin JVM heap |
| Documentation guide | Shipped | `docs/ui_guide/` written for Intelli on 2026-12-26 (`ChatWallpaper` intentionally kept as an active feature) |
| UI guide alignment & cleanup | Shipped (PR #27 pending CI) | [AcpSettingsScreen.kt](../../app/src/main/java/ai/intelli/ui/acp/AcpSettingsScreen.kt), [SupportCoffee.kt](../../app/src/main/java/ai/intelli/ui/support/SupportCoffee.kt), [AboutHelp.kt](../../app/src/main/java/ai/intelli/ui/settings/system/AboutHelp.kt), [AgentSkillsPanel.kt](../../app/src/main/java/ai/intelli/ui/settings/extensions/AgentSkillsPanel.kt), `16.dp` dialog corners (`SettingsLeaveDialog`, `SetupWithAiDialog`, `AboutEasterEgg`), `pkg/checkpoint` async cleanup test race fix — zero `ClaudeCard` left in `ui/settings/` or `ui/acp/`, `SearchableSetting` tags (`ACP`, `SUPPORT`), i18n keys (`telegram`, `spidertoxLabs`), SpiderTox Labs link |

## Open verification & follow-ups

- [ ] **Matched physical-device comparison** — run Light/Dark, blur on/off, menu transitions, and keyboard frames on Android 14+ hardware with identical text/font settings (see [07-verification.md](07-verification.md)).
- [ ] **Legacy API fallback check** — confirm zero shader initialization and crisp solid chrome on API 24–32 devices, plus Android 13 as the first live shader path.
- [ ] **Basic-mode header legibility & composer selection retest** — verify scrolled prompts do not show behind the header title with blur off, and confirm model-search dismissal leaves editor text replacement intact.
- [ ] **Long-history & streaming perf traces** — record cold/warm open, paging, 30 s stream, drawer cycles, and memory readings using [ChatPerf.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatPerf.kt) and frame timelines.
- [ ] **Settings 8.12 full acceptance** — audit every `SettingsSection` entry, return cases `N01`–`N18`, TalkBack/D-pad/RTL, and Intelli-specific pages (`ACP`, `SUPPORT`, `GITLAB_*`, `BATTERY`, `PostHog` toggle) against [08-settings/acceptance.md](08-settings/acceptance.md).
- [ ] **Codex plugin pagination device check** — confirm remote/local cursor paging on a physical phone against the current Codex CLI.
- [ ] **Optional comparison harness** — add a static Markdown fixture and instrumentation comparison test if automated screenshot parity runs are requested.

## Next action

Run physical-device verification for [07-verification.md](07-verification.md) and [08-settings/acceptance.md](08-settings/acceptance.md), updating the table above with device model, OS version, build ID, and pass/fail evidence.
