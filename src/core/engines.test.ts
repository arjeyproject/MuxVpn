import test from 'node:test';
import assert from 'node:assert/strict';
import {
  isValidIpv4,
  isValidIpv6,
  parseProxyUri,
  parseWireGuardConfig,
} from './configParser';
import {
  computeEndpointScore,
  exportEndpointsAsCsv,
  exportEndpointsAsTxt,
  getDocumentedCloudflareCandidates,
  rankServersForSmartConnect,
} from './endpointScoring';
import {
  INITIAL_CONNECTION_STATE,
  transitionConnectionState,
  validateTorProxyChain,
} from './vpnStateMachine';
import { decryptBackupPayload, encryptBackupPayload } from './cryptoBackup';
import {
  isAllowedDiagnosticHost,
  isPrivateOrReservedIp,
  sanitizeDiagnosticLog,
} from './networkSecurity';
import { INITIAL_SERVERS, INITIAL_STATIC_PROXIES, INITIAL_TOR_CHAIN_SETTINGS } from './seedData';

test('IPv4 and IPv6 validation handles valid and malformed addresses', () => {
  assert.equal(isValidIpv4('162.159.192.1'), true);
  assert.equal(isValidIpv4('256.1.1.1'), false);
  assert.equal(isValidIpv4('01.2.3.4'), false);
  assert.equal(isValidIpv6('2606:4700:d0::a29f:c001'), true);
  assert.equal(isValidIpv6('[2606:4700:103::1]'), true);
  assert.equal(isValidIpv6('2606::4700::1'), false);
});

test('SSRF & private-network validator blocks loopback, RFC1918, and cloud metadata IPs', () => {
  assert.equal(isPrivateOrReservedIp('127.0.0.1'), true);
  assert.equal(isPrivateOrReservedIp('169.254.169.254'), true);
  assert.equal(isPrivateOrReservedIp('10.0.0.5'), true);
  assert.equal(isPrivateOrReservedIp('192.168.1.1'), true);
  assert.equal(isPrivateOrReservedIp('172.16.0.1'), true);
  assert.equal(isPrivateOrReservedIp('::1'), true);
  assert.equal(isPrivateOrReservedIp('::ffff:127.0.0.1'), true);
  assert.equal(isPrivateOrReservedIp('1.1.1.1'), false);
  assert.equal(isPrivateOrReservedIp('162.159.192.1'), false);
  assert.equal(isAllowedDiagnosticHost('localhost'), false);
  assert.equal(isAllowedDiagnosticHost('metadata.google.internal'), false);
  assert.equal(isAllowedDiagnosticHost('cloudflare.com'), true);
});

test('Configuration parser validates WireGuard, VLESS REALITY, VMess, Trojan, Shadowsocks and redacts secrets', () => {
  const wg = parseWireGuardConfig(`
    [Interface]
    PrivateKey = c2VjcmV0S2V5MTIzNDU2Nzg5MDEyMzQ1Njc4OTAxMjM=
    Address = 172.16.0.2/32
    DNS = 1.1.1.1
    MTU = 1280

    [Peer]
    PublicKey = bm90QVNlY3JldFB1YmxpY0tleTEyMzQ1Njc4OTAxMjM=
    Endpoint = 162.159.192.1:2408
    AllowedIPs = 0.0.0.0/0, ::/0
  `);
  assert.equal(wg.valid, true);
  assert.equal(wg.protocol, 'wireguard');
  assert.equal(wg.host, '162.159.192.1');
  assert.equal(wg.port, 2408);
  assert.ok(!wg.redactedSummary.includes('c2VjcmV0S2V5MTIzNDU2Nzg5MDEyMzQ1Njc4OTAxMjM='));

  const vless = parseProxyUri(
    'vless://550e8400-e29b-41d4-a716-446655440000@edge.example.com:443?security=reality&type=grpc&pbk=publicKey123456&sni=www.cloudflare.com#Zurich%20Reality'
  );
  assert.equal(vless.valid, true);
  assert.equal(vless.protocol, 'vless');
  assert.equal(vless.transport, 'REALITY');
  assert.equal(vless.name, 'Zurich Reality');

  const vlessNoPbk = parseProxyUri(
    'vless://550e8400-e29b-41d4-a716-446655440000@edge.example.com:443?security=reality&type=tcp'
  );
  assert.equal(vlessNoPbk.valid, false);
  assert.ok(vlessNoPbk.errors.some((e) => e.includes('pbk')));

  const vmessJson = Buffer.from(
    JSON.stringify({ v: '2', ps: 'SG WS', add: 'sg.example.com', port: '443', id: 'uuid-1234', net: 'ws', tls: 'tls' })
  ).toString('base64');
  const vmess = parseProxyUri(`vmess://${vmessJson}`);
  assert.equal(vmess.valid, true);
  assert.equal(vmess.protocol, 'vmess');
  assert.equal(vmess.transport, 'WebSocket');

  const trojan = parseProxyUri('trojan://strongPass123@at.example.com:443?type=grpc&sni=at.example.com#Vienna');
  assert.equal(trojan.valid, true);
  assert.equal(trojan.protocol, 'trojan');
  assert.equal(trojan.transport, 'gRPC');

  const ss = parseProxyUri('ss://aes-256-gcm:mySecretPass@se.example.com:8443#Stockholm');
  assert.equal(ss.valid, true);
  assert.equal(ss.protocol, 'shadowsocks');
});

test('Endpoint scoring enforces Verified Tunnel invariant (ping alone never grants Verified Tunnel)', () => {
  const pingOnly = computeEndpointScore({
    latencyMs: 22,
    jitterMs: 2,
    packetLossPct: 0,
    downloadMbps: 0,
    uploadMbps: 0,
    stabilityPct: 95,
    tcpReachable: true,
    udpReachable: false,
    tlsHandshakeOk: false,
    quicOk: false,
    dnsOk: true,
    handshakeVerified: false,
    tunnelEstablished: false,
  });
  assert.equal(pingOnly.status, 'Reachable Only');
  assert.ok(pingOnly.score <= 59, `Expected ping-only score <= 59, got ${pingOnly.score}`);

  const verified = computeEndpointScore({
    latencyMs: 36,
    jitterMs: 4,
    packetLossPct: 0,
    downloadMbps: 165,
    uploadMbps: 58,
    stabilityPct: 99,
    tcpReachable: true,
    udpReachable: true,
    tlsHandshakeOk: true,
    quicOk: true,
    dnsOk: true,
    handshakeVerified: true,
    tunnelEstablished: true,
  });
  assert.equal(verified.status, 'Verified Tunnel');
  assert.ok(verified.score >= 90);
});

test('Cloudflare candidate pools stay separated by profile and avoid exhaustive IPv6 scanning', () => {
  const warpV6 = getDocumentedCloudflareCandidates('consumer_warp', 'ipv6');
  const masqueV4 = getDocumentedCloudflareCandidates('cf_one_masque', 'ipv4');
  assert.ok(warpV6.length > 0 && warpV6.length <= 16);
  assert.ok(warpV6.every((c) => c.ipVersion === 'ipv6' && c.protocol === 'WARP'));
  assert.ok(masqueV4.every((c) => c.ipVersion === 'ipv4' && c.protocol === 'MASQUE'));
});

test('Smart Connect ranks verified tunnels ahead of unverified low-ping endpoints', () => {
  const ranked = rankServersForSmartConnect([
    {
      ...INITIAL_SERVERS[0],
      id: 'unverified-fast-ping',
      latencyMs: 12,
      handshakeVerified: false,
      tunnelEstablished: false,
    },
    {
      ...INITIAL_SERVERS[1],
      id: 'verified-warp',
      latencyMs: 45,
      handshakeVerified: true,
      tunnelEstablished: true,
    },
  ]);
  assert.equal(ranked[0].id, 'verified-warp');
});

test('VPN Connection State Machine forbids entering Connected without handshake completion', () => {
  let state = transitionConnectionState(INITIAL_CONNECTION_STATE, 'CONNECT', { killSwitchEnabled: true });
  assert.equal(state.status, 'connecting');
  assert.equal(state.killSwitchEngaged, true);

  // Premature tunnel established without handshake must fail safely
  const premature = transitionConnectionState(state, 'TUNNEL_ESTABLISHED', { killSwitchEnabled: true });
  assert.equal(premature.status, 'error');

  state = transitionConnectionState(state, 'HANDSHAKE_OK');
  state = transitionConnectionState(state, 'TUNNEL_ESTABLISHED');
  assert.equal(state.status, 'connected');
  assert.equal(state.tunnelEstablished, true);

  state = transitionConnectionState(state, 'NETWORK_DROP', { killSwitchEnabled: true });
  assert.equal(state.status, 'reconnecting');
  assert.equal(state.killSwitchEngaged, true);

  state = transitionConnectionState(state, 'RECONNECT_OK');
  assert.equal(state.status, 'connected');

  state = transitionConnectionState(state, 'EMERGENCY_STOP');
  assert.equal(state.status, 'disconnected');
  assert.equal(state.killSwitchEngaged, true);
});

test('Tor Proxy Chain validator enforces upstream proxy requirement and fail-closed warnings', () => {
  const modeBValid = validateTorProxyChain(INITIAL_TOR_CHAIN_SETTINGS, INITIAL_STATIC_PROXIES[0]);
  assert.equal(modeBValid.valid, true);
  assert.equal(modeBValid.staticEgressSupported, true);
  assert.ok(modeBValid.hops.some((h) => h.label === 'TOR CIRCUIT'));
  assert.ok(modeBValid.hops.some((h) => h.label === 'AUTHORIZED STATIC PROXY'));

  const modeBMissingProxy = validateTorProxyChain(INITIAL_TOR_CHAIN_SETTINGS, null);
  assert.equal(modeBMissingProxy.valid, false);

  const modeA = validateTorProxyChain({ ...INITIAL_TOR_CHAIN_SETTINGS, mode: 'mode_a_standard_tor', failClosed: false }, null);
  assert.equal(modeA.valid, true);
  assert.equal(modeA.staticEgressSupported, false);
  assert.ok(modeA.warnings.length >= 2);
});

test('AES-256-GCM configuration backup encrypts, decrypts, and rejects wrong passphrase', async () => {
  const payload = JSON.stringify({ protocol: 'wireguard', host: '162.159.192.1' });
  const envelope = await encryptBackupPayload(payload, 'CyberMuxStrongPass2026!');
  assert.equal(envelope.cipher, 'AES-256-GCM');
  assert.ok(!envelope.ciphertextB64.includes('162.159.192.1'));

  const recovered = await decryptBackupPayload(envelope, 'CyberMuxStrongPass2026!');
  assert.equal(recovered, payload);

  await assert.rejects(() => decryptBackupPayload(envelope, 'WrongPassphrase123!'));
});

test('Diagnostic log sanitizer strips secrets and exporters format TXT/CSV', () => {
  const safe = sanitizeDiagnosticLog('PrivateKey = superSecretKey123 socks5://user:topsecret@1.2.3.4:1080');
  assert.ok(!safe.includes('superSecretKey123'));
  assert.ok(!safe.includes('topsecret'));

  const txt = exportEndpointsAsTxt([]);
  assert.equal(txt, '');
  const csv = exportEndpointsAsCsv([]);
  assert.ok(csv.startsWith('ip,port,ip_version,profile'));
});
