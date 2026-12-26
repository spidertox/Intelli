# 8.0 · Intelli `SettingsSection` inventory

[Phase 8](../08-settings.md) · [Architecture](architecture.md) · [Foundation](foundation.md) · [Acceptance](acceptance.md)

Complete inventory of all **191** routes defined in [SettingsSection.kt](../../../app/src/main/java/ai/intelli/ui/settings/SettingsSection.kt) (verified 2026-12-26). Enum names and storage keys stay stable for search, deep links, Jarvis mappings, and caller history.

| Domain | `SettingsSection` entries | Primary owner |
| --- | --- | --- |
| Home | `MAIN` | [SettingsHome.kt](../../../app/src/main/java/ai/intelli/ui/settings/home/SettingsHome.kt) |
| Appearance & Pets | `APPEARANCE`, `THEMES`, `CHAT_WALLPAPER`, `GLASS_MOTION`, `CUSTOM_FONTS`, `TEXT_SIZE`, `PETS`, `MY_PETS`, `PET_ADD`, `PET_BEHAVIOR`, `PET_OUTSIDE`, `PET_POWER`, `PET_EDIT`, `PET_STORE` | `ui/settings/appearance/` |
| Chat & Navigation | `CHAT_NAVIGATION`, `READ_ALOUD`, `MESSAGE_DETAILS`, `AGENT_STEPS`, `CHAT_LINKS`, `AGENT_PICKER`, `CHAT_HEADER`, `CHAT_SIDEBAR`, `CHAT_JUMP`, `BOTTOM_NAVIGATION`, `FLOATING_PILLS`, `PILL_HANDLE`, `PILL_PAGES`, `PILL_OVERVIEW`, `PILL_POSITION`, `MESSAGE_QUEUE`, `STEM_RENDERING`, `STEM_BUNDLE`, `STEM_INSTRUCTIONS` | `ui/settings/chat/`, `StemRenderingScreen.kt`, `speech/` |
| Personal & Home | `BATTERY`, `NOTIFICATIONS`, `LANGUAGE`, `LANGUAGE_STORE`, `LANGUAGE_CREATE`, `LANGUAGE_TEXTS`, `HOME_SCREEN`, `HOME_WIDGETS`, `HOME_LOOK`, `HOME_CHATS`, `HOME_MENU`, `HOME_SCRIPTS`, `HOME_TERMINAL`, `HOME_SECURITY` | `BatteryPage.kt`, `notifications/`, `LanguageScreen.kt`, `language/` |
| Agents & Shared | `AGENTS`, `AGENT_SELECTION`, `ENVIRONMENT`, `GLOBAL_CONTEXT`, `AGENT_MEMORY`, `AGENT_HISTORY`, `MEMORY_LIST`, `EGM`, `EGM_SETUP`, `EGM_REVIEW`, `EGM_REPORTS`, `EGM_INSTRUCTIONS` | `ui/settings/agents/`, `AgentUpdateSettings.kt` |
| Antigravity | `ANTIGRAVITY`, `AGY_ACCOUNT`, `AGY_ACCOUNTS`, `AGY_PROVIDER`, `AGY_PRIVACY`, `AGY_RULES`, `AGY_PROJECTS`, `AGY_APPROVAL`, `AGY_CLI`, `AGY_CLOUD`, `AGY_VOICE`, `COMMANDS`, `MCP`, `AGY_MCP_CATALOG`, `SKILLS_PLUGINS`, `AGY_PLUGINS` | `ui/settings/agents/`, `ui/agents/`, `extensions/` |
| Other Agents | `CLAUDE`, `CLAUDE_PAGE`, `OPENCODE`, `OPENCODE_PAGE`, `CODEX`, `CODEX_PAGE`, `DSH`, `DSH_PAGE`, `ACP`, `LOCAL`, `LOCAL_RUNTIME`, `LOCAL_MODELS`, `LOCAL_DEFAULTS` | Agent packages + [AcpSettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/acp/AcpSettingsScreen.kt) |
| Extensions | `EXTENSIONS`, `AGENT_TOOLS`, `PLUGIN_REPOSITORIES`, `PLUGIN_AUTHORS`, `WEBVIEW_EXTENSIONS`, `SLASH_COMMANDS` | `ui/settings/extensions/` |
| Jarvis | `JARVIS`, `JARVIS_AGENT`, `JARVIS_PERSONALITY`, `JARVIS_SETUP`, `JARVIS_WAKE`, `JARVIS_LISTEN`, `JARVIS_SEND`, `JARVIS_FOLLOW_UP`, `JARVIS_INTERRUPTIONS`, `JARVIS_RECOGNITION`, `JARVIS_SHORTCUTS`, `JARVIS_VOICE`, `JARVIS_ENGINE`, `JARVIS_DELIVERY`, `JARVIS_TASKS`, `JARVIS_RESULTS`, `JARVIS_ANNOUNCEMENTS`, `JARVIS_COMMAND_CENTER`, `JARVIS_APPROVALS`, `JARVIS_SCREEN`, `JARVIS_CONVERSATION`, `JARVIS_OUTSIDE`, `JARVIS_AVATAR`, `JARVIS_CHAT`, `JARVIS_VISIBILITY`, `JARVIS_CONTEXT`, `JARVIS_FRESH` | [JarvisSettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/jarvis/JarvisSettingsScreen.kt) |
| Teams | `TEAMS`, `TEAMS_HISTORY`, `TEAMS_FRESH`, `TEAMS_RULE`, `TEAMS_CARRY`, `TEAMS_NOTIFICATIONS`, `TEAMS_BUDGET`, `TEAMS_KNOWLEDGE` | [TeamsSettings.kt](../../../app/src/main/java/ai/intelli/ui/teams/TeamsSettings.kt) |
| Connections | `CONNECTIONS`, `SERVERS`, `SERVER_ADDRESSES`, `SERVER_SSH`, `SERVER_CONTROL`, `SERVER_FORWARDS`, `SERVER_SECURITY`, `SERVER_PATHS`, `CONNECT_PC`, `GITHUB`, `GITHUB_ACCOUNT`, `GITHUB_IDENTITY`, `GITHUB_REPOS`, `GITLAB`, `GITLAB_ACCOUNT`, `GITLAB_IDENTITY`, `GITLAB_REPOS` | `connections/`, [ConnectPcScreen.kt](../../../app/src/main/java/ai/intelli/ui/pc/ConnectPcScreen.kt), `GitHubScreen.kt`, `GitLabScreen.kt` |
| Ubuntu Chroot | `UBUNTU_CHROOT`, `UBUNTU_SESSION`, `UBUNTU_STORAGE`, `UBUNTU_NETWORK`, `UBUNTU_PACKAGES`, `UBUNTU_BACKUP`, `UBUNTU_MAINTENANCE` | `ui/settings/chroot/` |
| Terminal & Linux | `TERMINAL`, `TERMINAL_CONNECTION`, `TERMINAL_TEXT`, `TERMINAL_STARTUP`, `TERMINAL_SESSIONS`, `TERMINAL_KEYBOARD`, `TERMINAL_KEYS`, `TERMINAL_GESTURES`, `TERMINAL_LINUX`, `TERMUX_SUPPORT`, `TERMUX_API`, `X11_DESKTOP`, `TERMUX_ONLY` | `ui/settings/terminal/` |
| Device Tools | `DEVICE_TOOLS`, `ADB_CONNECT`, `ANDROID_AUTOMATION`, `NETWORK_INTERCEPTOR`, `REA`, `REA_GROUPS`, `ANDROID_DEV`, `UTILITIES` | `AdbConnectScreen.kt`, `AndroidAutomationScreen.kt`, `NetcapSettingsScreen.kt`, `ReaScreen.kt`, `AndroidDevScreen.kt` |
| Data & Recovery | `DATA_RECOVERY`, `BACKUPS`, `DATA_PROTECTION`, `PROJECT_CHECKPOINTS`, `FILE_PICKER`, `APP_RESET` | `ui/settings/system/`, `FactoryReset.kt`, `ManageSpaceActivity.kt` |
| About, Support & Dev | `ABOUT_HELP`, `ABOUT`, `UPDATES`, `CHANGELOG`, `TROUBLESHOOT`, `SUPPORT`, `DEVELOPER`, `DIAGNOSTICS`, `DEV_LOGS`, `DEV_RUNTIME` | [AboutHelp.kt](../../../app/src/main/java/ai/intelli/ui/settings/system/AboutHelp.kt), [SupportCoffee.kt](../../../app/src/main/java/ai/intelli/ui/support/SupportCoffee.kt), `Diagnostics.kt` |

`termuxOnly` sections (guarded when local Ubuntu chroot owns the phone): `TERMUX_SUPPORT`, `TERMUX_API`, `BACKUPS`.
`ABOUT` redirects to `ABOUT_HELP` in [SettingsRoute.kt](../../../app/src/main/java/ai/intelli/ui/settings/navigation/SettingsRoute.kt).
`SUPPORT` is gated by `SupportCoffee.isConfigured` in [SettingsAvailability.kt](../../../app/src/main/java/ai/intelli/ui/settings/navigation/SettingsAvailability.kt).
`ACP` is gated by `AgentKind.ACP in agents`.
