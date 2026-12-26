# 8.10 · Jarvis and Teams

[Phase 8](../08-settings.md) · [Previous · Agents & extensions](agents.md) · [Next · Data, app & support](system.md)

## 8.10a · Jarvis (`JARVIS`)

File: [JarvisSettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/jarvis/JarvisSettingsScreen.kt).

Overview starts with an **inert** orb (zero microphone access) and current state text. Master switch and floating voice button remain distinct.

| Group | Routes (`SettingsSection`) | Focus |
| --- | --- | --- |
| Start here | `JARVIS_AGENT`, `JARVIS_SETUP`, `JARVIS_PERSONALITY` | Backend/model, tool+mic+skill readiness, grammatical voice & personal instructions |
| Talk | `JARVIS_WAKE`, `JARVIS_LISTEN` (`JARVIS_SEND`, `JARVIS_FOLLOW_UP`, `JARVIS_INTERRUPTIONS`, `JARVIS_RECOGNITION`, `JARVIS_SHORTCUTS`), `JARVIS_VOICE` (`JARVIS_ENGINE`, `JARVIS_DELIVERY`) | Wake triggers, pause/send timeline, interruptions, speech recognition, voice shortcuts, TTS engine & speed |
| Work | `JARVIS_TASKS` (`JARVIS_RESULTS`, `JARVIS_ANNOUNCEMENTS`, `JARVIS_COMMAND_CENTER`), `JARVIS_APPROVALS` | Task completion handling, spoken updates, autopilot limits, explicit approval policy |
| Experience | `JARVIS_SCREEN` (`JARVIS_CONVERSATION`, `JARVIS_OUTSIDE`, `JARVIS_AVATAR`), `JARVIS_CHAT` (`JARVIS_VISIBILITY`, `JARVIS_CONTEXT`, `JARVIS_FRESH`) | Keep-awake/orb/overlay/custom avatar strip, chat-list visibility, Jarvis memory, fresh-chat thresholds |

Never trigger microphone, external voice calls, or permission prompts while scrolling or viewing previews.

## 8.10b · Teams (`TEAMS`)

File: [TeamsSettings.kt](../../../app/src/main/java/ai/intelli/ui/teams/TeamsSettings.kt).

Starts with a compact member/task diagram + title-only **Open Teams** row (membership itself is managed inside Teams).

- `TEAMS_HISTORY` — toggle team chats in main history with miniature sidebar preview.
- `TEAMS_FRESH` → `TEAMS_RULE` → `TEAMS_CARRY` — per-model continuation rules (smart idle/token rules, always continue, always fresh) and carry-over summary budget in the same draft.
- `TEAMS_NOTIFICATIONS` — delivery level, DND, overnight quiet hours, waiting-on-user exception, morning summary (links back to `NOTIFICATIONS`).
- `TEAMS_BUDGET` — daily member-work budget & per-member ceiling.
- `TEAMS_KNOWLEDGE` — team notes & explicit copy-from-agent-memory preview (duplicate/no-op safe).
- **Read aloud in Teams:** play button stays visible next to the timestamp because Copy/reactions open on tap.
