'use strict';

const { contextBridge, ipcRenderer } = require('electron');

function subscribe(channel, callback) {
  if (typeof callback !== 'function') return () => {};
  const listener = (_event, payload) => callback(payload);
  ipcRenderer.on(channel, listener);
  return () => ipcRenderer.removeListener(channel, listener);
}

contextBridge.exposeInMainWorld('whaleness', {
  bootstrap: () => ipcRenderer.invoke('app:bootstrap'),
  pairGateway: (rawPayload) => ipcRenderer.invoke('gateway:pair', rawPayload),
  connectProfile: (profileId) => ipcRenderer.invoke('gateway:connect', profileId),
  disconnectGateway: () => ipcRenderer.invoke('gateway:disconnect'),
  reconnectGateway: () => ipcRenderer.invoke('gateway:reconnect'),
  sendGateway: (frame) => {
    const result = ipcRenderer.sendSync('gateway:send-sync', frame);
    if (!result || result.ok !== true) {
      throw new Error(result?.error || '发送请求失败');
    }
    return true;
  },
  gatewayState: () => ipcRenderer.invoke('gateway:state'),
  removeProfile: (profileId) => ipcRenderer.invoke('profile:remove', profileId),
  updateProfile: (profileId, patch) => ipcRenderer.invoke('profile:update', profileId, patch),
  updateSettings: (patch) => ipcRenderer.invoke('settings:update', patch),
  copyText: (text) => ipcRenderer.invoke('clipboard:write', text),
  readClipboard: () => ipcRenderer.invoke('clipboard:read'),
  pickImages: () => ipcRenderer.invoke('dialog:pick-images'),
  notify: (payload) => ipcRenderer.invoke('app:notify', payload),
  openExternal: (url) => ipcRenderer.invoke('shell:open-external', url),
  setTitleBarColors: (colors) => ipcRenderer.invoke('window:titlebar-colors', colors),
  onGatewayState: (callback) => subscribe('gateway:state', callback),
  onGatewayFrame: (callback) => subscribe('gateway:frame', callback),
  onGatewayLatency: (callback) => subscribe('gateway:latency', callback),
  onProfiles: (callback) => subscribe('app:profiles', callback),
  onSettings: (callback) => subscribe('app:settings', callback),
  onNotice: (callback) => subscribe('app:notice', callback),
  onMenu: (callback) => subscribe('app:menu', callback),
});
