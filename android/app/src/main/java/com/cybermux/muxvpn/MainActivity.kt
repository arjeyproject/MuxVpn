package com.cybermux.muxvpn

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.cybermux.muxvpn.model.*
import com.cybermux.muxvpn.network.NetworkToolsEngine
import com.cybermux.muxvpn.ui.screens.*
import com.cybermux.muxvpn.ui.theme.MuxVpnTheme
import com.cybermux.muxvpn.ui.theme.tr
import com.cybermux.muxvpn.ui.welcome.CyberMuxWelcomeScreen
import com.cybermux.muxvpn.vpn.MuxConnectionState
import com.cybermux.muxvpn.vpn.MuxVpnService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingStartProfile: ServerProfile? = null
    private var pendingDns: String = "1.1.1.1"
    private var pendingMtu: Int = 1280
    private var pendingStaticProxy: StaticProxyItem? = null

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                pendingStartProfile?.let { launchTunnelService(it, pendingDns, pendingMtu, pendingStaticProxy) }
            }
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional permission */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        maybeRequestNotificationPermission()
        val prefs = getSharedPreferences("muxvpn_prefs", Context.MODE_PRIVATE)

        setContent {
            var showWelcome by remember { mutableStateOf(!prefs.getBoolean("onboarded_v2", false)) }
            var isPersian by remember { mutableStateOf(prefs.getBoolean("lang_fa", false)) }
            var darkTheme by remember { mutableStateOf(prefs.getBoolean("theme_dark", true)) }
            var killSwitch by remember { mutableStateOf(prefs.getBoolean("kill_switch", true)) }
            var customDns by remember { mutableStateOf(prefs.getString("dns", "1.1.1.1") ?: "1.1.1.1") }
            var mtu by remember { mutableIntStateOf(prefs.getInt("mtu", 1280)) }

            var selectedTab by remember { mutableIntStateOf(0) }
            var servers by remember {
                mutableStateOf(loadSavedServers(prefs))
            }
            var activeServerId by remember {
                mutableStateOf(prefs.getString("active_server_id", null) ?: servers.firstOrNull()?.id)
            }
            LaunchedEffect(servers) {
                saveServers(prefs, servers)
            }
            LaunchedEffect(activeServerId) {
                prefs.edit().putString("active_server_id", activeServerId).apply()
            }
            var torMode by remember { mutableStateOf(TorChainMode.MODE_B_TOR_STATIC_EGRESS) }
            var staticProxy by remember { mutableStateOf<StaticProxyItem?>(null) }
            var proxyIp by remember { mutableStateOf(ProxyIpReport()) }

            val vpnSnapshot by MuxVpnService.snapshot.collectAsState()
            val activeServer = servers.find { it.id == activeServerId } ?: servers.firstOrNull()

            LaunchedEffect(Unit) {
                proxyIp = NetworkToolsEngine.fetchLiveProxyIpReport()
            }

            MuxVpnTheme(darkTheme = darkTheme, isPersianRtl = isPersian) {
                if (showWelcome) {
                    CyberMuxWelcomeScreen(
                        isPersian = isPersian,
                        onToggleLanguage = {
                            isPersian = !isPersian
                            prefs.edit().putBoolean("lang_fa", isPersian).apply()
                        },
                        onEnterMuxVpn = {
                            prefs.edit().putBoolean("onboarded_v2", true).apply()
                            showWelcome = false
                        }
                    )
                } else {
                    val navItems = listOf(
                        Triple(tr(isPersian, "Home", "خانه"), Icons.Default.Home, 0),
                        Triple(tr(isPersian, "VPN", "وی‌پی‌ان"), Icons.Default.Shield, 1),
                        Triple(tr(isPersian, "Scanner", "اسکنر"), Icons.Default.Radar, 2),
                        Triple(tr(isPersian, "Tools", "ابزارها"), Icons.Default.Build, 3),
                        Triple(tr(isPersian, "Profile", "پروفایل"), Icons.Default.Person, 4)
                    )

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                navItems.forEach { (label, icon, idx) ->
                                    NavigationBarItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label, fontSize = 10.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (selectedTab) {
                                0 -> HomeDashboardScreen(
                                    isFa = isPersian,
                                    snapshot = vpnSnapshot,
                                    activeServer = activeServer,
                                    proxyIp = proxyIp,
                                    onToggleConnect = {
                                        if (vpnSnapshot.state == MuxConnectionState.CONNECTED ||
                                            vpnSnapshot.state == MuxConnectionState.CONNECTING
                                        ) {
                                            stopTunnelService(emergency = false)
                                        } else {
                                            val srv = activeServer
                                            if (srv != null) {
                                                requestAndStartVpn(
                                                    srv,
                                                    customDns,
                                                    mtu,
                                                    if (torMode == TorChainMode.MODE_B_TOR_STATIC_EGRESS) staticProxy else null
                                                )
                                            } else {
                                                selectedTab = 1
                                            }
                                        }
                                    },
                                    onSmartConnect = {
                                        val best = servers.firstOrNull { it.protocol != VpnProtocol.TOR } ?: activeServer
                                        if (best != null) {
                                            activeServerId = best.id
                                            requestAndStartVpn(best, customDns, mtu, null)
                                        } else {
                                            selectedTab = 1
                                        }
                                    },
                                    onNavigateTab = { selectedTab = it }
                                )

                                1 -> VpnHubScreen(
                                    isFa = isPersian,
                                    servers = servers,
                                    activeServerId = activeServerId,
                                    onSelectServer = { activeServerId = it.id },
                                    onAddServer = { added ->
                                        servers = listOf(added) + servers
                                        activeServerId = added.id
                                    },
                                    onDeleteServer = { id ->
                                        servers = servers.filterNot { it.id == id }
                                        if (activeServerId == id) activeServerId = servers.firstOrNull()?.id
                                    }
                                )

                                2 -> ScannerScreen(
                                    isFa = isPersian,
                                    onApplyEndpoint = { ep ->
                                        val existingWg = servers.firstOrNull { it.wgPrivateKey.isNotBlank() }
                                        val created = ServerProfile(
                                            id = "scan-${System.currentTimeMillis()}",
                                            name = "Scanned ${ep.protocol} (${ep.ip})",
                                            protocol = if (ep.protocol == "MASQUE") VpnProtocol.WARP_MASQUE else VpnProtocol.WARP,
                                            host = ep.ip,
                                            port = ep.port,
                                            transport = "UDP",
                                            security = "noise",
                                            country = "Cloudflare Edge",
                                            latencyMs = ep.latencyMs,
                                            verifiedTunnel = ep.verifiedTunnel,
                                            wgPrivateKey = existingWg?.wgPrivateKey ?: "",
                                            publicKey = existingWg?.publicKey ?: "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
                                        )
                                        servers = listOf(created) + servers
                                        activeServerId = created.id
                                        selectedTab = 0
                                    }
                                )

                                3 -> ToolsScreen(
                                    isFa = isPersian,
                                    proxyIp = proxyIp,
                                    torMode = torMode,
                                    staticProxy = staticProxy,
                                    onSelectTorMode = { torMode = it },
                                    onSaveStaticProxy = { staticProxy = it },
                                    onRefreshProxyIp = {
                                        lifecycleScope.launch {
                                            proxyIp = NetworkToolsEngine.fetchLiveProxyIpReport()
                                        }
                                    },
                                    onEmergencyStop = { stopTunnelService(emergency = true) }
                                )

                                4 -> ProfileScreen(
                                    isFa = isPersian,
                                    darkTheme = darkTheme,
                                    killSwitch = killSwitch,
                                    customDns = customDns,
                                    mtu = mtu,
                                    onToggleLanguage = {
                                        isPersian = !isPersian
                                        prefs.edit().putBoolean("lang_fa", isPersian).apply()
                                    },
                                    onToggleTheme = {
                                        darkTheme = !darkTheme
                                        prefs.edit().putBoolean("theme_dark", darkTheme).apply()
                                    },
                                    onToggleKillSwitch = {
                                        killSwitch = it
                                        prefs.edit().putBoolean("kill_switch", it).apply()
                                    },
                                    onUpdateDns = {
                                        customDns = it
                                        prefs.edit().putString("dns", it).apply()
                                    },
                                    onUpdateMtu = {
                                        mtu = it
                                        prefs.edit().putInt("mtu", it).apply()
                                    },
                                    onRevisitWelcome = { showWelcome = true }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestAndStartVpn(
        profile: ServerProfile,
        dns: String,
        mtu: Int,
        chainUpstream: StaticProxyItem?
    ) {
        pendingStartProfile = profile
        pendingDns = dns
        pendingMtu = mtu
        pendingStaticProxy = chainUpstream

        val consent = VpnService.prepare(this)
        if (consent != null) {
            vpnPermissionLauncher.launch(consent)
        } else {
            launchTunnelService(profile, dns, mtu, chainUpstream)
        }
    }

    private fun launchTunnelService(
        profile: ServerProfile,
        dns: String,
        mtu: Int,
        chainUpstream: StaticProxyItem?
    ) {
        val xrayJson = MuxConfigParser.generateXrayConfigJson(
            profile = profile,
            dnsServer = dns.ifBlank { "1.1.1.1" },
            socksPort = 10808,
            chainUpstream = chainUpstream
        )
        val intent = Intent(this, MuxVpnService::class.java).apply {
            action = MuxVpnService.ACTION_START
            putExtra(MuxVpnService.EXTRA_SERVER_NAME, profile.name)
            putExtra(MuxVpnService.EXTRA_PROTOCOL, profile.protocol.displayName)
            putExtra(MuxVpnService.EXTRA_XRAY_CONFIG, xrayJson)
            putExtra(MuxVpnService.EXTRA_DNS, dns.ifBlank { "1.1.1.1" })
            putExtra(MuxVpnService.EXTRA_MTU, mtu)
            putExtra(MuxVpnService.EXTRA_SOCKS_PORT, 10808)
        }
        startForegroundService(intent)
    }

    private fun stopTunnelService(emergency: Boolean) {
        val intent = Intent(this, MuxVpnService::class.java).apply {
            action = if (emergency) MuxVpnService.ACTION_EMERGENCY_STOP else MuxVpnService.ACTION_STOP
        }
        startService(intent)
    }

    private fun loadSavedServers(prefs: SharedPreferences): List<ServerProfile> {
        val raw = prefs.getString("saved_servers_json", null)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<ServerProfile>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val proto = runCatching { VpnProtocol.valueOf(o.optString("protocol", "VLESS")) }
                        .getOrDefault(VpnProtocol.VLESS)
                    out.add(
                        ServerProfile(
                            id = o.optString("id", "srv-$i"),
                            name = o.optString("name", "Imported Server"),
                            protocol = proto,
                            host = o.optString("host", ""),
                            port = o.optInt("port", 443),
                            transport = o.optString("transport", "TCP"),
                            security = o.optString("security", "tls"),
                            country = o.optString("country", "Edge"),
                            latencyMs = o.optInt("latencyMs", 0),
                            verifiedTunnel = o.optBoolean("verifiedTunnel", false),
                            rawUri = o.optString("rawUri", ""),
                            uuidOrPassword = o.optString("uuidOrPassword", ""),
                            sni = o.optString("sni", ""),
                            publicKey = o.optString("publicKey", ""),
                            shortId = o.optString("shortId", ""),
                            pathOrService = o.optString("pathOrService", ""),
                            method = o.optString("method", "aes-256-gcm"),
                            wgPrivateKey = o.optString("wgPrivateKey", ""),
                            wgAddress = o.optString("wgAddress", "172.16.0.2/32"),
                            username = o.optString("username", "")
                        )
                    )
                }
                if (out.isNotEmpty()) return out
            }
        }
        return listOf(
            ServerProfile(
                id = "default-tor",
                name = "Local Tor SOCKS5 (127.0.0.1:9050)",
                protocol = VpnProtocol.TOR,
                host = "127.0.0.1",
                port = 9050,
                transport = "SOCKS5",
                security = "none",
                country = "Onion Network"
            )
        )
    }

    private fun saveServers(prefs: SharedPreferences, list: List<ServerProfile>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("protocol", s.protocol.name)
                    .put("host", s.host)
                    .put("port", s.port)
                    .put("transport", s.transport)
                    .put("security", s.security)
                    .put("country", s.country)
                    .put("latencyMs", s.latencyMs)
                    .put("verifiedTunnel", s.verifiedTunnel)
                    .put("rawUri", s.rawUri)
                    .put("uuidOrPassword", s.uuidOrPassword)
                    .put("sni", s.sni)
                    .put("publicKey", s.publicKey)
                    .put("shortId", s.shortId)
                    .put("pathOrService", s.pathOrService)
                    .put("method", s.method)
                    .put("wgPrivateKey", s.wgPrivateKey)
                    .put("wgAddress", s.wgAddress)
                    .put("username", s.username)
            )
        }
        prefs.edit().putString("saved_servers_json", arr.toString()).apply()
    }
}
