package ai.intelli.ui.settings

/** Searchable metadata paired with a settings row item ([item]) rendered in MainSettingsMenu. */
data class SearchableSettingsEntry<T>(
    val item: T,
    val title: String,
    val subtitle: String,
    val keywords: List<String> = emptyList()
)

/**
 * Filters [entries] by whitespace-separated tokens in [query] across title, subtitle, and supplemental
 * keywords (case-insensitively). A blank query returns all entries in their original order.
 */
fun <T> filterSettingsEntries(
    entries: List<SearchableSettingsEntry<T>>,
    query: String
): List<T> {
    val tokens = query.trim().lowercase().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return entries.map { it.item }
    return entries.filter { entry ->
        val haystack = buildString {
            append(entry.title).append('\n')
            append(entry.subtitle).append('\n')
            for (keyword in entry.keywords) {
                append(keyword).append(' ')
            }
        }.lowercase()
        tokens.all { token -> haystack.contains(token) }
    }.map { it.item }
}

/** Curated keywords for nested settings topics under each top-level [SettingsSection] key. */
fun settingsKeywordsFor(sectionKey: String): List<String> = SECTION_KEYWORDS[sectionKey].orEmpty()

private val WHITESPACE_REGEX = Regex("\\s+")

private val SECTION_KEYWORDS: Map<String, List<String>> = mapOf(
    "THEMES" to listOf("theme", "wallpaper", "dark", "light", "custom", "colors", "gallery"),
    "LANGUAGE" to listOf("translate", "translation", "locale", "english", "rtl", "ai reply"),
    "APPEARANCE" to listOf("font", "text size", "chat", "header", "switcher", "bubble", "collapsed", "stats", "steps"),
    "PETS" to listOf("pet", "gemmy", "mascot", "avatar"),
    "HOME_SCREEN" to listOf("widget", "shortcut", "pinned", "launcher"),
    "FILE_PICKER" to listOf("documents", "provider", "storage", "saf", "files"),
    "STEM_RENDERING" to listOf("stem", "latex", "katex", "diagrams", "math", "mermaid", "bundle"),
    "SERVERS" to listOf("server", "bridge", "hub", "ssh", "chroot", "ubuntu", "termux", "remote", "url", "port"),
    "CONNECT_PC" to listOf("pc", "desktop", "lan", "remote", "pair", "computer"),
    "AGENTS" to listOf("agent", "memory", "global context", "egm", "enable", "disable", "models"),
    "ANTIGRAVITY" to listOf("agy", "antigravity", "mcp", "oauth", "cli", "cloud", "voice", "skills", "plugins", "commands", "permissions"),
    "CLAUDE" to listOf("claude", "anthropic", "mcp", "plugins", "skills", "memory", "hooks", "providers", "usage"),
    "OPENCODE" to listOf("opencode", "mcp", "providers", "models", "commands", "permissions", "endpoints"),
    "CODEX" to listOf("codex", "openai", "chatgpt", "mcp", "plugins", "skills", "sandbox", "usage"),
    "ACP" to listOf("acp", "agent client protocol", "profiles"),
    "LOCAL" to listOf("local", "on-device", "gguf", "llama", "offline", "gpu", "cpu"),
    "JARVIS" to listOf("jarvis", "voice", "wake", "Wake word", "hands-free", "autopilot", "team"),
    "WEBVIEW_EXTENSIONS" to listOf("extensions", "plugins", "webview", "userscript"),
    "SLASH_COMMANDS" to listOf("slash", "commands", "custom prompts", "/"),
    "PROJECT_CHECKPOINTS" to listOf("checkpoints", "restore", "rewind", "git", "snapshot"),
    "TERMINAL" to listOf("terminal", "ssh", "shell", "font", "cursor", "buffer", "local tools"),
    "GITHUB" to listOf("github", "gh", "git", "repo", "clone", "token"),
    "ADB_CONNECT" to listOf("adb", "shizuku", "root", "wireless debugging", "shell"),
    "ANDROID_AUTOMATION" to listOf("accessibility", "automation", "ui", "tap", "screen"),
    "NETWORK_INTERCEPTOR" to listOf("netcap", "proxy", "mitm", "http", "https", "api", "capture", "mock", "rules", "scripts", "cert"),
    "REA" to listOf("rea", "reverse engineering", "apk", "frida", "jadx", "flutter", "react native"),
    "ANDROID_DEV" to listOf("android", "kotlin", "compose", "flutter", "react native", "sdk", "ndk", "gradle"),
    "TERMUX_SUPPORT" to listOf("termux", "termux-api", "x11", "desktop"),
    "X11_DESKTOP" to listOf("x11", "desktop", "gui", "vnc"),
    "DIAGNOSTICS" to listOf("diagnostics", "hud", "telemetry", "fps", "memory", "network"),
    "BACKUPS" to listOf("backup", "restore", "export", "import", "zip", "rootfs"),
    "DATA_PROTECTION" to listOf("uninstall shield", "device admin", "data", "protection", "security"),
    "UPDATES" to listOf("update", "beta", "ota", "version", "release"),
    "TROUBLESHOOT" to listOf("troubleshoot", "logs", "reset", "repair", "fix"),
    "ABOUT" to listOf("about", "version", "changelog", "what's new", "license", "telemetry", "analytics", "posthog", "privacy", "crash")
)
