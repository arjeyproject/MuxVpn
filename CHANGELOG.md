# Changelog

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
