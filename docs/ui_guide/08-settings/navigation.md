# 8.0B · App history and Back ownership

[Phase 8](../08-settings.md) · [Before · Architecture](architecture.md) · [Next · Foundation](foundation.md)

**Contract:** Back undoes the most recent **visible** navigation step in the current window. One gesture has one visible result. Returning from another feature restores the exact caller visit. Covered screens can never intercept, save, pop, submit, discard, or mutate selection on Back.

## Two-level history model

- **Window history:** Main ([MainActivity.kt](../../../app/src/main/java/ai/intelli/MainActivity.kt)) and floating ([FloatingChatActivity.kt](../../../app/src/main/java/ai/intelli/ui/bubble/FloatingChatActivity.kt)) windows each maintain their own stack of visits (unique ID + typed destination + minimal restoration IDs such as chat ID/agent, Teams target, or Settings session ID).
- **Local history:** Each visit owns its internal stack (`Settings` keeps visited routes, entity ID, search query/offset, non-secret draft refs, and scroll anchors; `Teams` owns its route stack; `Browser` owns tab history). Static `parent` metadata in [SettingsSection.kt](../../../app/src/main/java/ai/intelli/ui/settings/SettingsSection.kt) is for breadcrumbs and fallback only — never to override actual caller history.

```text
Window       History in Chat → Settings #1 → Teams → Chat (member DM)
Settings #1                    Home → Teams settings
Teams                                        Home → People → Member

Back         Member → People → Teams home → Teams settings → Settings home
Close Settings from Teams settings          → original open history
```

## Window & Settings actions

- **Push visit:** Atomically cover previous owner. Ignore duplicate delivery/double-taps for the same target, while allowing intentional `A → B → A` reversal.
- **Open Settings:** Push above current pane (no forced intermediate jump to Chat). Remember open drawer state when entered from history gear. Direct links (Terminal, Netcap, Pet, agent) use the requested section as local root.
- **Cross-links & prerequisites:** Push inside the active session so Back returns to the exact waiting draft without loops.
- **Launch another feature from Settings:** Suspend the Settings session (route, scroll, search, drafts) and push the feature page; never call `onDismiss` just to show it.
- **Back / top-bar arrow:** Dispatch identically. Pop deepest active modal/overlay → active page temp state (selection/search/expanded editor/dirty guard) → local child → window visit → root background/minimize.
- **Close Settings / Done:** After leave guards, pop only that Settings session and return to its caller (never wipe window history).

## Inert covered screens

- Compute Back eligibility from foreground window, top visit ID, active local route, and overlay ownership (never rely on alpha, translation, callback registration order, or semantics alone).
- Suspend input and Back for prepared, covered, and outgoing panes, including IDE/history drawers, `FeedSelectionLayer`, `ThemeQuickPanel`, dirty Network editors, and Teams pages.
- Claim predictive Back gestures once for the initiating visit; cancellation leaves state, focus, drafts, and running jobs untouched.
- Never store secrets, recovery keys, passwords, live views, or callbacks inside saved navigation state.

## Required return cases (`N01`–`N18`)

| ID | Walk | Expected return |
| --- | --- | --- |
| `N01` | Chat → IDE → Files → Notes | Files → IDE → Chat → root |
| `N02` | Browser → Notes/IDE/Terminal/Files/Teams/Private Space | Returns to same Browser visit (address → overview → history → caller) |
| `N03` | Floating Chat → IDE → Terminal/Browser | IDE → Floating Chat → minimize (main window untouched) |
| `N04` | History → Settings → Teams → Open Teams | Back → Settings/Teams → Settings home; Close → open history |
| `N05` | Settings → Connections → Ubuntu instance → Open Terminal | Back → exact Ubuntu instance & scroll |
| `N06` | Settings → Terminal → Open terminal | Back → Terminal settings & scroll |
| `N07` | Netcap/cert action or Pet over another pane → Settings | Back/Done → invoking tab/pane |
| `N08` | Settings → search → result → child → prerequisite | Reverses through results (cursor + offset) → originating page |
| `N09` | Teams → People → member DM / task chat | Back → originating Teams route (never backgrounds app) |
| `N10` | Leave Teams on subpage; open member/edit/task/Needs from Chat | Returns to Chat without flashing stale Teams pages |
| `N11` | Inside Teams → team → task → Back | Returns to same team & tab |
| `N12` | Leave Chat/Settings with overlay/drawer/draft → switch pane | Back affects only active pane; returning restores suspended state |
| `N13` | Leave Network with dirty request/env editor → press Back elsewhere | No hidden save/discard/prompt; guard runs only on visible leave |
| `N14` | Notes → search → Back | Clears search before exiting Notes |
| `N15` | Private Space → recovery during setup/password change | Guarded acknowledgment respected; no recovery bypass |
| `N16` | Network → Traffic → app/host group → select flows | Clears selection → group scope → root policy |
| `N17` | Voice call → Voice & Speed / picker / Call Log | Closes foremost panel before minimizing/ending call |
| `N18` | Interrupt transition, cancel predictive Back, rotate, duplicate event | No double pop, stale focus, duplicate job, or cross-window leak |
