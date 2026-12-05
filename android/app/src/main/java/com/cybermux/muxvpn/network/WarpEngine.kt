package com.cybermux.muxvpn.network

import android.util.Base64
import com.cybermux.muxvpn.crypto.Curve25519
import com.cybermux.muxvpn.model.ServerProfile
import com.cybermux.muxvpn.model.VpnProtocol
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.time.Instant

/**
 * On-device Cloudflare WARP free-account registration engine.
 *
 * Replicates the registration flow used by wgcf against the official
 * Cloudflare client API:
 *   POST https://api.cloudflareclient.com/v0a5641/reg
 * with a curve25519 public key and the Android 1.1.1.1 client headers.
 * On success the response provides the WireGuard peer public key, interface
 * addresses and endpoint -> a ready-to-use free ServerProfile.
 */
object WarpEngine {

    data class WarpResult(
        val profile: ServerProfile?,
        val error: String? = null
    )

    suspend fun registerFreeWarp(deviceModel: String = android.os.Build.MODEL): WarpResult =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val (priv, pub) = Curve25519.generateKeyPair()
                val pubB64 = Base64.encodeToString(pub, Base64.NO_WRAP)

                val body = JSONObject()
                    .put("key", pubB64)
                    .put("install_id", "")
                    .put("fcm_token", "")
                    .put("tos", Instant.now().toString().substringBefore('.') + "Z")
                    .put("model", deviceModel)
                    .put("serial_number", "")
                    .put("os_version", "16.0.0")
                    .put("key_type", "curve25519")
                    .put("tunnel_type", "wireguard")
                    .put("locale", "en_US")

                val conn = (URL("$API_URL/$API_VERSION/reg").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12_000
                    readTimeout = 12_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("CF-Client-Version", CF_CLIENT_VERSION)
                    setRequestProperty("Connection", "Keep-Alive")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }

                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.let { stream ->
                        BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
                    } ?: ""

                if (code !in 200..299) {
                    return@withContext WarpResult(
                        null,
                        "Cloudflare WARP registration failed (HTTP $code): ${text.take(160)}"
                    )
                }

                val json = JSONObject(text)
                val config = json.optJSONObject("config") ?: JSONObject()
                val interfaceObj = config.optJSONObject("interface") ?: JSONObject()
                val addresses = interfaceObj.optJSONObject("addresses") ?: JSONObject()
                val peers = config.optJSONArray("peers")
                val peer = if (peers != null && peers.length() > 0) peers.getJSONObject(0) else JSONObject()
                val peerKey = peer.optString("public_key", DEFAULT_PEER_KEY)

                val endpointObj = peer.optJSONObject("endpoint") ?: JSONObject()
                var host = endpointObj.optString("host", "").ifBlank {
                    endpointObj.optString("v4", "").ifBlank { endpointObj.optString("v6", "") }
                }
                if (host.contains(":")) host = host.substringBeforeLast(':')
                if (host.isBlank()) host = DEFAULT_ENDPOINT_HOST
                val ports = endpointObj.optJSONArray("ports")
                val port = if (ports != null && ports.length() > 0) ports.getInt(0) else DEFAULT_ENDPOINT_PORT

                val v4 = addresses.optString("v4", "172.16.0.2/32")
                val v6 = addresses.optString("v6", "")

                val privB64 = Base64.encodeToString(priv, Base64.NO_WRAP)
                WarpResult(
                    ServerProfile(
                        id = "warp-${System.currentTimeMillis()}",
                        name = "WARP Free (Cloudflare)",
                        protocol = VpnProtocol.WARP,
                        host = host,
                        port = port,
                        transport = "UDP",
                        security = "noise",
                        country = "Cloudflare Edge",
                        verifiedTunnel = true,
                        wgPrivateKey = privB64,
                        publicKey = peerKey,
                        wgAddress = v4.ifBlank { "172.16.0.2/32" },
                        wgAddressV6 = v6
                    )
                )
            } catch (e: Exception) {
                WarpResult(null, "WARP registration error: ${e.message?.take(120) ?: "network unavailable"}")
            }
        }

    private const val API_URL = "https://api.cloudflareclient.com"
    private const val API_VERSION = "v0a5641"
    private const val USER_AGENT = "1.1.1.1/6.38.9-5641 (Android 16.0.0)"
    private const val CF_CLIENT_VERSION = "a-6.38.9-5641"
    private const val DEFAULT_ENDPOINT_HOST = "engage.cloudflareclient.com"
    private const val DEFAULT_ENDPOINT_PORT = 2408
    private const val DEFAULT_PEER_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
}
