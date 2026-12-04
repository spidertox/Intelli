/* Intelli AI Website Interactive Controller (Maintainer: KRISHNA) */

document.addEventListener('DOMContentLoaded', () => {
  const root = document.documentElement;

  /* ==================== 1. Theme Toggle ==================== */
  const themeBtn = document.getElementById('themeToggleBtn');
  const iconSun = document.getElementById('themeIconSun');
  const iconMoon = document.getElementById('themeIconMoon');
  const themeColorMeta = document.querySelector('meta[name="theme-color"]');

  function syncThemeUi() {
    const isLight = root.getAttribute('data-theme') === 'light';
    if (iconSun && iconMoon) {
      iconSun.style.display = isLight ? 'block' : 'none';
      iconMoon.style.display = isLight ? 'none' : 'block';
    }
    if (themeColorMeta) {
      themeColorMeta.setAttribute('content', isLight ? '#f7f9fc' : '#0a0d14');
    }
  }
  syncThemeUi();

  if (themeBtn) {
    themeBtn.addEventListener('click', () => {
      const next = root.getAttribute('data-theme') === 'light' ? 'dark' : 'light';
      if (next === 'light') {
        root.setAttribute('data-theme', 'light');
      } else {
        root.removeAttribute('data-theme');
      }
      try { localStorage.setItem('intelli-theme', next); } catch (_) {}
      syncThemeUi();
    });
  }

  /* ==================== 2. Mobile Navigation ==================== */
  const mobileMenuBtn = document.getElementById('mobileMenuBtn');
  const navLinks = document.getElementById('navLinks');

  function setMenuOpen(open) {
    if (!navLinks || !mobileMenuBtn) return;
    navLinks.classList.toggle('open', open);
    mobileMenuBtn.setAttribute('aria-expanded', String(open));
  }

  if (mobileMenuBtn && navLinks) {
    mobileMenuBtn.addEventListener('click', (e) => {
      e.stopPropagation();
      setMenuOpen(!navLinks.classList.contains('open'));
    });

    navLinks.querySelectorAll('a').forEach((link) => {
      link.addEventListener('click', () => setMenuOpen(false));
    });

    document.addEventListener('click', (e) => {
      if (navLinks.classList.contains('open') && !navLinks.contains(e.target) && e.target !== mobileMenuBtn) {
        setMenuOpen(false);
      }
    });
  }

  /* ==================== 3. Agent Workbench Switcher ==================== */
  const AGENTS = {
    claude: {
      title: 'Claude Code',
      lead: 'Runs Anthropic\'s official claude CLI inside the Linux environment, talking over its structured stream-json protocol—one independent CLI process per chat.',
      points: [
        'One-tap third-party Anthropic-compatible presets for OpenRouter, DeepSeek, Kimi (Moonshot), and Z.ai (GLM)',
        'Live prompt-cache countdown timer, context-window meter, and 5-hour / 7-day plan limit gauges',
        'Thinking effort controls, permission presets, CLAUDE.md memory, and custom plugin marketplaces'
      ],
      note: 'Protocol: claude stream-json  |  Settings > Claude Code',
      img: 'readme/screens/chat_agent_working.webp',
      alt: 'Claude Code live thinking, to-do checklist, and file edits inside Intelli AI'
    },
    agy: {
      title: 'Antigravity (agy)',
      lead: 'Google\'s official agy binary communicating over type-safe Square Wire gRPC hub mode via agy_ide_bridge—zero fragile terminal scraping.',
      points: [
        'Live model quota breakdown across Flash, Pro, Ultra, and partner models',
        'Cloud Agents (Remote Agents) support to run chats on a Google cloud environment',
        'Per-project security presets for command execution, file access, skills, and MCP servers'
      ],
      note: 'Protocol: Wire gRPC Hub  |  Settings > Antigravity',
      img: 'readme/screens/agent_picker.webp',
      alt: 'Agent picker inside Intelli AI showing Antigravity, Claude Code, OpenCode, and Codex'
    },
    opencode: {
      title: 'OpenCode',
      lead: 'Open-source coding agent built into the bridge workflow, giving you unified access to 200+ providers, subscription logins, and local endpoints.',
      points: [
        'Quick sign-in for ChatGPT / OpenAI, GitHub Copilot, Claude subscription, xAI, and OpenRouter',
        'Full-screen custom provider editor supporting Ollama, LM Studio, vLLM, LiteLLM, or free tool-calling models',
        'Fetch model capabilities (Images, Reasoning, Tools) directly from your endpoint or models.dev'
      ],
      note: 'Protocol: OpenCode Bridge Server  |  Settings > OpenCode',
      img: 'readme/screens/model_picker_usage.webp',
      alt: 'Model picker with usage meters inside Intelli AI'
    },
    codex: {
      title: 'Codex',
      lead: 'Runs OpenAI\'s official codex CLI (pkg install codex on phone, GitHub release binary on VPS) using the app-server protocol used by the IDE extension.',
      points: [
        'Sign in with your ChatGPT account via browser or device code flow',
        'Supports Plan mode, /review of uncommitted changes, /compact, /fork, and turn queueing while busy',
        'In-chat file & command approval cards plus local or HTTP MCP servers'
      ],
      note: 'Protocol: codex app-server  |  Settings > Codex',
      img: 'readme/screens/chat_agent_summary.webp',
      alt: 'Agent turn summary with tool steps and token telemetry inside Intelli AI'
    }
  };

  const agentTabs = document.querySelectorAll('.agent-tab');
  const agentTitle = document.getElementById('agentTitle');
  const agentLead = document.getElementById('agentLead');
  const agentPoints = document.getElementById('agentPoints');
  const agentNote = document.getElementById('agentNote');
  const agentImg = document.getElementById('agentImg');
  const agentPhoneFrame = document.getElementById('agentPhoneFrame');

  function makeCheckIcon() {
    const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    svg.setAttribute('width', '16');
    svg.setAttribute('height', '16');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('fill', 'none');
    svg.setAttribute('stroke', 'currentColor');
    svg.setAttribute('stroke-width', '2.2');
    svg.setAttribute('stroke-linecap', 'round');
    svg.setAttribute('stroke-linejoin', 'round');
    const poly = document.createElementNS('http://www.w3.org/2000/svg', 'polyline');
    poly.setAttribute('points', '20 6 9 17 4 12');
    svg.appendChild(poly);
    return svg;
  }

  function renderAgent(key) {
    const data = AGENTS[key];
    if (!data || !agentTitle || !agentLead || !agentPoints || !agentNote || !agentImg) return;

    agentTabs.forEach((btn) => {
      const match = btn.dataset.agent === key;
      btn.classList.toggle('active', match);
      btn.setAttribute('aria-selected', String(match));
    });

    agentTitle.textContent = data.title;
    agentLead.textContent = data.lead;
    agentPoints.replaceChildren();
    data.points.forEach((txt) => {
      const li = document.createElement('li');
      li.appendChild(makeCheckIcon());
      const span = document.createElement('span');
      span.textContent = txt;
      li.appendChild(span);
      agentPoints.appendChild(li);
    });
    agentNote.textContent = data.note;
    agentImg.src = data.img;
    agentImg.alt = data.alt;
  }

  if (agentTabs.length) {
    renderAgent('claude');
    agentTabs.forEach((btn) => {
      btn.addEventListener('click', () => renderAgent(btn.dataset.agent));
    });
  }

  if (agentPhoneFrame && agentImg) {
    agentPhoneFrame.addEventListener('click', () => {
      openSingleLightbox(agentImg.src, agentTitle ? agentTitle.textContent : 'Preview');
    });
  }

  /* ==================== 4. Runtime Environments Switcher ==================== */
  const RUNTIMES = {
    phone: {
      badge: 'Default · ai.intelli',
      title: 'Termux packages at native speed—with no proot overhead.',
      desc: 'Instead of faking filesystem paths with proot, Intelli AI patches com.termux to ai.intelli byte-for-byte in bootstrap files, binaries, and dpkg hooks. Both names are 10 characters long, so native ELF layouts stay intact while Termux itself can remain installed beside it.',
      docHref: '',
      docLabel: '',
      facts: [
        ['Root needed', 'No'],
        ['Packages', 'pkg / apt (Termux repos)'],
        ['Bridge binary', 'Bundled ARM64 / x86_64'],
        ['Isolation', 'App sandbox (ai.intelli)']
      ]
    },
    chroot: {
      badge: 'Rooted Phones · Real Ubuntu',
      title: 'Real Ubuntu 22.04 / 24.04 / 26.04 with glibc, apt, and sudo.',
      desc: 'On Magisk, KernelSU, or APatch devices, install genuine Ubuntu rootfs on /data with SHA-256 verification. Mounts live inside a private namespace by default so outside apps cannot browse Ubuntu internals, while OTG USB drives and Linux toolchains run at bare-metal speed.',
      docHref: 'guide.html?doc=chroot',
      docLabel: 'Read Ubuntu chroot guide →',
      facts: [
        ['Root needed', 'Yes (Magisk / KernelSU / APatch)'],
        ['Packages', 'Ubuntu apt + full glibc'],
        ['Install location', '/data/local/intelli/<name>'],
        ['APK variant', 'Intelli-vX.Y.Z-chroot.apk']
      ]
    },
    server: {
      badge: 'Server Mode · Remote VPS',
      title: 'Run heavy repos and agents on your VPS; keep the phone light.',
      desc: 'Connect directly or through an encrypted SSH tunnel to agy_ide_bridge running on any Linux server. Chats, file explorer, terminal sessions, and builds execute on the remote machine while Android acts purely as a low-latency workspace.',
      docHref: 'guide.html?doc=remote-server',
      docLabel: 'Read Server mode setup →',
      facts: [
        ['Transport', 'HTTP / Wire gRPC or SSH Tunnel'],
        ['Storage on phone', 'Minimal (chats cache only)'],
        ['Supported OS', 'Linux x86_64 / arm64 server'],
        ['Switch time', 'One tap in Settings']
      ]
    },
    pc: {
      badge: 'Connect to PC · VS Code',
      title: 'Pair with Intelli for VS Code and continue desktop chats anywhere.',
      desc: 'Start an Antigravity, Claude Code, Codex, or OpenCode session in VS Code on Windows, macOS, or Linux, and control it live from your phone over scoped SSH keys paired via a 6-digit SPAKE2 exchange—no exposed ports or stored passwords.',
      docHref: 'guide.html?doc=connect-to-pc-protocol',
      docLabel: 'Read pairing protocol spec →',
      facts: [
        ['Discovery', 'mDNS Nearby PCs or host'],
        ['Pairing crypto', '6-digit SPAKE2 + SSH key'],
        ['File transfer', 'Copy/cut between Phone & PC'],
        ['Desktop side', 'Intelli-vscode-extension']
      ]
    }
  };

  const runtimeTabs = document.querySelectorAll('.runtime-tab');
  const runtimeBadge = document.getElementById('runtimeBadge');
  const runtimeTitle = document.getElementById('runtimeTitle');
  const runtimeDesc = document.getElementById('runtimeDesc');
  const runtimeDocLink = document.getElementById('runtimeDocLink');
  const runtimeFacts = document.getElementById('runtimeFacts');

  function renderRuntime(key) {
    const r = RUNTIMES[key];
    if (!r || !runtimeTitle || !runtimeFacts) return;

    runtimeTabs.forEach((btn) => {
      const match = btn.dataset.runtime === key;
      btn.classList.toggle('active', match);
      btn.setAttribute('aria-selected', String(match));
    });

    runtimeBadge.textContent = r.badge;
    runtimeTitle.textContent = r.title;
    runtimeDesc.textContent = r.desc;

    if (r.docHref) {
      runtimeDocLink.href = r.docHref;
      runtimeDocLink.textContent = r.docLabel;
      runtimeDocLink.style.display = 'inline-flex';
    } else {
      runtimeDocLink.style.display = 'none';
    }

    runtimeFacts.replaceChildren();
    r.facts.forEach(([label, value]) => {
      const row = document.createElement('div');
      row.className = 'runtime-fact';
      const k = document.createElement('span');
      k.textContent = label;
      const v = document.createElement('strong');
      v.textContent = value;
      row.append(k, v);
      runtimeFacts.appendChild(row);
    });
  }

  if (runtimeTabs.length) {
    renderRuntime('phone');
    runtimeTabs.forEach((btn) => {
      btn.addEventListener('click', () => renderRuntime(btn.dataset.runtime));
    });
  }

  /* ==================== 5. Built-in MCP Explorer ==================== */
  const MCP_DETAILS = {
    browser: ['Browser MCP', 'Open, switch, and inspect tabs; click or type on pages, execute JavaScript, capture screenshots, upload files, and read console errors directly inside the built-in browser.'],
    terminal: ['Terminal MCP', 'Spawn PTY terminal sessions, send shell commands, stream output, stop processes, and adjust terminal fonts and color themes.'],
    android: ['Android Automation MCP', 'Read the device UI tree, tap, swipe, scroll, type, launch intents, and (with Wireless ADB, Shizuku, or Root) install, force-stop, or run shell tools.'],
    jarvis: ['Jarvis MCP', 'Lets your agent speak replies, run background voice tasks, inspect chats, open files/projects, and confirm approvals hands-free.'],
    notes: ['Notes & To-dos MCP', 'Read, search, create, and update markdown notes and checklists shared between your chats and floating overlay bubble.'],
    plugins: ['Custom Plugins MCP', 'Exposes MCP tools packaged inside third-party ZIP or GitHub Intelli plugins running in the built-in Chrome-API-compatible extension host.'],
    plugindev: ['Plugin Developer MCP', 'Scaffold, validate, live-reload, and test custom JS plugins right from chat without restarting Intelli AI.'],
    theme: ['Theme MCP', 'Create, edit, preview, import, and export custom light and dark UI color palettes live during a conversation.'],
    stitch: ['Google Stitch MCP', 'Connects Google Stitch UI design workflows using your own API key.'],
    rea: ['REA MCP', 'Reverse engineering environment (installed on demand in Ubuntu) for unpacking APKs and inspecting Flutter, React Native, and native binaries.']
  };

  const mcpPills = document.querySelectorAll('.mcp-pill');
  const mcpDetailBox = document.getElementById('mcpDetailBox');
  mcpPills.forEach((pill) => {
    pill.addEventListener('click', () => {
      const entry = MCP_DETAILS[pill.dataset.mcp];
      if (!entry || !mcpDetailBox) return;
      mcpPills.forEach((p) => p.classList.remove('active'));
      pill.classList.add('active');
      mcpDetailBox.replaceChildren();
      const strong = document.createElement('strong');
      strong.textContent = entry[0] + ': ';
      mcpDetailBox.append(strong, document.createTextNode(entry[1]));
    });
  });

  /* ==================== 6. Screenshot Gallery + Keyboard Lightbox ==================== */
  const filterBtns = document.querySelectorAll('.filter-btn');
  const galleryCards = Array.from(document.querySelectorAll('#galleryGrid .gallery-card'));
  const galleryCount = document.getElementById('galleryCount');

  function visibleCards() {
    return galleryCards.filter((c) => c.style.display !== 'none');
  }

  filterBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      filterBtns.forEach((b) => b.classList.remove('active'));
      btn.classList.add('active');
      const f = btn.dataset.filter;
      galleryCards.forEach((card) => {
        card.style.display = (f === 'all' || card.dataset.category === f) ? 'flex' : 'none';
      });
      if (galleryCount) {
        const n = visibleCards().length;
        galleryCount.textContent = n === 1 ? '1 highlight' : `${n} highlights`;
      }
    });
  });

  const lightboxModal = document.getElementById('lightboxModal');
  const lightboxImg = document.getElementById('lightboxImg');
  const lightboxTitle = document.getElementById('lightboxTitle');
  const lightboxCounter = document.getElementById('lightboxCounter');
  const lightboxClose = document.getElementById('lightboxClose');
  const lightboxPrev = document.getElementById('lightboxPrev');
  const lightboxNext = document.getElementById('lightboxNext');

  let lightboxItems = [];
  let lightboxIndex = 0;

  function updateLightboxFrame() {
    const item = lightboxItems[lightboxIndex];
    if (!item || !lightboxImg) return;
    lightboxImg.src = item.src;
    lightboxImg.alt = item.title;
    if (lightboxTitle) lightboxTitle.textContent = item.title;
    if (lightboxCounter) {
      lightboxCounter.textContent = lightboxItems.length > 1 ? `${lightboxIndex + 1} / ${lightboxItems.length}` : '';
    }
    const multi = lightboxItems.length > 1;
    if (lightboxPrev) lightboxPrev.style.display = multi ? 'inline-flex' : 'none';
    if (lightboxNext) lightboxNext.style.display = multi ? 'inline-flex' : 'none';
  }

  function openGalleryLightbox(startCard) {
    const cards = visibleCards();
    lightboxItems = cards.map((card) => ({
      src: card.querySelector('img')?.src || '',
      title: card.querySelector('h4')?.textContent || ''
    }));
    lightboxIndex = Math.max(0, cards.indexOf(startCard));
    updateLightboxFrame();
    lightboxModal?.classList.add('open');
    document.body.style.overflow = 'hidden';
  }

  function openSingleLightbox(src, title) {
    lightboxItems = [{ src, title }];
    lightboxIndex = 0;
    updateLightboxFrame();
    lightboxModal?.classList.add('open');
    document.body.style.overflow = 'hidden';
  }

  function closeLightbox() {
    lightboxModal?.classList.remove('open');
    document.body.style.overflow = '';
  }

  function stepLightbox(delta) {
    if (lightboxItems.length <= 1) return;
    lightboxIndex = (lightboxIndex + delta + lightboxItems.length) % lightboxItems.length;
    updateLightboxFrame();
  }

  galleryCards.forEach((card) => {
    card.addEventListener('click', () => openGalleryLightbox(card));
  });

  lightboxClose?.addEventListener('click', closeLightbox);
  lightboxPrev?.addEventListener('click', () => stepLightbox(-1));
  lightboxNext?.addEventListener('click', () => stepLightbox(1));

  lightboxModal?.addEventListener('click', (e) => {
    if (e.target === lightboxModal) closeLightbox();
  });

  let touchStartX = null;
  lightboxModal?.addEventListener('touchstart', (e) => {
    touchStartX = e.changedTouches[0]?.clientX ?? null;
  }, { passive: true });
  lightboxModal?.addEventListener('touchend', (e) => {
    if (touchStartX === null) return;
    const dx = (e.changedTouches[0]?.clientX ?? touchStartX) - touchStartX;
    touchStartX = null;
    if (Math.abs(dx) > 45) stepLightbox(dx < 0 ? 1 : -1);
  }, { passive: true });

  document.addEventListener('keydown', (e) => {
    if (!lightboxModal?.classList.contains('open')) return;
    if (e.key === 'Escape') closeLightbox();
    else if (e.key === 'ArrowLeft') stepLightbox(-1);
    else if (e.key === 'ArrowRight') stepLightbox(1);
  });

  /* ==================== 7. Release Variant Picker & Live version.json ==================== */
  let currentReleaseVersion = '2.0.7';
  let currentVariant = 'standard';

  const VARIANT_SUFFIX = {
    standard: '',
    chroot: '-chroot',
    x86_64: '-x86_64'
  };

  const variantButtons = document.querySelectorAll('.variant-option');
  const directApkBtn = document.getElementById('directApkBtn');
  const directApkLabel = document.getElementById('directApkLabel');
  const navVersionPill = document.getElementById('navVersionPill');
  const heroReleaseLabel = document.getElementById('heroReleaseLabel');
  const heroDownloadLabel = document.getElementById('heroDownloadLabel');
  const releaseHeading = document.getElementById('releaseHeading');
  const changelogVersionText = document.getElementById('changelogVersionText');
  const changelogList = document.getElementById('changelogList');
  const changelogToggle = document.getElementById('changelogToggle');
  const changelogChevron = document.getElementById('changelogChevron');

  function refreshReleaseLinks() {
    const suffix = VARIANT_SUFFIX[currentVariant] ?? '';
    const apkName = `Intelli-v${currentReleaseVersion}${suffix}.apk`;
    const url = `https://github.com/spidertox/Intelli/releases/download/v${encodeURIComponent(currentReleaseVersion)}/${encodeURIComponent(apkName)}`;

    if (directApkBtn) directApkBtn.href = url;
    if (directApkLabel) directApkLabel.textContent = `Download ${apkName}`;
    if (navVersionPill) navVersionPill.textContent = `v${currentReleaseVersion}`;
    if (heroReleaseLabel) heroReleaseLabel.textContent = `Package ai.intelli · Standalone v${currentReleaseVersion}`;
    if (heroDownloadLabel) heroDownloadLabel.textContent = `Download Intelli AI v${currentReleaseVersion}`;
    if (releaseHeading) releaseHeading.textContent = `Intelli AI v${currentReleaseVersion}`;
    if (changelogVersionText) changelogVersionText.textContent = `v${currentReleaseVersion}`;
  }

  variantButtons.forEach((btn) => {
    btn.addEventListener('click', () => {
      currentVariant = btn.dataset.variant || 'standard';
      variantButtons.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('active', active);
        b.setAttribute('aria-checked', String(active));
      });
      refreshReleaseLinks();
    });
  });

  if (changelogToggle && changelogList) {
    changelogToggle.addEventListener('click', () => {
      const open = changelogList.style.display !== 'none';
      changelogList.style.display = open ? 'none' : 'flex';
      changelogToggle.setAttribute('aria-expanded', String(!open));
      if (changelogChevron) changelogChevron.textContent = open ? '+' : '−';
    });
  }

  // Sync version number & changelog directly from spidertox/Intelli main/version.json
  fetch('https://raw.githubusercontent.com/spidertox/Intelli/main/version.json', { cache: 'no-store' })
    .then((res) => (res.ok ? res.json() : null))
    .then((data) => {
      if (!data || typeof data.version_name !== 'string') return;
      // Show stable release on the main website download card (matching GitHub "Latest")
      currentReleaseVersion = data.version_name.trim() || currentReleaseVersion;
      refreshReleaseLinks();
      if (Array.isArray(data.changelog) && data.changelog.length && changelogList) {
        changelogList.replaceChildren();
        data.changelog.forEach((item) => {
          if (typeof item !== 'string') return;
          const li = document.createElement('li');
          li.textContent = item;
          changelogList.appendChild(li);
        });
      }
    })
    .catch(() => { /* static v2.0.7 fallback remains intact */ });

  /* ==================== 8. Build Terminal Tabs & Copy ==================== */
  const BUILD_SNIPPETS = {
    release: `# Clone with termux-am submodule
git clone --recurse-submodules https://github.com/spidertox/Intelli.git
cd Intelli

# Build standard, chroot, or x86_64 APKs
./scripts/build_all_apks.sh --release
./scripts/build_all_apks.sh --release --chroot`,
    tests: `# Sync version info & run Go IDE bridge tests
cp version.json agy_ide_bridge/pkg/buildinfo/version.json
cd agy_ide_bridge && go test ./...

# Build debug APK or run Kotlin unit tests
./gradlew assembleDebug
./gradlew :app:testDebugUnitTest --tests "ai.intelli.data.local.*"`
  };

  const termTabs = document.querySelectorAll('.term-tab');
  const buildSnippet = document.getElementById('buildSnippet');

  termTabs.forEach((tab) => {
    tab.addEventListener('click', () => {
      const mode = tab.dataset.term;
      if (!BUILD_SNIPPETS[mode] || !buildSnippet) return;
      termTabs.forEach((t) => t.classList.remove('active'));
      tab.classList.add('active');
      buildSnippet.textContent = BUILD_SNIPPETS[mode];
    });
  });

  document.querySelectorAll('.copy-btn').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const target = document.getElementById(btn.dataset.copyTarget);
      if (!target) return;
      try {
        await navigator.clipboard.writeText(target.textContent || '');
        const prev = btn.textContent;
        btn.textContent = 'Copied';
        setTimeout(() => { btn.textContent = prev; }, 1600);
      } catch (_) {}
    });
  });

  // 9. Interactive Promo Player Sync
  const promoFrame = document.getElementById('promoFrame');
  if (promoFrame) {
    const stepCounter = document.getElementById('promoStepCounter');
    const sceneTitle = document.getElementById('promoSceneTitle');
    const prevBtn = document.getElementById('promoPrevBtn');
    const pauseBtn = document.getElementById('promoPauseBtn');
    const nextBtn = document.getElementById('promoNextBtn');
    const restartBtn = document.getElementById('promoRestartBtn');
    const chapterButtons = Array.from(document.querySelectorAll('#promoChapters .promo-chapter-btn'));
    let pendingSlide = null;

    const sendPromoCommand = (action, index) => {
      promoFrame.contentWindow?.postMessage(
        { type: 'promo-control', action, index },
        '*'
      );
    };

    const setActiveChapter = (activeIndex) => {
      chapterButtons.forEach((btn) => {
        const isActive = Number(btn.dataset.slide) === activeIndex;
        btn.classList.toggle('active', isActive);
        btn.setAttribute('aria-pressed', String(isActive));
      });
    };

    prevBtn?.addEventListener('click', () => sendPromoCommand('prev'));
    nextBtn?.addEventListener('click', () => sendPromoCommand('next'));
    restartBtn?.addEventListener('click', () => sendPromoCommand('restart'));
    pauseBtn?.addEventListener('click', () => sendPromoCommand('toggle'));

    chapterButtons.forEach((btn) => {
      btn.addEventListener('click', () => {
        const idx = Number(btn.dataset.slide);
        if (!Number.isFinite(idx)) return;
        pendingSlide = idx;
        setActiveChapter(idx);
        sendPromoCommand('goto', idx);
      });
    });

    promoFrame.addEventListener('load', () => {
      if (pendingSlide !== null) {
        sendPromoCommand('goto', pendingSlide);
        pendingSlide = null;
      }
    });

    window.addEventListener('message', (event) => {
      if (event.source !== promoFrame.contentWindow) return;
      if (event.origin !== window.location.origin && event.origin !== 'null') return;
      const data = event.data;
      if (!data || data.type !== 'promo-state') return;

      const index = Number(data.index);
      const total = Number(data.total);
      if (stepCounter && Number.isFinite(index) && Number.isFinite(total)) {
        stepCounter.textContent = `Scene ${index + 1} / ${total}`;
      }
      if (sceneTitle && typeof data.title === 'string') {
        sceneTitle.textContent = data.title;
      }
      if (pauseBtn) {
        const isPaused = Boolean(data.paused);
        pauseBtn.textContent = isPaused ? 'Play' : 'Pause';
        pauseBtn.setAttribute('aria-pressed', String(isPaused));
      }
      if (Number.isFinite(index)) {
        setActiveChapter(index);
      }
    });
  }
});
