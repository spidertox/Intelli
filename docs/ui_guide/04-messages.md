# Phase 4 · Message rendering

[Plan](README.md) · [Previous · Chat frame](03-chat-frame.md) · [Next · Composer](05-composer.md)

**Goal:** Long coding replies read like one clean document — clearly separating user prompt, agent work, open answer, and compact actions — with sharp native text and zero card clutter.

Core files: [ChatFeedCache.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatFeedCache.kt), [WindowedChatFeed.kt](../../app/src/main/java/ai/intelli/ui/chat/WindowedChatFeed.kt), [FeedWindow.kt](../../app/src/main/java/ai/intelli/ui/chat/FeedWindow.kt), [ChatTails.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatTails.kt), [MessageBubble.kt](../../app/src/main/java/ai/intelli/ui/components/MessageBubble.kt), [MarkdownContent.kt](../../app/src/main/java/ai/intelli/ui/components/MarkdownContent.kt), [MarkdownGap.kt](../../app/src/main/java/ai/intelli/ui/components/MarkdownGap.kt), [MarkdownParser.kt](../../app/src/main/java/ai/intelli/ui/components/MarkdownParser.kt), [CodeBlock.kt](../../app/src/main/java/ai/intelli/ui/components/CodeBlock.kt), [DiffHighlight.kt](../../app/src/main/java/ai/intelli/ui/components/DiffHighlight.kt), [AgentToolCallCard.kt](../../app/src/main/java/ai/intelli/ui/components/AgentToolCallCard.kt), [ThinkingAccordion.kt](../../app/src/main/java/ai/intelli/ui/components/ThinkingAccordion.kt), [StepGroupPill.kt](../../app/src/main/java/ai/intelli/ui/chat/StepGroupPill.kt), [TokenUsageDropdown.kt](../../app/src/main/java/ai/intelli/ui/components/TokenUsageDropdown.kt), and [MessageMotion.kt](../../app/src/main/java/ai/intelli/ui/chat/MessageMotion.kt).

## 1. Keep the rendering pipeline intact

- Keep stable `LazyColumn` keys and content types across streaming, paging, and theme switches. Theme changes restyle at draw time without re-parsing unchanged turns.
- Invalidate attributed-text style caches when theme, scale, or font changes without discarding parsed block structure.
- Apply outer margins once per logical message using first/last block flags (a 12-paragraph answer has 1 top gap, 11 paragraph gaps, and 1 footer row).
- Long chats use windowed pagination ([FeedWindow.kt](../../app/src/main/java/ai/intelli/ui/chat/FeedWindow.kt), [ChatTails.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatTails.kt)), shortened tool previews expanded on tap, and background image thumbnails.

| Feed item | Visual & behavioral contract |
| --- | --- |
| `OlderLoader`, `Divider` | Centered quiet progress/label; preserves retry, boundary key, and scroll anchor |
| `User` | End-aligned bubble; groups attachments/references; no empty bubble for attachment-only posts |
| `AssistantThinking`, `StepGroup` | Muted work summary and expandable steps; manual open/close state keyed by stable step ID |
| `AssistantTyping` | Compact working indicator until real content arrives |
| `StreamingMessage`, `AssistantBlock` | Open canvas column with identical styles, code, and table renderers |
| `AssistantFooter` | Single compact action row with usage counts, Copy, Read Aloud, retry, and details |
| `Summary` | Centered checkpoint marker; expands in place with available actions |
| `JarvisEvent`, `VoiceCall` | Compact event/call row linked to call or transcript |

## 2. Prompt bubble & open answer

- **User prompt:** `20 dp` outer horizontal margin, `16 dp` top / `6 dp` bottom; max width `316 dp` on phone (`520 dp` on wide `>= 600 dp` layouts); fill `surfaceContainerHigh`; corners `22 dp` top/bottom-start and `4 dp` bottom-end; padding `16 dp` H × `10.5 dp` V; `16/23 sp`; `1 dp` primary border while editing. Coordinate long-press menu with [FeedSelectionLayer.kt](../../app/src/main/java/ai/intelli/ui/components/feedselect/FeedSelectionLayer.kt) so text selection never triggers the bubble menu simultaneously.
- **Assistant answer:** `20 dp` side margins, `4 dp` top / `6 dp` bottom, drawn directly on the chat canvas (`16/25 sp`, `0.1 sp` tracking). Normalize `onSurface` to opaque before applying ink alpha:

| Ink role | Answer (Light / Dark) | Thinking (Light / Dark) |
| --- | --- | --- |
| Body | `86%` / `88%` | `56%` / `66%` |
| Strong | `95%` / `95%` | `74%` / `80%` |
| Quoted | `76%` / `80%` | `52%` / `62%` |
| Secondary | `52%` / `65%` | `44%` / `54%` |

## 3. Block spacing ([MarkdownGap.kt](../../app/src/main/java/ai/intelli/ui/components/MarkdownGap.kt))

First matching rule wins (converted via message density; multiply by `0.75` inside thinking):

| Boundary | Answer gap |
| --- | --- |
| First block | `0 sp` |
| Either neighbor is a rule | `16 sp` |
| Two headings | `8 sp` |
| Before H1 / H2 / smaller heading | `22` / `20` / `16 sp` |
| Heading → math / other | `10` / `6 sp` |
| Math → math / one math neighbor | `12` / `14 sp` |
| Paragraph → list / paragraph | `8` / `11 sp` |
| Remaining pairs | `13 sp` |

Compact list items use `5 sp` for text and `8 sp` next to structured blocks (`3.5` / `6 sp` in thinking).

## 4. Code, tables, tools, rich content & errors

- **Code blocks:** `12 dp` squircle, opaque `surfaceContainer`, `0.5 dp` border (`7.5%` light / `13%` dark ink), `34 dp` min header with `11.5 sp` label & divider, `14 × 11 dp` code padding, syntax highlighting, copy/wrap/run/expand preserved.
- **Tables & quotes:** columns `72–260 dp` with shared horizontal scroll; header wash `3.8%` light / `7.5%` dark; `2.5 dp` start rail on quotes; inline code wash `6%` light / `12%` dark.
- **Tools & diffs:** share code border/typography; keep exit codes, durations, `+/-` diff styling, and lazy expansion for large output.
- **Rich embeds:** math, Mermaid, STEM bundles ([GUIDE.md](../../app/src/main/assets/render/GUIDE.md)), images, video, YouTube, interactive pages — opaque fallback where sampling is unavailable.
- **Approvals, questions & errors:** never fold pending decisions inside automatic step groups. Intelli's error enrichment preserves classified titles, merged details, copy action, and reconnect/retry affordances.

## 5. Streaming motion, step folding & reply actions

- Fade genuinely new items over `180 ms`; restored/paged items appear immediately.
- Grapheme-aware reveal advances new text at `max(36 graphemes/s, pending / 0.20 s)` (dt clamped to `50 ms`), keeping emoji clusters and combining marks whole. Disabled when animations are reduced; [ChatTalkBackAnnouncer.kt](../../app/src/main/java/ai/intelli/ui/chat/ChatTalkBackAnnouncer.kt) never chatters per token.
- [StepGroupPill.kt](../../app/src/main/java/ai/intelli/ui/chat/StepGroupPill.kt) folds consecutive thinking/tool steps once the configured threshold is hit (even while running), keeping approvals, questions, generated images, and notices outside groups.
- Expand with non-bouncy spring + `160 ms` fade; collapse with `120 ms` fade; stop shimmer/clocks when idle or disposed.
- Reply footer fades in over `160 ms` once complete (`28 dp` visual slots, `16 dp` icons, `2 dp` gap). Usage tap opens [TokenUsageDropdown.kt](../../app/src/main/java/ai/intelli/ui/components/TokenUsageDropdown.kt) (model ID copy, exact tokens incl. thinking, optional cost, duration, raw payload). Read aloud shares one session with inline controls and full reader, keeping Teams playback visible by the timestamp.

**Exit check:** Compare live vs reopened replies; scroll back during streaming; select across paragraphs; expand large diffs; answer approvals/questions and retry once with zero duplicate actions or anchor jumps.
