# 8.5 · Device tools and installation

[Phase 8](../08-settings.md) · [Previous · Personal](personal.md) · [Next · Connections & Terminal](runtime.md)

**Goal:** Every tool screen answers three questions immediately: *What does this tool do? Is it ready here? What do I do next?*

Device tools (`DEVICE_TOOLS`) groups:
- **Use this phone:** Device access (`ADB_CONNECT` — ADB, Shizuku, root), Android automation (`ANDROID_AUTOMATION`)
- **Development:** REA (`REA`, `REA_GROUPS`), Android development (`ANDROID_DEV`), Network interceptor (`NETWORK_INTERCEPTOR`)

Never initialize all five managers merely by opening the directory.

## 8.5a · Shared installation experience

Reuse across REA, Android dev, ADB tools, X11, Ubuntu, local tools, agent CLIs, and plugin installs:

| Stage | Behavior |
| --- | --- |
| **Overview** | Icon, plain purpose, location, current state, one next action |
| **Choose** | Recommended defaults; distinguish installed, required, auto-added, and optional items; show known sizes |
| **Review** | Concrete verb + target; warn only for relevant restart, root, network, overwrite, or deletion risks |
| **Running** | Current step & progress above visible live output (real PTY via `LocalTerminalContent` or read-only log) |
| **Waiting** | Exact Android permission, external app, input, or reconnect needed; never infer grant on resume |
| **Ready** | Confirm working target + next useful action (e.g., Connect an agent); extras live in Manage |
| **Failed / interrupted** | Name failed step + one corrective action; preserve completed steps; separate timeout/unknown from stopped |

Output discipline: attach PTY once, collapse/expand without spawning a second shell, pause log follow when scrolled up, redact secrets/tokens/pairing codes on copy, and never restart a job on recomposition/rotation.

## 8.5b · REA (`REA`, `REA_GROUPS`)

Files: [ReaScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/ReaScreen.kt), [ReaGroupsScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/ReaGroupsScreen.kt), [ReaTerminalDialog.kt](../../../app/src/main/java/ai/intelli/ui/settings/ReaTerminalDialog.kt), [ReaManager.kt](../../../app/src/main/java/ai/intelli/data/rea/ReaManager.kt).
- Keep installation readiness separate from agent MCP connection state.
- Distinguish managed Ubuntu container vs active phone Ubuntu chroot — never confuse deleting the container with deleting the chroot.
- Tool groups (`REA_GROUPS`) preserve built-in/custom/ungrouped tools, bulk toggles, unknown tools, and reset confirmations.
- Suspend periodic status polling while covered; refresh on return.

## 8.5c · Device access (`ADB_CONNECT`)

File: [AdbConnectScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/AdbConnectScreen.kt).
- Three selectable method cards: **Wireless ADB**, **Shizuku**, **Root** (never trigger a root prompt during scroll/prefetch).
- Wireless ADB steps: **Tools → Wireless debugging → Pair** (notification-based or manual; never log pairing codes) **→ Connect** (distinguish pairing vs connect port) **→ Connected** + separate auto-reconnect / wireless-debug preferences.
- Preserve invoking feature and selected method across Android Settings returns.

## 8.5d · Android automation (`ANDROID_AUTOMATION`)

File: [AndroidAutomationScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/AndroidAutomationScreen.kt).
- Readiness card separating **Accessibility service** (required), **Screenshots** (platform capability), **Shell access** (optional → `ADB_CONNECT`), and **Connect an agent**.
- Distinguish permission granted vs service actually running; focus first incomplete required step on resume.

## 8.5e · Android development (`ANDROID_DEV`)

File: [AndroidDevScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/AndroidDevScreen.kt).
- Framework selection (Kotlin/Java/Compose, Flutter, React Native), expandable dependency plan, install/repair with live log, version check, optional sample project build, and separate cache/framework/full removal with confirmations.

## 8.5f · Network interceptor (`NETWORK_INTERCEPTOR`)

Files: [NetcapSettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/NetcapSettingsScreen.kt), [NetcapCertSection.kt](../../../app/src/main/java/ai/intelli/ui/settings/NetcapCertSection.kt).
- Opt-in only (opening Settings never downloads or captures).
- Groups: **Engine & status** (Start/Stop + netcap `1.1.1`), **Scope** (lazy app picker), **Privacy & permissions**, **Certificate** (per-environment trust/removal), **Shortcuts & advanced** (floating bubble, proxy, dev servers).
- Keep distinct from Developer options → Diagnostics.
