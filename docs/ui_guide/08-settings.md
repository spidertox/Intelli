# Phase 8 · Settings redesign

[Plan](README.md) · [Previous · Verification](07-verification.md) · [Progress](PROGRESS.md) · [Architecture](08-settings/architecture.md) · [Navigation & Back](08-settings/navigation.md) · [Design rules](08-settings/design.md)

Intelli's Settings experience uses one unified visual system from the history gear down to the deepest editor, permission flow, and installation screen — replacing the old monolithic `SettingsDialog.kt` with focused packages under `app/src/main/java/ai/intelli/ui/settings/`.

## Core decisions

- Apply [08-settings/design.md](08-settings/design.md) everywhere: title-only navigation rows, unboxed outline icons, home-matched card fill & dividers at every depth.
- Apply [08-settings/alpha.md](08-settings/alpha.md) for Appearance, Custom fonts, Glass & motion, and Chat & navigation.
- Localize **every** static label, hint, error, dialog, and TalkBack announcement through `L.…` in [en.json](../../app/src/main/assets/i18n/en.json).
- Follow [08-settings/navigation.md](08-settings/navigation.md) for Back ownership in both main and floating windows — Back follows the actual caller, never a forced Chat jump, and covered screens are inert.
- Single collapsing glass header per page (Back chevron at start, **Search** at end, large title folding to center on scroll) with opaque page-push transitions (`1.0×` incoming / `-0.25×` outgoing, RTL mirrored).
- Tag every static control with `SearchableSetting` / `Modifier.searchableSetting` for compile-time Settings search.
- Preserve all Intelli-specific destinations (`ACP`, `GITLAB_*`, `BATTERY`, `SUPPORT`, `PostHog` opt-out, `AgentUpdateSettings`, `BetaUpdates`, `Intelli-pets`).

## Settings Home (`SettingsHome.kt`)

From [SettingsHome.kt](../../app/src/main/java/ai/intelli/ui/settings/home/SettingsHome.kt) — title-only rows with unboxed line icons and light/dark semantic foreground colors (`homeAccents()`):

| Group | Row (`SettingsSection`) | Accent |
| --- | --- | --- |
| Featured | `THEMES` (`ThemeCard` landscape) | Orange |
| Personalize | `APPEARANCE` | Green |
| | `CHAT_NAVIGATION` | Blue |
| | `BATTERY` | Green |
| | `NOTIFICATIONS` | Amber |
| | `LANGUAGE` | Violet |
| | `HOME_SCREEN` | Orange |
| AI | `AGENTS` | Blue |
| | `JARVIS` | Violet |
| | `TEAMS` | Green |
| Workspace | `TERMINAL` | Green |
| | `CONNECTIONS` | Blue |
| | `DEVICE_TOOLS` | Green |
| | `EXTENSIONS` | Orange |
| App | `DATA_RECOVERY` | Green |
| | `ABOUT_HELP` | Blue |
| | `DEVELOPER` (only after unlock) | Violet |

`homeSummary` provides extra context for Settings search without cluttering the main list.

## Sub-guides

| Guide | Covers |
| --- | --- |
| [architecture.md](08-settings/architecture.md) | Package layout, ownership rules, localization contract, slice cleanup |
| [navigation.md](08-settings/navigation.md) | Two-level window/local history, Back dispatch, inert covered branches, `N01`–`N18` cases |
| [design.md](08-settings/design.md) | Row/card/icon/separator/preview specs across every depth |
| [foundation.md](08-settings/foundation.md) | Route contract, collapsing glass shell, shared components, search index contract |
| [alpha.md](08-settings/alpha.md) | Appearance, Text size, Custom fonts, Glass & motion, Pets, Chat & navigation |
| [personal.md](08-settings/personal.md) | Appearance, Pets, Chat, Pills, Notifications, Language, Home screen |
| [setup.md](08-settings/setup.md) | Shared installation UI, REA, Device access (ADB/Shizuku/root), Automation, Android dev, Netcap |
| [runtime.md](08-settings/runtime.md) | Connections, Ubuntu chroot, Server profiles, Connect to PC, GitHub/GitLab, Terminal & X11 |
| [agents.md](08-settings/agents.md) | All 7 agents (incl. `ACP`, `DSH`, `LOCAL`), Agent updates, Global context, Memory, EGM, Extensions |
| [assistants.md](08-settings/assistants.md) | Jarvis & Teams settings |
| [system.md](08-settings/system.md) | Data & recovery, Backups, Checkpoints, About & help, SupportCoffee, PostHog, Developer options |
| [inventory.md](08-settings/inventory.md) | Complete Intelli `SettingsSection` routes & file ownership |
| [acceptance.md](08-settings/acceptance.md) | Coverage map, navigation sign-off, perf targets & acceptance checklist |
