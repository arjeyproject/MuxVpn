import { TransportType, VpnProtocol } from './types';

export interface ParsedConfigResult {
  valid: boolean;
  protocol: VpnProtocol | null;
  name: string;
  host: string;
  port: number;
  transport: TransportType;
  tls: boolean;
  warnings: string[];
  errors: string[];
  details: Record<string, string>;
  redactedSummary: string;
}

const VALID_HOST_REGEX =
  /^(\[[0-9a-fA-F:]+\]|([a-zA-Z0-9-]+\.)+[a-zA-Z]{2,}|(\d{1,3}\.){3}\d{1,3})$/;

export function isValidIpv4(ip: string): boolean {
  const parts = ip.trim().split('.');
  if (parts.length !== 4) return false;
  return parts.every((part) => {
    if (!/^\d{1,3}$/.test(part)) return false;
    const num = Number(part);
    return num >= 0 && num <= 255 && String(num) === part;
  });
}

export function isValidIpv6(ip: string): boolean {
  const clean = ip.trim().replace(/^\[|\]$/g, '');
  if (!clean.includes(':')) return false;
  if ((clean.match(/::/g) || []).length > 1) return false;
  const segments = clean.split(':');
  if (!clean.includes('::') && segments.length !== 8) return false;
  if (clean.includes('::') && segments.length > 8) return false;
  return segments.every((seg) => seg === '' || /^[0-9a-fA-F]{1,4}$/.test(seg));
}

export function isValidHost(host: string): boolean {
  const trimmed = host.trim();
  if (!trimmed || trimmed.length > 253) return false;
  if (isValidIpv4(trimmed) || isValidIpv6(trimmed)) return true;
  return VALID_HOST_REGEX.test(trimmed);
}

export function isValidPort(port: number): boolean {
  return Number.isInteger(port) && port >= 1 && port <= 65535;
}

function mapTransport(raw?: string | null, security?: string | null): TransportType {
  const t = (raw || 'tcp').toLowerCase();
  const s = (security || '').toLowerCase();
  if (s === 'reality') return 'REALITY';
  if (t === 'ws' || t === 'websocket') return 'WebSocket';
  if (t === 'grpc') return 'gRPC';
  if (t === 'httpupgrade') return 'HTTPUpgrade';
  if (t === 'xhttp' || t === 'splithttp') return 'XHTTP';
  if (t === 'kcp' || t === 'mkcp') return 'mKCP';
  if (t === 'udp') return 'UDP';
  if (t === 'quic') return 'QUIC';
  if (s === 'tls') return 'TLS';
  return 'TCP';
}

function redactSecret(secret: string): string {
  if (!secret) return '[empty]';
  if (secret.length <= 6) return '***';
  return `${secret.slice(0, 3)}•••${secret.slice(-3)}`;
}

export function parseWireGuardConfig(raw: string): ParsedConfigResult {
  const errors: string[] = [];
  const warnings: string[] = [];
  const details: Record<string, string> = {};

  const lines = raw
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l && !l.startsWith('#') && !l.startsWith(';'));

  let section = '';
  let privateKey = '';
  let publicKey = '';
  let endpoint = '';
  let address = '';
  let dns = '';
  let mtu = '';
  let allowedIps = '';

  for (const line of lines) {
    if (line.startsWith('[') && line.endsWith(']')) {
      section = line.slice(1, -1).toLowerCase();
      continue;
    }
    const eqIdx = line.indexOf('=');
    if (eqIdx === -1) continue;
    const key = line.slice(0, eqIdx).trim().toLowerCase();
    const val = line.slice(eqIdx + 1).trim();

    if (section === 'interface') {
      if (key === 'privatekey') privateKey = val;
      if (key === 'address') address = val;
      if (key === 'dns') dns = val;
      if (key === 'mtu') mtu = val;
    } else if (section === 'peer') {
      if (key === 'publickey') publicKey = val;
      if (key === 'endpoint') endpoint = val;
      if (key === 'allowedips') allowedIps = val;
    }
  }

  if (!privateKey) errors.push('Missing [Interface] PrivateKey.');
  else if (!/^[A-Za-z0-9+/]{42,44}=?$/.test(privateKey)) {
    warnings.push('PrivateKey does not match standard 32-byte Base64 Curve25519 length.');
  }

  if (!publicKey) errors.push('Missing [Peer] PublicKey.');
  if (!address) warnings.push('No [Interface] Address CIDR specified.');
  if (!dns) warnings.push('No DNS resolver specified; system DNS may leak unless overridden.');

  let host = '';
  let port = 51820;

  if (!endpoint) {
    errors.push('Missing [Peer] Endpoint (host:port).');
  } else {
    const ipv6Match = endpoint.match(/^\[([^\]]+)\]:(\d+)$/);
    if (ipv6Match) {
      host = ipv6Match[1];
      port = Number(ipv6Match[2]);
    } else {
      const lastColon = endpoint.lastIndexOf(':');
      if (lastColon === -1) {
        errors.push('Endpoint must include a port (e.g., 162.159.192.1:2408).');
      } else {
        host = endpoint.slice(0, lastColon);
        port = Number(endpoint.slice(lastColon + 1));
      }
    }
    if (host && !isValidHost(host)) errors.push(`Invalid endpoint host: ${host}`);
    if (!isValidPort(port)) errors.push(`Invalid UDP port: ${port}`);
  }

  if (mtu) {
    const m = Number(mtu);
    if (Number.isNaN(m) || m < 1280 || m > 1500) {
      warnings.push(`Unusual MTU (${mtu}). Recommended WireGuard range is 1280–1420.`);
    }
  }

  details['PrivateKey'] = redactSecret(privateKey);
  details['PublicKey'] = redactSecret(publicKey);
  if (address) details['Address'] = address;
  if (dns) details['DNS'] = dns;
  if (mtu) details['MTU'] = mtu;
  if (allowedIps) details['AllowedIPs'] = allowedIps;

  return {
    valid: errors.length === 0,
    protocol: 'wireguard',
    name: host ? `WireGuard (${host})` : 'WireGuard Tunnel',
    host,
    port,
    transport: 'UDP',
    tls: false,
    warnings,
    errors,
    details,
    redactedSummary: `wireguard://${host || 'unknown'}:${port} (PrivateKey=${redactSecret(privateKey)})`,
  };
}

export function parseProxyUri(input: string): ParsedConfigResult {
  const raw = input.trim();
  if (!raw) {
    return {
      valid: false,
      protocol: null,
      name: '',
      host: '',
      port: 0,
      transport: 'TCP',
      tls: false,
      warnings: [],
      errors: ['Configuration input is empty.'],
      details: {},
      redactedSummary: '',
    };
  }

  if (raw.includes('[Interface]') || raw.includes('[Peer]')) {
    return parseWireGuardConfig(raw);
  }

  const lower = raw.toLowerCase();

  // VMess (base64 JSON)
  if (lower.startsWith('vmess://')) {
    const errors: string[] = [];
    const warnings: string[] = [];
    const payload = raw.slice('vmess://'.length).trim();
    try {
      const decoded = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
      const json = JSON.parse(decoded) as Record<string, string | number>;
      const host = String(json.add || '');
      const port = Number(json.port || 0);
      const id = String(json.id || '');
      const net = String(json.net || 'tcp');
      const tls = String(json.tls || '').toLowerCase() === 'tls';
      const name = String(json.ps || `VMess (${host})`);

      if (!isValidHost(host)) errors.push(`Invalid VMess server address: ${host || 'missing'}`);
      if (!isValidPort(port)) errors.push(`Invalid VMess port: ${port}`);
      if (!id) errors.push('Missing VMess UUID (id).');
      if (!tls) warnings.push('TLS is disabled on this VMess profile.');

      return {
        valid: errors.length === 0,
        protocol: 'vmess',
        name,
        host,
        port,
        transport: mapTransport(net, tls ? 'tls' : ''),
        tls,
        warnings,
        errors,
        details: {
          UUID: redactSecret(id),
          Network: net,
          Security: tls ? 'TLS' : 'None',
          SNI: String(json.sni || json.host || host),
        },
        redactedSummary: `vmess://${redactSecret(id)}@${host}:${port}?net=${net}&tls=${tls ? 'tls' : 'none'}`,
      };
    } catch {
      return {
        valid: false,
        protocol: 'vmess',
        name: 'Invalid VMess',
        host: '',
        port: 0,
        transport: 'TCP',
        tls: false,
        warnings: [],
        errors: ['Failed to decode VMess Base64 JSON payload.'],
        details: {},
        redactedSummary: 'vmess://[invalid-payload]',
      };
    }
  }

  // VLESS, Trojan, Shadowsocks, SOCKS5 URI parsing
  const supportedSchemes: Record<string, VpnProtocol> = {
    'vless://': 'vless',
    'trojan://': 'trojan',
    'ss://': 'shadowsocks',
    'socks5://': 'socks5',
    'socks://': 'socks5',
  };

  const matchedScheme = Object.keys(supportedSchemes).find((s) => lower.startsWith(s));
  if (!matchedScheme) {
    return {
      valid: false,
      protocol: null,
      name: '',
      host: '',
      port: 0,
      transport: 'TCP',
      tls: false,
      warnings: [],
      errors: [
        'Unsupported format. Provide a WireGuard INI config or a vless://, vmess://, trojan://, ss://, or socks5:// URI.',
      ],
      details: {},
      redactedSummary: '',
    };
  }

  const protocol = supportedSchemes[matchedScheme];
  const errors: string[] = [];
  const warnings: string[] = [];

  try {
    // Handle Shadowsocks legacy base64 userinfo@host:port
    let normalizedUri = raw;
    if (protocol === 'shadowsocks' && !raw.includes('@')) {
      const hashIdx = raw.indexOf('#');
      const basePart = hashIdx >= 0 ? raw.slice(5, hashIdx) : raw.slice(5);
      const frag = hashIdx >= 0 ? raw.slice(hashIdx) : '';
      const decoded = atob(basePart.replace(/-/g, '+').replace(/_/g, '/'));
      normalizedUri = `ss://${decoded}${frag}`;
    }

    const url = new URL(normalizedUri.replace(/^ss:\/\//i, 'http://').replace(/^(vless|trojan|socks5|socks):\/\//i, 'http://'));
    const host = url.hostname.replace(/^\[|\]$/g, '');
    const port = Number(url.port || (protocol === 'socks5' ? 1080 : 443));
    const secret = decodeURIComponent(url.username || '');
    const name = url.hash ? decodeURIComponent(url.hash.slice(1)) : `${protocol.toUpperCase()} (${host})`;
    const security = url.searchParams.get('security') || (protocol === 'trojan' ? 'tls' : '');
    const type = url.searchParams.get('type') || 'tcp';
    const sni = url.searchParams.get('sni') || '';
    const pbk = url.searchParams.get('pbk') || '';

    if (!isValidHost(host)) errors.push(`Invalid host address: ${host || 'missing'}`);
    if (!isValidPort(port)) errors.push(`Invalid port: ${port}`);

    if (protocol === 'vless') {
      if (!/^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/.test(secret)) {
        errors.push('VLESS requires a valid RFC 4122 UUID.');
      }
      if (security.toLowerCase() === 'reality' && !pbk) {
        errors.push('VLESS REALITY requires a public key parameter (pbk).');
      }
      if (!security || security === 'none') {
        warnings.push('VLESS encryption/TLS is set to none; transport traffic is unencrypted.');
      }
    } else if (protocol === 'trojan') {
      if (!secret) errors.push('Trojan requires a password credential.');
    } else if (protocol === 'shadowsocks') {
      if (!secret) errors.push('Shadowsocks requires cipher/password userinfo.');
    }

    const tls = security.toLowerCase() === 'tls' || security.toLowerCase() === 'reality' || protocol === 'trojan';
    const transport = mapTransport(type, security);

    const details: Record<string, string> = {
      Credential: redactSecret(secret),
      Transport: transport,
      Security: security ? security.toUpperCase() : tls ? 'TLS' : 'None',
    };
    if (sni) details['SNI'] = sni;
    if (pbk) details['REALITY Key'] = redactSecret(pbk);
    const path = url.searchParams.get('path') || url.searchParams.get('serviceName');
    if (path) details['Path / Service'] = path;

    return {
      valid: errors.length === 0,
      protocol,
      name,
      host,
      port,
      transport,
      tls,
      warnings,
      errors,
      details,
      redactedSummary: `${protocol}://${redactSecret(secret)}@${host}:${port}?type=${type}&security=${security || 'none'}`,
    };
  } catch {
    return {
      valid: false,
      protocol,
      name: `Invalid ${protocol.toUpperCase()}`,
      host: '',
      port: 0,
      transport: 'TCP',
      tls: false,
      warnings: [],
      errors: [`Malformed ${protocol.toUpperCase()} URI structure.`],
      details: {},
      redactedSummary: `${protocol}://[malformed]`,
    };
  }
}
