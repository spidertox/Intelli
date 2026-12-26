package ai.intelli.ui.settings

import ai.intelli.BuildConfig
import ai.intelli.domain.model.AgentKind
import ai.intelli.i18n.L

/** Shared by the Agents directory and the chat controls shortcut. */
internal val AgentKind.settingsSection: SettingsSection
    get() = when (this) {
        AgentKind.AGY -> SettingsSection.ANTIGRAVITY
        AgentKind.CLAUDE -> SettingsSection.CLAUDE
        AgentKind.OPENCODE -> SettingsSection.OPENCODE
        AgentKind.CODEX -> SettingsSection.CODEX
        AgentKind.DSH -> SettingsSection.DSH
        AgentKind.ACP -> SettingsSection.ACP
        AgentKind.LOCAL -> SettingsSection.LOCAL
    }

/**
 * The Settings pages. A new entry is found by Settings search on its own (title and subtitle). A new ROW on any page is
 * found only when tagged where it is written: `SearchableSetting(SettingsSection.X, L.a.b.title, hint = …) { Row(…) }` or
 * `Modifier.searchableSetting(…)` (see ui/settings/search/SettingsSearchApi.kt and the top of AGENTS.md).
 */
enum class SettingsSection(private val titleText: () -> String, private val subtitleText: () -> String) {
    MAIN({ L.common.settings }, { L.settings.dialog.configureYourIntelliExperience }),
    CHAT_NAVIGATION({ L.settings.home.chat }, { L.settings.home.chatHint }),
    READ_ALOUD({ L.components.readAloud.readAloud }, { L.speech.chatHint }),
    MESSAGE_DETAILS({ L.settings.personal.messageDetails }, { L.settings.personal.messageDetailsHint }),
    AGENT_STEPS({ L.settings.personal.agentSteps }, { L.settings.personal.agentStepsHint }),
    CHAT_LINKS({ L.settings.personal.chatLinks }, { L.settings.personal.chatLinksHint }),
    AGENT_PICKER({ L.settings.modern.picker }, { L.settings.alpha.pickerHint }),
    CHAT_HEADER({ L.settings.personal.chatHeader }, { L.settings.personal.chatHeaderHint }),
    CHAT_SIDEBAR({ L.settings.personal.chatSidebar }, { L.settings.personal.chatSidebarHint }),
    CHAT_JUMP({ L.settings.dialog.jumpToBottomButton }, { L.settings.dialog.jumpToBottomButtonHint }),
    BOTTOM_NAVIGATION({ L.settings.bottomNav.title }, { L.settings.bottomNav.hint }),
    PILL_HANDLE({ L.settings.personal.pillHandle }, { L.settings.personal.pillHandleHint }),
    PILL_PAGES({ L.settings.dialog.pillGroupPages }, { L.settings.personal.pillPagesHint }),
    PILL_OVERVIEW({ L.settings.personal.pillAction }, { L.settings.personal.pillOverviewHint }),
    PILL_POSITION({ L.settings.personal.pillPosition }, { L.settings.personal.pillPositionHint }),
    LANGUAGE_STORE({ L.settings.language.getMore }, { L.settings.language.getMoreAbout }),
    LANGUAGE_CREATE({ L.settings.personal.languageCreate }, { L.settings.personal.languageCreateHint }),
    HOME_WIDGETS({ L.homescreen.settings.widgets }, { L.homescreen.settings.liveIntelliOnYourHomeScreen }),
    HOME_LOOK({ L.homescreen.settings.widgetLook }, { L.settings.personal.homeLookHint }),
    HOME_CHATS({ L.settings.personal.homeChats }, { L.settings.personal.homeChatsHint }),
    HOME_MENU({ L.homescreen.settings.appIconMenu }, { L.settings.personal.homeMenuHint }),
    HOME_SCRIPTS({ L.settings.personal.homeScripts }, { L.settings.personal.homeScriptsHint }),
    HOME_TERMINAL({ L.settings.personal.homeTerminal }, { L.settings.personal.homeTerminalHint }),
    HOME_SECURITY({ L.settings.personal.homeSecurity }, { L.settings.personal.homeSecurityHint }),
    BATTERY({ L.settings.power.title }, { L.settings.power.hint }),
    NOTIFICATIONS({ L.settings.home.notifications }, { L.settings.home.notificationsHint }),
    CONNECTIONS({ L.cloud.agyCloudUi.connections }, { L.settings.home.connectionsHint }),
    DEVICE_TOOLS({ L.settings.home.device }, { L.settings.home.deviceHint }),
    EXTENSIONS({ L.settings.home.extensions }, { L.settings.home.extensionsHint }),
    DATA_RECOVERY({ L.settings.home.data }, { L.settings.home.dataHint }),
    ABOUT_HELP({ L.settings.home.about }, { L.settings.home.aboutHint }),
    AGENT_SELECTION({ L.settings.home.selection }, { L.settings.home.selectionHint }),
    CHAT_WALLPAPER({ L.settings.chatWallpaper.title }, { L.settings.chatWallpaper.hint }),
    GLASS_MOTION({ L.settings.alpha.glass }, { L.settings.alpha.glassHint }),
    THEMES({ L.settings.eta.colors }, { L.settings.dialog.lightAndDarkModeAndThe }),
    CUSTOM_FONTS({ L.settings.fonts.title }, { L.settings.fonts.hint }),
    TEXT_SIZE({ L.settings.eta.textSize }, { L.settings.eta.textHint }),
    LANGUAGE({ L.common.language }, { L.settings.dialog.theAppsLanguageYourOwnTranslations }),
    /** The texts of one language (which one: language ID). */
    LANGUAGE_TEXTS({ L.settings.dialog.languageTexts }, { L.settings.dialog.everyTextOfTheAppWith }),
    APPEARANCE({ L.settings.dialog.appearance }, { L.settings.dialog.appearanceSubtitle }),
    FLOATING_PILLS({ L.settings.dialog.navigationPills }, { L.settings.dialog.navigationPillsSubtitle }),
    PETS({ L.pets.settings.title }, { L.pets.settings.subtitle }),
    MY_PETS({ L.pets.settings.collection }, { L.pets.settings.editSubtitle }),
    PET_ADD({ L.pets.settings.add }, { L.pets.settings.addHint }),
    PET_BEHAVIOR({ L.pets.settings.behaviour }, { L.pets.settings.behaviorHint }),
    PET_OUTSIDE({ L.pets.settings.outside }, { L.pets.settings.showOutsideSub }),
    PET_POWER({ L.pets.settings.power }, { L.pets.settings.powerSub }),
    /** One pet's page (which one: pet or pack ID). */
    PET_EDIT({ L.pets.settings.editTitle }, { L.pets.settings.editSubtitle }),
    /** Settings → Pets → Pet Store: pets published on GitHub. */
    PET_STORE({ L.pets.store.title }, { L.pets.store.subtitle }),
    HOME_SCREEN({ L.settings.dialog.homeScreen }, { L.settings.dialog.widgetsShortcutsToChatsAndPages }),
    FILE_PICKER({ L.settings.systemPages.filePicker }, { L.settings.dialog.intellisAndUbuntusHomeFoldersIn }),
    STEM_BUNDLE({ L.settings.stemRendering.offlineBundle }, { L.settings.stemRendering.smilesdrawerFunctionPlotJsxgraphMatterJs }),
    STEM_INSTRUCTIONS({ L.settings.alpha.instructions }, { L.settings.stemRendering.globalContextFirstMessageOfEach }),
    STEM_RENDERING({ L.settings.dialog.stemDiagrams }, { L.settings.dialog.chemistryGraphsGeometrySimulations }),
    SERVERS({ L.settings.dialog.whereAgentsRun }, { L.settings.dialog.thisPhoneIntelliOrUbuntuChroot }),
    SERVER_ADDRESSES({ L.settings.connections.addresses }, { L.settings.connections.serverInfo }),
    SERVER_SSH({ L.settings.serversSettings.sshAccess }, { L.settings.connections.sshInfo }),
    SERVER_CONTROL({ L.settings.connections.control }, { L.settings.connections.controlInfo }),
    SERVER_FORWARDS({ L.settings.connections.forwards }, { L.settings.connections.forwardInfo }),
    SERVER_SECURITY({ L.settings.connections.security }, { L.settings.connections.securityInfo }),
    SERVER_PATHS({ L.settings.connections.paths }, { L.settings.connections.pathsInfo }),
    UBUNTU_SESSION({ L.settings.connections.session }, { L.settings.connections.sessionInfo }),
    UBUNTU_STORAGE({ L.settings.connections.storage }, { L.settings.connections.storageInfo }),
    UBUNTU_NETWORK({ L.settings.connections.network }, { L.settings.connections.networkInfo }),
    UBUNTU_PACKAGES({ L.settings.connections.packages }, { L.settings.connections.packagesInfo }),
    UBUNTU_BACKUP({ L.settings.connections.ubuntuBackup }, { L.settings.connections.backupInfo }),
    UBUNTU_MAINTENANCE({ L.settings.connections.maintenance }, { L.settings.connections.maintenanceInfo }),
    GITHUB_ACCOUNT({ L.settings.connections.account }, { L.settings.connections.accountInfo }),
    GITHUB_IDENTITY({ L.settings.connections.identity }, { L.settings.connections.identityInfo }),
    GITHUB_REPOS({ L.settings.connections.repos }, { L.settings.connections.repoInfo }),
    GITLAB_ACCOUNT({ L.settings.connections.gitlabAccount }, { L.settings.connections.gitlabAccountInfo }),
    GITLAB_IDENTITY({ L.settings.connections.identity }, { L.settings.connections.identityInfo }),
    GITLAB_REPOS({ L.settings.connections.repos }, { L.settings.connections.repoInfo }),
    APP_RESET({ L.settings.connections.reset }, { L.settings.connections.resetInfo }),
    CONNECT_PC({ L.settings.dialog.connectToPc }, { L.settings.dialog.useTheAgentsOnYourPc }),
    AGENT_TOOLS({ L.settings.extensions.agentTools }, { L.settings.extensions.agentHint }),
    PLUGIN_REPOSITORIES({ L.settings.webViewExtensions.repositories }, { L.settings.pluginRepositoriesTab.onlyAddRepositoriesYouTrustPlugins }),
    PLUGIN_AUTHORS({ L.settings.extensions.authors }, { L.settings.pluginRepositoriesTab.allPluginDocsAndExamplesAs }),
    WEBVIEW_EXTENSIONS({ L.settings.extensions.appPlugins }, { L.settings.dialog.installAndManagePluginsMcpTools }),
    SLASH_COMMANDS({ L.settings.dialog.slashCommands }, { L.settings.dialog.yourOwnCommandsAndWhatThey }),
    MCP({ L.settings.dialog.mcpServers }, { L.settings.dialog.modelContextProtocolToolsIntegrations }),
    AGY_MCP_CATALOG({ L.settings.cascadeMcpCatalog.cascadeMcpCatalog }, { L.settings.dialog.browseMcpCatalogMarketplace1Click }),
    SKILLS_PLUGINS({ L.common.skills }, { L.settings.skillsAndPlugins.pickSkillsFromAnyRepositoryUpdate }),
    AGY_PLUGINS({ L.common.plugins }, { L.settings.dialog.agentCapabilitiesGooglePluginsAnd }),
    TERMINAL({ L.common.terminal }, { L.settings.dialog.fontCursorAndColorsAndSsh }),
    TERMINAL_CONNECTION({ L.settings.connections.terminal }, { L.settings.dialog.useTerminalViaSsh }),
    TERMINAL_TEXT({ L.settings.terminal.text }, { L.settings.terminal.textHint }),
    TERMINAL_STARTUP({ L.settings.startup.title }, { L.settings.startup.hint }),
    TERMINAL_SESSIONS({ L.settings.terminal.sessions }, { L.settings.terminal.sessionsHint }),
    TERMINAL_KEYBOARD({ L.settings.terminal.keyboard }, { L.settings.terminal.keyboardHint }),
    TERMINAL_KEYS({ L.settings.extraKeys.extraKeysAndShortcuts }, { L.settings.extraKeys.theKeysAboveTheKeyboardAnd }),
    TERMINAL_GESTURES({ L.settings.terminal.gestures }, { L.settings.dialog.withGestureNavigationASwipeFrom }),
    TERMINAL_LINUX({ L.settings.terminal.linux }, { L.settings.dialog.termuxApiAndTheX11Desktop }),
    UBUNTU_CHROOT({ L.common.ubuntuChroot }, { L.settings.dialog.statusMountsSharedFoldersStoragePackages }),
    /** Not a page: shown in place of a Termux-only page while the Ubuntu chroot is the phone's runtime. */
    TERMUX_ONLY({ L.settings.dialog.termuxOnly }, { L.settings.dialog.worksWithTheTermuxEnvironment }),
    BACKUPS({ L.settings.systemPages.backups }, { L.settings.dialog.backUpTheLinuxEnvironmentAgent }),
    DATA_PROTECTION({ L.settings.systemPages.protection }, { L.settings.dialog.uninstallShieldAppInfoClearData }),
    PROJECT_CHECKPOINTS({ L.settings.dialog.projectCheckpoints }, { L.settings.dialog.goBackToBeforeAnyChat }),
    COMMANDS({ L.settings.dialog.commandsPermissions }, { L.settings.dialog.autoRunPolicySandboxModeAnd }),
    ANTIGRAVITY({ L.common.antigravity }, { L.settings.dialog.accountCliMcpServersSkillsPlugins }),
    AGY_ACCOUNT({ L.settings.agents.account }, { L.settings.dialog.googleSignInAgyVersionAnd }),
    AGY_ACCOUNTS({ L.agents.agyAccountsUi.savedAccounts }, { L.settings.dialog.googleSignInAgyVersionAnd }),
    AGY_PROVIDER({ L.agyProvider.title }, { L.agyProvider.hint }),
    AGY_PRIVACY({ L.settings.agents.privacy }, { L.agents.agyHubConnectionCard.intelliTalksToTheAntigravityHub }),
    AGY_RULES({ L.settings.agents.rules }, { L.settings.dialog.explicitAllowDenyAndAskRules }),
    AGY_PROJECTS({ L.settings.agents.projects }, { L.settings.dialog.projectsCanInheritTheGlobalPolicy }),
    AGY_APPROVAL({ L.settings.agents.approval }, { L.settings.dialog.whenYouClickApproveOnA }),
    AGY_CLI({ L.settings.agents.cli }, { L.settings.dialog.googleSignInAgyVersionAnd }),
    AGY_CLOUD({ L.settings.dialog.cloudAgents }, { L.settings.dialog.antigravityChatsOnAGoogleCloud }),
    AGY_VOICE({ L.settings.dialog.voiceCalls }, { L.settings.dialog.theVoiceCallTileAndShortcut }),
    CLAUDE({ L.common.claudeCode }, { L.settings.dialog.accountModelsPermissionsMcpPluginsMemory }),
    /** One Claude Code page (which one: the agent page enum); not a page of its own for Edith. */
    CLAUDE_PAGE({ L.common.claudeCode }, { L.settings.dialog.accountModelsPermissionsMcpPluginsMemory }),
    OPENCODE({ L.drawer.chatHistoryDrawer.opencode }, { L.settings.dialog.cliProvidersCustomOpenaiCompatible }),
    /** One OpenCode page (which one: the agent page enum). */
    OPENCODE_PAGE({ L.drawer.chatHistoryDrawer.opencode }, { L.settings.dialog.cliProvidersEndpointsMcpApprovals }),
    CODEX({ L.common.codex }, { L.settings.dialog.accountCliUsageLimitsPermissionsMcp }),
    /** One Codex page (which one: the agent page enum). */
    CODEX_PAGE({ L.common.codex }, { L.settings.dialog.accountCliUsageLimitsPermissionsMcp }),
    LOCAL_RUNTIME({ L.local.modelsPage.runtime }, { L.local.modelsPage.theGpuIsMuchFasterIf }),
    LOCAL_MODELS({ L.local.modelsPage.models }, { L.local.modelsPage.downloadedModelsShowInTheModel }),
    LOCAL_DEFAULTS({ L.settings.agents.defaults }, { L.local.chatUi.temperatureTopKAndTopP }),
    ACP({ L.settings.dialog.acpAgents }, { L.settings.dialog.acpAgentsSubtitle }),
    LOCAL({ L.common.onDevice }, { L.settings.dialog.modelsOnThisPhonesGpuChat }),
    DSH({ L.common.deepseekHarness }, { L.settings.dialog.installProvidersAndKeysMcpServers }),
    /** One DeepSeek Harness page (which one: the agent page enum). */
    DSH_PAGE({ L.common.deepseekHarness }, { L.settings.dialog.installProvidersAndKeysMcpServers }),
    AGENTS({ L.settings.dialog.agents }, { L.settings.dialog.runAntigravityClaudeCodeOpencodeCodex }),
    ENVIRONMENT({ L.settings.environment.title }, { L.settings.environment.hint }),
    GLOBAL_CONTEXT({ L.settings.dialog.globalContext }, { L.settings.dialog.whatEveryChatIsToldAbout }),
    MESSAGE_QUEUE({ L.queue.title }, { L.queue.subtitle }),
    AGENT_MEMORY({ L.settings.dialog.agentMemoryHistory }, { L.settings.dialog.memoriesEveryAgentKeepsAcrossChats }),
    AGENT_HISTORY({ L.settings.dialog.savedChats }, { L.settings.dialog.theChatHistoryTheAgentsCan }),
    MEMORY_LIST({ L.settings.agents.manage }, { L.settings.agents.management }),
    EGM_SETUP({ L.settings.agents.setup }, { L.settings.egm.downloadsEgmFromGithubTheSkills }),
    EGM_REVIEW({ L.settings.agents.process }, { L.settings.egm.whichOfEgmsReviewerPersonasLook }),
    EGM_REPORTS({ L.settings.agents.reports }, { L.settings.egm.inTheProjectFolderEachTopic }),
    EGM_INSTRUCTIONS({ L.settings.egm.instructions }, { L.settings.egm.whatEachCommandTellsTheAgent }),
    EGM({ L.settings.agents.egm }, { L.settings.dialog.planADesignAndHaveFresh }),
    EDITH_SEND({ L.settings.assistants.send }, { "" }),
    EDITH_FOLLOW_UP({ L.settings.assistants.followUp }, { "" }),
    EDITH_INTERRUPTIONS({ L.settings.assistants.interruptions }, { "" }),
    EDITH_RECOGNITION({ L.settings.assistants.recognition }, { "" }),
    EDITH_SHORTCUTS({ L.edith.settings.voiceShortcuts }, { "" }),
    EDITH_ENGINE({ L.settings.assistants.engine }, { "" }),
    EDITH_DELIVERY({ L.settings.assistants.delivery }, { "" }),
    EDITH_RESULTS({ L.settings.assistants.results }, { "" }),
    EDITH_ANNOUNCEMENTS({ L.settings.assistants.announcements }, { "" }),
    EDITH_COMMAND_CENTER({ L.edith.settings.commandCenter }, { "" }),
    EDITH_CONVERSATION({ L.settings.assistants.conversation }, { "" }),
    EDITH_OUTSIDE({ L.settings.assistants.outside }, { "" }),
    EDITH_AVATAR({ L.edith.settings.customAvatar }, { "" }),
    EDITH_VISIBILITY({ L.settings.assistants.visibility }, { "" }),
    EDITH_CONTEXT({ L.settings.assistants.context }, { "" }),
    EDITH_FRESH({ L.settings.assistants.fresh }, { "" }),
    TEAMS_HISTORY({ L.settings.assistants.history }, { "" }),
    TEAMS_FRESH({ L.teams.settings.freshChats }, { "" }),
    TEAMS_NOTIFICATIONS({ L.teams.settings.notifications }, { "" }),
    TEAMS_BUDGET({ L.settings.assistants.budget }, { "" }),
    TEAMS_KNOWLEDGE({ L.teams.settings.whatMembersKnowAboutYou }, { "" }),
    TEAMS_RULE({ L.settings.assistants.rule }, { "" }),
    TEAMS_CARRY({ L.settings.assistants.carry }, { "" }),
    TEAMS({ L.common.teams }, { L.settings.dialog.aiMembersAndTeamsNotificationsQuiet }),
    EDITH({ L.common.edith }, { L.settings.dialog.handsFreeVoiceControlOfThe }),
    EDITH_AGENT({ L.settings.assistants.agentModel }, { L.settings.dialog.whichAgentAndModelEdithTalks }),
    EDITH_PERSONALITY({ L.edith.settings.personalityYou }, { L.settings.dialog.howEdithSpeaksAndWhatIt }),
    EDITH_SETUP({ L.settings.assistants.setup }, { L.settings.dialog.theEdithMcpServerPermissionsAnd }),
    EDITH_WAKE({ L.settings.assistants.wake }, { L.settings.dialog.buttonWakePhraseHandsFreeMode }),
    EDITH_LISTEN({ L.edith.settings.listeningSending }, { L.settings.dialog.whenYourWordsAreSentSend }),
    EDITH_VOICE({ L.edith.settings.voiceOutput }, { L.settings.dialog.edithVoiceSpeedPitchAndQuiet }),
    EDITH_TASKS({ L.settings.assistants.tasks }, { L.settings.dialog.whatEdithTellsYouAboutTasks }),
    EDITH_APPROVALS({ L.common.approvals }, { L.settings.dialog.approvalsByVoiceAndAppSetting }),
    EDITH_SCREEN({ L.settings.assistants.screen }, { L.settings.dialog.screenOnTheOrbAndWhat }),
    EDITH_CHAT({ L.edith.settings.edithChat }, { L.settings.dialog.liveContextFreshChatsAndEdith }),
    DIAGNOSTICS({ L.settings.dialog.diagnosticsPerformance }, { L.settings.dialog.liveNetworkConnectionsActiveStreams }),
    UTILITIES({ L.settings.dialog.utilities }, { L.settings.dialog.handyDeviceTools }),
    GITHUB({ L.settings.shell.github }, { L.settings.dialog.signInWithTheGithubCli }),
    GITLAB({ L.settings.shell.gitlab }, { L.settings.dialog.signInWithTheGitlabCli }),
    ADB_CONNECT({ L.settings.setup.access }, { L.settings.setup.accessHint }),
    ANDROID_AUTOMATION({ L.settings.dialog.androidAutomation }, { L.settings.dialog.letAiAgentsSeeAndControl }),
    NETWORK_INTERCEPTOR({ L.settings.dialog.networkInterceptor }, { L.settings.dialog.networkInterceptorSubtitle }),
    REA({ L.settings.dialog.reaReverseEngineering }, { L.settings.dialog.letAgentsAnalyzeApksFlutterReact }),
    REA_GROUPS({ L.settings.dialog.reaToolGroups }, { L.settings.dialog.whichReaToolsEachReaMcp }),
    ANDROID_DEV({ L.settings.dialog.androidDevelopment }, { L.settings.dialog.buildKotlinComposeFlutterAndReact }),
    TERMUX_SUPPORT({ L.settings.dialog.termuxSupport }, { L.settings.dialog.termuxApiAndTheX11Desktop }),
    TERMUX_API({ L.settings.shell.termuxApi }, { L.settings.dialog.howTermuxApiCommandsAreHandled }),
    X11_DESKTOP({ L.settings.dialog.x11Desktop }, { L.settings.dialog.linuxDesktopAppsWithTermuxX11 }),
    UPDATES({ L.settings.dialog.updates }, {
        if (BuildConfig.IS_ALPHA) L.settings.updateSettings.backgroundChecks else L.settings.dialog.betaUpdatesAndHowOftenIntelli
    }),
    /** Unlocked by tapping the version in About 7 times (ai.intelli.data.debug.DeveloperOptions). */
    DEVELOPER({ L.settings.developer.title }, { L.settings.developer.subtitle }),
    DEV_LOGS({ L.settings.developer.logsTitle }, { L.settings.developer.logsSubtitle }),
    DEV_RUNTIME({ L.settings.developer.runtimeTitle }, { L.settings.developer.runtimeSubtitle }),
    TROUBLESHOOT({ L.settings.dialog.troubleshoot }, { L.settings.dialog.troubleshootSubtitle }),
    SUPPORT({ L.support.title }, { L.support.subtitle }),
    CHANGELOG({ L.settings.dialog.whatsNew }, { L.settings.dialog.everyIntelliVersionAndWhatChanged }),
    ABOUT({ L.settings.systemPages.appInfo }, { L.settings.dialog.appVersionPackageDetailsAndBridge });
    val title: String get() = titleText()
    val subtitle: String get() = subtitleText()

    /** The Edith section this page shows (Settings → Edith → …), or null. */
    val edithPage: ai.intelli.ui.edith.EdithSettingsPage? get() = when (this) {
        EDITH_SEND -> ai.intelli.ui.edith.EdithSettingsPage.SEND
        EDITH_FOLLOW_UP -> ai.intelli.ui.edith.EdithSettingsPage.FOLLOW_UP
        EDITH_INTERRUPTIONS -> ai.intelli.ui.edith.EdithSettingsPage.INTERRUPTIONS
        EDITH_RECOGNITION -> ai.intelli.ui.edith.EdithSettingsPage.RECOGNITION
        EDITH_SHORTCUTS -> ai.intelli.ui.edith.EdithSettingsPage.SHORTCUTS
        EDITH_ENGINE -> ai.intelli.ui.edith.EdithSettingsPage.ENGINE
        EDITH_DELIVERY -> ai.intelli.ui.edith.EdithSettingsPage.DELIVERY
        EDITH_RESULTS -> ai.intelli.ui.edith.EdithSettingsPage.RESULTS
        EDITH_ANNOUNCEMENTS -> ai.intelli.ui.edith.EdithSettingsPage.ANNOUNCEMENTS
        EDITH_COMMAND_CENTER -> ai.intelli.ui.edith.EdithSettingsPage.COMMAND_CENTER
        EDITH_CONVERSATION -> ai.intelli.ui.edith.EdithSettingsPage.CONVERSATION
        EDITH_OUTSIDE -> ai.intelli.ui.edith.EdithSettingsPage.OUTSIDE
        EDITH_AVATAR -> ai.intelli.ui.edith.EdithSettingsPage.AVATAR
        EDITH_VISIBILITY -> ai.intelli.ui.edith.EdithSettingsPage.VISIBILITY
        EDITH_CONTEXT -> ai.intelli.ui.edith.EdithSettingsPage.CONTEXT
        EDITH_FRESH -> ai.intelli.ui.edith.EdithSettingsPage.FRESH
        EDITH_AGENT -> ai.intelli.ui.edith.EdithSettingsPage.AGENT
        EDITH_PERSONALITY -> ai.intelli.ui.edith.EdithSettingsPage.PERSONALITY
        EDITH_SETUP -> ai.intelli.ui.edith.EdithSettingsPage.SETUP
        EDITH_WAKE -> ai.intelli.ui.edith.EdithSettingsPage.WAKE
        EDITH_LISTEN -> ai.intelli.ui.edith.EdithSettingsPage.LISTEN
        EDITH_VOICE -> ai.intelli.ui.edith.EdithSettingsPage.VOICE
        EDITH_TASKS -> ai.intelli.ui.edith.EdithSettingsPage.TASKS
        EDITH_APPROVALS -> ai.intelli.ui.edith.EdithSettingsPage.APPROVALS
        EDITH_SCREEN -> ai.intelli.ui.edith.EdithSettingsPage.SCREEN
        EDITH_CHAT -> ai.intelli.ui.edith.EdithSettingsPage.CHAT
        else -> null
    }

    /** Canonical parent for breadcrumbs and fallback. MAIN is the root. */
    val parent: SettingsSection get() = parentFor(this == X11_DESKTOP && chrootRunsPhone())

    internal fun parentFor(chroot: Boolean): SettingsSection = when (this) {
        EDITH_SEND, EDITH_FOLLOW_UP, EDITH_INTERRUPTIONS, EDITH_RECOGNITION, EDITH_SHORTCUTS -> EDITH_LISTEN
        EDITH_ENGINE, EDITH_DELIVERY -> EDITH_VOICE
        EDITH_RESULTS, EDITH_ANNOUNCEMENTS, EDITH_COMMAND_CENTER -> EDITH_TASKS
        EDITH_CONVERSATION, EDITH_OUTSIDE, EDITH_AVATAR -> EDITH_SCREEN
        EDITH_VISIBILITY, EDITH_CONTEXT, EDITH_FRESH -> EDITH_CHAT
        TEAMS_HISTORY, TEAMS_FRESH, TEAMS_NOTIFICATIONS, TEAMS_BUDGET, TEAMS_KNOWLEDGE -> TEAMS
        TEAMS_RULE -> TEAMS_FRESH
        TEAMS_CARRY -> TEAMS_RULE
        GLASS_MOTION, CHAT_WALLPAPER, THEMES, TEXT_SIZE, CUSTOM_FONTS, PETS -> APPEARANCE
        READ_ALOUD, MESSAGE_DETAILS, AGENT_STEPS, CHAT_LINKS, AGENT_PICKER, CHAT_HEADER, CHAT_SIDEBAR, CHAT_JUMP -> CHAT_NAVIGATION
        PILL_HANDLE, PILL_PAGES, PILL_OVERVIEW, PILL_POSITION -> FLOATING_PILLS
        LANGUAGE_STORE, LANGUAGE_CREATE -> LANGUAGE
        HOME_WIDGETS, HOME_LOOK, HOME_CHATS, HOME_MENU, HOME_SCRIPTS, HOME_TERMINAL, HOME_SECURITY -> HOME_SCREEN
        STEM_BUNDLE, STEM_INSTRUCTIONS -> STEM_RENDERING
        MESSAGE_QUEUE, STEM_RENDERING, FLOATING_PILLS, BOTTOM_NAVIGATION -> CHAT_NAVIGATION
        ANTIGRAVITY, CLAUDE, OPENCODE, CODEX, DSH, ACP, LOCAL, AGENT_SELECTION -> AGENTS
        SERVERS, CONNECT_PC, GITHUB, GITLAB -> CONNECTIONS
        ADB_CONNECT, ANDROID_AUTOMATION, NETWORK_INTERCEPTOR, REA, ANDROID_DEV -> DEVICE_TOOLS
        WEBVIEW_EXTENSIONS, SLASH_COMMANDS, AGENT_TOOLS -> EXTENSIONS
        PLUGIN_REPOSITORIES -> WEBVIEW_EXTENSIONS
        PLUGIN_AUTHORS -> PLUGIN_REPOSITORIES
        FILE_PICKER, PROJECT_CHECKPOINTS, BACKUPS, DATA_PROTECTION -> DATA_RECOVERY
        ABOUT, UPDATES, TROUBLESHOOT, SUPPORT -> ABOUT_HELP
        TERMINAL_CONNECTION, TERMINAL_TEXT, TERMINAL_STARTUP, TERMINAL_SESSIONS, TERMINAL_KEYBOARD,
        TERMINAL_GESTURES, TERMINAL_LINUX -> TERMINAL
        TERMINAL_KEYS -> TERMINAL_KEYBOARD
        TERMUX_SUPPORT -> TERMINAL_LINUX
        LOCAL_RUNTIME, LOCAL_MODELS, LOCAL_DEFAULTS -> LOCAL
        AGY_RULES, AGY_PROJECTS, AGY_APPROVAL -> COMMANDS
        AGY_ACCOUNT, AGY_ACCOUNTS, AGY_PROVIDER, AGY_PRIVACY, AGY_CLI, AGY_CLOUD, AGY_VOICE, MCP, AGY_MCP_CATALOG, SKILLS_PLUGINS, AGY_PLUGINS, COMMANDS -> ANTIGRAVITY
        CLAUDE_PAGE -> CLAUDE
        OPENCODE_PAGE -> OPENCODE
        CODEX_PAGE -> CODEX
        DSH_PAGE -> DSH
        TERMUX_API -> TERMUX_SUPPORT
        X11_DESKTOP -> if (chroot) TERMINAL_LINUX else TERMUX_SUPPORT
        REA_GROUPS -> REA
        SERVER_ADDRESSES, SERVER_SSH, SERVER_CONTROL, SERVER_FORWARDS, SERVER_SECURITY, SERVER_PATHS, UBUNTU_CHROOT -> SERVERS
        UBUNTU_SESSION, UBUNTU_STORAGE, UBUNTU_NETWORK, UBUNTU_PACKAGES, UBUNTU_BACKUP, UBUNTU_MAINTENANCE -> UBUNTU_CHROOT
        GITHUB_ACCOUNT, GITHUB_IDENTITY, GITHUB_REPOS -> GITHUB
        GITLAB_ACCOUNT, GITLAB_IDENTITY, GITLAB_REPOS -> GITLAB
        APP_RESET -> DATA_RECOVERY
        GLOBAL_CONTEXT, ENVIRONMENT, AGENT_MEMORY, EGM -> AGENTS
        MEMORY_LIST, AGENT_HISTORY -> AGENT_MEMORY
        EGM_SETUP, EGM_REVIEW, EGM_REPORTS, EGM_INSTRUCTIONS -> EGM
        CHANGELOG -> ABOUT_HELP
        LANGUAGE_TEXTS -> LANGUAGE
        PET_EDIT -> MY_PETS
        MY_PETS, PET_STORE, PET_ADD, PET_BEHAVIOR, PET_OUTSIDE, PET_POWER -> PETS
        DIAGNOSTICS, DEV_LOGS, DEV_RUNTIME -> DEVELOPER
        else -> if (edithPage != null) EDITH else MAIN
    }
}

/**
 * Pages that run the Termux environment's own tools (Termux:API, backups). GitHub, GitLab, REA, Android development
 * and the X11 desktop work in the Ubuntu chroot too, so they are not here.
 */
private val termuxOnlySections = setOf(
    SettingsSection.TERMUX_SUPPORT, SettingsSection.TERMUX_API, SettingsSection.BACKUPS
)

/** The Ubuntu chroot is this phone's runtime (not server mode): Termux-only pages show a notice instead. */
private fun chrootRunsPhone(): Boolean =
    !ai.intelli.data.preferences.AuthPreferences.currentRemoteMode && ai.intelli.data.local.chroot.ChrootManager.isActiveNow()

internal val SettingsSection.termuxOnly: Boolean get() = this in termuxOnlySections

/** Canonical breadcrumbs for search. Back follows actual visits. Excludes MAIN. */
internal fun SettingsSection.chain(chroot: Boolean? = null): List<SettingsSection> {
    val path = mutableListOf<SettingsSection>()
    var next = this
    while (next != SettingsSection.MAIN) {
        check(next !in path) { "Cyclic Settings parent at $next" }
        path.add(next)
        next = if (chroot == null) next.parent else next.parentFor(chroot)
    }
    return path.asReversed()
}
