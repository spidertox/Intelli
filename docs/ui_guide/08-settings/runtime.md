# 8.6–8.7 · Connections and Terminal

[Phase 8](../08-settings.md) · [Previous · Device tools](setup.md) · [Next · Agents & extensions](agents.md)

## 8.6 · Connections (`CONNECTIONS`)

Lead with a compact **Running on** card naming the active environment (phone, Ubuntu chroot, remote server, or PC) without firing network scans on paint. Links: **Where agents run** (`SERVERS`), **Connect to PC** (`CONNECT_PC`), **GitHub** (`GITHUB`), **GitLab** (`GITLAB`), **Device access** (`ADB_CONNECT`), and **Terminal connection** (`TERMINAL_CONNECTION`).

### Where agents run (`SERVERS`)
Files under [connections/](../../../app/src/main/java/ai/intelli/ui/settings/connections/): `ServerPage.kt`, `ServerDraft.kt`, `ServerProfiles.kt`, `ServerApply.kt`, `ServerControl.kt`, `ServerPaths.kt`, `ServerProbes.kt`, `ServerSecurity.kt`, `FactoryReset.kt`.
- Single shared draft across child pages (`SERVER_ADDRESSES`, `SERVER_SSH`, `SERVER_CONTROL`, `SERVER_FORWARDS`, `SERVER_SECURITY`, `SERVER_PATHS`).
- Mark **In use** separately from unsaved selections; confirm exit on dirty Back/Close/search; keep tokens/keys masked and out of screenshots/logs.
- Respect PC takeover notice when a paired PC owns the runtime.

### Local environment & Ubuntu chroot (`UBUNTU_CHROOT`)
Files: [LocalToolsInstallDialog.kt](../../../app/src/main/java/ai/intelli/ui/settings/LocalToolsInstallDialog.kt) and [chroot/](../../../app/src/main/java/ai/intelli/ui/settings/chroot/) (`ChrootSetupScreen.kt`, `ChrootBuildScreen.kt`, `ChrootSettingsScreens.kt`, `ChrootFoldersEditor.kt`, `UbuntuEditors.kt`).
- Keep selected Ubuntu instance ID/path across rotation and pickers.
- Dedicated pages: `UBUNTU_SESSION` (start/stop/root shell/exit policy), `UBUNTU_STORAGE` (sizes, mounts, shared folders), `UBUNTU_NETWORK` (automatic/custom DNS refresh), `UBUNTU_PACKAGES` (packages/sudo/password), `UBUNTU_BACKUP` (clean export vs full backup), `UBUNTU_MAINTENANCE` (processes, repair, Forget vs typed-confirm Delete).
- Respect `termuxOnly` guards in [SettingsSection.kt](../../../app/src/main/java/ai/intelli/ui/settings/SettingsSection.kt) when Ubuntu chroot runs the phone (`TERMUX_ONLY` explains why).
- Preserve `.maskSensitiveTelemetry()` on sensitive editors inside `UbuntuEditors.kt`.

### Connect to PC (`CONNECT_PC`)
File: [ConnectPcScreen.kt](../../../app/src/main/java/ai/intelli/ui/pc/ConnectPcScreen.kt).
- Paired computers list (active vs reachable status, rename/remove menu), discovery + manual address fallback, one-code pairing (never log codes), clear Paired / Connected / Needs attention states.

### GitHub (`GITHUB`) & GitLab (`GITLAB`)
Files: [GitHubScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/GitHubScreen.kt), [GitLabScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/GitLabScreen.kt).
- Separate CLI identity from agent/cloud accounts.
- Split cleanly into Account (`GITHUB_ACCOUNT` / `GITLAB_ACCOUNT`), Git identity (`GITHUB_IDENTITY` / `GITLAB_IDENTITY`), and Repositories (`GITHUB_REPOS` / `GITLAB_REPOS`) with masked tokens, search/pagination, and Clone & open handoff.

## 8.7 · Terminal (`TERMINAL`)

Files under [terminal/](../../../app/src/main/java/ai/intelli/ui/settings/terminal/): `TerminalPage.kt`, `TerminalDisplay.kt`, `StartupCommandsPage.kt`, `ExtraKeysEditor.kt`, `KeyDialogs.kt`, `KeyDraft.kt`, `SshFields.kt`, `TermuxApiPage.kt`, `TermuxUpdateUi.kt`, `X11DesktopPage.kt`, `X11Setup.kt`.

Opening card shows a **synthetic** shell transcript rendered with the chosen font, size, colors, and cursor (never spawns a real session).
- `TERMINAL_CONNECTION`: runtime summary, direct SSH overrides, Test/Save.
- `TERMINAL_TEXT`: font size, custom font picker/reset, cursor style, app-theme toggle.
- `TERMINAL_STARTUP`: startup commands (`StartupCommandsPage.kt`).
- `TERMINAL_SESSIONS`: scrollback buffer, floating pill, **separate default shells for local and remote terminals** (with fallback) and **long-press New Tab → local Termux session** (`v2.0.18-beta.5`).
- `TERMINAL_KEYBOARD` & `TERMINAL_KEYS`: live key-strip preview, reorder/add/delete/macros, conflict checks, Termux import/export, Reset.
- `TERMINAL_GESTURES`: edge swipe zone preview & conflict note.
- `TERMINAL_LINUX`: `TERMUX_SUPPORT` / `TERMUX_API` (built-in vs companion) and `X11_DESKTOP` (XFCE/LXQt, build compatibility, Start/Open/Stop; works in Ubuntu too).
