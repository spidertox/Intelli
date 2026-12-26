# 8.0–8.2 · Route contract, glass shell & search

[Phase 8](../08-settings.md) · [Architecture](architecture.md) · [Navigation](navigation.md) · [Next · Personal](personal.md)

## 8.0 · Route contract

Core files: [SettingsSection.kt](../../../app/src/main/java/ai/intelli/ui/settings/SettingsSection.kt), [SettingsRoute.kt](../../../app/src/main/java/ai/intelli/ui/settings/navigation/SettingsRoute.kt), [SettingsNavigation.kt](../../../app/src/main/java/ai/intelli/ui/settings/navigation/SettingsNavigation.kt), [SettingsAvailability.kt](../../../app/src/main/java/ai/intelli/ui/settings/navigation/SettingsAvailability.kt), [SettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/SettingsScreen.kt), and [ChatSettingsContent.kt](../../../app/src/main/java/ai/intelli/ui/settings/ChatSettingsContent.kt).

- Keep `SettingsSection` enum values and per-agent page enums stable (external callers, Jarvis tools, and search rely on them).
- Track actual visit parameters (agent, provider, project, language ID, pet ID, Ubuntu instance) and local scroll/collapse/draft state per visit.
- Key long-running installs/operations by runtime + target + operation in their managers — re-entering a page reattaches without restarting.
- Reject cyclic `parent()` chains; verify `termuxOnly` guards when running in local Ubuntu chroot.
- Unknown or unavailable targets display a localized explanation and safe return action.

## 8.1 · Single Settings shell

Core files: [SettingsScaffold.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsScaffold.kt), [SettingsHeader.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsHeader.kt), [SettingsMotion.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsMotion.kt), [SettingsCards.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsCards.kt), [SettingsChoices.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsChoices.kt), [SettingsForm.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsForm.kt), [SettingsOverlays.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsOverlays.kt), and [SettingsStatus.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsStatus.kt).

| State | Behavior |
| --- | --- |
| At rest | Glass Back & Search circles, large start-aligned title below, first card fully clear |
| Scrolling | Title collapses into centered compact bar; single scroll behavior drives offset & glass activation (`offset < -1 px` or scrollable backward) |
| Wide (`>= 600 dp`) | Compact title; content centered up to `840 dp` while scroll canvas stays edge to edge |
| Glass off / API 24–32 | Identical geometry with readable solid backing & themed gradient fade; zero shader work |
| Transitions | Opaque page push (`+1.0×` incoming / `-0.25×` outgoing, RTL mirrored, optional `15%` dim); instant state commit when animation scale is `0` |
| Title crispness | Keep `titleBlurRadius = 0.dp` so foreground titles always stay sharp |

Performance discipline during transitions:
- Compose visible local rows immediately with per-row lazy keys (never wrap a whole long group inside one lazy item).
- Move runtime, package, account, disk, SSH, and network probes off the transition path onto background dispatchers after settlement.
- Keep idle drawer premeasure out of Back, touch, focus, and accessibility.

## 8.2 · Search & index contract

Core files: [SettingsSearchApi.kt](../../../app/src/main/java/ai/intelli/ui/settings/search/SettingsSearchApi.kt), `SettingsSearchData.kt`, `SettingsSearchIndex.kt`, `SettingsSearchScreen.kt`, `SettingsSearchSession.kt`, and `SettingsSearchTargets.kt`.

- One trailing Search button on home and nested pages opens full Settings search (local list filters stay explicitly labeled, e.g., “Filter tools”).
- Never index during idle premeasure or slide transitions; allow immediate typing with a quiet pending indicator until the index finishes.
- Disambiguate identical labels by full localized breadcrumb (e.g., `Agents › Codex › MCP servers` vs `Agents › Claude Code › MCP servers`).
- Never index secrets, passwords, tokens, transcripts, or private form text.
- Deep result navigation opens the target disclosure/tab, scrolls clear of the compact bar, highlights briefly, focuses for TalkBack, and preserves query/cursor/offset on Back.
- **Tagging contract ([AGENTS.md](../../../AGENTS.md)):**
  - Tag every new/moved static control where rendered with `SearchableSetting` / `Modifier.searchableSetting` using literal `SettingsSection.X` and plain `L.…` title (no formatted values in tags).
  - For agent subpages (`CLAUDE_PAGE`, `OPENCODE_PAGE`, `CODEX_PAGE`, `DSH_PAGE`), pass literal `page = "ENUM_NAME"`.
  - Pure navigation links and user records stay untagged.
  - Hidden dependencies route to the prerequisite control without silently enabling it.
  - Keep availability gates (`DEVELOPER`, `SUPPORT`, enabled agents, `termuxOnly`, PC takeover) identical across home, direct links, and search results.
