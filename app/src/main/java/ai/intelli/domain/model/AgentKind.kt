package ai.intelli.domain.model

/** Which coding agent owns a conversation. Fixed when the conversation is created. */
enum class AgentKind {
    AGY,
    CLAUDE,
    OPENCODE,
    CODEX,
    /** On-device models run by the app itself (LiteRT-LM): plain chat, no tools (data/agent/local). */
    LOCAL,
    /** Universal Agent Client Protocol adapter (Gemini CLI, Qwen, Kimi, Goose, Copilot, custom CLIs). */
    ACP
}
