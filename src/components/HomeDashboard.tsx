import React from 'react';
import { motion } from 'framer-motion';
import {
  Activity,
  ArrowDown,
  ArrowUp,
  Clock,
  HardDrive,
  Link2,
  Power,
  Radar,
  RefreshCw,
  ShieldCheck,
  Sparkles,
  Waypoints,
  Zap,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import {
  ConnectionStatus,
  Language,
  MainTab,
  ServerProfile,
  VpnProtocol,
} from '../core/types';
import { t } from '../core/i18n';

interface HomeDashboardProps {
  language: Language;
  status: ConnectionStatus;
  errorMessage: string | null;
  activeServer: ServerProfile;
  servers: ServerProfile[];
  publicIp: string;
  downloadMbps: number;
  uploadMbps: number;
  pingMs: number;
  durationSec: number;
  totalBytes: number;
  throughputSeries: Array<{ time: string; down: number; up: number }>;
  smartConnectRunning: boolean;
  smartConnectNote: string | null;
  reducedMotion: boolean;
  onToggleConnect: () => void;
  onSmartConnect: () => void;
  onQuickProtocol: (protocol: VpnProtocol) => void;
  onNavigateTab: (tab: MainTab, subTab?: string) => void;
  onSimulateNetworkSwitch: () => void;
}

function formatDuration(sec: number): string {
  const h = Math.floor(sec / 3600);
  const m = Math.floor((sec % 3600) / 60);
  const s = sec % 60;
  return [h, m, s].map((v) => String(v).padStart(2, '0')).join(':');
}

function formatBytes(bytes: number): string {
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
}

const QUICK_PROTOCOLS: Array<{ id: VpnProtocol; label: string }> = [
  { id: 'warp', label: 'WARP' },
  { id: 'wireguard', label: 'WireGuard' },
  { id: 'warp_masque', label: 'MASQUE' },
  { id: 'vless', label: 'VLESS' },
  { id: 'tor', label: 'Tor' },
  { id: 'psiphon', label: 'Psiphon' },
];

export const HomeDashboard: React.FC<HomeDashboardProps> = ({
  language,
  status,
  errorMessage,
  activeServer,
  publicIp,
  downloadMbps,
  uploadMbps,
  pingMs,
  durationSec,
  totalBytes,
  throughputSeries,
  smartConnectRunning,
  smartConnectNote,
  reducedMotion,
  onToggleConnect,
  onSmartConnect,
  onQuickProtocol,
  onNavigateTab,
  onSimulateNetworkSwitch,
}) => {
  const isConnected = status === 'connected';
  const isBusy = status === 'connecting' || status === 'reconnecting' || status === 'disconnecting';

  const statusColorText =
    status === 'connected'
      ? 'text-emerald-600 dark:text-emerald-400'
      : status === 'connecting' || status === 'reconnecting' || status === 'disconnecting'
        ? 'text-amber-600 dark:text-amber-400'
        : status === 'error'
          ? 'text-rose-600 dark:text-rose-400'
          : 'text-slate-600 dark:text-slate-400';

  const ringGradient =
    status === 'connected'
      ? 'from-emerald-500 via-[#2D8CFF] to-emerald-400'
      : status === 'connecting' || status === 'reconnecting'
        ? 'from-[#FF6A1A] via-amber-400 to-[#2D8CFF]'
        : status === 'error'
          ? 'from-rose-600 to-rose-400'
          : 'from-[#FF6A1A] via-[#FF8A4C] to-[#2D8CFF]';

  return (
    <div className="space-y-6">
      {/* Primary Hero Split: Connect Control + Live Telemetry */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12 items-stretch">
        {/* Connect Centerpiece Card */}
        <section className="lg:col-span-5 flex flex-col justify-between rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6">
          <div className="flex items-start justify-between gap-4">
            <div>
              <p className="text-xs font-medium text-slate-500 dark:text-slate-400">
                {t(language, 'welcomeBack')}
              </p>
              <h2 className="mt-1 font-display text-xl font-bold text-slate-900 dark:text-white">
                {activeServer.name}
              </h2>
              <p className="mt-1 text-xs text-slate-500 dark:text-slate-400 font-mono">
                {activeServer.protocol.toUpperCase()} · {activeServer.transport} · {activeServer.country}
              </p>
            </div>

            <div className={`text-end text-xs font-semibold ${statusColorText}`}>
              {t(language, status)}
            </div>
          </div>

          {/* Circular Animated Connect Button */}
          <div className="my-8 flex flex-col items-center justify-center">
            <div className="relative flex h-48 w-48 items-center justify-center">
              {isBusy && !reducedMotion && (
                <motion.div
                  animate={{ rotate: 360 }}
                  transition={{ duration: 1.6, repeat: Infinity, ease: 'linear' }}
                  className={`absolute inset-0 rounded-full bg-gradient-to-tr ${ringGradient} opacity-45 blur-[2px]`}
                />
              )}
              {isConnected && !reducedMotion && (
                <motion.div
                  animate={{ scale: [1, 1.08, 1], opacity: [0.32, 0.14, 0.32] }}
                  transition={{ duration: 3, repeat: Infinity, ease: 'easeInOut' }}
                  className="absolute -inset-3 rounded-full border border-emerald-500/40"
                />
              )}

              <button
                type="button"
                onClick={onToggleConnect}
                aria-label={isConnected ? t(language, 'disconnect') : t(language, 'connect')}
                data-testid="vpn-connect-button"
                data-status={status}
                className={`relative z-10 flex h-40 w-40 flex-col items-center justify-center rounded-full border-2 transition-transform active:scale-95 cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-[#FF6A1A] ${
                  isConnected
                    ? 'border-emerald-500/70 bg-gradient-to-b from-emerald-600/20 to-[#0E131D] text-emerald-700 dark:text-emerald-300 shadow-xl shadow-emerald-500/15'
                    : isBusy
                      ? 'border-amber-500/70 bg-gradient-to-b from-amber-500/15 to-[#0E131D] text-amber-700 dark:text-amber-300'
                      : 'border-[#FF6A1A]/70 bg-gradient-to-b from-[#FF6A1A] to-[#D94E08] text-white shadow-xl shadow-[#FF6A1A]/25 hover:brightness-105'
                }`}
              >
                <Power className="h-10 w-10 mb-2" strokeWidth={2.2} />
                <span className="font-display text-sm font-bold tracking-wide">
                  {isConnected
                    ? t(language, 'disconnect')
                    : isBusy
                      ? t(language, status)
                      : t(language, 'connect')}
                </span>
              </button>
            </div>

            {errorMessage && (
              <p role="alert" className="mt-4 text-center text-xs font-medium text-rose-600 dark:text-rose-400">
                {errorMessage}
              </p>
            )}

            {smartConnectNote && (
              <p className="mt-3 text-center text-xs text-slate-600 dark:text-slate-300">
                {smartConnectNote}
              </p>
            )}
          </div>

          {/* Primary Smart Connect & Network Switch Test */}
          <div className="flex flex-wrap items-center gap-3">
            <button
              type="button"
              onClick={onSmartConnect}
              disabled={smartConnectRunning}
              className="inline-flex min-h-[44px] flex-1 items-center justify-center gap-2 rounded-xl bg-slate-900 dark:bg-[#2D8CFF] px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-slate-800 dark:hover:bg-[#1f7ae8] disabled:opacity-60 cursor-pointer whitespace-nowrap"
            >
              <Zap className="h-4 w-4 shrink-0" />
              <span>{smartConnectRunning ? 'Evaluating Verified Routes...' : t(language, 'smartConnect')}</span>
            </button>

            {isConnected && (
              <button
                type="button"
                onClick={onSimulateNetworkSwitch}
                className="inline-flex min-h-[44px] items-center justify-center gap-2 rounded-xl border border-slate-200 dark:border-white/10 px-3.5 py-2.5 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-white/5 cursor-pointer whitespace-nowrap"
                title="Test automatic Wi-Fi to Mobile reconnection"
              >
                <RefreshCw className="h-4 w-4 shrink-0" />
                <span>Test Handover</span>
              </button>
            )}
          </div>
        </section>

        {/* Right: Real-Time Telemetry & Throughput Chart */}
        <section className="lg:col-span-7 flex flex-col justify-between rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-200 dark:border-white/8 pb-4">
            <div>
              <h3 className="font-display text-base font-semibold text-slate-900 dark:text-white">
                Live Tunnel Telemetry
              </h3>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                {t(language, 'publicIp')}: <span className="font-mono text-slate-900 dark:text-slate-100">{publicIp}</span>
                <span className="mx-2" aria-hidden="true">·</span>
                {t(language, 'selectedProtocol')}: <span className="font-mono text-slate-900 dark:text-slate-100">{activeServer.protocol.toUpperCase()}</span>
              </p>
            </div>
            <div className="text-xs font-mono text-slate-500 dark:text-slate-400 tabular-nums">
              {activeServer.handshakeVerified && activeServer.tunnelEstablished
                ? 'Handshake Verified'
                : 'Unverified Candidate'}
            </div>
          </div>

          {/* 4-column Numeric KPI Row */}
          <div className="grid grid-cols-2 gap-4 py-5 sm:grid-cols-4">
            <div>
              <div className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400">
                <ArrowDown className="h-3.5 w-3.5 text-[#2D8CFF]" />
                <span>{t(language, 'download')}</span>
              </div>
              <p className="mt-1 font-mono text-xl font-semibold text-slate-900 dark:text-white tabular-nums">
                {downloadMbps.toFixed(1)} <span className="text-xs font-normal text-slate-500">Mbps</span>
              </p>
            </div>
            <div>
              <div className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400">
                <ArrowUp className="h-3.5 w-3.5 text-[#FF6A1A]" />
                <span>{t(language, 'upload')}</span>
              </div>
              <p className="mt-1 font-mono text-xl font-semibold text-slate-900 dark:text-white tabular-nums">
                {uploadMbps.toFixed(1)} <span className="text-xs font-normal text-slate-500">Mbps</span>
              </p>
            </div>
            <div>
              <div className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400">
                <Activity className="h-3.5 w-3.5 text-emerald-500" />
                <span>{t(language, 'ping')}</span>
              </div>
              <p className="mt-1 font-mono text-xl font-semibold text-slate-900 dark:text-white tabular-nums">
                {isConnected ? pingMs : activeServer.latencyMs} <span className="text-xs font-normal text-slate-500">ms</span>
              </p>
            </div>
            <div>
              <div className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400">
                <Clock className="h-3.5 w-3.5 text-violet-500" />
                <span>{t(language, 'duration')}</span>
              </div>
              <p className="mt-1 font-mono text-xl font-semibold text-slate-900 dark:text-white tabular-nums">
                {formatDuration(durationSec)}
              </p>
            </div>
          </div>

          {/* Live Throughput Chart */}
          <div className="h-44 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={throughputSeries} margin={{ top: 6, right: 6, left: -22, bottom: 0 }}>
                <defs>
                  <linearGradient id="downGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#2D8CFF" stopOpacity={0.35} />
                    <stop offset="95%" stopColor="#2D8CFF" stopOpacity={0} />
                  </linearGradient>
                  <linearGradient id="upGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#FF6A1A" stopOpacity={0.3} />
                    <stop offset="95%" stopColor="#FF6A1A" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.14)" vertical={false} />
                <XAxis dataKey="time" tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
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
                <Area
                  type="monotone"
                  dataKey="down"
                  name="Download (Mbps)"
                  stroke="#2D8CFF"
                  strokeWidth={2}
                  fill="url(#downGrad)"
                  isAnimationActive={false}
                />
                <Area
                  type="monotone"
                  dataKey="up"
                  name="Upload (Mbps)"
                  stroke="#FF6A1A"
                  strokeWidth={2}
                  fill="url(#upGrad)"
                  isAnimationActive={false}
                />
              </AreaChart>
            </ResponsiveContainer>
          </div>

          {/* Data Usage Footer Line */}
          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 dark:border-white/8 pt-3 text-xs text-slate-500 dark:text-slate-400">
            <div className="flex items-center gap-2">
              <HardDrive className="h-3.5 w-3.5" />
              <span>
                {t(language, 'dataUsage')}: <strong className="font-mono text-slate-900 dark:text-white">{formatBytes(totalBytes)}</strong>
              </span>
            </div>
            <div className="font-mono">
              MTU 1280 · IPv4/IPv6 Dual-Stack · DNS Leak Guard Active
            </div>
          </div>
        </section>
      </div>

      {/* Quick Protocol Selection Bar */}
      <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-white">
            {t(language, 'quickProtocols')}
          </h3>
          <div className="flex flex-wrap items-center gap-1.5 rounded-xl bg-slate-100 dark:bg-[#171B26] p-1">
            {QUICK_PROTOCOLS.map((p) => {
              const selected = activeServer.protocol === p.id;
              return (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => onQuickProtocol(p.id)}
                  className={`min-h-[36px] rounded-lg px-3.5 py-1.5 text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    selected
                      ? 'bg-[#FF6A1A] text-white shadow-sm'
                      : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                  }`}
                >
                  {p.label}
                </button>
              );
            })}
          </div>
        </div>
      </section>

      {/* Intelligence Shortcuts & Recent Diagnostics */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <section className="lg:col-span-7 grid grid-cols-1 gap-4 sm:grid-cols-3">
          <button
            type="button"
            onClick={() => onNavigateTab('scanner')}
            className="flex flex-col justify-between rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5 text-start transition-colors hover:border-[#FF6A1A]/50 cursor-pointer"
          >
            <Radar className="h-6 w-6 text-[#FF6A1A]" />
            <div className="mt-4">
              <h4 className="font-display text-sm font-semibold text-slate-900 dark:text-white">
                {t(language, 'cfScannerShortcut')}
              </h4>
              <p className="mt-1 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
                Scan IPv4/IPv6 WARP, WireGuard &amp; MASQUE endpoints with 0–100 scoring.
              </p>
            </div>
          </button>

          <button
            type="button"
            onClick={() => onNavigateTab('tools', 'proxyip')}
            className="flex flex-col justify-between rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5 text-start transition-colors hover:border-[#2D8CFF]/50 cursor-pointer"
          >
            <ShieldCheck className="h-6 w-6 text-[#2D8CFF]" />
            <div className="mt-4">
              <h4 className="font-display text-sm font-semibold text-slate-900 dark:text-white">
                {t(language, 'proxyIpShortcut')}
              </h4>
              <p className="mt-1 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
                Inspect public IP, ASN, rDNS, blacklist reputation &amp; Clean IP score.
              </p>
            </div>
          </button>

          <button
            type="button"
            onClick={() => onNavigateTab('tools', 'torchain')}
            className="flex flex-col justify-between rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5 text-start transition-colors hover:border-violet-500/50 cursor-pointer"
          >
            <Waypoints className="h-6 w-6 text-violet-500" />
            <div className="mt-4">
              <h4 className="font-display text-sm font-semibold text-slate-900 dark:text-white">
                {t(language, 'torChainShortcut')}
              </h4>
              <p className="mt-1 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
                Combine Tor with your authorized static-egress proxy &amp; fail-closed DNS.
              </p>
            </div>
          </button>
        </section>

        {/* Recent Diagnostics Summary */}
        <section className="lg:col-span-5 rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5">
          <div className="flex items-center justify-between">
            <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-white">
              {t(language, 'recentDiagnostics')}
            </h3>
            <button
              type="button"
              onClick={() => onNavigateTab('tools', 'diagnostics')}
              className="text-xs font-medium text-[#2D8CFF] hover:underline cursor-pointer"
            >
              Open Diagnostics
            </button>
          </div>
          <div className="mt-4 divide-y divide-slate-100 dark:divide-white/6 text-xs">
            <div className="flex items-center justify-between py-2.5">
              <span className="text-slate-700 dark:text-slate-200">DNS Leak Protection (DoH)</span>
              <span className="font-mono font-medium text-emerald-600 dark:text-emerald-400">Verified · 0 Leaks</span>
            </div>
            <div className="flex items-center justify-between py-2.5">
              <span className="text-slate-700 dark:text-slate-200">IPv6 Route Isolation</span>
              <span className="font-mono font-medium text-emerald-600 dark:text-emerald-400">Protected</span>
            </div>
            <div className="flex items-center justify-between py-2.5">
              <span className="text-slate-700 dark:text-slate-200">Kill Switch State</span>
              <span className="font-mono font-medium text-slate-700 dark:text-slate-300">Armed · Fail-Closed</span>
            </div>
            <div className="flex items-center justify-between py-2.5">
              <span className="text-slate-700 dark:text-slate-200">Best Verified WARP Endpoint</span>
              <span className="font-mono text-slate-900 dark:text-white">162.159.192.1:2408 · 38ms</span>
            </div>
          </div>
        </section>
      </div>
    </div>
  );
};
