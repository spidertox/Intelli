# 8.11 · Data, app and support

[Phase 8](../08-settings.md) · [Previous · Jarvis & Teams](assistants.md) · [Next · Inventory](inventory.md)

## 8.11a · Data & recovery (`DATA_RECOVERY`)

Files under [system/](../../../app/src/main/java/ai/intelli/ui/settings/system/): `Backups.kt`, `BackupRun.kt`, `DataProtection.kt`, `ProjectArchives.kt`, plus [ManageSpaceActivity.kt](../../../app/src/main/java/ai/intelli/ui/settings/ManageSpaceActivity.kt) and [FactoryReset.kt](../../../app/src/main/java/ai/intelli/ui/settings/connections/FactoryReset.kt).

- **Backups (`BACKUPS`):** Linux environment, Agent chats (optional encryption; never retain password in navigation state), Projects (clean Git vs full archive), Ubuntu link (`UBUNTU_BACKUP`). Unified sequence: Choose → Destination/archive → Review → Real progress → Outcome. Respect `termuxOnly` guards.
- **Storage Analyzer & Recycle bin:** shares full-screen tool with Files, scoped to the active host.
- **Project checkpoints (`PROJECT_CHECKPOINTS`):** `Off` / `Selected` / `All Git projects`, retention limits, per-project history, undo points, delete confirmations.
- **System file picker (`FILE_PICKER`):** visible roots (Intelli home, Ubuntu home, hidden folders) + Open in Files handoff.
- **Protection (`DATA_PROTECTION`):** uninstall protection & clear-data shield; refresh real OS admin state on resume (never toggle optimistically).
- **Reset Intelli (`APP_RESET`):** typed confirmation, exact scope/outside-scope summary, zero one-tap reset or invocation from search.

## 8.11b · About & help (`ABOUT_HELP`)

File: [AboutHelp.kt](../../../app/src/main/java/ai/intelli/ui/settings/system/AboutHelp.kt).

Compact app mark, name, and tappable installed version (preserves `7`-tap developer unlock and `5`-tap icon easter egg; hidden paths stay out of search):

| Destination | Key contents |
| --- | --- |
| **Updates (`UPDATES`)** | Current version/channel, manual check, **Get beta updates** + **Always get beta updates** (`BetaUpdates`), background interval validation; reads `version.json` on `spidertox/Intelli` |
| **What's new (`CHANGELOG`)** | Single title-only link from `ABOUT_HELP`; colored summary timeline inside [ChangelogScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/ChangelogScreen.kt) |
| **Troubleshoot (`TROUBLESHOOT`)** | Actionable findings first (setup, network, bridge, processes, agents), Cancel/Run again, privacy-redacted export |
| **App information (`ABOUT`)** | Version, package ID, build/variant, bridge compatibility, device/API/ABI, **PostHog analytics opt-out toggle**, official links: **SpiderTox Labs** (`https://spidertox-labs.pages.dev/`), **Discord** (`https://discord.gg/TvtxRqtPv`), **Telegram** (`https://t.me/spidertoxlabs`) |
| **Support (`SUPPORT`)** | [SupportCoffee.kt](../../../app/src/main/java/ai/intelli/ui/support/SupportCoffee.kt) — optional zero-pressure **Buy me a coffee** card below `About & help` (`DEVELOPED BY KRISHNA`, custom Gen-Z UPI QR `krsin@slc`, monthly idle-only reminder, respects reduced motion, hidden from search when unconfigured) |

## 8.11c · Developer options (`DEVELOPER`)

Gated behind unlock; turning off exits the page and removes protected search hits. Compact label + monospace value rows with `48 dp` min touch targets.
- `DEVELOPER`: master toggle, Display (perf meter, pseudo-localization), App actions (replay setup, reset notices, restart).
- `DIAGNOSTICS` ([Diagnostics.kt](../../../app/src/main/java/ai/intelli/ui/settings/system/Diagnostics.kt)): network inspector, floating network bubble (hidden by default in `v2.0.18-beta.5`), telemetry snapshot, threads/pools/sockets/latency; intentional crash kept isolated with warning.
- `DEV_LOGS` ([DeveloperLogScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/DeveloperLogScreen.kt)): severity filter, pause/resume, bounded viewport, return-to-latest.
- `DEV_RUNTIME` ([DeveloperRuntimeScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/DeveloperRuntimeScreen.kt)): snapshot + deliberate folder measurement (no traversal on open).
