# MuxVPN Architecture

## 1. Upstream Audit Summary (`QW-AI-Code/Aether`)

An audit of `QW-AI-Code/Aether` confirmed:
- **License**: GNU AGPL-3.0-or-later (`Copyright (C) 2026 Aether Mobile contributors`).
- **Tunnel Bridge**: Android `VpnService` bridged via `hev-socks5-tunnel` (Apache-2.0 / MIT).
- **Protocols shipped in this repository** (honest matrix — no unbundled engines are claimed):
  - VLESS (TLS/REALITY), VMess, Trojan, Shadowsocks, SOCKS5 — `Xray-core v26.11.9` (`libxray.so`, MPL-2.0)
  - WireGuard & Cloudflare WARP — Xray WireGuard outbound; free WARP accounts registered on-device (`WarpEngine`, official client API + in-app RFC 7748 X25519)
  - Tor — real tor binary bundled via the `info.guardianproject:tor-android:0.4.9.18.1` AAR (BSD-3-Clause); `TorCore` execs `libtor.so` from `nativeLibraryDir` (same pattern as libxray.so, `useLegacyPackaging = true`), SOCKS5 127.0.0.1:9050 + control port 9051 (SIGNAL NEWNYM = fresh exit circuit), bootstrap progress parsed from stdout
  - Psiphon — via the free Psiphon app in proxy mode (SOCKS5 127.0.0.1:1080)
- **Build Reliability Fix Reused**: Gradle `settings.gradle.kts` includes Google's GCS Maven Central mirror (`https://maven-central.storage-download.googleapis.com/maven2/`) as a fallback after `mavenCentral()` to eliminate Sonatype 403 runner flakes.

## 2. Modular Repository Architecture

```
├── src/
│   ├── core/                  # Pure TypeScript engines (unit-tested with node:test)
│   │   ├── configParser.ts    # WireGuard, VLESS, VMess, Trojan, Shadowsocks, SOCKS5 parser & validator
│   │   ├── endpointScoring.ts # 0-100 explainable scoring + Verified Tunnel invariant + Smart Connect
│   │   ├── vpnStateMachine.ts # 7-state strict VPN FSM + Tor Proxy Chain topology validator
│   │   ├── cryptoBackup.ts    # WebCrypto PBKDF2-SHA256 + AES-256-GCM encrypted backups
│   │   └── networkSecurity.ts # SSRF private/loopback/metadata IP guard & log secret redactor
│   └── components/            # Adaptive 5-tab UI + CyberMux Cinematic Welcome Screen
├── server.ts                  # Express Network Intelligence API (/api/dns, /api/probe, /api/scanner/probe, /api/ip-intel)
├── android/                   # Android Kotlin / Jetpack Compose Material 3 & Gradle module
│   ├── settings.gradle.kts
│   └── app/
│       ├── build.gradle.kts
│       ├── proguard-rules.pro
│       └── src/main/java/com/cybermux/muxvpn/
│           ├── crypto/Curve25519.kt          # RFC 7748 X25519 (unit-tested vs official vectors)
│           ├── network/WarpEngine.kt          # On-device free Cloudflare WARP registration
│           ├── vpn/MuxVpnService.kt
│           └── ui/welcome/CyberMuxWelcomeScreen.kt
└── .github/workflows/
    └── android-release.yml    # Automated CI, unit tests, R8/ProGuard release APK & AAB + SHA-256 checksums
```
