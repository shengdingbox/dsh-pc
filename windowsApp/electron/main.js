'use strict';

const path = require('node:path');
const fs = require('node:fs');
const { app, BrowserWindow, ipcMain, safeStorage, dialog, clipboard, shell, Notification, Menu, nativeTheme } = require('electron');
const { ConfigStore } = require('./store');
const { GatewayClient } = require('./gateway-client');
const { parsePairingPayload } = require('./pairing');

const IMAGE_MEDIA_TYPES = {
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.gif': 'image/gif',
  '.webp': 'image/webp',
  '.bmp': 'image/bmp',
};

if (process.env.WHALENESS_USER_DATA) {
  app.setPath('userData', process.env.WHALENESS_USER_DATA);
}

let mainWindow = null;
let store = null;
let gateway = null;
let titleBarColors = { color: '#081a2e', symbolColor: '#dbe9ff' };

function sendToRenderer(channel, payload) {
  if (!mainWindow || mainWindow.isDestroyed()) return;
  mainWindow.webContents.send(channel, payload);
}

function broadcastProfiles() {
  if (!store) return;
  sendToRenderer('app:profiles', {
    profiles: store.listProfiles(),
    selectedProfileId: store.getSelectedProfileId(),
  });
}

function broadcastSettings() {
  sendToRenderer('app:settings', store.getSettings());
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1320,
    height: 860,
    minWidth: 980,
    minHeight: 640,
    backgroundColor: '#071426',
    title: 'Whaleness',
    icon: path.join(__dirname, 'assets', 'icon.ico'),
    show: false,
    autoHideMenuBar: true,
    titleBarStyle: 'hidden',
    titleBarOverlay: { ...titleBarColors, height: 46 },
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      spellcheck: false,
    },
  });
  mainWindow.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));
  mainWindow.once('ready-to-show', () => mainWindow.show());
  mainWindow.on('closed', () => {
    mainWindow = null;
  });
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    try {
      const parsed = new URL(url);
      if (parsed.protocol === 'http:' || parsed.protocol === 'https:') shell.openExternal(url);
    } catch {
      // ignore
    }
    return { action: 'deny' };
  });
  mainWindow.webContents.on('will-navigate', (event, url) => {
    if (!url.startsWith('file://')) event.preventDefault();
  });
}

function buildMenu() {
  const template = [
    {
      label: '文件',
      submenu: [
        { label: '重新加载', accelerator: 'CmdOrCtrl+R', click: () => mainWindow?.reload() },
        { type: 'separator' },
        { label: '退出', role: 'quit' },
      ],
    },
    {
      label: '编辑',
      submenu: [
        { label: '撤销', role: 'undo' },
        { label: '重做', role: 'redo' },
        { type: 'separator' },
        { label: '剪切', role: 'cut' },
        { label: '复制', role: 'copy' },
        { label: '粘贴', role: 'paste' },
        { label: '全选', role: 'selectAll' },
      ],
    },
    {
      label: '视图',
      submenu: [
        { label: '放大字号', accelerator: 'CmdOrCtrl+=', click: () => sendToRenderer('app:menu', 'font-increase') },
        { label: '缩小字号', accelerator: 'CmdOrCtrl+-', click: () => sendToRenderer('app:menu', 'font-decrease') },
        { label: '重置字号', accelerator: 'CmdOrCtrl+0', click: () => sendToRenderer('app:menu', 'font-reset') },
        { type: 'separator' },
        { label: '切换开发者工具', accelerator: 'F12', click: () => mainWindow?.webContents.toggleDevTools() },
      ],
    },
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(template));
}

function setupGateway() {
  gateway = new GatewayClient();
  gateway.configure({ deviceId: store.getDeviceId(), deviceName: store.getDeviceName() });

  gateway.on('state', (state) => sendToRenderer('gateway:state', state));

  gateway.on('frame', (frame) => sendToRenderer('gateway:frame', frame));

  gateway.on('paired-token', ({ profileId, token, gatewayId }) => {
    if (!profileId) return;
    store.saveToken(profileId, token);
    if (gatewayId) store.updateProfile(profileId, { gatewayId });
    broadcastProfiles();
  });

  gateway.on('connected', ({ profileId, endpoint, gatewayId, gatewayName }) => {
    if (!profileId) return;
    store.recordConnected(profileId, endpoint);
    const patch = {};
    if (gatewayId) patch.gatewayId = gatewayId;
    if (gatewayName) patch.gatewayName = gatewayName;
    if (Object.keys(patch).length > 0) store.updateProfile(profileId, patch);
    broadcastProfiles();
  });

  gateway.on('auth-failed', ({ profileId, error }) => {
    if (profileId) {
      store.deleteToken(profileId);
      broadcastProfiles();
    }
    sendToRenderer('app:notice', {
      kind: 'auth-failed',
      message: error?.message || '鉴权失败，请重新配对',
    });
  });

  gateway.on('protocol-error', (detail) => {
    sendToRenderer('app:notice', { kind: 'protocol-error', message: detail.message });
  });

  gateway.on('latency', (latencyMs) => sendToRenderer('gateway:latency', latencyMs));
}

function registerIpc() {
  ipcMain.handle('app:bootstrap', () => ({
    profiles: store.listProfiles(),
    selectedProfileId: store.getSelectedProfileId(),
    settings: store.getSettings(),
    deviceName: store.getDeviceName(),
    appVersion: app.getVersion(),
    electronVersion: process.versions.electron,
    platform: process.platform,
  }));

  ipcMain.handle('gateway:pair', (_event, rawPayload) => {
    const payload = parsePairingPayload(rawPayload, Date.now());
    const profile = store.upsertProfileFromPairing(payload);
    broadcastProfiles();
    gateway.start({ profile, token: null, pairingCode: payload.pairingCode });
    return { profileId: profile.localId, profile: store.listProfiles().find((item) => item.localId === profile.localId) };
  });

  ipcMain.handle('gateway:connect', (_event, profileId) => {
    const profile = store.getProfile(profileId);
    if (!profile) throw new Error('主机不存在，可能已被删除');
    const token = store.getToken(profileId);
    if (!token) throw new Error('该主机缺少设备凭据，请重新扫码或粘贴配对内容');
    store.selectProfile(profileId);
    broadcastProfiles();
    gateway.start({ profile, token, pairingCode: null });
    return true;
  });

  ipcMain.handle('gateway:disconnect', () => {
    gateway.stop(true);
    return true;
  });

  ipcMain.handle('gateway:reconnect', () => {
    gateway.reconnectNow();
    return true;
  });

  ipcMain.on('gateway:send-sync', (event, frame) => {
    try {
      gateway.send(frame);
      event.returnValue = { ok: true };
    } catch (error) {
      event.returnValue = { ok: false, error: error?.message || '发送失败' };
    }
  });

  ipcMain.handle('gateway:state', () => gateway.getState());

  ipcMain.handle('profile:remove', (_event, profileId) => {
    if (gateway.profileId === profileId) gateway.stop(true);
    store.removeProfile(profileId);
    broadcastProfiles();
    return true;
  });

  ipcMain.handle('profile:update', (_event, profileId, patch) => {
    const profile = store.updateProfile(profileId, patch || {});
    broadcastProfiles();
    return profile;
  });

  ipcMain.handle('settings:update', (_event, patch) => {
    const settings = store.updateSettings(patch || {});
    broadcastSettings();
    return settings;
  });

  ipcMain.handle('clipboard:write', (_event, text) => {
    clipboard.writeText(String(text ?? ''));
    return true;
  });

  ipcMain.handle('clipboard:read', () => clipboard.readText());

  ipcMain.handle('window:titlebar-colors', (_event, colors) => {
    if (!colors || typeof colors !== 'object') return;
    titleBarColors = {
      color: typeof colors.color === 'string' ? colors.color : titleBarColors.color,
      symbolColor: typeof colors.symbolColor === 'string' ? colors.symbolColor : titleBarColors.symbolColor,
    };
    try {
      mainWindow?.setTitleBarOverlay({ ...titleBarColors, height: 46 });
    } catch {
      // 非 Windows 或旧版本忽略。
    }
  });

  ipcMain.handle('dialog:pick-images', async () => {
    if (!mainWindow) return [];
    const result = await dialog.showOpenDialog(mainWindow, {
      title: '选择图片',
      properties: ['openFile', 'multiSelections'],
      filters: [
        { name: '图片', extensions: ['png', 'jpg', 'jpeg', 'gif', 'webp', 'bmp'] },
      ],
    });
    if (result.canceled || result.filePaths.length === 0) return [];
    const images = [];
    for (const filePath of result.filePaths.slice(0, 8)) {
      const ext = path.extname(filePath).toLowerCase();
      const mediaType = IMAGE_MEDIA_TYPES[ext];
      if (!mediaType) continue;
      try {
        const stat = fs.statSync(filePath);
        if (!stat.isFile() || stat.size <= 0 || stat.size > 15 * 1024 * 1024) continue;
        const data = fs.readFileSync(filePath).toString('base64');
        images.push({
          name: path.basename(filePath),
          mediaType,
          bytes: stat.size,
          data,
        });
      } catch {
        // 跳过无法读取的文件
      }
    }
    return images;
  });

  ipcMain.handle('app:notify', (_event, payload) => {
    if (!store.getSettings().notifications) return false;
    if (!Notification.isSupported()) return false;
    try {
      const notification = new Notification({
        title: String(payload?.title || 'Whaleness'),
        body: String(payload?.body || ''),
        icon: path.join(__dirname, 'assets', 'icon.png'),
        silent: false,
      });
      notification.on('click', () => {
        if (!mainWindow) return;
        if (mainWindow.isMinimized()) mainWindow.restore();
        mainWindow.focus();
      });
      notification.show();
      return true;
    } catch {
      return false;
    }
  });

  ipcMain.handle('shell:open-external', (_event, url) => {
    try {
      const parsed = new URL(String(url));
      if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return false;
      shell.openExternal(parsed.toString());
      return true;
    } catch {
      return false;
    }
  });
}

function setupSmokeHooks() {
  const outDir = process.env.WHALENESS_SMOKE_DIR || path.join(__dirname, '..', '.smoke');
  fs.mkdirSync(outDir, { recursive: true });
  mainWindow.webContents.on('console-message', (_event, level, message, line, sourceId) => {
    console.log(`[renderer:${level}] ${message} (${sourceId}:${line})`);
  });
  mainWindow.webContents.on('render-process-gone', (_event, details) => {
    console.log('[smoke] render-process-gone', JSON.stringify(details));
  });
  mainWindow.webContents.once('did-finish-load', () => {
    setTimeout(async () => {
      try {
        const script = process.env.WHALENESS_SMOKE_JS;
        if (script) {
          const result = await mainWindow.webContents.executeJavaScript(script);
          console.log('SMOKE_JS_RESULT ' + JSON.stringify(result));
        }
        await new Promise((resolve) => setTimeout(resolve, Number(process.env.WHALENESS_SMOKE_WAIT || 0)));
        const image = await mainWindow.webContents.capturePage();
        const shotPath = path.join(outDir, process.env.WHALENESS_SMOKE_SHOT || 'shot.png');
        fs.writeFileSync(shotPath, image.toPNG());
        console.log('SMOKE_SHOT_SAVED ' + shotPath);
      } catch (error) {
        console.error('SMOKE_ERROR', error);
      }
      if (process.env.WHALENESS_SMOKE_KEEP !== '1') app.quit();
    }, Number(process.env.WHALENESS_SMOKE_DELAY || 1500));
  });
}

const gotLock = app.requestSingleInstanceLock();
if (!gotLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (!mainWindow) return;
    if (mainWindow.isMinimized()) mainWindow.restore();
    mainWindow.focus();
  });

  app.whenReady().then(() => {
    app.setAppUserModelId('com.whaleness.windows');
    store = new ConfigStore({
      directory: app.getPath('userData'),
      safeStorage,
    });
    setupGateway();
    registerIpc();
    buildMenu();
    createWindow();

    if (process.env.WHALENESS_SMOKE === '1') {
      setupSmokeHooks();
    }

    app.on('activate', () => {
      if (BrowserWindow.getAllWindows().length === 0) createWindow();
    });
  });

  app.on('window-all-closed', () => {
    gateway?.stop(false);
    if (process.platform !== 'darwin') app.quit();
  });

  app.on('before-quit', () => {
    gateway?.stop(false);
  });
}
