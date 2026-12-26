# Settings design rules

[Phase 8](../08-settings.md) · [8.alpha](alpha.md) · [Shell](foundation.md) · [Back](navigation.md) · [Search rules](../../../AGENTS.md)

**Applies to every Settings destination at every depth** — pages, embedded editors, pickers, sheets, dialogs, and Intelli-specific screens (`ACP`, `SupportCoffee`, `AboutHelp`, `GitLab`). Reference implementations: [SettingsHome.kt](../../../app/src/main/java/ai/intelli/ui/settings/home/SettingsHome.kt) for lists and [ThemesPage.kt](../../../app/src/main/java/ai/intelli/ui/settings/appearance/ThemesPage.kt) for visual choices.

## 1. Choose the right control per tap

| Tap result | Inside the card |
| --- | --- |
| Opens another page / destination | Unboxed outline icon, localized title, slim mirrored chevron. **Title only** — no second line, summary, badge, value, or switch. |
| Binary setting | Full-row toggle (title + switch, or checkbox for set membership). Single handler + single spoken state. |
| Small choice on page | Title + current value + chevron/indicator; checked alternatives in anchored menu or sheet. Visual alternatives (2–3 items like Theme) can render inline. |
| Numeric value | Label, formatted value, smooth shared slider with exact `-/+` stepping, unit, and clear default. |
| Reorderable enabled item | Membership toggle + separate drag handle with accessible Move up/down actions (drag never toggles). |
| Action | Verb + object (`Reset`, `Import`, `Retry`). Filled primary button reserved for consequential steps (`Apply`). Destructive confirmations explain scope & loss. |
| Data record / live state | Names, versions, sizes, progress, errors, and warnings live on the record itself (secondary detail behind disclosure). |

Rules:
- Put **all** content controls inside grouped cards — including single actions, checkboxes, filters, and empty-state buttons.
- Short unclickable group headings sit on the page canvas.
- Remove prose that restates the title; keep short notes only for dependencies, costs, permissions, restarts, or data-loss risks.
- Localize every string (including previews, units, errors, and TalkBack labels) via `L.…`.

## 2. Exact visual tokens (matching Settings Home)

| Property | Shared rule |
| --- | --- |
| Page canvas | Base Settings scheme `surface`; single collapsing header; `16 dp` horizontal gutter once; `12 dp` between groups; `16 dp` card corners |
| Card fill | Dark mode with `surface == Color.Black` → `#1B1B1B`; otherwise `surfaceContainer`. No stacked borders, elevation tint, gradients, or page-local fills. |
| Navigation row | `52 dp` min height, `16 dp` start/end padding, `24 dp` unboxed icon, `16 dp` gap, `16 sp` Medium (`21 sp` line height), slim mirrored chevron |
| Icons | [SettingsHomeIcons.kt](../../../app/src/main/java/ai/intelli/ui/settings/home/SettingsHomeIcons.kt) or `1.7 dp` rounded outlines. **No** tinted icon boxes, discs, or emoji substitutes. |
| Accents (`homeAccents`) | Light / Dark: Blue `#1264D5`/`#3287FF`, Green `#098340`/`#28BC4B`, Amber `#996200`/`#ECA900`, Orange `#C45300`/`#FF850D`, Violet `#7651C7`/`#A388FF` |
| Separators | `0.5 dp`, `onSurface` at `20%`, `16 dp` end inset; starts at `56 dp` with icon or `16 dp` plain (mirrored in RTL). None before first or after last visible row. |
| Controls | Same title type and `48 dp` min touch target; `primary` for interaction, semantic tones for warning/error; wrap cleanly on large fonts |
| Selection | Checkmark, radio, thumb, outline, or text + selected semantics (never color alone) |

In long lazy lists, paint first/middle/last/single corners per row after visibility filtering — never nest separate outlined cards per sibling.

## 3. Compact technical & special cards

- **About & Support:** Preserve the [SupportCoffee.kt](../../../app/src/main/java/ai/intelli/ui/support/SupportCoffee.kt) card inside the shared card shape (optional, zero pressure, static when motion is reduced). Keep What's new summary inside `CHANGELOG` with one title-only link from `ABOUT_HELP`.
- **Technical readouts** (App info, Diagnostics, Runtime): `12.5 sp` label paired with monospace value (wrapping cleanly below when narrow). Developer controls may use `14 sp` titles / `12 sp` hints while keeping `48 dp` touch targets.

## 4. Preview guidelines

- **Directories:** Lead with links (no unrelated hero mockups or fake chat chrome). Chat navigation directories may include a small inert layout key below links.
- **Setting previews:** Place one bounded, labeled **Preview** next to the control that changes it. Keep size stable during drag; reflow on large fonts.
- **Read-only & inert:** Single accessibility description; no focusable fake inputs, real user data, network calls, downloads, services, or permissions from any preview.
- **Actual-choice previews:** Label each example with its value + checkmark/radio semantics. Explicit **Try menu** / **Try fade** triggers keep simulation local.
- **Accuracy:** Reuse real layout/sizing/fallback helpers with synthetic inputs; restrict chat/terminal/editor colors to the sample bounds.

## 5. Implementation checklist

1. Reuse [SettingsRows.kt](../../../app/src/main/java/ai/intelli/ui/settings/SettingsRows.kt), [SettingsCards.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsCards.kt), [SettingsChoices.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsChoices.kt), and [SettingsForm.kt](../../../app/src/main/java/ai/intelli/ui/settings/components/SettingsForm.kt).
2. One preference owner, one header, one scroll owner, one active Back handler per branch.
3. Static controls tagged at their real destination per [foundation.md](foundation.md#82--search--index-contract); pure links/records untagged.
4. Review first row, last row, disabled, empty, loading, error, Light/Dark/pure black/Monet, large text, RTL, narrow floating window, keyboard, and TalkBack.
