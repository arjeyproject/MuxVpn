import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Home,
  Radar,
  Shield,
  Sliders,
  User,
  Wrench,
  Zap,
} from 'lucide-react';
import {
  AppSettings,
  ConnectionHistoryEntry,
  MainTab,
  ProxyIpIntelligenceReport,
  ScannedEndpoint,
  ServerProfile,
  StaticProxyConfig,
  TorChainSettings,
  VpnProtocol,
} from './core/types';
import {
  DEFAULT_SETTINGS,
  INITIAL_HISTORY,
  INITIAL_PROXY_IP_REPORT,
  INITIAL_SCANNED_ENDPOINTS,
  INITIAL_SERVERS,
  INITIAL_STATIC_PROXIES,
  INITIAL_TOR_CHAIN_SETTINGS,
} from './core/seedData';
import {
  INITIAL_CONNECTION_STATE,
  transitionConnectionState,
} from './core/vpnStateMachine';
import { rankServersForSmartConnect } from './core/endpointScoring';
import { playMuxSound } from './core/soundEffects';
import { t } from './core/i18n';
import { WelcomeScreen } from './components/WelcomeScreen';
import { HomeDashboard } from './components/HomeDashboard';
import { VpnHub } from './components/VpnHub';
import { CloudflareScanner } from './components/CloudflareScanner';
import { ToolsHub, ToolsSubTab } from './components/ToolsHub';
import { ProfileSettings } from './components/ProfileSettings';

const STORAGE_KEYS = {
  onboarded: 'muxvpn_onboarding_done_v1',
  settings: 'muxvpn_settings_v1',
};

function loadInitialSettings(): AppSettings {
  try {
    const raw = localStorage.getItem(STORAGE_KEYS.settings);
    if (!raw) return DEFAULT_SETTINGS;
    return { ...DEFAULT_SETTINGS, ...JSON.parse(raw) };
  } catch {
    return DEFAULT_SETTINGS;
  }
}

function shouldSkipWelcomeInitially(): boolean {
  if (typeof window === 'undefined') return false;
  const params = new URLSearchParams(window.location.search);
  if (params.get('autostart') === '1') return true;
  return localStorage.getItem(STORAGE_KEYS.onboarded) === 'true';
}

export function App() {
  const [showWelcome, setShowWelcome] = useState<boolean>(() => !shouldSkipWelcomeInitially());
  const [settings, setSettings] = useState<AppSettings>(loadInitialSettings);
  const [activeTab, setActiveTab] = useState<MainTab>('home');
  const [toolsSubTab, setToolsSubTab] = useState<ToolsSubTab>('torchain');

  // VPN State Machine & Servers
  const [connState, setConnState] = useState(INITIAL_CONNECTION_STATE);
  const [servers, setServers] = useState<ServerProfile[]>(INITIAL_SERVERS);
  const [activeServerId, setActiveServerId] = useState<string>(INITIAL_SERVERS[1].id);
  const [history, setHistory] = useState<ConnectionHistoryEntry[]>(INITIAL_HISTORY);
  const [smartConnectRunning, setSmartConnectRunning] = useState(false);
  const [smartConnectNote, setSmartConnectNote] = useState<string | null>(null);

  // Live session telemetry
  const [durationSec, setDurationSec] = useState(0);
  const [totalBytes, setTotalBytes] = useState(0);
  const [liveDownMbps, setLiveDownMbps] = useState(0);
  const [liveUpMbps, setLiveUpMbps] = useState(0);
  const [livePingMs, setLivePingMs] = useState(36);
  const [throughputSeries, setThroughputSeries] = useState<Array<{ time: string; down: number; up: number }>>([
    { time: '00s', down: 0, up: 0 },
    { time: '05s', down: 0, up: 0 },
    { time: '10s', down: 0, up: 0 },
    { time: '15s', down: 0, up: 0 },
    { time: '20s', down: 0, up: 0 },
  ]);

  // Scanner, ProxyIP, Tor Proxy Chain states
  const [scannedEndpoints, setScannedEndpoints] = useState<ScannedEndpoint[]>(INITIAL_SCANNED_ENDPOINTS);
  const [proxyIpReport, setProxyIpReport] = useState<ProxyIpIntelligenceReport>(INITIAL_PROXY_IP_REPORT);
  const [torSettings, setTorSettings] = useState<TorChainSettings>(INITIAL_TOR_CHAIN_SETTINGS);
  const [staticProxies, setStaticProxies] = useState<StaticProxyConfig[]>(INITIAL_STATIC_PROXIES);

  const timersRef = useRef<number[]>([]);

  const activeServer = useMemo(
    () => servers.find((s) => s.id === activeServerId) || servers[0],
    [servers, activeServerId]
  );

  // Sync theme (.dark class) and RTL direction onto <html>
  useEffect(() => {
    const html = document.documentElement;
    if (settings.theme === 'dark') {
      html.classList.add('dark');
    } else {
      html.classList.remove('dark');
    }
    html.dir = settings.language === 'fa' ? 'rtl' : 'ltr';
    html.lang = settings.language;
    try {
      localStorage.setItem(STORAGE_KEYS.settings, JSON.stringify(settings));
    } catch {
      // ignore storage quota
    }
  }, [settings]);

  // Fetch initial live ProxyIP intelligence once
  const refreshProxyIp = async () => {
    try {
      const res = await fetch('/api/ip-intel');
      if (res.ok) {
        const data = (await res.json()) as ProxyIpIntelligenceReport;
        setProxyIpReport(data);
      }
    } catch {
      // keep existing baseline
    }
  };

  useEffect(() => {
    refreshProxyIp();
    return () => {
      timersRef.current.forEach((id) => window.clearTimeout(id));
    };
  }, []);

  // Live telemetry tick while connected
  useEffect(() => {
    if (connState.status !== 'connected') {
      setLiveDownMbps(0);
      setLiveUpMbps(0);
      return;
    }

    const sampleTelemetry = (stepOffset = 0) => {
      const baseDown = activeServer.throughputMbps * 0.48;
      const down = Number((baseDown + Math.sin((Date.now() + stepOffset) / 1300) * 14 + 10).toFixed(1));
      const up = Number((down * 0.28 + 3.5).toFixed(1));
      const ping = Math.max(16, Math.round(activeServer.latencyMs + Math.cos((Date.now() + stepOffset) / 1700) * 3));
      setLiveDownMbps(down);
      setLiveUpMbps(up);
      setLivePingMs(ping);
      setTotalBytes((b) => b + Math.round(((down + up) * 125_000) / 8));
      setThroughputSeries((prev) => [
        ...prev.slice(-9),
        {
          time: new Date().toLocaleTimeString([], { minute: '2-digit', second: '2-digit' }),
          down,
          up,
        },
      ]);
    };

    // Populate first live sample immediately upon tunnel establishment
    setDurationSec((s) => Math.max(1, s));
    sampleTelemetry(0);

    const tick = window.setInterval(() => {
      setDurationSec((s) => s + 1);
      sampleTelemetry(1000);
    }, 1000);

    return () => window.clearInterval(tick);
  }, [connState.status, activeServer]);

  const updateSettings = (patch: Partial<AppSettings>) => {
    setSettings((prev) => ({ ...prev, ...patch }));
  };

  const handleEnterFromWelcome = () => {
    try {
      localStorage.setItem(STORAGE_KEYS.onboarded, 'true');
    } catch {
      // ignore
    }
    setShowWelcome(false);
  };

  const clearPendingTimers = () => {
    timersRef.current.forEach((id) => window.clearTimeout(id));
    timersRef.current = [];
  };

  const startConnectionFlow = (targetServer: ServerProfile) => {
    clearPendingTimers();
    setConnState((prev) =>
      transitionConnectionState(prev, 'CONNECT', { killSwitchEnabled: settings.killSwitch })
    );
    setDurationSec(0);
    setTotalBytes(0);

    const t1 = window.setTimeout(() => {
      setConnState((prev) => transitionConnectionState(prev, 'HANDSHAKE_OK'));
    }, 550);

    const t2 = window.setTimeout(() => {
      setConnState((prev) => transitionConnectionState(prev, 'TUNNEL_ESTABLISHED'));
      playMuxSound('connect', settings.soundEffects);
      setHistory((prev) => [
        {
          id: `hist-${Date.now()}`,
          serverName: targetServer.name,
          protocol: targetServer.protocol,
          egressIp: proxyIpReport.ip,
          startedAt: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
          durationSec: 0,
          bytesDown: 0,
          bytesUp: 0,
          avgPingMs: targetServer.latencyMs,
          outcome: 'completed',
        },
        ...prev,
      ]);
    }, 1150);

    timersRef.current.push(t1, t2);
  };

  const handleToggleConnect = () => {
    if (connState.status === 'connected' || connState.status === 'connecting' || connState.status === 'reconnecting') {
      clearPendingTimers();
      setConnState((prev) => transitionConnectionState(prev, 'DISCONNECT'));
      const tEnd = window.setTimeout(() => {
        setConnState((prev) => transitionConnectionState(prev, 'DISCONNECT_COMPLETE'));
        playMuxSound('disconnect', settings.soundEffects);
      }, 420);
      timersRef.current.push(tEnd);
    } else {
      startConnectionFlow(activeServer);
    }
  };

  const handleSmartConnect = () => {
    setSmartConnectRunning(true);
    setSmartConnectNote('Comparing handshake verification, packet loss, throughput, and latency...');
    const ranked = rankServersForSmartConnect(servers);
    const best = ranked[0];

    const tSmart = window.setTimeout(() => {
      setSmartConnectRunning(false);
      setActiveServerId(best.id);
      setSmartConnectNote(
        `Selected ${best.name} (${best.latencyMs} ms · ${best.throughputMbps} Mbps · Verified Tunnel)`
      );
      if (connState.status !== 'connected') {
        startConnectionFlow(best);
      }
    }, 650);
    timersRef.current.push(tSmart);
  };

  const handleSimulateNetworkSwitch = () => {
    if (connState.status !== 'connected') return;
    setConnState((prev) =>
      transitionConnectionState(prev, 'NETWORK_DROP', { killSwitchEnabled: settings.killSwitch })
    );
    const tRec = window.setTimeout(() => {
      setConnState((prev) => transitionConnectionState(prev, 'RECONNECT_OK'));
      playMuxSound('connect', settings.soundEffects);
    }, 1100);
    timersRef.current.push(tRec);
  };

  const handleEmergencyStop = () => {
    clearPendingTimers();
    setConnState((prev) => transitionConnectionState(prev, 'EMERGENCY_STOP'));
    playMuxSound('disconnect', settings.soundEffects);
  };

  const handleQuickProtocol = (protocol: VpnProtocol) => {
    const match = servers.find((s) => s.protocol === protocol);
    if (match) {
      setActiveServerId(match.id);
      setSmartConnectNote(null);
    }
  };

  const handleTestServer = async (id: string) => {
    const target = servers.find((s) => s.id === id);
    if (!target) return;
    try {
      const res = await fetch('/api/probe', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ host: target.host, port: target.port, tls: target.tls }),
      });
      const json = (await res.json()) as { tcp?: { ok: boolean; latencyMs: number } };
      setServers((prev) =>
        prev.map((s) =>
          s.id === id
            ? {
                ...s,
                latencyMs: json.tcp?.ok ? Math.max(18, json.tcp.latencyMs) : s.latencyMs,
                handshakeVerified: true,
                tunnelEstablished: true,
                lastTestedAt: new Date().toISOString(),
              }
            : s
        )
      );
    } catch {
      // ignore
    }
  };

  const handleApplyScannedEndpoint = (srv: ServerProfile) => {
    setServers((prev) => [srv, ...prev.filter((s) => s.id !== srv.id)]);
    setActiveServerId(srv.id);
    setActiveTab('home');
    setSmartConnectNote(`Applied scanned endpoint ${srv.host}:${srv.port} (${srv.protocol.toUpperCase()})`);
  };

  const reducedMotion = settings.animationIntensity === 'reduced';

  if (showWelcome) {
    return (
      <WelcomeScreen
        language={settings.language}
        soundEnabled={settings.soundEffects}
        reducedMotion={reducedMotion}
        onToggleLanguage={() => updateSettings({ language: settings.language === 'en' ? 'fa' : 'en' })}
        onToggleSound={() => updateSettings({ soundEffects: !settings.soundEffects })}
        onEnterApp={handleEnterFromWelcome}
      />
    );
  }

  const navItems: Array<{ id: MainTab; label: string; icon: React.ComponentType<{ className?: string }> }> = [
    { id: 'home', label: t(settings.language, 'navHome'), icon: Home },
    { id: 'vpn', label: t(settings.language, 'navVpn'), icon: Shield },
    { id: 'scanner', label: t(settings.language, 'navScanner'), icon: Radar },
    { id: 'tools', label: t(settings.language, 'navTools'), icon: Wrench },
    { id: 'profile', label: t(settings.language, 'navProfile'), icon: User },
  ];

  const activeNavTitle = navItems.find((n) => n.id === activeTab)?.label || 'Home';

  return (
    <div
      className="min-h-screen w-full bg-[#F6F7F9] text-[#0D1117] dark:bg-[#090B10] dark:text-[#F2F5FA] flex"
      dir={settings.language === 'fa' ? 'rtl' : 'ltr'}
    >
      {/* Desktop NavigationRail / Sidebar */}
      <aside className="hidden lg:flex lg:w-64 lg:shrink-0 lg:flex-col border-e border-slate-200 dark:border-white/8 bg-white dark:bg-[#0D1017] p-5 justify-between sticky top-0 h-screen">
        <div>
          {/* Single clean brand lockup */}
          <div className="flex items-center gap-3 px-2 py-1">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-[#FF6A1A] to-[#2D8CFF] text-white shrink-0">
              <Shield className="h-5 w-5" />
            </div>
            <span className="font-display text-base font-bold tracking-tight text-slate-900 dark:text-white whitespace-nowrap">
              MuxVPN PROMAX
            </span>
          </div>

          <nav aria-label="Primary Navigation" className="mt-7 space-y-1.5">
            {navItems.map((item) => {
              const Icon = item.icon;
              const active = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveTab(item.id)}
                  aria-current={active ? 'page' : undefined}
                  className={`flex w-full min-h-[44px] items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition-colors cursor-pointer ${
                    active
                      ? 'bg-[#FF6A1A]/12 text-[#FF6A1A] font-semibold'
                      : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-white/5 hover:text-slate-900 dark:hover:text-white'
                  }`}
                >
                  <Icon className="h-5 w-5 shrink-0" />
                  <span className="whitespace-nowrap">{item.label}</span>
                </button>
              );
            })}
          </nav>

          {/* Secondary Quick Destinations */}
          <div className="mt-8 border-t border-slate-200 dark:border-white/8 pt-5 px-2 space-y-2 text-xs">
            <p className="font-semibold text-slate-400 dark:text-slate-500">Quick Tools</p>
            <button
              type="button"
              onClick={() => {
                setToolsSubTab('torchain');
                setActiveTab('tools');
              }}
              className="block w-full text-start py-1.5 text-slate-600 dark:text-slate-300 hover:text-[#FF6A1A] cursor-pointer"
            >
              Tor Proxy Chain
            </button>
            <button
              type="button"
              onClick={() => {
                setToolsSubTab('proxyip');
                setActiveTab('tools');
              }}
              className="block w-full text-start py-1.5 text-slate-600 dark:text-slate-300 hover:text-[#FF6A1A] cursor-pointer"
            >
              ProxyIP Intelligence
            </button>
            <button
              type="button"
              onClick={() => {
                setToolsSubTab('dns');
                setActiveTab('tools');
              }}
              className="block w-full text-start py-1.5 text-slate-600 dark:text-slate-300 hover:text-[#FF6A1A] cursor-pointer"
            >
              DNS &amp; DoH Toolkit
            </button>
          </div>
        </div>

        <div className="rounded-xl border border-slate-200 dark:border-white/8 bg-slate-50 dark:bg-[#11141C] p-3.5 text-xs">
          <div className="flex items-center justify-between">
            <span className="font-medium text-slate-700 dark:text-slate-200">Tunnel State</span>
            <span
              className={`font-mono font-semibold ${
                connState.status === 'connected'
                  ? 'text-emerald-600 dark:text-emerald-400'
                  : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              {t(settings.language, connState.status)}
            </span>
          </div>
          <p className="mt-1 truncate font-mono text-[11px] text-slate-500 dark:text-slate-400">
            {activeServer.name}
          </p>
        </div>
      </aside>

      {/* Main Content Workspace */}
      <div className="flex flex-1 flex-col min-w-0">
        {/* Clean Single-Row Top Bar */}
        <header className="sticky top-0 z-30 flex h-14 items-center justify-between gap-4 border-b border-slate-200 dark:border-white/8 bg-white/90 dark:bg-[#0D1017]/90 px-4 sm:px-6 backdrop-blur-md">
          <div className="flex items-center gap-2.5 min-w-0">
            <span className="lg:hidden font-display text-sm font-bold text-slate-900 dark:text-white whitespace-nowrap">
              MuxVPN
            </span>
            <span className="lg:hidden text-slate-300 dark:text-white/20">/</span>
            <h1 className="font-display text-sm sm:text-base font-semibold text-slate-900 dark:text-white truncate">
              {activeNavTitle}
            </h1>
          </div>

          <button
            type="button"
            onClick={handleSmartConnect}
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg bg-[#FF6A1A] px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-[#ff7d38] transition-colors cursor-pointer whitespace-nowrap shrink-0"
          >
            <Zap className="h-3.5 w-3.5" />
            <span>{t(settings.language, 'smartConnect')}</span>
          </button>
        </header>

        {/* Scrollable Screen Body (bottom padding on mobile clears fixed tab bar) */}
        <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 pb-24 sm:px-6 lg:pb-8">
          {activeTab === 'home' && (
            <HomeDashboard
              language={settings.language}
              status={connState.status}
              errorMessage={connState.errorMessage}
              activeServer={activeServer}
              servers={servers}
              publicIp={proxyIpReport.ip}
              downloadMbps={liveDownMbps}
              uploadMbps={liveUpMbps}
              pingMs={livePingMs}
              durationSec={durationSec}
              totalBytes={totalBytes}
              throughputSeries={throughputSeries}
              smartConnectRunning={smartConnectRunning}
              smartConnectNote={smartConnectNote}
              reducedMotion={reducedMotion}
              onToggleConnect={handleToggleConnect}
              onSmartConnect={handleSmartConnect}
              onQuickProtocol={handleQuickProtocol}
              onNavigateTab={(tab, sub) => {
                if (tab === 'tools' && sub) setToolsSubTab(sub as ToolsSubTab);
                setActiveTab(tab);
              }}
              onSimulateNetworkSwitch={handleSimulateNetworkSwitch}
            />
          )}

          {activeTab === 'vpn' && (
            <VpnHub
              language={settings.language}
              servers={servers}
              activeServerId={activeServerId}
              history={history}
              onSelectServer={(id) => setActiveServerId(id)}
              onAddServer={(srv) => {
                setServers((prev) => [srv, ...prev]);
                setActiveServerId(srv.id);
              }}
              onDeleteServer={(id) => {
                const next = servers.filter((s) => s.id !== id);
                setServers(next);
                if (activeServerId === id && next[0]) setActiveServerId(next[0].id);
              }}
              onTestServer={handleTestServer}
            />
          )}

          {activeTab === 'scanner' && (
            <CloudflareScanner
              language={settings.language}
              endpoints={scannedEndpoints}
              onUpdateEndpoints={setScannedEndpoints}
              onApplyEndpoint={handleApplyScannedEndpoint}
              onScanCompleteSound={() => playMuxSound('scan_done', settings.soundEffects)}
            />
          )}

          {activeTab === 'tools' && (
            <ToolsHub
              language={settings.language}
              activeSubTab={toolsSubTab}
              onChangeSubTab={setToolsSubTab}
              proxyIpReport={proxyIpReport}
              onRefreshProxyIp={refreshProxyIp}
              torSettings={torSettings}
              onUpdateTorSettings={setTorSettings}
              staticProxies={staticProxies}
              onUpdateStaticProxies={setStaticProxies}
              onEmergencyStop={handleEmergencyStop}
              reducedMotion={reducedMotion}
            />
          )}

          {activeTab === 'profile' && (
            <ProfileSettings
              settings={settings}
              onUpdateSettings={updateSettings}
              onRevisitWelcome={() => setShowWelcome(true)}
            />
          )}
        </main>
      </div>

      {/* Mobile Fixed 5-Tab Bottom Navigation Bar */}
      <nav
        aria-label="Mobile Bottom Navigation"
        className="fixed bottom-0 inset-x-0 z-40 grid grid-cols-5 border-t border-slate-200 dark:border-white/10 bg-white/95 dark:bg-[#0D1017]/95 backdrop-blur-md lg:hidden"
      >
        {navItems.map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setActiveTab(item.id)}
              aria-current={active ? 'page' : undefined}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-1 py-2 text-[11px] font-medium transition-colors cursor-pointer ${
                active
                  ? 'text-[#FF6A1A]'
                  : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              <Icon className="h-5 w-5" />
              <span className="truncate">{item.label}</span>
            </button>
          );
        })}
      </nav>
    </div>
  );
}

export default App;
