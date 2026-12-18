'use strict';

const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { mergePairingEndpoints, validateEndpoint } = require('./pairing');

const DEFAULT_SETTINGS = {
  theme: 'system',
  fontSize: 100,
  notifications: true,
  sendMode: 'queue',
  sidebarWidth: 300,
  showReasoning: true,
  showContext: true,
};

function emptyConfig() {
  return {
    version: 1,
    deviceId: null,
    selectedProfileId: null,
    profiles: [],
    tokens: {},
    settings: { ...DEFAULT_SETTINGS },
  };
}

function atomicWrite(filePath, content) {
  fs.mkdirSync(path.dirname(filePath), { recursive: true });
  const tempPath = `${filePath}.${process.pid}.${Date.now()}.tmp`;
  fs.writeFileSync(tempPath, content, 'utf8');
  fs.renameSync(tempPath, filePath);
}

class ConfigStore {
  constructor({ directory, safeStorage = null }) {
    this.directory = directory;
    this.filePath = path.join(directory, 'config.json');
    this.safeStorage = safeStorage;
    this.config = emptyConfig();
    this.load();
  }

  load() {
    try {
      const raw = fs.readFileSync(this.filePath, 'utf8');
      const parsed = JSON.parse(raw);
      this.config = {
        ...emptyConfig(),
        ...parsed,
        profiles: Array.isArray(parsed.profiles) ? parsed.profiles : [],
        tokens: parsed.tokens && typeof parsed.tokens === 'object' ? parsed.tokens : {},
        settings: { ...DEFAULT_SETTINGS, ...(parsed.settings || {}) },
      };
    } catch {
      this.config = emptyConfig();
    }
    if (!this.config.deviceId) {
      this.config.deviceId = crypto.randomUUID();
      this.save();
    }
    if (typeof this.config.settings.fontSize !== 'number' || !Number.isFinite(this.config.settings.fontSize)) {
      this.config.settings.fontSize = 100;
    }
    if (typeof this.config.settings.sidebarWidth !== 'number' || !Number.isFinite(this.config.settings.sidebarWidth)) {
      this.config.settings.sidebarWidth = 300;
    }
  }

  save() {
    atomicWrite(this.filePath, JSON.stringify(this.config, null, 2));
  }

  getDeviceId() {
    return this.config.deviceId;
  }

  getDeviceName() {
    return process.env.COMPUTERNAME || process.env.HOSTNAME || 'Windows PC';
  }

  listProfiles() {
    return this.config.profiles.map((profile) => ({
      ...profile,
      hasToken: Boolean(this.config.tokens[profile.localId]),
    }));
  }

  getProfile(localId) {
    return this.config.profiles.find((profile) => profile.localId === localId) || null;
  }

  getSelectedProfileId() {
    const selected = this.config.selectedProfileId;
    return selected && this.getProfile(selected) ? selected : this.config.profiles[0]?.localId ?? null;
  }

  selectProfile(localId) {
    this.config.selectedProfileId = localId && this.getProfile(localId) ? localId : null;
    this.save();
  }

  upsertProfileFromPairing(payload) {
    const normalizedId = payload.gatewayId ? payload.gatewayId.toLowerCase() : null;
    let profile = normalizedId
      ? this.config.profiles.find((item) => (item.gatewayId || '').toLowerCase() === normalizedId)
      : null;
    if (!profile) {
      profile = {
        localId: crypto.randomUUID(),
        gatewayId: normalizedId,
        gatewayName: payload.gatewayName || 'DeepSeek Harness',
        alias: null,
        endpoints: [],
        preferredEndpoint: null,
        recentSuccessfulEndpoints: [],
        lastConnectedAt: null,
      };
      this.config.profiles.push(profile);
    }
    profile.gatewayId = normalizedId || profile.gatewayId || null;
    if (payload.gatewayName) profile.gatewayName = payload.gatewayName;
    profile.endpoints = mergePairingEndpoints(payload.endpoints, profile.endpoints || []);
    profile.preferredEndpoint = payload.publicUrl;
    profile.recentSuccessfulEndpoints = [];
    profile.lastConnectedAt = null;
    this.config.selectedProfileId = profile.localId;
    this.save();
    return profile;
  }

  updateProfile(localId, patch) {
    const profile = this.getProfile(localId);
    if (!profile) return null;
    if (typeof patch?.alias === 'string') {
      const alias = patch.alias.trim().slice(0, 80);
      profile.alias = alias || null;
    }
    if (typeof patch?.preferredEndpoint === 'string' && profile.endpoints.includes(patch.preferredEndpoint)) {
      profile.preferredEndpoint = patch.preferredEndpoint;
    }
    if (typeof patch?.gatewayName === 'string' && patch.gatewayName.trim()) {
      profile.gatewayName = patch.gatewayName.trim().slice(0, 120);
    }
    if (typeof patch?.gatewayId === 'string') {
      profile.gatewayId = patch.gatewayId.toLowerCase();
    }
    this.save();
    return profile;
  }

  recordConnected(localId, endpoint) {
    const profile = this.getProfile(localId);
    if (!profile) return;
    if (!profile.endpoints.includes(endpoint)) {
      try {
        validateEndpoint(endpoint);
        profile.endpoints = [...profile.endpoints, endpoint];
      } catch {
        return;
      }
    }
    const previous = (profile.recentSuccessfulEndpoints || []).filter((item) => item !== endpoint && profile.endpoints.includes(item));
    profile.preferredEndpoint = endpoint;
    profile.recentSuccessfulEndpoints = [endpoint, ...previous].slice(0, 16);
    profile.lastConnectedAt = Date.now();
    this.save();
  }

  removeProfile(localId) {
    this.config.profiles = this.config.profiles.filter((profile) => profile.localId !== localId);
    delete this.config.tokens[localId];
    if (this.config.selectedProfileId === localId) {
      this.config.selectedProfileId = this.config.profiles[0]?.localId ?? null;
    }
    this.save();
  }

  saveToken(localId, token) {
    if (!token) return;
    let stored;
    try {
      if (this.safeStorage && this.safeStorage.isEncryptionAvailable()) {
        stored = { encrypted: true, value: this.safeStorage.encryptString(token).toString('base64') };
      }
    } catch {
      stored = undefined;
    }
    if (!stored) stored = { encrypted: false, value: Buffer.from(token, 'utf8').toString('base64') };
    this.config.tokens[localId] = stored;
    this.save();
  }

  getToken(localId) {
    const stored = this.config.tokens[localId];
    if (!stored) return null;
    try {
      if (stored.encrypted) {
        return this.safeStorage.decryptString(Buffer.from(stored.value, 'base64'));
      }
      return Buffer.from(stored.value, 'base64').toString('utf8');
    } catch {
      return null;
    }
  }

  deleteToken(localId) {
    if (!this.config.tokens[localId]) return;
    delete this.config.tokens[localId];
    this.save();
  }

  getSettings() {
    return { ...this.config.settings };
  }

  updateSettings(patch) {
    if (patch && typeof patch === 'object') {
      const next = { ...this.config.settings };
      if (patch.theme === 'light' || patch.theme === 'dark' || patch.theme === 'system') next.theme = patch.theme;
      if (typeof patch.fontSize === 'number' && Number.isFinite(patch.fontSize)) {
        next.fontSize = Math.min(140, Math.max(85, Math.round(patch.fontSize)));
      }
      if (typeof patch.notifications === 'boolean') next.notifications = patch.notifications;
      if (patch.sendMode === 'queue' || patch.sendMode === 'steer') next.sendMode = patch.sendMode;
      if (typeof patch.sidebarWidth === 'number' && Number.isFinite(patch.sidebarWidth)) {
        next.sidebarWidth = Math.min(420, Math.max(240, Math.round(patch.sidebarWidth)));
      }
      if (typeof patch.showReasoning === 'boolean') next.showReasoning = patch.showReasoning;
      if (typeof patch.showContext === 'boolean') next.showContext = patch.showContext;
      this.config.settings = next;
      this.save();
    }
    return this.getSettings();
  }
}

module.exports = { ConfigStore, DEFAULT_SETTINGS };
