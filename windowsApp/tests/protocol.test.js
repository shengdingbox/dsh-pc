'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { parsePairingPayload, validateEndpoint, connectionMethod, mergePairingEndpoints } = require('../electron/pairing');

require('../renderer/protocol.js');
require('../renderer/markdown.js');
const { ConversationState, normalizeRawEvent, normalizeLiveEvent } = globalThis.DshProtocol;
const Markdown = globalThis.DshMarkdown;

function encodePayload(value) {
  return Buffer.from(JSON.stringify(value), 'utf8').toString('base64url');
}

function validPayload(overrides = {}) {
  return {
    version: 2,
    publicUrl: 'ws://192.168.1.20:18800/ws',
    pairingCode: 'one-time-code-123',
    expiresAt: Date.now() + 60000,
    gatewayId: '3f8d9f8e-5d2b-4bd8-9c3e-6a5c1d2e3f4a',
    gatewayName: 'Studio PC',
    endpoints: ['ws://192.168.1.20:18800/ws', 'wss://gw.example.com/ws'],
    ...overrides,
  };
}

test('pairing: 解析合法的 version 2 配对内容', () => {
  const payload = parsePairingPayload(encodePayload(validPayload()), Date.now());
  assert.equal(payload.version, 2);
  assert.equal(payload.gatewayName, 'Studio PC');
  assert.deepEqual(payload.endpoints, ['ws://192.168.1.20:18800/ws', 'wss://gw.example.com/ws']);
  assert.equal(payload.pairingCode, 'one-time-code-123');
});

test('pairing: 严格 Base64URL、JSON、版本与过期校验', () => {
  assert.throws(() => parsePairingPayload('not base64!', Date.now()), /Base64URL/);
  assert.throws(() => parsePairingPayload('====', Date.now()), /Base64URL/);
  assert.throws(() => parsePairingPayload(Buffer.from('{bad json').toString('base64url'), Date.now()), /配对 JSON/);
  const encoded = encodePayload(validPayload({ version: 1 }));
  assert.throws(() => parsePairingPayload(encoded, Date.now()), /version 2/);
  const expired = encodePayload(validPayload({ expiresAt: Date.now() - 1 }));
  assert.throws(() => parsePairingPayload(expired, Date.now()), /过期/);
  const badCode = encodePayload(validPayload({ pairingCode: 'has,comma' }));
  assert.throws(() => parsePairingPayload(badCode, Date.now()), /pairingCode/);
});

test('endpoint: 本地可 ws，公网必须 wss，拒绝监听地址', () => {
  assert.doesNotThrow(() => validateEndpoint('ws://127.0.0.1:18800/ws'));
  assert.doesNotThrow(() => validateEndpoint('ws://192.168.1.2:18800/ws'));
  assert.doesNotThrow(() => validateEndpoint('ws://100.100.1.2:18800/ws'));
  assert.doesNotThrow(() => validateEndpoint('wss://gw.example.com/ws'));
  assert.throws(() => validateEndpoint('ws://gw.example.com/ws'), /wss/);
  assert.throws(() => validateEndpoint('ws://0.0.0.0:18800/ws'), /监听地址/);
  assert.throws(() => validateEndpoint('ws://127.0.0.1:18800/ws?a=1'), /查询参数/);
  assert.throws(() => validateEndpoint('http://127.0.0.1:18800/ws'), /ws:\/\//);
  assert.equal(connectionMethod('ws://192.168.1.2:18800/ws'), 'LAN');
  assert.equal(connectionMethod('wss://gw.example.com/ws'), 'PUBLIC');
  assert.equal(connectionMethod('ws://100.100.1.2:18800/ws'), 'TAILSCALE');
});

test('pairing: 重新配对按连接方式合并地址', () => {
  const merged = mergePairingEndpoints(
    ['ws://192.168.1.21:18800/ws'],
    ['ws://192.168.1.20:18800/ws', 'wss://gw.example.com/ws', 'wss://old.example.com/ws']
  );
  assert.ok(merged.includes('ws://192.168.1.21:18800/ws'));
  assert.ok(merged.includes('wss://gw.example.com/ws'));
  assert.ok(!merged.includes('ws://192.168.1.20:18800/ws'));
});

test('conversation: 流式文本、最终消息与工具调用归并', () => {
  const conv = new ConversationState('s1');
  conv.ingestLive(normalizeRawEvent('s1', {
    type: 'user/message', seq: 1, time: 1000,
    data: { turn: 1, content: [{ type: 'text', text: 'hello' }] },
  }));
  conv.ingestLive(normalizeLiveEvent({
    sessionId: 's1', seq: 2, time: 1001,
    event: { type: 'assistant/chunk', turn: 1, step: 1, chunkType: 'text-delta', text: 'Hi ' },
  }));
  conv.ingestLive(normalizeLiveEvent({
    sessionId: 's1', seq: 3, time: 1002,
    event: { type: 'assistant/chunk', turn: 1, step: 1, chunkType: 'text-delta', text: 'there' },
  }));
  conv.ingestLive(normalizeLiveEvent({
    sessionId: 's1', seq: 4, time: 1003,
    event: { type: 'assistant/chunk', turn: 1, step: 1, chunkType: 'tool-call-delta', tool: { id: 'call_1', name: 'read_file', argumentsDelta: '{"path":"a' } },
  }));
  conv.ingestLive(normalizeLiveEvent({
    sessionId: 's1', seq: 5, time: 1004,
    event: { type: 'assistant/chunk', turn: 1, step: 1, chunkType: 'tool-call-delta', tool: { id: 'call_1', argumentsDelta: 'b.txt"}' } },
  }));
  conv.ingestLive(normalizeLiveEvent({
    sessionId: 's1', seq: 6, time: 1005,
    event: {
      type: 'assistant/message', turn: 1, step: 1,
      text: 'Hi there', reasoning: 'Because', toolCalls: [{ id: 'call_1', name: 'read_file', arguments: { path: 'ab.txt' } }],
    },
  }));
  conv.ingestLive(normalizeLiveEvent({
    sessionId: 's1', seq: 7, time: 1006,
    event: { type: 'tool/result', turn: 1, step: 1, callId: 'call_1', output: 'file contents', isError: false },
  }));
  conv.ingestLive(normalizeLiveEvent({
    sessionId: 's1', seq: 8, time: 1007,
    event: { type: 'turn/end', turn: 1, reason: 'completed' },
  }));

  assert.equal(conv.running, false);
  const kinds = conv.items.map((item) => item.kind);
  assert.deepEqual(kinds, ['user', 'reasoning', 'assistant', 'tool']);
  const assistant = conv.items.find((item) => item.kind === 'assistant');
  assert.equal(assistant.text, 'Hi there');
  assert.equal(assistant.streaming, false);
  assert.equal(assistant.title, 'DeepSeek');
  const tool = conv.items.find((item) => item.kind === 'tool');
  assert.equal(tool.title, 'read_file');
  assert.equal(tool.status, 'done');
  assert.equal(tool.result, 'file contents');
  assert.match(tool.text, /ab\.txt/);
});

test('conversation: turn/end 失败与历史合并去重', () => {
  const conv = new ConversationState('s2');
  conv.ingestLive(normalizeRawEvent('s2', {
    type: 'user/message', seq: 10, time: null,
    data: { turn: 1, content: [{ type: 'text', text: 'boom' }] },
  }));
  conv.mergeHistory([
    normalizeRawEvent('s2', { type: 'user/message', seq: 10, time: 2000, data: { turn: 1, content: [{ type: 'text', text: 'boom' }] } }),
    normalizeRawEvent('s2', { type: 'turn/end', seq: 11, time: 2001, data: { turn: 1, reason: 'error', reasonDetails: { kind: 'error', failure: { message: 'upstream failed' } } } }),
  ]);
  assert.equal(conv.items.filter((item) => item.kind === 'user').length, 1);
  const status = conv.items.find((item) => item.kind === 'status');
  assert.ok(status);
  assert.equal(status.title, '生成失败');
  assert.equal(status.isError, true);
  assert.match(status.text, /upstream failed/);
});

test('markdown: 代码块、表格、列表、链接与转义', () => {
  const html = Markdown.render('# 标题\n\n**加粗** 和 [链接](https://example.com/a?b=1)\n\n- 项一\n- 项二\n\n| A | B |\n| --- | ---: |\n| 1 | 2 |\n\n```js\nconsole.log("<x>")\n```\n\n<script>alert(1)</script>');
  assert.match(html, /<h1 class="md-heading">标题<\/h1>/);
  assert.match(html, /<strong>加粗<\/strong>/);
  assert.match(html, /href="https:\/\/example\.com\/a\?b=1"/);
  assert.match(html, /<ul class="md-list"><li>项一<\/li><li>项二<\/li><\/ul>/);
  assert.match(html, /class="md-table"/);
  assert.match(html, /align-right/);
  assert.match(html, /md-copy-btn/);
  assert.match(html, /&lt;script&gt;alert\(1\)&lt;\/script&gt;/);
  assert.ok(!html.includes('<script>'));
});
