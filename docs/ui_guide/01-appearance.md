# Phase 1 · Appearance and typography

[Plan](README.md) · [Previous · Baseline](00-baseline.md) · [Next · Glass & interactions](02-glass-and-interactions.md)

**Goal:** Use one consistent appearance system across Intelli with crisp opaque defaults first (blur off makes gray mismatches and wrapping bugs easy to spot).

Core files: [Theme.kt](../../app/src/main/java/ai/intelli/theme/Theme.kt), [EtaAppearance.kt](../../app/src/main/java/ai/intelli/theme/EtaAppearance.kt), [AndroidEtaAppearance.kt](../../app/src/main/java/ai/intelli/theme/AndroidEtaAppearance.kt), [Color.kt](../../app/src/main/java/ai/intelli/theme/Color.kt), [ChatType.kt](../../app/src/main/java/ai/intelli/theme/ChatType.kt), [CustomFonts.kt](../../app/src/main/java/ai/intelli/theme/CustomFonts.kt), and [AppFontScale.kt](../../app/src/main/java/ai/intelli/theme/AppFontScale.kt).

## 1. Color source & theme bridging

1. Resolve a single persisted appearance state in [Theme.kt](../../app/src/main/java/ai/intelli/theme/Theme.kt) before the first frame. New installs default to **System**, Monet **off**, **Tonal Spot**, **System accent**, pure black **off**, and scale `1.00`.
2. Map System / Light / Dark to Miuix `ColorSchemeMode` (or `MonetSystem` / `MonetLight` / `MonetDark` when dynamic color is on) using `ThemeColorSpec.Spec2025`.
3. Provide the resolved Miuix scheme at the root and bridge it into Material 3 and [Color.kt](../../app/src/main/java/ai/intelli/theme/Color.kt) from that same value so popups and anchors never disagree. Preserve semantic success, warning, diff, and agent identity colors. Keep terminal palettes scoped to the terminal viewport.
4. Inside chat, apply `resolveHomeChatColors` once and pass that resolved scheme to both Miuix and Material children (including popup hosts). Set window background and system bar icon contrast before transitions.
5. Derive cached brushes and text styles from actual color values (Miuix can mutate color objects in place). Test live theme switches with a code block, open popup, and drawer on screen.

### Classic scheme after chat override

| Role | Light | Dark |
| --- | --- | --- |
| Reading canvas · `surface` | `#F7F7F7` | `#141414` |
| `background` | `#FFFFFF` | `#141414` |
| History pane · `surfaceVariant` | `#F3F3F3` | `#1C1C1C` |
| Cards and code · `surfaceContainer` | `#FFFFFF` | `#242424` |
| User bubble · `surfaceContainerHigh` | `#F0F0F0` | `#292929` |
| `onSurface` | `#000000` | `#F2F2F2` |
| Summary / action ink | Black at `0x99` / `0x66` alpha | `#F2F2F2` at `65%` / `48%` |
| Primary | `#3482FF` | `#277AF7` |
| Outline / divider | `#D9D9D9` / `#E0E0E0` | `#404040` / `#393939` |

The classic dark override applies when Monet is off and base surface luminance is `<= 0.004` (avoiding an overly harsh pure-black chat canvas unless the user explicitly enables pure black with Monet).

## 2. Monet palettes & accents

1. Expose Monet as a single switch. Reveal palette style, accent seed, and pure black only when Monet is enabled; retain hidden values while Monet is off.
2. Support all ten palette styles in order: **Tonal Spot, Neutral, Vibrant, Expressive, Rainbow, Fruit Salad, Monochrome, Fidelity, Content, CMF**. Persist stable keys independent of label order.
3. With System accent + Tonal Spot, pass no explicit seed. For explicit accents, use these seeds and let Miuix derive the scheme:

| Blue | Purple | Pink | Red | Orange | Yellow | Green | Teal |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `#4285F4` | `#7C4DFF` | `#E91E63` | `#EA4335` | `#FF5722` | `#FBBC04` | `#34A853` | `#00BCD4` |

4. Pane surface rules:
   - **Light Monet:** `surfaceContainer`
   - **Dark Monet:** 50% interpolation from generated canvas toward `surfaceContainer`
   - **Dark Monet + pure black:** `#000000` background/surface, 75% interpolation from black toward `surfaceContainer` for the pane
   - Pure black has no effect in classic or light mode.
5. Where no platform dynamic palette is available, fall back to the Blue seed.

## 3. Legacy theme compatibility & Intelli wallpaper

The Eta-based appearance system is Intelli's primary appearance owner. **Decision (2026-12-26):** Intelli intentionally **keeps `ChatWallpaper`** as an active feature (`IntelliApplication.kt`, `ChatFrame.kt`, `ThemeExtras.kt`, `ChatWallpaper.kt`) rather than detaching it. Legacy theme adapters in [ThemeManager.kt](../../app/src/main/java/ai/intelli/theme/ThemeManager.kt), [AppTheme.kt](../../app/src/main/java/ai/intelli/theme/AppTheme.kt), [ThemeExtras.kt](../../app/src/main/java/ai/intelli/theme/ThemeExtras.kt), [ChatWallpaper.kt](../../app/src/main/java/ai/intelli/theme/ChatWallpaper.kt), and [ThemeMcp.kt](../../app/src/main/java/ai/intelli/theme/ThemeMcp.kt) remain supported:

- Preserve Light/Dark/System, independent app/chat text sizes, saved wallpapers, and dormant user files on upgrade; never delete user images or custom theme files.
- Resolve unknown or deleted legacy theme IDs safely without flashing or crashing.
- Keep [ThemeGallery.kt](../../app/src/main/java/ai/intelli/ui/settings/ThemeGallery.kt) and [ThemeQuickPanel.kt](../../app/src/main/java/ai/intelli/ui/settings/ThemeQuickPanel.kt) backed by the exact same appearance state as Settings → Theme & colors ([ThemesPage.kt](../../app/src/main/java/ai/intelli/ui/settings/appearance/ThemesPage.kt)).
- Do not drive live glass blur from wallpaper blur values.
- Remove legacy fallback palettes only after every non-wallpaper caller (including tools, terminal, quick panel, backup, and search) is verified on the unified scheme.

## 4. Typography & scaling

Miuix base sizes: `body1 = 16 sp`, `body2 = 14 sp`, `footnote1 = 13 sp`, `footnote2 = 11 sp`. Values below are **size / line height (sp)**:

| Element | Size / line | Style notes |
| --- | --- | --- |
| Conversation title | `15.5 / 19` | SemiBold |
| Project / status subtitle | `11.5 / 14` | Regular |
| User prompt | `16 / 23` | Body 1 |
| Assistant answer | `16 / 25` | Letter spacing `0.1 sp` |
| Thinking | `13.5 / 21` | Letter spacing `0 sp` |
| Headings H1, H2, H3, H4–H6 | `20/28`, `18/26`, `16.5/24`, `16/24` | Bold; H1 `-0.2 sp`, H2 `-0.1 sp` tracking |
| Thinking headings | `14 / 21` | Bold |
| Fenced code (answer / thinking) | `13/20`, `12/18` | JetBrains Mono NL, no ligatures |
| Table (answer / thinking) | `14/21`, `13/19` | Inherit body family |
| Work summary | `13.5 / inherit` | Body 2 |
| Editor & hint | `16 / 22` | Body 1 |
| Effort chip | `12.5 / 16` | Footnote 1 |
| History title / subtitle | `15.5 / inherit`, `12 / inherit` | Medium when selected, Normal otherwise |
| History section label | `13 / inherit` | Medium |

Rules:
- Use centered line-height alignment with no trimming on prose, code, bubbles, and editor.
- Ship JetBrains Mono NL regular & bold with system fallback for wide glyphs and emoji. Check `!=`, `->`, combining accents, and RTL.
- Apply [AppFontScale.kt](../../app/src/main/java/ai/intelli/theme/AppFontScale.kt) once to chrome (header, editor, menus, sidebar, dialogs). For messages, compute effective activity font scale divided by app scale, multiplied by chat scale — never double-scale.
- Unit coverage lives in [EtaAppearanceTest.kt](../../app/src/test/java/ai/intelli/theme/EtaAppearanceTest.kt) and [EtaPaletteTest.kt](../../app/src/test/java/ai/intelli/theme/EtaPaletteTest.kt).

**Exit check:** Match classic roles and wrapping in Light & Dark, toggle modes without reopening chat, test independent app/chat font scales, and verify upgrades retain explicit preferences without theme flash.
