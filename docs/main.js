/* Intelli AI Website Interactive Controller (Laya Liquid Glass Edition · Maintainer: KRISHNA) */

document.addEventListener('DOMContentLoaded', () => {
  const root = document.documentElement;
  const reducedMotion = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  /* ==================== 1. Paper / Midnight Theme Toggle ==================== */
  const themeBtn = document.getElementById('themeToggleBtn');
  const iconSun = document.getElementById('themeIconSun');
  const iconMoon = document.getElementById('themeIconMoon');
  const themeLabel = document.getElementById('themeToggleLabel');
  const themeColorMeta = document.querySelector('meta[name="theme-color"]');

  function syncThemeUi() {
    const isLight = root.getAttribute('data-theme') !== 'dark';
    if (iconSun && iconMoon) {
      iconSun.style.display = isLight ? 'none' : 'block';
      iconMoon.style.display = isLight ? 'block' : 'none';
    }
    if (themeLabel) {
      themeLabel.textContent = isLight ? 'Midnight' : 'Paper';
    }
    if (themeColorMeta) {
      themeColorMeta.setAttribute('content', isLight ? '#FEF1CF' : '#061238');
    }
  }
  syncThemeUi();

  themeBtn?.addEventListener('click', () => {
    const next = root.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
    root.setAttribute('data-theme', next);
    try { localStorage.setItem('intelli-theme', next); } catch (_) {}
    syncThemeUi();
  });

  /* ==================== 2. Obsidian Pill Specular Sheen Tracking ==================== */
  document.addEventListener('pointermove', (e) => {
    const pill = e.target?.closest?.('.og-pill');
    if (!pill) return;
    const rect = pill.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    const gx = Math.max(0, Math.min(100, ((e.clientX - rect.left) / rect.width) * 100));
    const gy = Math.max(0, Math.min(100, ((e.clientY - rect.top) / rect.height) * 100));
    pill.style.setProperty('--gx', `${gx.toFixed(1)}%`);
    pill.style.setProperty('--gy', `${gy.toFixed(1)}%`);
  }, { passive: true });

  /* ==================== 3. Smooth Ambient Drizzle Canvas ==================== */
  const ambientBtn = document.getElementById('ambientToggleBtn');
  const ambientCanvas = document.getElementById('ambientCanvas');
  let ambientOn = !reducedMotion;

  function syncAmbientBtn() {
    if (!ambientBtn) return;
    ambientBtn.classList.toggle('rain-active', ambientOn);
    ambientBtn.setAttribute('aria-pressed', String(ambientOn));
    ambientBtn.title = ambientOn ? 'Ambient drizzle: On' : 'Ambient drizzle: Off';
  }
  syncAmbientBtn();

  if (ambientCanvas) {
    const ctx = ambientCanvas.getContext('2d');
    const drops = [];
    let rafId = 0;

    function resizeCanvas() {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const w = window.innerWidth;
      const h = window.innerHeight;
      ambientCanvas.width = Math.floor(w * dpr);
      ambientCanvas.height = Math.floor(h * dpr);
      if (ctx) ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const targetCount = Math.min(54, Math.max(22, Math.floor(w / 26)));
      while (drops.length < targetCount) {
        drops.push({
          x: Math.random() * w,
          y: Math.random() * h,
          len: 14 + Math.random() * 22,
          vy: 2.8 + Math.random() * 3.4,
          vx: -0.35 - Math.random() * 0.25,
          alpha: 0.08 + Math.random() * 0.16
        });
      }
      if (drops.length > targetCount) drops.length = targetCount;
    }

    function drawFrame() {
      if (!ctx || !ambientOn || document.hidden) {
        rafId = 0;
        return;
      }
      const w = window.innerWidth;
      const h = window.innerHeight;
      ctx.clearRect(0, 0, w, h);
      const isLight = root.getAttribute('data-theme') !== 'dark';
      ctx.lineCap = 'round';
      ctx.lineWidth = 1.1;

      for (let i = 0; i < drops.length; i++) {
        const d = drops[i];
        ctx.strokeStyle = isLight
          ? `rgba(0, 50, 168, ${(d.alpha * 0.55).toFixed(3)})`
          : `rgba(254, 241, 207, ${d.alpha.toFixed(3)})`;
        ctx.beginPath();
        ctx.moveTo(d.x, d.y);
        ctx.lineTo(d.x + d.vx * 3, d.y + d.len);
        ctx.stroke();

        d.x += d.vx;
        d.y += d.vy;
        if (d.y > h + 30) {
          d.y = -24;
          d.x = Math.random() * (w + 60);
        }
        if (d.x < -20) d.x = w + 10;
      }
      rafId = window.requestAnimationFrame(drawFrame);
    }

    function startOrStopCanvas() {
      if (!ctx) return;
      if (ambientOn && !document.hidden) {
        if (!rafId) {
          resizeCanvas();
          rafId = window.requestAnimationFrame(drawFrame);
        }
      } else {
        if (rafId) {
          window.cancelAnimationFrame(rafId);
          rafId = 0;
        }
        ctx.clearRect(0, 0, window.innerWidth, window.innerHeight);
      }
    }

    window.addEventListener('resize', resizeCanvas, { passive: true });
    document.addEventListener('visibilitychange', startOrStopCanvas);
    ambientBtn?.addEventListener('click', () => {
      ambientOn = !ambientOn;
      syncAmbientBtn();
      startOrStopCanvas();
    });
    startOrStopCanvas();
  }

  /* ==================== 4. Mobile Navigation Bottom Sheet ==================== */
  const mobileMenuBtn = document.getElementById('mobileMenuBtn');
  const mobileSheetBackdrop = document.getElementById('mobileSheetBackdrop');
  const mobileSheetClose = document.getElementById('mobileSheetClose');

  function setSheetOpen(open) {
    if (!mobileSheetBackdrop || !mobileMenuBtn) return;
    mobileSheetBackdrop.classList.toggle('open', open);
    mobileMenuBtn.setAttribute('aria-expanded', String(open));
    document.body.style.overflow = open ? 'hidden' : '';
  }

  mobileMenuBtn?.addEventListener('click', () => {
    setSheetOpen(!mobileSheetBackdrop?.classList.contains('open'));
  });
  mobileSheetClose?.addEventListener('click', () => setSheetOpen(false));
  mobileSheetBackdrop?.addEventListener('click', (e) => {
    if (e.target === mobileSheetBackdrop) setSheetOpen(false);
  });
  mobileSheetBackdrop?.querySelectorAll('a').forEach((link) => {
    link.addEventListener('click', () => setSheetOpen(false));
  });

  /* ==================== 5. Smooth Scroll Reveal Observer ==================== */
  const revealNodes = document.querySelectorAll('.reveal-up');
  if (!reducedMotion && 'IntersectionObserver' in window) {
    const observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add('is-visible');
          observer.unobserve(entry.target);
        }
      });
    }, { threshold: 0.08, rootMargin: '0px 0px -36px 0px' });

    revealNodes.forEach((node) => {
      if (!node.classList.contains('is-visible')) observer.observe(node);
    });
  } else {
    revealNodes.forEach((node) => node.classList.add('is-visible'));
  }

  /* ==================== 6. Interactive Hero Live Workspace Stage ==================== */
  const STAGE_VIEWS = {
    workspace: {
      img: 'readme/screens/workspace-preview.svg',
      alt: 'Intelli AI workspace showing code editor, browser preview, Claude Code chat, fastfetch terminal, and model picker',
      note: 'Five surfaces inside one standalone workspace'
    },
    chat: {
      img: 'readme/screens/chat_agent_working.webp',
      alt: 'Live reasoning blocks, tool cards, and edits in Intelli AI chat',
      note: 'Structured tool approval & streaming reasoning blocks'
    },
    terminal: {
      img: 'readme/screens/terminal-fastfetch-intelli.svg',
      alt: 'Native-speed Linux terminal running fastfetch inside Intelli AI',
      note: 'Native Termux & Ubuntu bash without proot overhead'
    },
    editor: {
      img: 'readme/screens/code_editor.webp',
      alt: 'Multi-tab mobile code editor with syntax highlighting and Git diff',
      note: 'Multi-tab syntax editor, Git diff & one-tap run'
    }
  };

  const stageTabs = document.querySelectorAll('.phone-tab-btn');
  const heroStageImg = document.getElementById('heroStageImg');
  const heroStageNote = document.getElementById('heroStageNote');
  const heroStageFrame = document.getElementById('heroStageFrame');

  stageTabs.forEach((btn) => {
    btn.addEventListener('click', () => {
      const view = STAGE_VIEWS[btn.dataset.stage];
      if (!view || !heroStageImg) return;
      stageTabs.forEach((t) => {
        const active = t === btn;
        t.classList.toggle('active', active);
        t.setAttribute('aria-selected', String(active));
      });
      heroStageImg.style.opacity = '0.45';
      heroStageImg.src = view.img;
      heroStageImg.alt = view.alt;
      if (heroStageNote) heroStageNote.textContent = view.note;
      window.setTimeout(() => { heroStageImg.style.opacity = '1'; }, 120);
    });
  });

  heroStageFrame?.addEventListener('click', () => {
    if (heroStageImg) openSingleLightbox(heroStageImg.src, heroStageNote ? heroStageNote.textContent : 'Intelli AI Preview');
  });

  /* ==================== 7. Agent Workbench Switcher ==================== */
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

  agentPhoneFrame?.addEventListener('click', () => {
    if (agentImg) openSingleLightbox(agentImg.src, agentTitle ? agentTitle.textContent : 'Preview');
  });

  /* ==================== 8. Runtime Environments Switcher ==================== */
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

    if (runtimeBadge) runtimeBadge.textContent = r.badge;
    runtimeTitle.textContent = r.title;
    if (runtimeDesc) runtimeDesc.textContent = r.desc;

    if (runtimeDocLink) {
      if (r.docHref) {
        runtimeDocLink.href = r.docHref;
        runtimeDocLink.textContent = r.docLabel;
        runtimeDocLink.style.display = 'inline-flex';
      } else {
        runtimeDocLink.style.display = 'none';
      }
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

  /* ==================== 9. Built-in MCP Explorer ==================== */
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

  /* ==================== 10. Screenshot Gallery + Keyboard Lightbox ==================== */
  const filterBtns = document.querySelectorAll('.filter-btn');
  const galleryCards = Array.from(document.querySelectorAll('#galleryGrid .gallery-card'));
  const galleryCount = document.getElementById('galleryCount');

  function visibleCards() {
    return galleryCards.filter((c) => c.style.display !== 'none');
  }

  filterBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      filterBtns.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('active', active);
        b.classList.toggle('og-cobalt', active);
        b.classList.toggle('og-smoked', !active);
      });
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
    if (e.key === 'Escape') {
      if (mobileSheetBackdrop?.classList.contains('open')) setSheetOpen(false);
      if (lightboxModal?.classList.contains('open')) closeLightbox();
      return;
    }
    if (!lightboxModal?.classList.contains('open')) return;
    if (e.key === 'ArrowLeft') stepLightbox(-1);
    else if (e.key === 'ArrowRight') stepLightbox(1);
  });

  /* ==================== 11. Release Variant Picker, Magnetic Slide-to-Download & Live version.json ==================== */
  let currentReleaseVersion = '2.0.17';
  let currentVariant = 'standard';

  const VARIANT_META = {
    standard: {
      suffix: '',
      title: 'Standard Android (Recommended)',
      desc: 'ARM64 & ARMv7 · Built-in Termux Linux, no root'
    },
    chroot: {
      suffix: '-chroot',
      title: 'Ubuntu Chroot Edition (Rooted)',
      desc: 'ARM64 · Bundles Linux bridge for Ubuntu rootfs'
    },
    x86_64: {
      suffix: '-x86_64',
      title: 'x86_64 Emulator & ChromeOS',
      desc: 'x86_64 · Built-in Termux + Chroot Linux bridge'
    }
  };

  const variantButtons = document.querySelectorAll('.variant-option');
  const variantTitleText = document.getElementById('variantTitleText');
  const variantFileText = document.getElementById('variantFileText');
  const variantDescText = document.getElementById('variantDescText');
  const directApkBtn = document.getElementById('directApkBtn');
  const directApkLabel = document.getElementById('directApkLabel');
  const navVersionPill = document.getElementById('navVersionPill');
  const heroReleaseLabel = document.getElementById('heroReleaseLabel');
  const heroDownloadLabel = document.getElementById('heroDownloadLabel');
  const releaseHeading = document.getElementById('releaseHeading');
  const stageVersionText = document.getElementById('stageVersionText');
  const cornerStatusText = document.getElementById('cornerStatusText');
  const changelogVersionText = document.getElementById('changelogVersionText');
  const changelogList = document.getElementById('changelogList');
  const changelogToggle = document.getElementById('changelogToggle');
  const changelogChevron = document.getElementById('changelogChevron');

  const slideTrack = document.getElementById('slideDownloadTrack');
  const slideWake = document.getElementById('slideDownloadWake');
  const slidePuck = document.getElementById('slideDownloadPuck');
  const slideLabel = document.getElementById('slideDownloadLabel');
  const copyApkBtn = document.getElementById('copyApkBtn');
  const copyApkLabel = document.getElementById('copyApkLabel');
  const copyApkSat = document.getElementById('copyApkSat');
  const copyApkSatText = document.getElementById('copyApkSatText');

  function getActiveApkInfo() {
    const meta = VARIANT_META[currentVariant] || VARIANT_META.standard;
    const apkName = `Intelli-v${currentReleaseVersion}${meta.suffix}.apk`;
    const url = `https://github.com/spidertox/Intelli/releases/download/v${encodeURIComponent(currentReleaseVersion)}/${encodeURIComponent(apkName)}`;
    return { apkName, url, meta };
  }

  function refreshReleaseLinks() {
    const { apkName, url, meta } = getActiveApkInfo();
    if (directApkBtn) directApkBtn.href = url;
    if (directApkLabel) directApkLabel.textContent = `Get ${apkName}`;
    if (variantTitleText) variantTitleText.textContent = meta.title;
    if (variantFileText) variantFileText.textContent = apkName;
    if (variantDescText) variantDescText.textContent = meta.desc;
    if (slideLabel && !slideTrack?.classList.contains('done')) {
      slideLabel.textContent = `Slide to Download · ${apkName}`;
    }
    if (copyApkSatText) copyApkSatText.textContent = apkName;
    if (navVersionPill) navVersionPill.textContent = `v${currentReleaseVersion}`;
    if (heroReleaseLabel) heroReleaseLabel.textContent = `Package ai.intelli · v${currentReleaseVersion} · Standalone`;
    if (heroDownloadLabel) heroDownloadLabel.textContent = `Download Intelli AI v${currentReleaseVersion}`;
    if (releaseHeading) releaseHeading.textContent = `Intelli AI v${currentReleaseVersion}`;
    if (stageVersionText) stageVersionText.textContent = `INTELLI · v${currentReleaseVersion}`;
    if (cornerStatusText) cornerStatusText.textContent = `ai.intelli · v${currentReleaseVersion}`;
    if (changelogVersionText) changelogVersionText.textContent = `v${currentReleaseVersion}`;
  }
  refreshReleaseLinks();

  variantButtons.forEach((btn) => {
    btn.addEventListener('click', () => {
      currentVariant = btn.dataset.variant || 'standard';
      variantButtons.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('active', active);
        b.setAttribute('aria-checked', String(active));
        b.classList.remove('og-cobalt', 'og-ruby', 'og-smoked');
        if (active) {
          b.classList.add(b.dataset.variant === 'chroot' ? 'og-ruby' : 'og-cobalt');
        } else {
          b.classList.add('og-smoked');
        }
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

  /* Magnetic Slide-to-Download Physics */
  if (slideTrack && slideWake && slidePuck && slideLabel) {
    let dragging = false;
    let startX = 0;
    let maxTravel = 0;
    let currentOffset = 0;
    let done = false;
    let resetTimer = null;

    function updateSlidePosition(offsetPx) {
      const clamped = Math.max(0, Math.min(maxTravel || 1, offsetPx));
      currentOffset = clamped;
      slidePuck.style.transform = `translate3d(${clamped}px, -50%, 0)`;
      slideWake.style.width = `${Math.max(48, clamped + 48)}px`;
      const pct = maxTravel > 0 ? Math.round((clamped / maxTravel) * 100) : 0;
      slideTrack.setAttribute('aria-valuenow', String(pct));
    }

    function completeSlide() {
      const { apkName, url } = getActiveApkInfo();
      done = true;
      maxTravel = Math.max(40, slideTrack.clientWidth - slidePuck.offsetWidth - 10);
      updateSlidePosition(maxTravel);
      slideTrack.classList.add('done');
      slideLabel.textContent = `Downloading · ${apkName}`;
      window.open(url, '_blank', 'noopener,noreferrer');

      if (resetTimer) window.clearTimeout(resetTimer);
      resetTimer = window.setTimeout(() => {
        done = false;
        slideTrack.classList.remove('done');
        slidePuck.style.transition = 'transform 0.42s cubic-bezier(0.34, 1.56, 0.64, 1)';
        slideWake.style.transition = 'width 0.42s cubic-bezier(0.34, 1.56, 0.64, 1)';
        updateSlidePosition(0);
        slideLabel.textContent = `Slide to Download · ${getActiveApkInfo().apkName}`;
        window.setTimeout(() => {
          slidePuck.style.transition = '';
          slideWake.style.transition = '';
        }, 440);
      }, 3200);
    }

    slideTrack.addEventListener('pointerdown', (e) => {
      if (done) return;
      dragging = true;
      maxTravel = Math.max(40, slideTrack.clientWidth - slidePuck.offsetWidth - 10);
      startX = e.clientX - currentOffset;
      slidePuck.style.transition = '';
      slideWake.style.transition = '';
      slideTrack.setPointerCapture?.(e.pointerId);
    });

    slideTrack.addEventListener('pointermove', (e) => {
      if (!dragging || done) return;
      updateSlidePosition(e.clientX - startX);
    });

    const endDrag = () => {
      if (!dragging || done) return;
      dragging = false;
      if (maxTravel > 0 && currentOffset >= maxTravel * 0.82) {
        completeSlide();
      } else {
        slidePuck.style.transition = 'transform 0.38s cubic-bezier(0.34, 1.56, 0.64, 1)';
        slideWake.style.transition = 'width 0.38s cubic-bezier(0.34, 1.56, 0.64, 1)';
        updateSlidePosition(0);
      }
    };

    slideTrack.addEventListener('pointerup', endDrag);
    slideTrack.addEventListener('pointercancel', endDrag);
    slideTrack.addEventListener('keydown', (e) => {
      if (done) return;
      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        completeSlide();
      }
    });
  }

  /* Orbiting Copy APK URL Satellite */
  let copyApkTimer = null;
  copyApkBtn?.addEventListener('click', async () => {
    const { url, apkName } = getActiveApkInfo();
    try {
      await navigator.clipboard.writeText(url);
      if (copyApkSatText) copyApkSatText.textContent = apkName;
      copyApkBtn.classList.remove('og-smoked');
      copyApkBtn.classList.add('og-violet', 'og-show-bubbles');
      copyApkSat?.classList.add('open');
      if (copyApkLabel) copyApkLabel.textContent = 'Copied URL';
      if (copyApkTimer) window.clearTimeout(copyApkTimer);
      copyApkTimer = window.setTimeout(() => {
        copyApkBtn.classList.remove('og-violet', 'og-show-bubbles');
        copyApkBtn.classList.add('og-smoked');
        copyApkSat?.classList.remove('open');
        if (copyApkLabel) copyApkLabel.textContent = 'Copy APK URL';
      }, 2600);
    } catch (_) {}
  });

  // Sync version number & changelog directly from spidertox/Intelli main/version.json
  fetch('https://raw.githubusercontent.com/spidertox/Intelli/main/version.json', { cache: 'no-store' })
    .then((res) => (res.ok ? res.json() : null))
    .then((data) => {
      if (!data || typeof data.version_name !== 'string') return;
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
    .catch(() => { /* static fallback remains intact */ });

  /* ==================== 12. Build Terminal Tabs & Copy Satellite ==================== */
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
    let timer = null;
    btn.addEventListener('click', async () => {
      const target = document.getElementById(btn.dataset.copyTarget);
      const sat = btn.dataset.sat ? document.getElementById(btn.dataset.sat) : null;
      const textEl = btn.querySelector('span');
      if (!target) return;
      try {
        await navigator.clipboard.writeText(target.textContent || '');
        btn.classList.remove('og-smoked');
        btn.classList.add('og-violet', 'og-show-bubbles');
        sat?.classList.add('open');
        if (textEl) textEl.textContent = 'Copied';
        if (timer) window.clearTimeout(timer);
        timer = window.setTimeout(() => {
          btn.classList.remove('og-violet', 'og-show-bubbles');
          btn.classList.add('og-smoked');
          sat?.classList.remove('open');
          if (textEl) textEl.textContent = 'Copy';
        }, 2200);
      } catch (_) {}
    });
  });

  /* ==================== 13. Interactive Promo Player Sync ==================== */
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
        pauseBtn.classList.toggle('og-emerald', !isPaused);
        pauseBtn.classList.toggle('og-cobalt', isPaused);
        pauseBtn.setAttribute('aria-pressed', String(isPaused));
      }
      if (Number.isFinite(index)) {
        setActiveChapter(index);
      }
    });
  }
});

