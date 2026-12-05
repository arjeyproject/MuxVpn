# Third-Party Notices & Open-Source Attribution

MuxVPN PROMAX is distributed under the **GNU Affero General Public License v3.0 or later (AGPL-3.0-or-later)** and is derived from **QW-AI-Code/Aether** (Copyright © 2026 Aether Mobile contributors).

Do not remove upstream copyright or license files when redistributing binaries or modified source. AGPL-3.0 source-offer obligations apply to all distributed builds and network deployments.

## Core Upstream & Native Engine Dependencies

1. **Aether Mobile** (`https://github.com/QW-AI-Code/Aether`)
   - License: AGPL-3.0-or-later
   - Role: Upstream Android VpnService, multi-protocol routing architecture, and anti-DPI patterns.

2. **hev-socks5-tunnel**
   - License: Apache-2.0 / MIT
   - Role: Lightweight native TUN-to-SOCKS5 packet tunnel bridge for Android `VpnService`.

3. **Xray-core v25.12.8** (`https://github.com/XTLS/Xray-core`)
   - License: MPL-2.0
   - Role: VLESS, VMess, Trojan, Shadowsocks, SOCKS5, TLS, REALITY, WebSocket, gRPC, HTTPUpgrade, XHTTP, and mKCP engine (`libxray.so`).

4. **Arti Tor Crates (`tor-chanmgr` 0.46.0, `tor-dirclient` 0.46.0)** (`https://gitlab.torproject.org/tpo/core/arti`)
   - License: MIT OR Apache-2.0
   - Role: Pure-Rust Tor directory and onion circuit engine for Tor and Tor Proxy Chain topologies.

5. **Psiphon Tunnel Core**
   - License: GPL-3.0
   - Role: Adaptive anti-censorship transport core (`libpsiphon.so`).

6. **ZXing Core 3.5.3 & zxing-android-embedded 4.3.0**
   - License: Apache-2.0
   - Role: QR code configuration import and decoding on Android.

7. **kotlinx.serialization-json 1.7.3**
   - License: Apache-2.0
   - Role: Typed JSON serialization for Kotlin configuration and diagnostics models.

## Web Network Intelligence Companion Dependencies

- **React 19, Vite, TypeScript, Tailwind CSS, Express, Lucide React, Recharts, Framer Motion**: MIT / ISC licenses.
