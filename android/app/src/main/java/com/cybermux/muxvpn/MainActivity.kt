package com.cybermux.muxvpn

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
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
import com.cybermux.muxvpn.network.WarpEngine
import com.cybermux.muxvpn.ui.screens.*
import com.cybermux.muxvpn.ui.theme.MuxVpnTheme
import com.cybermux.muxvpn.ui.theme.tr
import com.cybermux.muxvpn.ui.welcome.CyberMuxWelcomeScreen
import com.cybermux.muxvpn.vpn.MuxConnectionState
import com.cybermux.muxvpn.vpn.MuxVpnService
import com.cybermux.muxvpn.vpn.TorCore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingStartProfile: ServerProfile? = null
    private var pendingDns: String = "1.1.1.1"
    private var pendingMtu: Int = 1280
    private var pendingStaticProxy: StaticProxyItem? = null
    private var pendingRouteIpv6: Boolean = true

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                pendingStartProfile?.let {
                    launchTunnelService(it, pendingDns, pendingMtu, pendingStaticProxy, pendingRouteIpv6)
                }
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
            var routeIpv6 by remember { mutableStateOf(prefs.getBoolean("route_ipv6", true)) }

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
            var torMode by remember { mutableStateOf(TorChainMode.MODE_A_STANDARD_TOR) }
            var staticProxy by remember { mutableStateOf<StaticProxyItem?>(null) }
            var proxyIp by remember { mutableStateOf(ProxyIpReport()) }
            var tunnelIp by remember { mutableStateOf<ProxyIpReport?>(null) }
            var warpCreating by remember { mutableStateOf(false) }
            var warpStatus by remember { mutableStateOf<String?>(null) }

            val vpnSnapshot by MuxVpnService.snapshot.collectAsState()
            val activeServer = servers.find { it.id == activeServerId } ?: servers.firstOrNull()
            val torState by TorCore.state.collectAsState()

            LaunchedEffect(Unit) {
                proxyIp = NetworkToolsEngine.fetchLiveProxyIpReport()
            }
            // When the tunnel comes up, show the REAL egress IP (via the local SOCKS5
            // listener, so the answer reflects the VPN exit country).
            LaunchedEffect(vpnSnapshot.state) {
                if (vpnSnapshot.state == MuxConnectionState.CONNECTED) {
                    tunnelIp = NetworkToolsEngine.fetchTunnelIpViaSocks(10808)
                }
            }

            val createFreeWarp: (Boolean) -> Unit = { autoConnect ->
                lifecycleScope.launch {
                    warpCreating = true
                    warpStatus = null
                    val res = WarpEngine.registerFreeWarp()
                    warpCreating = false
                    val profile = res.profile
                    if (profile != null) {
                        servers = listOf(profile) + servers
                        activeServerId = profile.id
                        warpStatus = tr(isPersian, "Free WARP account created successfully.", "حساب رایگان WARP ساخته شد.")
                        if (autoConnect) requestAndStartVpn(profile, customDns, mtu, null, routeIpv6)
                    } else {
                        warpStatus = res.error ?: "WARP registration failed."
                    }
                }
            }

            // Aether Core panel: WARP chip reuses an existing account when present.
            val connectWarp: () -> Unit = {
                val warp = servers.firstOrNull { it.protocol == VpnProtocol.WARP && isProfileUsable(it) }
                if (warp != null) {
                    activeServerId = warp.id
                    requestAndStartVpn(warp, customDns, mtu, null, routeIpv6)
                } else {
                    createFreeWarp(true)
                }
            }

            // Aether Core panel: one-tap Tor (built-in core, 9050) / Psiphon (1080) local chains.
            val connectLocalChain: (VpnProtocol, String) -> Unit = { proto, name ->
                val existing = servers.firstOrNull { it.protocol == proto }
                val profile = existing ?: ServerProfile(
                    id = "${proto.name.lowercase()}-local",
                    name = name,
                    protocol = proto,
                    host = "127.0.0.1",
                    port = if (proto == VpnProtocol.TOR) 9050 else 1080,
                    transport = "SOCKS5",
                    security = "none",
                    country = if (proto == VpnProtocol.TOR) "Tor Network" else "Psiphon Network"
                )
                if (existing == null) servers = listOf(profile) + servers
                activeServerId = profile.id
                val chain = if (proto == VpnProtocol.TOR &&
                    torMode == TorChainMode.MODE_B_TOR_STATIC_EGRESS
                ) staticProxy else null
                if (proto == VpnProtocol.TOR) {
                    // Start the bundled tor binary first; connect the VPN only once its
                    // SOCKS port is actually serving (bootstrap complete or already ready).
                    lifecycleScope.launch {
                        TorCore.start(applicationContext)
                        val ok = waitForTorCoreReady()
                        runCatching { TorCore.newCircuit() } // fresh exit circuit
                        if (ok) {
                            requestAndStartVpn(profile, customDns, mtu, chain, routeIpv6)
                        } else {
                            Toast.makeText(
                                this@MainActivity,
                                tr(isPersian, "Tor core failed — see Home for details.", "هسته تور ناموفق بود — جزئیات در صفحه اول."),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } else {
                    requestAndStartVpn(profile, customDns, mtu, chain, routeIpv6)
                }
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
                                    tunnelIp = tunnelIp,
                                    warpCreating = warpCreating,
                                    warpStatus = warpStatus,
                                    torMode = torMode,
                                    staticProxySet = staticProxy != null,
                                    torState = torState,
                                    onToggleConnect = {
                                        if (vpnSnapshot.state == MuxConnectionState.CONNECTED ||
                                            vpnSnapshot.state == MuxConnectionState.CONNECTING
                                        ) {
                                            stopTunnelService(emergency = false)
                                        } else {
                                            val srv = activeServer
                                            if (srv != null) {
                                                val chain = if (srv.protocol == VpnProtocol.TOR &&
                                                    torMode == TorChainMode.MODE_B_TOR_STATIC_EGRESS
                                                ) staticProxy else null
                                                requestAndStartVpn(srv, customDns, mtu, chain, routeIpv6)
                                            } else {
                                                // One-tap free start: register WARP and connect
                                                createFreeWarp(true)
                                            }
                                        }
                                    },
                                    onSmartConnect = {
                                        val best = servers.firstOrNull { isProfileUsable(it) }
                                        if (best != null) {
                                            activeServerId = best.id
                                            requestAndStartVpn(best, customDns, mtu, null, routeIpv6)
                                        } else {
                                            createFreeWarp(true)
                                        }
                                    },
                                    onConnectWarp = connectWarp,
                                    onConnectTor = { connectLocalChain(VpnProtocol.TOR, "Tor (Bundled Core · 9050)") },
                                    onConnectPsiphon = { connectLocalChain(VpnProtocol.PSIPHON, "Psiphon Chain (SOCKS · 1080)") },
                                    onSelectTorMode = { torMode = it },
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
                                    onAddServers = { added ->
                                        if (added.isNotEmpty()) {
                                            servers = added + servers
                                            activeServerId = added.first().id
                                        }
                                    },
                                    onDeleteServer = { id ->
                                        servers = servers.filterNot { it.id == id }
                                        if (activeServerId == id) activeServerId = servers.firstOrNull()?.id
                                    },
                                    warpCreating = warpCreating,
                                    warpStatus = warpStatus,
                                    onCreateFreeWarp = { createFreeWarp(false) }
                                )

                                2 -> ScannerScreen(
                                    isFa = isPersian,
                                    onApplyEndpoint = { ep ->
                                        lifecycleScope.launch {
                                            // WireGuard/WARP endpoints need account keys; if the user
                                            // has none yet, create a free WARP account on the spot.
                                            val existingWg = servers.firstOrNull { it.wgPrivateKey.isNotBlank() }
                                            val keys = if (existingWg != null) {
                                                existingWg.wgPrivateKey to existingWg.publicKey
                                            } else {
                                                val reg = WarpEngine.registerFreeWarp()
                                                if (reg.profile != null) {
                                                    servers = listOf(reg.profile) + servers
                                                    reg.profile.wgPrivateKey to reg.profile.publicKey
                                                } else null
                                            }
                                            if (keys != null) {
                                                val created = ServerProfile(
                                                    id = "scan-${System.currentTimeMillis()}",
                                                    name = "Scanned ${ep.protocol} (${ep.ip})",
                                                    protocol = VpnProtocol.WARP,
                                                    host = ep.ip,
                                                    port = ep.port,
                                                    transport = "UDP",
                                                    security = "noise",
                                                    country = "Cloudflare Edge",
                                                    latencyMs = ep.latencyMs,
                                                    verifiedTunnel = ep.verifiedTunnel,
                                                    wgPrivateKey = keys.first,
                                                    publicKey = keys.second,
                                                    wgAddress = (servers.firstOrNull { it.wgPrivateKey.isNotBlank() })?.wgAddress ?: "172.16.0.2/32",
                                                    wgAddressV6 = (servers.firstOrNull { it.wgPrivateKey.isNotBlank() })?.wgAddressV6 ?: ""
                                                )
                                                servers = listOf(created) + servers
                                                activeServerId = created.id
                                                selectedTab = 0
                                            }
                                        }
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
                                    routeIpv6 = routeIpv6,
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
                                    onToggleIpv6 = {
                                        routeIpv6 = it
                                        prefs.edit().putBoolean("route_ipv6", it).apply()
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

    /** A profile is connectable only if its required credentials exist. */
    private fun isProfileUsable(p: ServerProfile): Boolean = when (p.protocol) {
        VpnProtocol.WIREGUARD, VpnProtocol.WARP -> p.wgPrivateKey.isNotBlank() && p.publicKey.isNotBlank()
        VpnProtocol.VLESS -> p.uuidOrPassword.length >= 16 && p.host.isNotBlank()
        VpnProtocol.VMESS, VpnProtocol.TROJAN, VpnProtocol.SHADOWSOCKS -> p.uuidOrPassword.isNotBlank() && p.host.isNotBlank()
        VpnProtocol.SOCKS5 -> p.host.isNotBlank()
        VpnProtocol.TOR -> true // bundled tor core serves 127.0.0.1:9050
        VpnProtocol.PSIPHON -> true // requires Psiphon app in proxy mode on 127.0.0.1:1080
    }

    private fun requestAndStartVpn(
        profile: ServerProfile,
        dns: String,
        mtu: Int,
        chainUpstream: StaticProxyItem?,
        routeIpv6: Boolean = true
    ) {
        pendingStartProfile = profile
        pendingDns = dns
        pendingMtu = mtu
        pendingStaticProxy = chainUpstream
        pendingRouteIpv6 = routeIpv6

        val consent = VpnService.prepare(this)
        if (consent != null) {
            vpnPermissionLauncher.launch(consent)
        } else {
            launchTunnelService(profile, dns, mtu, chainUpstream, routeIpv6)
        }
    }

    private fun launchTunnelService(
        profile: ServerProfile,
        dns: String,
        mtu: Int,
        chainUpstream: StaticProxyItem?,
        routeIpv6: Boolean = true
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
            putExtra(MuxVpnService.EXTRA_ROUTE_IPV6, routeIpv6)
        }
        startForegroundService(intent)
    }

    private fun stopTunnelService(emergency: Boolean) {
        val intent = Intent(this, MuxVpnService::class.java).apply {
            action = if (emergency) MuxVpnService.ACTION_EMERGENCY_STOP else MuxVpnService.ACTION_STOP
        }
        startService(intent)
        // The bundled tor core is only needed while the tunnel runs.
        TorCore.stop()
    }

    /** Suspend until the bundled Tor core reports Ready (or fails/times out). */
    private suspend fun waitForTorCoreReady(): Boolean {
        var waitedMs = 0
        while (waitedMs < 150_000) {
            when (val st = TorCore.state.value) {
                is TorCore.TorCoreState.Ready -> return true
                is TorCore.TorCoreState.Failed -> return false
                else -> {
                    kotlinx.coroutines.delay(500)
                    waitedMs += 500
                }
            }
        }
        return TorCore.state.value is TorCore.TorCoreState.Ready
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
                            wgAddressV6 = o.optString("wgAddressV6", ""),
                            wgPresharedKey = o.optString("wgPresharedKey", ""),
                            username = o.optString("username", "")
                        )
                    )
                }
                if (out.isNotEmpty()) return out
                }
        }
        // No fake default profile: a fresh install offers the one-tap free WARP
        // setup on the Home screen instead of a guaranteed-failing Tor entry.
        return emptyList()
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
                    .put("wgAddressV6", s.wgAddressV6)
                    .put("wgPresharedKey", s.wgPresharedKey)
                    .put("username", s.username)
            )
        }
        prefs.edit().putString("saved_servers_json", arr.toString()).apply()
    }
}
