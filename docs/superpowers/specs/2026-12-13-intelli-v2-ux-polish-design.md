# Design Spec: Intelli v2 UX Upgrade & Material 3 Core Polish (Option A)

**Date:** 2026-12-13  
**Repo:** `spidertox/Intelli` (current release pin: `version.json` `2.0.9` / `154`)  
**Selected Approach:** Option A — Focused & High-Impact Polish (Chat & Multi-Agent UX + Settings Search & Transitions + Material 3 Sheet/Tab/Divider/Icon Cleanup)  

---

## 1. Intent & Constraints
- **Intent:** Prepare Intelli's next standard release with better multi-agent chat usability, faster settings discovery, smoother Material 3 transitions, and safer modern Material 3 UI components (without high-risk rewrites of legacy `BasicTextField` cursors, `PasswordVisualTransformation`, `Slider`, or `targetSdk = 28` window flags).
- **Constraints:**
  - Do **not** touch `indus-store.yml` or run any Indus Appstore builds.
  - Do **not** bump `version.json` or trigger `release.yml` until explicitly asked to release.
  - Keep `appTargetSdk = 28` behavior intact.
  - Register all new user-visible strings in `app/src/main/assets/i18n/en.json` using `python3 scripts/i18n/add_text.py`.
  - Verify all changes via GitHub Actions `.github/workflows/ci.yml` (`Go Unit Tests`, `Browser Extension Workflow Tests`, `:app:testDebugUnitTest`, `:app:assembleDebug`).
- **Explicit Non-Goals (Deferred from Option A):**
  - Migrating `BasicTextField(value, onValueChange)` / `TextFieldValue` (`BrowserScreen`, `NotesScreen`, `LocalTerminalDialog`, `ChatHistoryDrawer`, `NetCommon`, `NetComposer`, `ApiRequest`).
  - Migrating `PasswordVisualTransformation` -> `BasicSecureTextField`, deprecated `Slider` overloads -> `SliderState`, `LocalClipboardManager` -> `LocalClipboard`, or `window.statusBarColor` / `navigationBarColor` edge-to-edge changes.
  - Rewriting unused `_thinkingPreference` backend plumbing (every agent already configures thinking/reasoning/effort via its own Model sheet and `ControlsStrip`).

---

## 2. Architecture & Design by Track

### Track A: Chat & Multi-Agent UX (`ui/components/ChatInputBar.kt`, `ui/components/ChatComposerBehavior.kt`, `ui/chat/ChatScreen.kt`, `ui/chat/ChatViewModel.kt`, `data/local/LocalChatBackend.kt`)
1. **Persistent Stop Alongside Agent-Aware Send/Queue & Draft Preservation (`ChatInputBar.kt`, `ChatComposerBehavior.kt`, `ChatViewModel.kt`, `LocalChatBackend.kt`):**
   - Currently `if (isStreaming && !canSend)` hides **Stop** as soon as any text is typed (`canSend == true`), forcing users to clear their draft to stop generation.
   - Extract a pure-Kotlin helper (`ChatComposerBehavior.kt`) defining `MidTurnSendMode` (`QUEUE`, `BLOCKED`) and `resolveChatInputActionCluster(...)`:
     - `AgentKind.AGY` (while `isStreaming` or `isBackgroundActive`), `AgentKind.CLAUDE` (CLI mid-turn queue/steer), `AgentKind.CODEX` (`thread/queue/add`), `AgentKind.OPENCODE` (server-side `/prompt` queue) -> `MidTurnSendMode.QUEUE`.
     - `AgentKind.LOCAL` (rejects concurrent generation with `"Wait for the answer to finish"`) and `AgentKind.ACP` (single-worker prompt loop with no queue UI; eagerly clears attachments before suspending on prior turn) -> `MidTurnSendMode.BLOCKED`.
   - When `isStreaming == true`, always keep the circular **Stop** button visible in the trailing action cluster (`!isRecordingAudio`):
     - If `!canSend`: show **Stop** alone.
     - If `canSend && midTurnSendMode == QUEUE`: show **Send/Queue** (`Icons.Rounded.Schedule`, localized queue `contentDescription`, normal enabled/blocked color/toast rules) alongside **Stop**. *(Also use the Queue icon when `AGY` has `isBackgroundActive == true && !isStreaming`.)*
     - If `canSend && midTurnSendMode == BLOCKED`: show a muted **Send** button (tapping shows a localized wait-or-stop toast and does **not** send or clear the draft) right beside **Stop**.
   - **Draft preservation on rejected sends:** Add `trySendMessage(content: String): Boolean` in `LocalChatBackend` (showing an error toast on sync rejection) and return `Boolean` from `ChatViewModel.sendMessage(content: String)` / `ChatInputBar`'s `onSendMessage: (String) -> Boolean` (with compatible default/wrapper where needed) so `textFieldState.clearText()` and `viewModel.clearDraft(...)` ONLY execute when the send is accepted — never wiping user text when `Local` rejects unsupported attachments or mid-turn sends.
   - Also fix the unnecessary safe calls `quota?.` at `ChatInputBar.kt:1298,1303` inside the `if (left != null && pctText != null)` guard.
2. **One-Tap Cross-Agent Handoff Discoverability (`ChatScreen.kt`):**
   - Cross-Agent Handoff (`viewModel.requestHandoff(currentConv)`) currently requires long-pressing the chat title or opening `AgentStatusMenu`.
   - Expose a clean one-tap Handoff `IconButton` (`Icons.AutoMirrored.Filled.CallSplit`, localized via `L.common.continueInAnotherAgent`) in the chat `TopAppBar` `actions` slot when `enabledAgents.size > 1 && isChatStarted && !isReadOnlyChat` (preserving the title menu and `AgentStatusMenu` entry as well).
3. **Empty-Chat Starter Prompt Chips (`ChatScreen.kt`, `ChatComposerBehavior.kt`):**
   - Below `"How can I help you today?"` on a fresh ready new chat — gated by a pure-Kotlin `shouldShowStarterPrompts(...)` predicate (`!isJarvisTextChat && isFreshNewChat && !isReadOnlyChat && composerIsOnline && composerIsAuth && (isNetworkConnected || activeAgent == AgentKind.LOCAL || activeAgent == AgentKind.ACP)`) so offline, unauthenticated, initializing, and error states never show interactive prompts — render a wrapping `FlowRow` of 4 compact localized starter chips (*Explain this project*, *Fix an error*, *Review changes*, *Write unit tests*).
   - Tapping a chip populates `inputState.setTextAndPlaceCursorAtEnd(...)` and focuses the composer without auto-sending, keeping `AgentPicker` anchored cleanly at the bottom via `CenteredAbovePinnedLast`.

### Track B: Settings, Themes & Navigation Polish (`ui/settings/SettingsDialog.kt`, `ui/settings/SettingsSearch.kt`, `ui/settings/ThemeGallery.kt`)
1. **Live Search & Filter Bar in `MainSettingsMenu` (`SettingsDialog.kt`, `SettingsSearch.kt`):**
   - Add a Material 3 search/filter input (`TextFieldState` hoisted in `SettingsDialog` so query survives opening a sub-page and backing out, with an `Icons.Outlined.Close` clear button when non-empty).
   - Extract `SettingsSearch.kt` (pure Kotlin, JVM-testable) indexing searchable top-level `MainSettingsMenu` entries (`SettingsSection`, localized `title`, `subtitle`, and supplemental keywords like `mcp`, `proxy`, `ssh`, `acp`, `theme`, `wallpaper`, `backup`, `update`, `skills`, `plugins`, `chroot`).
   - When the query is blank, render the existing **6-group** layout unchanged. When non-blank, render matching `SettingsRowItem`s in one unified rounded group (preserving exact runtime visibility rules for `enabledAgents`, `isLocalToolsInstalled`, `chrootRunsPhone()`, `utilityRows()`, etc.) plus a localized empty-state message when zero rows match.
2. **Smoother Settings Transitions & Localized Titles (`SettingsDialog.kt`, `ThemeGallery.kt`):**
   - Upgrade `SettingsSectionTransition` (`AnimatedContent` at `SettingsDialog.kt:549`) from linear/default slides to Material 3 emphasized easing (`CubicBezierEasing(0.2f, 0f, 0f, 1f)`), adding subtle `scaleIn(initialScale = 0.97f)` on forward push and clean fade on pop/back.
   - Replace hardcoded strings (`ThemeGallery.kt:69` `"Delete “${t.name}”?"`, `SettingsDialog.kt:491-492` `"OpenCode · ${openCodePage.title}"`, `"Codex · ${codexPage.title}"`) with parameterized `L.*` strings via `scripts/i18n/add_text.py`.

### Track C: Safe Material 3 Core Cleanup (Bottom Sheets, Tabs, Dividers, AutoMirrored Icons)
Target the exact Material 3 / Compose deprecations verified in CI compiler output (`ci_fail.log`):
1. **Bottom Sheets (20 calls across 13 files):**
   - Add `rememberExpandedSheetState(): SheetState` in `ai/intelli/ui/components/A11y.kt` wrapping `rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))` (matching `rememberSheetStateFullUnderTalkBack()`'s `AnchoredDraggableState` crash fix and removing Material 3 `rememberModalBottomSheetState` deprecations).
   - Migrate every `rememberModalBottomSheetState(skipPartiallyExpanded = true)` call in `AcpChatUi.kt`, `BrowserScreen.kt` (x2), `CheckpointRestoreSheet.kt`, `CodexChatUi.kt`, `AttachmentSelectorBottomSheet.kt`, `CrossAgentHandoffSheet.kt`, `ExplorerDialogs.kt` (x5), `MiniAppUi.kt` (x3), `OpenCodeModelSheet.kt`, `OpenCodeProvidersPage.kt` (x2), `LanguageScreen.kt`, `ServersSettingsScreen.kt`, `AgyVoiceTranscript.kt` (and remove unused `rememberModalBottomSheetState` import in `ModelSelectorBottomSheet.kt:33`).
2. **Tabs & Dividers (10 Tab calls + 3 Divider calls):**
   - Migrate `TabRow` -> `PrimaryTabRow` (`ClaudeSettingsScreen.kt:970`, `AgyCloudUi.kt:369`, `CodexPluginsPage.kt:185`, `CustomSystemPromptDialog.kt:198`, `NetworkInspectorDialog.kt:489`, `SettingsDialog.kt:6195`, `SkillsAndPluginsSubScreen.kt:142`, `WebViewExtensionsScreen.kt:85`, `NetDetail.kt:124`) and `ScrollableTabRow` -> `PrimaryScrollableTabRow` (`ApiRequest.kt:187`), preserving exact modifiers, `containerColor`, `contentColor`, and `divider`.
   - Migrate `Divider` -> `HorizontalDivider` (`ConnectionStatusBadge.kt:91`, `NetworkInspectorDialog.kt:219,257`).
3. **AutoMirrored Directional Icons (exact CI deprecation sites):**
   - Update deprecated directional `Icons.*` to `Icons.AutoMirrored.*` across `FileKinds.kt`, `FileDetailsDialog.kt`, `MarkdownContent.kt`, `ExplorerDialogs.kt`, `FileExplorer.kt`, `GitSourceControlView.kt`, `ProjectSidebar.kt`, `JarvisOverlay.kt`, `JarvisPanel.kt`, `ApiRequest.kt`, `ApiTab.kt`, `NetBody.kt`, `NetComposer.kt`, `NetExtras.kt`, `NetFloating.kt`, `NetRules.kt`, `NetScripts.kt`, `NetTraffic.kt`, `NetworkScreen.kt`, `OpenCodeChatUi.kt`, `RunScreen.kt`, `FullScreenLocalToolsInstaller.kt`, `GitHubScreen.kt`, `NetcapCertSection.kt`, `SettingsDialog.kt`, `ChrootSettingsScreens.kt`, `AgyVoiceCallUi.kt`, `AgyVoiceTranscript.kt`.

---

## 3. Verification Strategy
1. **JVM Unit Tests:**
   - Pure-Kotlin tests for `SettingsSearch` filtering logic (title, subtitle, keyword matching, case-insensitivity, empty results) and any extracted `ChatInputBar` action/starter state helper.
   - Full `./gradlew --no-daemon :app:testDebugUnitTest`, Go unit tests, and Browser Extension workflow tests via GitHub Actions `.github/workflows/ci.yml`.
2. **Build & i18n Check:**
   - Validate `en.json` and generated `L.*` strings via `scripts/i18n/add_text.py` (or check script).
   - Full `./gradlew --no-daemon :app:assembleDebug` pass in CI with verified reduction in Material 3 deprecation warnings and zero new errors.
