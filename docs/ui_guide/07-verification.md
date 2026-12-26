# Phase 7 · Verification checklist

[Plan](README.md) · [Previous · Sidebar](06-sidebar.md) · [Next · Settings redesign](08-settings.md)

**Status:** Source implementation is shipped on `main` (`v2.0.18-beta.4` / `beta.5`); physical-device parity, multi-API fallback runs, and performance traces remain open in [PROGRESS.md](PROGRESS.md).

## 1. Controlled device setup

1. Test on a physical Android 14+ device (and if available, API 24–32 for fallback + API 33 for first live shader path).
2. Record device model, OS/API level, refresh rate (`60`/`90`/`120 Hz`), window size, DPI, locale, system font scale, animation scale, keyboard, navigation mode, and Intelli build version.
3. Start at `100%` app and chat text scales, Monet **off**, classic Light then Dark, **blur off** first, then **blur on**.
4. Use synthetic conversations only — never include private chats, account tokens, or IDs in captures/logs.

## 2. Functional & visual matrix

| Area | Interaction | Expected result |
| --- | --- | --- |
| Empty / auth / offline | Switch agents (incl. `ACP`, `DSH`, `LOCAL`) and open project picker | Correct banner/action; zero overlap with picker or editor |
| Header & shortcuts | Long title/project, cloud/outside workspace, tap dot & title long-press | Optical centering, ellipsis, distinct semantics, eligible shortcuts only |
| Basic-mode header | Scroll messages under header with blur **off** (Light & Dark) | Title & project stay fully legible with no text bleed-through |
| Markdown & scripts | H1–H6, prose, lists, quotes, tables, emoji, combining marks, RTL | Clean wrapping, proper gaps, no broken grapheme clusters or mirrored code |
| Code, diffs & tools | Stream & expand large outputs; horizontal scroll | Stable keys, lazy preview expansion, no drawer swipe steal |
| Approvals / errors | Fold nearby steps, answer prompt, inspect error card | Pending decisions stay visible; classified error details & retry work once |
| Rich content | Images, video, math, Mermaid, STEM bundles, interactive pages | Clean margins, opaque fallback if unsamplable, no duplicate players |
| Drafts & composer | `1`, `3`, `6`, `20` lines; toggle IME; expand/collapse; switch chats | Taller baseline preserved; cursor/selection/draft tied to right chat |
| Queue, voice & attachments | Paste image, failed upload, offline send, record/cancel, queue while running | No lost draft, orphaned upload, hidden Stop, or double send |
| Model & effort pickers | Short (`<= 8`) vs large (`9+`/`100`) model lists, search, dismiss | Pinned search, keyboard stays open, typing replaces selection cleanly on return |
| Sidebar | Swipe open, tap Search mid-list, filter, clear, close, long-press last row | Solid drawer, zero auto-focus, offset restored, instant close on chat switch |
| Long history | Load older pages via [WindowedChatFeed.kt](../../app/src/main/java/ai/intelli/ui/chat/WindowedChatFeed.kt), jump to prompt/latest | Zero reparse of unchanged history, no anchor jumps |

## 3. Configuration, migration & Intelli-specific checks

- [ ] Classic Light/Dark/System switching live with drawer/popup/code block visible.
- [ ] All 10 Monet styles × System/8 accents; pure black applies only to dark Monet.
- [ ] Independent app font scale, chat font scale, and Android font scale (zero double-scaling).
- [ ] Custom fonts for App, Chat, Terminal, and Code editor (including replace/remove & picker cancel).
- [ ] Glass toggle live while streaming, with keyboard up, and with menu open.
- [ ] TalkBack, D-pad, Escape, reduced animations (`0x`), haptics off, split-screen across `600`/`840 dp`, landscape cutouts, floating chat.
- [ ] **Intelli-only:**
  - [ ] `ACP` settings, chat controls, and status dot.
  - [ ] `SupportCoffee` (`SettingsSection.SUPPORT`) below `About & help`, UPI QR scannability, monthly idle-only reminder gating.
  - [ ] `PostHog` opt-out toggle in [AboutHelp.kt](../../app/src/main/java/ai/intelli/ui/settings/system/AboutHelp.kt) and masking in sensitive editors.
  - [ ] `AgentUpdateSettings` + `BetaUpdates` toggle + `Codex` OpenSSL refresh & paginated plugin catalog.
  - [ ] `Intelli-pets` pack loading and preview controls.
  - [ ] Release build cold launch check (confirms `ChatScreen` 255-register decomposition and R8 keep rules).

## 4. Automated tests & performance checks

Existing unit tests in repo:
- [EtaAppearanceTest.kt](../../app/src/test/java/ai/intelli/theme/EtaAppearanceTest.kt) — classic roles & migration
- [EtaPaletteTest.kt](../../app/src/test/java/ai/intelli/theme/EtaPaletteTest.kt) — Monet palette & accent matrix

Performance runs (3 trials each, comparing **basic** vs **glass** on the same device and thermal state) using [ChatPerf.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatPerf.kt):
- Cold open vs warm chat switch
- `30 s` live stream while scrolling/typing
- `3` long flings with expanded tool cards
- `10` drawer open/close cycles and `10` More menu open/dismiss cycles
- Confirm zero blur/capture work when glass is off and no retained capture after menus close

Record device, build, mode, expected vs actual, and pass/fail in [PROGRESS.md](PROGRESS.md). Leave untested hardware rows marked open.
