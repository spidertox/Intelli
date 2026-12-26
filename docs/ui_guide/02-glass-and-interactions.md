# Phase 2 · Glass, menus and touch feedback

[Plan](README.md) · [Previous · Appearance](01-appearance.md) · [Next · Chat frame](03-chat-frame.md)

**Goal:** Scrolling content softens behind sharp controls when glass is enabled. Turning off one global switch removes live sampling everywhere. Older phones keep identical menu placement and navigation without shaders.

Core files: [UiEffects.kt](../../app/src/main/java/ai/intelli/theme/UiEffects.kt), [ModernUi.kt](../../app/src/main/java/ai/intelli/theme/ModernUi.kt), [ChatGlass.kt](../../app/src/main/java/ai/intelli/ui/components/ChatGlass.kt), [ChatBackdrop.kt](../../app/src/main/java/ai/intelli/ui/components/ChatBackdrop.kt), [ChatMenu.kt](../../app/src/main/java/ai/intelli/ui/components/ChatMenu.kt), [ChatMenuHost.kt](../../app/src/main/java/ai/intelli/ui/components/ChatMenuHost.kt), and [BouncyOverscroll.kt](../../app/src/main/java/ai/intelli/ui/components/BouncyOverscroll.kt).

## 1. Global glass effects & independent menu motion

Intelli exposes these preferences in **Settings → Appearance → Glass & motion** ([GlassMotionPage.kt](../../app/src/main/java/ai/intelli/ui/settings/appearance/GlassMotionPage.kt)):
- **Glass effects** (global switch) — gates progressive header bands, composer glass, floating control circles, popups, sheets, and Settings collapsing headers. Defaults off on low-RAM devices; opt-in on supported devices.
- **Blur strength** — `Light` / `Standard` / `Strong` three-stop slider (hidden while glass is off; last level preserved).
- **Menu expansion** — independent `menu_motion` switch controlling full anchor-transform expansion vs lightweight fade/scale (`96% → 100%`, `150 ms` open / `100 ms` close).

Always resolve **requested** separately from **available**:
- Live glass requires: switch on + Android API 33+ + runtime shader support + hardware acceleration.
- Keep `minSdk = 24` safe by isolating every shader/blur call behind the runtime capability check (including previews, popups, and initializers).
- Switch modes in place: detach capture layers, invalidate stale samples, and cancel observers while keeping open popup selection, list anchor, editor focus, and keyboard alive.

| Effective state | Backing | Menu motion |
| --- | --- | --- |
| Capable, glass on, motion on | Live sample at chosen strength | Anchored expansion & reversal |
| Capable, glass off, motion on | Opaque, zero capture | Same anchor expansion & reversal |
| Capable, motion off | Follows glass independently | Lightweight fade & scale |
| API 24–32 / unsupported | Solid with unavailable note | Lightweight fade & scale (no shaders) |
| Temporary unaccelerated window | Solid (saved choices kept) | Safe solid path |
| Android animation scale `0` | Follows glass independently | Immediate final state (saved choice kept) |

## 2. Layer separation & progressive bands

1. **Page layer:** Draw opaque canvas + scrolling feed once. Record it for header, composer, and jump button where coordinate spaces match. Never leak chat content into the solid sidebar.
2. **Control layer:** Draw sampled backing first, then labels, caret, selection handles, status dots, and icons sharply on top. Keep shadows outside clips. Never apply `Modifier.blur` to the list or editor text.
3. **Demand scene backdrop:** For popups, capture below the overlay host only while a menu is active; stop sampling after idle (`~350 ms` threshold, checked every `250 ms`), on disposal, or immediately when glass turns off.
4. **Embedded views:** Videos/WebViews that cannot be sampled cleanly fall back locally to opaque backing.
5. **Budget:** No full-window bitmap snapshots, no per-message blur layers, and no active capture when covered by another route.

### Header progressive band

`progressiveTextureBlur`: rectangular shape, `32 dp` max radius, curve `0.25`, `20 dp` overhang, surface tint blended at `20%`, with top-down alpha stops:
- `0.00 → 50%`, `0.25 → 44%`, `0.50 → 32%`, `0.75 → 16%`, `0.90 → 5%`, `1.00 → 0%`

Keep blur radius spatial (never scale blur radius with fling speed). The sidebar stays **solid** in both glass modes (see [06-sidebar.md](06-sidebar.md)).

## 3. Anchored popups & accessibility

- Key remembered anchors by control + conversation; measure window bounds, corner radius, and icon/value content.
- Use one overlay host per window above chat and history.
- Expand via `GlassTransformPopup` (corners `4 → 24 dp` on separate position/size springs), keeping the menu clear of cutouts, navigation bars, and keyboard. Scroll internally for tall menus; fall back to a sheet if labels won't fit.
- Support outside tap, Android Back, Escape, D-pad, focus restoration, and hiding covered semantics while modal. Repeated taps must never stack duplicate overlays.
- Fire the selected callback once — including during reverse animations or reduced-motion instant closes.

## 4. Haptics & overscroll

| Event | Platform haptic |
| --- | --- |
| Dropdown open / choice accepted | `ContextClick` / `Confirm` |
| Long press on message or session | One `LongPress` when menu appears |
| Copy succeeded | `Confirm` |
| Binary effort toggle | `TextHandleMove` |
| User fling hits list edge | One light `TextHandleMove` (rearm after leaving edge) |
| Supported switch toggled | `ToggleOn` / `ToggleOff` |

Never call the vibrator directly, vibrate per token, buzz during programmatic scroll, or double-own overscroll. Use one overscroll owner per list ([BouncyOverscroll.kt](../../app/src/main/java/ai/intelli/ui/components/BouncyOverscroll.kt)).

**Exit check:** Scroll alternating dark/bright lines behind the header and composer. Toggle glass live while streaming and with a menu open. Confirm zero capture/blur work in basic mode and intact focus return on Back/Escape.
