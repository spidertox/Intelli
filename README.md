<div align="center">

<img src="docs/readme/hero-poster.svg" alt="Intelli AI by SpiderTox Labs — Code anywhere. Even on a phone." width="100%">

# Intelli AI

### *Code anywhere. Even on a phone.*

**Your laptop stayed home. Your agents didn't.**

Chat with coding agents, edit projects, run real Linux commands and preview live web servers — all directly on your Android phone. No cloud IDE. No borrowed computer.

<br>

[![Latest release](https://img.shields.io/github/v/release/spidertox/Intelli?label=Release&color=B6FF3B&style=flat-square&logo=github&logoColor=black)](https://github.com/spidertox/Intelli/releases)
[![Android](https://img.shields.io/badge/Android-ARM64-3DDC84?style=flat-square&logo=android&logoColor=white)](#download)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Go bridge](https://img.shields.io/badge/Bridge-Go-00ADD8?style=flat-square&logo=go&logoColor=white)](https://go.dev)
[![License](https://img.shields.io/badge/License-GPLv3-5B21B6?style=flat-square)](LICENSE)

<br>

[**Download APK**](https://github.com/spidertox/Intelli/releases) &nbsp;•&nbsp;
[**Website**](https://spidertox.github.io/Intelli/) &nbsp;•&nbsp;
[**Quickstart**](#quickstart) &nbsp;•&nbsp;
[**Capabilities**](#capabilities) &nbsp;•&nbsp;
[**Architecture**](#architecture) &nbsp;•&nbsp;
[**Build from Source**](#building-from-source)

<br>

[![SpiderTox Labs](https://img.shields.io/badge/SpiderTox%20Labs-Website-7C3AED?style=for-the-badge&logo=googlechrome&logoColor=white)](https://spidertox-labs.pages.dev/)
[![Discord](https://img.shields.io/badge/Discord-Join%20Community-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/TvtxRqtPv)
[![Telegram](https://img.shields.io/badge/Telegram-Announcements-2CA5E0?style=for-the-badge&logo=telegram&logoColor=white)](https://t.me/spidertoxlabs)

</div>

<br>

---

> **We don't chase the future. We spin it.** — SpiderTox Labs
>
> Most "mobile coding" means a text editor and a prayer. Intelli is the opposite bet: real agents, a real Linux environment, real builds — on the phone you already own. Built in India, used wherever a laptop isn't.

> [!IMPORTANT]
> **Intelli's package name is `ai.intelli`** (from v2.0.0). The old `com.termux` build (last version v1.2.1) keeps working but gets no more updates, and the new app installs next to it. Moving your setup across takes one backup — see [Migrating from the old build](#migrating-from-the-old-build).

<br>

## Download

<div align="center">

<a href="https://github.com/spidertox/Intelli/releases">
  <img src="https://img.shields.io/badge/Download-Latest_APK-B6FF3B?style=for-the-badge&logo=android&logoColor=black" alt="Download Latest APK">
</a>

<p><strong>One app, package <code>ai.intelli</code></strong><br>
<sub>Sets up its own Linux environment · No root required · Installs next to the real Termux app</sub></p>

</div>

**<!-- downloads-total -->690<!-- /downloads-total --> total downloads**

![Intelli APK downloads by version](docs/readme/downloads.svg)

The total includes all release files. The bars count APK downloads across all builds of each version, including updates and repeat downloads.

<br>

## Capabilities

Intelli unites a native **Jetpack Compose UI** with a real **Linux environment** and the coding agents you already use. Everything runs on the phone — or, when you want more power, on your PC or your own server, with the phone as the screen.

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Four Agents, One App</h3>
      <p>Antigravity, Claude Code, OpenCode and Codex run inside the app, plus any <strong>ACP agent</strong> you add. Turn each agent on or off in Settings → Agents; an agent that is off does not run.</p>
    </td>
    <td width="50%" valign="top">
      <h3>Bring Your Own Models</h3>
      <p>OpenCode connects to <strong>200+ providers</strong> with your own keys — subscriptions, any OpenAI- or Anthropic-compatible API, local models with Ollama or LM Studio, and free models with no account. Claude Code accepts Anthropic-compatible providers such as OpenRouter, Kimi, DeepSeek and Z.ai (GLM).</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Real Linux Terminal</h3>
      <p>A full Termux-based environment with <code>pkg</code>/<code>apt</code>, bash, Python, Node.js, Git and Go. No root, no proot, full native speed — plus an optional Ubuntu chroot on rooted phones and an X11 Linux desktop.</p>
    </td>
    <td width="50%" valign="top">
      <h3>Editor, Git and Browser</h3>
      <p>Multi-tab code editor with syntax highlighting, find and replace, and a source-control view for clone, diff, commit, pull and push. The built-in browser previews local dev servers and can be driven by the agent through MCP.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Live Agent Chat</h3>
      <p>Streaming replies, collapsible thinking, tool cards, diffs, subagent progress, approvals and the agent's own questions — all as normal chat UI, because the app reads each agent's structured output, not its terminal text.</p>
    </td>
    <td width="50%" valign="top">
      <h3>Edith Voice Assistant</h3>
      <p>Use the whole app hands-free by voice: open projects, switch models, hand over big tasks and hear when they finish, approve risky actions out loud. Off by default; turn it on in Settings → Edith. Full guide: <a href="docs/edith.md">docs/edith.md</a>.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Build Android Apps on the Phone</h3>
      <p>Settings → Android Development sets up Kotlin / Jetpack Compose, Flutter and React Native builds on the phone itself, and the agent can drive them. Builds target arm64 phones.</p>
    </td>
    <td width="50%" valign="top">
      <h3>Connect to PC and Server Mode</h3>
      <p>Pair with <a href="https://github.com/spidertox/Intelli-vscode-extension">Intelli for VS Code</a> and the same chats live on phone and PC. Or run the bridge and agents on your own VPS and keep the phone light — see <a href="#server-mode">Server mode</a>.</p>
    </td>
  </tr>
</table>

<br>

## Inside the Pocket Lab

<table>
  <tr>
    <td width="50%" align="center"><img src="docs/readme/banners/4-agents.svg" alt="Intelli AI with four coding agents: Claude Code, OpenCode, Codex and ACP Agents" width="100%"></td>
    <td width="50%" align="center"><img src="docs/readme/banners/live-reasoning.svg" alt="Live reasoning and to-dos while the agent works" width="100%"></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src="docs/readme/banners/agent-summary.svg" alt="Agent summary with tool cards and token usage" width="100%"></td>
    <td width="50%" align="center"><img src="docs/readme/banners/models-quota.svg" alt="Models and 5-hour / 7-day plan quota" width="100%"></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src="docs/readme/banners/code-editor.svg" alt="Multi-tab code editor with syntax highlighting" width="100%"></td>
    <td width="50%" align="center"><img src="docs/readme/banners/linux-terminal.svg" alt="Native Linux terminal with pkg, Python, Node, Go and Git" width="100%"></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src="docs/readme/banners/browser-mcp.svg" alt="Built-in browser and MCP automation" width="100%"></td>
    <td width="50%" align="center"><img src="docs/readme/banners/one-prompt.svg" alt="Build an app from one prompt" width="100%"></td>
  </tr>
</table>

<br>

## Quickstart

Get up and running in three steps:

### 1. Download and Install

Download the latest APK from [GitHub Releases](https://github.com/spidertox/Intelli/releases) and install it. There is one app, package name `ai.intelli`; it does not need the Termux app and can be installed next to it.

<details>
<summary><b>"App not installed" / "package appears to be invalid"?</b></summary>

- Download the APK again and wait for the download to finish completely — a partial file fails to install.
- Take the normal APK, not the `x86_64` or `chroot` variant, unless you know you need one of those.
- If an older Intelli build signed with a different key is installed, uninstall it first; Android refuses to update an app signed by a different key.

</details>

### 2. Pick an Agent

On first launch, turn on the agents you want in **Settings → Agents** and sign in with each tool's own login:

| Agent | What runs | Sign-in |
| :--- | :--- | :--- |
| **Antigravity** | Google's official `agy` CLI, installed with Google's own installer | Google account |
| **Claude Code** | Anthropic's official `claude` CLI, one process per chat over stream-json | Claude subscription or Anthropic Console |
| **OpenCode** | The open-source agent, through the bridge, with its own providers | API key, device-code sign-in, or free models |
| **Codex** | OpenAI's official `codex` CLI over its `app-server` protocol | ChatGPT account |

Intelli does not include these tools — you install each one from its official source, and your use is covered by that provider's own terms, the same as in a terminal.

### 3. Describe the App

Open a project, describe what you want, and watch every diff as Intelli writes, runs and fixes it. Switch model, effort and permission mode mid-chat; attach images and files; fork, export or share chats; and give every chat standing instructions with **Global context**.

<br>

## More Inside

<details>
<summary><b>Built-in MCP servers</b> — one-tap presets in Settings → MCP Servers, for every agent</summary>

| MCP | What the agent can do |
| :--- | :--- |
| **Browser** | Open, switch and close tabs, click and type on pages, run JavaScript, inspect the DOM, read console logs, take screenshots, upload files, download URLs and control media. |
| **Terminal** | Create terminal sessions, send commands, read output, kill processes, and change the terminal's theme and font. |
| **Android** | Read the screen's UI tree, tap, swipe, scroll, type, press keys, take screenshots, launch and list apps, open intents, and (with ADB) install, uninstall or force-stop apps and run `adb shell`. |
| **Notes & To-dos** | List, read, create, edit and delete your notes and to-do items. |
| **Custom Plugin** | Use the tools of any installed Intelli plugin. |
| **Plugin Developer** | Create, install, test and debug Intelli plugins from the chat. |
| **Edith** | Control the app for the Edith voice mode: speak and ask, run and watch tasks, chats, models, settings, approvals, the IDE and more ([docs/edith.md](docs/edith.md)). |
| **Theme** | List, switch, create, edit, import and export the app's color themes. |
| **Stitch** | Google Stitch UI design, with your own API key. |
| **REA** | Reverse engineering: analyze APKs, Flutter, React Native and native code. Set it up first in **Settings → REA**. |

</details>

<details>
<summary><b>Reverse engineering (REA)</b></summary>

- **Settings → REA** installs [REA](https://github.com/morluto/rea) in an Ubuntu environment inside the app, then any agent can use it through the REA MCP preset.
- The agent can unpack and decompile APKs, and dig into Flutter, React Native and native libraries.
- Two modes: **on demand** (recommended: the agent gets 4 small tools and looks up only the REA tools it needs) or **direct** (every tool listed up front).

</details>

<details>
<summary><b>Custom Intelli plugins</b></summary>

- Plugins are small packages with a `manifest.json` and a JavaScript worker that add MCP tools, and can include Markdown **skills** that teach the agent how to use them.
- They run in the app's own extension host, which implements a large part of the Chrome extension API (`tabs`, `scripting`, `storage`, `debugger` and more), so many Chrome extension workers can be ported.
- Install from a ZIP or a plugin repository on GitHub; enable, disable, reload and update without restarting the app.
- Full SDK, API reference and an example: [extension_docs/](extension_docs/README.md).

</details>

<details>
<summary><b>Ubuntu chroot (rooted phones)</b></summary>

On a rooted phone (Magisk, KernelSU or APatch), the agents and terminal can run in a **real Ubuntu** instead of the built-in environment: `apt`, `glibc` and `sudo`, at full speed, with no proot. Switch any time between **Intelli**, **Ubuntu chroot** and **your server** in **Settings → Where agents run**. Root inside the chroot is root of the phone, so read the risks first. Full guide: **[docs/chroot.md](docs/chroot.md)**.

</details>

<details>
<summary><b>Termux compatibility, X11 desktop and companion apps</b></summary>

Packages, `apt`/`pkg`, the shell and almost everything else work as in Termux, and the common Termux:API commands (`termux-toast`, `termux-clipboard-get`, `termux-notification`, `termux-battery-status`, and more) are built in. For advanced hardware APIs, install Intelli's signed companion app: **[Intelli Termux:API Companion](https://github.com/spidertox/Termux-api/releases)** — it must be Intelli's build for `ai.intelli`, because it shares Intelli's Linux user (`sharedUserId ai.intelli`).

Intelli can also run a Linux desktop (XFCE or LXQt) through its own build of Termux:X11: **Settings → Termux Support → X11 Desktop**, or by hand from the [Intelli Termux:X11 releases](https://github.com/spidertox/Termux-x12/releases/latest).

**How it works without being `com.termux`:** Termux packages are compiled for the fixed path `/data/data/com.termux/files/usr`. Instead of faking that path with proot (which slows down every program), Intelli rewrites `com.termux` to `ai.intelli` in each package as it installs — both names are 10 characters, so binaries keep their layout and everything runs at full native speed from the official Termux repositories.

**This is not a Termux fork.** The app was written from scratch; it uses only Termux's open-source terminal-emulator and terminal-view libraries, plus the Termux bootstrap and package repositories for the Linux environment. The UI, agent integrations, Go bridge, MCP servers and plugin system are Intelli's own code.

</details>

<details>
<summary><b>Notes, languages, backups and updates</b></summary>

- Notes and to-do lists inside the app and in the floating bubble; agents can read and update them through the Notes MCP.
- Every text in the app can be translated. The app ships only English; other languages are community-made and downloaded in **Settings → Language → Get more languages** from [Intelli Languages](https://github.com/spidertox/Intelli-languages).
- Back up and restore the Linux rootfs, projects and chat history to phone storage, with an optional uninstall shield and a guard against **Clear data**.
- In-app update checks, APK updates, and diagnostics: a network inspector, live stream counts and daemon logs.

</details>

<br>

## Architecture

```
┌──────────────────────────────────────────────────────────────────────────┐
│                           Intelli Android app                            │
│         Compose UI · terminal · editor · browser · MCPs · Edith         │
└───────────────────────┬─────────────────────────────────┬────────────────┘
                        │ HTTP / WebSocket                │ HTTP / WS
                        │ localhost:1234                  │ localhost:1235
┌───────────────────────┴────────────────────────┐   ┌────┴────────────────┐
│              agy_ide_bridge (Go)               │   │   Antigravity hub   │
│      Git · files · plugins · agent relays      ├──►│      agy --hub      │
│       starts and supervises every agent        │   │  (Google's agy CLI) │
└───────┬──────────────────┬──────────────────┬──┘   └─────────────────────┘
        │ stream-json      │ HTTP + SSE       │ JSON-RPC (stdio)
        │                  │                  │
┌───────┴────────┐ ┌───────┴────────┐ ┌───────┴────────┐
│  Claude Code   │ │    OpenCode    │ │     Codex      │
│  one process   │ │   one shared   │ │   one shared   │
│    per chat    │ │ opencode serve │ │codex app-server│
└────────────────┘ └────────────────┘ └────────────────┘
```

<br>

## Server Mode

By default everything runs on the phone. In **Server mode** the heavy part — the IDE bridge, the agents, your projects, git and the shell — moves to a Linux server you own (a VPS, a home server, a spare PC), and the phone is only the screen. It is **not a separate APK**: open **Settings → Where agents run** and pick **SSH tunnel** (recommended: nothing but SSH is open to the internet) or **Server** (domain with TLS, full speed, access from other devices).

> [!CAUTION]
> **A server on the internet is a target, and nothing here is guaranteed to be secure.** The bridge gives whoever controls it the power of the server user. This software is young and has **not been independently audited**. Use a dedicated VPS and an unprivileged user, prefer the SSH tunnel, and test your protections yourself.

The full step-by-step guide — both connection modes compared, ready-to-paste nginx, Caddy and Apache configurations, updating and debugging — is here: **[docs/remote-server.md](docs/remote-server.md)**.

<br>

## Migrating from the Old Build

Android treats `ai.intelli` as a different app from the old `com.termux` build, so your files do not move over by themselves:

1. In the old app, open **Settings → Backups & Restore → Back up environment**. Tick *Include SSH keys and sign-ins* to keep your logins (never share that file with anyone). The backup is saved to `Download/Intelli/backups`.
2. Install `ai.intelli` from [Releases](https://github.com/spidertox/Intelli/releases) (v2.0.0 or newer). On its setup screen, choose **From a ZIP file** and pick that backup — every `com.termux` path is rewritten for `ai.intelli` while it restores.
3. Once everything works, uninstall the old app, and delete the backup if it has your sign-ins.

The new app is brand new: a few packages, the Linux desktop (X11) and some `termux-*` commands are still being tested. If something breaks, please [open an issue](https://github.com/spidertox/Intelli/issues).

<br>

## Building from Source

**Requirements:** JDK 17+, Android SDK (API 35, Build Tools 35+) and Go 1.23+ for the bridge.

```bash
git clone https://github.com/spidertox/Intelli.git
cd intelli

# Build the termux variant
./gradlew assembleTermuxDebug

# Or build every variant
./scripts/build_all_apks.sh
```

APKs are written to `app/build/outputs/apk/<variant>/<buildType>/` and `build/outputs/apk_all/`.

<details>
<summary><b>Project structure</b></summary>

```text
intelli/
├── app/src/main/
│   ├── java/ai/intelli/
│   │   ├── data/          # Agent backends (agy, claude, opencode, codex), terminal, ADB, automation, notes, updater
│   │   ├── domain/        # Chat models and parsing
│   │   └── ui/            # Compose screens: chat, IDE, browser, notes, settings
│   ├── java/com/termux/   # Termux terminal-view widget
│   ├── java/ai/intelli/app/  # entry points the Termux tools call (termux-open, termux-wake-lock, …)
│   └── assets/browser-runtime/  # Extension host and Chrome API for plugins
├── agy_ide_bridge/        # Go bridge: agy hub, Claude Code relay, Git, plugins
├── extensions/            # Bundled plugins
├── extension_docs/        # Plugin SDK documentation and examples
├── scripts/               # Build, backup and restore scripts
└── version.json           # Version and changelog used by the in-app updater
```

</details>

<br>

## The SpiderTox Family

Intelli comes in parts that link to each other:

| Project | What it is | Repository |
| :--- | :--- | :--- |
| **Intelli** (Android app) | The coding agents, a Linux terminal, an editor and a browser on your phone. With **Connect to PC** it also uses the agents of a PC that runs Intelli for VS Code. | [spidertox/Intelli](https://github.com/spidertox/Intelli) |
| **Intelli for VS Code** | The same agents and chat in a VS Code sidebar. Its **Connect phone** lets the app on your phone use them. | [spidertox/Intelli-vscode-extension](https://github.com/spidertox/Intelli-vscode-extension) · install: [VS Code Marketplace](https://marketplace.visualstudio.com/items?itemName=spidertox.intelli-vscode-extension), [Open VSX](https://open-vsx.org/extension/spidertox/Intelli-vscode-extension) |
| **Intelli Browser Bridge** (Chrome extension) | Lets agents in Intelli for VS Code use your real Chrome. Not needed by the Android app, which has its own browser. | [spidertox/Intelli-browser-extension](https://github.com/spidertox/Intelli-browser-extension) · not in the Chrome Web Store yet: installed with *Load unpacked* from Intelli for VS Code |
| **Intelli Languages** | The app's translations, made by the people who use it and downloaded from **Settings → Language → Get more languages** (the app ships only English). | [spidertox/Intelli-languages](https://github.com/spidertox/Intelli-languages) |
| **Intelli mini apps** | The official mini apps (Habits, Pocket Notes, Sky, Gallery, Focus, Dev Toolbox, Explorer, Showcase), installed from **Mini Apps → Get apps**, plus the guide to building and publishing your own. These are for showcase only, not for use, and will be removed in future. | [spidertox/Intelli-mini-apps](https://github.com/spidertox/Intelli-mini-apps) |

**Other similar apps:** Intelli not the right fit? [**Mobile Harness**](https://github.com/techjarves/Mobile-Harness) runs Claude Code, DeepSeek and Antigravity agents in an Ubuntu (PRoot) workspace, and [**AndroidHarness**](https://github.com/Sanuu7/AndroidHarness) is a native app with its own coding agent, free built-in models and offline models.

<br>

## Community

Issues, ideas and pull requests are welcome. **Translations** go to [Intelli Languages](https://github.com/spidertox/Intelli-languages). For help or bug reports, open a thread in [GitHub Issues](https://github.com/spidertox/Intelli/issues), join the [Discord](https://discord.gg/TvtxRqtPv), or hear about new releases first on [Telegram](https://t.me/spidertoxlabs).

**Docs and guides:** the user guide lives on the [website](https://spidertox.github.io/Intelli/) — how to install and set up Intelli, every screen and setting, the agents, MCP, plugins, mini apps, how-to guides and troubleshooting. Its source is [spidertox/Intelli_website](https://github.com/spidertox/Intelli_website), and every docs page has an **Edit this page on GitHub** link. There is also a [promo page](https://spidertox.github.io/Intelli/promo.html), a [Dev.to story](https://dev.to/spidertox/how-i-built-a-mobile-workspace-to-run-claude-code-and-ai-agents-on-android-4p14) about building Intelli, the [Plugin SDK](extension_docs/README.md) and the [User Guide](user_docs/README.md).

<details>
<summary><b>Analytics</b></summary>

Official release builds of Intelli use [PostHog](https://posthog.com) (US Cloud) for anonymous product analytics, feature flags, scrubbed error tracking, and masked mobile session replay. It uses an anonymous deterministic install UUID (never your raw Android ID, account email, or name) and strips API keys, tokens, URL query parameters, IP addresses, and local file paths before upload.

Session Replay masks all text inputs, images, Private Space (`FLAG_SECURE`), credentials/SSH forms, chat messages/composers, and terminal views by default, with Logcat capture disabled (`captureLogcat = false`). Debug builds without an explicit developer token and unofficial/repacked builds do not send telemetry. You can opt out anytime in **Settings → About → Telemetry & Crash Diagnostics**; see the [Privacy Policy](docs/privacy.html#telemetry) for details.

</details>

<details>
<summary><b>Disclaimer</b></summary>

Intelli is an independent project. It is not affiliated with, endorsed by or sponsored by Google, Anthropic, OpenAI, OpenCode or any other AI provider. Antigravity, Claude, Claude Code, Codex and other product names are trademarks of their owners and are used here only to say which tools the app works with.

Intelli does not include these tools. You install each one from its official source and sign in with that tool's own login, and the app gives you an interface on top of it. Your use of each tool and account is covered by that provider's own terms, the same as when you use the tool from a terminal.

Intelli is free software, provided as is, without warranty, as described in the [license](LICENSE).

</details>

<br>

---

<div align="center">

**Intelli AI** — spun by [SpiderTox Labs](https://spidertox-labs.pages.dev/)

*Code anywhere. Even on a phone.*

</div>

## License

Copyright (C) 2026 [SpiderTox Labs](https://spidertox-labs.pages.dev/) ([GitHub](https://github.com/spidertox/spidertox-labs)) · spidertox. Licensed under the [GNU General Public License v3.0](LICENSE) or any later version.
