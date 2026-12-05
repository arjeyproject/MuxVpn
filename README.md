# MuxVPN

**Complete Android VPN, Proxy Chain & Network Intelligence Platform by CyberMux**

- **YouTube**: [https://www.youtube.com/@CyberMux](https://www.youtube.com/@CyberMux)
- **Telegram**: [https://t.me/Cyber_Mux](https://t.me/Cyber_Mux)
- **Support**: [https://t.me/ArJeyDev](https://t.me/ArJeyDev)
- **License**: GNU AGPL-3.0-or-later (preserving upstream attribution to [QW-AI-Code/Aether](https://github.com/QW-AI-Code/Aether))

## Core Capabilities

- **One-tap free connection**: the app registers a genuine free Cloudflare WARP account on-device (official client API, curve25519 keys generated in-app) and connects — no config required for new users.
- **Aether Core panel on the Home screen (MuxVpn)**: a standalone hero card centered at the top with the big connect button inside — WARP (auto account creation), WireGuard (own config/subscription), **Tor with a real built-in core** (no separate app, no runtime download — live bootstrap progress), **Psiphon** (free Psiphon app in proxy mode, local SOCKS 1080) — all free, bilingual.
- **Honest multi-protocol engine** (exactly what ships): VLESS (TLS/REALITY), VMess, Trojan, Shadowsocks, SOCKS5, WireGuard, Cloudflare WARP (via the Xray-core WireGuard outbound) across TCP, WebSocket, gRPC, HTTPUpgrade, XHTTP, TLS and REALITY; **native Tor** (real tor binary bundled in the APK via tor-android, local SOCKS 9050, onion circuits, chain modes A/B); Psiphon via the free Psiphon app (local SOCKS 1080).
- **Real-latency scanner**: every endpoint is probed with 5 real TCP RTT samples — average ping, min/max, RFC 3550-style jitter and packet loss are all reported in the UI.
- **Subscription import**: paste a Base64 subscription blob or a multi-line config list — every valid entry is imported at once.
- **Real tunnel-egress IP display**: after connecting, the actual exit IP & country are fetched through the local SOCKS5 listener; direct (unfiltered) checks are shown separately and labeled honestly.
- **Leak protection**: IPv6 is routed through the tunnel (toggle), DNS is resolved remotely, Kill Switch + Android Always-on VPN guidance.
- **Cloudflare Endpoint Intelligence**: IPv4 & bounded IPv6 probing; explainable 0–100 score; strict Verified Tunnel invariant (a TCP probe alone is never proof of a working tunnel); TXT export.
- **Network Toolbox**: DoH lookup, TCP/TLS diagnostics, AES-256-GCM encrypted backup export, Emergency Stop.
- **Bilingual & Adaptive UI**: English (default LTR) and Persian (complete RTL), Dark & Light modes.

## Development & Verification

```bash
npm install
npm test          # Runs Node.js unit tests for parsers, state machine, scoring, SSRF guards, and AES-256-GCM crypto
npm run lint      # TypeScript strict check
npm run dev       # Starts Express Network Intelligence backend + Vite app on port 3000
npm run build     # Production build
```

For Android APK/AAB release automation via Gradle & GitHub Actions, see `android/` and `.github/workflows/android-release.yml`.