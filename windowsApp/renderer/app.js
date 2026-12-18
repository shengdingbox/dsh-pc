(function () {
  'use strict';

  const api = window.whaleness;
  const {
    ConversationState,
    normalizeRawEvent,
    normalizeLiveEvent,
    normalizeEpoch,
    failureText,
    readImageAttachment,
  } = window.DshProtocol;
  const Markdown = window.DshMarkdown;

  const $ = (id) => document.getElementById(id);
  const esc = (value) => Markdown.escapeHtml(value);

  /* ------------------------------------------------------------------ */
  /* Icons                                                               */
  /* ------------------------------------------------------------------ */

  const ICON_PATHS = {
    plus: '<path d="M12 5v14M5 12h14"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/>',
    settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .34 1.87l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.7 1.7 0 0 0-1.87-.34 1.7 1.7 0 0 0-1 1.55V21a2 2 0 1 1-4 0v-.09a1.7 1.7 0 0 0-1.11-1.55 1.7 1.7 0 0 0-1.87.34l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.7 1.7 0 0 0 .34-1.87 1.7 1.7 0 0 0-1.55-1H3a2 2 0 1 1 0-4h.09A1.7 1.7 0 0 0 4.64 8.9a1.7 1.7 0 0 0-.34-1.87l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.7 1.7 0 0 0 1.87.34H9a1.7 1.7 0 0 0 1-1.55V3a2 2 0 1 1 4 0v.09a1.7 1.7 0 0 0 1 1.55 1.7 1.7 0 0 0 1.87-.34l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.7 1.7 0 0 0-.34 1.87V9a1.7 1.7 0 0 0 1.55 1H21a2 2 0 1 1 0 4h-.09a1.7 1.7 0 0 0-1.51 1z"/>',
    hosts: '<rect x="3" y="4" width="18" height="7" rx="2"/><rect x="3" y="13" width="18" height="7" rx="2"/><path d="M7 7.5h.01M7 16.5h.01"/>',
    chevron: '<path d="M6 9l6 6 6-6"/>',
    send: '<path d="M12 19V5M6 11l6-6 6 6"/>',
    stop: '<rect x="7" y="7" width="10" height="10" rx="2" fill="currentColor" stroke="none"/>',
    attach: '<rect x="3" y="4" width="18" height="16" rx="3"/><circle cx="8.5" cy="9.5" r="1.6"/><path d="M21 15l-5-4.5L5 20"/>',
    close: '<path d="M6 6l12 12M18 6L6 18"/>',
    copy: '<rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15V5a2 2 0 0 1 2-2h10"/>',
    edit: '<path d="M4 20h4L19 9l-4-4L4 16v4z"/><path d="M13.5 6.5l4 4"/>',
    archive: '<rect x="3" y="4" width="18" height="4" rx="1.5"/><path d="M5 8v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8M10 12h4"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 7.5h.01"/>',
    refresh: '<path d="M20 11a8 8 0 0 0-14.5-4.5L4 8M4 4v4h4M4 13a8 8 0 0 0 14.5 4.5L20 16M20 20v-4h-4"/>',
    folder: '<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7z"/>',
    trash: '<path d="M4 7h16M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M10 11v6M14 11v6"/>',
    warn: '<path d="M12 3l9.5 16.5H2.5L12 3z"/><path d="M12 9v5M12 17h.01"/>',
    paste: '<rect x="8" y="3" width="8" height="4" rx="1"/><path d="M8 5H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2"/>',
    link: '<path d="M10 13a5 5 0 0 0 7.5.5l2-2a5 5 0 0 0-7-7l-1.2 1.2"/><path d="M14 11a5 5 0 0 0-7.5-.5l-2 2a5 5 0 0 0 7 7l1.2-1.2"/>',
    check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  };

  function icon(name, size = 16, strokeWidth = 1.7) {
    const path = ICON_PATHS[name] || '';
    return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="${strokeWidth}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${path}</svg>`;
  }

  /* ------------------------------------------------------------------ */
  /* State                                                               */
  /* ------------------------------------------------------------------ */

  function emptyInfo() {
    return {
      sessionId: null,
      models: null,
      modelsLoading: false,
      modelsError: null,
      selectedProvider: null,
      selectedModel: null,
      selectedEffort: null,
      permissions: null,
      permissionsLoading: false,
      permissionsError: null,
      usage: null,
      stats: null,
      usageLoading: false,
      usageError: null,
    };
  }

  const state = {
    bootstrap: null,
    profiles: [],
    selectedProfileId: null,
    activeProfileId: null,
    settings: {
      theme: 'system',
      fontSize: 100,
      notifications: true,
      sendMode: 'queue',
      sidebarWidth: 300,
      showReasoning: true,
      showContext: true,
    },
    gateway: {
      status: 'disconnected',
      profileId: null,
      endpoint: null,
      gatewayName: null,
      capabilities: [],
      reconnectAttempt: 0,
      willReconnect: false,
      lastError: null,
      latencyMs: null,
    },
    workspaces: [],
    workspacesLoaded: false,
    archivedIds: new Set(),
    pinnedIds: [],
    sessions: [],
    sessionsLoaded: false,
    host: {},
    selectedSessionId: null,
    restoreSessionId: null,
    conversations: new Map(),
    sessionTitles: new Map(),
    pendingQuestions: new Map(),
    pendingApprovals: new Map(),
    pendingCreates: new Map(),
    drafts: new Map(),
    pendingImages: new Map(),
    questionDrafts: new Map(),
    attachmentCache: new Map(),
    attachmentInflight: new Set(),
    searchQuery: '',
    modal: null,
    infoOpen: false,
    info: emptyInfo(),
    pendingHistorySessionId: null,
    scrollPinned: true,
    preserveScrollOnNextRender: false,
    chatRenderScheduled: false,
    sidebarRenderScheduled: false,
    pairDraft: '',
    pairError: '',
    lastWorkspaceId: null,
  };

  /* ------------------------------------------------------------------ */
  /* Helpers                                                             */
  /* ------------------------------------------------------------------ */

  function uuid() {
    if (globalThis.crypto && typeof globalThis.crypto.randomUUID === 'function') {
      return globalThis.crypto.randomUUID();
    }
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
      const random = (Math.random() * 16) | 0;
      const value = char === 'x' ? random : (random & 0x3) | 0x8;
      return value.toString(16);
    });
  }

  function errorMessage(error) {
    let message = error && error.message ? error.message : String(error);
    let guard = 0;
    while (guard < 4 && message.startsWith('Error: ')) {
      message = message.slice(7);
      guard += 1;
    }
    if (message.startsWith('Error invoking remote method')) {
      const index = message.indexOf("': ");
      if (index >= 0) message = message.slice(index + 3);
    }
    for (const prefix of ['Error: ', 'PairingError: ']) {
      if (message.startsWith(prefix)) message = message.slice(prefix.length);
    }
    return message || '操作失败';
  }

  function isConnected() {
    return state.gateway.status === 'connected';
  }

  function currentProfile() {
    const id = state.activeProfileId || state.selectedProfileId;
    return state.profiles.find((profile) => profile.localId === id) || null;
  }

  function profileDisplayName(profile, useLiveName = true) {
    if (!profile) return '未选择主机';
    if (profile.alias) return profile.alias;
    if (useLiveName && state.gateway.status === 'connected' && state.gateway.profileId === profile.localId && state.gateway.gatewayName) {
      return state.gateway.gatewayName;
    }
    return profile.gatewayName || 'DeepSeek Harness';
  }

  function methodLabel(endpoint) {
    if (!endpoint) return '';
    const hostMatch = endpoint.match(/^[a-z]+:\/\/(\[[^\]]+\]|[^/:]+)/i);
    const host = (hostMatch ? hostMatch[1] : '').replace(/[\[\]]/g, '').toLowerCase();
    if (!host) return '';
    const local =
      host === 'localhost' ||
      host === '::1' ||
      host.endsWith('.local') ||
      host.startsWith('fc') ||
      host.startsWith('fd') ||
      host.startsWith('fe80:') ||
      /^10\./.test(host) ||
      /^127\./.test(host) ||
      /^192\.168\./.test(host) ||
      /^169\.254\./.test(host) ||
      (() => {
        const parts = host.split('.');
        if (parts.length !== 4) return false;
        const a = Number(parts[0]);
        const b = Number(parts[1]);
        return (a === 172 && b >= 16 && b <= 31) || (a === 100 && b >= 64 && b <= 127);
      })();
    if (host.endsWith('.ts.net') || host.startsWith('fd7a:115c:a1e0:') || /^100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\./.test(host)) {
      return 'Tailscale';
    }
    return local ? '局域网' : '公网';
  }

  function formatBytes(bytes) {
    if (!Number.isFinite(bytes) || bytes < 0) return '';
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(bytes < 10240 ? 1 : 0)} KB`;
    return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  }

  function formatNumber(value) {
    if (typeof value !== 'number' || !Number.isFinite(value)) return '0';
    return value.toLocaleString('zh-CN');
  }

  function formatDuration(ms) {
    if (typeof ms !== 'number' || !Number.isFinite(ms)) return '—';
    if (ms < 1000) return `${Math.round(ms)} ms`;
    if (ms < 60000) return `${(ms / 1000).toFixed(1)} 秒`;
    return `${Math.floor(ms / 60000)} 分 ${Math.round((ms % 60000) / 1000)} 秒`;
  }

  function relativeTime(epochSeconds) {
    const seconds = normalizeEpoch(epochSeconds);
    const now = Date.now() / 1000;
    const diff = Math.max(0, now - seconds);
    if (diff < 60) return '刚刚';
    if (diff < 3600) return `${Math.floor(diff / 60)} 分钟前`;
    if (diff < 86400) return `${Math.floor(diff / 3600)} 小时前`;
    if (diff < 86400 * 7) return `${Math.floor(diff / 86400)} 天前`;
    const date = new Date(seconds * 1000);
    const nowDate = new Date();
    if (date.getFullYear() === nowDate.getFullYear()) {
      return `${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
    }
    return `${date.getFullYear()}/${String(date.getMonth() + 1).padStart(2, '0')}/${String(date.getDate()).padStart(2, '0')}`;
  }

  function formatClock(epochSeconds) {
    const seconds = normalizeEpoch(epochSeconds);
    const date = new Date(seconds * 1000);
    const now = new Date();
    const time = `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
    if (date.toDateString() === now.toDateString()) return time;
    return `${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')} ${time}`;
  }

  function reasonLabel(displayReason, reason) {
    if (displayReason && typeof displayReason === 'object') {
      for (const key of ['zh-CN', 'zh', 'en']) {
        const value = displayReason[key];
        if (typeof value === 'string' && value.trim()) return value;
      }
      const first = Object.values(displayReason).find((value) => typeof value === 'string' && value.trim());
      if (first) return first;
    }
    return typeof reason === 'string' && reason.trim() ? reason : '';
  }

  function safeSend(frame) {
    try {
      api.sendGateway(frame);
      return true;
    } catch (error) {
      toast(errorMessage(error), 'error');
      return false;
    }
  }

  /* ------------------------------------------------------------------ */
  /* Toasts, notifications, lightbox                                     */
  /* ------------------------------------------------------------------ */

  let lastToast = { message: '', kind: '', at: 0 };

  function toast(message, kind = 'info', timeout = 4200) {
    const root = $('toast-root');
    if (!root) return;
    const now = Date.now();
    if (now - lastToast.at < 900 && lastToast.message === message && lastToast.kind === kind) return;
    lastToast = { message, kind, at: now };
    const element = document.createElement('div');
    element.className = `toast ${kind}`;
    element.innerHTML = `<span class="toast-dot"></span><span>${esc(message)}</span>`;
    element.addEventListener('click', () => element.remove());
    root.appendChild(element);
    while (root.children.length > 5) root.firstElementChild.remove();
    setTimeout(() => {
      element.style.opacity = '0';
      element.style.transition = 'opacity 0.2s';
      setTimeout(() => element.remove(), 220);
    }, timeout);
  }

  function notifyDesktop(title, body) {
    if (!state.settings.notifications) return;
    api.notify({ title, body }).catch(() => {});
  }

  function openLightbox(src) {
    const lightbox = $('lightbox');
    lightbox.innerHTML = `<button type="button" class="lightbox-close" data-action="close-lightbox">${icon('close', 18)}</button><img src="${esc(src)}" alt="">`;
    lightbox.hidden = false;
  }

  function closeLightbox() {
    $('lightbox').hidden = true;
    $('lightbox').innerHTML = '';
  }

  /* ------------------------------------------------------------------ */
  /* Theme & appearance                                                  */
  /* ------------------------------------------------------------------ */

  function effectiveTheme() {
    if (state.settings.theme === 'light' || state.settings.theme === 'dark') return state.settings.theme;
    return window.matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark';
  }

  function applyAppearance() {
    const theme = effectiveTheme();
    document.documentElement.dataset.theme = theme;
    const dark = theme === 'dark';
    const scale = Math.min(140, Math.max(85, Number(state.settings.fontSize) || 100)) / 100;
    document.documentElement.style.setProperty('--font-scale', String(scale));
    api.setTitleBarColors({
      color: dark ? '#081a2e' : '#eef4fb',
      symbolColor: dark ? '#dbe9ff' : '#17304f',
    }).catch(() => {});
  }

  /* ------------------------------------------------------------------ */
  /* Conversation data                                                   */
  /* ------------------------------------------------------------------ */

  function getConv(sessionId) {
    if (!sessionId) return null;
    let conv = state.conversations.get(sessionId);
    if (!conv) {
      conv = new ConversationState(sessionId);
      conv.openDetails = new Set();
      conv.pendingSends = [];
      conv.pendingSending = false;
      conv.subscribed = false;
      state.conversations.set(sessionId, conv);
    }
    if (!conv.openDetails) conv.openDetails = new Set();
    return conv;
  }

  function getSelectedConv() {
    return state.selectedSessionId ? getConv(state.selectedSessionId) : null;
  }

  function findSession(sessionId) {
    let session = state.sessions.find((item) => item.id === sessionId);
    if (!session) {
      const conv = state.conversations.get(sessionId);
      session = {
        id: sessionId,
        updatedAt: Date.now() / 1000,
        running: conv ? conv.running : false,
        blank: false,
        parentSessionId: null,
        origin: null,
        cwd: null,
        agentPreset: null,
        serverTitle: null,
        isLocal: true,
      };
      state.sessions.push(session);
    }
    return session;
  }

  function sessionTitle(session) {
    if (!session) return '会话';
    const override = state.sessionTitles.get(session.id);
    if (override && override.title) return override.title;
    if (session.serverTitle) return session.serverTitle;
    if (session.blank) return '新会话';
    return `会话 ${session.id.replace(/^session-/, '').slice(0, 12)}`;
  }

  function sessionRunning(session) {
    if (!session) return false;
    const conv = state.conversations.get(session.id);
    return Boolean(session.running || (conv && conv.running));
  }

  function sessionWorkspace(session) {
    if (!session) return null;
    return (
      state.workspaces.find(
        (ws) =>
          (Array.isArray(ws.sessionIds) && ws.sessionIds.includes(session.id)) ||
          (session.workspaceId && ws.workspaceId === session.workspaceId) ||
          (session.cwd && ws.path && session.cwd === ws.path)
      ) || null
    );
  }

  /* ------------------------------------------------------------------ */
  /* Gateway actions                                                     */
  /* ------------------------------------------------------------------ */

  function subscribeSession(sessionId) {
    if (!isConnected() || !sessionId) return;
    if (!safeSend({ type: 'subscribe', sessionId })) return;
    const conv = state.conversations.get(sessionId);
    if (conv) conv.subscribed = false;
  }

  function requestHistoryLatest(conv) {
    if (!isConnected() || !conv) return;
    if (conv.loaded && conv.loading) return;
    if (!conv.loaded) {
      conv.loading = true;
      conv.error = null;
    }
    conv.loadingOlder = false;
    state.pendingHistorySessionId = conv.sessionId;
    const ok = safeSend({
      type: 'history',
      sessionId: conv.sessionId,
      maxMessages: 60,
      maxBytes: 4 * 1024 * 1024,
    });
    if (!ok) {
      conv.loading = false;
      conv.error = '发送历史请求失败';
    }
  }

  function loadOlderHistory() {
    const conv = getSelectedConv();
    if (!conv || conv.loadingOlder || conv.loading) return;
    if (!conv.nextBeforeSeq && conv.nextBeforeSeq !== 0) {
      conv.hasMore = false;
      renderMessages();
      return;
    }
    conv.loadingOlder = true;
    renderMessages();
    state.pendingHistorySessionId = conv.sessionId;
    const ok = safeSend({
      type: 'history',
      sessionId: conv.sessionId,
      maxMessages: 60,
      beforeSeq: conv.nextBeforeSeq,
      historyFormatVersion: conv.historyFormatVersion ?? state.gateway.historyFormatVersion ?? 1,
      maxBytes: 4 * 1024 * 1024,
    });
    if (!ok) {
      conv.loadingOlder = false;
      renderMessages();
    }
  }

  function selectSession(sessionId) {
    if (!sessionId) {
      state.selectedSessionId = null;
      renderAll();
      return;
    }
    if (state.selectedSessionId !== sessionId) capturePendingInputs();
    const session = findSession(sessionId);
    state.selectedSessionId = sessionId;
    state.scrollPinned = true;
    state.infoOpen = false;
    state.info = emptyInfo();
    const conv = getConv(sessionId);
    conv.openDetails = conv.openDetails || new Set();
    loadComposerForSession(composerKey());
    renderAll();
    if (isConnected()) {
      subscribeSession(sessionId);
      requestHistoryLatest(conv);
      renderMessages();
    }
    setTimeout(() => {
      if (state.selectedSessionId === sessionId) $('composer-input')?.focus();
    }, 30);
    void session;
  }

  function resetConnectionData() {
    if (state.selectedSessionId) state.restoreSessionId = state.selectedSessionId;
    state.workspaces = [];
    state.workspacesLoaded = false;
    state.archivedIds = new Set();
    state.pinnedIds = [];
    state.sessions = [];
    state.sessionsLoaded = false;
    state.host = {};
    state.selectedSessionId = null;
    state.conversations.clear();
    for (const pending of state.pendingCreates.values()) clearTimeout(pending.timeout);
    state.pendingCreates.clear();
    state.pendingQuestions.clear();
    state.pendingApprovals.clear();
    state.questionDrafts.clear();
    state.attachmentInflight.clear();
    state.infoOpen = false;
    state.info = emptyInfo();
    state.pendingHistorySessionId = null;
    state.scrollPinned = true;
    state.preserveScrollOnNextRender = false;
    if (state.modal && (state.modal.type === 'new-session' || state.modal.type === 'rename-session')) {
      state.modal = null;
      renderModal();
    }
  }

  function handleGatewayConnected(gateway) {
    state.activeProfileId = gateway.profileId || state.activeProfileId;
    state.selectedProfileId = gateway.profileId || state.selectedProfileId;
    state.pendingQuestions.clear();
    state.pendingApprovals.clear();
    state.questionDrafts.clear();
    state.attachmentInflight.clear();
    state.sessionsLoaded = false;
    state.workspacesLoaded = false;
    safeSend({ type: 'workspaces' });
    safeSend({ type: 'sessions' });
    safeSend({ type: 'host' });
  }

  /* ------------------------------------------------------------------ */
  /* Session actions                                                     */
  /* ------------------------------------------------------------------ */

  function openNewSessionModal(workspaceId) {
    if (!isConnected()) {
      toast('尚未连接网关，无法新建会话', 'error');
      return;
    }
    const workspaceKey =
      workspaceId ||
      state.lastWorkspaceId ||
      (state.workspaces.find((ws) => ws.workspaceId === state.lastWorkspaceId)?.workspaceId ?? state.workspaces[0]?.workspaceId ?? '');
    state.modal = { type: 'new-session', workspaceId: workspaceKey, creating: false, error: '' };
    renderModal();
  }

  function submitNewSession() {
    const modal = state.modal;
    if (!modal || modal.type !== 'new-session' || modal.creating) return;
    if (!isConnected()) {
      modal.error = '尚未连接网关';
      renderModal();
      return;
    }
    modal.creating = true;
    modal.error = '';
    renderModal();
    const requestId = uuid();
    const workspaceId = modal.workspaceId || null;
    const timeout = setTimeout(() => {
      if (!state.pendingCreates.has(requestId)) return;
      state.pendingCreates.delete(requestId);
      if (state.modal && state.modal.type === 'new-session' && state.modal.requestId === requestId) {
        state.modal.creating = false;
        state.modal.error = '创建会话超时，请重试';
        renderModal();
      }
    }, 20000);
    state.pendingCreates.set(requestId, { workspaceId, timeout });
    modal.requestId = requestId;
    const frame = { type: 'session-create', requestId };
    if (workspaceId) frame.workspaceId = workspaceId;
    try {
      api.sendGateway(frame);
    } catch (error) {
      clearTimeout(timeout);
      state.pendingCreates.delete(requestId);
      modal.creating = false;
      modal.error = errorMessage(error);
      renderModal();
    }
  }

  function handleSessionCreated(frame) {
    const requestId = frame.requestId;
    const pending = requestId ? state.pendingCreates.get(requestId) : null;
    if (pending) {
      clearTimeout(pending.timeout);
      state.pendingCreates.delete(requestId);
    }
    const sessionId = frame.sessionId;
    if (!sessionId) {
      if (state.modal && state.modal.type === 'new-session') {
        state.modal.creating = false;
        state.modal.error = '网关未返回会话 ID';
        renderModal();
      }
      return;
    }
    if (state.modal && state.modal.type === 'new-session' && (!requestId || state.modal.requestId === requestId || !pending)) {
      state.modal = null;
      renderModal();
    }
    const workspaceId = pending ? pending.workspaceId : null;
    if (workspaceId) {
      state.lastWorkspaceId = workspaceId;
      const ws = state.workspaces.find((item) => item.workspaceId === workspaceId);
      if (ws && !ws.sessionIds.includes(sessionId)) ws.sessionIds.unshift(sessionId);
    }
    const now = Date.now() / 1000;
    let session = state.sessions.find((item) => item.id === sessionId);
    if (!session) {
      session = {
        id: sessionId,
        updatedAt: now,
        running: false,
        blank: true,
        parentSessionId: null,
        origin: null,
        cwd: state.workspaces.find((ws) => ws.workspaceId === workspaceId)?.path ?? null,
        agentPreset: frame.agentPreset ?? null,
        serverTitle: null,
        workspaceId,
        isLocal: true,
      };
      state.sessions.push(session);
    } else {
      session.updatedAt = now;
      if (workspaceId) session.workspaceId = workspaceId;
    }
    selectSession(sessionId);
  }

  function archiveSelectedSession() {
    const sessionId = state.selectedSessionId;
    if (!sessionId) return;
    if (!isConnected()) {
      toast('尚未连接网关', 'error');
      return;
    }
    if (!safeSend({ type: 'session-archive', sessionId })) return;
    state.archivedIds.add(sessionId);
    state.restoreSessionId = null;
    state.selectedSessionId = null;
    state.infoOpen = false;
    renderAll();
    toast('会话已归档', 'success');
  }

  function openRenameSession() {
    const sessionId = state.selectedSessionId;
    if (!sessionId) return;
    const session = findSession(sessionId);
    state.modal = { type: 'rename-session', sessionId, value: sessionTitle(session), error: '' };
    renderModal();
  }

  function submitRenameSession() {
    const modal = state.modal;
    if (!modal || modal.type !== 'rename-session') return;
    const input = $('rename-input');
    const title = (input ? input.value : modal.value || '').trim();
    if (!title) {
      modal.error = '标题不能为空';
      renderModal();
      return;
    }
    if (!isConnected()) {
      modal.error = '尚未连接网关';
      renderModal();
      return;
    }
    try {
      api.sendGateway({ type: 'session-rename', sessionId: modal.sessionId, title });
    } catch (error) {
      modal.error = errorMessage(error);
      renderModal();
      return;
    }
    state.sessionTitles.set(modal.sessionId, { title, seq: null });
    const session = state.sessions.find((item) => item.id === modal.sessionId);
    if (session) session.serverTitle = title;
    state.modal = null;
    renderModal();
    refreshSessionViews();
  }

  function sendMessage() {
    if (!isConnected()) {
      toast('尚未连接网关', 'error');
      return;
    }
    const sessionId = state.selectedSessionId;
    if (!sessionId) return;
    const conv = getConv(sessionId);
    if (!conv || conv.pendingSending) return;
    const input = $('composer-input');
    const text = input ? input.value.trim() : '';
    const key = composerKey();
    const images = state.pendingImages.get(key) || [];
    if (!text && images.length === 0) return;
    const requestId = uuid();
    const payloadImages = images.map((image) => ({
      mediaType: image.mediaType,
      data: image.data,
      name: image.name,
    }));
    const frame = {
      type: 'message',
      sessionId,
      requestId,
      text,
      images: payloadImages,
      mode: state.settings.sendMode,
      clientTimeZone: Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC',
    };
    try {
      api.sendGateway(frame);
    } catch (error) {
      toast(errorMessage(error), 'error');
      return;
    }
    conv.pendingSends.push({ requestId, sessionId, text, images, time: Date.now() });
    conv.pendingSending = true;
    state.drafts.delete(key);
    state.pendingImages.delete(key);
    if (input) {
      input.value = '';
      autoSizeComposer();
    }
    state.scrollPinned = true;
    const session = state.sessions.find((item) => item.id === sessionId);
    if (session) session.updatedAt = Date.now() / 1000;
    renderComposer();
    scheduleSidebarUpdate();
  }

  function stopGeneration() {
    const sessionId = state.selectedSessionId;
    if (!sessionId || !isConnected()) return;
    safeSend({ type: 'session-cancel', sessionId });
  }

  async function attachImages() {
    if (!isConnected()) {
      toast('尚未连接网关', 'error');
      return;
    }
    try {
      const images = await api.pickImages();
      if (!images || images.length === 0) return;
      const key = composerKey();
      const list = state.pendingImages.get(key) || [];
      for (const image of images) list.push(image);
      state.pendingImages.set(key, list);
      renderComposer();
    } catch (error) {
      toast(errorMessage(error), 'error');
    }
  }

  function removePendingImage(index) {
    const key = composerKey();
    const list = state.pendingImages.get(key) || [];
    list.splice(index, 1);
    if (list.length) state.pendingImages.set(key, list);
    else state.pendingImages.delete(key);
    renderComposer();
  }

  /* ------------------------------------------------------------------ */
  /* Info drawer                                                         */
  /* ------------------------------------------------------------------ */

  function toggleInfoDrawer() {
    const sessionId = state.selectedSessionId;
    if (!sessionId) return;
    state.infoOpen = !state.infoOpen;
    if (state.infoOpen) {
      state.info = emptyInfo();
      state.info.sessionId = sessionId;
      state.info.modelsLoading = true;
      state.info.permissionsLoading = true;
      state.info.usageLoading = true;
      requestInfoData(sessionId);
    }
    renderInfoDrawer();
    renderChatHeader();
  }

  function requestInfoData(sessionId) {
    if (!isConnected() || !sessionId) return;
    if (!safeSend({ type: 'models', sessionId })) {
      state.info.modelsLoading = false;
      state.info.modelsError = '无法请求模型列表';
    }
    if (!safeSend({ type: 'permission-options', sessionId })) {
      state.info.permissionsLoading = false;
      state.info.permissionsError = '无法请求权限选项';
    }
    if (!safeSend({ type: 'context-usage', sessionId })) {
      state.info.usageLoading = false;
      state.info.usageError = '无法请求上下文用量';
    }
    safeSend({ type: 'session-stats', sessionId });
  }

  function refreshInfo() {
    const sessionId = state.selectedSessionId;
    if (!sessionId) return;
    state.info.modelsLoading = !state.info.models;
    state.info.permissionsLoading = !state.info.permissions;
    state.info.usageLoading = true;
    state.info.modelsError = null;
    state.info.permissionsError = null;
    state.info.usageError = null;
    requestInfoData(sessionId);
    renderInfoDrawer();
  }

  function currentSelectionFromModels() {
    const models = state.info.models;
    if (!models) return null;
    for (const group of models.groups || []) {
      for (const model of group.models || []) {
        if (model.id === state.info.selectedModel && (group.id === state.info.selectedProvider || !state.info.selectedProvider)) {
          return { group, model };
        }
      }
    }
    return null;
  }

  function sendModelSelection() {
    const sessionId = state.selectedSessionId;
    if (!sessionId || !state.info.selectedProvider || !state.info.selectedModel) return;
    const frame = {
      type: 'select-model',
      sessionId,
      provider: state.info.selectedProvider,
      model: state.info.selectedModel,
    };
    if (state.info.selectedEffort) frame.reasoningEffort = state.info.selectedEffort;
    safeSend(frame);
  }

  function sendSaveDefaultModel() {
    if (!state.info.selectedProvider || !state.info.selectedModel) return;
    const frame = {
      type: 'save-default-model',
      provider: state.info.selectedProvider,
      model: state.info.selectedModel,
    };
    if (state.info.selectedEffort) frame.reasoningEffort = state.info.selectedEffort;
    if (safeSend(frame)) toast('已保存为默认模型', 'success');
  }

  /* ------------------------------------------------------------------ */
  /* Pending question / approval actions                                 */
  /* ------------------------------------------------------------------ */

  function capturePendingInputs() {
    const root = $('pending-cards');
    if (!root) return;
    root.querySelectorAll('[data-question-rpc]').forEach((card) => {
      const rpcId = card.dataset.questionRpc;
      const draft = { selected: {}, custom: {} };
      card.querySelectorAll('.question-block').forEach((block) => {
        const qid = block.dataset.questionId;
        draft.selected[qid] = [...block.querySelectorAll('input[type="radio"]:checked, input[type="checkbox"]:checked')].map((input) => input.value);
        const custom = block.querySelector('.custom-answer');
        draft.custom[qid] = custom ? custom.value : '';
      });
      state.questionDrafts.set(rpcId, draft);
    });
  }

  function submitQuestion(rpcId) {
    const pending = state.pendingQuestions.get(rpcId);
    if (!pending || pending.status === 'submitting' || pending.status === 'accepted' || pending.status === 'cancelling') return;
    capturePendingInputs();
    const draft = state.questionDrafts.get(rpcId) || { selected: {}, custom: {} };
    const answers = [];
    for (const question of pending.questions) {
      const selected = draft.selected && Array.isArray(draft.selected[question.id]) ? draft.selected[question.id] : [];
      const custom = draft.custom && draft.custom[question.id] ? draft.custom[question.id].trim() : '';
      if (selected.length === 0 && !custom) {
        toast(`请先回答：${question.header || question.question}`, 'error');
        return;
      }
      const answer = { id: question.id, selected };
      if (custom) answer.custom = custom;
      answers.push(answer);
    }
    pending.status = 'submitting';
    pending.error = null;
    if (safeSend({ type: 'question-answer', rpcId, sessionId: pending.sessionId, answers })) {
      renderPendingCards();
    } else {
      pending.status = 'idle';
    }
  }

  function cancelQuestion(rpcId) {
    const pending = state.pendingQuestions.get(rpcId);
    if (!pending || pending.status === 'cancelling' || pending.status === 'accepted') return;
    pending.status = 'cancelling';
    pending.error = null;
    if (safeSend({ type: 'question-cancel', rpcId, sessionId: pending.sessionId })) {
      renderPendingCards();
    } else {
      pending.status = 'idle';
    }
  }

  function submitApproval(rpcId, outcome) {
    const pending = state.pendingApprovals.get(rpcId);
    if (!pending || pending.status === 'submitting' || pending.status === 'accepted') return;
    pending.status = 'submitting';
    pending.outcome = outcome;
    pending.error = null;
    const frame = {
      type: 'approval-response',
      rpcId,
      sessionId: pending.sessionId,
      approvalId: pending.approvalId,
      outcome,
    };
    if (safeSend(frame)) {
      renderPendingCards();
    } else {
      pending.status = 'idle';
    }
  }

  /* ------------------------------------------------------------------ */
  /* Gateway frame handlers                                              */
  /* ------------------------------------------------------------------ */

  function updateSessionTitle(sessionId, title, seq) {
    if (!sessionId || !title) return;
    const existing = state.sessionTitles.get(sessionId);
    if (existing && seq != null && existing.seq != null && existing.seq > seq) return;
    state.sessionTitles.set(sessionId, {
      title,
      seq: seq != null ? seq : existing?.seq ?? null,
    });
    const session = state.sessions.find((item) => item.id === sessionId);
    if (session) session.serverTitle = title;
  }

  function handleFrame(frame) {
    if (!frame || typeof frame !== 'object') return;
    switch (frame.kind) {
      case 'workspaces': {
        const items = Array.isArray(frame.items) ? frame.items : [];
        state.workspaces = items
          .filter((item) => item && typeof item.workspaceId === 'string')
          .map((item) => ({
            workspaceId: item.workspaceId,
            path: item.path || '',
            title: item.title || item.path || item.workspaceId,
            sessionIds: Array.isArray(item.sessionIds) ? item.sessionIds : [],
            createdAt: item.createdAt,
            updatedAt: item.updatedAt,
          }));
        state.workspacesLoaded = true;
        if (Array.isArray(frame.archivedSessionIds)) state.archivedIds = new Set(frame.archivedSessionIds);
        refreshSessionViews();
        if (state.infoOpen) renderInfoDrawer();
        break;
      }
      case 'sessions': {
        const items = Array.isArray(frame.items) ? frame.items : [];
        const mapped = [];
        for (const item of items) {
          if (!item || typeof item.sessionId !== 'string') continue;
          const existing = state.sessions.find((session) => session.id === item.sessionId);
          const conv = state.conversations.get(item.sessionId);
          const session = {
            id: item.sessionId,
            updatedAt: normalizeEpoch(item.updatedAt ?? 0),
            running: item.running === true || (conv ? conv.running : false),
            blank: item.blank === true,
            parentSessionId: item.parentSessionId ?? null,
            origin: item.origin ?? null,
            cwd: item.cwd ?? null,
            agentPreset: item.agentPreset ?? null,
            serverTitle: item.projections?.values?.title ?? null,
            workspaceId: existing?.workspaceId ?? null,
            isLocal: existing?.isLocal ?? false,
          };
          if (existing && existing.updatedAt > session.updatedAt) session.updatedAt = existing.updatedAt;
          mapped.push(session);
        }
        const mappedIds = new Set(mapped.map((session) => session.id));
        const now = Date.now() / 1000;
        for (const old of state.sessions) {
          if (mappedIds.has(old.id)) continue;
          if (old.isLocal && now - old.updatedAt < 300) {
            mapped.push(old);
            mappedIds.add(old.id);
          }
        }
        state.sessions = mapped;
        state.sessionsLoaded = true;
        refreshSessionViews();
        if (state.restoreSessionId) {
          const restoreId = state.restoreSessionId;
          state.restoreSessionId = null;
          if (state.sessions.some((session) => session.id === restoreId) && !state.archivedIds.has(restoreId)) {
            selectSession(restoreId);
          }
        }
        break;
      }
      case 'session-archives':
      case 'session-archived': {
        if (Array.isArray(frame.archivedSessionIds)) {
          state.archivedIds = new Set(frame.archivedSessionIds);
        } else if (typeof frame.sessionId === 'string') {
          state.archivedIds.add(frame.sessionId);
        }
        if (state.selectedSessionId && state.archivedIds.has(state.selectedSessionId)) {
          state.selectedSessionId = null;
          renderAll();
        } else {
          refreshSessionViews();
        }
        break;
      }
      case 'session-pins': {
        state.pinnedIds = Array.isArray(frame.pinnedSessionIds) ? frame.pinnedSessionIds : [];
        refreshSessionViews();
        break;
      }
      case 'session-title-changed':
      case 'session-renamed': {
        const seq = typeof frame.seq === 'number' ? frame.seq : null;
        updateSessionTitle(frame.sessionId, (frame.title || '').trim(), seq);
        refreshSessionViews();
        break;
      }
      case 'session-status': {
        if (typeof frame.sessionId !== 'string' || typeof frame.running !== 'boolean') break;
        const session = state.sessions.find((item) => item.id === frame.sessionId);
        if (session) session.running = frame.running;
        const conv = state.conversations.get(frame.sessionId);
        if (conv) conv.running = frame.running;
        if (state.selectedSessionId === frame.sessionId) {
          renderChatHeader();
          renderComposer();
        }
        scheduleSidebarUpdate();
        break;
      }
      case 'session-created': {
        handleSessionCreated(frame);
        break;
      }
      case 'sent': {
        const sessionId = frame.sessionId;
        if (!sessionId) break;
        const conv = getConv(sessionId);
        if (conv && conv.pendingSends && conv.pendingSends.length > 0) {
          conv.pendingSends.shift();
        }
        if (conv) conv.pendingSending = Boolean(conv.pendingSends && conv.pendingSends.length > 0);
        const session = findSession(sessionId);
        if (session) {
          session.updatedAt = Date.now() / 1000;
          if (frame.agentPreset) session.agentPreset = frame.agentPreset;
          session.blank = false;
        }
        if (state.selectedSessionId === sessionId) renderComposer();
        scheduleSidebarUpdate();
        break;
      }
      case 'event': {
        handleLiveEventFrame(frame);
        break;
      }
      case 'history': {
        handleHistoryFrame(frame);
        break;
      }
      case 'subscribed': {
        if (frame.sessionId) {
          const conv = state.conversations.get(frame.sessionId);
          if (conv) conv.subscribed = true;
        }
        break;
      }
      case 'host': {
        state.host = {
          version: frame.version ?? null,
          dshVersion: frame.dshVersion ?? null,
          cwd: frame.cwd ?? null,
          provider: frame.provider ?? null,
          model: frame.model ?? null,
          attachedSessions: frame.attachedSessions ?? null,
          canOpenPath: frame.canOpenPath ?? null,
        };
        if ($('welcome-view') && !$('welcome-view').hidden) renderWelcome();
        renderComposer();
        renderInfoDrawer();
        break;
      }
      case 'models': {
        if (!state.infoOpen) break;
        if (frame.sessionId && frame.sessionId !== state.selectedSessionId) break;
        state.info.models = {
          current: frame.current ?? null,
          routable: frame.routable === true,
          groups: Array.isArray(frame.groups) ? frame.groups : [],
          sessionId: frame.sessionId ?? null,
        };
        state.info.modelsLoading = false;
        state.info.modelsError = null;
        const current = state.info.models.current;
        if (current && !state.info.selectedModel) {
          state.info.selectedProvider = current.provider;
          state.info.selectedModel = current.model;
          state.info.selectedEffort = current.reasoningEffort ?? null;
        } else if (current) {
          state.info.selectedProvider = current.provider;
          state.info.selectedModel = current.model;
          state.info.selectedEffort = current.reasoningEffort ?? null;
        }
        renderInfoDrawer();
        break;
      }
      case 'select-model': {
        if (state.info.models && frame.sessionId === state.selectedSessionId) {
          const selected = frame.selected || null;
          state.info.models.current = selected;
          if (selected) {
            state.info.selectedProvider = selected.provider;
            state.info.selectedModel = selected.model;
            state.info.selectedEffort = selected.reasoningEffort ?? state.info.selectedEffort;
          }
          renderInfoDrawer();
        }
        break;
      }
      case 'permission-options': {
        if (!state.infoOpen) break;
        if (frame.sessionId && frame.sessionId !== state.selectedSessionId) break;
        state.info.permissions = frame.sessionPermissions || { options: [], currentValue: null };
        state.info.permissionsLoading = false;
        state.info.permissionsError = null;
        renderInfoDrawer();
        break;
      }
      case 'permission': {
        if (state.info.permissions && frame.sessionId === state.selectedSessionId) {
          state.info.permissions.currentValue = frame.set ?? state.info.permissions.currentValue;
          renderInfoDrawer();
        }
        break;
      }
      case 'context-usage': {
        if (!state.infoOpen) break;
        if (frame.sessionId && frame.sessionId !== state.selectedSessionId) break;
        state.info.usage = {
          tokenUsage: frame.tokenUsage ?? null,
          pressure: frame.contextPressure ?? null,
          asOfSeq: frame.asOfSeq ?? null,
        };
        state.info.usageLoading = false;
        state.info.usageError = null;
        renderInfoDrawer();
        break;
      }
      case 'session-stats': {
        if (!state.infoOpen) break;
        if (frame.sessionId && frame.sessionId !== state.selectedSessionId) break;
        state.info.stats = {
          stats: frame.sessionStats ?? null,
          tokenUsage: frame.tokenUsage ?? null,
          pressure: frame.contextPressure ?? null,
        };
        state.info.usageLoading = false;
        state.info.usageError = null;
        renderInfoDrawer();
        break;
      }
      case 'save-default-model': {
        toast('已保存为默认模型', 'success');
        break;
      }
      case 'question-requested': {
        if (!frame.rpcId || !frame.sessionId || !Array.isArray(frame.questions) || frame.questions.length === 0) break;
        state.pendingQuestions.set(frame.rpcId, {
          rpcId: frame.rpcId,
          sessionId: frame.sessionId,
          questions: frame.questions,
          replay: frame.replay === true,
          status: 'idle',
          error: null,
        });
        if (state.selectedSessionId === frame.sessionId) {
          renderPendingCards();
        } else if (frame.replay !== true || document.hidden) {
          const session = findSession(frame.sessionId);
          notifyDesktop('Agent 需要你的回答', sessionTitle(session));
        }
        scheduleSidebarUpdate();
        break;
      }
      case 'question-response': {
        const pending = state.pendingQuestions.get(frame.rpcId);
        if (!pending) break;
        const action = frame.action || 'answer';
        if (frame.accepted === true) {
          if (action === 'cancel') {
            state.pendingQuestions.delete(frame.rpcId);
            if (state.selectedSessionId === pending.sessionId) renderPendingCards();
          } else {
            pending.status = 'accepted';
            pending.error = null;
            if (state.selectedSessionId === pending.sessionId) renderPendingCards();
          }
        } else {
          const reason = frame.reason || 'bad-response';
          if (reason === 'not-pending') {
            state.pendingQuestions.delete(frame.rpcId);
            if (state.selectedSessionId === pending.sessionId) renderPendingCards();
            toast('该问题已不再等待回答', 'info');
          } else {
            pending.status = 'failed';
            pending.error = `提交失败：${reason}`;
            if (state.selectedSessionId === pending.sessionId) renderPendingCards();
          }
        }
        scheduleSidebarUpdate();
        break;
      }
      case 'question-resolved': {
        if (frame.rpcId && state.pendingQuestions.has(frame.rpcId)) {
          const pending = state.pendingQuestions.get(frame.rpcId);
          state.pendingQuestions.delete(frame.rpcId);
          if (state.selectedSessionId === pending.sessionId || state.selectedSessionId === frame.sessionId) renderPendingCards();
          scheduleSidebarUpdate();
        }
        break;
      }
      case 'approval-requested': {
        if (!frame.rpcId || !frame.sessionId || !frame.approvalId) break;
        state.pendingApprovals.set(frame.rpcId, {
          rpcId: frame.rpcId,
          sessionId: frame.sessionId,
          approvalId: frame.approvalId,
          toolName: frame.toolName || '工具调用',
          callId: frame.callId || null,
          reason: frame.reason || null,
          displayReason: frame.displayReason || null,
          replay: frame.replay === true,
          status: 'idle',
          error: null,
        });
        if (state.selectedSessionId === frame.sessionId) {
          renderPendingCards();
        } else if (frame.replay !== true || document.hidden) {
          const session = findSession(frame.sessionId);
          notifyDesktop('工具审批请求', `${frame.toolName || '工具调用'} · ${sessionTitle(session)}`);
        }
        scheduleSidebarUpdate();
        break;
      }
      case 'approval-response': {
        const pending = state.pendingApprovals.get(frame.rpcId);
        if (!pending) break;
        if (frame.accepted === true) {
          pending.status = 'accepted';
          pending.error = null;
        } else {
          pending.status = 'failed';
          pending.error = `提交失败：${frame.reason || 'bad-response'}`;
        }
        if (state.selectedSessionId === pending.sessionId) renderPendingCards();
        break;
      }
      case 'approval-resolved': {
        if (frame.rpcId && state.pendingApprovals.has(frame.rpcId)) {
          const pending = state.pendingApprovals.get(frame.rpcId);
          state.pendingApprovals.delete(frame.rpcId);
          if (state.selectedSessionId === pending.sessionId || state.selectedSessionId === frame.sessionId) renderPendingCards();
          scheduleSidebarUpdate();
        }
        break;
      }
      case 'attachment': {
        const attachment = frame.attachment || null;
        const attachmentId = attachment?.attachmentId || (frame.requestId && frame.requestId.startsWith('attachment') ? frame.requestId : null);
        if (!attachmentId) break;
        let sessionId = frame.sessionId || null;
        if (!sessionId) {
          for (const key of state.attachmentInflight) {
            if (key.endsWith(`:${attachmentId}`)) {
              sessionId = key.slice(0, key.length - attachmentId.length - 1);
              break;
            }
          }
        }
        if (!sessionId) break;
        const key = `${sessionId}:${attachmentId}`;
        state.attachmentInflight.delete(key);
        if (typeof frame.data === 'string' && attachment?.mediaType) {
          state.attachmentCache.set(key, `data:${attachment.mediaType};base64,${frame.data}`);
        }
        if (state.selectedSessionId === sessionId) scheduleChatUpdate();
        break;
      }
      case 'session-cancelled': {
        if (frame.accepted === false) {
          toast('当前没有可停止的生成', 'info');
        }
        break;
      }
      case 'error': {
        handleGatewayError(frame);
        break;
      }
      default:
        break;
    }
  }

  function handleLiveEventFrame(frame) {
    if (typeof frame.sessionId !== 'string' || typeof frame.seq !== 'number' || !frame.event) return;
    const record = normalizeLiveEvent(frame);
    const sessionId = record.sessionId;
    const event = record.event;

    if (event.type === 'session/title' && event.text) {
      updateSessionTitle(sessionId, event.text.trim(), null);
    }

    const conv = getConv(sessionId);
    const changed = conv.ingestLive(record);
    if (!changed) return;

    const session = findSession(sessionId);
    if (session) {
      if (record.time > session.updatedAt) session.updatedAt = record.time;
      if (event.type === 'turn/start' || event.type === 'user/message') session.running = true;
      if (event.type === 'turn/end') session.running = false;
      session.blank = false;
    }

    if (event.type === 'turn/end') {
      const focused = state.selectedSessionId === sessionId && !document.hidden;
      if (!focused) {
        notifyDesktop('回复已完成', sessionTitle(session));
      }
    }

    if (state.selectedSessionId === sessionId) {
      scheduleChatUpdate();
    } else if (event.type !== 'assistant/chunk') {
      scheduleSidebarUpdate();
    }
    if (event.type === 'session/title') scheduleSidebarUpdate();
  }

  function handleHistoryFrame(frame) {
    let sessionId = frame.sessionId || state.pendingHistorySessionId;
    if (!sessionId) return;
    const conv = state.conversations.get(sessionId);
    if (!conv) return;
    const wasOlder = conv.loadingOlder;
    const rawEvents = Array.isArray(frame.events) ? frame.events : [];
    const records = [];
    for (const raw of rawEvents) {
      if (!raw || typeof raw.seq !== 'number' || typeof raw.type !== 'string') continue;
      try {
        records.push(normalizeRawEvent(sessionId, raw));
      } catch {
        // 单条坏事件不应破坏整页历史
      }
    }
    conv.mergeHistory(records);
    if (typeof frame.historyFormatVersion === 'number') {
      conv.historyFormatVersion = frame.historyFormatVersion;
    } else if (conv.historyFormatVersion == null) {
      conv.historyFormatVersion = state.gateway.historyFormatVersion ?? 1;
    }
    conv.hasMore = frame.hasMore === true;
    conv.nextBeforeSeq = typeof frame.nextBeforeSeq === 'number' ? frame.nextBeforeSeq : null;
    if (!conv.hasMore) conv.nextBeforeSeq = null;
    if (frame.projections?.values?.title) {
      updateSessionTitle(sessionId, frame.projections.values.title, null);
    }
    if (wasOlder) state.preserveScrollOnNextRender = true;
    const session = state.sessions.find((item) => item.id === sessionId);
    if (session) {
      const last = [...conv.events.values()].reduce((max, item) => Math.max(max, item.time || 0), 0);
      if (last > session.updatedAt) session.updatedAt = last;
    }
    if (state.selectedSessionId === sessionId) {
      renderMessages();
      renderComposer();
    }
    scheduleSidebarUpdate();
  }

  function handleGatewayError(frame) {
    const requestType = frame.requestType || null;
    const message = frame.message || frame.code || '网关请求失败';
    if (requestType === 'message') {
      const sessionId = frame.sessionId || state.selectedSessionId;
      const conv = sessionId ? state.conversations.get(sessionId) : null;
      let pending = null;
      if (conv && Array.isArray(conv.pendingSends) && conv.pendingSends.length) {
        pending = conv.pendingSends.shift();
      }
      if (conv) conv.pendingSending = Boolean(conv.pendingSends && conv.pendingSends.length > 0);
      if (pending && sessionId === state.selectedSessionId) {
        const key = composerKey();
        const input = $('composer-input');
        if (input && !input.value.trim() && !(state.pendingImages.get(key) || []).length) {
          input.value = pending.text || '';
          autoSizeComposer();
          state.drafts.set(key, input.value);
        }
        if (pending.images && pending.images.length) {
          state.pendingImages.set(key, pending.images);
        }
        renderComposer();
      }
      toast(message, 'error');
      return;
    }
    if (requestType === 'history') {
      const sessionId = frame.sessionId || state.pendingHistorySessionId;
      const conv = sessionId ? state.conversations.get(sessionId) : null;
      if (conv) {
        conv.loading = false;
        conv.loadingOlder = false;
        conv.error = message;
        if (state.selectedSessionId === sessionId) renderMessages();
      }
      toast(`加载历史失败：${message}`, 'error');
      return;
    }
    if (requestType === 'subscribe') {
      toast(`订阅会话失败：${message}`, 'error');
      return;
    }
    if (requestType === 'session-create') {
      const requestId = frame.requestId;
      let entryKey = null;
      if (requestId && state.pendingCreates.has(requestId)) entryKey = requestId;
      else if (state.pendingCreates.size === 1) entryKey = [...state.pendingCreates.keys()][0];
      if (entryKey) {
        clearTimeout(state.pendingCreates.get(entryKey).timeout);
        state.pendingCreates.delete(entryKey);
      }
      if (state.modal && state.modal.type === 'new-session' && (!requestId || state.modal.requestId === requestId || !entryKey)) {
        state.modal.creating = false;
        state.modal.error = message;
        renderModal();
      }
      toast(`创建会话失败：${message}`, 'error');
      return;
    }
    if (requestType === 'question-answer' || requestType === 'question-cancel') {
      const pending = frame.rpcId ? state.pendingQuestions.get(frame.rpcId) : null;
      if (pending) {
        pending.status = 'failed';
        pending.error = message;
        if (state.selectedSessionId === pending.sessionId) renderPendingCards();
      }
      toast(message, 'error');
      return;
    }
    if (requestType === 'approval-response') {
      const pending = frame.rpcId ? state.pendingApprovals.get(frame.rpcId) : null;
      if (pending) {
        pending.status = 'failed';
        pending.error = message;
        if (state.selectedSessionId === pending.sessionId) renderPendingCards();
      }
      toast(message, 'error');
      return;
    }
    if (requestType === 'models') {
      state.info.modelsLoading = false;
      state.info.modelsError = message;
      renderInfoDrawer();
      return;
    }
    if (requestType === 'permission-options' || requestType === 'permission') {
      state.info.permissionsLoading = false;
      state.info.permissionsError = message;
      renderInfoDrawer();
      return;
    }
    if (requestType === 'context-usage' || requestType === 'session-stats') {
      state.info.usageLoading = false;
      state.info.usageError = message;
      renderInfoDrawer();
      return;
    }
    if (requestType === 'session-rename') {
      if (state.modal && state.modal.type === 'rename-session') {
        state.modal.error = message;
        renderModal();
      }
      toast(message, 'error');
      return;
    }
    if (requestType === 'session-archive') {
      toast(`归档失败：${message}`, 'error');
      return;
    }
    if (requestType === 'attachment') {
      const attachmentId = frame.correlationId || frame.requestId;
      for (const key of [...state.attachmentInflight]) {
        if (!attachmentId || key.endsWith(`:${attachmentId}`)) state.attachmentInflight.delete(key);
      }
      return;
    }
    toast(message, 'error');
  }

  /* ------------------------------------------------------------------ */
  /* Gateway state / profiles / settings events                          */
  /* ------------------------------------------------------------------ */

  function handleGatewayState(next) {
    const previous = state.gateway;
    state.gateway = { ...state.gateway, ...next };
    if (next.status === 'connected') {
      const wasConnected = previous.status === 'connected' && previous.connectedAt === next.connectedAt;
      if (!wasConnected) {
        handleGatewayConnected(state.gateway);
      }
      state.activeProfileId = next.profileId || state.activeProfileId;
      state.selectedProfileId = next.profileId || state.selectedProfileId;
    } else if (next.status === 'connecting' || next.status === 'authenticating') {
      if (previous.status === 'connected') {
        state.restoreSessionId = state.selectedSessionId;
        resetConnectionData();
      }
      if (next.profileId) state.activeProfileId = next.profileId;
    } else if (next.status === 'failed') {
      if (previous.status !== 'failed') {
        resetConnectionData();
      }
      if (
        !next.willReconnect &&
        next.lastError?.message &&
        (previous.status !== 'failed' || previous.lastError?.message !== next.lastError?.message)
      ) {
        toast(next.lastError.message, 'error', 6000);
      }
      if (next.profileId) state.activeProfileId = next.profileId;
    } else if (next.status === 'disconnected') {
      resetConnectionData();
      state.restoreSessionId = null;
      state.activeProfileId = null;
    }
    renderTitlebar();
    renderSidebar();
    renderActiveView();
  }

  function handleProfiles(payload) {
    if (!payload) return;
    state.profiles = Array.isArray(payload.profiles) ? payload.profiles : [];
    state.selectedProfileId = payload.selectedProfileId ?? state.selectedProfileId;
    if (state.activeProfileId && !state.profiles.some((profile) => profile.localId === state.activeProfileId)) {
      state.activeProfileId = null;
    }
    if (state.modal && state.modal.type === 'hosts') renderModal();
    renderTitlebar();
    renderSidebar();
    renderActiveView();
  }

  function handleSettings(next) {
    if (!next) return;
    state.settings = { ...state.settings, ...next };
    applyAppearance();
    if (state.modal && state.modal.type === 'settings') renderModal();
    if (state.selectedSessionId) {
      renderComposer();
      renderMessages();
    }
    renderSidebar();
  }

  /* ------------------------------------------------------------------ */
  /* Rendering: sidebar & title bar                                      */
  /* ------------------------------------------------------------------ */

  function scheduleSidebarUpdate() {
    if (state.sidebarRenderScheduled) return;
    state.sidebarRenderScheduled = true;
    requestAnimationFrame(() => {
      state.sidebarRenderScheduled = false;
      renderSidebar();
      renderTitlebar();
      if (!$('welcome-view').hidden) renderWelcome();
    });
  }

  function scheduleChatUpdate() {
    if (state.chatRenderScheduled) return;
    state.chatRenderScheduled = true;
    requestAnimationFrame(() => {
      state.chatRenderScheduled = false;
      if (state.selectedSessionId && !$('chat-view').hidden) {
        renderChatHeader();
        renderMessages();
        renderComposer();
      }
    });
  }

  function refreshSessionViews() {
    renderSidebar();
    if (!$('welcome-view').hidden) renderWelcome();
    if (state.selectedSessionId) {
      renderChatHeader();
      if (state.infoOpen) renderInfoDrawer();
    }
  }

  function renderTitlebar() {
    const root = $('titlebar-status');
    if (!root) return;
    const gateway = state.gateway;
    if (gateway.status === 'connected') {
      const name = gateway.gatewayName || profileDisplayName(currentProfile());
      const endpoint = gateway.endpoint || '';
      const latency = gateway.latencyMs != null ? ` · ${gateway.latencyMs} ms` : '';
      root.innerHTML = `<span class="status-pill ok" title="${esc(endpoint)}"><span class="status-dot ok"></span><span>${esc(name)} · ${esc(methodLabel(endpoint) || '已连接')}${latency}</span></span>`;
      return;
    }
    if (gateway.status === 'connecting' || gateway.status === 'authenticating') {
      root.innerHTML = `<span class="status-pill"><span class="status-dot warn pulse"></span><span>${gateway.status === 'authenticating' ? '正在认证…' : '正在连接…'}</span></span>`;
      return;
    }
    if (gateway.status === 'failed') {
      const message = gateway.lastError?.message || '连接失败';
      root.innerHTML = `<span class="status-pill" title="${esc(message)}"><span class="status-dot err"></span><span>${esc(gateway.willReconnect ? `连接中断，正在重连（第 ${Math.max(1, gateway.reconnectAttempt || 1)} 次）` : message)}</span></span>`;
      return;
    }
    root.innerHTML = '';
  }

  function statusDotClassForGateway() {
    if (state.gateway.status === 'connected') return 'ok';
    if (state.gateway.status === 'connecting' || state.gateway.status === 'authenticating') return 'warn pulse';
    if (state.gateway.status === 'failed') return 'err';
    return '';
  }

  function connectionStatusText() {
    switch (state.gateway.status) {
      case 'connected':
        return '已连接';
      case 'connecting':
        return '正在连接';
      case 'authenticating':
        return '正在认证';
      case 'failed':
        return state.gateway.willReconnect ? '正在重连' : '连接失败';
      default:
        return '未连接';
    }
  }

  function sortSessions(list) {
    const pinned = new Set(state.pinnedIds);
    return [...list].sort((a, b) => {
      const pinDiff = Number(pinned.has(b.id)) - Number(pinned.has(a.id));
      if (pinDiff !== 0) return pinDiff;
      return (b.updatedAt || 0) - (a.updatedAt || 0);
    });
  }

  function renderSidebar() {
    const profile = currentProfile();
    const switcher = $('host-switcher');
    if (switcher) {
      const dotClass = statusDotClassForGateway();
      const name = profile ? profileDisplayName(profile) : '添加主机';
      let subtitle;
      if (!profile) subtitle = '粘贴配对内容连接 DeepSeek Harness';
      else if (state.gateway.status === 'connected') subtitle = `已连接 · ${methodLabel(state.gateway.endpoint)}`;
      else if (state.gateway.status === 'connecting' || state.gateway.status === 'authenticating') subtitle = '正在连接…';
      else if (state.gateway.status === 'failed') subtitle = state.gateway.willReconnect ? '连接中断，正在重连' : '连接失败';
      else if (!profile.hasToken) subtitle = '缺少凭据，请重新配对';
      else subtitle = '点击连接主机';
      switcher.innerHTML = `
        <span class="host-avatar">${profile ? `<img src="assets/mark.svg" alt="">` : icon('plus', 17)}</span>
        <span class="host-meta">
          <span class="host-name"><span class="status-dot ${dotClass}"></span><span>${esc(name)}</span></span>
          <span class="host-sub">${esc(subtitle)}</span>
        </span>
        <span class="chevron">${icon('chevron', 16)}</span>
      `;
    }
    $('new-session-btn').disabled = !isConnected();
    $('new-session-btn').querySelector('.plus-icon').innerHTML = icon('plus', 16, 2);
    $('search-icon').innerHTML = icon('search', 15);

    const searchInput = $('session-search');
    if (searchInput && document.activeElement !== searchInput && searchInput.value !== state.searchQuery) {
      searchInput.value = state.searchQuery;
    }

    const listRoot = $('session-list');
    const query = state.searchQuery.trim().toLowerCase();
    const visibleSessions = state.sessions.filter((session) => {
      if (state.archivedIds.has(session.id)) return false;
      if (!query) return true;
      const title = sessionTitle(session).toLowerCase();
      return title.includes(query) || session.id.toLowerCase().includes(query) || (session.cwd || '').toLowerCase().includes(query);
    });

    if (state.profiles.length === 0) {
      listRoot.innerHTML = `<div class="empty-hint">还没有主机<br>在右侧粘贴配对内容即可开始</div>`;
    } else if (!isConnected() && visibleSessions.length === 0) {
      let hint = '连接网关后显示会话列表';
      if (state.gateway.status === 'connecting' || state.gateway.status === 'authenticating') hint = '正在连接网关…';
      else if (state.gateway.status === 'failed') {
        hint = state.gateway.willReconnect ? '连接中断，正在重连…' : '连接失败，请在主机管理中重试或重新配对';
      }
      listRoot.innerHTML = `<div class="empty-hint">${esc(hint)}</div>`;
    } else if (visibleSessions.length === 0) {
      listRoot.innerHTML = `<div class="empty-hint">${query ? '没有匹配的会话' : '还没有会话<br>点击「新建会话」开始'}</div>`;
    } else {
      const groups = [];
      const assigned = new Set();
      for (const workspace of state.workspaces) {
        const inWorkspace = visibleSessions.filter(
          (session) =>
            (Array.isArray(workspace.sessionIds) && workspace.sessionIds.includes(session.id)) ||
            (session.workspaceId && session.workspaceId === workspace.workspaceId)
        );
        inWorkspace.forEach((session) => assigned.add(session.id));
        if (inWorkspace.length > 0) {
          groups.push({ title: workspace.title || workspace.path || '工作区', path: workspace.path, sessions: sortSessions(inWorkspace) });
        }
      }
      const rest = visibleSessions.filter((session) => !assigned.has(session.id));
      if (rest.length > 0) groups.push({ title: '未分组', path: '', sessions: sortSessions(rest) });

      listRoot.innerHTML = groups
        .map(
          (group) => `
        <div class="session-group">
          <div class="group-head" title="${esc(group.path || group.title)}">
            <span>${icon('folder', 13)}</span>
            <span class="group-title">${esc(group.title)}</span>
            <span class="group-count">${group.sessions.length}</span>
          </div>
          ${group.sessions.map((session) => renderSessionRow(session)).join('')}
        </div>`
        )
        .join('');
    }

    const summary = $('connection-summary');
    if (summary) {
      const g = state.gateway;
      if (g.status === 'connected') {
        const endpoint = g.endpoint || '';
        const parts = [];
        parts.push(`<div><span class="conn-strong">已连接</span> · ${esc(methodLabel(endpoint))}</div>`);
        const detail = [];
        if (g.latencyMs != null) detail.push(`延迟 ${g.latencyMs} ms`);
        detail.push(`协议 v${g.protocolVersion ?? 1}`);
        if (g.clientCount != null) detail.push(`${g.clientCount} 个客户端`);
        parts.push(`<div>${esc(detail.join(' · '))}</div>`);
        summary.innerHTML = parts.join('');
      } else if (g.status === 'failed') {
        summary.innerHTML = `<div><span class="conn-strong" style="color:var(--danger)">${g.willReconnect ? '正在重连' : '连接失败'}</span> · ${esc(g.lastError?.message || '')}</div>`;
      } else if (g.status === 'connecting' || g.status === 'authenticating') {
        summary.innerHTML = `<div><span class="conn-strong">正在连接</span> · ${esc(g.endpoint || '')}</div>`;
      } else if (profile) {
        summary.innerHTML = `<div>${profile.hasToken ? '已保存凭据，点击主机连接' : '缺少设备凭据，请重新配对'}</div>`;
      } else {
        summary.innerHTML = '';
      }
    }

    $('settings-icon').innerHTML = icon('settings', 15);
    $('hosts-icon').innerHTML = icon('hosts', 15);
  }

  function renderSessionRow(session) {
    const active = state.selectedSessionId === session.id;
    const running = sessionRunning(session);
    const title = sessionTitle(session);
    const questionCount =
      [...state.pendingQuestions.values()].filter((item) => item.sessionId === session.id).length +
      [...state.pendingApprovals.values()].filter((item) => item.sessionId === session.id).length;
    const flags = [];
    if (running) flags.push(`<span class="status-dot ok pulse" title="运行中"></span>`);
    if (questionCount > 0) flags.push(`<span class="flag-badge" title="等待你的操作">${questionCount > 1 ? questionCount : '!'}</span>`);
    if (session.origin === 'subagent') flags.push(`<span class="subagent-tag">子代理</span>`);
    return `
      <button type="button" class="session-row ${active ? 'active' : ''}" data-action="select-session" data-session-id="${esc(session.id)}" title="${esc(title)}">
        <span class="session-row-top">
          <span class="session-title">${esc(title)}</span>
          <span class="session-flags">${flags.join('')}</span>
        </span>
        <span class="session-meta">
          <span class="session-id-text">${esc(session.id)}</span>
          <span class="session-time">${esc(relativeTime(session.updatedAt))}</span>
        </span>
      </button>`;
  }

  /* ------------------------------------------------------------------ */
  /* Rendering: onboarding & welcome                                     */
  /* ------------------------------------------------------------------ */

  function renderOnboarding() {
    const view = $('onboarding-view');
    const errorHtml = state.pairError ? `<div class="form-error" id="pair-error">${esc(state.pairError)}</div>` : `<div class="form-error" id="pair-error"></div>`;
    view.innerHTML = `
      <div class="onboarding-inner">
        <div class="onboarding-hero">
          <div class="hero-mark-wrap"><img src="assets/mark.svg" alt=""></div>
          <div class="hero-kicker">WHALENESS FOR WINDOWS</div>
          <h1 class="hero-title">探索未至之境</h1>
          <p class="hero-sub">通过 Mobile Gateway 连接你桌面上的 DeepSeek Harness，在 Windows 上继续实时会话、查看 Agent 输出、回答提问与审批工具调用。</p>
        </div>
        <div class="glass-card onboarding-card">
          <div>
            <h2 class="card-title">添加并连接主机</h2>
            <p class="card-sub">在桌面端 DeepSeek Harness 的 WebUI 中打开移动端配对，复制二维码对应的配对内容，然后粘贴到下方。</p>
          </div>
          <div class="step-list">
            <div class="step-item"><span class="step-num">1</span><span>在桌面端安装并启用 <strong>dsh-plugin-mobile-gateway</strong>（0.13.0 或更高版本）。</span></div>
            <div class="step-item"><span class="step-num">2</span><span>打开 WebUI 的移动端配对页面，复制<strong>配对内容 / 配对码</strong>（Base64URL 文本）。</span></div>
            <div class="step-item"><span class="step-num">3</span><span>粘贴到下方并配对。配对成功后，长期设备凭据会保存到本机安全存储，后续自动连接。</span></div>
          </div>
          <div class="pair-box">
            <textarea id="pair-input" class="pair-textarea" spellcheck="false" placeholder="粘贴配对内容（以 eyJ... 开头的 Base64URL 字符串）">${esc(state.pairDraft)}</textarea>
            ${errorHtml}
            <div class="pair-actions">
              <button type="button" class="primary-btn" data-action="submit-pair">${icon('link', 15)}<span>配对并连接</span></button>
              <button type="button" class="ghost-btn" data-action="paste-pair">${icon('paste', 15)}<span>从剪贴板粘贴</span></button>
              <button type="button" class="ghost-btn" data-action="open-settings">${icon('settings', 15)}<span>设置</span></button>
            </div>
          </div>
        </div>
        <div class="onboarding-foot">${icon('info', 15)}<span>配对内容只包含一次性配对码和网关地址，不包含 Provider API Key。设备凭据保存在本机，并通过 Windows DPAPI 加密。当前协议为 dsh-mobile-v1。</span></div>
      </div>`;
  }

  function renderWelcome() {
    const view = $('welcome-view');
    const profile = currentProfile();
    const connected = isConnected();
    const g = state.gateway;
    const hostTitle = g.gatewayName || profileDisplayName(profile);
    let subText;
    if (connected) {
      const version = g.dshVersion || state.host.version;
      subText = `已连接 ${hostTitle}${version ? ` · DeepSeek Harness ${version}` : ''}`;
    } else if (g.status === 'connecting' || g.status === 'authenticating') {
      subText = '正在连接网关，请稍候…';
    } else if (profile && !profile.hasToken) {
      subText = '这台主机缺少设备凭据，请在主机管理中重新配对。';
    } else {
      subText = '连接你的 DeepSeek Harness 主机，随时继续会话。';
    }

    const actions = [];
    if (connected) {
      actions.push(`<button type="button" class="primary-btn" data-action="new-session">${icon('plus', 15)}<span>新建会话</span></button>`);
    } else {
      actions.push(`<button type="button" class="primary-btn" data-action="connect-current">${icon('refresh', 15)}<span>连接主机</span></button>`);
    }
    actions.push(`<button type="button" class="secondary-btn" data-action="open-hosts">${icon('hosts', 15)}<span>主机管理</span></button>`);
    actions.push(`<button type="button" class="ghost-btn" data-action="open-settings">${icon('settings', 15)}<span>设置</span></button>`);

    let content = `
      <div class="welcome-inner">
        <div class="welcome-hero">
          <div class="welcome-hero-left">
            <div class="hero-kicker">${icon('link', 13)} DEEPSEEK HARNESS · WINDOWS</div>
            <h1 class="hero-title">探索未至之境</h1>
            <p class="hero-sub" style="margin:0">${esc(subText)}</p>
          </div>
          <div class="welcome-actions">${actions.join('')}</div>
        </div>`;

    if (connected) {
      const stats = [
        ['主机', hostTitle],
        ['DSH 版本', g.dshVersion || state.host.dshVersion || state.host.version || '—'],
        ['默认模型', state.host.model || '—'],
        ['连接方式', `${methodLabel(g.endpoint) || '—'}`],
        ['端点', g.endpoint || '—'],
        ['延迟', g.latencyMs != null ? `${g.latencyMs} ms` : '—'],
      ];
      content += `<div class="glass-card host-grid">${stats
        .map(
          ([label, value]) =>
            `<div class="host-stat"><span class="stat-label">${esc(label)}</span><span class="stat-value" title="${esc(value)}">${esc(value)}</span></div>`
        )
        .join('')}</div>`;
    } else if (g.status === 'failed' || g.status === 'connecting' || g.status === 'authenticating') {
      const isFailed = g.status === 'failed';
      content += `
        <div class="glass-card disconnected-panel">
          <div class="disconnected-row">
            <div class="disconnected-icon">${isFailed ? icon('warn', 19) : `<span class="spinner"></span>`}</div>
            <div style="flex:1;min-width:0">
              <div class="disconnected-title">${isFailed ? (g.willReconnect ? '连接中断，正在自动重连' : '无法连接到网关') : g.status === 'authenticating' ? '正在认证设备凭据…' : '正在连接网关…'}</div>
              <div class="disconnected-text">${esc(isFailed ? g.lastError?.message || '连接失败' : g.endpoint || '')}</div>
              ${isFailed && g.endpoint ? `<div class="disconnected-text" style="font-family:var(--font-mono);font-size:0.74rem;margin-top:4px">${esc(g.endpoint)}</div>` : ''}
            </div>
          </div>
          <div class="pair-actions">
            <button type="button" class="secondary-btn" data-action="reconnect-gateway">${icon('refresh', 15)}<span>立即重试</span></button>
            <button type="button" class="ghost-btn" data-action="open-hosts">${icon('paste', 15)}<span>重新配对 / 添加主机</span></button>
          </div>
        </div>`;
    } else {
      content += `
        <div class="glass-card disconnected-panel">
          <div class="disconnected-row">
            <div class="disconnected-icon">${icon('warn', 19)}</div>
            <div style="flex:1;min-width:0">
              <div class="disconnected-title">${profile ? '主机尚未连接' : '还没有主机'}</div>
              <div class="disconnected-text">${esc(
                profile
                  ? profile.hasToken
                    ? `点击「连接主机」通过 ${profile.endpoints?.[0] || ''} 建立连接。`
                    : '这台主机缺少设备凭据，请在主机管理中重新配对。'
                  : '请先在主机管理中粘贴配对内容添加主机。'
              )}</div>
            </div>
          </div>
          <div class="pair-actions">
            <button type="button" class="secondary-btn" data-action="open-hosts">${icon('hosts', 15)}<span>打开主机管理</span></button>
          </div>
        </div>`;
    }

    if (connected) {
      content += `<div class="section-heading"><h2>工作区</h2><span class="info-hint">${state.workspacesLoaded ? `${state.workspaces.length} 个工作区` : '加载中…'}</span></div>`;
      if (!state.workspacesLoaded) {
        content += `<div class="loading-line"><span class="spinner"></span>正在加载工作区…</div>`;
      } else if (state.workspaces.length === 0) {
        content += `
          <div class="glass-card" style="padding:18px 20px;display:flex;align-items:center;justify-content:space-between;gap:14px;flex-wrap:wrap">
            <div>
              <div style="font-weight:650;font-size:0.92rem">尚未获取到工作区</div>
              <div class="info-hint" style="margin-top:4px">仍可新建会话并直接发送消息。</div>
            </div>
            <button type="button" class="primary-btn" data-action="new-session">${icon('plus', 15)}<span>新建会话</span></button>
          </div>`;
      } else {
        content += `<div class="workspace-cards">${state.workspaces
          .map((workspace) => {
            const activeCount = (workspace.sessionIds || []).filter((id) => !state.archivedIds.has(id)).length;
            return `
              <div class="workspace-card">
                <div class="workspace-card-title"><span class="ws-icon">${icon('folder', 16)}</span><span title="${esc(workspace.title)}">${esc(workspace.title)}</span></div>
                <div class="workspace-card-path" title="${esc(workspace.path)}">${esc(workspace.path)}</div>
                <div class="workspace-card-foot">
                  <span>${activeCount} 个会话</span>
                  <button type="button" class="small-btn" data-action="new-session" data-workspace-id="${esc(workspace.workspaceId)}">${icon('plus', 13)}<span>新建会话</span></button>
                </div>
              </div>`;
          })
          .join('')}</div>`;
      }

      const recent = sortSessions(state.sessions.filter((session) => !state.archivedIds.has(session.id))).slice(0, 6);
      content += `<div class="section-heading" style="margin-top:4px"><h2>最近会话</h2></div>`;
      if (recent.length === 0) {
        content += `<div class="glass-card" style="padding:18px 20px;color:var(--muted);font-size:0.86rem">还没有会话，点击「新建会话」开始与 Agent 对话。</div>`;
      } else {
        content += `<div class="recent-list">${recent
          .map(
            (session) => `
          <button type="button" class="recent-row" data-action="select-session" data-session-id="${esc(session.id)}">
            <span class="status-dot ${sessionRunning(session) ? 'ok pulse' : ''}"></span>
            <span class="recent-row-title">${esc(sessionTitle(session))}</span>
            <span class="recent-row-time">${esc(relativeTime(session.updatedAt))}</span>
          </button>`
          )
          .join('')}</div>`;
      }
    }

    content += '</div>';
    view.innerHTML = content;
  }

  /* ------------------------------------------------------------------ */
  /* Rendering: chat header, messages, pending cards, composer, drawer   */
  /* ------------------------------------------------------------------ */

  function renderActiveView() {
    const showOnboarding = state.profiles.length === 0;
    const showChat = !showOnboarding && Boolean(state.selectedSessionId);
    const showWelcome = !showOnboarding && !showChat;
    $('onboarding-view').hidden = !showOnboarding;
    $('welcome-view').hidden = !showWelcome;
    $('chat-view').hidden = !showChat;
    if (showOnboarding) {
      renderOnboarding();
    } else if (showWelcome) {
      renderWelcome();
    } else {
      renderChatHeader();
      renderMessages();
      renderPendingCards();
      renderComposer();
      renderInfoDrawer();
    }
  }

  function renderAll() {
    renderTitlebar();
    renderSidebar();
    renderActiveView();
  }

  function renderChatHeader() {
    const root = $('chat-header');
    if (!root) return;
    const session = state.selectedSessionId ? findSession(state.selectedSessionId) : null;
    if (!session) {
      root.innerHTML = '';
      return;
    }
    const title = sessionTitle(session);
    const workspace = sessionWorkspace(session);
    const running = sessionRunning(session);
    const subParts = [];
    if (workspace) subParts.push(workspace.title || workspace.path);
    if (session.origin === 'subagent') subParts.push('子代理');
    subParts.push(session.id);
    root.innerHTML = `
      <div class="chat-header-left">
        <span class="status-dot header-dot ${running ? 'ok pulse' : ''}" title="${running ? 'Agent 运行中' : '空闲'}"></span>
        <div class="chat-title-wrap">
          <div class="chat-title" title="${esc(title)}">${esc(title)}</div>
          <div class="chat-sub" title="${esc(subParts.join(' · '))}">${esc(subParts.join(' · '))}</div>
        </div>
      </div>
      <div class="chat-header-actions">
        <button type="button" class="head-btn" data-action="rename-session" title="重命名会话">${icon('edit', 15)}<span>重命名</span></button>
        <button type="button" class="head-btn" data-action="archive-session" title="归档会话">${icon('archive', 15)}<span>归档</span></button>
        <button type="button" class="head-btn ${state.infoOpen ? 'active' : ''}" data-action="toggle-info" title="会话信息与模型设置">${icon('info', 15)}<span>信息</span></button>
      </div>`;
  }

  function renderSessionImages(sessionId, images) {
    if (!Array.isArray(images) || images.length === 0) return '';
    const parts = [];
    for (const raw of images) {
      const image = raw && raw.attachmentId ? raw : readImageAttachment(raw);
      if (!image) continue;
      const key = `${sessionId}:${image.attachmentId}`;
      const url = state.attachmentCache.get(key);
      if (url) {
        parts.push(
          `<button type="button" class="image-thumb" data-action="view-image" data-src="${esc(url)}" title="${esc(image.name || '图片')}"><img src="${esc(url)}" alt="${esc(image.name || '图片')}" loading="lazy"></button>`
        );
      } else {
        parts.push(
          `<div class="image-placeholder" data-attachment-id="${esc(image.attachmentId)}" data-session-id="${esc(sessionId)}"><span class="spinner"></span><span>正在加载图片…</span></div>`
        );
      }
    }
    return parts.length ? `<div class="image-grid">${parts.join('')}</div>` : '';
  }

  function renderFiles(files) {
    if (!Array.isArray(files) || files.length === 0) return '';
    const chips = files
      .filter((file) => file && (file.path || file.name || file.attachmentId))
      .map((file) => {
        const label = file.name || file.path || file.attachmentId;
        return `<div class="file-chip" title="${esc(file.path || label)}"><span>${icon('folder', 13)}</span><span class="file-name">${esc(label)}</span>${file.bytes ? `<span class="file-size">${esc(formatBytes(file.bytes))}</span>` : ''}</div>`;
      });
    return chips.length ? `<div class="file-chips">${chips.join('')}</div>` : '';
  }

  function markdownHtml(item) {
    const text = item.text || '';
    if (!item._md || item._md.text !== text) {
      item._md = { text, html: Markdown.render(text) };
    }
    return item._md.html;
  }

  function isDetailsOpen(conv, id) {
    return conv.openDetails && conv.openDetails.has(id);
  }

  function renderUserText(item) {
    if (Array.isArray(item.textParts) && item.textParts.some((part) => part && part.type === 'quote')) {
      return item.textParts
        .map((part) => {
          if (!part || typeof part.text !== 'string') return '';
          if (part.type === 'quote') return `<div class="quote-part">${esc(part.text)}</div>`;
          return esc(part.text);
        })
        .join('');
    }
    return esc(item.text || '');
  }

  function renderItem(item, conv) {
    const sessionId = conv.sessionId;
    const time = formatClock(item.time);
    switch (item.kind) {
      case 'user': {
        const hasContent = item.text || (item.images && item.images.length) || (item.files && item.files.length);
        if (!hasContent) return '';
        return `
          <div class="msg msg-user" data-item-id="${esc(item.id)}">
            <div class="user-bubble">${renderUserText(item)}${renderSessionImages(sessionId, item.images)}${renderFiles(item.files)}</div>
            <div class="msg-meta">
              <span>${esc(time)}</span>
              ${item.text ? `<button type="button" class="msg-copy" data-action="copy-item" data-item-id="${esc(item.id)}" title="复制">${icon('copy', 13)}</button>` : ''}
            </div>
          </div>`;
      }
      case 'context': {
        if (!state.settings.showContext) return '';
        const detailsId = `context-${item.id}`;
        return `
          <details class="context-card" data-details-id="${esc(detailsId)}" ${isDetailsOpen(conv, detailsId) ? 'open' : ''}>
            <summary><span>${esc(item.title || '上下文')}</span><span style="margin-left:auto;font-weight:500;font-size:0.7rem;opacity:.8">${esc(time)}</span></summary>
            <div class="context-body">${esc(item.text || '')}${renderSessionImages(sessionId, item.images)}</div>
          </details>`;
      }
      case 'assistant': {
        const streaming = item.streaming === true;
        const hasText = Boolean(item.text);
        const hasImages = Array.isArray(item.images) && item.images.length > 0;
        const hasFiles = Array.isArray(item.files) && item.files.length > 0;
        let body = '';
        if (hasText) {
          body += `<div class="md-content">${markdownHtml(item)}${streaming ? '<span class="stream-caret"></span>' : ''}</div>`;
        } else if (streaming) {
          body += `<div class="thinking-dots"><i></i><i></i><i></i><span>正在生成回复…</span></div>`;
        }
        if (hasImages) body += renderSessionImages(sessionId, item.images);
        if (hasFiles) body += renderFiles(item.files);
        if (!body && !streaming) return '';
        const name = item.title || 'DeepSeek';
        return `
          <div class="msg msg-assistant ${streaming ? 'streaming' : ''} ${item.isError ? 'is-error' : ''}" data-item-id="${esc(item.id)}">
            <div class="assistant-head">
              <span class="assistant-avatar"><img src="assets/mark.svg" alt=""></span>
              <span>${esc(name)}</span>
              ${item.isError ? '<span class="msg-error-badge">异常结束</span>' : ''}
            </div>
            ${body}
            <div class="msg-meta">
              <span>${esc(time)}</span>
              ${hasText ? `<button type="button" class="msg-copy" data-action="copy-item" data-item-id="${esc(item.id)}" title="复制正文">${icon('copy', 13)}</button>` : ''}
            </div>
          </div>`;
      }
      case 'reasoning': {
        if (!state.settings.showReasoning) return '';
        const detailsId = `reason-${item.id}`;
        if (!item.text) return '';
        return `
          <details class="reasoning-card ${item.isError ? 'is-error' : ''}" data-details-id="${esc(detailsId)}" ${isDetailsOpen(conv, detailsId) ? 'open' : ''}>
            <summary>
              <span>${esc(item.title || '思考过程')}</span>
              ${item.streaming ? '<span class="spinner" style="width:11px;height:11px;border-width:1.5px"></span>' : ''}
              <span style="margin-left:auto;font-weight:500;font-size:0.7rem;opacity:.8">${esc(time)}</span>
            </summary>
            <div class="md-content reasoning-content">${markdownHtml(item)}</div>
          </details>`;
      }
      case 'tool': {
        const detailsId = `tool-${item.id}`;
        const status = item.status || 'running';
        let stateText;
        if (status === 'running') stateText = item.streaming ? '准备中…' : '执行中…';
        else if (status === 'error') stateText = '失败';
        else stateText = '已完成';
        const sections = [];
        if (item.text) {
          sections.push(`<div class="tool-section"><div class="tool-label">调用参数</div><pre class="tool-args">${esc(item.text.length > 20000 ? `${item.text.slice(0, 20000)}\n…` : item.text)}</pre></div>`);
        }
        if (item.result != null) {
          const resultText = item.result.length > 24000 ? `${item.result.slice(0, 24000)}\n…` : item.result;
          sections.push(`<div class="tool-section"><div class="tool-label">执行结果</div><pre class="tool-result">${esc(resultText || '（无输出）')}</pre></div>`);
        }
        const imagesHtml = renderSessionImages(sessionId, item.images);
        if (imagesHtml) sections.push(imagesHtml);
        if (sections.length === 0) sections.push(`<div class="info-hint">${status === 'running' ? '等待工具返回结果…' : '没有可显示的详情'}</div>`);
        return `
          <details class="tool-card ${status}" data-details-id="${esc(detailsId)}" ${isDetailsOpen(conv, detailsId) ? 'open' : ''}>
            <summary>
              <span class="tool-dot"></span>
              <span class="tool-name">${esc(item.title || '工具调用')}</span>
              <span class="tool-state">${esc(stateText)}</span>
            </summary>
            <div class="tool-body">${sections.join('')}</div>
          </details>`;
      }
      case 'tool_result': {
        const detailsId = `tool-result-${item.id}`;
        const text = item.text || '';
        return `
          <details class="tool-card ${item.isError ? 'error' : 'done'}" data-details-id="${esc(detailsId)}" ${isDetailsOpen(conv, detailsId) ? 'open' : ''}>
            <summary>
              <span class="tool-dot"></span>
              <span class="tool-name">${esc(item.title || '工具结果')}</span>
              <span class="tool-state">${item.isError ? '失败' : '完成'}</span>
            </summary>
            <div class="tool-body">
              <pre class="tool-result">${esc(text.length > 24000 ? `${text.slice(0, 24000)}\n…` : text || '（无输出）')}</pre>
              ${renderSessionImages(sessionId, item.images)}
            </div>
          </details>`;
      }
      case 'status': {
        return `
          <div class="status-line ${item.isError ? 'is-error' : ''}">
            <span class="status-dot"></span>
            <span class="status-title">${esc(item.title || '')}</span>
            <span class="status-text">${esc(item.text || '')}</span>
            <span style="margin-left:auto;opacity:.65;font-size:.7rem">${esc(time)}</span>
          </div>`;
      }
      case 'images': {
        const html = renderSessionImages(sessionId, item.images);
        return html || '';
      }
      default:
        return '';
    }
  }

  function renderMessages() {
    const conv = getSelectedConv();
    const container = $('messages-inner');
    const scroll = $('messages-scroll');
    if (!container || !scroll) return;
    if (!conv) {
      container.innerHTML = '';
      return;
    }
    const preserve = state.preserveScrollOnNextRender;
    state.preserveScrollOnNextRender = false;
    const prevHeight = scroll.scrollHeight;
    const prevTop = scroll.scrollTop;

    let html = '';
    if (conv.hasMore || conv.loadingOlder) {
      html += `<div class="load-older-wrap"><button type="button" class="ghost-btn" data-action="load-older" ${conv.loadingOlder ? 'disabled' : ''}>${conv.loadingOlder ? '<span class="spinner"></span><span>正在加载更早的消息…</span>' : '加载更早的消息'}</button></div>`;
    }
    if (conv.loading && conv.items.length === 0) {
      html += `<div class="loading-line"><span class="spinner"></span><span>正在加载历史记录…</span></div>`;
    }
    if (conv.error && conv.items.length === 0 && !conv.loading) {
      html += `
        <div class="empty-chat">
          <div class="empty-chat-mark">${icon('warn', 24)}</div>
          <div class="empty-chat-title">加载历史失败</div>
          <div class="empty-chat-text">${esc(conv.error)}</div>
          <div class="pair-actions" style="justify-content:center">
            <button type="button" class="secondary-btn" data-action="retry-history">${icon('refresh', 15)}<span>重试</span></button>
          </div>
        </div>`;
    }
    if (conv.items.length === 0 && !conv.loading && !conv.error) {
      html += `
        <div class="empty-chat">
          <div class="empty-chat-mark"><img src="assets/mark.svg" alt=""></div>
          <div class="empty-chat-title">开始新的对话</div>
          <div class="empty-chat-text">在下方描述你想让 Agent 完成的任务，支持 Markdown 回复、实时流式输出、工具调用审批与提问。</div>
        </div>`;
    }
    if (conv.items.length > 0) {
      const chunks = [];
      for (const item of conv.items) {
        const rendered = renderItem(item, conv);
        if (rendered) chunks.push(rendered);
      }
      html += chunks.join('');
    }
    container.innerHTML = html;
    if (preserve) {
      scroll.scrollTop = prevTop + (scroll.scrollHeight - prevHeight);
    } else if (state.scrollPinned) {
      scroll.scrollTop = scroll.scrollHeight;
    }
    hydrateAttachments(container);
  }

  function renderPendingCards() {
    const root = $('pending-cards');
    if (!root) return;
    capturePendingInputs();
    const sessionId = state.selectedSessionId;
    if (!sessionId) {
      root.innerHTML = '';
      return;
    }
    const questions = [...state.pendingQuestions.values()].filter((item) => item.sessionId === sessionId);
    const approvals = [...state.pendingApprovals.values()].filter((item) => item.sessionId === sessionId);
    if (questions.length === 0 && approvals.length === 0) {
      root.innerHTML = '';
      return;
    }
    const parts = [];
    for (const pending of questions) {
      const draft = state.questionDrafts.get(pending.rpcId) || { selected: {}, custom: {} };
      const busy = ['submitting', 'accepted', 'cancelling'].includes(pending.status);
      let statusText = '';
      let statusClass = '';
      if (pending.status === 'submitting') statusText = '正在提交回答…';
      else if (pending.status === 'cancelling') statusText = '正在取消…';
      else if (pending.status === 'accepted') {
        statusText = '已提交，等待 Agent 继续…';
        statusClass = 'ok';
      } else if (pending.status === 'failed') {
        statusText = pending.error || '提交失败';
        statusClass = 'error';
      } else if (pending.replay) statusText = '这是等待你回答的问题（重放）';
      const blocks = pending.questions
        .map((question, questionIndex) => {
          const qid = String(question.id ?? questionIndex);
          const selected = Array.isArray(draft.selected?.[qid]) ? draft.selected[qid] : [];
          const custom = draft.custom?.[qid] || '';
          const multi = question.multiSelect === true;
          const inputType = multi ? 'checkbox' : 'radio';
          const options = Array.isArray(question.options) ? question.options : [];
          const optionsHtml = options
            .map((option, optionIndex) => {
              const value = typeof option.label === 'string' ? option.label : String(option ?? '');
              const checked = selected.includes(value);
              return `
                <label class="option-row">
                  <input type="${inputType}" name="q-${esc(pending.rpcId)}-${esc(qid)}" value="${esc(value)}" data-question-id="${esc(qid)}" ${checked ? 'checked' : ''} ${busy ? 'disabled' : ''}>
                  <span class="option-main">
                    <span class="option-label">${esc(value || `选项 ${optionIndex + 1}`)}</span>
                    ${option.description ? `<span class="option-desc">${esc(option.description)}</span>` : ''}
                  </span>
                </label>`;
            })
            .join('');
          return `
            <div class="question-block" data-question-id="${esc(qid)}">
              ${question.header ? `<div class="question-header">${esc(question.header)}</div>` : ''}
              <div class="question-title">${esc(question.question || '')}</div>
              ${question.detail ? `<div class="question-detail">${esc(question.detail)}</div>` : ''}
              ${optionsHtml ? `<div class="question-options">${optionsHtml}</div>` : ''}
              <input class="custom-answer" type="text" placeholder="${options.length ? '自定义回答（可选）' : '输入你的回答…'}" value="${esc(custom)}" data-question-id="${esc(qid)}" ${busy ? 'disabled' : ''} autocomplete="off">
            </div>`;
        })
        .join('');
      parts.push(`
        <div class="pending-card question-card" data-question-rpc="${esc(pending.rpcId)}">
          <div class="pending-head">
            <span class="pending-badge">${icon('info', 12)} Agent 需要你的回答</span>
            <span class="pending-session">${esc(sessionTitle(findSession(pending.sessionId)))}</span>
          </div>
          ${blocks}
          <div class="pending-actions">
            <span class="pending-status ${statusClass}">${esc(statusText)}</span>
            <button type="button" class="ghost-btn" data-action="question-cancel" data-rpc-id="${esc(pending.rpcId)}" ${busy ? 'disabled' : ''}>取消</button>
            <button type="button" class="primary-btn" data-action="question-submit" data-rpc-id="${esc(pending.rpcId)}" ${busy ? 'disabled' : ''}>提交回答</button>
          </div>
        </div>`);
    }
    for (const pending of approvals) {
      const busy = ['submitting', 'accepted'].includes(pending.status);
      let statusText = '';
      let statusClass = '';
      if (pending.status === 'submitting') statusText = pending.outcome === 'rejected' ? '正在拒绝…' : '正在允许…';
      else if (pending.status === 'accepted') {
        statusText = pending.outcome === 'rejected' ? '已拒绝，等待 Agent 继续…' : '已允许，等待 Agent 继续…';
        statusClass = 'ok';
      } else if (pending.status === 'failed') {
        statusText = pending.error || '提交失败';
        statusClass = 'error';
      }
      const reason = reasonLabel(pending.displayReason, pending.reason);
      parts.push(`
        <div class="pending-card approval">
          <div class="pending-head">
            <span class="pending-badge">${icon('warn', 12)} 工具审批请求</span>
            <span class="pending-session">${esc(sessionTitle(findSession(pending.sessionId)))}</span>
          </div>
          <div class="approval-tool">${esc(pending.toolName || '工具调用')}${pending.callId ? ` <span style="opacity:.6;font-weight:400">· ${esc(pending.callId)}</span>` : ''}</div>
          ${reason ? `<div class="approval-reason">${esc(reason)}</div>` : ''}
          <div class="pending-actions">
            <span class="pending-status ${statusClass}">${esc(statusText)}</span>
            <button type="button" class="danger-btn" data-action="approval-reject" data-rpc-id="${esc(pending.rpcId)}" ${busy ? 'disabled' : ''}>拒绝</button>
            <button type="button" class="primary-btn" data-action="approval-allow" data-rpc-id="${esc(pending.rpcId)}" ${busy ? 'disabled' : ''}>允许一次</button>
          </div>
        </div>`);
    }
    root.innerHTML = parts.join('');
    if (state.scrollPinned) {
      const scroll = $('messages-scroll');
      if (scroll) scroll.scrollTop = scroll.scrollHeight;
    }
  }

  function renderComposer() {
    const connected = isConnected();
    const conv = getSelectedConv();
    const key = composerKey();
    const images = state.pendingImages.get(key) || [];
    const attachRoot = $('pending-attachments');
    if (attachRoot) {
      if (images.length === 0) {
        attachRoot.hidden = true;
        attachRoot.innerHTML = '';
      } else {
        attachRoot.hidden = false;
        attachRoot.innerHTML = images
          .map(
            (image, index) => `
          <div class="attachment-chip">
            <img class="attachment-thumb" src="data:${esc(image.mediaType)};base64,${esc(image.data)}" alt="">
            <span class="attachment-name" title="${esc(image.name || '')}">${esc(image.name || '图片')}</span>
            <button type="button" class="attachment-remove" data-action="remove-image" data-index="${index}" title="移除">${icon('close', 11)}</button>
          </div>`
          )
          .join('');
      }
    }
    $('attach-btn').innerHTML = icon('attach', 17);
    $('send-btn').innerHTML = icon('send', 18, 2);
    $('stop-btn').innerHTML = icon('stop', 15);
    const mode = state.settings.sendMode === 'steer' ? 'steer' : 'queue';
    const modeBtn = $('mode-btn');
    modeBtn.textContent = mode === 'steer' ? '插话' : '排队';
    modeBtn.classList.toggle('steer', mode === 'steer');
    modeBtn.title = mode === 'steer' ? '发送模式：插话（立即影响当前回合）' : '发送模式：排队（等待当前回合结束）';

    const modelPill = $('model-pill');
    if (modelPill) {
      const session = state.selectedSessionId ? findSession(state.selectedSessionId) : null;
      const modelLabel = state.host.model || state.info.models?.current?.model || session?.agentPreset || '默认模型';
      modelPill.textContent = modelLabel;
      modelPill.title = `会话信息与模型设置 · ${modelLabel}`;
    }

    const status = $('composer-status');
    if (status) {
      let text = '';
      if (!connected) text = '未连接';
      else if (conv && conv.pendingSending) text = '发送中…';
      else if (conv && conv.running) text = 'Agent 运行中';
      status.textContent = text;
    }
    const stopBtn = $('stop-btn');
    stopBtn.hidden = !(connected && conv && conv.running && !conv.pendingSending);
    if (!stopBtn.hidden) stopBtn.title = '停止生成';
    updateComposerButtons();
  }

  function updateComposerButtons() {
    const input = $('composer-input');
    const sendBtn = $('send-btn');
    if (!input || !sendBtn) return;
    const key = composerKey();
    const images = state.pendingImages.get(key) || [];
    const conv = getSelectedConv();
    const canSend = isConnected() && Boolean(input.value.trim() || images.length > 0) && !(conv && conv.pendingSending);
    sendBtn.disabled = !canSend;
    $('attach-btn').disabled = !isConnected();
  }

  function renderInfoDrawer() {
    const drawer = $('info-drawer');
    if (!drawer) return;
    if (!state.infoOpen || !state.selectedSessionId) {
      drawer.hidden = true;
      drawer.innerHTML = '';
      return;
    }
    drawer.hidden = false;
    const sessionId = state.selectedSessionId;
    const session = findSession(sessionId);
    const conv = getConversationSafe(sessionId);
    const workspace = sessionWorkspace(session);
    const info = state.info;
    const sections = [];

    const basicRows = [
      `<div class="info-row"><span class="info-label">会话 ID</span><span class="info-value mono">${esc(sessionId)}</span></div>`,
      workspace ? `<div class="info-row"><span class="info-label">工作区</span><span class="info-value">${esc(workspace.title)}</span></div>` : '',
      session?.cwd ? `<div class="info-row"><span class="info-label">目录</span><span class="info-value mono">${esc(session.cwd)}</span></div>` : '',
      session?.agentPreset ? `<div class="info-row"><span class="info-label">Agent 预设</span><span class="info-value">${esc(session.agentPreset)}</span></div>` : '',
      `<div class="info-row"><span class="info-label">状态</span><span class="info-value">${sessionRunning(session) ? '运行中' : '空闲'}</span></div>`,
      `<div class="info-row"><span class="info-label">消息项</span><span class="info-value">${conv ? conv.items.length : 0}</span></div>`,
    ].filter(Boolean);
    sections.push(`<div class="info-section"><div class="info-section-title">会话</div>${basicRows.join('')}</div>`);

    // Model section
    let modelHtml = '';
    if (info.modelsLoading && !info.models) {
      modelHtml = `<div class="loading-line" style="padding:4px 0"><span class="spinner"></span><span>正在读取模型列表…</span></div>`;
    } else if (info.modelsError && !info.models) {
      modelHtml = `<div class="info-hint" style="color:var(--danger)">${esc(info.modelsError)}</div>`;
    } else if (info.models) {
      const groups = info.models.groups || [];
      if (groups.length === 0) {
        modelHtml = `<div class="info-hint">网关没有返回可选模型。</div>`;
      } else {
        const options = groups
          .map((group) => {
            const groupModels = (group.models || [])
              .map((model) => {
                const value = `${group.id}::${model.id}`;
                const selected =
                  state.info.selectedProvider === group.id && state.info.selectedModel === model.id ? 'selected' : '';
                return `<option value="${esc(value)}" ${selected}>${esc(model.name || model.id)}</option>`;
              })
              .join('');
            return `<optgroup label="${esc(group.name || group.id)}">${groupModels}</optgroup>`;
          })
          .join('');
        modelHtml += `<select class="select-input" data-info-model>${options}</select>`;
        const selection = currentSelectionFromModels();
        if (selection && selection.model.reasoning && Array.isArray(selection.model.reasoning.efforts) && selection.model.reasoning.efforts.length > 0) {
          const efforts = selection.model.reasoning.efforts
            .map((effort) => {
              const selected = state.info.selectedEffort === effort.id ? 'selected' : '';
              return `<option value="${esc(effort.id)}" ${selected}>${esc(effort.name || effort.id)}</option>`;
            })
            .join('');
          modelHtml += `<div class="info-row" style="align-items:center"><span class="info-label">思考强度</span></div><select class="select-input" data-info-effort>${efforts}</select>`;
        }
        modelHtml += `<div class="info-hint">${info.models.routable ? '模型目录可路由' : '当前选择不可路由或网关未提供目录'}</div>`;
        modelHtml += `<button type="button" class="small-btn" data-action="save-default-model">${icon('check', 13)}<span>设为默认模型</span></button>`;
      }
    } else {
      modelHtml = `<div class="info-hint">尚未获取模型信息。</div>`;
    }
    sections.push(`<div class="info-section"><div class="info-section-title">模型</div>${modelHtml}</div>`);

    // Permission section
    let permissionHtml = '';
    if (info.permissionsLoading && !info.permissions) {
      permissionHtml = `<div class="loading-line" style="padding:4px 0"><span class="spinner"></span><span>正在读取权限选项…</span></div>`;
    } else if (info.permissionsError && !info.permissions) {
      permissionHtml = `<div class="info-hint" style="color:var(--danger)">${esc(info.permissionsError)}</div>`;
    } else if (info.permissions) {
      const options = Array.isArray(info.permissions.options) ? info.permissions.options : [];
      if (options.length > 0) {
        const current = info.permissions.currentValue ?? '';
        permissionHtml += `<select class="select-input" data-info-permission>${options
          .map((option) => `<option value="${esc(option.value)}" ${option.value === current ? 'selected' : ''}>${esc(option.name || option.value)}</option>`)
          .join('')}</select>`;
        const currentOption = options.find((option) => option.value === current);
        if (currentOption && currentOption.description) {
          permissionHtml += `<div class="info-hint">${esc(currentOption.description)}</div>`;
        }
      } else {
        permissionHtml += `<div class="info-hint">网关没有返回可切换的权限选项。</div>`;
      }
      const facts = [];
      if (info.permissions.preset) facts.push(['预设', info.permissions.preset]);
      if (info.permissions.sandbox) facts.push(['沙箱', info.permissions.sandbox]);
      if (info.permissions.approval) facts.push(['审批', info.permissions.approval]);
      if (facts.length) {
        permissionHtml += facts
          .map(([label, value]) => `<div class="info-row"><span class="info-label">${esc(label)}</span><span class="info-value">${esc(value)}</span></div>`)
          .join('');
      }
      permissionHtml += `<div class="info-hint">这些是 Harness Agent 权限，不是 Windows 本机文件权限。</div>`;
    } else {
      permissionHtml = `<div class="info-hint">尚未获取权限信息。</div>`;
    }
    sections.push(`<div class="info-section"><div class="info-section-title">权限</div>${permissionHtml}</div>`);

    // Usage section
    let usageHtml = '';
    if (info.usageLoading && !info.usage && !info.stats) {
      usageHtml = `<div class="loading-line" style="padding:4px 0"><span class="spinner"></span><span>正在读取用量…</span></div>`;
    } else if (info.usageError && !info.usage && !info.stats) {
      usageHtml = `<div class="info-hint" style="color:var(--danger)">${esc(info.usageError)}</div>`;
    } else {
      const pressure = info.usage?.pressure || info.stats?.pressure || null;
      if (pressure) {
        const used = pressure.projectedTokens ?? pressure.pressureTokens;
        const windowSize = pressure.contextWindow;
        if (typeof used === 'number' && typeof windowSize === 'number' && windowSize > 0) {
          const percent = Math.min(100, Math.round((used / windowSize) * 100));
          usageHtml += `
            <div class="info-row"><span class="info-label">上下文占用</span><span class="info-value">${formatNumber(used)} / ${formatNumber(windowSize)} · ${percent}%</span></div>
            <div class="usage-bar"><span style="width:${percent}%"></span></div>`;
        } else if (typeof used === 'number') {
          usageHtml += `<div class="info-row"><span class="info-label">上下文 tokens</span><span class="info-value">${formatNumber(used)}</span></div>`;
        }
      }
      const totals = info.usage?.tokenUsage?.totals || info.stats?.tokenUsage?.totals || null;
      if (totals) {
        usageHtml += `
          <div class="info-row"><span class="info-label">输入 tokens</span><span class="info-value">${formatNumber(totals.inputTokens ?? 0)}</span></div>
          <div class="info-row"><span class="info-label">输出 tokens</span><span class="info-value">${formatNumber(totals.outputTokens ?? 0)}</span></div>
          <div class="info-row"><span class="info-label">缓存读取</span><span class="info-value">${formatNumber(totals.cacheReadTokens ?? 0)}</span></div>`;
      }
      const stats = info.stats?.stats || null;
      if (stats) {
        usageHtml += `
          <div class="info-row"><span class="info-label">回合 / 步骤</span><span class="info-value">${stats.turns ?? '—'} / ${stats.steps ?? '—'}</span></div>
          ${stats.llmMs != null ? `<div class="info-row"><span class="info-label">模型耗时</span><span class="info-value">${esc(formatDuration(stats.llmMs))}</span></div>` : ''}
          ${stats.toolMs != null ? `<div class="info-row"><span class="info-label">工具耗时</span><span class="info-value">${esc(formatDuration(stats.toolMs))}</span></div>` : ''}
          ${stats.ttftMs != null ? `<div class="info-row"><span class="info-label">首 token</span><span class="info-value">${esc(formatDuration(stats.ttftMs))}</span></div>` : ''}`;
      }
      if (!usageHtml) usageHtml = `<div class="info-hint">网关返回中没有用量数据。</div>`;
      usageHtml += `<button type="button" class="small-btn" data-action="refresh-info">${icon('refresh', 13)}<span>刷新统计</span></button>`;
    }
    sections.push(`<div class="info-section"><div class="info-section-title">上下文与用量</div>${usageHtml}</div>`);

    sections.push(`<div class="pair-actions" style="padding:0 2px"><button type="button" class="ghost-btn" data-action="rename-session">${icon('edit', 14)}<span>重命名</span></button><button type="button" class="ghost-btn" data-action="archive-session">${icon('archive', 14)}<span>归档会话</span></button></div>`);

    drawer.innerHTML = `
      <div class="info-head">
        <span class="info-title">会话信息</span>
        <button type="button" class="info-close" data-action="toggle-info" title="关闭">${icon('close', 16)}</button>
      </div>
      ${sections.join('')}`;
  }

  function getConversationSafe(sessionId) {
    return state.conversations.get(sessionId) || null;
  }

  /* ------------------------------------------------------------------ */
  /* Rendering: modals                                                   */
  /* ------------------------------------------------------------------ */

  function openModal(modal) {
    state.modal = modal;
    renderModal();
  }

  function closeModal() {
    state.modal = null;
    renderModal();
  }

  function renderModal() {
    const root = $('modal-root');
    if (!root) return;
    if (!state.modal) {
      root.innerHTML = '';
      return;
    }
    const previousBody = root.querySelector('.modal-body');
    const previousScroll = previousBody ? previousBody.scrollTop : 0;
    const modal = state.modal;
    let html = '';
    if (modal.type === 'hosts') {
      const list = state.profiles.length
        ? state.profiles
            .map((profile) => {
              const isActive = state.gateway.profileId === profile.localId && (state.gateway.status === 'connected' || state.gateway.status === 'connecting' || state.gateway.status === 'authenticating');
              const isCurrent = state.gateway.profileId === profile.localId || (!state.gateway.profileId && state.selectedProfileId === profile.localId);
              let statusText = '未连接';
              let dot = '';
              if (state.gateway.profileId === profile.localId) {
                if (state.gateway.status === 'connected') {
                  statusText = '已连接';
                  dot = 'ok';
                } else if (state.gateway.status === 'connecting' || state.gateway.status === 'authenticating') {
                  statusText = '正在连接…';
                  dot = 'warn pulse';
                } else if (state.gateway.status === 'failed') {
                  statusText = state.gateway.willReconnect ? '重连中' : '连接失败';
                  dot = 'err';
                }
              } else if (!profile.hasToken) {
                statusText = '缺少凭据，请重新配对';
                dot = 'err';
              } else {
                statusText = '已保存凭据';
              }
              const endpoints = Array.isArray(profile.endpoints) ? profile.endpoints : [];
              const endpointSelect =
                endpoints.length > 1
                  ? `<select class="endpoint-select" data-profile-endpoint="${esc(profile.localId)}" title="首选连接地址">${endpoints
                      .map((endpoint) => `<option value="${esc(endpoint)}" ${endpoint === profile.preferredEndpoint ? 'selected' : ''}>${esc(methodLabel(endpoint))} · ${esc(endpoint.replace(/^wss?:\/\//, '').split('/')[0])}</option>`)
                      .join('')}</select>`
                  : '';
              return `
                <div class="host-row ${isCurrent ? 'active' : ''}">
                  <div class="host-row-main">
                    <span class="host-avatar"><img src="assets/mark.svg" alt=""></span>
                    <div class="host-row-info">
                      <div class="host-row-name"><span class="status-dot ${dot}"></span><span>${esc(profileDisplayName(profile, state.gateway.profileId === profile.localId))}</span></div>
                      <div class="host-row-endpoint" title="${esc(profile.preferredEndpoint || endpoints[0] || '')}">${esc(profile.preferredEndpoint || endpoints[0] || '')}</div>
                      <div class="host-sub">${esc(statusText)} · ${endpoints.length} 个地址</div>
                    </div>
                  </div>
                  <div class="host-row-actions">
                    ${endpointSelect}
                    ${isActive
                      ? `<button type="button" class="small-btn" data-action="disconnect-gateway">断开</button>`
                      : `<button type="button" class="small-btn" data-action="connect-profile" data-profile-id="${esc(profile.localId)}" ${profile.hasToken ? '' : 'disabled title="缺少凭据，请在下方重新配对"'}>连接</button>`}
                    <button type="button" class="small-btn" data-action="open-rename-profile" data-profile-id="${esc(profile.localId)}">改名</button>
                    <button type="button" class="small-btn danger" data-action="remove-profile" data-profile-id="${esc(profile.localId)}">${icon('trash', 13)}</button>
                  </div>
                </div>`;
            })
            .join('')
        : `<div class="empty-hint" style="text-align:left;padding:4px 2px">还没有主机，在下方粘贴配对内容添加第一台主机。</div>`;

      html = `
        <div class="modal-card wide">
          <div class="modal-head">
            <h2 class="modal-title">主机管理</h2>
            <button type="button" class="modal-close" data-action="close-modal">${icon('close', 17)}</button>
          </div>
          <div class="modal-body">
            <div class="host-list">${list}</div>
            <div>
              <div class="card-title" style="font-size:0.95rem">添加主机 / 重新配对</div>
              <p class="card-sub">在桌面端 WebUI 的移动端配对页面复制配对内容（Base64URL），粘贴到这里完成配对。重新配对同一网关会更新地址并刷新设备凭据。</p>
            </div>
            <div class="pair-box">
              <textarea id="modal-pair-input" class="pair-textarea" spellcheck="false" placeholder="粘贴配对内容（以 eyJ... 开头的 Base64URL 字符串）">${esc(state.pairDraft)}</textarea>
              <div class="form-error">${esc(modal.error || '')}</div>
              <div class="pair-actions">
                <button type="button" class="primary-btn" data-action="submit-pair">${icon('link', 15)}<span>配对并连接</span></button>
                <button type="button" class="ghost-btn" data-action="paste-pair">${icon('paste', 15)}<span>从剪贴板粘贴</span></button>
              </div>
            </div>
          </div>
          <div class="modal-foot">
            <button type="button" class="ghost-btn" data-action="close-modal">关闭</button>
          </div>
        </div>`;
    } else if (modal.type === 'new-session') {
      const workspaces = state.workspaces || [];
      const rows = workspaces
        .map(
          (workspace) => `
        <label class="pick-row ${modal.workspaceId === workspace.workspaceId ? 'active' : ''}">
          <input type="radio" name="modal-workspace" value="${esc(workspace.workspaceId)}" ${modal.workspaceId === workspace.workspaceId ? 'checked' : ''}>
          <span class="pick-info">
            <span class="pick-title">${esc(workspace.title || workspace.path || workspace.workspaceId)}</span>
            <span class="pick-path">${esc(workspace.path || '')}</span>
          </span>
        </label>`
        )
        .join('');
      const noWorkspaceRow = `
        <label class="pick-row ${modal.workspaceId === '' ? 'active' : ''}">
          <input type="radio" name="modal-workspace" value="" ${modal.workspaceId === '' ? 'checked' : ''}>
          <span class="pick-info">
            <span class="pick-title">不指定工作区</span>
            <span class="pick-path">使用网关默认配置创建会话</span>
          </span>
        </label>`;
      html = `
        <div class="modal-card">
          <div class="modal-head">
            <h2 class="modal-title">新建会话</h2>
            <button type="button" class="modal-close" data-action="close-modal">${icon('close', 17)}</button>
          </div>
          <div class="modal-body">
            <div>
              <div class="card-title" style="font-size:0.95rem">选择工作区</div>
              <p class="card-sub">会话将归属于所选工作区，Agent 默认在该工作区目录下工作。</p>
            </div>
            <div class="workspace-pick-list">
              ${workspaces.length ? rows + noWorkspaceRow : `<div class="empty-hint" style="text-align:left;padding:4px 2px">网关尚未返回工作区列表，可直接不指定工作区创建。</div>` + noWorkspaceRow}
            </div>
            <div class="form-error">${esc(modal.error || '')}</div>
          </div>
          <div class="modal-foot">
            <button type="button" class="ghost-btn" data-action="close-modal" ${modal.creating ? 'disabled' : ''}>取消</button>
            <button type="button" class="primary-btn" data-action="confirm-new-session" ${modal.creating ? 'disabled' : ''}>${modal.creating ? '<span class="spinner"></span><span>正在创建…</span>' : `${icon('plus', 15)}<span>创建会话</span>`}</button>
          </div>
        </div>`;
    } else if (modal.type === 'rename-session' || modal.type === 'rename-profile') {
      const isSession = modal.type === 'rename-session';
      const label = isSession ? '会话标题' : '主机别名';
      const placeholder = isSession ? '输入新的会话标题' : '输入便于识别的主机别名（留空恢复默认名称）';
      html = `
        <div class="modal-card narrow">
          <div class="modal-head">
            <h2 class="modal-title">${isSession ? '重命名会话' : '重命名主机'}</h2>
            <button type="button" class="modal-close" data-action="close-modal">${icon('close', 17)}</button>
          </div>
          <div class="modal-body">
            <div class="setting-info">
              <span class="setting-label">${label}</span>
              <span class="setting-desc">${isSession ? '标题会同步到网关的会话列表。' : '别名只保存在本机，用于区分多个主机。'}</span>
            </div>
            <input id="rename-input" class="text-input" type="text" value="${esc(modal.value || '')}" placeholder="${esc(placeholder)}" autocomplete="off" maxlength="80">
            <div class="form-error">${esc(modal.error || '')}</div>
          </div>
          <div class="modal-foot">
            <button type="button" class="ghost-btn" data-action="close-modal">取消</button>
            <button type="button" class="primary-btn" data-action="${isSession ? 'confirm-rename-session' : 'confirm-rename-profile'}">${icon('check', 15)}<span>保存</span></button>
          </div>
        </div>`;
    } else if (modal.type === 'settings') {
      const settings = state.settings;
      const themeOptions = [
        ['system', '跟随系统'],
        ['light', '浅色'],
        ['dark', '深色'],
      ]
        .map(([value, label]) => `<button type="button" class="segment-btn ${settings.theme === value ? 'active' : ''}" data-action="set-theme" data-value="${value}">${label}</button>`)
        .join('');
      const fontSize = Math.min(140, Math.max(85, Number(settings.fontSize) || 100));
      html = `
        <div class="modal-card">
          <div class="modal-head">
            <h2 class="modal-title">设置</h2>
            <button type="button" class="modal-close" data-action="close-modal">${icon('close', 17)}</button>
          </div>
          <div class="modal-body">
            <div class="settings-group">
              <div class="settings-group-title">外观</div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">主题</span>
                  <span class="setting-desc">深色、浅色或跟随 Windows 系统外观</span>
                </div>
                <div class="segment">${themeOptions}</div>
              </div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">应用字号</span>
                  <span class="setting-desc">调整界面与对话文字大小</span>
                </div>
                <div style="display:flex;align-items:center;gap:10px">
                  <input type="range" class="slider" id="settings-font-range" min="85" max="140" step="5" value="${fontSize}">
                  <span id="settings-font-label" style="width:44px;text-align:right;font-size:0.8rem;color:var(--muted)">${fontSize}%</span>
                </div>
              </div>
            </div>
            <div class="settings-group">
              <div class="settings-group-title">通知</div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">桌面通知</span>
                  <span class="setting-desc">在窗口未聚焦时通知回复完成、Agent 提问和工具审批</span>
                </div>
                <button type="button" class="switch ${settings.notifications ? 'on' : ''}" data-action="toggle-setting" data-key="notifications" aria-label="桌面通知"></button>
              </div>
            </div>
            <div class="settings-group">
              <div class="settings-group-title">对话</div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">显示思考过程</span>
                  <span class="setting-desc">在对话中展示模型的推理内容折叠块</span>
                </div>
                <button type="button" class="switch ${settings.showReasoning ? 'on' : ''}" data-action="toggle-setting" data-key="showReasoning" aria-label="显示思考过程"></button>
              </div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">显示上下文消息</span>
                  <span class="setting-desc">展示内部工具上下文和延迟回答上下文</span>
                </div>
                <button type="button" class="switch ${settings.showContext ? 'on' : ''}" data-action="toggle-setting" data-key="showContext" aria-label="显示上下文消息"></button>
              </div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">默认发送模式</span>
                  <span class="setting-desc">排队：等当前回合结束后处理；插话：立即影响当前回合</span>
                </div>
                <select class="select-input" style="width:130px" data-setting="sendMode">
                  <option value="queue" ${settings.sendMode === 'queue' ? 'selected' : ''}>排队</option>
                  <option value="steer" ${settings.sendMode === 'steer' ? 'selected' : ''}>插话</option>
                </select>
              </div>
            </div>
            <div class="settings-group">
              <div class="settings-group-title">关于</div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">Whaleness for Windows</span>
                  <span class="setting-desc">DeepSeek Harness 第三方 Windows 客户端 · 协议 dsh-mobile-v1 · 最低网关 0.13.0</span>
                </div>
                <span class="info-chip">v1.0.0</span>
              </div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">运行环境</span>
                  <span class="setting-desc">${esc(state.bootstrap?.deviceName || '')} · Electron ${esc(state.bootstrap?.electronVersion || '')}</span>
                </div>
                <span class="info-chip">Electron · Node.js</span>
              </div>
              <div class="setting-row">
                <div class="setting-info">
                  <span class="setting-label">数据与隐私</span>
                  <span class="setting-desc">Provider API Key 由 Harness Host 管理，本客户端不保存；网关地址与设置保存在本机用户目录，设备 token 使用系统加密存储。</span>
                </div>
              </div>
            </div>
          </div>
          <div class="modal-foot">
            <button type="button" class="primary-btn" data-action="close-modal">完成</button>
          </div>
        </div>`;
    } else {
      root.innerHTML = '';
      return;
    }
    root.innerHTML = `<div class="modal-backdrop">${html}</div>`;
    const body = root.querySelector('.modal-body');
    if (body) body.scrollTop = previousScroll;
    if (modal.type === 'rename-session' || modal.type === 'rename-profile') {
      const input = $('rename-input');
      if (input) {
        input.focus();
        input.select();
      }
    }
  }

  function submitRenameProfile() {
    const modal = state.modal;
    if (!modal || modal.type !== 'rename-profile') return;
    const input = $('rename-input');
    const alias = input ? input.value.trim() : '';
    api
      .updateProfile(modal.profileId, { alias })
      .then(() => {
        state.modal = null;
        renderModal();
      })
      .catch((error) => {
        modal.error = errorMessage(error);
        renderModal();
      });
  }

  /* ------------------------------------------------------------------ */
  /* Attachments                                                         */
  /* ------------------------------------------------------------------ */

  function hydrateAttachments(root) {
    if (!root) return;
    root.querySelectorAll('.image-placeholder[data-attachment-id]').forEach((element) => {
      const sessionId = element.dataset.sessionId;
      const attachmentId = element.dataset.attachmentId;
      if (!sessionId || !attachmentId) return;
      const key = `${sessionId}:${attachmentId}`;
      if (state.attachmentCache.has(key)) return;
      if (state.attachmentInflight.has(key)) return;
      if (!isConnected()) return;
      state.attachmentInflight.add(key);
      try {
        api.sendGateway({ type: 'attachment', sessionId, attachmentId });
      } catch {
        state.attachmentInflight.delete(key);
      }
    });
  }

  /* ------------------------------------------------------------------ */
  /* Composer helpers                                                    */
  /* ------------------------------------------------------------------ */

  function composerKey() {
    return state.selectedSessionId || '__new__';
  }

  function loadComposerForSession(key) {
    const input = $('composer-input');
    if (!input) return;
    input.value = state.drafts.get(key) || '';
    autoSizeComposer();
    updateComposerButtons();
  }

  function autoSizeComposer() {
    const input = $('composer-input');
    if (!input) return;
    input.style.height = 'auto';
    const next = Math.min(220, Math.max(26, input.scrollHeight));
    input.style.height = `${next}px`;
  }

  /* ------------------------------------------------------------------ */
  /* Pairing                                                             */
  /* ------------------------------------------------------------------ */

  function setPairError(message) {
    state.pairError = message || '';
    const inline = $('pair-error');
    if (inline) {
      inline.textContent = message || '';
    }
    if (state.modal && state.modal.type === 'hosts') {
      state.modal.error = message || '';
      renderModal();
    }
  }

  async function submitPair(rawValue) {
    const raw = String(rawValue ?? state.pairDraft ?? '').trim();
    if (!raw) {
      setPairError('请粘贴配对内容');
      return;
    }
    setPairError('');
    try {
      await api.pairGateway(raw);
      state.pairDraft = '';
      state.pairError = '';
      if (state.modal && state.modal.type === 'hosts') {
        state.modal = null;
        renderModal();
      }
      const views = [$('onboarding-view'), $('welcome-view')];
      for (const view of views) {
        const textarea = view?.querySelector('#pair-input');
        if (textarea) textarea.value = '';
      }
      toast('正在配对并连接…', 'info');
    } catch (error) {
      const message = errorMessage(error);
      setPairError(message);
      toast(message, 'error');
    }
  }

  async function pastePairFromClipboard() {
    try {
      const text = await api.readClipboard();
      if (!text || !text.trim()) {
        toast('剪贴板为空', 'info');
        return;
      }
      state.pairDraft = text.trim();
      const inline = $('pair-input');
      if (inline) inline.value = state.pairDraft;
      const modalInput = $('modal-pair-input');
      if (modalInput) modalInput.value = state.pairDraft;
      setPairError('');
    } catch (error) {
      toast(errorMessage(error), 'error');
    }
  }

  async function connectProfile(profileId) {
    try {
      await api.connectProfile(profileId);
    } catch (error) {
      toast(errorMessage(error), 'error');
    }
  }

  /* ------------------------------------------------------------------ */
  /* Event wiring                                                        */
  /* ------------------------------------------------------------------ */

  function handleActionClick(event) {
    const target = event.target.closest('[data-action]');
    if (!target) return;
    const action = target.dataset.action;
    if (action === 'select-session') {
      selectSession(target.dataset.sessionId);
    } else if (action === 'new-session') {
      openNewSessionModal(target.dataset.workspaceId || '');
    } else if (action === 'confirm-new-session') {
      submitNewSession();
    } else if (action === 'open-hosts') {
      openModal({ type: 'hosts', error: '' });
    } else if (action === 'close-modal') {
      closeModal();
    } else if (action === 'open-settings') {
      openModal({ type: 'settings' });
    } else if (action === 'submit-pair') {
      const inputId = state.modal && state.modal.type === 'hosts' ? 'modal-pair-input' : 'pair-input';
      const input = $(inputId);
      const raw = input ? input.value : state.pairDraft;
      submitPair(raw);
    } else if (action === 'paste-pair') {
      pastePairFromClipboard();
    } else if (action === 'connect-current') {
      const profile = currentProfile();
      if (profile) connectProfile(profile.localId);
      else openModal({ type: 'hosts', error: '' });
    } else if (action === 'connect-profile') {
      const id = target.dataset.profileId;
      closeModal();
      if (id) connectProfile(id);
    } else if (action === 'disconnect-gateway') {
      state.restoreSessionId = null;
      api.disconnectGateway().catch((error) => toast(errorMessage(error), 'error'));
      if (state.modal) {
        state.modal = null;
        renderModal();
      }
    } else if (action === 'reconnect-gateway') {
      api.reconnectGateway().catch((error) => toast(errorMessage(error), 'error'));
    } else if (action === 'remove-profile') {
      const id = target.dataset.profileId;
      const profile = state.profiles.find((item) => item.localId === id);
      if (!profile) return;
      const name = profileDisplayName(profile, state.gateway.profileId === profile.localId);
      if (!window.confirm(`删除主机「${name}」？\n将同时删除本机保存的设备凭据。`)) return;
      api
        .removeProfile(id)
        .then(() => {
          toast('主机已删除', 'success');
        })
        .catch((error) => toast(errorMessage(error), 'error'));
    } else if (action === 'open-rename-profile') {
      const id = target.dataset.profileId;
      const profile = state.profiles.find((item) => item.localId === id);
      if (!profile) return;
      openModal({ type: 'rename-profile', profileId: id, value: profile.alias || '', error: '' });
    } else if (action === 'confirm-rename-profile') {
      submitRenameProfile();
    } else if (action === 'rename-session') {
      openRenameSession();
    } else if (action === 'confirm-rename-session') {
      submitRenameSession();
    } else if (action === 'archive-session') {
      archiveSelectedSession();
    } else if (action === 'toggle-info') {
      toggleInfoDrawer();
    } else if (action === 'refresh-info') {
      refreshInfo();
    } else if (action === 'save-default-model') {
      sendSaveDefaultModel();
    } else if (action === 'load-older') {
      loadOlderHistory();
    } else if (action === 'retry-history') {
      const conv = getSelectedConv();
      if (conv) {
        conv.error = null;
        subscribeSession(conv.sessionId);
        requestHistoryLatest(conv);
        renderMessages();
      }
    } else if (action === 'copy-item') {
      const conv = getSelectedConv();
      const itemId = target.dataset.itemId;
      const item = conv?.items.find((entry) => entry.id === itemId);
      if (item && item.text) {
        api.copyText(item.text).then(() => toast('已复制', 'success', 1600));
      }
    } else if (action === 'remove-image') {
      removePendingImage(Number(target.dataset.index));
    } else if (action === 'view-image') {
      openLightbox(target.dataset.src);
    } else if (action === 'close-lightbox') {
      closeLightbox();
    } else if (action === 'question-submit') {
      submitQuestion(target.dataset.rpcId);
    } else if (action === 'question-cancel') {
      cancelQuestion(target.dataset.rpcId);
    } else if (action === 'approval-allow') {
      submitApproval(target.dataset.rpcId, 'allowed-once');
    } else if (action === 'approval-reject') {
      submitApproval(target.dataset.rpcId, 'rejected');
    } else if (action === 'set-theme') {
      api.updateSettings({ theme: target.dataset.value }).catch((error) => toast(errorMessage(error), 'error'));
    } else if (action === 'toggle-setting') {
      const key = target.dataset.key;
      if (key) {
        api.updateSettings({ [key]: !state.settings[key] }).catch((error) => toast(errorMessage(error), 'error'));
      }
    }
  }

  function wireEvents() {
    document.addEventListener('click', (event) => {
      if (event.target.closest('[data-copy-code]')) {
        const code = event.target.closest('.md-code')?.querySelector('pre code');
        if (code) {
          api.copyText(code.textContent || '').then(() => toast('代码已复制', 'success', 1600));
        }
        return;
      }
      const external = event.target.closest('[data-external-link]');
      if (external) {
        event.preventDefault();
        const href = external.getAttribute('href');
        if (href) api.openExternal(href);
        return;
      }
      if (event.target.id === 'lightbox' || event.target.closest('[data-action="close-lightbox"]')) {
        closeLightbox();
        return;
      }
      if (event.target.classList && event.target.classList.contains('modal-backdrop')) {
        closeModal();
        return;
      }
      handleActionClick(event);
    });

    document.addEventListener('input', (event) => {
      const target = event.target;
      if (target.id === 'pair-input' || target.id === 'modal-pair-input') {
        state.pairDraft = target.value;
        if (state.pairError) setPairError('');
      } else if (target.id === 'session-search') {
        state.searchQuery = target.value;
        renderSidebar();
      } else if (target.id === 'composer-input') {
        state.drafts.set(composerKey(), target.value);
        autoSizeComposer();
        updateComposerButtons();
      } else if (target.id === 'settings-font-range') {
        const value = Number(target.value) || 100;
        const label = $('settings-font-label');
        if (label) label.textContent = `${value}%`;
        document.documentElement.style.setProperty('--font-scale', String(value / 100));
      }
    });

    document.addEventListener('change', (event) => {
      const target = event.target;
      if (target.id === 'settings-font-range') {
        api.updateSettings({ fontSize: Number(target.value) || 100 }).catch((error) => toast(errorMessage(error), 'error'));
      } else if (target.matches('[data-setting="sendMode"]')) {
        api.updateSettings({ sendMode: target.value }).catch((error) => toast(errorMessage(error), 'error'));
      } else if (target.matches('input[name="modal-workspace"]')) {
        if (state.modal && state.modal.type === 'new-session') {
          state.modal.workspaceId = target.value;
          renderModal();
        }
      } else if (target.matches('[data-profile-endpoint]')) {
        const profileId = target.dataset.profileEndpoint;
        api.updateProfile(profileId, { preferredEndpoint: target.value }).catch((error) => toast(errorMessage(error), 'error'));
      } else if (target.matches('[data-info-model]')) {
        const [provider, model] = String(target.value || '').split('::');
        if (provider && model) {
          state.info.selectedProvider = provider;
          state.info.selectedModel = model;
          const selection = currentSelectionFromModels();
          const efforts = selection?.model?.reasoning?.efforts;
          state.info.selectedEffort = selection?.model?.reasoning?.defaultEffort || (Array.isArray(efforts) && efforts[0] ? efforts[0].id : null);
          sendModelSelection();
          renderInfoDrawer();
        }
      } else if (target.matches('[data-info-effort]')) {
        state.info.selectedEffort = target.value || null;
        sendModelSelection();
        renderInfoDrawer();
      } else if (target.matches('[data-info-permission]')) {
        const sessionId = state.selectedSessionId;
        if (sessionId && safeSend({ type: 'permission', sessionId, name: target.value })) {
          if (state.info.permissions) state.info.permissions.currentValue = target.value;
          renderInfoDrawer();
        }
      }
    });

    document.addEventListener('keydown', (event) => {
      if (event.key === 'Escape') {
        if (!$('lightbox').hidden) {
          closeLightbox();
        } else if (state.modal) {
          closeModal();
        } else if (state.infoOpen) {
          toggleInfoDrawer();
        }
        return;
      }
      const target = event.target;
      if (target && target.id === 'composer-input') {
        if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
          event.preventDefault();
          sendMessage();
        }
        return;
      }
      if (target && target.id === 'rename-input' && event.key === 'Enter' && !event.isComposing) {
        event.preventDefault();
        if (state.modal?.type === 'rename-session') submitRenameSession();
        else if (state.modal?.type === 'rename-profile') submitRenameProfile();
        return;
      }
      if (target && (target.id === 'modal-pair-input' || target.id === 'pair-input') && event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
        event.preventDefault();
        submitPair(target.value);
      }
    });

    $('composer-input').addEventListener('keydown', (event) => {
      // 位于挂起的输入法组合期间不发送
      if (event.isComposing || event.keyCode === 229) {
        if (event.key === 'Enter') event.stopPropagation();
      }
    });

    $('send-btn').addEventListener('click', sendMessage);
    $('stop-btn').addEventListener('click', stopGeneration);
    $('attach-btn').addEventListener('click', attachImages);
    $('mode-btn').addEventListener('click', () => {
      const next = state.settings.sendMode === 'steer' ? 'queue' : 'steer';
      api.updateSettings({ sendMode: next }).catch((error) => toast(errorMessage(error), 'error'));
    });
    $('model-pill').addEventListener('click', () => {
      if (!state.infoOpen) toggleInfoDrawer();
    });

    const messages = $('messages-inner');
    messages.addEventListener(
      'toggle',
      (event) => {
        const details = event.target.closest('details[data-details-id]');
        if (!details) return;
        const conv = getSelectedConv();
        if (!conv) return;
        const id = details.dataset.detailsId;
        if (details.open) conv.openDetails.add(id);
        else conv.openDetails.delete(id);
      },
      true
    );
    $('messages-scroll').addEventListener('scroll', () => {
      const scroll = $('messages-scroll');
      state.scrollPinned = scroll.scrollHeight - scroll.scrollTop - scroll.clientHeight < 90;
    });
  }

  /* ------------------------------------------------------------------ */
  /* Bootstrap                                                           */
  /* ------------------------------------------------------------------ */

  function bindGatewayListeners() {
    api.onGatewayState((next) => handleGatewayState(next));
    api.onGatewayFrame((frame) => handleFrame(frame));
    api.onGatewayLatency((latency) => {
      if (state.gateway.status === 'connected') {
        state.gateway.latencyMs = latency;
        renderTitlebar();
        renderSidebar();
        if (!$('welcome-view').hidden) renderWelcome();
      }
    });
    api.onProfiles((payload) => handleProfiles(payload));
    api.onSettings((settings) => handleSettings(settings));
    api.onNotice((notice) => {
      if (!notice) return;
      if (notice.kind === 'auth-failed') {
        toast(notice.message || '鉴权失败，请重新配对', 'error', 6000);
      } else if (notice.kind === 'protocol-error') {
        toast(notice.message || '协议错误', 'error');
      }
    });
    api.onMenu((action) => {
      let fontSize = Number(state.settings.fontSize) || 100;
      if (action === 'font-increase') fontSize = Math.min(140, fontSize + 5);
      else if (action === 'font-decrease') fontSize = Math.max(85, fontSize - 5);
      else if (action === 'font-reset') fontSize = 100;
      api.updateSettings({ fontSize }).catch(() => {});
    });
  }

  async function init() {
    bindGatewayListeners();
    wireEvents();
    try {
      const boot = await api.bootstrap();
      state.bootstrap = boot;
      state.profiles = boot.profiles || [];
      state.selectedProfileId = boot.selectedProfileId ?? null;
      state.settings = { ...state.settings, ...(boot.settings || {}) };
    } catch (error) {
      toast(`初始化失败：${errorMessage(error)}`, 'error', 8000);
    }
    applyAppearance();
    const media = window.matchMedia('(prefers-color-scheme: light)');
    if (media.addEventListener) {
      media.addEventListener('change', () => {
        if (state.settings.theme === 'system') applyAppearance();
      });
    }
    try {
      const gateway = await api.gatewayState();
      if (gateway) state.gateway = { ...state.gateway, ...gateway };
    } catch {
      // ignore
    }
    renderAll();
    // 自动连接上次选中的已配对主机
    const target = state.profiles.find((profile) => profile.localId === state.selectedProfileId && profile.hasToken);
    if (target && state.gateway.status === 'disconnected') {
      connectProfile(target.localId);
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
