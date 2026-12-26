# Phase 5 · Taller glass composer and footer

[Plan](README.md) · [Previous · Messages](04-messages.md) · [Next · Sidebar](06-sidebar.md)

**Goal:** Keep Intelli's comfortable typing height while matching Miuix glass material, stroke, shadow, bottom fade, and crisp action motion — without ever hiding Stop or covering the latest message.

Core files: [ChatInputBar.kt](../../app/src/main/java/ai/intelli/ui/components/ChatInputBar.kt), [ComposerEditor.kt](../../app/src/main/java/ai/intelli/ui/components/ComposerEditor.kt), [ComposerActions.kt](../../app/src/main/java/ai/intelli/ui/components/ComposerActions.kt), [ComposerAttachments.kt](../../app/src/main/java/ai/intelli/ui/components/ComposerAttachments.kt), [ComposerDetailMenu.kt](../../app/src/main/java/ai/intelli/ui/components/ComposerDetailMenu.kt), [ChatComposerBehavior.kt](../../app/src/main/java/ai/intelli/ui/components/ChatComposerBehavior.kt), [AgentControlMenu.kt](../../app/src/main/java/ai/intelli/ui/components/AgentControlMenu.kt), [QueuedMessagesCard.kt](../../app/src/main/java/ai/intelli/ui/components/QueuedMessagesCard.kt), [AttachmentSelectorBottomSheet.kt](../../app/src/main/java/ai/intelli/ui/components/AttachmentSelectorBottomSheet.kt), [ModelSelectorBottomSheet.kt](../../app/src/main/java/ai/intelli/ui/models/ModelSelectorBottomSheet.kt), [SlashCommandOverlay.kt](../../app/src/main/java/ai/intelli/ui/chat/SlashCommandOverlay.kt), and [AcpChatUi.kt](../../app/src/main/java/ai/intelli/ui/acp/AcpChatUi.kt).

## 1. Outer footer & fade

- Paint the footer backdrop with a vertical surface fade: `0% → transparent`, `26% → 86%`, `55% → 98%`, `100% → 100%` (never a solid horizontal band). Let the glass capsule sample chat content beneath it before drawing the gradient.
- Center within the `820 dp` column: `14 dp` horizontal/top padding, `10 dp` bottom padding + safe bottom inset (consuming IME/navigation bars once).
- Place [QueuedMessagesCard.kt](../../app/src/main/java/ai/intelli/ui/components/QueuedMessagesCard.kt) directly above the capsule with bounded internal scrolling so tall queues never crush the editor.
- Show agent strips (including `ACP` controls), cloud project notices, Teams/Jarvis pills, live call pill, or read-only banner only when applicable.

## 2. Glass input capsule

| Part | Specification |
| --- | --- |
| Shape | `GlassShape(24.dp)`, clipped once; shadow allowed outside clip |
| Glass on | `GlassDefaults.style(isDark)`, `GlassMaterials.puredThinGlass(isDark)`, edge stroke & regular shadow |
| Glass off / basic | `surfaceContainer` with `0.5 dp` outline at `50%` opacity (`#F5F6F8` if light surface == container) |
| Padding | `10 dp` H × `8 dp` V interior; editor inset `6 dp` H × `5 dp` V |
| Typography | `16 / 22 sp` centered, no trim, primary cursor, summary-ink hint |
| Action row | `48 dp` min height; `40 dp` visual boxes, `24 dp` icons, `32 dp` primary circle |

Keep Intelli's taller one-line baseline (`~120 dp` minimum excluding queue/strips/IME) by giving extra height to the editor area while keeping the action row pinned at the bottom. Never inflate font size to fill height.

## 3. Native editing, overlays & attachments

- Keep one mounted `TextFieldState` through blur/theme toggles; drafts, cursor, selection, and IME composition belong to the conversation key.
- Reveal the expand button from line 3 onward; grow through 6 lines, then scroll inside the field. Expanded mode pins actions and restores feed anchor on collapse.
- Rich paste, image keyboard input, file drops, `@` mentions, and [SlashCommandOverlay.kt](../../app/src/main/java/ai/intelli/ui/chat/SlashCommandOverlay.kt) anchor above the measured composer top (slash overlay uses full safe height). Pressing Back closes the topmost overlay first.
- Attachment previews use stable keys, spring insertions, upload progress, error/retry, and removable chips. Guard Send until uploads finish.
- On narrow screens, drop decorative icons first and ellipsize the model label (full name kept in accessibility semantics).

## 4. Pickers & controls

| Trigger | Interaction | Preserved behavior |
| --- | --- | --- |
| Compact new-chat agent picker | Centered anchored dropdown | Status, hold-and-slide, all 7 agents (`ACP` & `DSH` included), Teams, Jarvis |
| Sliders menu | Anchored popup; sub-choices replace menu with Back | Permissions, approvals, mode, effort, context/prompts, binary effort tick |
| `+` attachment | Transform popup (short) / sheet (long) | Sources, permissions, workspace files |
| Model label | Centered searchable glass dropdown (`90%` width, max `480 × 620 dp`, `<= 50%` window / `<= 75%` above IME) | Provider groups, pinned search (keeps keyboard open), selected item near top, quotas/resets, focus restoration on dismiss |
| Voice / dictation / call | Mode-specific indicator & timer | Active-agent capability checks, pause/resume/cancel/send |

## 5. Action states & transitions

- **Empty:** enabled voice action or muted Send.
- **Ready:** normal Send; keep draft and explain failure if offline/account/upload blocks send.
- **Running:** keep **Stop** and **Queue** distinctly visible and labeled with warning tint for interrupting actions.
- **Recording:** primary rim when active, error rim on cancel (`0.5 → 1 dp` over `160 ms`, color `180 ms`, hint `150 ms`). Preserve draft on cancel.
- **Primary glyph swap:** `0.72 → 1.0` scale over `160 ms` (`130 ms` fade-in); exit `110 ms` (`90 ms` fade-out); honor reduced motion.

**Exit check:** Measure one-line capsule height, type 3/6/20 lines, rotate while expanded, paste an image, search models and dismiss without losing draft selection, record/cancel voice, send offline, and queue during streaming.
