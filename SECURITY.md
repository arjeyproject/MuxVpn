# Security Policy

## Reporting a Vulnerability

Please report security issues privately via CyberMux Support (`https://t.me/ArJeyDev`) rather than opening public issues with exploit payloads.

## Verified Security Safeguards

1. **No Hardcoded Secrets or Committed Signing Keys**: Release keystore credentials are supplied strictly through CI environment secrets (`MUXVPN_KEYSTORE_BASE64`, `MUXVPN_KEYSTORE_PASSWORD`, `MUXVPN_KEY_ALIAS`, `MUXVPN_KEY_PASSWORD`) and never committed to git.
2. **SSRF & Private Network Protection**: Backend diagnostic endpoints (`/api/dns`, `/api/probe`, `/api/scanner/probe`) validate hostnames and resolved IPs before opening sockets, rejecting loopback (`127.0.0.0/8`, `::1`), RFC1918 private networks, CGNAT, link-local, and cloud metadata (`169.254.169.254`).
3. **Redacted Diagnostic Logs**: WireGuard private keys and proxy authentication passwords are automatically redacted before display or logging.
4. **Encrypted Configuration Backups**: Profile exports use PBKDF2-SHA256 (120,000 iterations) + AES-256-GCM authenticated encryption locally on-device.
5. **Fail-Closed Chain Discipline**: Tor Proxy Chain supports strict fail-closed routing to prevent unencrypted direct-route fallback when a circuit drops.
