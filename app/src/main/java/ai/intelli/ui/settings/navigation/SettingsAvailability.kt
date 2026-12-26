package ai.intelli.ui.settings.navigation

import ai.intelli.BuildConfig
import ai.intelli.domain.model.AgentKind
import ai.intelli.ui.settings.SettingsSection

/** Immutable inputs so background indexing and foreground navigation apply the same page gates.
 * The chat adapter supplies only enabled agents with bindings in this window. */
internal data class SettingsAvailability(
    val agents: Set<AgentKind>,
    val developer: Boolean,
    val remote: Boolean,
    val localInstalled: Boolean?,
    val edithEnabled: Boolean,
    val voiceAssistant: Boolean,
    val pcActive: Boolean = false,
) {
    fun allows(section: SettingsSection): Boolean = when (section) {
        SettingsSection.CLAUDE, SettingsSection.CLAUDE_PAGE -> AgentKind.CLAUDE in agents
        SettingsSection.OPENCODE, SettingsSection.OPENCODE_PAGE -> AgentKind.OPENCODE in agents
        SettingsSection.CODEX, SettingsSection.CODEX_PAGE -> AgentKind.CODEX in agents
        SettingsSection.DSH, SettingsSection.DSH_PAGE -> BuildConfig.TARGET_ABI != "x86_64" && AgentKind.DSH in agents
        SettingsSection.ACP -> AgentKind.ACP in agents
        SettingsSection.LOCAL, SettingsSection.LOCAL_RUNTIME, SettingsSection.LOCAL_MODELS, SettingsSection.LOCAL_DEFAULTS -> AgentKind.LOCAL in agents
        SettingsSection.ANTIGRAVITY, SettingsSection.AGY_CLI, SettingsSection.AGY_CLOUD,
        SettingsSection.AGY_ACCOUNT, SettingsSection.AGY_ACCOUNTS, SettingsSection.AGY_PROVIDER, SettingsSection.AGY_PRIVACY,
        SettingsSection.AGY_RULES, SettingsSection.AGY_PROJECTS, SettingsSection.AGY_APPROVAL,
        SettingsSection.AGY_VOICE, SettingsSection.MCP, SettingsSection.AGY_MCP_CATALOG, SettingsSection.SKILLS_PLUGINS, SettingsSection.AGY_PLUGINS,
        SettingsSection.COMMANDS -> AgentKind.AGY in agents
        SettingsSection.DEVELOPER, SettingsSection.DIAGNOSTICS,
        SettingsSection.DEV_LOGS, SettingsSection.DEV_RUNTIME -> developer
        SettingsSection.SUPPORT -> ai.intelli.ui.support.SupportCoffee.isConfigured
        SettingsSection.ANDROID_DEV -> BuildConfig.TARGET_ABI != "x86_64"
        SettingsSection.UBUNTU_CHROOT, SettingsSection.UBUNTU_SESSION, SettingsSection.UBUNTU_STORAGE, SettingsSection.UBUNTU_NETWORK, SettingsSection.UBUNTU_PACKAGES, SettingsSection.UBUNTU_BACKUP, SettingsSection.UBUNTU_MAINTENANCE -> BuildConfig.HAS_CHROOT && !pcActive
        SettingsSection.SERVER_ADDRESSES, SettingsSection.SERVER_SSH, SettingsSection.SERVER_CONTROL, SettingsSection.SERVER_FORWARDS, SettingsSection.SERVER_SECURITY, SettingsSection.SERVER_PATHS -> !pcActive
        SettingsSection.BACKUPS -> !remote && !pcActive && localInstalled == true
        SettingsSection.APP_RESET -> !remote && !pcActive
        SettingsSection.EDITH_SETUP -> edithEnabled
        SettingsSection.EDITH_WAKE, SettingsSection.EDITH_LISTEN, SettingsSection.EDITH_VOICE,
        SettingsSection.EDITH_SEND, SettingsSection.EDITH_FOLLOW_UP, SettingsSection.EDITH_INTERRUPTIONS, SettingsSection.EDITH_RECOGNITION,
        SettingsSection.EDITH_SHORTCUTS, SettingsSection.EDITH_ENGINE, SettingsSection.EDITH_DELIVERY -> voiceAssistant
        SettingsSection.UTILITIES, SettingsSection.TERMUX_ONLY -> false
        else -> true
    }
}

/** Edith lists only destinations that have a complete, public, section-only
 * address. Typed agent pages are still available to the existing launch adapters. */
internal fun edithSettingsPages(includeDefaults: Boolean = false): List<SettingsSection> {
    val controller = ai.intelli.data.edith.EdithController
    if (!controller.isAttached) return emptyList()
    val prefs = ai.intelli.data.edith.EdithPreferences
    val remote = ai.intelli.data.preferences.AuthPreferences.currentRemoteMode
    val access = SettingsAvailability(
        controller.vm.enabledAgents.value, ai.intelli.data.debug.DeveloperOptions.enabled,
        remote, !remote && ai.intelli.data.local.LocalEnvironmentManager.isInstalled(controller.app),
        prefs.enabled.state.value, prefs.voiceAssistant.state.value,
        ai.intelli.data.pc.PcConnect.active() != null
    )
    val parameterized = setOf(
        SettingsSection.CLAUDE_PAGE, SettingsSection.OPENCODE_PAGE, SettingsSection.CODEX_PAGE,
        SettingsSection.DSH_PAGE, SettingsSection.PET_EDIT, SettingsSection.LANGUAGE_TEXTS)
    return SettingsSection.entries.filter { access.allows(it) && (includeDefaults || it !in parameterized) }
}
