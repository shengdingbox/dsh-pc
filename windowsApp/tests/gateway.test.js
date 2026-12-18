'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const crypto = require('node:crypto');
const { WebSocketServer } = require('ws');
const { GatewayClient } = require('../electron/gateway-client');

const GATEWAY_ID = '3f8d9f8e-5d2b-4bd8-9c3e-6a5c1d2e3f4a';
const PAIR_CODE = 'pair-code-abc';
const TOKEN = 'device-token-xyz';

function waitFor(emitter, event, predicate = () => true, timeout = 4000) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      emitter.off(event, onEvent);
      reject(new Error(`timeout waiting for ${event}`));
    }, timeout);
    const onEvent = (payload) => {
      if (!predicate(payload)) return;
      clearTimeout(timer);
      emitter.off(event, onEvent);
      resolve(payload);
    };
    emitter.on(event, onEvent);
  });
}

function startMockGateway({ splitChannels = true } = {}) {
  const received = { control: [], conversation: [] };
  const connections = [];
  const server = http.createServer();
  const wss = new WebSocketServer({
    server,
    handleProtocols: (protocols) => {
      if (protocols.has('dsh-mobile-v1')) return 'dsh-mobile-v1';
      return false;
    },
  });
  wss.on('connection', (socket, request) => {
    const channel = request.headers['x-dsh-channel'] || 'control';
    const protocols = String(request.headers['sec-websocket-protocol'] || '').split(',').map((item) => item.trim());
    const pairingCode = protocols.find((item) => item.startsWith('dsh-pair.'))?.slice('dsh-pair.'.length) || null;
    const auth = request.headers.authorization || null;
    connections.push({ channel, pairingCode, auth, deviceId: request.headers['x-dsh-device-id'], deviceName: request.headers['x-dsh-device-name'] });

    if (channel === 'control' && pairingCode) {
      socket.send(JSON.stringify({ kind: 'paired', gatewayId: GATEWAY_ID, token: TOKEN, device: { id: 'device-1', name: 'PC' } }));
      socket.send(JSON.stringify({ kind: 'hello', gatewayId: GATEWAY_ID, gatewayName: 'Mock Host', protocol: 1, capabilities: splitChannels ? ['split-channels', 'file-upload-v1'] : [], port: 18800, clients: 2, dshVersion: '1.9.0' }));
    } else if (channel === 'control') {
      if (auth !== `Bearer ${TOKEN}`) {
        socket.close(4003, 'auth');
        return;
      }
      socket.send(JSON.stringify({ kind: 'hello', gatewayId: GATEWAY_ID, gatewayName: 'Mock Host', protocol: 1, capabilities: splitChannels ? ['split-channels'] : [], port: 18800, clients: 2, dshVersion: '1.9.0' }));
    } else if (channel === 'conversation') {
      if (auth !== `Bearer ${TOKEN}`) {
        socket.close(4003, 'auth');
        return;
      }
      socket.send(JSON.stringify({ kind: 'hello', gatewayId: GATEWAY_ID, gatewayName: 'Mock Host', protocol: 1, capabilities: splitChannels ? ['split-channels'] : [], port: 18800, clients: 2 }));
    }

    socket.on('message', (data) => {
      const text = data.toString('utf8');
      let frame;
      try {
        frame = JSON.parse(text);
      } catch {
        return;
      }
      if (channel === 'control') received.control.push(frame);
      else received.conversation.push(frame);
      if (frame.type === 'ping') {
        socket.send(JSON.stringify({ kind: 'pong', at: Date.now() }));
      } else if (frame.type === 'subscribe') {
        socket.send(JSON.stringify({ kind: 'subscribed', sessionId: frame.sessionId }));
      } else if (frame.type === 'message') {
        socket.send(JSON.stringify({ kind: 'sent', sessionId: frame.sessionId }));
        socket.send(JSON.stringify({
          kind: 'event', sessionId: frame.sessionId, seq: 1, time: Date.now() / 1000,
          event: { type: 'user/message', text: frame.text, source: 'user' },
        }));
      } else if (frame.type === 'history') {
        socket.send(JSON.stringify({
          kind: 'history', sessionId: frame.sessionId, events: [], hasMore: false,
          nextBeforeSeq: null, bytes: 0, historyFormatVersion: 1,
        }));
      }
    });
  });
  return new Promise((resolve) => {
    server.listen(0, '127.0.0.1', () => {
      const { port } = server.address();
      resolve({
        endpoint: `ws://127.0.0.1:${port}/ws`,
        received,
        connections,
        close: () => new Promise((done) => wss.close(() => server.close(done))),
      });
    });
  });
}

function makeProfile(endpoint, overrides = {}) {
  return {
    localId: 'profile-1',
    gatewayId: GATEWAY_ID,
    gatewayName: 'Mock Host',
    endpoints: [endpoint],
    preferredEndpoint: endpoint,
    recentSuccessfulEndpoints: [],
    ...overrides,
  };
}

test('gateway: 配对 → 收到 token → hello → split-channels 会话通道 → 发送 message', async () => {
  const mock = await startMockGateway();
  const client = new GatewayClient();
  client.configure({ deviceId: crypto.randomUUID(), deviceName: 'Test PC' });
  const tokens = [];
  const frames = [];
  client.on('paired-token', (entry) => tokens.push(entry));
  client.on('frame', (frame) => frames.push(frame));

  const profile = makeProfile(mock.endpoint, { gatewayId: null });
  const connectedPromise = waitFor(client, 'connected');
  client.start({ profile, token: null, pairingCode: PAIR_CODE });
  const connected = await connectedPromise;
  assert.equal(connected.gatewayId, GATEWAY_ID);
  assert.equal(client.getState().status, 'connected');
  assert.equal(client.getState().split, true);
  await new Promise((resolve) => setTimeout(resolve, 60));
  assert.equal(client.getState().conversationReady, true);
  assert.equal(tokens.length, 1);
  assert.equal(tokens[0].token, TOKEN);

  const controlConn = mock.connections.find((item) => item.channel === 'control');
  const conversationConn = mock.connections.find((item) => item.channel === 'conversation');
  assert.ok(controlConn);
  assert.ok(conversationConn);
  assert.equal(controlConn.pairingCode, PAIR_CODE);
  assert.equal(conversationConn.auth, `Bearer ${TOKEN}`);
  assert.ok(controlConn.deviceId);
  assert.ok(controlConn.deviceName);

  // 控制类请求走 control，会话类请求走 conversation
  client.send({ type: 'workspaces' });
  client.send({ type: 'subscribe', sessionId: 's1' });
  client.send({ type: 'message', sessionId: 's1', requestId: 'r1', text: 'hi', images: [], mode: 'queue', clientTimeZone: 'UTC' });
  await new Promise((resolve) => setTimeout(resolve, 120));
  assert.ok(mock.received.control.some((frame) => frame.type === 'workspaces'));
  assert.ok(mock.received.conversation.some((frame) => frame.type === 'subscribe'));
  assert.ok(mock.received.conversation.some((frame) => frame.type === 'message'));
  assert.ok(frames.some((frame) => frame.kind === 'subscribed'));
  assert.ok(frames.some((frame) => frame.kind === 'sent'));

  // 已配对后可以用长期 token 重连
  client.stop(true);
  const secondConnect = waitFor(client, 'connected');
  client.start({ profile: makeProfile(mock.endpoint), token: TOKEN, pairingCode: null });
  await secondConnect;
  assert.equal(mock.connections.filter((item) => item.channel === 'control').at(-1).auth, `Bearer ${TOKEN}`);
  client.stop(true);
  await mock.close();
});

test('gateway: 非 split 网关在单连接发送会话请求', async () => {
  const mock = await startMockGateway({ splitChannels: false });
  const client = new GatewayClient();
  client.configure({ deviceId: crypto.randomUUID(), deviceName: 'Test PC' });
  const connectedPromise = waitFor(client, 'connected');
  client.start({ profile: makeProfile(mock.endpoint), token: TOKEN, pairingCode: null });
  await connectedPromise;
  assert.equal(client.getState().split, false);
  assert.equal(client.getState().conversationReady, true);
  client.send({ type: 'history', sessionId: 's1' });
  await new Promise((resolve) => setTimeout(resolve, 100));
  assert.ok(mock.received.control.some((frame) => frame.type === 'history'));
  assert.ok(!mock.received.conversation.some((frame) => frame.type === 'history'));
  client.stop(true);
  await mock.close();
});

test('gateway: 401/4003 鉴权失败不会无限重试，并发出 auth-failed', async () => {
  const mock = await startMockGateway();
  const client = new GatewayClient();
  client.configure({ deviceId: crypto.randomUUID(), deviceName: 'Test PC' });
  const authFailed = waitFor(client, 'auth-failed');
  const failed = waitFor(client, 'state', (state) => state.status === 'failed');
  client.start({ profile: makeProfile(mock.endpoint), token: 'wrong-token', pairingCode: null });
  const [authEvent, failedState] = await Promise.all([authFailed, failed]);
  assert.ok(authEvent.endpoint);
  assert.equal(failedState.willReconnect, false);
  assert.equal(client.getState().status, 'failed');
  assert.match(client.getState().lastError.message, /4003|鉴权/);
  await new Promise((resolve) => setTimeout(resolve, 400));
  assert.equal(client.getState().status, 'failed');
  client.stop(true);
  await mock.close();
});

test('gateway: 无法连接时进入可重试 failed 状态', async () => {
  const mock = await startMockGateway();
  const endpoint = mock.endpoint;
  await mock.close();
  const client = new GatewayClient();
  client.configure({ deviceId: crypto.randomUUID(), deviceName: 'Test PC' });
  const failed = waitFor(client, 'state', (state) => state.status === 'failed', 5000);
  client.start({ profile: makeProfile(endpoint), token: TOKEN, pairingCode: null });
  const state = await failed;
  assert.equal(state.willReconnect, true);
  assert.ok(state.lastError && state.lastError.message);
  client.stop(true);
});

test('gateway: 缺少 token 时直接失败，不发起连接', async () => {
  const client = new GatewayClient();
  client.configure({ deviceId: crypto.randomUUID(), deviceName: 'Test PC' });
  const failed = waitFor(client, 'state', (state) => state.status === 'failed');
  client.start({ profile: makeProfile('ws://127.0.0.1:1/ws'), token: null, pairingCode: null });
  const state = await failed;
  assert.equal(state.lastError.code, 'token-missing');
  assert.equal(state.willReconnect, false);
});
