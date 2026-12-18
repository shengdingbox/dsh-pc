'use strict';

// 端到端验证用的本地 Mock Mobile Gateway：实现 dsh-mobile-v1 的配对握手、hello、
// split-channels 控制/会话双通道、工作区/会话/历史/消息流、提问与工具审批。

const http = require('node:http');
const zlib = require('node:zlib');
const { WebSocketServer } = require('ws');

const GATEWAY_ID = '3f8d9f8e-5d2b-4bd8-9c3e-6a5c1d2e3f4a';
const TOKEN = 'e2e-token';

function crc32(buffer) {
  let crc = 0xffffffff;
  for (const byte of buffer) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit += 1) {
      crc = (crc >>> 1) ^ (0xedb88320 & -(crc & 1));
    }
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function pngChunk(type, data) {
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length, 0);
  const typeBuffer = Buffer.from(type, 'ascii');
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(Buffer.concat([typeBuffer, data])), 0);
  return Buffer.concat([length, typeBuffer, data, crc]);
}

function makeGradientPng(width, height) {
  const raw = Buffer.alloc((width * 3 + 1) * height);
  for (let y = 0; y < height; y += 1) {
    const rowStart = y * (width * 3 + 1);
    raw[rowStart] = 0;
    for (let x = 0; x < width; x += 1) {
      const offset = rowStart + 1 + x * 3;
      raw[offset] = Math.round(40 + (x / width) * 80);
      raw[offset + 1] = Math.round(110 + (y / height) * 90);
      raw[offset + 2] = 235;
    }
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;
  ihdr[9] = 2;
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    pngChunk('IHDR', ihdr),
    pngChunk('IDAT', zlib.deflateSync(raw)),
    pngChunk('IEND', Buffer.alloc(0)),
  ]);
}

function startE2eGateway(port = 0) {
  const samplePng = makeGradientPng(320, 180);
  const sessions = [
    {
      sessionId: 'session-9f3a2b1c',
      updatedAt: Date.now() / 1000 - 180,
      running: false,
      blank: false,
      parentSessionId: null,
      origin: null,
      cwd: 'D:\\dev\\whaleness',
      agentPreset: 'default',
      projections: { values: { title: 'Windows 客户端协议与连接层检查' } },
    },
    {
      sessionId: 'session-7d8e9f0a',
      updatedAt: Date.now() / 1000 - 3600,
      running: false,
      blank: false,
      parentSessionId: null,
      origin: 'subagent',
      cwd: 'D:\\dev\\whaleness',
      agentPreset: 'default',
      projections: { values: { title: '字体与间距校准子任务' } },
    },
    {
      sessionId: 'session-11223344',
      updatedAt: Date.now() / 1000 - 86400 * 2,
      running: false,
      blank: false,
      parentSessionId: null,
      origin: null,
      cwd: 'D:\\dev\\infra',
      agentPreset: 'default',
      projections: { values: { title: '部署脚本健康检查' } },
    },
  ];
  const workspaces = [
    {
      workspaceId: 'workspace-whaleness',
      path: 'D:\\dev\\whaleness',
      title: 'Whaleness 客户端',
      sessionIds: ['session-9f3a2b1c', 'session-7d8e9f0a'],
      createdAt: '2026-12-01T08:00:00.000Z',
      updatedAt: '2026-12-18T09:55:00.000Z',
    },
    {
      workspaceId: 'workspace-infra',
      path: 'D:\\dev\\infra',
      title: 'Infra 运维',
      sessionIds: ['session-11223344'],
      createdAt: '2026-11-20T08:00:00.000Z',
      updatedAt: '2026-12-16T09:55:00.000Z',
    },
  ];

  const historyEvents = {
    'session-9f3a2b1c': [
      {
        type: 'user/message', seq: 1, time: Date.now() / 1000 - 700,
        data: { turn: 1, content: [{ type: 'text', text: '帮我检查一下项目里 Windows 客户端相关的改动，顺便给出测试建议。' }] },
      },
      { type: 'turn/start', seq: 2, time: Date.now() / 1000 - 699, data: { turn: 1 } },
      {
        type: 'tool/call', seq: 3, time: Date.now() / 1000 - 690,
        data: { turn: 1, step: 1, callId: 'call_hist_1', name: 'read_file', arguments: { path: 'windowsApp/electron/gateway-client.js' } },
      },
      {
        type: 'tool/result', seq: 4, time: Date.now() / 1000 - 680,
        data: {
          turn: 1, step: 1, callId: 'call_hist_1', output: '已读取 472 行：双通道握手、重连退避与鉴权失败处理均已实现。\n\n[exit code: 0]',
          message: { content: [{ type: 'tool-result', content: [{ type: 'text', text: '已读取 472 行：双通道握手、重连退避与鉴权失败处理均已实现。' }] }] },
        },
      },
      {
        type: 'assistant/message', seq: 5, time: Date.now() / 1000 - 670,
        data: {
          turn: 1, step: 2,
          message: {
            content: [
              { type: 'reasoning', text: '先梳理主进程职责，再确认配对、握手和双通道的边界。' },
              {
                type: 'text',
                text: '已检查完 Windows 客户端的核心连接层，结论如下：\n\n1. **双通道握手**：控制通道收到 `hello` 且能力包含 `split-channels` 后，再打开会话通道并缓冲 `message/history/subscribe`。\n2. **重连退避**：连接失败时按指数退避重试，鉴权失败（401/4003）不会无限重试。\n3. **配对校验**：严格 Base64URL、version 2、过期时间与地址白名单。\n\n| 模块 | 状态 | 说明 |\n| --- | --- | --- |\n| gateway-client | 已通过 | 双通道与鉴权失败测试通过 |\n| protocol | 已通过 | 流式消息与工具调用归并 |\n| renderer | 已通过 | 桌面端界面渲染验证 |\n\n```js\nclient.start({ profile, token, pairingCode: null });\n```\n',
              },
            ],
          },
          finish: { kind: 'completed' },
        },
      },
      { type: 'turn/end', seq: 6, time: Date.now() / 1000 - 660, data: { turn: 1, reason: 'completed' } },
    ],
    'session-7d8e9f0a': [
      {
        type: 'user/message', seq: 1, time: Date.now() / 1000 - 3600,
        data: { turn: 1, content: [{ type: 'text', text: '对齐设置页和会话页的字号与间距。' }] },
      },
      { type: 'turn/start', seq: 2, time: Date.now() / 1000 - 3599, data: { turn: 1 } },
      {
        type: 'assistant/message', seq: 3, time: Date.now() / 1000 - 3590,
        data: {
          turn: 1, step: 1,
          message: { content: [{ type: 'text', text: '已完成字号与间距校准，并补充了深浅色主题的对比检查。' }] },
          finish: { kind: 'completed' },
        },
      },
      { type: 'turn/end', seq: 4, time: Date.now() / 1000 - 3589, data: { turn: 1, reason: 'completed' } },
    ],
    'session-11223344': [
      {
        type: 'user/message', seq: 1, time: Date.now() / 1000 - 86400 * 2,
        data: { turn: 1, content: [{ type: 'text', text: '检查部署脚本是否有硬编码路径。' }] },
      },
      { type: 'turn/start', seq: 2, time: Date.now() / 1000 - 86400 * 2 + 1, data: { turn: 1 } },
      {
        type: 'assistant/message', seq: 3, time: Date.now() / 1000 - 86400 * 2 + 20,
        data: {
          turn: 1, step: 1,
          message: { content: [{ type: 'text', text: '没有发现硬编码路径，脚本全部使用环境变量与相对路径。' }] },
          finish: { kind: 'completed' },
        },
      },
      { type: 'turn/end', seq: 4, time: Date.now() / 1000 - 86400 * 2 + 21, data: { turn: 1, reason: 'completed' } },
    ],
  };

  const sockets = { control: new Set(), conversation: new Set() };
  let activeControlSocket = null;
  const server = http.createServer();
  const wss = new WebSocketServer({
    server,
    handleProtocols: (protocols) => (protocols.has('dsh-mobile-v1') ? 'dsh-mobile-v1' : false),
  });

  function sendControl(frame) {
    for (const socket of sockets.control) if (socket.readyState === 1) socket.send(JSON.stringify(frame));
  }

  function scheduleConversation(socket, steps) {
    let delay = 0;
    for (const [offset, action] of steps) {
      delay = offset;
      setTimeout(() => {
        if (socket.readyState !== 1) return;
        action();
      }, delay);
    }
  }

  function sendQuestionFlow(socket, sessionId) {
    const rpcId = 'rpc_q_1';
    socket.send(JSON.stringify({
      kind: 'question-requested',
      rpcId,
      sessionId,
      replay: false,
      questions: [
        {
          id: 'q1',
          header: '下一步',
          question: '是否需要我把 Windows 客户端打包成安装程序？',
          detail: '可以选择一个或多个选项，也可以填写自定义回答。',
          options: [
            { label: '生成 NSIS 安装包', description: '输出 .exe 安装程序，支持自定义安装目录' },
            { label: '生成便携版', description: '输出 zip 免安装版本' },
          ],
          multiSelect: true,
        },
        {
          id: 'q2',
          header: '补充说明',
          question: '还有其他想调整的地方吗？',
          options: [{ label: '暂无' }, { label: '稍后再说' }],
          multiSelect: false,
        },
      ],
    }));

    const onMessage = (data) => {
      let frame;
      try {
        frame = JSON.parse(data.toString('utf8'));
      } catch {
        return;
      }
      if (frame.type === 'question-answer' && frame.rpcId === rpcId) {
        socket.off('message', onMessage);
        socket.send(JSON.stringify({ kind: 'question-response', rpcId, action: 'answer', accepted: true }));
        setTimeout(() => {
          if (socket.readyState !== 1) return;
          socket.send(JSON.stringify({ kind: 'question-resolved', rpcId, sessionId, outcome: 'answered' }));
          setTimeout(() => sendApprovalFlow(socket, sessionId), 350);
        }, 160);
      } else if (frame.type === 'question-cancel' && frame.rpcId === rpcId) {
        socket.off('message', onMessage);
        socket.send(JSON.stringify({ kind: 'question-response', rpcId, action: 'cancel', accepted: true }));
        socket.send(JSON.stringify({ kind: 'question-resolved', rpcId, sessionId, outcome: 'cancelled' }));
      }
    };
    socket.on('message', onMessage);
  }

  function sendApprovalFlow(socket, sessionId) {
    const rpcId = 'rpc_a_1';
    socket.send(JSON.stringify({
      kind: 'approval-requested',
      rpcId,
      sessionId,
      approvalId: 'appr_1',
      toolName: 'run_command',
      callId: 'call_live_1',
      reason: 'run npm test requires approval',
      displayReason: {
        'zh-CN': '执行命令 npm test 会运行项目测试脚本，需要你的确认。',
        en: 'Running npm test requires confirmation.',
      },
      replay: false,
    }));
    const onMessage = (data) => {
      let frame;
      try {
        frame = JSON.parse(data.toString('utf8'));
      } catch {
        return;
      }
      if (frame.type === 'approval-response' && frame.rpcId === rpcId) {
        socket.off('message', onMessage);
        socket.send(JSON.stringify({ kind: 'approval-response', rpcId, outcome: frame.outcome, accepted: true }));
        setTimeout(() => {
          if (socket.readyState !== 1) return;
          socket.send(JSON.stringify({ kind: 'approval-resolved', rpcId, sessionId, outcome: frame.outcome }));
        }, 140);
      }
    };
    socket.on('message', onMessage);
  }

  function handleConversationRequest(socket, frame) {
    if (frame.type === 'subscribe') {
      socket.send(JSON.stringify({ kind: 'subscribed', sessionId: frame.sessionId || null }));
      return;
    }
    if (frame.type === 'unsubscribe') {
      socket.send(JSON.stringify({ kind: 'subscribed', sessionId: null }));
      return;
    }
    if (frame.type === 'history') {
      const events = historyEvents[frame.sessionId] || [];
      socket.send(JSON.stringify({
        kind: 'history',
        sessionId: frame.sessionId,
        events,
        hasMore: false,
        nextBeforeSeq: null,
        bytes: 2048,
        historyFormatVersion: 1,
        projections: { values: { title: (sessions.find((item) => item.sessionId === frame.sessionId)?.projections?.values?.title) || null } },
      }));
      return;
    }
    if (frame.type === 'attachment') {
      const attachment = {
        attachmentId: frame.attachmentId,
        mediaType: 'image/png',
        bytes: samplePng.length,
        width: 320,
        height: 180,
        name: 'preview.png',
      };
      socket.send(JSON.stringify({
        kind: 'attachment',
        sessionId: frame.sessionId,
        requestType: 'attachment',
        attachment,
        data: samplePng.toString('base64'),
      }));
      return;
    }
    if (frame.type === 'message') {
      const sessionId = frame.sessionId;
      socket.send(JSON.stringify({ kind: 'sent', sessionId, requestId: frame.requestId || null, agentPreset: 'default' }));
      const now = () => Date.now() / 1000;
      const isImage = false;
      void isImage;
      const text = frame.text || '';
      scheduleConversation(socket, [
        [80, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 200, time: now(),
          event: {
            type: 'user/message', text, source: 'user', turn: 4,
            images: [{ attachmentId: 'att_e2e_1', mediaType: 'image/png', bytes: samplePng.length, width: 320, height: 180, name: 'preview.png' }],
          },
        }))],
        [180, () => socket.send(JSON.stringify({ kind: 'event', sessionId, seq: 201, time: now(), event: { type: 'turn/start', turn: 4 } }))],
        [340, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 202, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 1, chunkType: 'reasoning-delta', text: '让我先确认测试脚本，然后运行验证。' },
        }))],
        [520, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 203, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 1, chunkType: 'text-delta', text: '好的，我来' },
        }))],
        [700, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 204, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 1, chunkType: 'text-delta', text: '帮你运行测试。\n\n' },
        }))],
        [900, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 205, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 1, chunkType: 'tool-call-delta', tool: { id: 'call_live_1', name: 'run_command', argumentsDelta: '{"command":"npm test"' } },
        }))],
        [1080, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 206, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 1, chunkType: 'tool-call-delta', tool: { id: 'call_live_1', argumentsDelta: '}' } },
        }))],
        [1200, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 207, time: now(),
          event: { type: 'tool/call', turn: 4, step: 1, callId: 'call_live_1', name: 'run_command', arguments: { command: 'npm test' } },
        }))],
        [1400, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 208, time: now(),
          event: { type: 'tool/result', turn: 4, step: 1, callId: 'call_live_1', output: '✔ 12 tests passed\n\n[exit code: 0]', isError: false },
        }))],
        [1600, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 209, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 2, chunkType: 'reasoning-delta', text: '整理测试结果并回复。' },
        }))],
        [1760, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 210, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 2, chunkType: 'text-delta', text: '测试已经全部通过 ✅\n\n' },
        }))],
        [1900, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 211, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 2, chunkType: 'text-delta', text: '| 测试项 | 结果 |\n| --- | --- |\n| 协议 | 通过 |\n| 连接层 | 通过 |\n\n' },
        }))],
        [2050, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 212, time: now(),
          event: { type: 'assistant/chunk', turn: 4, step: 2, chunkType: 'text-delta', text: '如果需要我继续完善 UI 或打包脚本，直接告诉我。' },
        }))],
        [2200, () => socket.send(JSON.stringify({
          kind: 'event', sessionId, seq: 213, time: now(),
          event: {
            type: 'assistant/message', turn: 4, step: 2,
            reasoning: '让我先确认测试脚本，然后运行验证。整理测试结果并回复。',
            text: '好的，我来帮你运行测试。\n\n测试已经全部通过 ✅\n\n| 测试项 | 结果 |\n| --- | --- |\n| 协议 | 通过 |\n| 连接层 | 通过 |\n\n如果需要我继续完善 UI 或打包脚本，直接告诉我。',
            finish: { kind: 'completed' },
          },
        }))],
        [2300, () => socket.send(JSON.stringify({ kind: 'event', sessionId, seq: 214, time: now(), event: { type: 'turn/end', turn: 4, reason: 'completed' } }))],
        [2600, () => {
          if (activeControlSocket && activeControlSocket.readyState === 1) {
            sessions[0].updatedAt = now();
            sendQuestionFlow(activeControlSocket, sessionId);
          }
        }],
      ]);
      setTimeout(() => {
        sessions[0].projections.values.title = sessions[0].projections.values.title || 'Windows 客户端协议与连接层检查';
      }, 100);
    }
  }

  wss.on('connection', (socket, request) => {
    const channel = request.headers['x-dsh-channel'] === 'conversation' ? 'conversation' : 'control';
    const auth = request.headers.authorization || '';
    const protocolHeader = String(request.headers['sec-websocket-protocol'] || '');
    if (protocolHeader.includes('dsh-pair.')) {
      socket.send(JSON.stringify({ kind: 'paired', gatewayId: GATEWAY_ID, token: TOKEN, device: { id: 'device-e2e', name: 'E2E Windows' } }));
      socket.send(JSON.stringify({ kind: 'hello', gatewayId: GATEWAY_ID, gatewayName: 'Studio Workstation', protocol: 1, capabilities: ['split-channels'], port: 18800, clients: 2, dshVersion: '1.9.0' }));
    } else if (auth !== `Bearer ${TOKEN}`) {
      socket.close(4003, 'authentication required');
      return;
    } else if (channel === 'control') {
      sockets.control.add(socket);
      activeControlSocket = socket;
      socket.send(JSON.stringify({
        kind: 'hello', gatewayId: GATEWAY_ID, gatewayName: 'Studio Workstation', protocol: 1,
        capabilities: ['split-channels', 'file-upload-v1'], port: 18800, clients: 2, dshVersion: '1.9.0',
      }));
    } else {
      sockets.conversation.add(socket);
      socket.send(JSON.stringify({
        kind: 'hello', gatewayId: GATEWAY_ID, gatewayName: 'Studio Workstation', protocol: 1,
        capabilities: ['split-channels'], port: 18800, clients: 2, dshVersion: '1.9.0',
      }));
    }

    socket.on('close', () => {
      sockets.control.delete(socket);
      sockets.conversation.delete(socket);
    });

    socket.on('message', (data) => {
      let frame;
      try {
        frame = JSON.parse(data.toString('utf8'));
      } catch {
        return;
      }
      if (channel === 'conversation') {
        handleConversationRequest(socket, frame);
        return;
      }
      switch (frame.type) {
        case 'ping':
          socket.send(JSON.stringify({ kind: 'pong', at: Date.now() }));
          break;
        case 'workspaces':
          socket.send(JSON.stringify({ kind: 'workspaces', items: workspaces, archivedSessionIds: [] }));
          break;
        case 'sessions':
          socket.send(JSON.stringify({ kind: 'sessions', items: sessions }));
          break;
        case 'host':
          socket.send(JSON.stringify({
            kind: 'host', version: '1.0.0', dshVersion: '1.9.0', cwd: 'D:\\dev\\whaleness',
            provider: 'deepseek', model: 'DeepSeek-V4', attachedSessions: 1, canOpenPath: true,
          }));
          break;
        case 'models':
          socket.send(JSON.stringify({
            kind: 'models', sessionId: frame.sessionId || null,
            current: { provider: 'deepseek', model: 'DeepSeek-V4', reasoningEffort: 'high' },
            routable: true,
            groups: [
              {
                id: 'deepseek', name: 'DeepSeek',
                models: [
                  { id: 'DeepSeek-V4', name: 'DeepSeek-V4', reasoning: { efforts: [{ id: 'low', name: 'Low' }, { id: 'high', name: 'High' }], defaultEffort: 'high' } },
                  { id: 'DeepSeek-R1', name: 'DeepSeek-R1' },
                ],
              },
              { id: 'other', name: '其他', models: [{ id: 'local-model', name: 'Local Model' }] },
            ],
          }));
          break;
        case 'select-model':
          socket.send(JSON.stringify({
            kind: 'select-model', sessionId: frame.sessionId,
            selected: { provider: frame.provider, model: frame.model, reasoningEffort: frame.reasoningEffort || null },
          }));
          break;
        case 'permission-options':
          socket.send(JSON.stringify({
            kind: 'permission-options', sessionId: frame.sessionId,
            sessionPermissions: {
              options: [
                { value: 'read-only', name: '只读', description: '只允许读取工作区文件' },
                { value: 'workspace-write', name: '工作区可写', description: '允许在工作区内创建和修改文件' },
                { value: 'danger-full-access', name: '完全访问', description: '允许执行任意命令与访问网络' },
              ],
              currentValue: 'workspace-write', preset: 'default', sandbox: 'workspace-write', approval: 'on-request',
            },
          }));
          break;
        case 'permission':
          socket.send(JSON.stringify({ kind: 'permission', sessionId: frame.sessionId, set: frame.name, accepted: true }));
          break;
        case 'context-usage':
          socket.send(JSON.stringify({
            kind: 'context-usage', sessionId: frame.sessionId, asOfSeq: 214,
            tokenUsage: { totals: { inputTokens: 18432, outputTokens: 2304, cacheReadTokens: 11200, cacheWriteTokens: 0, reasoningTokens: 640 } },
            contextPressure: { pressureTokens: 18000, projectedTokens: 21600, contextWindow: 128000 },
          }));
          break;
        case 'session-stats':
          socket.send(JSON.stringify({
            kind: 'session-stats', sessionId: frame.sessionId, asOfSeq: 214,
            sessionStats: { turns: 3, steps: 7, llmMs: 8200, toolMs: 2400, ttftMs: 640, lastTurn: 3 },
            tokenUsage: { totals: { inputTokens: 18432, outputTokens: 2304, cacheReadTokens: 11200 } },
            contextPressure: { pressureTokens: 18000, projectedTokens: 21600, contextWindow: 128000 },
          }));
          break;
        case 'session-create': {
          const sessionId = `session-${Math.random().toString(16).slice(2, 10)}`;
          const workspaceId = frame.workspaceId || 'workspace-whaleness';
          const workspace = workspaces.find((item) => item.workspaceId === workspaceId) || workspaces[0];
          sessions.unshift({
            sessionId, updatedAt: Date.now() / 1000, running: false, blank: true,
            parentSessionId: null, origin: null, cwd: workspace.path, agentPreset: frame.agentPreset || 'default',
            projections: { values: {} },
          });
          workspace.sessionIds.unshift(sessionId);
          socket.send(JSON.stringify({ kind: 'session-created', requestId: frame.requestId, sessionId, agentPreset: frame.agentPreset || 'default' }));
          break;
        }
        case 'session-rename': {
          const session = sessions.find((item) => item.sessionId === frame.sessionId);
          if (session) session.projections.values.title = frame.title;
          socket.send(JSON.stringify({ kind: 'session-renamed', sessionId: frame.sessionId, title: frame.title, seq: 5 }));
          break;
        }
        case 'session-archive': {
          const index = sessions.findIndex((item) => item.sessionId === frame.sessionId);
          if (index >= 0) sessions.splice(index, 1);
          for (const workspace of workspaces) workspace.sessionIds = workspace.sessionIds.filter((id) => id !== frame.sessionId);
          const archived = ['session-9f3a2b1c'].filter((id) => id === frame.sessionId);
          socket.send(JSON.stringify({ kind: 'session-archived', archivedSessionIds: archived, sessionId: frame.sessionId }));
          break;
        }
        case 'save-default-model':
          socket.send(JSON.stringify({ kind: 'save-default-model', saved: { provider: frame.provider, model: frame.model } }));
          break;
        case 'attachment': {
          const attachment = { attachmentId: frame.attachmentId, mediaType: 'image/png', bytes: samplePng.length, width: 320, height: 180, name: 'preview.png' };
          socket.send(JSON.stringify({ kind: 'attachment', sessionId: frame.sessionId, requestType: 'attachment', attachment, data: samplePng.toString('base64') }));
          break;
        }
        case 'session-cancel':
          socket.send(JSON.stringify({ kind: 'session-cancelled', sessionId: frame.sessionId, accepted: true }));
          break;
        default:
          break;
      }
    });
  });

  return new Promise((resolve) => {
    server.listen(port, '127.0.0.1', () => {
      const address = server.address();
      resolve({
        port: address.port,
        endpoint: `ws://127.0.0.1:${address.port}/ws`,
        gatewayId: GATEWAY_ID,
        token: TOKEN,
        sendControl,
        close: () => new Promise((done) => {
          for (const socket of [...sockets.control, ...sockets.conversation]) {
            try {
              socket.terminate();
            } catch {
              // ignore
            }
          }
          wss.close(() => server.close(done));
        }),
      });
    });
  });
}

module.exports = { startE2eGateway, GATEWAY_ID, TOKEN };

if (require.main === module) {
  startE2eGateway(Number(process.argv[2]) || 18877).then((gateway) => {
    console.log(`Mock gateway listening on ${gateway.endpoint}`);
  });
}
