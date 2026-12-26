# Phase 6 · Conversation sidebar

[Plan](README.md) · [Previous · Composer](05-composer.md) · [Next · Verification](07-verification.md)

**Goal:** A solid Material modal drawer over a stationary full-width chat. Selecting a session dismisses it immediately. Opaque header and bottom search dock frame a clean list where the active chat stands out even in **Titles only** mode.

Core files: [ChatHistoryDrawer.kt](../../app/src/main/java/ai/intelli/ui/drawer/ChatHistoryDrawer.kt), [ChatHistoryFilters.kt](../../app/src/main/java/ai/intelli/ui/drawer/ChatHistoryFilters.kt), [HistoryChrome.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistoryChrome.kt), [HistoryListState.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistoryListState.kt), [HistoryPane.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistoryPane.kt), [HistoryRows.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistoryRows.kt), [HistorySearchCore.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistorySearchCore.kt), [HistorySearchDialog.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistorySearchDialog.kt), [HistorySnapshot.kt](../../app/src/main/java/ai/intelli/ui/drawer/HistorySnapshot.kt), and [HistorySettingsTransition.kt](../../app/src/main/java/ai/intelli/ui/chat/HistorySettingsTransition.kt).

## 1. Drawer mechanism & performance

- Use `ModalNavigationDrawer` / `ModalDrawerSheet` at `82%` width with `24 dp` rounded end corners over a **stationary** chat.
- Keep the history pane, header, search dock, and menus **solid** (never sample chat blur behind history).
- Close immediately (snap) on chat switch, New chat, and forks; use Material drag/fling/settling for swipe open/close.
- Gear opens Settings with an opaque push moving the open drawer container a quarter width opposite and dimming up to `15%`; preserve drawer scroll position and filters on return.
- Prepare sorting, workspace grouping, filters, and Teams DB reads off the UI thread. Reuse unchanged snapshots when reopening the drawer on the same day.
- Suspend hidden shimmer and touch targets while closed. Keep covered content out of TalkBack when overlays or artifacts drawers open.

## 2. Layout & visual hierarchy

| Region | Layout specification |
| --- | --- |
| Header | Safe top inset, `56 dp` row, `16 dp` side padding, Intelli label at start, `New chat` outlined icon in solid `40 dp` circle (`48 dp` target) at end |
| Shortcuts | `12 dp` side margin, `16 dp` corners, `48 dp` rows, `22 dp` icons, `13 dp` icon-to-label gap |
| Filters | Text dropdowns: **All chats** (agents, Jarvis, Teams, grouping, archive) and **All projects** (workspace folder). Scroll with sessions. |
| Sessions | Pinned first, then date sections or collapsible workspace groups; nested subagents preserved |
| Bottom dock | Solid `44 dp` search capsule + compact action buttons (Settings, overflow incl. Exit App) above safe bottom inset |

Colors & spacing:
- Pane fill: `surfaceVariant` (`#F3F3F3` light / `#1C1C1C` dark in classic mode). Raised blocks: `background` (light) / `surfaceContainer` (dark).
- List margin `12 dp`; first section top `18 dp`, later sections `20 dp`, label bottom `6 dp` (`13 sp` Medium).
- Rows: `46 dp` min height, `14 dp` corners, `2 dp` gap, `12 dp` horizontal padding.
- Title: `15.5 sp` Normal (`Medium` when selected). Show **No title** when a stored title is blank (without mutating saved data).
- Active row: raised card color (light) / `9%` white overlay (dark), plus `6 dp` active-run dot independently of marker mode.
- Agent markers default to **Titles only** unless configured otherwise. Sidebar and New Chat row independently support **full-color** or **monochrome** agent icons (`v2.0.18-beta.5`).
- Top/bottom `20 dp` opaque surface-color edge fades ramp over `24 dp` of scroll (inactive on short lists).

## 3. Search dock & row actions

- Keep Search collapsed as a button — **never auto-focus** or pop the keyboard on drawer open.
- Expanding Search animates (`damping = 0.88`, `stiffness = 360`) with Clear, Close, result count, and **Advanced Search** (with **Search message contents** on demand).
- Follow keyboard animation inside the sidebar. Closing Search clears the query and restores prior filters and list offset.
- **Long-press row menu:** one haptic, anchored menu (`chatActionGroups`: pin, rename, share, export, shortcut, agent-specific, archive, delete). Near the bottom, open upward and scroll internally; keep focus recovery after delete.

**Exit check:** Open/close during streaming, activate Search mid-list, verify offset restoration on close, test pinned child expansion, long-press the last row and cancel delete, and resize across `840 dp`.
