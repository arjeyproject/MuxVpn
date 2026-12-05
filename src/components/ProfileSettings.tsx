import React, { useState } from 'react';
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
  ExternalLink,
  Globe,
  Moon,
  Shield,
  Sparkles,
  Sun,
} from 'lucide-react';
import { AppSettings, Language } from '../core/types';
import { DAILY_USAGE_DATA, PROTOCOL_DISTRIBUTION } from '../core/seedData';
import { t } from '../core/i18n';

interface ProfileSettingsProps {
  settings: AppSettings;
  onUpdateSettings: (patch: Partial<AppSettings>) => void;
  onRevisitWelcome: () => void;
}

type ProfileSubTab = 'settings' | 'analytics' | 'security' | 'about';

export const ProfileSettings: React.FC<ProfileSettingsProps> = ({
  settings,
  onUpdateSettings,
  onRevisitWelcome,
}) => {
  const [subTab, setSubTab] = useState<ProfileSubTab>('settings');
  const lang: Language = settings.language;

  const ToggleRow = ({
    label,
    desc,
    checked,
    onChange,
  }: {
    label: string;
    desc: string;
    checked: boolean;
    onChange: (next: boolean) => void;
  }) => (
    <div className="flex items-center justify-between gap-4 py-3.5">
      <div>
        <div className="text-sm font-medium text-slate-900 dark:text-white">{label}</div>
        <div className="text-xs text-slate-500 dark:text-slate-400">{desc}</div>
      </div>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={label}
        onClick={() => onChange(!checked)}
        className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors cursor-pointer ${
          checked ? 'bg-[#FF6A1A]' : 'bg-slate-300 dark:bg-white/15'
        }`}
      >
        <span
          className={`inline-block h-4 w-4 transform rounded-full bg-white transition-transform ${
            checked
              ? lang === 'fa'
                ? '-translate-x-6'
                : 'translate-x-6'
              : lang === 'fa'
                ? '-translate-x-1'
                : 'translate-x-1'
          }`}
        />
      </button>
    </div>
  );

  return (
    <div className="space-y-6">
      {/* Sub-navigation */}
      <div className="flex flex-wrap items-center gap-1 rounded-xl bg-slate-100 dark:bg-[#171B26] p-1 w-fit">
        {(
          [
            { id: 'settings', label: t(lang, 'settingsTab') },
            { id: 'analytics', label: t(lang, 'analyticsTab') },
            { id: 'security', label: t(lang, 'securityTab') },
            { id: 'about', label: t(lang, 'aboutTab') },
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

      {/* 1. SETTINGS */}
      {subTab === 'settings' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          {/* General & Appearance */}
          <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6">
            <h2 className="font-display text-base font-bold text-slate-900 dark:text-white pb-3 border-b border-slate-200 dark:border-white/8">
              General, Theme &amp; Language
            </h2>

            <div className="divide-y divide-slate-100 dark:divide-white/6">
              {/* Language Switcher (English + Persian RTL) */}
              <div className="flex items-center justify-between gap-4 py-4">
                <div>
                  <div className="text-sm font-medium text-slate-900 dark:text-white">
                    {t(lang, 'languageLabel')}
                  </div>
                  <div className="text-xs text-slate-500 dark:text-slate-400">
                    English (default LTR) or Persian (فارسی with complete RTL layout)
                  </div>
                </div>
                <div className="flex items-center gap-1 rounded-lg bg-slate-100 dark:bg-[#171B26] p-1">
                  <button
                    type="button"
                    onClick={() => onUpdateSettings({ language: 'en' })}
                    className={`min-h-[34px] rounded-md px-3 text-xs font-semibold cursor-pointer ${
                      settings.language === 'en'
                        ? 'bg-white dark:bg-[#11141C] text-slate-900 dark:text-white shadow-sm'
                        : 'text-slate-500'
                    }`}
                  >
                    English
                  </button>
                  <button
                    type="button"
                    onClick={() => onUpdateSettings({ language: 'fa' })}
                    className={`min-h-[34px] rounded-md px-3 text-xs font-semibold cursor-pointer ${
                      settings.language === 'fa'
                        ? 'bg-white dark:bg-[#11141C] text-slate-900 dark:text-white shadow-sm'
                        : 'text-slate-500'
                    }`}
                  >
                    فارسی (RTL)
                  </button>
                </div>
              </div>

              {/* Theme Switcher */}
              <div className="flex items-center justify-between gap-4 py-4">
                <div>
                  <div className="text-sm font-medium text-slate-900 dark:text-white">Theme Appearance</div>
                  <div className="text-xs text-slate-500 dark:text-slate-400">
                    Switch between Deep Graphite Dark Mode and Crisp Light Mode
                  </div>
                </div>
                <div className="flex items-center gap-1 rounded-lg bg-slate-100 dark:bg-[#171B26] p-1">
                  <button
                    type="button"
                    onClick={() => onUpdateSettings({ theme: 'dark' })}
                    className={`inline-flex min-h-[34px] items-center gap-1.5 rounded-md px-3 text-xs font-semibold cursor-pointer ${
                      settings.theme === 'dark'
                        ? 'bg-[#11141C] text-white shadow-sm'
                        : 'text-slate-500'
                    }`}
                  >
                    <Moon className="h-3.5 w-3.5" />
                    <span>{t(lang, 'darkMode')}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onUpdateSettings({ theme: 'light' })}
                    className={`inline-flex min-h-[34px] items-center gap-1.5 rounded-md px-3 text-xs font-semibold cursor-pointer ${
                      settings.theme === 'light'
                        ? 'bg-white text-slate-900 shadow-sm'
                        : 'text-slate-500'
                    }`}
                  >
                    <Sun className="h-3.5 w-3.5" />
                    <span>{t(lang, 'lightMode')}</span>
                  </button>
                </div>
              </div>

              <ToggleRow
                label="Audio Feedback"
                desc="Subtle synthesized cues on welcome, tunnel establish, and scan completion"
                checked={settings.soundEffects}
                onChange={(v) => onUpdateSettings({ soundEffects: v })}
              />

              <ToggleRow
                label="Haptic Feedback"
                desc="Tactile vibration cues on Android navigation and connect events"
                checked={settings.haptics}
                onChange={(v) => onUpdateSettings({ haptics: v })}
              />

              <div className="flex items-center justify-between gap-4 py-3.5">
                <div>
                  <div className="text-sm font-medium text-slate-900 dark:text-white">Animation Intensity</div>
                  <div className="text-xs text-slate-500 dark:text-slate-400">
                    Optimize motion for low-end devices or reduced-motion accessibility
                  </div>
                </div>
                <select
                  aria-label="Animation intensity"
                  value={settings.animationIntensity}
                  onChange={(e) =>
                    onUpdateSettings({
                      animationIntensity: e.target.value as AppSettings['animationIntensity'],
                    })
                  }
                  className="min-h-[36px] rounded-lg border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] px-2.5 text-xs text-slate-900 dark:text-white"
                >
                  <option value="full">Full Cinematic</option>
                  <option value="balanced">Balanced</option>
                  <option value="reduced">Reduced Motion</option>
                </select>
              </div>
            </div>

            <div className="mt-5 pt-4 border-t border-slate-200 dark:border-white/8">
              <button
                type="button"
                onClick={onRevisitWelcome}
                className="w-full min-h-[42px] rounded-xl border border-[#FF6A1A]/40 bg-[#FF6A1A]/10 px-4 py-2 text-xs font-semibold text-[#FF6A1A] hover:bg-[#FF6A1A] hover:text-white transition-colors cursor-pointer"
              >
                {t(lang, 'revisitWelcome')}
              </button>
            </div>
          </section>

          {/* VPN & Scanner Engine Settings */}
          <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6">
            <h2 className="font-display text-base font-bold text-slate-900 dark:text-white pb-3 border-b border-slate-200 dark:border-white/8">
              VPN Engine &amp; Scanner Parameters
            </h2>

            <div className="divide-y divide-slate-100 dark:divide-white/6">
              <ToggleRow
                label="Kill Switch (Fail-Closed)"
                desc="Block unencrypted egress traffic whenever tunnel renegotiates or drops"
                checked={settings.killSwitch}
                onChange={(v) => onUpdateSettings({ killSwitch: v })}
              />
              <ToggleRow
                label="Automatic Reconnection"
                desc="Seamless recovery during Wi-Fi to mobile cellular handover"
                checked={settings.autoReconnect}
                onChange={(v) => onUpdateSettings({ autoReconnect: v })}
              />
              <ToggleRow
                label="IPv6 Tunnel Routing"
                desc="Route IPv6 packets inside VPN tunnel to prevent dual-stack leaks"
                checked={settings.enableIpv6}
                onChange={(v) => onUpdateSettings({ enableIpv6: v })}
              />
              <ToggleRow
                label="Split Tunneling"
                desc="Allow selected local apps to bypass the encrypted tunnel"
                checked={settings.splitTunneling}
                onChange={(v) => onUpdateSettings({ splitTunneling: v })}
              />

              <div className="grid grid-cols-2 gap-4 py-4">
                <div>
                  <label htmlFor="mtu-input" className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">
                    Tunnel MTU (1280–1500)
                  </label>
                  <input
                    id="mtu-input"
                    type="number"
                    min={1280}
                    max={1500}
                    value={settings.mtu}
                    onChange={(e) => onUpdateSettings({ mtu: Number(e.target.value) })}
                    className="w-full min-h-[38px] rounded-lg border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] px-3 font-mono text-xs text-slate-900 dark:text-white"
                  />
                </div>
                <div>
                  <label htmlFor="scanner-conc-input" className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">
                    Scanner Concurrency
                  </label>
                  <input
                    id="scanner-conc-input"
                    type="number"
                    min={1}
                    max={32}
                    value={settings.scannerConcurrency}
                    onChange={(e) => onUpdateSettings({ scannerConcurrency: Number(e.target.value) })}
                    className="w-full min-h-[38px] rounded-lg border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] px-3 font-mono text-xs text-slate-900 dark:text-white"
                  />
                </div>
              </div>
            </div>
          </section>
        </div>
      )}

      {/* 2. STATISTICS & ANALYTICS */}
      {subTab === 'analytics' && (
        <div className="space-y-6">
          <div className="grid grid-cols-2 gap-4 sm:grid-cols-4">
            {[
              ['Monthly Traffic', '18.6 GB'],
              ['Connection Reliability', '99.6%'],
              ['Avg Verified Ping', '39 ms'],
              ['Active Sessions (7d)', '87'],
            ].map(([label, val]) => (
              <div
                key={label}
                className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-5"
              >
                <div className="text-xs text-slate-500 dark:text-slate-400">{label}</div>
                <div className="mt-1.5 font-mono text-2xl font-bold text-slate-900 dark:text-white tabular-nums">
                  {val}
                </div>
              </div>
            ))}
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <section className="lg:col-span-8 rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6">
              <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-white mb-4">
                Daily Encrypted Data Usage (GB)
              </h3>
              <div className="h-60 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={DAILY_USAGE_DATA} margin={{ top: 6, right: 10, left: -16, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.14)" vertical={false} />
                    <XAxis dataKey="day" tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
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
                    <Bar dataKey="downGb" name="Download (GB)" fill="#2D8CFF" radius={[4, 4, 0, 0]} />
                    <Bar dataKey="upGb" name="Upload (GB)" fill="#FF6A1A" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </section>

            <section className="lg:col-span-4 rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6">
              <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-white mb-4">
                Protocol Session Share
              </h3>
              <div className="space-y-4">
                {PROTOCOL_DISTRIBUTION.map((p) => (
                  <div key={p.name}>
                    <div className="flex justify-between text-xs mb-1">
                      <span className="font-medium text-slate-800 dark:text-slate-200">{p.name}</span>
                      <span className="font-mono text-slate-500">{p.share}% ({p.sessions})</span>
                    </div>
                    <div className="h-2 w-full rounded-full bg-slate-100 dark:bg-white/10 overflow-hidden">
                      <div className="h-full bg-[#2D8CFF]" style={{ width: `${p.share}%` }} />
                    </div>
                  </div>
                ))}
              </div>
            </section>
          </div>
        </div>
      )}

      {/* 3. SECURITY & PRIVACY */}
      {subTab === 'security' && (
        <section className="rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6 space-y-4">
          <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
            Security Architecture &amp; Privacy Guarantees
          </h2>
          <div className="divide-y divide-slate-100 dark:divide-white/6">
            <ToggleRow
              label="Android Keystore Hardware-Backed Encryption"
              desc="Private WireGuard keys and proxy auth credentials stored in AES-256-GCM EncryptedSharedPreferences"
              checked={settings.keystoreEncryption}
              onChange={(v) => onUpdateSettings({ keystoreEncryption: v })}
            />
            <ToggleRow
              label="Redacted Diagnostic Logs"
              desc="Automatically strip private keys, passwords, and proxy userinfo from diagnostic output"
              checked={settings.redactedDiagnostics}
              onChange={(v) => onUpdateSettings({ redactedDiagnostics: v })}
            />
          </div>
          <div className="rounded-xl border border-slate-200 dark:border-white/10 bg-slate-50 dark:bg-[#090B10] p-4 text-xs leading-relaxed text-slate-600 dark:text-slate-300 space-y-2">
            <p>
              <strong>Zero Browsing History Collection:</strong> MuxVPN PROMAX does not collect, log, or transmit browsing history, DNS queries, or proxy credentials to external servers.
            </p>
            <p>
              <strong>No Fake Verification or Credential Harvesting:</strong> The CyberMux welcome emblem is purely decorative and never locks functionality or requests YouTube/Google sign-in.
            </p>
          </div>
        </section>
      )}

      {/* 4. ABOUT CYBERMUX & OPEN-SOURCE LICENSES */}
      {subTab === 'about' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <section className="lg:col-span-7 rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6 space-y-5">
            <div className="flex items-center gap-4">
              <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-br from-[#FF6A1A] to-[#2D8CFF] text-white">
                <Shield className="h-7 w-7" />
              </div>
              <div>
                <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                  MuxVPN PROMAX · v2.0.0
                </h2>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Engineered for Freedom by CyberMux · AGPL-3.0-or-later
                </p>
              </div>
            </div>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
              <a
                href="https://www.youtube.com/@CyberMux"
                target="_blank"
                rel="noopener noreferrer"
                className="flex items-center justify-between rounded-xl border border-slate-200 dark:border-white/10 p-3.5 text-xs font-semibold text-slate-900 dark:text-white hover:border-[#FF6A1A] transition-colors"
              >
                <span>CyberMux YouTube</span>
                <ExternalLink className="h-4 w-4 text-[#FF6A1A]" />
              </a>
              <a
                href="https://t.me/Cyber_Mux"
                target="_blank"
                rel="noopener noreferrer"
                className="flex items-center justify-between rounded-xl border border-slate-200 dark:border-white/10 p-3.5 text-xs font-semibold text-slate-900 dark:text-white hover:border-[#2D8CFF] transition-colors"
              >
                <span>Telegram Channel</span>
                <ExternalLink className="h-4 w-4 text-[#2D8CFF]" />
              </a>
              <a
                href="https://t.me/ArJeyDev"
                target="_blank"
                rel="noopener noreferrer"
                className="flex items-center justify-between rounded-xl border border-slate-200 dark:border-white/10 p-3.5 text-xs font-semibold text-slate-900 dark:text-white hover:border-violet-500 transition-colors"
              >
                <span>Developer Support</span>
                <ExternalLink className="h-4 w-4 text-violet-500" />
              </a>
            </div>

            <div className="space-y-2 border-t border-slate-200 dark:border-white/8 pt-4 text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
              <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-white">
                Upstream Attribution &amp; AGPL-3.0 Compliance
              </h3>
              <p>
                Derived from <strong>QW-AI-Code/Aether</strong> (Copyright © 2026 Aether Mobile contributors, licensed under GNU AGPL-3.0-or-later). All upstream copyright notices, license obligations, and corresponding source offers are preserved in <code>LICENSE</code> and <code>THIRD_PARTY_NOTICES.md</code>.
              </p>
              <ul className="list-disc ps-5 space-y-1 text-slate-500 dark:text-slate-400">
                <li>hev-socks5-tunnel (Apache-2.0 / MIT)</li>
                <li>Xray-core v25.12.8 (MPL-2.0)</li>
                <li>Arti Tor crates tor-chanmgr / tor-dirclient 0.46.0 (MIT OR Apache-2.0)</li>
                <li>Psiphon Tunnel Core (GPL-3.0)</li>
                <li>ZXing Core 3.5.3 &amp; kotlinx.serialization-json 1.7.3 (Apache-2.0)</li>
              </ul>
            </div>
          </section>

          <section className="lg:col-span-5 rounded-2xl border border-slate-200 dark:border-white/8 bg-white dark:bg-[#11141C] p-6 space-y-4">
            <h3 className="font-display text-base font-semibold text-slate-900 dark:text-white">
              Release Notes · v2.0.0 PROMAX
            </h3>
            <ul className="space-y-2.5 text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
              <li>• CyberMux cinematic onboarding with decorative 3D shield, particle canvas, and optional audio cues.</li>
              <li>• Cloudflare Endpoint Intelligence with separated Consumer WARP, Zero Trust WireGuard, and MASQUE profiles plus explainable 0–100 scoring.</li>
              <li>• Tor Proxy Chain with 4 verifiable topologies, real-time hop visualization, static-egress manager, and strict fail-closed controls.</li>
              <li>• ProxyIP Intelligence, live DNS/DoH Toolkit, authorized TCP/TLS diagnostics, and AES-256-GCM encrypted backups.</li>
              <li>• Full English &amp; Persian (RTL) localization and Light/Dark theme system.</li>
            </ul>
          </section>
        </div>
      )}
    </div>
  );
};
