package com.cybermux.muxvpn.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Unit tests for the MuxConfigParser engine (pure JVM, org.json real impl). */
class MuxConfigParserTest {

    @Test
    fun `parses vless reality with transport`() {
        val res = MuxConfigParser.parse(
            "vless://11111111-2222-3333-4444-555555555556@example.com:443?security=reality&pbk=SbVKOEMjK0sIlbwg4akyBg5mL5KZwt4QeW5fFZl8Uhw&sid=a1b2c3d4&type=grpc&serviceName=GrpcService&sni=www.yahoo.com#MyNode"
        )
        assertTrue(res.valid)
        val p = res.profile!!
        assertEquals(VpnProtocol.VLESS, p.protocol)
        assertEquals("example.com", p.host)
        assertEquals(443, p.port)
        assertEquals("reality", p.security)
        assertEquals("GRPC", p.transport)
        assertEquals("www.yahoo.com", p.sni)
        assertEquals("a1b2c3d4", p.shortId)
        assertEquals("GrpcService", p.pathOrService)
        assertEquals("MyNode", p.name)
    }

    @Test
    fun `parses vmess base64 json`() {
        val json = JSONObject()
            .put("add", "vm.example.net")
            .put("port", "8443")
            .put("id", "aaaaaaaa-bbbb-cccc-dddd-eeeeffffffff")
            .put("net", "ws")
            .put("tls", "tls")
            .put("sni", "cdn.example.net")
            .put("path", "/wspath")
            .put("ps", "VM Node")
        val link = "vmess://" + Base64.getEncoder().encodeToString(json.toString().toByteArray())
        val res = MuxConfigParser.parse(link)
        assertTrue(res.valid)
        val p = res.profile!!
        assertEquals(VpnProtocol.VMESS, p.protocol)
        assertEquals("vm.example.net", p.host)
        assertEquals(8443, p.port)
        assertEquals("WS", p.transport)
        assertEquals("tls", p.security)
        assertEquals("/wspath", p.pathOrService)
    }

    @Test
    fun `parses wireguard config with ipv6 and psk and marks warp`() {
        val conf = """
            [Interface]
            PrivateKey = qF3GVJNFhEGqjZIOXLxJvYZRlTcUEzNPbNfxUPhU1X0=
            Address = 172.16.0.2/32, 2606:4700:110:8a9c:6995:c78e:d063:9aca/128
            DNS = 1.1.1.1

            [Peer]
            PublicKey = bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=
            PresharedKey = 0000000000000000000000000000000000000000000000000000000000000000=
            AllowedIPs = 0.0.0.0/0, ::/0
            Endpoint = engage.cloudflareclient.com:2408
        """.trimIndent()
        val res = MuxConfigParser.parse(conf)
        assertTrue(res.valid)
        val p = res.profile!!
        assertEquals(VpnProtocol.WARP, p.protocol)
        assertEquals("engage.cloudflareclient.com", p.host)
        assertEquals(2408, p.port)
        assertEquals("172.16.0.2/32", p.wgAddress)
        assertEquals("2606:4700:110:8a9c:6995:c78e:d063:9aca/128", p.wgAddressV6)
        assertTrue(p.wgPresharedKey.isNotBlank())
    }

    @Test
    fun `xray config for tor and psiphon chain to the right local socks ports`() {
        val torProfile = ServerProfile(
            id = "tor-test",
            name = "Tor",
            protocol = VpnProtocol.TOR,
            host = "127.0.0.1",
            port = 9050,
            transport = "SOCKS5",
            security = "none"
        )
        val torCfg = JSONObject(MuxConfigParser.generateXrayConfigJson(torProfile))
        val torServer = torCfg.getJSONArray("outbounds").getJSONObject(0)
            .getJSONObject("settings").getJSONArray("servers").getJSONObject(0)
        assertEquals("127.0.0.1", torServer.getString("address"))
        assertEquals(9050, torServer.getInt("port"))

        val psiphonProfile = ServerProfile(
            id = "psiphon-test",
            name = "Psiphon",
            protocol = VpnProtocol.PSIPHON,
            host = "127.0.0.1",
            port = 1080,
            transport = "SOCKS5",
            security = "none"
        )
        val psCfg = JSONObject(MuxConfigParser.generateXrayConfigJson(psiphonProfile))
        val psServer = psCfg.getJSONArray("outbounds").getJSONObject(0)
            .getJSONObject("settings").getJSONArray("servers").getJSONObject(0)
        assertEquals("127.0.0.1", psServer.getString("address"))
        assertEquals(1080, psServer.getInt("port"))
    }

    @Test
    fun `parseMany imports multi-line subscription and skips invalid`() {
        val body = listOf(
            "vless://11111111-2222-3333-4444-555555555556@a.io:443#one",
            "not a config line",
            "vless://21111111-2222-3333-4444-555555555556@b.io:443#two"
        ).joinToString("\n")
        val (profiles, skipped) = MuxConfigParser.parseMany(body)
        assertEquals(2, profiles.size)
        assertTrue(skipped.isNotBlank())
    }

    @Test
    fun `parseMany decodes base64 subscription blob`() {
        val body = listOf(
            "vless://11111111-2222-3333-4444-555555555556@a.io:443#one",
            "vless://21111111-2222-3333-4444-555555555556@b.io:443#two"
        ).joinToString("\n")
        val blob = Base64.getEncoder().encodeToString(body.toByteArray())
        val (profiles, _) = MuxConfigParser.parseMany(blob)
        assertEquals(2, profiles.size)
    }

    @Test
    fun `xray config for warp includes both address families and keepalive`() {
        val profile = ServerProfile(
            id = "warp-test",
            name = "WARP",
            protocol = VpnProtocol.WARP,
            host = "engage.cloudflareclient.com",
            port = 2408,
            transport = "UDP",
            wgPrivateKey = "priv",
            publicKey = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
            wgAddress = "172.16.0.2/32",
            wgAddressV6 = "2606:4700:110::/128"
        )
        val cfg = JSONObject(MuxConfigParser.generateXrayConfigJson(profile))
        val outbounds = cfg.getJSONArray("outbounds")
        val wg = outbounds.getJSONObject(0)
        assertEquals("proxy", wg.getString("tag"))
        assertEquals("wireguard", wg.getString("protocol"))
        val settings = wg.getJSONObject("settings")
        assertEquals(2, settings.getJSONArray("address").length())
        assertEquals(1280, settings.getInt("mtu"))
        val peer = settings.getJSONArray("peers").getJSONObject(0)
        assertEquals("engage.cloudflareclient.com:2408", peer.getString("endpoint"))
        assertEquals(25, peer.getInt("keepAlive"))
        val inbound = cfg.getJSONArray("inbounds").getJSONObject(0)
        assertEquals(10808, inbound.getInt("port"))
        assertEquals("socks", inbound.getString("protocol"))
    }

    @Test
    fun `xray config for vless reality sets vision flow and reality settings`() {
        val profile = ServerProfile(
            id = "vless-test",
            name = "R",
            protocol = VpnProtocol.VLESS,
            host = "s.io",
            port = 443,
            transport = "TCP",
            security = "reality",
            uuidOrPassword = "11111111-2222-3333-4444-555555555556",
            sni = "www.cloudflare.com",
            publicKey = "pub",
            shortId = "abcd"
        )
        val cfg = JSONObject(MuxConfigParser.generateXrayConfigJson(profile))
        val wg = cfg.getJSONArray("outbounds").getJSONObject(0)
        assertEquals("vless", wg.getString("protocol"))
        val user = wg.getJSONObject("settings").getJSONArray("vnext").getJSONObject(0)
            .getJSONArray("users").getJSONObject(0)
        assertEquals("xtls-rprx-vision", user.getString("flow"))
        val reality = wg.getJSONObject("streamSettings").getJSONObject("realitySettings")
        assertEquals("www.cloudflare.com", reality.getString("serverName"))
        assertEquals("abcd", reality.getString("shortId"))
    }
}
