# 8.alpha · One choice at a time

[Phase 8](../08-settings.md) · [Design rules](design.md) · [Personal settings](personal.md) · [Progress](../PROGRESS.md)

**Core idea:** The first tap should be obvious. Changing a chat font shows **Custom fonts** immediately; choosing a target shows one concise preview and compatible options — never a confusing fake conversation, four stacked samples, or hidden Import menus.

## Appearance (`APPEARANCE`)

Opens with two title-only cards — no hero mockup, welcome artwork, selector, or enabled-state subtitles:

1. **Card 1:** Theme & colors (`THEMES`), Text size (`TEXT_SIZE`), Custom fonts (`CUSTOM_FONTS`), Glass & motion (`GLASS_MOTION`)
2. **Card 2:** Pets (`PETS`)

Files: [AppearancePage.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/AppearancePage.kt), [ThemesPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/ThemesPage.kt), [TextSizePage.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/TextSizePage.kt), [CustomFontsPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/CustomFontsPage.kt), [GlassMotionPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/GlassMotionPage.kt), [GlassPreview.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/GlassPreview.kt).

- **Theme & colors:** Paired Light/Dark landscape choices + System, swatches, Monet toggle, conditional palette/accent/pure black. Shared state with [ThemeGallery.kt](../../../app/src/main/java/ai/intelli/ui/settings/ThemeGallery.kt) and [ThemeQuickPanel.kt](../../../app/src/main/java/ai/intelli/ui/settings/ThemeQuickPanel.kt).
- **Text size:** Single in-card **App / Chat** selector, bounded Preview, smooth rounded slider (`6 dp` track, `20 dp` thumb, `48 dp` lane, `100%` tick, `A`/`A` 1% buttons):
  - **App (`75–130%`):** Reset & Apply (indicates restart); preserves draft across target switches/rotation.
  - **Chat (`75–160%`):** Presets `85 / 100 / 115 / 130 / 150%` + Custom; commits on release/preset tap (no Apply needed).
- **Custom fonts:** Single target selector (**App / Chat / Terminal / Code editor**, `2×2` on narrow widths, single column at huge text), one real Preview, compatible checked families rendered in their own face, and a separate **Files** card (`Import`/`Replace`, conditional `Remove imported font`). Follows `~/.termux/font.ttf` semantics for Terminal.
- **Glass & motion:** Preview card with overlapping theme bands + explicit **Try menu** button; controls for **Glass effects** (`chat_effects`), **Blur strength** (`Light`/`Standard`/`Strong`, hidden when off), and independent **Menu expansion** (`menu_motion`). See fallback matrix in [02-glass-and-interactions.md](../02-glass-and-interactions.md).
- **Welcome artwork:** Retired — empty chats show clean prompt, agent picker, and recent projects.

## Pets inside Appearance

Files: [PetDestination.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/PetDestination.kt), `PetCollection.kt`, `PetDetails.kt`, `AddPetPage.kt`, [PetStoreScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/PetStoreScreen.kt), `PetBehavior.kt`, `SettingsPetSample.kt`.

- `PETS`: compact current-pet card (`Show pet`, conditional `Show now`, `Customize`) + two title-only cards (`My pets` / `Add a pet` / `Pet store`, and `Behavior` / `Outside the app` / `Power`). Default pet store points to `spidertox/Intelli-pets`.
- `MY_PETS` & `PET_EDIT`: unified thumbnails, selected check, `Try action` buttons (`speech`/`tap`/`work`/`mood`), pack look & state-animation mappings, export, confirmed delete.
- `PET_ADD`: `Import pack`, `Create with AI` (draft only on explicit **Start chat**), `Pet store`.
- `PET_STORE`: `All`/`Installed`/`Updates`, source filter, Sources sheet, lazy thumbnails, offline local access preserved.
- `PET_BEHAVIOR`: selector for `Size & visibility`, `Activity`, `Speech & feedback` + scoped Reset confirmation.
- `PET_OUTSIDE` & `PET_POWER`: overlay status/permission handoff + checked power presets with stillness/FPS timeline.

## Chat & navigation (`CHAT_NAVIGATION`)

Opens with three title-only cards + compact inert layout diagram below:
- **Messages:** Message details (`MESSAGE_DETAILS`), Agent steps (`AGENT_STEPS`), Links (`CHAT_LINKS`), Math & diagrams (`STEM_RENDERING`), Message queue (`MESSAGE_QUEUE`)
- **Layout:** Header shortcuts (`CHAT_HEADER`), Agent picker (`AGENT_PICKER`), Sidebar (`CHAT_SIDEBAR`), Jump to bottom (`CHAT_JUMP`), Navigation pills (`FLOATING_PILLS`)
- **Shortcuts:** Text size (opens Chat), Notifications & alerts (`NOTIFICATIONS`), Custom commands (`SLASH_COMMANDS`)

Key rules:
- **Message details:** single card (`Show message stats` + conditional `Show reply cost`).
- **Agent steps:** `3` synthetic steps folding dynamically at `0–6` threshold + local **Try expanding**.
- **Links:** inert domain → destination preview (`Ask` / `In app` / `External browser`).
- **Math & diagrams ([StemRenderingScreen.kt](../../../app/src/main/java/ai/intelli/ui/settings/StemRenderingScreen.kt)):** built-in vs bundle-dependent groups, separate **Offline bundle**, **Agent instructions**, and **Syntax & examples** pages.
- **Message queue ([MessageQueueSettings.kt](../../../app/src/main/java/ai/intelli/ui/settings/chat/MessageQueueSettings.kt)):** enable, auto-delivery & `0–10 s` delay, persistence & pause on error/stop.
- **Header shortcuts ([ChatHeaderIconsCard.kt](../../../app/src/main/java/ai/intelli/ui/settings/chat/ChatHeaderIconsCard.kt)):** `More` pinned at end, real width-aware overflow preview, drag + accessible Move up/down.
- **Agent picker:** `Compact` vs `Row` visual choices.
- **Sidebar:** Filter icons (`color`/`monochrome`) and Session markers (`hidden`/`name`/`mono`/`color`) — independent from New Chat icon color mode (`v2.0.18-beta.5`).
- **Jump to bottom ([JumpButtonPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/chat/JumpButtonPage.kt)):** physical Left/Center/Right (even in RTL), side/bottom gaps (`0–48 dp`, `2 dp` step), opacities (`50–100%` / `25–100%`), fade delay (`Never`, `0.5–10 s`), local **Try fade**.
- **Navigation pills ([PillPages.kt](../../../app/src/main/java/ai/intelli/ui/settings/chat/PillPages.kt), [SwitcherOverviewSettings.kt](../../../app/src/main/java/ai/intelli/ui/settings/SwitcherOverviewSettings.kt)):** 4 focused pages (`PILL_HANDLE`, `PILL_PAGES`, `PILL_OVERVIEW`, `PILL_POSITION`) with neutral previews and local drag trial.
