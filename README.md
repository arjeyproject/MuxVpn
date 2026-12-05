# MuxVPN PROMAX

**Complete Android VPN, Proxy Chain & Network Intelligence Platform by CyberMux**

- **YouTube**: [https://www.youtube.com/@CyberMux](https://www.youtube.com/@CyberMux)
- **Telegram**: [https://t.me/Cyber_Mux](https://t.me/Cyber_Mux)
- **Support**: [https://t.me/ArJeyDev](https://t.me/ArJeyDev)
- **License**: GNU AGPL-3.0-or-later (preserving upstream attribution to [QW-AI-Code/Aether](https://github.com/QW-AI-Code/Aether))

## Core Capabilities

- **CyberMux Cinematic Welcome Experience**: Animated 3D-inspired shield, purely decorative lock (never blocks VPN access or demands YouTube sign-in), particle backdrop, optional Web Audio cues, and revisit trigger in Settings.
- **Multi-Protocol VPN Engine**: WireGuard, Cloudflare WARP, Cloudflare WARP MASQUE, Tor (Arti), Psiphon, VLESS (TLS/REALITY), VMess, Trojan, Shadowsocks, and SOCKS5 across TCP, UDP, WebSocket, gRPC, HTTPUpgrade, XHTTP, TLS, REALITY, mKCP, and QUIC.
- **Cloudflare Endpoint Intelligence**: Separate profiles for Consumer WARP, Cloudflare One WireGuard, and Cloudflare One MASQUE; IPv4 & bounded IPv6 probing; explainable 0–100 score; strict Verified Tunnel invariant (ping alone is never proof of a working tunnel); TXT/CSV export.
- **Tor Proxy Chain**: 4 supported topologies (Standard Tor, Tor + Authorized Static Egress Proxy, Dedicated Static Proxy, Custom Supported Chain), real-time hop graph, fail-closed DNS policy, and Emergency Stop.
- **ProxyIP Intelligence & Network Toolbox**: Live public IPv4/IPv6 inspection, ASN/rDNS/reputation scoring, DNS/DoH lookup (`A`, `AAAA`, `CNAME`, `MX`, `TXT`, `NS`, `PTR`, `DoH`), SSRF-hardened authorized TCP/TLS diagnostics, Speed Test, and AES-256-GCM encrypted backup export.
- **Bilingual & Adaptive UI**: English (default LTR) and Persian (complete RTL), Dark & Light modes, Desktop NavigationRail & Mobile 5-Tab BottomBar.

## Development & Verification

```bash
npm install
npm test          # Runs Node.js unit tests for parsers, state machine, scoring, SSRF guards, and AES-256-GCM crypto
npm run lint      # TypeScript strict check
npm run dev       # Starts Express Network Intelligence backend + Vite app on port 3000
npm run build     # Production build
```

For Android APK/AAB release automation via Gradle & GitHub Actions, see `android/` and `.github/workflows/android-release.yml`.