import React, { useEffect, useRef } from 'react';
import { motion } from 'framer-motion';
import { ArrowRight, ExternalLink, Globe, Lock, Shield, Volume2, VolumeX } from 'lucide-react';
import { Language } from '../core/types';
import { t } from '../core/i18n';
import { playMuxSound } from '../core/soundEffects';

interface WelcomeScreenProps {
  language: Language;
  soundEnabled: boolean;
  reducedMotion: boolean;
  onToggleLanguage: () => void;
  onToggleSound: () => void;
  onEnterApp: () => void;
}

export const WelcomeScreen: React.FC<WelcomeScreenProps> = ({
  language,
  soundEnabled,
  reducedMotion,
  onToggleLanguage,
  onToggleSound,
  onEnterApp,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    if (reducedMotion) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    const resize = () => {
      canvas.width = window.innerWidth;
      canvas.height = window.innerHeight;
    };
    resize();
    window.addEventListener('resize', resize);

    const particles = Array.from({ length: 38 }, (_, i) => ({
      x: (i * 97) % window.innerWidth,
      y: (i * 151) % window.innerHeight,
      vx: ((i % 5) - 2) * 0.18 + 0.08,
      vy: ((i % 3) - 1) * 0.14 - 0.06,
      r: 1.2 + (i % 3) * 0.65,
      accent: i % 3 === 0 ? '255, 106, 26' : i % 3 === 1 ? '45, 140, 255' : '168, 85, 247',
    }));

    const render = () => {
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      for (const p of particles) {
        p.x = (p.x + p.vx + canvas.width) % canvas.width;
        p.y = (p.y + p.vy + canvas.height) % canvas.height;
        ctx.beginPath();
        ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
        ctx.fillStyle = `rgba(${p.accent}, 0.45)`;
        ctx.fill();
      }
      rafId = requestAnimationFrame(render);
    };

    rafId = requestAnimationFrame(render);
    return () => {
      cancelAnimationFrame(rafId);
      window.removeEventListener('resize', resize);
    };
  }, [reducedMotion]);

  const handleEnter = () => {
    playMuxSound('welcome', soundEnabled);
    onEnterApp();
  };

  return (
    <div
      className="relative min-h-screen w-full overflow-hidden bg-[#090B10] text-[#F2F5FA] flex flex-col"
      dir={language === 'fa' ? 'rtl' : 'ltr'}
    >
      {/* Generated architectural graphite backdrop with measured contrast scrim */}
      <img
        src="/src/assets/images/cybermux_welcome_backdrop_1796459461417.jpg"
        alt=""
        aria-hidden="true"
        referrerPolicy="no-referrer"
        className="pointer-events-none absolute inset-0 h-full w-full object-cover opacity-50"
      />
      <div
        className="pointer-events-none absolute inset-0 bg-gradient-to-b from-[#090B10]/85 via-[#090B10]/70 to-[#090B10]"
        aria-hidden="true"
      />
      <div
        className="pointer-events-none absolute -top-24 left-1/2 -translate-x-1/2 h-[420px] w-[720px] rounded-full bg-[radial-gradient(ellipse_at_center,rgba(255,106,26,0.16),rgba(45,140,255,0.08)_45%,transparent_72%)] blur-2xl"
        aria-hidden="true"
      />

      {/* Smooth floating cybernetic particle layer */}
      <canvas
        ref={canvasRef}
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 h-full w-full"
      />

      {/* Top minimal utility bar */}
      <header className="relative z-10 mx-auto flex w-full max-w-6xl items-center justify-between gap-6 px-6 py-5">
        <div className="flex items-center gap-3 whitespace-nowrap shrink-0">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-[#FF6A1A] to-[#2D8CFF] text-white shadow-lg shadow-[#FF6A1A]/20">
            <Shield className="h-5 w-5" aria-hidden="true" />
          </div>
          <span className="font-display text-lg font-bold tracking-tight text-white">
            MuxVPN PROMAX
          </span>
        </div>

        <div className="flex items-center gap-3 shrink-0">
          <button
            type="button"
            onClick={onToggleSound}
            aria-label={soundEnabled ? t(language, 'soundOn') : t(language, 'soundOff')}
            className="inline-flex min-h-[40px] items-center gap-2 rounded-lg border border-white/10 bg-white/5 px-3.5 py-2 text-xs font-medium text-slate-200 transition-colors hover:bg-white/10 whitespace-nowrap shrink-0"
          >
            {soundEnabled ? <Volume2 className="h-4 w-4 text-[#FF6A1A]" /> : <VolumeX className="h-4 w-4 text-slate-400" />}
            <span>{soundEnabled ? t(language, 'soundOn') : t(language, 'soundOff')}</span>
          </button>

          <button
            type="button"
            onClick={onToggleLanguage}
            aria-label="Switch language"
            className="inline-flex min-h-[40px] items-center gap-2 rounded-lg border border-white/10 bg-white/5 px-3.5 py-2 text-xs font-medium text-slate-200 transition-colors hover:bg-white/10 whitespace-nowrap shrink-0"
          >
            <Globe className="h-4 w-4 text-[#2D8CFF]" />
            <span>{language === 'en' ? 'فارسی' : 'English'}</span>
          </button>
        </div>
      </header>

      {/* Center cinematic showcase */}
      <main className="relative z-10 mx-auto flex flex-1 w-full max-w-6xl flex-col items-center justify-center px-6 py-8 lg:grid lg:grid-cols-12 lg:gap-12">
        {/* Left: 3D-Inspired Shield & Large Animated Decorative Lock */}
        <motion.div
          initial={reducedMotion ? false : { opacity: 0, scale: 0.94, y: 18 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          transition={{ duration: 0.55, ease: [0.16, 1, 0.3, 1] }}
          className="relative flex flex-col items-center justify-center lg:col-span-5 mb-8 lg:mb-0"
        >
          <div className="relative flex h-72 w-72 sm:h-80 sm:w-80 items-center justify-center">
            {/* Rotating precision ring */}
            <motion.div
              animate={reducedMotion ? undefined : { rotate: 360 }}
              transition={{ duration: 28, repeat: Infinity, ease: 'linear' }}
              className="absolute inset-0 rounded-full border border-white/10"
              style={{
                background:
                  'conic-gradient(from 0deg, rgba(255,106,26,0.38), rgba(45,140,255,0.22), rgba(139,92,246,0.24), transparent 65%)',
                maskImage: 'radial-gradient(closest-side, transparent 96%, black 98%)',
                WebkitMaskImage: 'radial-gradient(closest-side, transparent 96%, black 98%)',
              }}
            />

            {/* Sculptural 3D metallic shield artwork */}
            <div className="relative h-60 w-60 sm:h-64 sm:w-64 overflow-hidden rounded-3xl border border-white/12 bg-[#11141C] shadow-2xl shadow-black/60">
              <img
                src="/src/assets/images/cybermux_shield_emblem_1796459463670.jpg"
                alt="MuxVPN 3D Metallic Cryptographic Shield"
                referrerPolicy="no-referrer"
                className="h-full w-full object-cover"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-[#090B10]/80 via-transparent to-transparent" />
            </div>

            {/* Large Animated Decorative Lock Overlay */}
            <motion.div
              initial={reducedMotion ? false : { y: 12, opacity: 0 }}
              animate={reducedMotion ? { opacity: 1 } : { y: [0, -6, 0], opacity: 1 }}
              transition={{
                y: { duration: 4, repeat: Infinity, ease: 'easeInOut' },
                opacity: { duration: 0.5, delay: 0.2 },
              }}
              aria-hidden="true"
              className="absolute -bottom-3 flex h-20 w-20 items-center justify-center rounded-2xl border border-[#FF6A1A]/40 bg-[#11141C]/95 shadow-xl shadow-[#FF6A1A]/20 backdrop-blur-md"
            >
              <Lock className="h-9 w-9 text-[#FF6A1A]" strokeWidth={2.2} />
            </motion.div>
          </div>

          <p className="mt-8 max-w-xs text-center text-xs leading-relaxed text-slate-400">
            {t(language, 'decorativeLockNote')}
          </p>
        </motion.div>

        {/* Right: Editorial Typography & CyberMux Actions */}
        <motion.div
          initial={reducedMotion ? false : { opacity: 0, y: 16 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.55, delay: 0.1, ease: [0.16, 1, 0.3, 1] }}
          className="flex flex-col items-center text-center lg:col-span-7 lg:items-start lg:text-start"
        >
          <p className="text-sm font-medium tracking-wide text-[#FF6A1A]">
            {t(language, 'cybermux')} · AGPL-3.0 Open Source
          </p>

          <h1
            className="mt-3 font-display text-4xl font-bold tracking-tight text-white sm:text-5xl lg:text-6xl"
            style={{ textWrap: 'balance' }}
          >
            {t(language, 'welcomeHeadline')}
          </h1>

          <p className="mt-4 max-w-xl text-lg leading-relaxed text-slate-300 sm:text-xl">
            {t(language, 'welcomeSubheadline')}
          </p>

          <div className="mt-6 flex flex-wrap items-center justify-center gap-x-3 gap-y-1.5 text-xs text-slate-400 lg:justify-start">
            <span className="whitespace-nowrap">WireGuard &amp; WARP MASQUE</span>
            <span aria-hidden="true" className="text-slate-600">·</span>
            <span className="whitespace-nowrap">Xray REALITY</span>
            <span aria-hidden="true" className="text-slate-600">·</span>
            <span className="whitespace-nowrap">Tor Proxy Chain</span>
            <span aria-hidden="true" className="text-slate-600">·</span>
            <span className="whitespace-nowrap">Cloudflare Scanner</span>
          </div>

          {/* Tasteful CyberMux Community Support Block */}
          <div className="mt-8 w-full max-w-xl rounded-2xl border border-white/10 bg-[#11141C]/90 p-6 backdrop-blur-md">
            <h2 className="font-display text-base font-semibold text-white">
              {t(language, 'supportTitle')}
            </h2>
            <p className="mt-1.5 text-sm leading-relaxed text-slate-300">
              {t(language, 'supportDesc')}
            </p>

            <div className="mt-5 flex flex-col gap-3 sm:flex-row sm:items-center">
              <a
                href="https://www.youtube.com/@CyberMux"
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex min-h-[48px] flex-1 items-center justify-center gap-2.5 rounded-xl bg-[#FF6A1A] px-6 py-3 text-sm font-semibold text-white shadow-lg shadow-[#FF6A1A]/25 transition-all hover:bg-[#ff7d38] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FF6A1A] whitespace-nowrap"
              >
                <span>{t(language, 'subscribeYoutube')}</span>
                <ExternalLink className="h-4 w-4 shrink-0" />
              </a>

              <button
                type="button"
                onClick={handleEnter}
                className="inline-flex min-h-[48px] flex-1 items-center justify-center gap-2.5 rounded-xl border border-white/15 bg-white/8 px-6 py-3 text-sm font-semibold text-white transition-all hover:bg-white/15 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#2D8CFF] whitespace-nowrap cursor-pointer"
              >
                <span>{t(language, 'enterMuxVpn')}</span>
                <ArrowRight className={`h-4 w-4 shrink-0 ${language === 'fa' ? 'rotate-180' : ''}`} />
              </button>
            </div>
          </div>
        </motion.div>
      </main>
    </div>
  );
};
