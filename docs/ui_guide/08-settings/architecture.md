# 8.0A · Settings architecture & ownership

[Phase 8](../08-settings.md) · [Navigation & Back](navigation.md) · [Foundation](foundation.md)

The old monolithic `SettingsDialog.kt` has been retired in Intelli. Settings now lives in focused packages under `app/src/main/java/ai/intelli/ui/settings/` (aim for `150–400` lines per file when a feature warrants splitting).

## Actual package layout

```text
app/src/main/java/ai/intelli/ui/settings/
  SettingsScreen.kt                Thin host for a single Settings visit
  SettingsSection.kt               Stable route enum, parent() & chain()
  SettingsRows.kt                  Shared navigation & control rows
  ChatSettingsContent.kt           Chat & navigation routes/wiring
  components/                      Scaffold, Header, Cards, Choices, Form, Motion, Overlays, Status
  home/                            SettingsHome, SettingsHomeIcons, SettingsDirectories, ThemeCard
  navigation/                      SettingsRoute, SettingsNavigation, SettingsAvailability, SettingsLeaveDialog
  search/                          SettingsSearchApi, Data, Index, Screen, Session, Targets, Presentation
  appearance/                      Themes, TextSize, CustomFonts, GlassMotion, GlassPreview, Pets & Store
  chat/                            ChatNavigation, HeaderIconsCard, JumpButton, BottomNav, PillPages, MessageQueue
  notifications/                   NotificationsPage (+ ui/attention/ChatAlertsSettings.kt)
  language/                        LanguageTextsScreen (+ LanguageScreen.kt)
  agents/                          AgentDirectory, AgentDestination, AgentPermissions, AgyProvider, EgmGuide, Env, Rules
  connections/                     ServerPage, ServerDraft, Profiles, Paths, Probes, Control, Security, FactoryReset
  chroot/                          ChrootSetup, ChrootBuild, ChrootSettingsScreens, ChrootFoldersEditor, UbuntuEditors
  extensions/                      MCP, Skills, Plugins, Repositories, CustomSlashCommands, WebViewExtensions
  speech/                          VoicePicker, VoiceSettings, VoiceActions
  system/                          AboutHelp, Backups, BackupRun, DataProtection, Diagnostics, ProjectArchives
  terminal/                        TerminalPage, TerminalDisplay, ExtraKeysEditor, StartupCommands, TermuxApi, X11
```

Intelli feature-owned screens linked from Settings:
- [AcpSettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/acp/AcpSettingsScreen.kt) (`SettingsSection.ACP`)
- [SupportCoffee.kt](../../../app/src/main/java/ai/intelli/ui/support/SupportCoffee.kt) (`SettingsSection.SUPPORT`)
- [AgentUpdateSettings.kt](../../../app/src/main/java/ai/intelli/ui/settings/AgentUpdateSettings.kt) (Agent auto-updates)
- [GitLabScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/GitLabScreen.kt) (`GITLAB_ACCOUNT`, `GITLAB_IDENTITY`, `GITLAB_REPOS`)
- [ConnectPcScreen.kt](../../../app/src/main/java/ai/intelli/ui/pc/ConnectPcScreen.kt) (`CONNECT_PC`)
- [JarvisSettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/jarvis/JarvisSettingsScreen.kt) (`JARVIS*`)
- [TeamsSettings.kt](../../../app/src/main/java/ai/intelli/ui/teams/TeamsSettings.kt) (`TEAMS*`)

## Ownership & data flow

| Owner | Owns | Must NOT own |
| --- | --- | --- |
| App window | Top-level visit history, active Back owner, pane visibility | Feature queries or Settings form state |
| `SettingsScreen` | Active visit, shell, route dispatch, search & overlay host | Backend calls, giant callback bags, per-page checks |
| Feature entry | Binds active route to existing stores/managers, exposes narrow state + events | Subscriptions for hidden screens |
| State holder | Form draft, validation, loading/error mapping, explicit actions | Activity refs, composables, duplicate persistence |
| Rows & screens | Rendering, accessibility, local interaction state, search tags | File I/O, account probes, service launches during composition |
| Existing stores/managers | Authoritative prefs, agent jobs, permissions, terminal sessions | Navigation stack or UI layout |

Keep `ai.intelli.ui.settings.SettingsSection` at its exact package — the search index generator imports it directly. Never break existing enum names, Jarvis keys, or storage keys.

## Settings localization

Use `L.…` ([en.json](../../../app/src/main/assets/i18n/en.json)) for **all** user-facing Settings text, including TalkBack descriptions, placeholders, progress, errors, confirmations, and preview examples:
- Reuse existing keys when meaning matches; use placeholders and plural forms for values/counts.
- Preserve user data, command syntax, raw output, and stored IDs verbatim.
- Keep security-sensitive confirmations protected in [ProtectedTexts.kt](../../../app/src/main/java/ai/intelli/i18n/ProtectedTexts.kt).
- Match the visible row title and its search tag on the exact same plain `L.…` key (no formatted values in tags, no keys created purely for indexing).

## Slice completion rule

Before closing any Settings change:
1. Record moved symbols, owning files, and migrated callers (incl. dialogs/sheets/errors).
2. Remove redundant branches, dead args, and duplicate writes once callers move.
3. Verify search tags, direct links, accessibility, unsaved-edit guards, and Back return cases (`N01`–`N18`).
4. Confirm zero hardcoded UI strings remain in touched files.
5. Note verified checks separately from pending physical-device checks.
