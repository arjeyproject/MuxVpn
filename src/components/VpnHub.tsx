import React, { useMemo, useState } from 'react';
import {
  CheckCircle2,
  ClipboardPaste,
  FileUp,
  Plus,
  QrCode,
  Search,
  ShieldAlert,
  Trash2,
} from 'lucide-react';
import {
  ConnectionHistoryEntry,
  Language,
  ServerProfile,
  VpnProtocol,
} from '../core/types';
import { parseProxyUri } from '../core/configParser';
import { t } from '../core/i18n';

interface VpnHubProps {
  language: Language;
  servers: ServerProfile[];
  activeServerId: string;
  history: ConnectionHistoryEntry[];
  onSelectServer: (id: string) => void;
  onAddServer: (server: ServerProfile) => void;
  onDeleteServer: (id: string) => void;
  onTestServer: (id: string) => Promise<void>;
}

const PROTOCOL_CARDS: Array<{
  id: VpnProtocol;
  name: string;
  category: 'Core Protocol' | 'Xray & Proxy';
  transports: string;
  engine: string;
}> = [
  { id: 'wireguard', name: 'WireGuard', category: 'Core Protocol', transports: 'UDP · Noise_IKpsk2', engine: 'Aether Kernel / Boringtun' },
  { id: 'warp', name: 'Cloudflare WARP', category: 'Core Protocol', transports: 'UDP · WireGuard Anycast', engine: 'Cloudflare Edge Tunnel' },
  { id: 'warp_masque', name: 'Cloudflare WARP MASQUE', category: 'Core Protocol', transports: 'QUIC · HTTP/3 · TLS 1.3', engine: 'MASQUE Connect-UDP' },
  { id: 'tor', name: 'Tor Network', category: 'Core Protocol', transports: 'TLS · obfs4 · Snowflake · WebTunnel', engine: 'Rust Arti (tor-chanmgr)' },
  { id: 'psiphon', name: 'Psiphon', category: 'Core Protocol', transports: 'TLS · OSSH · Meek · Fronted', engine: 'libpsiphon.so Core' },
  { id: 'vless', name: 'VLESS', category: 'Xray & Proxy', transports: 'REALITY · TLS · XHTTP · gRPC · WS', engine: 'Xray-core v25.12.8' },
  { id: 'vmess', name: 'VMess', category: 'Xray & Proxy', transports: 'TCP · WebSocket · gRPC · HTTPUpgrade', engine: 'Xray-core v25.12.8' },
  { id: 'trojan', name: 'Trojan', category: 'Xray & Proxy', transports: 'TLS · gRPC · WebSocket · TCP', engine: 'Xray-core v25.12.8' },
  { id: 'shadowsocks', name: 'Shadowsocks', category: 'Xray & Proxy', transports: 'TCP · UDP · AEAD-2022 · mKCP', engine: 'Xray-core v25.12.8' },
  { id: 'socks5', name: 'SOCKS5', category: 'Xray & Proxy', transports: 'TCP · UDP · Authenticated', engine: 'hev-socks5-tunnel' },
];

type VpnSubTab = 'protocols' | 'servers' | 'history' | 'routing';

export const VpnHub: React.FC<VpnHubProps> = ({
  language,
  servers,
  activeServerId,
  history,
  onSelectServer,
  onAddServer,
  onDeleteServer,
  onTestServer,
}) => {
  const [subTab, setSubTab] = useState<VpnSubTab>('servers');
  const [protocolFilter, setProtocolFilter] = useState<VpnProtocol | 'all'>('all');
  const [search, setSearch] = useState('');
  const [testingId, setTestingId] = useState<string | null>(null);

  // Import panel state
  const [showImport, setShowImport] = useState(false);
  const [importText, setImportText] = useState('');
  const [importFeedback, setImportFeedback] = useState<{
    valid: boolean;
    errors: string[];
    warnings: string[];
    summary?: string;
  } | null>(null);

  // Advanced Routing rules
  const [routingRules, setRoutingRules] = useState([
    { id: 'r1', match: 'geoip:private, 10.0.0.0/8, 192.168.0.0/16', action: 'DIRECT' },
    { id: 'r2', match: 'domain:ir, geosite:category-ir', action: 'DIRECT' },
    { id: 'r3', match: 'geosite:category-ads-all', action: 'BLOCK' },
    { id: 'r4', match: '0.0.0.0/0, ::/0 (Default)', action: 'TUNNEL' },
  ]);
  const [newRuleMatch, setNewRuleMatch] = useState('');
  const [newRuleAction, setNewRuleAction] = useState<'TUNNEL' | 'DIRECT' | 'BLOCK'>('TUNNEL');

  const filteredServers = useMemo(() => {
    return servers.filter((s) => {
      if (protocolFilter !== 'all' && s.protocol !== protocolFilter) return false;
      if (search.trim()) {
        const q = search.toLowerCase();
        return (
          s.name.toLowerCase().includes(q) ||
          s.host.toLowerCase().includes(q) ||
          s.country.toLowerCase().includes(q) ||
          s.protocol.toLowerCase().includes(q)
        );
      }
      return true;
    });
  }, [servers, protocolFilter, search]);

  const handleImportSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const parsed = parseProxyUri(importText);
    setImportFeedback({
      valid: parsed.valid,
      errors: parsed.errors,
      warnings: parsed.warnings,
      summary: parsed.redactedSummary,
    });
    if (!parsed.valid || !parsed.protocol) return;

    const newServer: ServerProfile = {
      id: `imp-${Date.now()}`,
      name: parsed.name || `${parsed.protocol.toUpperCase()} (${parsed.host})`,
      protocol: parsed.protocol,
      host: parsed.host,
      port: parsed.port,
      country: 'Imported Profile',
      countryCode: 'IM',
      transport: parsed.transport,
      tls: parsed.tls,
      latencyMs: 65,
      packetLossPct: 0,
      throughputMbps: 110,
      handshakeVerified: false,
      tunnelEstablished: false,
      lastTestedAt: new Date().toISOString(),
      rawRedactedConfig: parsed.redactedSummary,
      source: 'imported',
    };
    onAddServer(newServer);
    setImportText('');
  };

  const handleFileImport = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      setImportText(String(reader.result || ''));
    };
    reader.readAsText(file);
  };

  const handleAddRule = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newRuleMatch.trim()) return;
    setRoutingRules((prev) => [
      { id: `rule-${Date.now()}`, match: newRuleMatch.trim(), action: newRuleAction },
      ...prev,
    ]);
    setNewRuleMatch('');
  };

  return (
    <div className="space-y-6">
      {/* Sub-navigation bar */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-1 rounded-xl bg-slate-100 dark:bg-[#171B26] p-1">
          {(
            [
              { id: 'servers', label: t(language, 'serverManager') },
              { id: 'protocols', label: t(language, 'protocolSelection') },
              { id: 'history', label: t(language, 'connectionHistory') },
              { id: 'routing', label: t(language, 'advancedRouting') },
            ] as const
          ).map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setSubTab(tab.id)}
              className={`min-h-[38px] rounded-lg px-4 py-1.5 text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${
                subTab === tab.id
                  ? 'bg-white dark:bg-[#11141C] text-slate-900 dark:text-white shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <button
          type="button"
          onClick={() => setShowImport((v) => !v)}
          className="inline-flex min-h-[40px] items-center gap-2 rounded-xl bg-[#FF6A1A] px-4 py-2 text-xs font-semibold text-white hover:bg-[#ff7d38] cursor-pointer whitespace-nowrap"
        >
          <Plus className="h-4 w-4" />
          <span>{t(language, 'importConfig')}</span>
        </button>
      </div>

      {/* Configuration Importer Panel (URL / WireGuard INI / File / Clipboard / QR Text) */}
      {showImport && (
        <section className="rounded-2xl border border-slate-200 dark:border-white/10 bg-white dark:bg-[#11141C] p-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h3 className="font-display text-base font-semibold text-slate-900 dark:text-white">
                Import &amp; Validate Configuration
              </h3>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Supports WireGuard INI, VLESS (TLS/REALITY), VMess, Trojan, Shadowsocks, and SOCKS5 URIs.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() =>
                  setImportText(
                    'vless://550e8400-e29b-41d4-a716-446655440000@edge.cloudflare.com:443?security=reality&type=grpc&pbk=MuxPublicKeyExample98765&sni=www.cloudflare.com#Imported%20VLESS%20REALITY'
                  )
                }
                className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg border border-slate-200 dark:border-white/10 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer"
              >
                <QrCode className="h-3.5 w-3.5" />
                <span>Load Sample VLESS</span>
              </button>
              <button
                type="button"
                onClick={async () => {
                  try {
                    const clip = await navigator.clipboard.readText();
                    if (clip) setImportText(clip);
                  } catch {
                    // Clipboard permission not granted
                  }
                }}
                className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg border border-slate-200 dark:border-white/10 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer"
              >
                <ClipboardPaste className="h-3.5 w-3.5" />
                <span>Paste Clipboard</span>
              </button>
              <label className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg border border-slate-200 dark:border-white/10 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer">
                <FileUp className="h-3.5 w-3.5" />
                <span>File (.conf/.txt)</span>
                <input type="file" accept=".conf,.txt,.json" onChange={handleFileImport} className="sr-only" />
              </label>
            </div>
          </div>

          <form onSubmit={handleImportSubmit} className="mt-4 space-y-3">
            <label htmlFor="vpn-import-textarea" className="sr-only">
              Paste WireGuard or proxy URI configuration
            </label>
            <textarea
              id="vpn-import-textarea"
              rows={4}
              value={importText}
              onChange={(e) => setImportText(e.target.value)}
              placeholder="Paste vless://, vmess://, trojan://, ss://, socks5:// URI or WireGuard [Interface]/[Peer] config..."
              className="w-full rounded-xl border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] p-3 font-mono text-xs text-slate-900 dark:text-slate-100 focus:border-[#2D8CFF] focus:outline-none"
            />

            {importFeedback && (
              <div className="rounded-xl border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#171B26] p-3 text-xs space-y-1">
                {importFeedback.valid ? (
                  <p className="flex items-center gap-1.5 font-semibold text-emerald-600 dark:text-emerald-400">
                    <CheckCircle2 className="h-4 w-4" />
                    <span>Validated and added to Server Manager (redacted: {importFeedback.summary})</span>
                  </p>
                ) : (
                  importFeedback.errors.map((err, i) => (
                    <p key={i} className="flex items-center gap-1.5 font-medium text-rose-600 dark:text-rose-400">
                      <ShieldAlert className="h-4 w-4 shrink-0" />
                      <span>{err}</span>
                    </p>
                  ))
                )}
                {importFeedback.warnings.map((w, i) => (
                  <p key={i} className="text-amber-600 dark:text-amber-400">
                    Warning: {w}
                  </p>
                ))}
              </div>
            )}

            <div className="flex items-center justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowImport(false)}
                className="min-h-[40px] rounded-xl border border-slate-200 dark:border-white/10 px-4 py-2 text-xs font-medium text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                className="min-h-[40px] rounded-xl bg-slate-900 dark:bg-[#2D8CFF] px-5 py-2 text-xs font-semibold text-white hover:opacity-90 cursor-pointer"
              >
                Validate &amp; Add Profile
              </button>
            </div>
          </form>
        </section>
      )}

      {/* TAB 1: SERVER MANAGER */}
      {subTab === 'servers' && (
        <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5">
          <div className="flex flex-wrap items-center justify-between gap-3 pb-4 border-b border-slate-200 dark:border-white/8">
            <div className="relative flex-1 min-w-[220px] max-w-md">
              <Search className="pointer-events-none absolute start-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                aria-label="Search servers"
                placeholder="Search by server, host, country, or protocol..."
                className="w-full min-h-[40px] rounded-xl border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] ps-9 pe-3 text-xs text-slate-900 dark:text-white focus:border-[#2D8CFF] focus:outline-none"
              />
            </div>

            <div className="flex flex-wrap items-center gap-1.5">
              <label htmlFor="vpn-proto-filter" className="text-xs text-slate-500 dark:text-slate-400">
                Protocol:
              </label>
              <select
                id="vpn-proto-filter"
                value={protocolFilter}
                onChange={(e) => setProtocolFilter(e.target.value as VpnProtocol | 'all')}
                className="min-h-[38px] rounded-lg border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] px-3 text-xs text-slate-900 dark:text-white"
              >
                <option value="all">All Protocols ({servers.length})</option>
                {PROTOCOL_CARDS.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="mt-4 overflow-x-auto">
            <table className="w-full text-start text-xs">
              <thead>
                <tr className="border-b border-slate-200 dark:border-white/8 text-slate-500 dark:text-slate-400">
                  <th className="py-2.5 pe-4 text-start font-medium">Endpoint Profile</th>
                  <th className="py-2.5 px-3 text-start font-medium">Protocol · Transport</th>
                  <th className="py-2.5 px-3 text-end font-medium">Latency</th>
                  <th className="py-2.5 px-3 text-end font-medium">Throughput</th>
                  <th className="py-2.5 px-3 text-start font-medium">Verification</th>
                  <th className="py-2.5 ps-3 text-end font-medium">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-white/6">
                {filteredServers.map((srv) => {
                  const isActive = srv.id === activeServerId;
                  return (
                    <tr key={srv.id} className="hover:bg-slate-50 dark:hover:bg-white/[0.02]">
                      <td className="py-3 pe-4">
                        <div className="font-semibold text-slate-900 dark:text-white">{srv.name}</div>
                        <div className="font-mono text-[11px] text-slate-500 dark:text-slate-400">
                          {srv.host}:{srv.port} · {srv.country}
                        </div>
                      </td>
                      <td className="py-3 px-3 font-mono text-slate-700 dark:text-slate-300">
                        {srv.protocol.toUpperCase()} · {srv.transport}
                      </td>
                      <td className="py-3 px-3 text-end font-mono tabular-nums text-slate-900 dark:text-white">
                        {srv.latencyMs} ms
                      </td>
                      <td className="py-3 px-3 text-end font-mono tabular-nums text-slate-700 dark:text-slate-300">
                        {srv.throughputMbps} Mbps
                      </td>
                      <td className="py-3 px-3">
                        <span
                          className={`font-medium ${
                            srv.handshakeVerified && srv.tunnelEstablished
                              ? 'text-emerald-600 dark:text-emerald-400'
                              : 'text-amber-600 dark:text-amber-400'
                          }`}
                        >
                          {srv.handshakeVerified && srv.tunnelEstablished ? 'Verified Tunnel' : 'Needs Handshake Test'}
                        </span>
                      </td>
                      <td className="py-3 ps-3 text-end">
                        <div className="inline-flex items-center justify-end gap-2">
                          <button
                            type="button"
                            onClick={async () => {
                              setTestingId(srv.id);
                              await onTestServer(srv.id);
                              setTestingId(null);
                            }}
                            disabled={testingId === srv.id}
                            className="min-h-[34px] rounded-lg border border-slate-200 dark:border-white/10 px-2.5 py-1 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer whitespace-nowrap"
                          >
                            {testingId === srv.id ? 'Testing...' : t(language, 'testRoute')}
                          </button>
                          <button
                            type="button"
                            onClick={() => onSelectServer(srv.id)}
                            className={`min-h-[34px] rounded-lg px-3 py-1 text-xs font-semibold cursor-pointer whitespace-nowrap ${
                              isActive
                                ? 'bg-emerald-600 text-white'
                                : 'bg-slate-900 dark:bg-[#2D8CFF] text-white hover:opacity-90'
                            }`}
                          >
                            {isActive ? t(language, 'active') : t(language, 'selectServer')}
                          </button>
                          {srv.source !== 'built-in' && (
                            <button
                              type="button"
                              aria-label={`Delete ${srv.name}`}
                              onClick={() => onDeleteServer(srv.id)}
                              className="inline-flex min-h-[34px] min-w-[34px] items-center justify-center rounded-lg text-slate-400 hover:text-rose-500 cursor-pointer"
                            >
                              <Trash2 className="h-4 w-4" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* TAB 2: PROTOCOL MATRIX */}
      {subTab === 'protocols' && (
        <section className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
          {PROTOCOL_CARDS.map((p) => {
            const matching = servers.find((s) => s.protocol === p.id);
            const isActive = matching?.id === activeServerId;
            return (
              <div
                key={p.id}
                className={`flex flex-col justify-between rounded-2xl border p-5 bg-white dark:bg-[#11141C] ${
                  isActive
                    ? 'border-[#FF6A1A]'
                    : 'border-slate-200 dark:border-white/8'
                }`}
              >
                <div>
                  <div className="flex items-center justify-between gap-2 text-xs text-slate-500 dark:text-slate-400">
                    <span>{p.category}</span>
                    <span className="font-mono">{p.engine}</span>
                  </div>
                  <h3 className="mt-2 font-display text-base font-bold text-slate-900 dark:text-white">
                    {p.name}
                  </h3>
                  <p className="mt-1 font-mono text-xs text-slate-600 dark:text-slate-300">
                    {p.transports}
                  </p>
                </div>

                <div className="mt-5 flex items-center justify-between border-t border-slate-100 dark:border-white/6 pt-3">
                  <span className="text-xs text-slate-500 dark:text-slate-400">
                    {matching ? `${matching.latencyMs} ms · ${matching.country}` : 'Ready to import'}
                  </span>
                  {matching && (
                    <button
                      type="button"
                      onClick={() => {
                        onSelectServer(matching.id);
                        setSubTab('servers');
                      }}
                      className="min-h-[34px] rounded-lg bg-slate-900 dark:bg-white/10 px-3 py-1 text-xs font-semibold text-white hover:bg-[#FF6A1A] transition-colors cursor-pointer"
                    >
                      {isActive ? 'Selected' : 'Use Protocol'}
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </section>
      )}

      {/* TAB 3: CONNECTION HISTORY */}
      {subTab === 'history' && (
        <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5">
          <h3 className="font-display text-base font-semibold text-slate-900 dark:text-white">
            Session &amp; Connection History
          </h3>
          <div className="mt-4 overflow-x-auto">
            <table className="w-full text-start text-xs">
              <thead>
                <tr className="border-b border-slate-200 dark:border-white/8 text-slate-500 dark:text-slate-400">
                  <th className="py-2.5 pe-4 text-start font-medium">Server</th>
                  <th className="py-2.5 px-3 text-start font-medium">Protocol</th>
                  <th className="py-2.5 px-3 text-start font-medium">Egress IP</th>
                  <th className="py-2.5 px-3 text-start font-medium">Started</th>
                  <th className="py-2.5 px-3 text-end font-medium">Avg Ping</th>
                  <th className="py-2.5 ps-3 text-end font-medium">Outcome</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-white/6">
                {history.map((item) => (
                  <tr key={item.id}>
                    <td className="py-3 pe-4 font-medium text-slate-900 dark:text-white">{item.serverName}</td>
                    <td className="py-3 px-3 font-mono text-slate-600 dark:text-slate-300">{item.protocol.toUpperCase()}</td>
                    <td className="py-3 px-3 font-mono text-slate-700 dark:text-slate-300">{item.egressIp}</td>
                    <td className="py-3 px-3 font-mono text-slate-500 dark:text-slate-400">{item.startedAt}</td>
                    <td className="py-3 px-3 text-end font-mono tabular-nums">{item.avgPingMs} ms</td>
                    <td className="py-3 ps-3 text-end capitalize font-medium text-emerald-600 dark:text-emerald-400">
                      {item.outcome}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* TAB 4: ADVANCED ROUTING */}
      {subTab === 'routing' && (
        <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6 space-y-5">
          <div>
            <h3 className="font-display text-base font-semibold text-slate-900 dark:text-white">
              Custom Domain, CIDR &amp; Split-Tunnel Routing Rules
            </h3>
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
              Rules evaluate top-to-bottom inside the MuxVPN routing engine (Tunnel, Direct Bypass, or Block).
            </p>
          </div>

          <form onSubmit={handleAddRule} className="flex flex-wrap items-center gap-3">
            <input
              type="text"
              value={newRuleMatch}
              onChange={(e) => setNewRuleMatch(e.target.value)}
              placeholder="e.g., domain:openai.com or 198.51.100.0/24"
              aria-label="Routing rule match pattern"
              className="flex-1 min-w-[220px] min-h-[40px] rounded-xl border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] px-3 text-xs font-mono text-slate-900 dark:text-white"
            />
            <select
              value={newRuleAction}
              onChange={(e) => setNewRuleAction(e.target.value as 'TUNNEL' | 'DIRECT' | 'BLOCK')}
              aria-label="Routing rule action"
              className="min-h-[40px] rounded-xl border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] px-3 text-xs text-slate-900 dark:text-white"
            >
              <option value="TUNNEL">TUNNEL</option>
              <option value="DIRECT">DIRECT</option>
              <option value="BLOCK">BLOCK</option>
            </select>
            <button
              type="submit"
              className="min-h-[40px] rounded-xl bg-[#2D8CFF] px-4 py-2 text-xs font-semibold text-white hover:opacity-90 cursor-pointer"
            >
              Add Rule
            </button>
          </form>

          <div className="divide-y divide-slate-100 dark:divide-white/6">
            {routingRules.map((rule) => (
              <div key={rule.id} className="flex items-center justify-between gap-4 py-3 text-xs">
                <span className="font-mono text-slate-800 dark:text-slate-200">{rule.match}</span>
                <div className="flex items-center gap-3">
                  <span
                    className={`font-mono font-semibold ${
                      rule.action === 'TUNNEL'
                        ? 'text-[#2D8CFF]'
                        : rule.action === 'BLOCK'
                          ? 'text-rose-500'
                          : 'text-emerald-500'
                    }`}
                  >
                    {rule.action}
                  </span>
                  <button
                    type="button"
                    aria-label={`Remove routing rule ${rule.match}`}
                    onClick={() => setRoutingRules((prev) => prev.filter((r) => r.id !== rule.id))}
                    className="text-slate-400 hover:text-rose-500 cursor-pointer"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
};
