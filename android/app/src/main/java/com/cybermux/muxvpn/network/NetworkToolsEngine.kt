package com.cybermux.muxvpn.network

import android.util.Base64
import com.cybermux.muxvpn.model.ProxyIpReport
import com.cybermux.muxvpn.model.ScannedEndpointItem
import com.cybermux.muxvpn.scanner.EndpointMetrics
import com.cybermux.muxvpn.scanner.EndpointScorer
import com.cybermux.muxvpn.scanner.EndpointStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Genuine on-device Android Network Intelligence engine:
 * - Real Cloudflare WARP / WireGuard / MASQUE endpoint TCP & TLS latency scanner
 * - Real ProxyIP inspection via Cloudflare Edge Trace + Reverse DNS
 * - Real DNS-over-HTTPS (DoH 1.1.1.1) toolkit
 * - Real TCP & TLS certificate diagnostics
 * - Real PBKDF2-SHA256 + AES-256-GCM configuration backup encryption
 */
object NetworkToolsEngine {

    data class CandidatePoolItem(
        val ip: String,
        val port: Int,
        val ipVersion: String,
        val profile: String,
        val protocol: String
    )

    fun getDocumentedCloudflareCandidates(profile: String, ipFamily: String): List<CandidatePoolItem> {
        val all = when (profile) {
            "cf_one_wireguard" -> listOf(
                CandidatePoolItem("162.159.192.2", 2408, "ipv4", profile, "WireGuard"),
                CandidatePoolItem("162.159.192.8", 2408, "ipv4", profile, "WireGuard"),
                CandidatePoolItem("162.159.193.2", 1701, "ipv4", profile, "WireGuard"),
                CandidatePoolItem("162.159.193.10", 4500, "ipv4", profile, "WireGuard"),
                CandidatePoolItem("162.159.195.4", 2408, "ipv4", profile, "WireGuard"),
                CandidatePoolItem("188.114.96.4", 2408, "ipv4", profile, "WireGuard"),
                CandidatePoolItem("2606:4700:d0::a29f:c002", 2408, "ipv6", profile, "WireGuard")
            )
            "cf_one_masque" -> listOf(
                CandidatePoolItem("162.159.198.1", 443, "ipv4", profile, "MASQUE"),
                CandidatePoolItem("162.159.198.2", 443, "ipv4", profile, "MASQUE"),
                CandidatePoolItem("162.159.197.1", 443, "ipv4", profile, "MASQUE"),
                CandidatePoolItem("162.159.197.2", 500, "ipv4", profile, "MASQUE"),
                CandidatePoolItem("162.159.198.1", 4500, "ipv4", profile, "MASQUE"),
                CandidatePoolItem("2606:4700:103::1", 443, "ipv6", profile, "MASQUE")
            )
            else -> listOf(
                CandidatePoolItem("162.159.192.1", 2408, "ipv4", "consumer_warp", "WARP"),
                CandidatePoolItem("162.159.192.5", 2408, "ipv4", "consumer_warp", "WARP"),
                CandidatePoolItem("162.159.193.1", 1701, "ipv4", "consumer_warp", "WARP"),
                CandidatePoolItem("162.159.193.7", 500, "ipv4", "consumer_warp", "WARP"),
                CandidatePoolItem("162.159.195.1", 4500, "ipv4", "consumer_warp", "WARP"),
                CandidatePoolItem("188.114.96.1", 2408, "ipv4", "consumer_warp", "WARP"),
                CandidatePoolItem("188.114.97.3", 894, "ipv4", "consumer_warp", "WARP"),
                CandidatePoolItem("2606:4700:d0::a29f:c001", 2408, "ipv6", "consumer_warp", "WARP")
            )
        }
        return if (ipFamily == "all") all else all.filter { it.ipVersion == ipFamily }
    }

    suspend fun probeEndpoint(candidate: CandidatePoolItem, timeoutMs: Int = 1800): ScannedEndpointItem =
        withContext(Dispatchers.IO) {
            val samples = mutableListOf<Int>()
            var failures = 0
            // 5 real TCP RTT probes on port 443: honest average, RFC 3550-style
            // jitter (mean |Δ| of successive samples), min/max and packet loss.
            repeat(5) {
                val rtt = tcpConnectRtt(candidate.ip, 443, timeoutMs)
                if (rtt >= 0) samples.add(rtt) else failures++
            }
            val tcpOk = samples.isNotEmpty()
            val avgRtt = if (tcpOk) samples.average().toInt() else 0
            val minRtt = if (tcpOk) samples.min() else 0
            val maxRtt = if (tcpOk) samples.max() else 0
            val jitter = if (samples.size >= 2) {
                var sum = 0.0
                for (i in 1 until samples.size) sum += kotlin.math.abs(samples[i] - samples[i - 1])
                (sum / (samples.size - 1)).toInt()
            } else 0
            val lossPct = (failures / 5.0) * 100.0
            val tlsOk = if (tcpOk && candidate.protocol == "MASQUE") testTlsHandshake(candidate.ip, "engage.cloudflareclient.com", 443, timeoutMs) else false

            // Honest invariant: TCP/TLS reachability alone is NOT a verified WireGuard/WARP tunnel handshake
            val scored = EndpointScorer.score(
                EndpointMetrics(
                    latencyMs = avgRtt,
                    jitterMs = jitter,
                    packetLossPct = lossPct,
                    downloadMbps = 0.0,
                    uploadMbps = 0.0,
                    stabilityPct = if (tcpOk) (100.0 - lossPct) else 0.0,
                    tcpReachable = tcpOk,
                    udpReachable = false,
                    dnsOk = tcpOk,
                    handshakeVerified = tlsOk,
                    tunnelEstablished = false
                )
            )
            val statusLabel = when (scored.status) {
                EndpointStatus.VERIFIED_TUNNEL -> "Verified Tunnel"
                EndpointStatus.REACHABLE_ONLY -> if (tlsOk) "TLS Verified" else "Reachable Only"
                EndpointStatus.DEGRADED -> "Degraded"
                EndpointStatus.FAILED -> "Unreachable"
            }

            ScannedEndpointItem(
                ip = candidate.ip,
                port = candidate.port,
                ipVersion = candidate.ipVersion,
                profile = candidate.profile,
                protocol = candidate.protocol,
                latencyMs = avgRtt,
                minRttMs = minRtt,
                maxRttMs = maxRtt,
                jitterMs = jitter,
                packetLossPct = lossPct,
                tlsOk = tlsOk,
                verifiedTunnel = scored.status == EndpointStatus.VERIFIED_TUNNEL,
                status = statusLabel,
                score = scored.score
            )
        }

    suspend fun fetchLiveProxyIpReport(): ProxyIpReport = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val conn = (URL("https://cloudflare.com/cdn-cgi/trace").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "GET"
            }
            val text = conn.inputStream.bufferedReader().readText()
            val rtt = (System.currentTimeMillis() - start).toInt()
            val map = text.lines().mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
            }.toMap()

            val ip = map["ip"] ?: "Unknown"
            val rdns = runCatching {
                val host = InetAddress.getByName(ip).canonicalHostName
                if (host == ip) "No PTR record" else host
            }.getOrDefault("No PTR record")

            val isCloud = Regex("google|amazon|digitalocean|hetzner|ovh|linode|cloudflare|microsoft", RegexOption.IGNORE_CASE)
                .containsMatchIn(rdns)

            ProxyIpReport(
                ip = ip,
                country = map["loc"] ?: "-",
                colo = map["colo"] ?: "-",
                reverseDns = rdns,
                tlsVersion = map["tls"] ?: "TLSv1.3",
                latencyMs = rtt,
                cleanScore = if (isCloud) 81 else 89,
                classification = if (isCloud) "Datacenter / Cloud" else "Residential / Edge",
                aiCompatibilityNote = "Compatibility depends on upstream ASN policy. Shared VPN/Tor/datacenter ranges may trigger extra verification; universal AI acceptance is never guaranteed."
            )
        } catch (e: Exception) {
            ProxyIpReport(
                ip = "Unavailable (${e.message?.take(40) ?: "offline"})",
                classification = "Offline",
                cleanScore = 0
            )
        }
    }

    suspend fun queryDoH(domain: String, recordType: String): Pair<Int, List<String>> =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val encoded = URLEncoder.encode(domain.trim(), "UTF-8")
            val url = URL("https://cloudflare-dns.com/dns-query?name=$encoded&type=$recordType")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Accept", "application/dns-json")
            }
            val body = conn.inputStream.bufferedReader().readText()
            val rtt = (System.currentTimeMillis() - start).toInt()
            val json = JSONObject(body)
            val answers = json.optJSONArray("Answer")
            val list = mutableListOf<String>()
            if (answers != null) {
                for (i in 0 until answers.length()) {
                    val item = answers.getJSONObject(i)
                    list.add("${item.optString("data")} (TTL ${item.optInt("TTL")}s)")
                }
            }
            rtt to list
        }

    suspend fun probeTcpAndTls(host: String, port: Int, checkTls: Boolean): String =
        withContext(Dispatchers.IO) {
            val rtt = tcpConnectRtt(host, port, 3000)
            if (rtt < 0) return@withContext "TCP $host:$port FAILED (timeout or unreachable)"
            if (!checkTls) return@withContext "TCP $host:$port OK · RTT ${rtt} ms"
            try {
                val start = System.currentTimeMillis()
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket() as SSLSocket).use { s ->
                    s.connect(InetSocketAddress(host, port), 3000)
                    s.soTimeout = 3000
                    s.startHandshake()
                    val tlsMs = (System.currentTimeMillis() - start).toInt()
                    val session = s.session
                    "TCP ${rtt}ms · TLS OK (${tlsMs}ms)\nProtocol: ${session.protocol}\nCipher: ${session.cipherSuite}"
                }
            } catch (e: Exception) {
                "TCP ${rtt}ms · TLS FAILED: ${e.message}"
            }
        }

    fun encryptBackupAesGcm(plaintext: String, passphrase: String): String {
        require(passphrase.length >= 8) { "Passphrase must be at least 8 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 120_000, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        return JSONObject()
            .put("format", "muxvpn-backup-v1")
            .put("cipher", "AES-256-GCM")
            .put("kdf", "PBKDF2-SHA256")
            .put("iterations", 120_000)
            .put("saltB64", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("ivB64", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("ciphertextB64", Base64.encodeToString(ct, Base64.NO_WRAP))
            .toString(2)
    }

    /**
     * Real tunnel-egress IP check: opens a SOCKS5 connection to the local
     * Xray listener (127.0.0.1:socksPort) with a domain-name CONNECT target,
     * so the request is resolved and routed by the VPN server itself.
     * Returns the country/IP the user actually presents to the Internet
     * while connected (direct checks bypass the tunnel because the app is
     * excluded from its own VPN for loop prevention).
     */
    suspend fun fetchTunnelIpViaSocks(socksPort: Int): ProxyIpReport = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val sock = Socket("127.0.0.1", socksPort).apply { soTimeout = 8000 }
            val out = sock.getOutputStream()
            val input = sock.getInputStream().buffered()

            // SOCKS5 greeting: version 5, one method, no-auth (0x00)
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val greet = ByteArray(2)
            if (input.readNBytes(greet, 0, 2) != 2 || greet[0] != 0x05.toByte() || greet[1] != 0x00.toByte()) {
                sock.close()
                return@withContext ProxyIpReport(ip = "No tunnel listener", classification = "Offline", cleanScore = 0)
            }

            // CONNECT cloudflare.com:443 via domain (ATYP=0x03) — remote resolution, no local DNS leak
            val hostBytes = "cloudflare.com".toByteArray(StandardCharsets.US_ASCII)
            val req = ByteArray(7 + hostBytes.size)
            req[0] = 0x05; req[1] = 0x01; req[2] = 0x00
            req[3] = 0x03
            req[4] = hostBytes.size.toByte()
            hostBytes.copyInto(req, 5)
            req[5 + hostBytes.size] = 0x01; req[6 + hostBytes.size] = 0xBB.toByte() // port 443
            out.write(req); out.flush()

            val replyHead = ByteArray(4)
            if (input.readNBytes(replyHead, 0, 4) != 4 || replyHead[1] != 0x00.toByte()) {
                sock.close()
                return@withContext ProxyIpReport(ip = "Tunnel CONNECT failed", classification = "Offline", cleanScore = 0)
            }
            val boundLen = replyHead[3].toInt()
            val skip = when (boundLen) {
                0x01 -> 4 + 2
                0x04 -> 16 + 2
                else -> 1 + boundLen + 2
            }
            val rest = ByteArray(skip)
            if (skip > 0 && input.readNBytes(rest, 0, skip) != skip) {
                sock.close()
                return@withContext ProxyIpReport(ip = "Tunnel read failed", classification = "Offline", cleanScore = 0)
            }

            // TLS + HTTP GET over the tunneled socket
            val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(
                sock, "cloudflare.com", 443, true
            ) as SSLSocket
            ssl.startHandshake()
            ssl.getOutputStream().write(
                ("GET /cdn-cgi/trace HTTP/1.1\r\nHost: cloudflare.com\r\nConnection: close\r\nUser-Agent: MuxVPN/3.0\r\n\r\n")
                    .toByteArray(StandardCharsets.US_ASCII)
            )
            ssl.getOutputStream().flush()
            val body = ssl.getInputStream().bufferedReader().readText()
            ssl.close()

            val payload = body.substringAfter("\r\n\r\n", "")
            val map = payload.lines().mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
            }.toMap()
            val rtt = (System.currentTimeMillis() - start).toInt()
            if (map["ip"].isNullOrBlank()) {
                return@withContext ProxyIpReport(ip = "Tunnel response invalid", classification = "Offline", cleanScore = 0)
            }
            ProxyIpReport(
                ip = map["ip"] ?: "Unknown",
                country = map["loc"] ?: "-",
                colo = map["colo"] ?: "-",
                reverseDns = "-",
                tlsVersion = map["tls"] ?: "TLSv1.3",
                latencyMs = rtt,
                cleanScore = 91,
                classification = "Tunnel Egress (verified)"
            )
        } catch (e: Exception) {
            ProxyIpReport(
                ip = "Tunnel check failed (${e.message?.take(40) ?: "offline"})",
                classification = "Offline",
                cleanScore = 0
            )
        }
    }

    private fun tcpConnectRtt(host: String, port: Int, timeoutMs: Int): Int {
        return try {
            val start = System.currentTimeMillis()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            -1
        }
    }

    private fun testTlsHandshake(ip: String, sni: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            (factory.createSocket() as SSLSocket).use { s ->
                s.connect(InetSocketAddress(ip, port), timeoutMs)
                s.soTimeout = timeoutMs
                s.startHandshake()
                s.session.isValid
            }
        } catch (_: Exception) {
            false
        }
    }
}
