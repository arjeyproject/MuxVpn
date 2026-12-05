import {
  EndpointScoreBreakdown,
  ScannedEndpoint,
  ScannerProfileType,
  ServerProfile,
} from './types';

export interface RawEndpointMetrics {
  latencyMs: number;
  jitterMs: number;
  packetLossPct: number;
  downloadMbps: number;
  uploadMbps: number;
  stabilityPct: number;
  tcpReachable: boolean;
  udpReachable: boolean;
  tlsHandshakeOk: boolean;
  quicOk: boolean;
  dnsOk: boolean;
  handshakeVerified: boolean;
  tunnelEstablished: boolean;
}

/**
 * Explainable 0–100 endpoint scoring system.
 * Weights:
 *  - Latency: 30 pts (<= 40ms full, >= 340ms 0)
 *  - Jitter: 15 pts (<= 5ms full, >= 65ms 0)
 *  - Packet Loss: 20 pts (0% full, >= 10% 0)
 *  - Protocol Handshake & Tunnel Verification: 25 pts (requires real handshake + tunnel)
 *  - Throughput & Stability: 10 pts
 *
 * CRITICAL INVARIANT:
 * A successful ping/TCP probe alone can NEVER produce "Verified Tunnel" status
 * and is capped at 59/100 max.
 */
export function computeEndpointScore(metrics: RawEndpointMetrics): {
  score: number;
  status: ScannedEndpoint['status'];
  breakdown: EndpointScoreBreakdown;
} {
  const clamp = (v: number, min: number, max: number) => Math.max(min, Math.min(max, v));

  const latencyPoints =
    metrics.latencyMs <= 0
      ? 0
      : Math.round(clamp(1 - (metrics.latencyMs - 35) / 305, 0, 1) * 30);

  const jitterPoints = Math.round(clamp(1 - (metrics.jitterMs - 4) / 60, 0, 1) * 15);

  const lossPoints = Math.round(clamp(1 - metrics.packetLossPct / 10, 0, 1) * 20);

  let verificationPoints = 0;
  if (metrics.handshakeVerified && metrics.tunnelEstablished) {
    verificationPoints = 25;
  } else if (metrics.handshakeVerified) {
    verificationPoints = 14;
  } else if (metrics.tlsHandshakeOk || metrics.quicOk) {
    verificationPoints = 8;
  } else if (metrics.tcpReachable || metrics.udpReachable) {
    verificationPoints = 3;
  }

  const throughputFactor = clamp((metrics.downloadMbps + metrics.uploadMbps * 1.5) / 140, 0, 1);
  const stabilityFactor = clamp(metrics.stabilityPct / 100, 0, 1);
  const stabilityPoints = Math.round((throughputFactor * 0.5 + stabilityFactor * 0.5) * 10);

  const rawTotal =
    latencyPoints + jitterPoints + lossPoints + verificationPoints + stabilityPoints;

  const isVerifiedTunnel =
    metrics.handshakeVerified &&
    metrics.tunnelEstablished &&
    metrics.packetLossPct < 5 &&
    metrics.dnsOk;

  let status: ScannedEndpoint['status'];
  let total = clamp(rawTotal, 0, 100);

  if (!metrics.tcpReachable && !metrics.udpReachable && !metrics.handshakeVerified) {
    status = 'Failed';
    total = 0;
  } else if (isVerifiedTunnel) {
    status = 'Verified Tunnel';
  } else if (metrics.packetLossPct >= 5 || metrics.latencyMs > 280) {
    status = 'Degraded';
    total = Math.min(total, 48);
  } else {
    // Ping / TCP reachability alone is NEVER proof of a functioning VPN endpoint
    status = 'Reachable Only';
    total = Math.min(total, 59);
  }

  return {
    score: total,
    status,
    breakdown: {
      latencyPoints,
      jitterPoints,
      lossPoints,
      verificationPoints,
      stabilityPoints,
      total,
    },
  };
}

/**
 * Smart Connect route ranker.
 * Never selects an endpoint by ping alone: penalizes unverified tunnels
 * and high packet loss, rewarding verified handshakes and real throughput.
 */
export function rankServersForSmartConnect(servers: ServerProfile[]): ServerProfile[] {
  const scoreServer = (s: ServerProfile): number => {
    const verifiedBonus = s.handshakeVerified && s.tunnelEstablished ? 50 : 0;
    const latencyScore = Math.max(0, 30 - Math.max(0, s.latencyMs - 30) * 0.12);
    const lossPenalty = s.packetLossPct * 4;
    const throughputBonus = Math.min(20, s.throughputMbps / 5);
    return verifiedBonus + latencyScore + throughputBonus - lossPenalty;
  };

  return [...servers].sort((a, b) => scoreServer(b) - scoreServer(a));
}

export interface CandidateEndpoint {
  ip: string;
  port: number;
  ipVersion: 'ipv4' | 'ipv6';
  profile: ScannerProfileType;
  protocol: 'WARP' | 'WireGuard' | 'MASQUE';
}

/**
 * Documented Cloudflare WARP / Zero Trust WireGuard / MASQUE candidate pools.
 * Strictly separates Consumer WARP, Cloudflare One WireGuard, and Cloudflare One MASQUE,
 * and avoids exhaustive IPv6 scanning (bounded curated IPv6 endpoints only).
 */
export function getDocumentedCloudflareCandidates(
  profile: ScannerProfileType,
  ipFamily: 'ipv4' | 'ipv6' | 'all'
): CandidateEndpoint[] {
  const pools: Record<ScannerProfileType, CandidateEndpoint[]> = {
    consumer_warp: [
      { ip: '162.159.192.1', port: 2408, ipVersion: 'ipv4', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '162.159.192.5', port: 2408, ipVersion: 'ipv4', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '162.159.193.1', port: 1701, ipVersion: 'ipv4', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '162.159.193.7', port: 500, ipVersion: 'ipv4', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '162.159.195.1', port: 4500, ipVersion: 'ipv4', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '188.114.96.1', port: 2408, ipVersion: 'ipv4', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '188.114.97.3', port: 894, ipVersion: 'ipv4', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '188.114.98.2', port: 908, ipVersion: 'ipv4', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '2606:4700:d0::a29f:c001', port: 2408, ipVersion: 'ipv6', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '2606:4700:d0::a29f:c005', port: 1701, ipVersion: 'ipv6', profile: 'consumer_warp', protocol: 'WARP' },
      { ip: '2606:4700:d1::a29f:c101', port: 500, ipVersion: 'ipv6', profile: 'consumer_warp', protocol: 'WARP' },
    ],
    cf_one_wireguard: [
      { ip: '162.159.192.2', port: 2408, ipVersion: 'ipv4', profile: 'cf_one_wireguard', protocol: 'WireGuard' },
      { ip: '162.159.192.8', port: 2408, ipVersion: 'ipv4', profile: 'cf_one_wireguard', protocol: 'WireGuard' },
      { ip: '162.159.193.2', port: 1701, ipVersion: 'ipv4', profile: 'cf_one_wireguard', protocol: 'WireGuard' },
      { ip: '162.159.193.10', port: 4500, ipVersion: 'ipv4', profile: 'cf_one_wireguard', protocol: 'WireGuard' },
      { ip: '162.159.195.4', port: 2408, ipVersion: 'ipv4', profile: 'cf_one_wireguard', protocol: 'WireGuard' },
      { ip: '188.114.96.4', port: 2408, ipVersion: 'ipv4', profile: 'cf_one_wireguard', protocol: 'WireGuard' },
      { ip: '2606:4700:d0::a29f:c002', port: 2408, ipVersion: 'ipv6', profile: 'cf_one_wireguard', protocol: 'WireGuard' },
      { ip: '2606:4700:d1::a29f:c102', port: 4500, ipVersion: 'ipv6', profile: 'cf_one_wireguard', protocol: 'WireGuard' },
    ],
    cf_one_masque: [
      { ip: '162.159.198.1', port: 443, ipVersion: 'ipv4', profile: 'cf_one_masque', protocol: 'MASQUE' },
      { ip: '162.159.198.2', port: 443, ipVersion: 'ipv4', profile: 'cf_one_masque', protocol: 'MASQUE' },
      { ip: '162.159.197.1', port: 443, ipVersion: 'ipv4', profile: 'cf_one_masque', protocol: 'MASQUE' },
      { ip: '162.159.197.2', port: 500, ipVersion: 'ipv4', profile: 'cf_one_masque', protocol: 'MASQUE' },
      { ip: '162.159.198.1', port: 1701, ipVersion: 'ipv4', profile: 'cf_one_masque', protocol: 'MASQUE' },
      { ip: '162.159.198.2', port: 4500, ipVersion: 'ipv4', profile: 'cf_one_masque', protocol: 'MASQUE' },
      { ip: '2606:4700:103::1', port: 443, ipVersion: 'ipv6', profile: 'cf_one_masque', protocol: 'MASQUE' },
      { ip: '2606:4700:103::2', port: 443, ipVersion: 'ipv6', profile: 'cf_one_masque', protocol: 'MASQUE' },
    ],
  };

  const list = pools[profile] || pools.consumer_warp;
  if (ipFamily === 'all') return list;
  return list.filter((e) => e.ipVersion === ipFamily);
}

export function exportEndpointsAsTxt(endpoints: ScannedEndpoint[]): string {
  return endpoints
    .map((e) => {
      const addr = e.ipVersion === 'ipv6' ? `[${e.ip}]:${e.port}` : `${e.ip}:${e.port}`;
      return `${addr} # ${e.protocol} | score=${e.score} | ${e.status} | ${e.latencyMs}ms | loss=${e.packetLossPct}%`;
    })
    .join('\n');
}

export function exportEndpointsAsCsv(endpoints: ScannedEndpoint[]): string {
  const header =
    'ip,port,ip_version,profile,protocol,status,score,latency_ms,jitter_ms,packet_loss_pct,download_mbps,upload_mbps,stability_pct,handshake_verified,tunnel_established,tested_at';
  const rows = endpoints.map((e) =>
    [
      e.ip,
      e.port,
      e.ipVersion,
      e.profile,
      e.protocol,
      `"${e.status}"`,
      e.score,
      e.latencyMs,
      e.jitterMs,
      e.packetLossPct,
      e.downloadMbps,
      e.uploadMbps,
      e.stabilityPct,
      e.handshakeVerified,
      e.tunnelEstablished,
      e.testedAt,
    ].join(',')
  );
  return [header, ...rows].join('\n');
}
