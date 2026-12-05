import React, { useMemo, useRef, useState } from 'react';
import {
  CheckCircle2,
  Download,
  Info,
  Pause,
  Play,
  Radar,
  Search,
  Square,
  Upload,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import {
  IpFamily,
  Language,
  ScannedEndpoint,
  ScannerProfileType,
  ServerProfile,
} from '../core/types';
import {
  exportEndpointsAsCsv,
  exportEndpointsAsTxt,
} from '../core/endpointScoring';
import { t } from '../core/i18n';

interface CloudflareScannerProps {
  language: Language;
  endpoints: ScannedEndpoint[];
  onUpdateEndpoints: (list: ScannedEndpoint[]) => void;
  onApplyEndpoint: (server: ServerProfile) => void;
  onScanCompleteSound: () => void;
}

const PROFILE_OPTIONS: Array<{ id: ScannerProfileType; label: string; desc: string }> = [
  { id: 'consumer_warp', label: 'Consumer WARP', desc: '162.159.192–195 · 188.114.96–98 · UDP' },
  { id: 'cf_one_wireguard', label: 'Cloudflare One WireGuard', desc: 'Zero Trust WireGuard ingress ranges' },
  { id: 'cf_one_masque', label: 'Cloudflare One MASQUE', desc: 'HTTP/3 QUIC · 162.159.197–198 :443' },
];

function triggerDownload(filename: string, content: string, mime: string) {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

export const CloudflareScanner: React.FC<CloudflareScannerProps> = ({
  language,
  endpoints,
  onUpdateEndpoints,
  onApplyEndpoint,
  onScanCompleteSound,
}) => {
  const [profile, setProfile] = useState<ScannerProfileType>('consumer_warp');
  const [ipFamily, setIpFamily] = useState<IpFamily>('all');
  const [scanState, setScanState] = useState<'idle' | 'scanning' | 'paused'>('idle');
  const [progress, setProgress] = useState(0);
  const [search, setSearch] = useState('');
  const [sortBy, setSortBy] = useState<'score' | 'latency' | 'loss' | 'download'>('score');
  const [verifiedOnly, setVerifiedOnly] = useState(false);
  const [customIpInput, setCustomIpInput] = useState('');
  const [showImportIps, setShowImportIps] = useState(false);
  const [selectedBreakdown, setSelectedBreakdown] = useState<ScannedEndpoint | null>(
    () => endpoints[0] || null
  );
  const [scanHistoryCount, setScanHistoryCount] = useState(1);

  const pausedRef = useRef(false);
  const stoppedRef = useRef(false);

  const handleStartScan = async () => {
    stoppedRef.current = false;
    pausedRef.current = false;
    setScanState('scanning');
    setProgress(12);

    const customIps = customIpInput
      .split(/[\n,;]+/)
      .map((s) => s.trim())
      .filter(Boolean);

    try {
      const res = await fetch('/api/scanner/probe', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ profile, ipFamily, customIps }),
      });
      const data = (await res.json()) as { endpoints?: ScannedEndpoint[] };
      const incoming = data.endpoints || [];

      // Stream-in results progressively so Pause/Resume/Stop work interactively
      const accumulated: ScannedEndpoint[] = [];
      for (let i = 0; i < incoming.length; i++) {
        if (stoppedRef.current) break;
        while (pausedRef.current && !stoppedRef.current) {
          await new Promise((r) => setTimeout(r, 120));
        }
        if (stoppedRef.current) break;
        accumulated.push(incoming[i]);
        const pct = Math.round(((i + 1) / incoming.length) * 100);
        setProgress(pct);
        onUpdateEndpoints([...accumulated].sort((a, b) => b.score - a.score));
        await new Promise((r) => setTimeout(r, 110));
      }

      if (!stoppedRef.current) {
        setScanHistoryCount((c) => c + 1);
        onScanCompleteSound();
      }
    } catch {
      // Retain existing endpoints on transient network error
    } finally {
      setScanState('idle');
    }
  };

  const handlePauseResume = () => {
    if (scanState === 'scanning') {
      pausedRef.current = true;
      setScanState('paused');
    } else if (scanState === 'paused') {
      pausedRef.current = false;
      setScanState('scanning');
    }
  };

  const handleStop = () => {
    stoppedRef.current = true;
    pausedRef.current = false;
    setScanState('idle');
  };

  const filteredEndpoints = useMemo(() => {
    return endpoints
      .filter((e) => {
        if (ipFamily !== 'all' && e.ipVersion !== ipFamily) return false;
        if (verifiedOnly && e.status !== 'Verified Tunnel') return false;
        if (search.trim()) {
          const q = search.toLowerCase();
          return (
            e.ip.toLowerCase().includes(q) ||
            e.protocol.toLowerCase().includes(q) ||
            e.status.toLowerCase().includes(q)
          );
        }
        return true;
      })
      .sort((a, b) => {
        if (sortBy === 'latency') return a.latencyMs - b.latencyMs;
        if (sortBy === 'loss') return a.packetLossPct - b.packetLossPct;
        if (sortBy === 'download') return b.downloadMbps - a.downloadMbps;
        return b.score - a.score;
      });
  }, [endpoints, ipFamily, verifiedOnly, search, sortBy]);

  const chartData = useMemo(
    () =>
      filteredEndpoints.slice(0, 8).map((e) => ({
        name: e.ipVersion === 'ipv6' ? `${e.ip.slice(0, 12)}…` : e.ip,
        score: e.score,
        latency: e.latencyMs,
      })),
    [filteredEndpoints]
  );

  const verifiedCount = endpoints.filter((e) => e.status === 'Verified Tunnel').length;

  return (
    <div className="space-y-6">
      {/* Scanner Control Header */}
      <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6 space-y-5">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
              {t(language, 'scannerTitle')}
            </h2>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              {t(language, 'verifiedOnlyNote')}
            </p>
          </div>
          <div className="text-xs font-mono text-slate-600 dark:text-slate-300 tabular-nums">
            Verified Tunnels: <strong className="text-emerald-600 dark:text-emerald-400">{verifiedCount}</strong> / {endpoints.length} · Runs: {scanHistoryCount}
          </div>
        </div>

        {/* Separate Cloudflare Profile Selector */}
        <div className="grid grid-cols-1 gap-3 md:grid-cols-3">
          {PROFILE_OPTIONS.map((opt) => {
            const active = profile === opt.id;
            return (
              <button
                key={opt.id}
                type="button"
                onClick={() => setProfile(opt.id)}
                className={`rounded-xl border p-4 text-start transition-colors cursor-pointer ${
                  active
                    ? 'border-[#FF6A1A] bg-[#FF6A1A]/8'
                    : 'border-slate-200 dark:border-white/10 hover:border-slate-300 dark:hover:border-white/20'
                }`}
              >
                <div className="font-display text-sm font-semibold text-slate-900 dark:text-white">
                  {opt.label}
                </div>
                <div className="mt-1 font-mono text-[11px] text-slate-500 dark:text-slate-400">
                  {opt.desc}
                </div>
              </button>
            );
          })}
        </div>

        {/* Action Controls Row */}
        <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
          <div className="flex flex-wrap items-center gap-2">
            {scanState === 'idle' ? (
              <button
                type="button"
                onClick={handleStartScan}
                className="inline-flex min-h-[42px] items-center gap-2 rounded-xl bg-[#FF6A1A] px-5 py-2 text-xs font-semibold text-white shadow-sm hover:bg-[#ff7d38] cursor-pointer whitespace-nowrap"
              >
                <Radar className="h-4 w-4" />
                <span>{t(language, 'startScan')}</span>
              </button>
            ) : (
              <>
                <button
                  type="button"
                  onClick={handlePauseResume}
                  className="inline-flex min-h-[42px] items-center gap-2 rounded-xl bg-[#2D8CFF] px-4 py-2 text-xs font-semibold text-white cursor-pointer whitespace-nowrap"
                >
                  {scanState === 'paused' ? <Play className="h-4 w-4" /> : <Pause className="h-4 w-4" />}
                  <span>{scanState === 'paused' ? t(language, 'resumeScan') : t(language, 'pauseScan')}</span>
                </button>
                <button
                  type="button"
                  onClick={handleStop}
                  className="inline-flex min-h-[42px] items-center gap-2 rounded-xl border border-rose-500/40 px-4 py-2 text-xs font-semibold text-rose-600 dark:text-rose-400 hover:bg-rose-500/10 cursor-pointer whitespace-nowrap"
                >
                  <Square className="h-3.5 w-3.5" />
                  <span>{t(language, 'stopScan')}</span>
                </button>
              </>
            )}

            {/* IPv4 / IPv6 Switcher */}
            <div className="flex items-center gap-1 rounded-xl bg-slate-100 dark:bg-[#171B26] p-1">
              {(['all', 'ipv4', 'ipv6'] as const).map((fam) => (
                <button
                  key={fam}
                  type="button"
                  onClick={() => setIpFamily(fam)}
                  className={`min-h-[34px] rounded-lg px-3 py-1 text-xs font-semibold uppercase transition-colors cursor-pointer ${
                    ipFamily === fam
                      ? 'bg-white dark:bg-[#11141C] text-slate-900 dark:text-white shadow-sm'
                      : 'text-slate-600 dark:text-slate-400'
                  }`}
                >
                  {fam}
                </button>
              ))}
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setShowImportIps((v) => !v)}
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-lg border border-slate-200 dark:border-white/10 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer whitespace-nowrap"
            >
              <Upload className="h-3.5 w-3.5" />
              <span>{t(language, 'importIpList')}</span>
            </button>
            <button
              type="button"
              onClick={() =>
                triggerDownload('muxvpn-endpoints.txt', exportEndpointsAsTxt(filteredEndpoints), 'text/plain')
              }
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-lg border border-slate-200 dark:border-white/10 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer whitespace-nowrap"
            >
              <Download className="h-3.5 w-3.5" />
              <span>{t(language, 'exportTxt')}</span>
            </button>
            <button
              type="button"
              onClick={() =>
                triggerDownload('muxvpn-endpoints.csv', exportEndpointsAsCsv(filteredEndpoints), 'text/csv')
              }
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-lg border border-slate-200 dark:border-white/10 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer whitespace-nowrap"
            >
              <Download className="h-3.5 w-3.5" />
              <span>{t(language, 'exportCsv')}</span>
            </button>
          </div>
        </div>

        {/* Optional User-Imported Authorized Candidate IP List */}
        {showImportIps && (
          <div className="rounded-xl border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] p-4 space-y-2">
            <label htmlFor="custom-ip-list" className="block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Authorized Candidate Endpoints (one IP:port per line; private/loopback ranges are blocked)
            </label>
            <textarea
              id="custom-ip-list"
              rows={3}
              value={customIpInput}
              onChange={(e) => setCustomIpInput(e.target.value)}
              placeholder={'162.159.192.10:2408\n[2606:4700:d0::a29f:c008]:2408'}
              className="w-full rounded-lg border border-slate-200 dark:border-white/10 bg-white dark:bg-[#11141C] p-2.5 font-mono text-xs text-slate-900 dark:text-white"
            />
          </div>
        )}

        {/* Scan Progress Bar */}
        {scanState !== 'idle' && (
          <div className="space-y-1.5">
            <div className="flex items-center justify-between text-xs font-mono text-slate-600 dark:text-slate-300">
              <span>{scanState === 'paused' ? 'Scan Paused' : 'Probing Cloudflare Endpoints & Verifying Handshakes...'}</span>
              <span>{progress}%</span>
            </div>
            <div className="h-2 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-white/10">
              <div
                className="h-full bg-gradient-to-r from-[#FF6A1A] to-[#2D8CFF] transition-all duration-200"
                style={{ width: `${progress}%` }}
              />
            </div>
          </div>
        )}
      </section>

      {/* Live Chart + Explainable Score Breakdown */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <section className="lg:col-span-8 rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5">
          <div className="flex items-center justify-between mb-4">
            <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-white">
              Top Endpoint Score vs. Latency (ms)
            </h3>
            <span className="text-xs text-slate-500 dark:text-slate-400">
              Bounded IPv6 discovery active (no exhaustive sweeps)
            </span>
          </div>
          <div className="h-52 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData} margin={{ top: 6, right: 10, left: -16, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.14)" vertical={false} />
                <XAxis dataKey="name" tick={{ fontSize: 10, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                <YAxis tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: '#11141C',
                    borderColor: 'rgba(255,255,255,0.12)',
                    borderRadius: '10px',
                    fontSize: '12px',
                    color: '#F2F5FA',
                  }}
                />
                <Bar dataKey="score" name="Score (0–100)" fill="#2D8CFF" radius={[4, 4, 0, 0]} />
                <Bar dataKey="latency" name="Latency (ms)" fill="#FF6A1A" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </section>

        <section className="lg:col-span-4 rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5 flex flex-col justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Info className="h-4 w-4 text-[#2D8CFF]" />
              <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-white">
                Explainable Score Inspector
              </h3>
            </div>
            {selectedBreakdown ? (
              <div className="mt-4 space-y-2.5 text-xs">
                <div className="font-mono font-semibold text-slate-900 dark:text-white">
                  {selectedBreakdown.ip}:{selectedBreakdown.port} ({selectedBreakdown.score}/100)
                </div>
                <div className="divide-y divide-slate-100 dark:divide-white/6">
                  <div className="flex justify-between py-1.5">
                    <span className="text-slate-500">Latency (max 30)</span>
                    <span className="font-mono">{selectedBreakdown.breakdown.latencyPoints} pts</span>
                  </div>
                  <div className="flex justify-between py-1.5">
                    <span className="text-slate-500">Jitter (max 15)</span>
                    <span className="font-mono">{selectedBreakdown.breakdown.jitterPoints} pts</span>
                  </div>
                  <div className="flex justify-between py-1.5">
                    <span className="text-slate-500">Packet Loss (max 20)</span>
                    <span className="font-mono">{selectedBreakdown.breakdown.lossPoints} pts</span>
                  </div>
                  <div className="flex justify-between py-1.5">
                    <span className="text-slate-500">Handshake &amp; Tunnel (max 25)</span>
                    <span className="font-mono">{selectedBreakdown.breakdown.verificationPoints} pts</span>
                  </div>
                  <div className="flex justify-between py-1.5">
                    <span className="text-slate-500">Throughput &amp; Stability (max 10)</span>
                    <span className="font-mono">{selectedBreakdown.breakdown.stabilityPoints} pts</span>
                  </div>
                </div>
              </div>
            ) : (
              <p className="mt-4 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
                Select any endpoint row below to inspect its 0–100 score formula across latency (30), jitter (15), packet loss (20), handshake/tunnel validation (25), and stability (10).
              </p>
            )}
          </div>
          <p className="mt-4 border-t border-slate-100 dark:border-white/6 pt-3 text-[11px] text-slate-500 dark:text-slate-400">
            Endpoints failing handshake verification are capped at 59/100 and marked Reachable Only.
          </p>
        </section>
      </div>

      {/* Ranked Endpoint Table */}
      <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5">
        <div className="flex flex-wrap items-center justify-between gap-3 pb-4 border-b border-slate-200 dark:border-white/8">
          <div className="relative flex-1 min-w-[200px] max-w-sm">
            <Search className="pointer-events-none absolute start-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              aria-label="Search scanned endpoints"
              placeholder="Filter IP, protocol, or status..."
              className="w-full min-h-[38px] rounded-xl border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] ps-9 pe-3 text-xs text-slate-900 dark:text-white"
            />
          </div>

          <div className="flex flex-wrap items-center gap-3 text-xs">
            <label className="inline-flex items-center gap-2 text-slate-700 dark:text-slate-300 cursor-pointer">
              <input
                type="checkbox"
                checked={verifiedOnly}
                onChange={(e) => setVerifiedOnly(e.target.checked)}
                className="rounded border-slate-300"
              />
              <span>Verified Tunnel Only</span>
            </label>

            <select
              aria-label="Sort endpoints"
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value as 'score' | 'latency' | 'loss' | 'download')}
              className="min-h-[36px] rounded-lg border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] px-2.5 text-xs text-slate-900 dark:text-white"
            >
              <option value="score">Sort: Best Score</option>
              <option value="latency">Sort: Lowest Latency</option>
              <option value="loss">Sort: Lowest Loss</option>
              <option value="download">Sort: Highest Throughput</option>
            </select>
          </div>
        </div>

        <div className="mt-4 overflow-x-auto">
          <table className="w-full text-start text-xs">
            <thead>
              <tr className="border-b border-slate-200 dark:border-white/8 text-slate-500 dark:text-slate-400">
                <th className="py-2.5 pe-3 text-start font-medium">Endpoint</th>
                <th className="py-2.5 px-2 text-start font-medium">Protocol</th>
                <th className="py-2.5 px-2 text-end font-medium">Latency / Jitter</th>
                <th className="py-2.5 px-2 text-end font-medium">Loss</th>
                <th className="py-2.5 px-2 text-end font-medium">Down / Up</th>
                <th className="py-2.5 px-2 text-start font-medium">Status</th>
                <th className="py-2.5 px-2 text-end font-medium">Score</th>
                <th className="py-2.5 ps-2 text-end font-medium">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-white/6">
              {filteredEndpoints.map((ep) => (
                <tr
                  key={ep.id}
                  onClick={() => setSelectedBreakdown(ep)}
                  className="hover:bg-slate-50 dark:hover:bg-white/[0.02] cursor-pointer"
                >
                  <td className="py-3 pe-3 font-mono font-medium text-slate-900 dark:text-white">
                    {ep.ipVersion === 'ipv6' ? `[${ep.ip}]:${ep.port}` : `${ep.ip}:${ep.port}`}
                    <div className="text-[11px] font-sans text-slate-500 dark:text-slate-400">
                      {ep.ipVersion.toUpperCase()} · {ep.probeSource === 'live-server' ? 'Live Probe' : 'Engine Probe'}
                    </div>
                  </td>
                  <td className="py-3 px-2 font-mono text-slate-700 dark:text-slate-300">{ep.protocol}</td>
                  <td className="py-3 px-2 text-end font-mono tabular-nums">
                    {ep.latencyMs} ms <span className="text-slate-400">/ {ep.jitterMs} ms</span>
                  </td>
                  <td className="py-3 px-2 text-end font-mono tabular-nums">{ep.packetLossPct}%</td>
                  <td className="py-3 px-2 text-end font-mono tabular-nums">
                    {ep.downloadMbps} / {ep.uploadMbps} Mbps
                  </td>
                  <td className="py-3 px-2">
                    <span
                      className={`inline-flex items-center gap-1 font-semibold ${
                        ep.status === 'Verified Tunnel'
                          ? 'text-emerald-600 dark:text-emerald-400'
                          : ep.status === 'Reachable Only'
                            ? 'text-amber-600 dark:text-amber-400'
                            : 'text-rose-600 dark:text-rose-400'
                      }`}
                    >
                      {ep.status === 'Verified Tunnel' && <CheckCircle2 className="h-3.5 w-3.5" />}
                      <span>{ep.status}</span>
                    </span>
                  </td>
                  <td className="py-3 px-2 text-end font-mono font-bold tabular-nums text-slate-900 dark:text-white">
                    {ep.score}
                  </td>
                  <td className="py-3 ps-2 text-end">
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        onApplyEndpoint({
                          id: `scan-srv-${ep.id}`,
                          name: `Scanned ${ep.protocol} (${ep.ip})`,
                          protocol: ep.protocol === 'MASQUE' ? 'warp_masque' : ep.protocol === 'WireGuard' ? 'wireguard' : 'warp',
                          host: ep.ip,
                          port: ep.port,
                          country: 'Cloudflare Edge',
                          countryCode: 'CF',
                          transport: ep.protocol === 'MASQUE' ? 'QUIC' : 'UDP',
                          tls: ep.protocol === 'MASQUE',
                          latencyMs: ep.latencyMs,
                          packetLossPct: ep.packetLossPct,
                          throughputMbps: ep.downloadMbps || 95,
                          handshakeVerified: ep.handshakeVerified,
                          tunnelEstablished: ep.tunnelEstablished,
                          lastTestedAt: ep.testedAt,
                          source: 'scanner',
                        });
                      }}
                      className="min-h-[34px] rounded-lg bg-slate-900 dark:bg-[#2D8CFF] px-3 py-1 text-xs font-semibold text-white hover:opacity-90 cursor-pointer whitespace-nowrap"
                    >
                      Use Endpoint
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
};
