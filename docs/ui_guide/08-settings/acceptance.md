# 8.12 · Integration and acceptance

[Phase 8](../08-settings.md) · [Foundation](foundation.md) · [Inventory](inventory.md) · [Progress](../PROGRESS.md)

Use this checklist to validate Settings changes on physical devices. Never mark performance, visual parity, or TalkBack cases passed from code review alone.

## 1. Required sign-off dimensions

| Dimension | What to verify |
| --- | --- |
| Navigation (`N01`–`N18`) | Every case in [navigation.md](navigation.md#required-return-cases-n01n18) passes with both system Back and top-bar Back, in main and floating windows, with inert covered branches |
| Findability | New users locate chat text size, token stats, jump button, agent account/MCP, Wireless ADB, REA output, project restore, `ACP`, and `SupportCoffee` without hints |
| Visual & theme parity | Top, mid-collapse, compact title, overscroll, and push/pop in Light, Dark, Monet, and pure black (`#1B1B1B` cards); zero double gutters, tinted tiles, or text overlap |
| Accessibility | TalkBack one heading/toggle announcement, keyboard/D-pad focus, Escape, RTL mirroring, large text wrapping, accessible Move up/down alternatives to drag |
| Search & gates | Breadcrumbs disambiguate duplicate labels; hidden controls route to prerequisites; `DEVELOPER`, `SUPPORT`, `ACP`, `termuxOnly`, and PC takeover gates match everywhere |
| Resilience | Empty, slow, offline, denied, expired, and rotated states preserve drafts/jobs; previews never trigger side effects (network, mic, root, downloads) |
| Localization | Zero hardcoded UI or TalkBack strings; placeholders/plurals render cleanly; [ProtectedTexts.kt](../../../app/src/main/java/ai/intelli/i18n/ProtectedTexts.kt) confirmations stay intact |
| Release safety | `v2.0.18+` release build stays under Android DEX register limits and R8 `-dontoptimize` / `@Composable` rules |

## 2. Performance cases

Measure on real hardware (note refresh deadline: `16.7 ms` at `60 Hz`, `11.1 ms` at `90 Hz`, `8.3 ms` at `120 Hz`), comparing **basic** vs **glass** on the same build type and thermal state:
- Cold gear tap vs prepared gear tap from history drawer
- Nested push/pop (Appearance, Terminal, Agent provider, Device access, REA)
- Fast Back reversal mid-slide and immediate reopen
- Long synthetic lists (models, tools, language texts) — verify work stays viewport-bounded
- Busy surroundings (streaming reply, active install log, slow quota/offline)
- Search before index finishes → deep jump → double Back
- Repeated deep navigation cycles — confirm no leaked collectors, captures, or stacked Back handlers

## 3. Recording evidence

Log each verified case in [PROGRESS.md](../PROGRESS.md) with device model, OS/API, refresh rate, Intelli version/commit, glass mode, expected vs actual outcome, and pass/fail. Keep untested scenarios explicitly open.
