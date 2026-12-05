export type Language = 'en' | 'fa';
export type ThemeMode = 'dark' | 'light';

export type MainTab = 'home' | 'vpn' | 'scanner' | 'tools' | 'profile';

export type VpnProtocol =
  | 'wireguard'
  | 'warp'
  | 'warp_masque'
  | 'tor'
  | 'psiphon'
  | 'vless'
  | 'vmess'
  | 'trojan'
  | 'shadowsocks'
  | 'socks5';

export type TransportType =
  | 'TCP'
  | 'UDP'
  | 'WebSocket'
  | 'gRPC'
  | 'HTTPUpgrade'
  | 'XHTTP'
  | 'TLS'
  | 'REALITY'
  | 'mKCP'
  | 'QUIC';

export type ConnectionStatus =
  | 'idle'
  | 'connecting'
  | 'connected'
  | 'reconnecting'
  | 'disconnecting'
  | 'disconnected'
  | 'error';

export interface ServerProfile {
  id: string;
  name: string;
  protocol: VpnProtocol;
  host: string;
  port: number;
  country: string;
  countryCode: string;
  transport: TransportType;
  tls: boolean;
  latencyMs: number;
  packetLossPct: number;
  throughputMbps: number;
  handshakeVerified: boolean;
  tunnelEstablished: boolean;
  lastTestedAt: string;
  rawRedactedConfig?: string;
  source: 'built-in' | 'imported' | 'scanner';
}

export interface ConnectionHistoryEntry {
  id: string;
  serverName: string;
  protocol: VpnProtocol;
  egressIp: string;
  startedAt: string;
  durationSec: number;
  bytesDown: number;
  bytesUp: number;
  avgPingMs: number;
  outcome: 'completed' | 'reconnected' | 'error';
}

export type ScannerProfileType =
  | 'consumer_warp'
  | 'cf_one_wireguard'
  | 'cf_one_masque';

export type IpFamily = 'ipv4' | 'ipv6' | 'all';

export interface EndpointScoreBreakdown {
  latencyPoints: number;
  jitterPoints: number;
  lossPoints: number;
  verificationPoints: number;
  stabilityPoints: number;
  total: number;
}

export interface ScannedEndpoint {
  id: string;
  ip: string;
  port: number;
  ipVersion: 'ipv4' | 'ipv6';
  profile: ScannerProfileType;
  protocol: 'WARP' | 'WireGuard' | 'MASQUE';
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
  status: 'Verified Tunnel' | 'Reachable Only' | 'Degraded' | 'Failed';
  score: number;
  breakdown: EndpointScoreBreakdown;
  probeSource: 'live-server' | 'diagnostic-engine';
  testedAt: string;
}

export type TorChainMode =
  | 'mode_a_standard_tor'
  | 'mode_b_tor_static_egress'
  | 'mode_c_dedicated_static'
  | 'mode_d_custom_chain';

export type UpstreamProxyType =
  | 'SOCKS5'
  | 'HTTP CONNECT'
  | 'HTTPS CONNECT'
  | 'Authenticated SOCKS5';

export interface StaticProxyConfig {
  id: string;
  name: string;
  provider: string;
  type: UpstreamProxyType;
  host: string;
  port: number;
  username: string;
  hasPassword: boolean;
  passwordCipher?: string;
  egressIp: string;
  ipVersion: 'ipv4' | 'ipv6';
  country: string;
  asn: string;
  lastVerifiedAt: string;
  availabilityPct: number;
  latencyMs: number;
  ipConsistent: boolean;
  reachableViaTor: boolean;
  status: 'verified' | 'untested' | 'unreachable';
}

export interface TorChainSettings {
  mode: TorChainMode;
  bridgeType: 'none' | 'obfs4' | 'snowflake' | 'meek-azure' | 'webtunnel';
  activeProxyId: string | null;
  localProxyAddress: string;
  dnsRouting: 'tor_remote' | 'proxy_remote' | 'doh_over_chain';
  timeoutMs: number;
  failClosed: boolean;
  failoverEnabled: boolean;
  isolateByApp: boolean;
  selectedApps: string[];
}

export interface ProxyIpIntelligenceReport {
  ip: string;
  ipv6: string | null;
  asn: string;
  isp: string;
  country: string;
  region: string;
  city: string;
  classification: 'Residential' | 'Datacenter' | 'Mobile' | 'Anycast / CDN' | 'Tor Exit';
  reverseDns: string;
  reputationStatus: 'Clean' | 'Caution' | 'Flagged';
  blacklistsListed: number;
  blacklistsChecked: number;
  dnsConsistent: boolean;
  tlsReachable: boolean;
  latencyMs: number;
  packetLossPct: number;
  cleanIpScore: number;
  aiCompatibility: {
    status: 'Likely Compatible' | 'Mixed / Verification Possible' | 'Frequently Restricted';
    notes: string;
  };
  checkedAt: string;
  source: 'live-network' | 'diagnostic-fallback';
}

export interface AppSettings {
  language: Language;
  theme: ThemeMode;
  notifications: boolean;
  haptics: boolean;
  soundEffects: boolean;
  animationIntensity: 'full' | 'balanced' | 'reduced';
  launchToWelcome: boolean;
  // VPN
  autoReconnect: boolean;
  killSwitch: boolean;
  enableIpv4: boolean;
  enableIpv6: boolean;
  customDns: string;
  mtu: number;
  splitTunneling: boolean;
  perAppRouting: string[];
  networkSwitching: boolean;
  // Scanner
  scannerConcurrency: number;
  scannerTimeoutMs: number;
  scannerRetries: number;
  scannerMaxEndpoints: number;
  scannerRetentionDays: number;
  // Privacy
  redactedDiagnostics: boolean;
  keystoreEncryption: boolean;
}
