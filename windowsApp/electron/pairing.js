'use strict';

// 与 shared/commonMain 的 GatewayPairingPayloadParser / GatewayIdentity / requireWebSocketEndpoint
// 保持同一套校验语义：version 2、严格 Base64URL、过期时间（毫秒）、地址白名单与地址分类。

const UUID_PATTERN = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-4[0-9a-fA-F]{3}-[89aAbB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$/;
const MAX_ENDPOINTS = 16;

class PairingError extends Error {
  constructor(code, message) {
    super(message);
    this.name = 'PairingError';
    this.code = code;
  }
}

function decodeStrictBase64Url(value) {
  if (
    !value ||
    value.includes('=') ||
    value.length % 4 === 1 ||
    !/^[A-Za-z0-9_-]+$/.test(value)
  ) {
    return null;
  }
  try {
    return Buffer.from(value, 'base64url');
  } catch {
    return null;
  }
}

function endpointHost(endpoint) {
  const separator = endpoint.indexOf('://');
  if (separator <= 0) return '';
  const authority = endpoint.slice(separator + 3).split('/')[0].split('?')[0];
  if (authority.startsWith('[')) {
    return authority.slice(1).split(']')[0].toLowerCase();
  }
  return authority.split(':')[0].toLowerCase();
}

function isLocalIpv4(host) {
  const parts = host.split('.');
  if (parts.length !== 4) return false;
  const octets = parts.map((part) => (/^\d{1,3}$/.test(part) ? Number(part) : NaN));
  if (octets.some((octet) => Number.isNaN(octet) || octet < 0 || octet > 255)) return false;
  switch (octets[0]) {
    case 10:
    case 127:
      return true;
    // Tailscale 100.64.0.0/10 共享地址段
    case 100:
      return octets[1] >= 64 && octets[1] <= 127;
    case 192:
      return octets[1] === 168;
    case 172:
      return octets[1] >= 16 && octets[1] <= 31;
    case 169:
      return octets[1] === 254;
    default:
      return false;
  }
}

function isLocal(host) {
  if (host === 'localhost' || host === '::1' || host.endsWith('.local')) return true;
  if (host.includes(':')) {
    return host.startsWith('fc') || host.startsWith('fd') || host.startsWith('fe80:');
  }
  return isLocalIpv4(host);
}

function requireWebSocketEndpoint(endpoint) {
  if (typeof endpoint !== 'string' || !endpoint) {
    throw new PairingError('invalid-endpoint', '配对内容缺少有效的 WebSocket 地址');
  }
  if (/[\s\u0000-\u001f\u007f]/.test(endpoint)) {
    throw new PairingError('invalid-endpoint', 'WebSocket 地址包含非法空白字符');
  }
  const separator = endpoint.indexOf('://');
  if (separator <= 0) {
    throw new PairingError('invalid-endpoint', '地址不是有效的 ws:// 或 wss:// 地址');
  }
  const scheme = endpoint.slice(0, separator).toLowerCase();
  const rest = endpoint.slice(separator + 3);
  const authority = rest.split('/')[0].split('?')[0];
  if ((scheme !== 'ws' && scheme !== 'wss') || !authority || authority.includes('@')) {
    throw new PairingError('invalid-endpoint', '地址不是有效的 ws:// 或 wss:// 地址');
  }
}

function validateEndpoint(endpoint) {
  requireWebSocketEndpoint(endpoint);
  if (endpoint.length > 2048 || /[?#\\]/.test(endpoint)) {
    throw new PairingError('endpoint-has-query', '地址不能包含查询参数、片段或反斜杠');
  }
  const host = endpointHost(endpoint);
  if (!host || host === '0.0.0.0' || host === '::') {
    throw new PairingError('listen-address', '不能使用监听地址 0.0.0.0 或 :: 连接，请改用局域网或公网地址');
  }
  if (!endpoint.startsWith('wss://') && !isLocal(host)) {
    throw new PairingError('wss-required', '公网连接必须使用 wss:// 加密地址');
  }
  return true;
}

function validateGatewayId(received) {
  if (received != null && !UUID_PATTERN.test(received)) {
    throw new PairingError('identity-invalid', '网关身份标识格式无效');
  }
  return true;
}

function connectionMethod(endpoint) {
  const host = endpointHost(endpoint).replace(/\.+$/, '');
  const octets = host.split('.');
  if (
    host.endsWith('.ts.net') ||
    host.startsWith('fd7a:115c:a1e0:') ||
    (octets.length === 4 && octets[0] === '100' && isLocal(host))
  ) {
    return 'TAILSCALE';
  }
  return isLocal(host) ? 'LAN' : 'PUBLIC';
}

function connectionMethodLabel(endpoint) {
  switch (connectionMethod(endpoint)) {
    case 'TAILSCALE':
      return 'Tailscale';
    case 'LAN':
      return '局域网';
    default:
      return '公网';
  }
}

function endpointsFromPayload(payload) {
  const supplied = Array.isArray(payload.endpoints) ? payload.endpoints : [];
  if (supplied.length > MAX_ENDPOINTS) {
    throw new PairingError('too-many-endpoints', '候选地址超过 16 个');
  }
  const endpoints = [...new Set([payload.publicUrl, ...supplied])];
  if (endpoints.length > MAX_ENDPOINTS) {
    throw new PairingError('too-many-endpoints', '候选地址超过 16 个');
  }
  endpoints.forEach(validateEndpoint);
  return endpoints;
}

function mergePairingEndpoints(scanned, saved) {
  const scannedMethods = new Set(scanned.map(connectionMethod));
  const retained = saved.filter((endpoint) => {
    if (scannedMethods.has(connectionMethod(endpoint))) return false;
    try {
      validateEndpoint(endpoint);
      return true;
    } catch {
      return false;
    }
  });
  const candidates = [...new Set([...scanned, ...retained])];
  if (candidates.length <= MAX_ENDPOINTS) return candidates;
  const firstPerMethod = new Set();
  for (const endpoint of candidates) {
    const method = connectionMethod(endpoint);
    if (!firstPerMethod.has(method)) firstPerMethod.add(endpoint);
  }
  const extras = candidates
    .filter((endpoint) => !firstPerMethod.has(endpoint))
    .slice(0, Math.max(0, MAX_ENDPOINTS - firstPerMethod.size));
  return candidates.filter((endpoint) => firstPerMethod.has(endpoint) || extras.includes(endpoint));
}

function parsePairingPayload(rawValue, nowEpochMilliseconds = Date.now()) {
  const normalized = String(rawValue ?? '').trim();
  const decoded = decodeStrictBase64Url(normalized);
  if (!decoded) {
    throw new PairingError('not-base64url', '配对内容不是有效的 Base64URL 字符串');
  }
  let payload;
  try {
    payload = JSON.parse(decoded.toString('utf8'));
  } catch {
    throw new PairingError('invalid-json', 'Base64URL 解码后的内容不是有效的配对 JSON');
  }
  if (!payload || typeof payload !== 'object' || Array.isArray(payload)) {
    throw new PairingError('invalid-json', 'Base64URL 解码后的内容不是有效的配对 JSON');
  }
  if (payload.version !== 2) {
    throw new PairingError('unsupported-version', `不支持的配对协议版本 ${payload.version}，当前需要 version 2`);
  }
  requireWebSocketEndpoint(payload.publicUrl);
  if (
    typeof payload.pairingCode !== 'string' ||
    payload.pairingCode.length === 0 ||
    payload.pairingCode.includes(',') ||
    /[\s\u0000-\u001f\u007f]/.test(payload.pairingCode)
  ) {
    throw new PairingError('invalid-code', '二维码中的一次性 pairingCode 无效');
  }
  if (typeof payload.expiresAt !== 'number' || !Number.isFinite(payload.expiresAt)) {
    throw new PairingError('invalid-json', '配对内容缺少有效的过期时间');
  }
  if (payload.expiresAt <= nowEpochMilliseconds) {
    throw new PairingError('expired', '二维码配对码已经过期，请在 WebUI 中重新生成');
  }
  validateGatewayId(payload.gatewayId);
  const endpoints = endpointsFromPayload(payload);
  return {
    version: payload.version,
    publicUrl: payload.publicUrl,
    pairingCode: payload.pairingCode,
    expiresAt: payload.expiresAt,
    gatewayId: payload.gatewayId ?? null,
    gatewayName: typeof payload.gatewayName === 'string' ? payload.gatewayName : null,
    endpoints,
  };
}

module.exports = {
  PairingError,
  parsePairingPayload,
  validateEndpoint,
  validateGatewayId,
  connectionMethod,
  connectionMethodLabel,
  mergePairingEndpoints,
};
