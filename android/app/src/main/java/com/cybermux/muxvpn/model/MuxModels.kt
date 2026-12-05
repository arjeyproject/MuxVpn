package com.cybermux.muxvpn.model

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.Base64

enum class VpnProtocol(val displayName: String, val engineName: String) {
    WIREGUARD("WireGuard", "Xray WireGuard"),
    WARP("Cloudflare WARP", "Xray WARP UDP"),
    VLESS("VLESS", "Xray-core REALITY/TLS"),
    VMESS("VMess", "Xray-core VMess"),
    TROJAN("Trojan", "Xray-core Trojan"),
    SHADOWSOCKS("Shadowsocks", "Xray-core AEAD"),
    SOCKS5("SOCKS5", "hev-socks5-tunnel"),
    TOR("Tor", "Built-in Tor Core"),
    PSIPHON("Psiphon", "Local SOCKS Chain (Psiphon app)")
}

enum class TorChainMode(val title: String, val summary: String) {
    MODE_A_STANDARD_TOR("Mode A · Standard Tor", "App → Tor (127.0.0.1:9050) → Tor Exit → Destination"),
    MODE_B_TOR_STATIC_EGRESS("Mode B · Tor + Static Egress", "App → Tor → Authorized Upstream Proxy → Destination")
}

data class ServerProfile(
    val id: String,
    val name: String,
    val protocol: VpnProtocol,
    val host: String,
    val port: Int,
    val transport: String = "TCP",
    val security: String = "tls",
    val country: String = "Edge",
    val latencyMs: Int = 0,
    val verifiedTunnel: Boolean = false,
    val rawUri: String = "",
    // Protocol credentials kept in memory / EncryptedSharedPreferences
    val uuidOrPassword: String = "",
    val sni: String = "",
    val publicKey: String = "",
    val shortId: String = "",
    val pathOrService: String = "",
    val method: String = "aes-256-gcm",
    val wgPrivateKey: String = "",
    val wgAddress: String = "172.16.0.2/32",
    val wgAddressV6: String = "",
    val wgPresharedKey: String = "",
    val username: String = ""
)

data class StaticProxyItem(
    val id: String,
    val name: String,
    val provider: String,
    val type: String, // SOCKS5 | HTTP CONNECT
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val latencyMs: Int = 0,
    val verified: Boolean = false
)

data class ScannedEndpointItem(
    val ip: String,
    val port: Int,
    val ipVersion: String,
    val profile: String,
    val protocol: String,
    val latencyMs: Int,
    val minRttMs: Int,
    val maxRttMs: Int,
    val jitterMs: Int,
    val packetLossPct: Double,
    val tlsOk: Boolean,
    val verifiedTunnel: Boolean,
    val status: String,
    val score: Int
)

data class ProxyIpReport(
    val ip: String = "Checking...",
    val country: String = "-",
    val colo: String = "-",
    val reverseDns: String = "-",
    val tlsVersion: String = "-",
    val latencyMs: Int = 0,
    val cleanScore: Int = 0,
    val classification: String = "Pending",
    val aiCompatibilityNote: String = "No IP can be guaranteed acceptance on every AI service."
)

data class ParsedImportResult(
    val valid: Boolean,
    val profile: ServerProfile? = null,
    val error: String? = null,
    val redactedSummary: String = ""
)

object MuxConfigParser {

    fun parse(input: String): ParsedImportResult {
        val raw = input.trim()
        if (raw.isEmpty()) return ParsedImportResult(false, error = "Configuration text is empty.")

        return when {
            raw.contains("[Interface]") || raw.contains("[Peer]") -> parseWireGuard(raw)
            raw.startsWith("vless://", ignoreCase = true) -> parseVless(raw)
            raw.startsWith("vmess://", ignoreCase = true) -> parseVmess(raw)
            raw.startsWith("trojan://", ignoreCase = true) -> parseTrojan(raw)
            raw.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(raw)
            raw.startsWith("socks5://", ignoreCase = true) || raw.startsWith("socks://", ignoreCase = true) -> parseSocks5(raw)
            else -> ParsedImportResult(
                false,
                error = "Unsupported config. Paste vless://, vmess://, trojan://, ss://, socks5:// or WireGuard [Interface]/[Peer]."
            )
        }
    }

    /**
     * Parses a full subscription body: either raw text with one config per
     * line (blank lines and comments ignored) or a Base64-encoded
     * subscription blob. Returns every successfully parsed profile plus a
     * combined summary of the failures.
     */
    fun parseMany(input: String): Pair<List<ServerProfile>, String> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return emptyList<ServerProfile>() to "Configuration text is empty."

        val lines: List<String> = if (trimmed.contains("[Interface]")) {
            listOf(trimmed)
        } else {
            val candidates = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            // If the whole body is one Base64 blob (typical subscription format), decode it.
            val looksLikeUriList = candidates.any {
                URI_SCHEMES.any { scheme -> it.startsWith(scheme, ignoreCase = true) } || it.contains("[Interface]")
            }
            val raw = if (!looksLikeUriList && candidates.size == 1) {
                runCatching {
                    String(b64Decode(candidates[0]), Charsets.UTF_8)
                }.getOrElse { candidates.joinToString("\n") }
            } else candidates.joinToString("\n")
            raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        }

        val profiles = mutableListOf<ServerProfile>()
        val errors = mutableListOf<String>()
        for (line in lines) {
            val res = parse(line)
            if (res.valid && res.profile != null) {
                profiles.add(res.profile)
            } else {
                errors.add(line.take(40) + " -> " + (res.error ?: "invalid"))
            }
        }
        val summary = if (errors.isEmpty()) "" else "${errors.size} skipped: ${errors.take(3).joinToString(" | ")}"
        return profiles to summary
    }

    private val URI_SCHEMES = listOf("vless://", "vmess://", "trojan://", "ss://", "socks5://", "socks://")

    private fun redact(secret: String): String {
        if (secret.length <= 6) return "***"
        return "${secret.take(3)}•••${secret.takeLast(3)}"
    }

    /**
     * Lenient Base64 decode for user-supplied links: accepts standard and
     * URL-safe alphabets, with or without padding, and ignores newlines.
     * (java.util.Base64 instead of android.util.Base64 keeps the parser
     * runnable inside plain-JVM unit tests.)
     */
    private fun b64Decode(value: String): ByteArray =
        Base64.getMimeDecoder().decode(value.trim().replace('-', '+').replace('_', '/'))

    private fun parseQuery(query: String?): Map<String, String> {
        if (query.isNullOrBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else URLDecoder.decode(pair.substring(0, idx), "UTF-8").lowercase() to
                URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
        }.toMap()
    }

    private fun parseVless(raw: String): ParsedImportResult {
        return try {
            val uri = URI(raw)
            val uuid = uri.userInfo ?: ""
            val host = uri.host ?: ""
            val port = if (uri.port > 0) uri.port else 443
            if (uuid.length < 16 || host.isBlank()) {
                return ParsedImportResult(false, error = "Invalid VLESS UUID or host.")
            }
            val q = parseQuery(uri.rawQuery)
            val security = q["security"] ?: "none"
            val type = q["type"] ?: "tcp"
            val pbk = q["pbk"] ?: ""
            if (security.equals("reality", true) && pbk.isBlank()) {
                return ParsedImportResult(false, error = "VLESS REALITY requires a public key (pbk).")
            }
            val name = uri.fragment?.let { URLDecoder.decode(it, "UTF-8") }?.takeIf { it.isNotBlank() }
                ?: "VLESS ($host)"
            val profile = ServerProfile(
                id = "vless-${System.currentTimeMillis()}",
                name = name,
                protocol = VpnProtocol.VLESS,
                host = host,
                port = port,
                transport = type.uppercase(),
                security = security,
                country = "Imported",
                rawUri = raw,
                uuidOrPassword = uuid,
                sni = q["sni"] ?: q["host"] ?: host,
                publicKey = pbk,
                shortId = q["sid"] ?: "",
                pathOrService = q["path"] ?: q["servicename"] ?: ""
            )
            ParsedImportResult(true, profile, redactedSummary = "vless://${redact(uuid)}@$host:$port?type=$type&security=$security")
        } catch (e: Exception) {
            ParsedImportResult(false, error = "Malformed VLESS URI: ${e.message}")
        }
    }

    private fun parseVmess(raw: String): ParsedImportResult {
        return try {
            val b64 = raw.substring("vmess://".length).trim()
            val decoded = String(b64Decode(b64), Charsets.UTF_8)
            val json = JSONObject(decoded)
            val host = json.optString("add", "")
            val port = json.optString("port", "443").toIntOrNull() ?: 443
            val id = json.optString("id", "")
            if (host.isBlank() || id.isBlank()) {
                return ParsedImportResult(false, error = "VMess config missing server address or UUID.")
            }
            val net = json.optString("net", "tcp")
            val tls = json.optString("tls", "")
            val name = json.optString("ps", "").takeIf { it.isNotBlank() } ?: "VMess ($host)"
            val profile = ServerProfile(
                id = "vmess-${System.currentTimeMillis()}",
                name = name,
                protocol = VpnProtocol.VMESS,
                host = host,
                port = port,
                transport = net.uppercase(),
                security = if (tls.equals("tls", true)) "tls" else "none",
                country = "Imported",
                rawUri = raw,
                uuidOrPassword = id,
                sni = json.optString("sni", json.optString("host", host)),
                pathOrService = json.optString("path", "")
            )
            ParsedImportResult(true, profile, redactedSummary = "vmess://${redact(id)}@$host:$port?net=$net")
        } catch (e: Exception) {
            ParsedImportResult(false, error = "Failed to decode VMess Base64 JSON: ${e.message}")
        }
    }

    private fun parseTrojan(raw: String): ParsedImportResult {
        return try {
            val uri = URI(raw)
            val pass = uri.userInfo ?: ""
            val host = uri.host ?: ""
            val port = if (uri.port > 0) uri.port else 443
            if (pass.isBlank() || host.isBlank()) {
                return ParsedImportResult(false, error = "Trojan config missing password or host.")
            }
            val q = parseQuery(uri.rawQuery)
            val name = uri.fragment?.let { URLDecoder.decode(it, "UTF-8") }?.takeIf { it.isNotBlank() }
                ?: "Trojan ($host)"
            val profile = ServerProfile(
                id = "trojan-${System.currentTimeMillis()}",
                name = name,
                protocol = VpnProtocol.TROJAN,
                host = host,
                port = port,
                transport = (q["type"] ?: "tcp").uppercase(),
                security = q["security"] ?: "tls",
                country = "Imported",
                rawUri = raw,
                uuidOrPassword = pass,
                sni = q["sni"] ?: host,
                pathOrService = q["path"] ?: q["servicename"] ?: ""
            )
            ParsedImportResult(true, profile, redactedSummary = "trojan://${redact(pass)}@$host:$port")
        } catch (e: Exception) {
            ParsedImportResult(false, error = "Malformed Trojan URI: ${e.message}")
        }
    }

    private fun parseShadowsocks(raw: String): ParsedImportResult {
        return try {
            val withoutScheme = raw.substring("ss://".length)
            val hashIdx = withoutScheme.indexOf('#')
            val mainPart = if (hashIdx >= 0) withoutScheme.substring(0, hashIdx) else withoutScheme
            val name = if (hashIdx >= 0) URLDecoder.decode(withoutScheme.substring(hashIdx + 1), "UTF-8") else ""
            val normalized = if (mainPart.contains("@")) {
                val at = mainPart.indexOf('@')
                val userPart = mainPart.substring(0, at)
                val hostPart = mainPart.substring(at + 1)
                val creds = if (userPart.contains(":")) userPart else String(b64Decode(userPart), Charsets.UTF_8)
                "$creds@$hostPart"
            } else {
                String(b64Decode(mainPart), Charsets.UTF_8)
            }
            val at = normalized.lastIndexOf('@')
            val creds = normalized.substring(0, at)
            val hostPort = normalized.substring(at + 1).substringBefore('?')
            val colonCred = creds.indexOf(':')
            val method = creds.substring(0, colonCred)
            val password = creds.substring(colonCred + 1)
            val lastColon = hostPort.lastIndexOf(':')
            val host = hostPort.substring(0, lastColon).trim('[', ']')
            val port = hostPort.substring(lastColon + 1).toInt()
            val profile = ServerProfile(
                id = "ss-${System.currentTimeMillis()}",
                name = name.ifBlank { "Shadowsocks ($host)" },
                protocol = VpnProtocol.SHADOWSOCKS,
                host = host,
                port = port,
                transport = "TCP",
                security = "none",
                country = "Imported",
                rawUri = raw,
                method = method,
                uuidOrPassword = password
            )
            ParsedImportResult(true, profile, redactedSummary = "ss://$method:${redact(password)}@$host:$port")
        } catch (e: Exception) {
            ParsedImportResult(false, error = "Malformed Shadowsocks URI: ${e.message}")
        }
    }

    private fun parseSocks5(raw: String): ParsedImportResult {
        return try {
            val uri = URI(raw)
            val host = uri.host ?: ""
            val port = if (uri.port > 0) uri.port else 1080
            if (host.isBlank()) return ParsedImportResult(false, error = "SOCKS5 missing host.")
            val userInfo = uri.userInfo ?: ""
            val user = userInfo.substringBefore(':', "")
            val pass = if (userInfo.contains(':')) userInfo.substringAfter(':') else ""
            val name = uri.fragment?.let { URLDecoder.decode(it, "UTF-8") }?.takeIf { it.isNotBlank() }
                ?: "SOCKS5 ($host)"
            val profile = ServerProfile(
                id = "socks5-${System.currentTimeMillis()}",
                name = name,
                protocol = VpnProtocol.SOCKS5,
                host = host,
                port = port,
                transport = "TCP",
                security = "none",
                country = "Proxy",
                rawUri = raw,
                username = user,
                uuidOrPassword = pass
            )
            ParsedImportResult(true, profile, redactedSummary = "socks5://$host:$port")
        } catch (e: Exception) {
            ParsedImportResult(false, error = "Malformed SOCKS5 URI: ${e.message}")
        }
    }

    private fun parseWireGuard(raw: String): ParsedImportResult {
        var priv = ""
        var pub = ""
        var endpoint = ""
        var addr = ""
        var addrV6 = ""
        var psk = ""
        raw.lines().map { it.trim() }.forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val k = line.substring(0, idx).trim().lowercase()
                val v = line.substring(idx + 1).trim()
                when (k) {
                    "privatekey" -> priv = v
                    "publickey" -> pub = v
                    "presharedkey" -> psk = v
                    "endpoint" -> endpoint = v
                    "address" -> {
                        v.split(',').map { it.trim() }.forEach { a ->
                            when {
                                a.contains(':') && a.isNotBlank() -> addrV6 = a
                                a.isNotBlank() -> addr = a
                            }
                        }
                    }
                }
            }
        }
        if (priv.isBlank() || pub.isBlank() || endpoint.isBlank()) {
            return ParsedImportResult(false, error = "WireGuard config requires PrivateKey, PublicKey, and Endpoint.")
        }
        val lastColon = endpoint.lastIndexOf(':')
        val host = endpoint.substring(0, lastColon).trim('[', ']')
        val port = endpoint.substring(lastColon + 1).toIntOrNull() ?: 2408
        val isWarp = host.startsWith("162.159.") || host.startsWith("188.114.") ||
            host.equals("engage.cloudflareclient.com", true)
        val profile = ServerProfile(
            id = "wg-${System.currentTimeMillis()}",
            name = if (isWarp) "WARP ($host)" else "WireGuard ($host)",
            protocol = if (isWarp) VpnProtocol.WARP else VpnProtocol.WIREGUARD,
            host = host,
            port = port,
            transport = "UDP",
            security = "noise",
            country = if (isWarp) "Cloudflare Edge" else "WireGuard",
            rawUri = raw,
            wgPrivateKey = priv,
            publicKey = pub,
            wgAddress = addr.ifBlank { "172.16.0.2/32" },
            wgAddressV6 = addrV6,
            wgPresharedKey = psk
        )
        return ParsedImportResult(true, profile, redactedSummary = "wireguard://$host:$port (PrivateKey=${redact(priv)})")
    }

    /**
     * Generates a genuine Xray-core JSON configuration file for libxray.so
     * opening local SOCKS5 inbound on 127.0.0.1:10808 for hev-socks5-tunnel.
     */
    fun generateXrayConfigJson(
        profile: ServerProfile,
        dnsServer: String = "1.1.1.1",
        socksPort: Int = 10808,
        chainUpstream: StaticProxyItem? = null
    ): String {
        val root = JSONObject()
        root.put("log", JSONObject().put("loglevel", "warning"))

        // DNS with DoH / clean resolver
        val dnsObj = JSONObject()
        dnsObj.put("servers", JSONArray().put(dnsServer).put("8.8.8.8"))
        root.put("dns", dnsObj)

        // Local SOCKS5 inbound consumed by hev-socks5-tunnel
        val socksInbound = JSONObject()
            .put("tag", "socks-in")
            .put("listen", "127.0.0.1")
            .put("port", socksPort)
            .put("protocol", "socks")
            .put("settings", JSONObject().put("auth", "noauth").put("udp", true))
            .put("sniffing", JSONObject().put("enabled", true).put("destOverride", JSONArray().put("http").put("tls").put("quic")))
        root.put("inbounds", JSONArray().put(socksInbound))

        val outbounds = JSONArray()
        val mainOutbound = buildPrimaryOutbound(profile)
        outbounds.put(mainOutbound)

        // Optional Static Egress Proxy Chain via Xray dialerProxy
        if (chainUpstream != null) {
            val upstreamServer = JSONObject()
                .put("address", chainUpstream.host)
                .put("port", chainUpstream.port)
            if (chainUpstream.username.isNotBlank()) {
                upstreamServer.put(
                    "users",
                    JSONArray().put(
                        JSONObject()
                            .put("user", chainUpstream.username)
                            .put("pass", chainUpstream.password)
                    )
                )
            }
            val chainOutbound = JSONObject()
                .put("tag", "chain-egress")
                .put("protocol", if (chainUpstream.type.contains("HTTP", true)) "http" else "socks")
                .put("settings", JSONObject().put("servers", JSONArray().put(upstreamServer)))
                .put("streamSettings", JSONObject().put("sockopt", JSONObject().put("dialerProxy", "proxy")))
            // Place chain-egress first so default traffic flows proxy -> chain-egress
            val reordered = JSONArray().put(chainOutbound).put(mainOutbound)
            reordered.put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
            reordered.put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
            root.put("outbounds", reordered)
        } else {
            outbounds.put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
            outbounds.put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
            root.put("outbounds", outbounds)
        }

        // Routing: bypass private LAN ranges directly
        val routing = JSONObject()
            .put("domainStrategy", "IPIfNonMatch")
            .put(
                "rules",
                JSONArray().put(
                    JSONObject()
                        .put("type", "field")
                        .put("ip", JSONArray().put("10.0.0.0/8").put("172.16.0.0/12").put("192.168.0.0/16").put("127.0.0.0/8"))
                        .put("outboundTag", "direct")
                )
            )
        root.put("routing", routing)
        return root.toString(2)
    }

    private fun buildPrimaryOutbound(profile: ServerProfile): JSONObject {
        val outbound = JSONObject().put("tag", "proxy")
        when (profile.protocol) {
            VpnProtocol.VLESS -> {
                outbound.put("protocol", "vless")
                val user = JSONObject()
                    .put("id", profile.uuidOrPassword)
                    .put("encryption", "none")
                if (profile.security.equals("reality", true)) {
                    user.put("flow", "xtls-rprx-vision")
                }
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "vnext",
                        JSONArray().put(
                            JSONObject()
                                .put("address", profile.host)
                                .put("port", profile.port)
                                .put("users", JSONArray().put(user))
                        )
                    )
                )
                outbound.put("streamSettings", buildStreamSettings(profile))
            }

            VpnProtocol.VMESS -> {
                outbound.put("protocol", "vmess")
                val user = JSONObject()
                    .put("id", profile.uuidOrPassword)
                    .put("security", "auto")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "vnext",
                        JSONArray().put(
                            JSONObject()
                                .put("address", profile.host)
                                .put("port", profile.port)
                                .put("users", JSONArray().put(user))
                        )
                    )
                )
                outbound.put("streamSettings", buildStreamSettings(profile))
            }

            VpnProtocol.TROJAN -> {
                outbound.put("protocol", "trojan")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "servers",
                        JSONArray().put(
                            JSONObject()
                                .put("address", profile.host)
                                .put("port", profile.port)
                                .put("password", profile.uuidOrPassword)
                        )
                    )
                )
                outbound.put("streamSettings", buildStreamSettings(profile))
            }

            VpnProtocol.SHADOWSOCKS -> {
                outbound.put("protocol", "shadowsocks")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "servers",
                        JSONArray().put(
                            JSONObject()
                                .put("address", profile.host)
                                .put("port", profile.port)
                                .put("method", profile.method.ifBlank { "aes-256-gcm" })
                                .put("password", profile.uuidOrPassword)
                        )
                    )
                )
            }

            VpnProtocol.WIREGUARD, VpnProtocol.WARP -> {
                outbound.put("protocol", "wireguard")
                val peer = JSONObject()
                    .put("publicKey", profile.publicKey)
                    .put("endpoint", "${profile.host}:${profile.port}")
                    .put("allowedIPs", JSONArray().put("0.0.0.0/0").put("::/0"))
                    .put("keepAlive", 25)
                if (profile.wgPresharedKey.isNotBlank()) {
                    peer.put("presharedKey", profile.wgPresharedKey)
                }
                val addresses = JSONArray().put(profile.wgAddress.ifBlank { "172.16.0.2/32" })
                if (profile.wgAddressV6.isNotBlank()) addresses.put(profile.wgAddressV6)
                outbound.put(
                    "settings",
                    JSONObject()
                        .put("secretKey", profile.wgPrivateKey)
                        .put("address", addresses)
                        .put("mtu", 1280)
                        .put("dns", JSONArray().put("1.1.1.1"))
                        .put("peers", JSONArray().put(peer))
                )
            }

            VpnProtocol.SOCKS5, VpnProtocol.TOR, VpnProtocol.PSIPHON -> {
                outbound.put("protocol", "socks")
                // Local app chains: built-in tor binary (127.0.0.1:9050) and Psiphon via the
                // free Psiphon client's local SOCKS listener (127.0.0.1:1080).
                val localHost = when (profile.protocol) {
                    VpnProtocol.TOR, VpnProtocol.PSIPHON -> "127.0.0.1"
                    else -> profile.host
                }
                val localPort = when (profile.protocol) {
                    VpnProtocol.TOR -> 9050
                    VpnProtocol.PSIPHON -> 1080
                    else -> profile.port
                }
                val srv = JSONObject()
                    .put("address", localHost)
                    .put("port", localPort)
                if (profile.username.isNotBlank()) {
                    srv.put(
                        "users",
                        JSONArray().put(
                            JSONObject()
                                .put("user", profile.username)
                                .put("pass", profile.uuidOrPassword)
                        )
                    )
                }
                outbound.put("settings", JSONObject().put("servers", JSONArray().put(srv)))
            }
        }
        return outbound
    }

    private fun buildStreamSettings(profile: ServerProfile): JSONObject {
        val net = when (profile.transport.lowercase()) {
            "websocket", "ws" -> "ws"
            "grpc" -> "grpc"
            "httpupgrade" -> "httpupgrade"
            "xhttp", "splithttp" -> "xhttp"
            else -> "tcp"
        }
        val stream = JSONObject().put("network", net)
        if (net == "ws") {
            stream.put(
                "wsSettings",
                JSONObject()
                    .put("path", profile.pathOrService.ifBlank { "/" })
                    .put("headers", JSONObject().put("Host", profile.sni.ifBlank { profile.host }))
            )
        } else if (net == "grpc") {
            stream.put("grpcSettings", JSONObject().put("serviceName", profile.pathOrService))
        }

        if (profile.security.equals("reality", true)) {
            stream.put("security", "reality")
            stream.put(
                "realitySettings",
                JSONObject()
                    .put("serverName", profile.sni.ifBlank { "www.cloudflare.com" })
                    .put("fingerprint", "chrome")
                    .put("publicKey", profile.publicKey)
                    .put("shortId", profile.shortId)
            )
        } else if (profile.security.equals("tls", true)) {
            stream.put("security", "tls")
            stream.put(
                "tlsSettings",
                JSONObject()
                    .put("serverName", profile.sni.ifBlank { profile.host })
                    .put("fingerprint", "chrome")
            )
        }
        return stream
    }
}
