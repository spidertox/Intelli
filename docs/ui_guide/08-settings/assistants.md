# 8.10 · Edith and Teams

[Phase 8](../08-settings.md) · [Previous · Agents & extensions](agents.md) · [Next · Data, app & support](system.md)

## 8.10a · Edith (`EDITH`)

File: [EdithSettingsScreen.kt](../../../app/src/main/java/ai/intelli/ui/edith/EdithSettingsScreen.kt).

Overview starts with an **inert** orb (zero microphone access) and current state text. Master switch and floating voice button remain distinct.

| Group | Routes (`SettingsSection`) | Focus |
| --- | --- | --- |
| Start here | `EDITH_AGENT`, `EDITH_SETUP`, `EDITH_PERSONALITY` | Backend/model, tool+mic+skill readiness, grammatical voice & personal instructions |
| Talk | `EDITH_WAKE`, `EDITH_LISTEN` (`EDITH_SEND`, `EDITH_FOLLOW_UP`, `EDITH_INTERRUPTIONS`, `EDITH_RECOGNITION`, `EDITH_SHORTCUTS`), `EDITH_VOICE` (`EDITH_ENGINE`, `EDITH_DELIVERY`) | Wake triggers, pause/send timeline, interruptions, speech recognition, voice shortcuts, TTS engine & speed |
| Work | `EDITH_TASKS` (`EDITH_RESULTS`, `EDITH_ANNOUNCEMENTS`, `EDITH_COMMAND_CENTER`), `EDITH_APPROVALS` | Task completion handling, spoken updates, autopilot limits, explicit approval policy |
| Experience | `EDITH_SCREEN` (`EDITH_CONVERSATION`, `EDITH_OUTSIDE`, `EDITH_AVATAR`), `EDITH_CHAT` (`EDITH_VISIBILITY`, `EDITH_CONTEXT`, `EDITH_FRESH`) | Keep-awake/orb/overlay/custom avatar strip, chat-list visibility, Edith memory, fresh-chat thresholds |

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
