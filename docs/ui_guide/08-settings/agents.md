# 8.8–8.9 · Agents, accounts and extensions

[Phase 8](../08-settings.md) · [Previous · Connections & Terminal](runtime.md) · [Next · Jarvis & Teams](assistants.md)

## 8.8 · Agents & shared context (`AGENTS`)

Files: [AgentDirectory.kt](../../../app/src/main/java/ai/intelli/ui/settings/agents/AgentDirectory.kt), [AgentDestination.kt](../../../app/src/main/java/ai/intelli/ui/settings/agents/AgentDestination.kt), [AgentPermissions.kt](../../../app/src/main/java/ai/intelli/ui/settings/agents/AgentPermissions.kt), [AgyProviderPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/agents/AgyProviderPage.kt), [EgmGuide.kt](../../../app/src/main/java/ai/intelli/ui/settings/agents/EgmGuide.kt), [EnvironmentPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/agents/EnvironmentPage.kt), [PermissionRules.kt](../../../app/src/main/java/ai/intelli/ui/settings/agents/PermissionRules.kt), [ProviderEditor.kt](../../../app/src/main/java/ai/intelli/ui/settings/agents/ProviderEditor.kt), [AgentUpdateSettings.kt](../../../app/src/main/java/ai/intelli/ui/settings/AgentUpdateSettings.kt).

Top layout:
1. **Manage agents** (`AGENT_SELECTION`) + **Agent updates** ([AgentUpdateSettings.kt](../../../app/src/main/java/ai/intelli/ui/settings/AgentUpdateSettings.kt) — default 30-day schedule, selectable agents & install policy, `v2.0.18-beta.5`).
2. One row per enabled agent (`AGY`, `CLAUDE`, `OPENCODE`, `CODEX`, `DSH`, `ACP`, `LOCAL`) — never fire live account/quota probes on entry.
3. **Shared across agents:** `GLOBAL_CONTEXT`, `AGENT_MEMORY` (`MEMORY_LIST`, `AGENT_HISTORY`), `EGM` (`EGM_SETUP`, `EGM_REVIEW`, `EGM_REPORTS`, `EGM_INSTRUCTIONS`), `MESSAGE_QUEUE`, `NOTIFICATIONS`.

### Per-agent structure

Every agent page separates **Account/CLI/Server** (installed vs running vs signed-in), **Providers/Models** (masked keys, fetch/manual IDs, test warning), **Permissions** (exact agent/project/activation time), and **Tools** (MCP, skills, plugins):

- **Antigravity (`ANTIGRAVITY`):** `AGY_CLI`, `AGY_ACCOUNT`, `AGY_ACCOUNTS`, `AGY_PROVIDER`, `AGY_CLOUD`, `AGY_VOICE`, `AGY_PRIVACY`, `COMMANDS`, `AGY_RULES`, `AGY_PROJECTS`, `AGY_APPROVAL`, `MCP`, `AGY_MCP_CATALOG`, `SKILLS_PLUGINS`, `AGY_PLUGINS`.
- **Claude Code (`CLAUDE`, `CLAUDE_PAGE`):** Account & plan usage, Defaults, Providers, Permissions, MCP, Plugins, Skills, Memory (`CLAUDE.md` vs shared memory), Advanced JSON editor.
- **OpenCode (`OPENCODE`, `OPENCODE_PAGE`):** Server, Defaults (Build/Plan), Providers/Accounts, MCP, Skills.
- **Codex (`CODEX`, `CODEX_PAGE`):** Account (incl. **Refresh and update Codex and OpenSSL**, `v2.0.18-beta.5`), Usage windows, Providers (custom endpoints + replay-masked keys), Permissions, MCP, Plugins (**cursor-based pagination** to avoid OOM on large catalogs), Skills.
- **DeepSeek Harness (`DSH`, `DSH_PAGE`):** Server, Providers, Browser access, Permissions, MCP, Skills, Plugins.
- **ACP (`ACP`):** [AcpSettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/acp/AcpSettingsScreen.kt) — universal Agent Client Protocol profiles (Gemini CLI, Qwen, Kimi, Goose, Copilot, custom CLIs), profile status, permissions, and defaults.
- **On-device (`LOCAL`):** `LOCAL_RUNTIME` (LiteRT-LM / GPU), `LOCAL_MODELS` (downloads, tokens, context, delete), `LOCAL_DEFAULTS` (system prompt, length, thinking, sampling).

## 8.9 · Extensions & agent tools (`EXTENSIONS`)

Files under [extensions/](../../../app/src/main/java/ai/intelli/ui/settings/extensions/): `AgentSkillsPanel.kt`, `AntigravityLibrary.kt`, `AntigravityMcp.kt`, `AntigravityServerEditor.kt`, `CascadeMcpCatalogDialog.kt`, `CustomSlashCommandsScreen.kt`, `ExtensionDestination.kt`, `McpControls.kt`, `McpDeviceIdUi.kt`, `McpEnvironmentPicker.kt`, `McpVariableDraft.kt`, `PluginDetailsDialog.kt`, `PluginRepositoriesTab.kt`, `PluginUi.kt`, `SetupWithAiDialog.kt`, `ToolDialogs.kt`, `WebViewExtensionsScreen.kt`.

Three clear directory routes:
1. **Custom commands (`SLASH_COMMANDS`):** command list, built-in protection, safe substitution example in editor, confirmed Restore defaults.
2. **App plugins (`WEBVIEW_EXTENSIONS`):** Installed, `PLUGIN_REPOSITORIES`, Add ZIP, permission diff highlights on update, `PLUGIN_AUTHORS` docs/SDK.
3. **Agent tools (`AGENT_TOOLS`):** pick the target enabled agent first, then jump directly to its MCP, Skills, or Plugins editor (Quick presets grid across all supported agents; never silently enable an agent integration when installing an app plugin).
