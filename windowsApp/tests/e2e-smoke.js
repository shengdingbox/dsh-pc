'use strict';

// 启动 Mock Gateway 和 Electron，驱动渲染进程完成：连接 → 会话列表 → 打开历史会话 →
// 发送消息 → 流式回复 → 回答问题 → 工具审批 → 打开会话信息抽屉 → 截图。

const fs = require('node:fs');
const path = require('node:path');
const { spawn } = require('node:child_process');
const { startE2eGateway } = require('./e2e-mock');

const APP_DIR = path.join(__dirname, '..');
const SMOKE_DIR = path.join(APP_DIR, '.smoke');
const USER_DATA = path.join(SMOKE_DIR, 'e2e-userdata');

function buildScenario() {
  return `(async () => {
    const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
    const waitFor = async (fn, timeout = 10000) => {
      const start = Date.now();
      while (Date.now() - start < timeout) {
        try {
          const value = fn();
          if (value) return value;
        } catch (error) {}
        await sleep(100);
      }
      throw new Error('waitFor timeout: ' + fn.toString().slice(0, 120));
    };

    await waitFor(() => document.querySelectorAll('.session-row').length >= 3);
    const sidebarRows = [...document.querySelectorAll('.session-row')].map((row) => row.innerText.replace(/\\s+/g, ' ').trim());
    const titlebar = document.getElementById('titlebar-status').innerText.trim();

    const targetRow = [...document.querySelectorAll('.session-row')].find((row) => row.innerText.includes('Windows'));
    targetRow.click();
    await waitFor(() => document.querySelectorAll('.msg-assistant').length >= 1 && document.querySelectorAll('.tool-card').length >= 1);
    await sleep(500);
    const historyAssistantText = document.querySelector('.msg-assistant .md-content')?.innerText.slice(0, 80) || '';

    const input = document.getElementById('composer-input');
    input.value = '请运行测试并告诉我结果';
    input.dispatchEvent(new Event('input', { bubbles: true }));
    document.getElementById('send-btn').click();
    await waitFor(() => document.querySelector('.question-card'), 12000);
    await sleep(400);

    const questionVisible = Boolean(document.querySelector('.question-card'));
    const questionTitle = document.querySelector('.question-title')?.innerText || '';
    const card = document.querySelector('.question-card');
    const blocks = card.querySelectorAll('.question-block');
    blocks[0].querySelector('input[type="checkbox"]').click();
    const custom = blocks[0].querySelector('.custom-answer');
    custom.value = '希望体积尽量小';
    custom.dispatchEvent(new Event('input', { bubbles: true }));
    blocks[1].querySelector('input[type="radio"]').click();
    card.querySelector('[data-action="question-submit"]').click();

    await waitFor(() => document.querySelector('.pending-card.approval'), 8000);
    await sleep(300);
    const approvalVisible = Boolean(document.querySelector('.pending-card.approval'));
    const approvalText = document.querySelector('.pending-card.approval')?.innerText.replace(/\\s+/g, ' ').trim() || '';
    const questionGone = !document.querySelector('.question-card');

    document.querySelector('[data-action="toggle-info"]').click();
    await waitFor(() => document.querySelector('[data-info-model]') && document.querySelector('[data-info-permission]'), 6000);
    await sleep(400);
    const infoSections = [...document.querySelectorAll('.info-section')].map((section) => section.innerText.replace(/\\s+/g, ' ').trim().slice(0, 140));

    const modelSelect = document.querySelector('[data-info-model]');
    return {
      sidebarRows,
      titlebar,
      headerTitle: document.querySelector('.chat-title')?.innerText || '',
      historyAssistantText,
      questionVisible,
      questionTitle,
      questionGone,
      approvalVisible,
      approvalText,
      modelOptions: modelSelect ? [...modelSelect.options].map((option) => option.textContent) : [],
      permissionOptions: [...document.querySelectorAll('[data-info-permission] option')].map((option) => option.textContent),
      infoSections,
      messagesCount: document.querySelectorAll('.msg').length,
      toolCardsCount: document.querySelectorAll('.tool-card').length,
      reasoningCardsCount: document.querySelectorAll('.reasoning-card').length,
      imageThumbCount: document.querySelectorAll('.image-thumb img').length,
      composerValue: document.getElementById('composer-input').value,
      sessionTitle: document.querySelector('.session-row.active .session-title')?.innerText || '',
    };
  })()`;
}

async function main() {
  fs.rmSync(USER_DATA, { recursive: true, force: true });
  fs.mkdirSync(USER_DATA, { recursive: true });
  const gateway = await startE2eGateway(0);

  const config = {
    version: 1,
    deviceId: '11111111-1111-4111-8111-111111111111',
    selectedProfileId: 'profile-e2e',
    profiles: [
      {
        localId: 'profile-e2e',
        gatewayId: gateway.gatewayId,
        gatewayName: 'Studio Workstation',
        alias: null,
        endpoints: [gateway.endpoint],
        preferredEndpoint: gateway.endpoint,
        recentSuccessfulEndpoints: [],
        lastConnectedAt: null,
      },
    ],
    tokens: {
      'profile-e2e': { encrypted: false, value: Buffer.from(gateway.token, 'utf8').toString('base64') },
    },
    settings: {
      theme: 'dark',
      fontSize: 100,
      notifications: false,
      sendMode: 'queue',
      sidebarWidth: 300,
      showReasoning: true,
      showContext: true,
    },
  };
  fs.writeFileSync(path.join(USER_DATA, 'config.json'), JSON.stringify(config, null, 2), 'utf8');

  const electronBinary = path.join(APP_DIR, 'node_modules', 'electron', 'dist', 'electron.exe');
  if (!fs.existsSync(electronBinary)) {
    throw new Error(`Electron binary not found: ${electronBinary}`);
  }
  const child = spawn(electronBinary, ['.'], {
    cwd: APP_DIR,
    env: {
      ...process.env,
      WHALENESS_USER_DATA: USER_DATA,
      WHALENESS_SMOKE: '1',
      WHALENESS_SMOKE_DIR: SMOKE_DIR,
      WHALENESS_SMOKE_SHOT: 'e2e-chat.png',
      WHALENESS_SMOKE_DELAY: '1600',
      WHALENESS_SMOKE_WAIT: '450',
      WHALENESS_SMOKE_JS: buildScenario(),
    },
    stdio: ['ignore', 'pipe', 'pipe'],
  });

  let stdout = '';
  let stderr = '';
  child.stdout.on('data', (chunk) => {
    const text = chunk.toString('utf8');
    stdout += text;
    process.stdout.write(text);
  });
  child.stderr.on('data', (chunk) => {
    const text = chunk.toString('utf8');
    stderr += text;
    process.stderr.write(text);
  });

  const exitCode = await new Promise((resolve) => child.on('exit', (code) => resolve(code)));
  await gateway.close();

  const resultMatch = stdout.match(/SMOKE_JS_RESULT (\{.*\})/);
  if (!resultMatch) {
    console.error('E2E FAILED: 未获得渲染进程结果');
    if (stderr) console.error(stderr);
    process.exit(1);
  }
  const result = JSON.parse(resultMatch[1]);
  const checks = {
    sidebarHasThreeSessions: result.sidebarRows.length >= 3,
    connectedTitlebar: /Studio Workstation/.test(result.titlebar),
    openedHistory: result.historyAssistantText.length > 0,
    streamedAssistant: result.messagesCount >= 3,
    toolRendered: result.toolCardsCount >= 2,
    reasoningRendered: result.reasoningCardsCount >= 1,
    imageLoaded: result.imageThumbCount >= 1,
    questionShown: result.questionVisible === true,
    questionResolved: result.questionGone === true,
    approvalShown: result.approvalVisible === true,
    approvalLocalized: /确认/.test(result.approvalText),
    modelLoaded: result.modelOptions.length >= 3,
    permissionLoaded: result.permissionOptions.length === 3,
    composerCleared: result.composerValue === '',
    shotSaved: fs.existsSync(path.join(SMOKE_DIR, 'e2e-chat.png')),
  };
  console.log('\n=== E2E CHECKS ===');
  for (const [name, ok] of Object.entries(checks)) {
    console.log(`${ok ? 'PASS' : 'FAIL'} ${name}`);
  }
  console.log('=== RESULT ===');
  console.log(JSON.stringify(result, null, 2));
  const failed = Object.entries(checks).filter(([, ok]) => !ok).map(([name]) => name);
  if (failed.length > 0 || exitCode !== 0) {
    console.error(`E2E FAILED (exit=${exitCode}): ${failed.join(', ')}`);
    process.exit(1);
  }
  console.log('E2E PASSED');
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
