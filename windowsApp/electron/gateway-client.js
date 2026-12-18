'use strict';

const EventEmitter = require('node:events');
const WebSocket = require('ws');
const { validateEndpoint, validateGatewayId, connectionMethod } = require('./pairing');

const MOBILE_PROTOCOL = 'dsh-mobile-v1';
const PAIR_PROTOCOL_PREFIX = 'dsh-pair.';
const CONVERSATION_REQUESTS = new Set(['message', 'history', 'subscribe', 'unsubscribe']);
const MAX_CONVERSATION_QUEUE = 64;
const HANDSHAKE_TIMEOUT_MS = 15000;
const HEARTBEAT_INTERVAL_MS = 25000;
const STALE_CONNECTION_MS = 80000;
const MAX_INCOMING_BYTES = 64 * 1024 * 1024;
const MAX_CONVERSATION_QUEUE_BYTES = 16 * 1024 * 1024;

function stableErrorCode(code, message) {
  switch (code) {
    case 'ECONNREFUSED':
      return 'connection-refused';
    case 'ENOTFOUND':
    case 'EAI_AGAIN':
      return 'dns-failed';
    case 'ETIMEDOUT':
    case 'ESOCKETTIMEDOUT':
      return 'connection-timeout';
    case 'ECONNRESET':
    case 'EPIPE':
      return 'connection-reset';
    case 'EHOSTUNREACH':
    case 'ENETUNREACH':
      return 'network-unreachable';
    case 'CERT_HAS_EXPIRED':
    case 'DEPTH_ZERO_SELF_SIGNED_CERT':
    case 'SELF_SIGNED_CERT_IN_CHAIN':
    case 'UNABLE_TO_VERIFY_LEAF_SIGNATURE':
      return 'tls-certificate';
    default:
      return message ? 'websocket-failure' : 'unknown';
  }
}

class GatewayClient extends EventEmitter {
  constructor() {
    super();
    this.storeDeps = null;
    this.deviceId = null;
    this.deviceName = 'Windows';
    this.profileId = null;
    this.expectedGatewayId = null;
    this.candidates = [];
    this.endpointIndex = 0;
    this.endpoint = null;
    this.token = null;
    this.pairingCode = null;
    this.manualPairing = false;
    this.wantsConnection = false;
    this.generation = 0;
    this.controlSocket = null;
    this.conversationSocket = null;
    this.controlReady = false;
    this.conversationReady = false;
    this.split = false;
    this.pendingConversation = [];
    this.pendingConversationBytes = 0;
    this.reconnectAttempt = 0;
    this.reconnectTimer = null;
    this.handshakeTimer = null;
    this.conversationHandshakeTimer = null;
    this.heartbeatTimer = null;
    this.lastFrameAt = 0;
    this.lastPingAt = 0;
    this.latencyMs = null;
    this.state = this.blankState('disconnected');
  }

  blankState(status) {
    return {
      status,
      profileId: this.profileId,
      endpoint: this.endpoint,
      gatewayId: this.expectedGatewayId,
      gatewayName: null,
      protocolVersion: null,
      capabilities: [],
      dshVersion: null,
      historyFormatVersion: null,
      serverPort: null,
      clientCount: null,
      authenticated: true,
      split: false,
      conversationReady: false,
      reconnectAttempt: 0,
      willReconnect: false,
      lastError: null,
      latencyMs: null,
      connectedAt: null,
    };
  }

  setState(patch, event = 'state') {
    this.state = { ...this.state, ...patch, profileId: this.profileId };
    this.emit(event, this.getState());
  }

  getState() {
    return {
      ...this.state,
      split: this.split,
      conversationReady: this.split ? this.conversationReady : this.controlReady,
      reconnectAttempt: this.reconnectAttempt,
      latencyMs: this.latencyMs,
    };
  }

  configure({ deviceId, deviceName }) {
    this.deviceId = deviceId;
    this.deviceName = deviceName || 'Windows';
  }

  candidateEndpoints(profile) {
    const source = [
      profile.preferredEndpoint,
      ...(profile.recentSuccessfulEndpoints || []),
      ...(profile.endpoints || []),
    ].filter(Boolean);
    const unique = [];
    for (const endpoint of source) {
      if (unique.includes(endpoint)) continue;
      try {
        validateEndpoint(endpoint);
        unique.push(endpoint);
      } catch {
        // 无效地址不参与连接。
      }
    }
    return unique;
  }

  start({ profile, token, pairingCode = null }) {
    this.stop(false);
    this.profileId = profile.localId;
    this.expectedGatewayId = profile.gatewayId ? profile.gatewayId.toLowerCase() : null;
    this.candidates = this.candidateEndpoints(profile);
    if (this.candidates.length === 0) {
      this.setState({ ...this.blankState('failed'), lastError: { code: 'no-endpoint', message: '没有可用的网关地址，请重新配对' } });
      return;
    }
    this.endpointIndex = 0;
    if (profile.preferredEndpoint && this.candidates.includes(profile.preferredEndpoint)) {
      this.endpointIndex = this.candidates.indexOf(profile.preferredEndpoint);
    }
    this.token = token || null;
    this.pairingCode = pairingCode || null;
    this.manualPairing = Boolean(pairingCode);
    this.wantsConnection = true;
    this.reconnectAttempt = 0;
    this.connectAttempt();
  }

  connectStored({ profile, token }) {
    this.start({ profile, token, pairingCode: null });
  }

  stop(emitDisconnected = true) {
    this.wantsConnection = false;
    this.manualPairing = false;
    this.generation += 1;
    this.clearTimers();
    this.closeSockets();
    this.controlReady = false;
    this.conversationReady = false;
    this.split = false;
    this.clearConversationQueue();
    this.pairingCode = null;
    this.endpointIndex = 0;
    this.reconnectAttempt = 0;
    this.latencyMs = null;
    if (emitDisconnected) {
      this.endpoint = null;
      this.token = null;
      this.profileId = null;
      this.expectedGatewayId = null;
      this.candidates = [];
      this.state = this.blankState('disconnected');
      this.emit('state', this.getState());
    }
  }

  clearTimers() {
    if (this.reconnectTimer) clearTimeout(this.reconnectTimer);
    if (this.handshakeTimer) clearTimeout(this.handshakeTimer);
    if (this.conversationHandshakeTimer) clearTimeout(this.conversationHandshakeTimer);
    if (this.heartbeatTimer) clearInterval(this.heartbeatTimer);
    this.reconnectTimer = null;
    this.handshakeTimer = null;
    this.conversationHandshakeTimer = null;
    this.heartbeatTimer = null;
  }

  clearConversationQueue() {
    this.pendingConversation = [];
    this.pendingConversationBytes = 0;
  }

  closeSockets() {
    const sockets = [this.controlSocket, this.conversationSocket];
    this.controlSocket = null;
    this.conversationSocket = null;
    for (const socket of sockets) {
      if (!socket) continue;
      try {
        socket.removeAllListeners();
        socket.on('error', () => {});
        if (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING) {
          socket.close(1000);
        }
        setTimeout(() => {
          try {
            if (socket.readyState !== WebSocket.CLOSED) socket.terminate();
          } catch {
            // ignore
          }
        }, 1000).unref?.();
      } catch {
        // ignore
      }
    }
  }

  socketHeaders(channel, { useToken = true } = {}) {
    const headers = {
      'X-DSH-Device-ID': this.deviceId,
      'X-DSH-Device-Name': Buffer.from(this.deviceName, 'utf8').toString('base64'),
      'X-DSH-Channel': channel,
    };
    if (useToken && this.token) headers.Authorization = `Bearer ${this.token}`;
    return headers;
  }

  connectAttempt() {
    this.reconnectTimer = null;
    if (!this.wantsConnection) return;
    if (this.candidates.length === 0) return;
    this.clearTimers();
    this.closeSockets();
    this.generation += 1;
    const generation = this.generation;
    this.controlReady = false;
    this.conversationReady = false;
    this.split = false;
    this.clearConversationQueue();
    if (this.endpointIndex >= this.candidates.length) this.endpointIndex = 0;
    const endpoint = this.candidates[this.endpointIndex];
    this.endpoint = endpoint;

    if (!this.pairingCode && !this.token) {
      this.wantsConnection = false;
      this.setState({
        ...this.blankState('failed'),
        endpoint,
        lastError: { code: 'token-missing', message: '该主机缺少设备凭据，请重新扫码或粘贴配对内容' },
      });
      return;
    }

    this.setState({
      ...this.blankState('connecting'),
      endpoint,
      gatewayId: this.expectedGatewayId,
      reconnectAttempt: this.reconnectAttempt,
      willReconnect: false,
      lastError: this.state.lastError,
    });

    const protocols = this.pairingCode
      ? [MOBILE_PROTOCOL, `${PAIR_PROTOCOL_PREFIX}${this.pairingCode}`]
      : [MOBILE_PROTOCOL];
    const headers = this.socketHeaders('control', { useToken: !this.pairingCode });
    const ws = new WebSocket(endpoint, protocols, {
      headers,
      handshakeTimeout: HANDSHAKE_TIMEOUT_MS,
      maxPayload: MAX_INCOMING_BYTES,
      perMessageDeflate: false,
      followRedirects: false,
    });
    this.controlSocket = ws;

    let finished = false;
    const failOnce = (detail) => {
      if (finished) return;
      finished = true;
      this.handleFailure(generation, detail);
    };

    ws.on('open', () => {
      if (generation !== this.generation || ws !== this.controlSocket) return;
      this.setState({ status: 'authenticating' });
      this.handshakeTimer = setTimeout(() => {
        failOnce({
          code: 'handshake-timeout',
          message: '网关握手超时，未收到 hello 响应',
          recoverable: true,
          phase: 'handshake',
        });
      }, HANDSHAKE_TIMEOUT_MS);
    });

    ws.on('unexpected-response', (request, response) => {
      const status = response.statusCode;
      let body = '';
      response.on('data', (chunk) => {
        if (body.length < 160) body += chunk.toString('utf8');
      });
      response.on('end', () => {
        const snippet = body.replace(/\s+/g, ' ').trim().slice(0, 120);
        failOnce({
          httpStatus: status,
          code: status === 401 ? 'authentication-required' : 'http-handshake-rejected',
          message: this.httpStatusMessage(status, snippet),
          recoverable: status !== 401,
          phase: 'connect',
        });
        try {
          request?.destroy();
        } catch {
          // ignore
        }
      });
      response.on('error', () => {
        failOnce({
          httpStatus: status,
          code: status === 401 ? 'authentication-required' : 'http-handshake-rejected',
          message: this.httpStatusMessage(status, ''),
          recoverable: status !== 401,
          phase: 'connect',
        });
      });
      response.resume();
    });

    ws.on('message', (data, isBinary) => {
      if (generation !== this.generation || ws !== this.controlSocket) return;
      this.onSocketMessage(generation, 'control', isBinary ? data.toString('utf8') : data.toString('utf8'));
    });

    ws.on('error', (error) => {
      if (generation !== this.generation || ws !== this.controlSocket) return;
      failOnce({
        code: stableErrorCode(error.code, error.message),
        rawCode: error.code,
        message: this.describeError(error),
        recoverable: true,
        phase: this.controlReady ? 'connected' : 'connect',
      });
    });

    ws.on('close', (code, reason) => {
      if (generation !== this.generation || ws !== this.controlSocket) return;
      failOnce({
        closeCode: code,
        code: code === 4003 ? 'authentication-required' : code === 4004 ? 'gateway-closed' : 'websocket-closed',
        message: this.closeMessage(code, reason?.toString('utf8')),
        recoverable: code !== 4003,
        phase: this.controlReady ? 'connected' : 'connect',
      });
    });
  }

  httpStatusMessage(status, snippet) {
    if (status === 401) return '鉴权失败（HTTP 401）：设备 token 无效、已被吊销，或配对码已过期/使用过，请重新配对';
    if (status === 503) return '移动网关暂未开启（HTTP 503），开启网关后会自动重连';
    if (status === 403) return `网关拒绝了连接（HTTP 403）${snippet ? `：${snippet}` : ''}`;
    if (status === 404) return '网关地址不存在（HTTP 404），请确认地址或重新配对';
    return `WebSocket 握手被拒绝（HTTP ${status}）${snippet ? `：${snippet}` : ''}`;
  }

  describeError(error) {
    if (error.code === 'ECONNREFUSED') return '连接被拒绝：网关未启动或地址/端口不可达';
    if (error.code === 'ENOTFOUND' || error.code === 'EAI_AGAIN') return '无法解析网关主机名，请检查网络或地址';
    if (error.code === 'ETIMEDOUT' || error.code === 'ESOCKETTIMEDOUT') return '连接网关超时，请检查网络';
    if (error.code === 'ECONNRESET' || error.code === 'EPIPE') return '连接被网关重置';
    if (error.code === 'EHOSTUNREACH' || error.code === 'ENETUNREACH') return '无法到达网关，请检查网络连接';
    if (String(error.code || '').startsWith('CERT_') || String(error.code || '').includes('SELF_SIGNED')) {
      return 'TLS 证书校验失败，请检查网关证书';
    }
    return error.message || 'WebSocket 连接失败';
  }

  closeMessage(code, reason) {
    if (code === 4003) return '服务端要求重新鉴权（WebSocket 4003），请重新配对';
    if (code === 4004) return '移动网关已关闭（WebSocket 4004），重新开启后会自动重连';
    const suffix = reason ? `：${reason}` : '';
    return `WebSocket 连接已断开（${code}）${suffix}`;
  }

  onSocketMessage(generation, channel, text) {
    if (generation !== this.generation) return;
    this.lastFrameAt = Date.now();
    let frame;
    try {
      frame = JSON.parse(text);
    } catch {
      this.emit('protocol-error', { message: '收到无法解析的网关帧' });
      return;
    }
    if (!frame || typeof frame !== 'object') return;
    if (!frame.kind && typeof frame.sessionId === 'string' && typeof frame.seq === 'number' && frame.event) {
      frame.kind = 'event';
    }
    const kind = frame.kind;

    if (channel === 'control') {
      if (kind === 'paired') {
        this.handlePaired(generation, frame);
        return;
      }
      if (kind === 'hello') {
        this.handleControlHello(generation, frame);
        return;
      }
      if (kind === 'pong') {
        if (this.lastPingAt) this.latencyMs = Math.max(0, Date.now() - this.lastPingAt);
        this.emit('latency', this.latencyMs);
        return;
      }
      if (!this.controlReady) {
        return;
      }
      this.emit('frame', frame);
      return;
    }

    if (channel === 'conversation') {
      if (kind === 'hello') {
        this.handleConversationHello(generation, frame);
        return;
      }
      if (!this.conversationReady) return;
      if (kind === 'pong') return;
      this.emit('frame', frame);
    }
  }

  validateIdentity(frame) {
    try {
      validateGatewayId(frame.gatewayId);
    } catch (error) {
      return { ok: false, code: 'gateway-identity-invalid', message: '网关身份标识格式无效，已拒绝连接' };
    }
    if (frame.gatewayId) {
      const received = frame.gatewayId.toLowerCase();
      if (this.expectedGatewayId && received !== this.expectedGatewayId) {
        return { ok: false, code: 'gateway-identity-mismatch', message: '网关身份不一致，可能连到了另一台主机，请重新配对' };
      }
      this.expectedGatewayId = received;
    }
    return { ok: true };
  }

  handlePaired(generation, frame) {
    if (generation !== this.generation) return;
    const identity = this.validateIdentity(frame);
    if (!identity.ok) {
      this.handleFailure(generation, { code: identity.code, message: identity.message, recoverable: false, fatal: true });
      return;
    }
    const token = frame.token;
    if (typeof token !== 'string' || !token.trim()) {
      this.handleFailure(generation, {
        code: 'pair-token-missing',
        message: '配对响应缺少长期设备 token，请重新生成二维码',
        recoverable: false,
        fatal: true,
      });
      return;
    }
    this.token = token;
    this.pairingCode = null;
    this.manualPairing = false;
    this.emit('paired-token', {
      profileId: this.profileId,
      token,
      gatewayId: this.expectedGatewayId,
      device: frame.device || null,
    });
  }

  handleControlHello(generation, frame) {
    if (generation !== this.generation) return;
    if (this.manualPairing && this.pairingCode) {
      this.handleFailure(generation, {
        code: 'pair-token-missing',
        message: '配对未返回长期凭据，请重新生成二维码',
        recoverable: false,
        fatal: true,
      });
      return;
    }
    const identity = this.validateIdentity(frame);
    if (!identity.ok) {
      this.handleFailure(generation, { code: identity.code, message: identity.message, recoverable: false, fatal: true });
      return;
    }
    if (this.handshakeTimer) {
      clearTimeout(this.handshakeTimer);
      this.handshakeTimer = null;
    }
    this.controlReady = true;
    this.reconnectAttempt = 0;
    this.pairingCode = null;
    this.manualPairing = false;
    const capabilities = Array.isArray(frame.capabilities) ? frame.capabilities : [];
    this.split = capabilities.includes('split-channels');
    this.conversationReady = false;
    const connectedAt = Date.now();
    this.setState({
      status: 'connected',
      endpoint: this.endpoint,
      gatewayId: this.expectedGatewayId,
      gatewayName: typeof frame.gatewayName === 'string' ? frame.gatewayName : null,
      protocolVersion: typeof frame.protocol === 'number' ? frame.protocol : 1,
      capabilities,
      dshVersion: typeof frame.dshVersion === 'string' ? frame.dshVersion : null,
      historyFormatVersion: typeof frame.historyFormatVersion === 'number' ? frame.historyFormatVersion : null,
      serverPort: typeof frame.port === 'number' ? frame.port : null,
      clientCount: typeof frame.clients === 'number' ? frame.clients : null,
      authenticated: frame.authenticated !== false,
      reconnectAttempt: 0,
      willReconnect: false,
      lastError: null,
      connectedAt,
    });
    this.emit('connected', {
      profileId: this.profileId,
      endpoint: this.endpoint,
      gatewayId: this.expectedGatewayId,
      gatewayName: frame.gatewayName || null,
    });
    this.startHeartbeat();
    if (this.split) {
      this.openConversationSocket();
    }
  }

  openConversationSocket() {
    if (!this.wantsConnection || !this.token) return;
    const generation = this.generation;
    const endpoint = this.endpoint;
    this.conversationReady = false;
    const protocols = [MOBILE_PROTOCOL];
    const headers = this.socketHeaders('conversation', { useToken: true });
    const ws = new WebSocket(endpoint, protocols, {
      headers,
      handshakeTimeout: HANDSHAKE_TIMEOUT_MS,
      maxPayload: MAX_INCOMING_BYTES,
      perMessageDeflate: false,
      followRedirects: false,
    });
    this.conversationSocket = ws;

    const failOnce = (detail) => {
      if (generation !== this.generation || ws !== this.conversationSocket) return;
      this.handleFailure(generation, { ...detail, phase: 'connected' });
    };

    ws.on('open', () => {
      if (generation !== this.generation || ws !== this.conversationSocket) return;
      this.conversationHandshakeTimer = setTimeout(() => {
        failOnce({
          code: 'conversation-handshake-timeout',
          message: '会话通道握手超时',
          recoverable: true,
        });
      }, HANDSHAKE_TIMEOUT_MS);
    });

    ws.on('message', (data) => {
      if (generation !== this.generation || ws !== this.conversationSocket) return;
      this.onSocketMessage(generation, 'conversation', data.toString('utf8'));
    });

    ws.on('error', (error) => {
      if (generation !== this.generation || ws !== this.conversationSocket) return;
      failOnce({
        code: stableErrorCode(error.code, error.message),
        rawCode: error.code,
        message: `会话通道连接失败：${this.describeError(error)}`,
        recoverable: true,
      });
    });

    ws.on('close', (code, reason) => {
      if (generation !== this.generation || ws !== this.conversationSocket) return;
      failOnce({
        closeCode: code,
        code: code === 4003 ? 'authentication-required' : code === 4004 ? 'gateway-closed' : 'websocket-closed',
        message: `会话通道已断开（${code}）${reason?.toString('utf8') ? `：${reason.toString('utf8')}` : ''}`,
        recoverable: code !== 4003,
      });
    });
  }

  handleConversationHello(generation, frame) {
    if (generation !== this.generation) return;
    if (!this.split) return;
    const identity = this.validateIdentity(frame);
    if (!identity.ok) {
      this.handleFailure(generation, { code: identity.code, message: identity.message, recoverable: false, fatal: true });
      return;
    }
    const capabilities = Array.isArray(frame.capabilities) ? frame.capabilities : [];
    if (!capabilities.includes('split-channels')) {
      this.handleFailure(generation, {
        code: 'conversation-handshake-failed',
        message: '会话通道未协商 split-channels',
        recoverable: false,
        fatal: true,
      });
      return;
    }
    if (this.conversationHandshakeTimer) {
      clearTimeout(this.conversationHandshakeTimer);
      this.conversationHandshakeTimer = null;
    }
    this.conversationReady = true;
    this.setState({ conversationReady: true });
    this.flushConversationQueue();
  }

  flushConversationQueue() {
    if (!this.conversationReady || !this.conversationSocket) return;
    while (this.pendingConversation.length > 0) {
      const payload = this.pendingConversation.shift();
      this.pendingConversationBytes -= payload.length;
      try {
        this.conversationSocket.send(payload);
      } catch (error) {
        this.emit('protocol-error', { message: `发送会话请求失败：${error.message}` });
        break;
      }
    }
  }

  startHeartbeat() {
    if (this.heartbeatTimer) clearInterval(this.heartbeatTimer);
    this.lastFrameAt = Date.now();
    this.heartbeatTimer = setInterval(() => {
      if (!this.wantsConnection || !this.controlReady) return;
      const socket = this.controlSocket;
      if (!socket || socket.readyState !== WebSocket.OPEN) return;
      if (Date.now() - this.lastFrameAt > STALE_CONNECTION_MS) {
        try {
          socket.terminate();
        } catch {
          // close handler will schedule recovery
        }
        return;
      }
      this.lastPingAt = Date.now();
      try {
        socket.send(JSON.stringify({ type: 'ping' }));
      } catch {
        // close handler will schedule recovery
      }
    }, HEARTBEAT_INTERVAL_MS);
  }

  send(frame) {
    const payload = typeof frame === 'string' ? frame : JSON.stringify(frame);
    if (!this.controlReady) throw new Error('网关尚未连接');
    let type = null;
    try {
      type = JSON.parse(payload).type;
    } catch {
      // ignore
    }
    if (this.split && CONVERSATION_REQUESTS.has(type)) {
      if (this.conversationReady && this.conversationSocket?.readyState === WebSocket.OPEN) {
        this.conversationSocket.send(payload);
        return true;
      }
      if (
        this.pendingConversation.length >= MAX_CONVERSATION_QUEUE ||
        this.pendingConversationBytes + payload.length > MAX_CONVERSATION_QUEUE_BYTES
      ) {
        throw new Error('会话通道尚未就绪，发送队列已满');
      }
      this.pendingConversation.push(payload);
      this.pendingConversationBytes += payload.length;
      return true;
    }
    const socket = this.controlSocket;
    if (!socket || socket.readyState !== WebSocket.OPEN) throw new Error('网关连接已关闭');
    socket.send(payload);
    return true;
  }

  handleFailure(generation, detail) {
    if (generation !== this.generation) return;
    // 使本代所有迟到事件失效。
    this.generation += 1;
    if (this.handshakeTimer) clearTimeout(this.handshakeTimer);
    if (this.conversationHandshakeTimer) clearTimeout(this.conversationHandshakeTimer);
    if (this.heartbeatTimer) clearInterval(this.heartbeatTimer);
    if (this.reconnectTimer) clearTimeout(this.reconnectTimer);
    this.handshakeTimer = null;
    this.conversationHandshakeTimer = null;
    this.heartbeatTimer = null;
    this.reconnectTimer = null;
    this.controlReady = false;
    this.conversationReady = false;
    this.split = false;
    this.clearConversationQueue();
    this.closeSockets();
    this.latencyMs = null;

    const authFailure =
      detail.httpStatus === 401 || detail.closeCode === 4003 || detail.code === 'authentication-required';
    const fatal = detail.fatal === true || detail.code === 'pair-token-missing' || detail.code === 'gateway-identity-mismatch' || detail.code === 'gateway-identity-invalid';
    const recoverable = detail.recoverable !== false && !authFailure && !fatal;
    const manualPairing = this.manualPairing;

    const error = {
      code: detail.code || 'gateway-error',
      message: detail.message || '连接失败',
      httpStatus: detail.httpStatus ?? null,
      closeCode: detail.closeCode ?? null,
      recoverable,
    };
    this.emit('failure', {
      profileId: this.profileId,
      endpoint: this.endpoint,
      error,
      authFailure,
    });

    if (authFailure && !manualPairing) {
      this.emit('auth-failed', { profileId: this.profileId, endpoint: this.endpoint, error });
    }

    const shouldReconnect = this.wantsConnection && recoverable && !manualPairing;
    if (!shouldReconnect) {
      this.wantsConnection = false;
      this.setState({
        status: 'failed',
        endpoint: this.endpoint,
        gatewayId: this.expectedGatewayId,
        lastError: error,
        willReconnect: false,
        reconnectAttempt: this.reconnectAttempt,
        protocolVersion: null,
        capabilities: [],
        serverPort: null,
        clientCount: null,
        connectedAt: null,
      });
      return;
    }

    // 连接或握手阶段失败且还有候选地址时，立即切换到下一个地址。
    let immediate = false;
    if (detail.phase !== 'connected' && this.candidates.length > 1) {
      this.endpointIndex = (this.endpointIndex + 1) % this.candidates.length;
      immediate = true;
    }
    this.scheduleReconnect(immediate);
    this.setState({
      status: 'failed',
      endpoint: this.endpoint,
      gatewayId: this.expectedGatewayId,
      lastError: error,
      willReconnect: true,
      reconnectAttempt: this.reconnectAttempt,
      protocolVersion: null,
      capabilities: [],
      serverPort: null,
      clientCount: null,
      connectedAt: null,
    });
  }

  scheduleReconnect(immediate) {
    if (!this.wantsConnection) return;
    if (this.reconnectTimer) clearTimeout(this.reconnectTimer);
    const attempt = this.reconnectAttempt;
    this.reconnectAttempt += 1;
    const base = immediate ? 250 : Math.min(15000, 800 * 2 ** Math.min(attempt, 5));
    const delay = immediate ? base : base + Math.floor(Math.random() * 300);
    this.reconnectTimer = setTimeout(() => {
      this.reconnectTimer = null;
      if (!this.wantsConnection) return;
      this.connectAttempt();
    }, delay);
  }

  reconnectNow() {
    if (!this.wantsConnection) return;
    if (this.reconnectTimer) clearTimeout(this.reconnectTimer);
    this.reconnectTimer = null;
    this.reconnectAttempt = 0;
    this.endpointIndex = 0;
    if (this.endpoint && this.candidates.includes(this.endpoint)) {
      this.endpointIndex = this.candidates.indexOf(this.endpoint);
    }
    this.connectAttempt();
  }

  connectionMethod() {
    return this.endpoint ? connectionMethod(this.endpoint) : null;
  }
}

module.exports = { GatewayClient, CONVERSATION_REQUESTS, stableErrorCode };
