# Phase 3 · Chat frame, header and navigation

[Plan](README.md) · [Previous · Glass & interactions](02-glass-and-interactions.md) · [Next · Messages](04-messages.md)

**Goal:** A full-height conversation scrolls cleanly under floating controls. The title stays centered as it updates, and project + agent status sit cleanly beneath it while model selection stays in the composer.

Core files: [ChatScreen.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatScreen.kt), [ChatFrame.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatFrame.kt), [ChatFrameMetrics.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatFrameMetrics.kt), [ChatHeader.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatHeader.kt), [ChatHeaderFrame.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatHeaderFrame.kt), [ChatJumpButton.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatJumpButton.kt), [ActiveWork.kt](../../app/src/main/java/ai/intelli/ui/chat/ActiveWork.kt), [AgentBrand.kt](../../app/src/main/java/ai/intelli/ui/components/AgentBrand.kt), and [FeedSelectionLayer.kt](../../app/src/main/java/ai/intelli/ui/components/feedselect/FeedSelectionLayer.kt).

## 1. Layering & padding order

```text
┌──────────────────────────────────────────┐
│  (≡)            Fix build          (⋮)   │
│              ● my-project ⌄              │
│             fading top edge              │
│                                          │
│                        user prompt ╮     │
│                                          │
│   Assistant answer                       │
│   › 3 tools                              │
│   Copy · Read · …                        │
│                                          │
│                   (↓)                    │
│   [agent controls · effort · queue]      │
│   ╭──────────────────────────────────╮   │
│   │ Write a message…                 │   │
│   │                                  │   │
│   │ +  model · quota         mic   ↑ │   │
│   ╰──────────────────────────────────╯   │
└──────────────────────────────────────────┘
```

1. **Draw order:** opaque canvas → full-height scrolling feed (with single [FeedSelectionLayer.kt](../../app/src/main/java/ai/intelli/ui/components/feedselect/FeedSelectionLayer.kt)) → edge fades → jump & prompt controls → floating header & footer → anchored menus → modal sheets/dialogs.
2. **Content padding (never squeeze the feed):**
   - Top: measured header (including status bar inset) + `10 dp`
   - Bottom: total occupied footer height + `14 dp`
   - Wide screens: center content with `max(0, (paneWidth - 820 dp) / 2)` per side while backgrounds remain edge to edge
   - Count cutouts, navigation bars, and IME once (use destination keyboard inset so composer and feed move in one step).
3. **Dynamic footer measurement:** include optional queue, attachments, live call pill, project/agent strips, and editor height when updating jump button, slash/mention anchors, and selection handles. Never feed list size back into footer measurement.
4. **Tail following:** auto-follow on height change only when already following the tail; otherwise keep the visible message key and offset intact. Treat messages hidden behind the composer as obscured.
5. **Touch zones:** block taps through solid bar regions; allow drags over fading edges to scroll; keep horizontal code scrolling and text selection separate from the drawer swipe.

## 2. Three-slot floating header

| Slot | Geometry & behavior |
| --- | --- |
| Frame | Safe top inset + `60 dp` row, `12 dp` horizontal padding + side cutouts, progressive glass band (or legible opaque gradient with blur off) |
| Start | `40 dp` circular button, `24 dp` icon, `48 dp` touch target — Menu icon, or Back inside nested/subagent conversations |
| Center | `8 dp` clearance each side; Title `15.5 / 19 sp` SemiBold, `1 dp` gap, Project/status row `11.5 / 14 sp` |
| End | `More` last; at most one direct shortcut before it (default: `New chat` with `22 dp` outlined icon); `40 dp` circles / `48 dp` touch slots |

- Measure both sides and reserve the larger width on both ends so the title stays optically centered.
- Keep one line per label with end ellipsis; collapse surplus shortcuts into `More` before shrinking text.
- Subtitle row: `11 dp` leading slot (`AgentStatusDot`), `4 dp` gap, label up to `168 dp`, `13 dp` chevron when selectable.
- **Before first message:** tapping the project opens [ProjectPickerBottomSheet.kt](../../app/src/main/java/ai/intelli/ui/components/ProjectPickerBottomSheet.kt); tapping the status dot opens agent status.
- **Active chat:** never silently move an active chat to another project; open status/screen-awake info where available.
- **Title long-press:** preserves **Add to home screen** when eligible.

## 3. Navigation, shortcuts & special states

- **Default shortcuts:** [AuthPreferences.kt](../../app/src/main/java/ai/intelli/data/preferences/AuthPreferences.kt) defaults absent/legacy More-only lists to `New chat`. Custom orders and explicit empty lists are preserved. Put remaining eligible shortcuts inside `More` in saved order; include `New chat` in `More` only when absent from the header.
- **Empty / New chat:** Keep prompt, compact/row agent picker (including `ACP` and `DSH`), and recent projects centered inside a `620 dp` max width (compact layout below `420 dp` available height). Avoid flashing empty state over restored messages.
- **Read-only & floating chat:** Replace composer height with the read-only bar; keep minimize & full-screen actions inside [FloatingChatActivity.kt](../../app/src/main/java/ai/intelli/ui/bubble/FloatingChatActivity.kt). During expanded composer editing, hide the header while keeping list state alive.
- **Return to latest (`ChatJumpButton`):** Default `40 dp` glass circle, `18 dp` arrow, `8 dp` above measured footer. Opacity animates `160 ms` in / `100 ms` out; scale `0.84 → 1.0` over `180 ms` in / `120 ms` out. Works alongside [PromptNavigator.kt](../../app/src/main/java/ai/intelli/ui/chat/PromptNavigator.kt).

**Exit check:** Scroll from the first message to the last under both bars; verify neither requires a drag to read at rest. Test project picker, status dot, More menu, subagent Back, keyboard open while reading history, and live streaming.
