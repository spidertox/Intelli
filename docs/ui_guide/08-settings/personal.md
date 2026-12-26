# 8.3–8.4 · Personal settings

[Phase 8](../08-settings.md) · [Shared shell](foundation.md) · [8.alpha details](alpha.md) · [Next · Device tools](setup.md)

## 8.3 · Appearance (`APPEARANCE`)

Follows [8.alpha](alpha.md#appearance-appearance) and [design rules](design.md): opens with two title-only cards — **Theme & colors / Text size / Custom fonts / Glass & motion** and **Pets**. No conversation mockup, welcome artwork, or subtitles.

- **Theme & colors** (`THEMES`): System/Light/Dark landscapes, swatches, Monet + conditional palette/accent/pure black.
- **Text size** (`TEXT_SIZE`): App (`75–130%`, Reset + Apply) or Chat (`75–160%`, presets + live preview, commits on release).
- **Custom fonts** (`CUSTOM_FONTS`): App / Chat / Terminal / Code editor selector, one real sample, checked compatible faces, separate Files card.
- **Glass & motion** (`GLASS_MOTION`): global glass switch, `Light`/`Standard`/`Strong` strength, independent menu expansion, local **Try menu**.
- **Pets** (`PETS`): compact active pet card + `My pets` (`MY_PETS`), `Add a pet` (`PET_ADD`), `Pet store` (`PET_STORE` — `spidertox/Intelli-pets`), `Behavior` (`PET_BEHAVIOR`), `Outside the app` (`PET_OUTSIDE`), `Power` (`PET_POWER`).

## 8.4 · Chat, navigation, notifications, language & home screen

### Chat & navigation (`CHAT_NAVIGATION`)
- **Messages:** `MESSAGE_DETAILS`, `AGENT_STEPS`, `CHAT_LINKS`, `STEM_RENDERING` (`STEM_BUNDLE`, `STEM_INSTRUCTIONS`), `MESSAGE_QUEUE`, `READ_ALOUD`.
- **Layout:** `CHAT_HEADER`, `AGENT_PICKER`, `CHAT_SIDEBAR`, `CHAT_JUMP`, `FLOATING_PILLS` (`PILL_HANDLE`, `PILL_PAGES`, `PILL_OVERVIEW`, `PILL_POSITION`), `BOTTOM_NAVIGATION`.
- **Shortcuts:** `TEXT_SIZE` (Chat), `NOTIFICATIONS`, `SLASH_COMMANDS`.

### Notifications (`NOTIFICATIONS`)
Files: [NotificationsPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/notifications/NotificationsPage.kt), [ChatAlertsSettings.kt](../../../app/src/main/java/ai/intelli/ui/attention/ChatAlertsSettings.kt).
- Inert sample “Waiting for you” banner (never dispatches a real notification).
- Groups: **Chat events** (master, Needs you, Finished, OS-disabled handoff), **Presentation** (banner, sound, pop-up + Android channel status), **Vibration** (finished & attention patterns), **Also manage** (links to `TEAMS_NOTIFICATIONS` and `JARVIS_ANNOUNCEMENTS`).

### Battery (`BATTERY`)
File: [BatteryPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/BatteryPage.kt) — sits in Personalize on Intelli's Settings Home for background execution & battery optimization guidance.

### Language (`LANGUAGE`)
Files: [LanguageScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/LanguageScreen.kt), [LanguageTextsScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/language/LanguageTextsScreen.kt).
- Opens directly on installed languages (native name, direction, progress, selection; hide codes from list views).
- Card 2: **Download more languages** (`LANGUAGE_STORE`) and **Create or import** (`LANGUAGE_CREATE`).
- Card 3: **AI replies** (agent default, app language, or custom).
- `LANGUAGE_TEXTS`: preserves language ID, query, `missing`/`outdated`/`translated`/`all` filter, placeholder warnings, per-entry save feedback, and list offset.

### Home screen (`HOME_SCREEN`)
- `HOME_WIDGETS` & `HOME_LOOK`: miniature widget preview, solid/glass/clear background, hide chat names.
- `HOME_CHATS` & `HOME_MENU`: chat shortcuts & long-press app-icon menu slots.
- `HOME_SCRIPTS`: pick script, foreground/background behavior, add/remove shortcut (distinct from deleting file).
- `HOME_TERMINAL`: separate launcher icon appearance & preview.
- `HOME_SECURITY`: link-key rotation with explicit warning & confirmation.
