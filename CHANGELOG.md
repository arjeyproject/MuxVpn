# Changelog

## [3.1.1] - 2026-12-06

### Changed
- **Display name is now "Max VPN"** (as requested): Home Aether Core hero panel, launcher/app label, welcome screen (headline + enter button + top bar), VPN notification (title, channel, session) and the scanner clipboard export all show "Max VPN". The About dialog reads "About Max VPN · v3.1.1".
- Internal identifiers unchanged (`com.cybermux.muxvpn`, repo, keystore, notification channel id) so updates install cleanly over v3.1.0 with no data loss. Release title on GitHub is now "Max VPN vX.Y.Z".

## [3.1.0] - 2026-12-05

### Added
- **Built-in Tor core** — a REAL tor binary (tor-android 0.4.8.19, BSD-3-Clause) is bundled in the APK and executed from `nativeLibraryDir`; tapping Tor starts the core and shows live bootstrap progress (0–100%), then connects. No Orbot install, no runtime downloads. Control port 9051 with SIGNAL NEWNYM for a fresh exit circuit on each connect; core stops when the VPN stops.
- **MuxVpn · Aether Core hero panel** — the connect button, status and all four free routes (WARP, WireGuard, Tor, Psiphon) now live inside one standalone core card, first and centered on the Home screen.
- **Real-latency scanner** — each endpoint is now probed with 5 real TCP RTT samples; the UI shows average ping, min, max, RFC 3550-style jitter and packet-loss percentage per endpoint.

### Removed
- The "Install Orbot" Tor guide dialog — Tor no longer needs any external app.

## [3.0.1] - 2026-12-05

### Added
- **Aether Core panel on the Home screen**: all four free routes in one place — WARP (one-tap auto account), WireGuard (own config/subscription), **Tor proxy chain** (Orbot, modes A/B with inline topology picker), **Psiphon** (free Psiphon app in proxy mode, local SOCKS 1080) — each with a bilingual step-by-step install guide dialog and direct Play Store links.
- **Psiphon protocol support** (honest implementation): chains through the free Psiphon app's local SOCKS listener on 127.0.0.1:1080, exactly like Tor via Orbot on 9050. One-tap profile creation + connect from the Home panel; egress country rotates automatically.
- New unit tests: Tor (9050) and Psiphon (1080) Xray outbound targets.

## [3.0.0] - 2026-12-05

### Added
- **One-tap free connection**: the app registers a genuine free Cloudflare WARP account on-device (official client API `v0a5641/reg`, curve25519 keys generated in-app via a pure-Kotlin RFC 7748 X25519 implementation) and connects — a brand-new user no longer needs any config.
- **Subscription / multi-line import**: paste a Base64 subscription blob or a list of configs; every valid entry is imported at once.
- **Real tunnel-egress IP display**: when connected, the Home screen shows the actual exit IP & country, fetched through the local SOCKS5 listener (direct checks are shown separately and labeled honestly).
- **IPv6 leak protection**: IPv6 is now routed through the tunnel (toggle in Profile), closing a real leak vector on dual-stack networks.
- **Full WireGuard/WARP outbound**: both IPv4+IPv6 interface addresses, preshared key, keepalive 25s, DNS 1.1.1.1 inside the Xray wireguard outbound.
- Android 13+ `POST_NOTIFICATIONS` runtime request (from 2.2.0, kept).

### Fixed
- **First-run experience**: removed the fake default "Tor 127.0.0.1:9050" profile that guaranteed a connection failure for new users; Home now offers the free WARP setup instead.
- **Scanner "Use" button** created WARP profiles with an empty private key (guaranteed engine failure); it now registers a WARP account on the spot when no keys exist.
- **Honest protocol matrix**: removed the misleading `Psiphon` and `WARP MASQUE` protocol entries (no such engine is bundled); removed the MASQUE scanner pool. The app now claims exactly what it ships: VLESS (TLS/REALITY), VMess, Trojan, Shadowsocks, SOCKS5, WireGuard, Cloudflare WARP (WireGuard), and Tor via the free Orbot app (SOCKS5 chain, modes A/B).
- DNS server setting is validated (IP literals only) so an invalid value can no longer break tunnel establishment.
- Tor chain modes C/D removed (they had no real engine behind them); only modes A (standard Tor) and B (Tor + authorized static egress) remain.
- Config parser is now fully JVM-testable (`java.util.Base64` instead of `android.util.Base64`) with new unit tests: X25519 RFC 7748 vectors, config parsing (VLESS/VMess/WireGuard/subscription) and Xray JSON generation.

### Workflow
- Version-stamped release assets (`MuxVPN-v3.0.0-release.apk`), build concurrency group, `fail_on_unmatched_files`, explicit permissions.

## [2.2.0] - 2026-12-05

### Fixed
- **App never appeared in the launcher menu** (root cause of "app won't open / no icon after install"): the launcher activity's intent-filter used the invalid category `android.intent.category.CATEGORY_LAUNCHER` instead of `android.intent.category.LAUNCHER`, so no launcher could ever list the app. Fixed — the app and its typographic logo now appear on the home menu.
- Runtime `POST_NOTIFICATIONS` permission is now requested on Android 13+, so the tunnel status notification is reliably visible.

### Verified
- Reflection bridge against the real hev-socks5-tunnel 2.20.0 AAR: class `hev.htproxy.TProxyService`, `TProxyStartService(String, int): boolean` — signatures match the app's native tunnel bridge.

## [2.1.1] - 2026-12-05

### Fixed
- **Launcher icon added**: adaptive typographic "M" icon (`android:icon` / `android:roundIcon` were missing entirely, so the app did not appear properly in the launcher menu).
- **Release APK crashed on launch**: R8 minification & resource shrinking disabled — release and debug now build identical, working code.
- minSdk raised to 29 (required by the bundled hev-socks5-tunnel AAR); removed deprecated `extractNativeLibs` from the manifest.

### Changed
- Branding simplified to **MuxVPN** ("PROMAX" removed across app, docs, workflow and release titles).
- versionCode 20101 / versionName 2.1.1.

## [2.0.0] - 2026-12-05

### Added
- **CyberMux Cinematic Welcome Screen**: 3D metallic shield artwork, animated decorative lock (non-blocking), particle canvas, optional Web Audio cues, YouTube channel promotion, and Settings revisit trigger.
- **Adaptive 5-Tab Navigation**: Home, VPN, Scanner, Tools, and Profile with Desktop NavigationRail and Mobile 5-Tab BottomBar.
- **VPN Engine & Multi-Protocol Parser**: WireGuard INI, VLESS (TLS/REALITY), VMess, Trojan, Shadowsocks, and SOCKS5 validation with redacted logs and 7-state connection FSM.
- **Cloudflare Endpoint Intelligence**: Separate Consumer WARP, Cloudflare One WireGuard, and Cloudflare One MASQUE profiles; IPv4 & bounded IPv6 probing; explainable 0–100 scoring; Verified Tunnel invariant; TXT/CSV export.
- **Tor Proxy Chain**: Modes A/B/C/D, animated hop topology visualizer, authorized static-egress proxy manager, fail-closed DNS routing, and Emergency Stop.
- **ProxyIP Intelligence & Network Toolbox**: Live public IP inspection, real DNS/DoH lookups, SSRF-hardened TCP/TLS probes, Speed Test, and AES-256-GCM encrypted backups.
- **Localization & Theming**: Full English (LTR) and Persian (RTL) support, plus Dark & Light themes.
- **Android Kotlin/Compose & CI/CD**: Gradle build scripts with Maven Central mirror fallback, Jetpack Compose welcome screen, Kotlin VpnService/scoring modules, and GitHub Actions APK/AAB release pipeline.
