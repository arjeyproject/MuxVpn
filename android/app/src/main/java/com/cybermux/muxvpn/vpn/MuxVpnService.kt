package com.cybermux.muxvpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.cybermux.muxvpn.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

enum class MuxConnectionState {
    IDLE, CONNECTING, CONNECTED, RECONNECTING, DISCONNECTING, DISCONNECTED, ERROR
}

data class VpnTunnelSnapshot(
    val state: MuxConnectionState = MuxConnectionState.IDLE,
    val serverName: String = "No Profile Selected",
    val protocol: String = "WARP",
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val rxBps: Long = 0L,
    val txBps: Long = 0L,
    val durationSec: Long = 0L,
    val engineSummary: String = "Standby",
    val killSwitchArmed: Boolean = false,
    val error: String? = null
)

/**
 * Production Android Foreground VpnService for MuxVPN.
 * Orchestrates:
 *  1) Native Xray-core subprocess (libxray.so) on 127.0.0.1:10808
 *  2) Android TUN interface with loop-prevention (addDisallowedApplication)
 *  3) Native hev-socks5-tunnel JNI bridge (hev.htproxy.TProxyService)
 *  4) Live RX/TX throughput polling and strict state invariants.
 */
class MuxVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private var xrayProcess: Process? = null
    private var telemetryJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val serverName = intent.getStringExtra(EXTRA_SERVER_NAME) ?: "MuxVPN Profile"
                val protocol = intent.getStringExtra(EXTRA_PROTOCOL) ?: "VLESS"
                val xrayConfig = intent.getStringExtra(EXTRA_XRAY_CONFIG) ?: ""
                val mtu = intent.getIntExtra(EXTRA_MTU, 1280).coerceIn(1280, 1500)
                val dnsServer = intent.getStringExtra(EXTRA_DNS) ?: "1.1.1.1"
                val socksPort = intent.getIntExtra(EXTRA_SOCKS_PORT, 10808)
                val routeIpv6 = intent.getBooleanExtra(EXTRA_ROUTE_IPV6, true)
                startForeground(NOTIFICATION_ID, buildNotification("Connecting to $serverName..."))
                serviceScope.launch {
                    establishTunnel(serverName, protocol, xrayConfig, mtu, dnsServer, socksPort, routeIpv6)
                }
            }
            ACTION_STOP, ACTION_EMERGENCY_STOP -> {
                val keepKillSwitch = intent.action == ACTION_EMERGENCY_STOP
                serviceScope.launch {
                    tearDownTunnel(keepKillSwitch)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    private suspend fun establishTunnel(
        serverName: String,
        protocol: String,
        xrayConfigJson: String,
        mtu: Int,
        dnsServer: String,
        socksPort: Int,
        routeIpv6: Boolean
    ) {
        tearDownTunnel(keepKillSwitch = false)
        _snapshot.value = VpnTunnelSnapshot(
            state = MuxConnectionState.CONNECTING,
            serverName = serverName,
            protocol = protocol,
            engineSummary = "Starting Xray-core & verifying SOCKS5 listener...",
            killSwitchArmed = true
        )

        try {
            // 1. Copy geo assets if bundled
            val assetDir = File(filesDir, "xray-assets").apply { mkdirs() }
            listOf("geoip.dat", "geosite.dat").forEach { name ->
                val outFile = File(assetDir, name)
                if (!outFile.exists()) {
                    runCatching {
                        assets.open(name).use { input ->
                            outFile.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                }
            }

            // 2. Launch libxray.so if config provided
            val xrayBinary = File(applicationInfo.nativeLibraryDir, "libxray.so")
            var xrayStarted = false
            if (xrayConfigJson.isNotBlank() && xrayBinary.exists()) {
                val configFile = File(filesDir, "xray-active.json")
                configFile.writeText(xrayConfigJson)
                val pb = ProcessBuilder(xrayBinary.absolutePath, "run", "-c", configFile.absolutePath)
                pb.environment()["XRAY_LOCATION_ASSET"] = assetDir.absolutePath
                pb.redirectErrorStream(true)
                xrayProcess = pb.start()

                // Verify local SOCKS5 port accepts connections before marking Connected
                var portReady = false
                repeat(15) {
                    if (!portReady) {
                        delay(150)
                        portReady = isLocalPortOpen(socksPort)
                    }
                }
                if (!portReady) {
                    val stderr = runCatching {
                        xrayProcess?.inputStream?.bufferedReader()?.readText()?.take(320)
                    }.getOrNull() ?: "Xray failed to bind local SOCKS5 port $socksPort."
                    throw IllegalStateException(stderr)
                }
                xrayStarted = true
            } else if (!xrayBinary.exists()) {
                throw IllegalStateException("Native engine libxray.so not found in APK. Build via GitHub Actions release workflow.")
            }

            // 3. Build Android TUN interface (exclude self package to prevent routing loop).
            // IPv6 is routed into the tunnel too (anti-leak): without it, IPv6-capable
            // networks would send traffic outside the VPN (a real IP leak).
            val builder = Builder()
                .setSession("Max VPN · $serverName")
                .setMtu(mtu)
                .addAddress("10.10.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer(sanitizeDnsServer(dnsServer))
                .setBlocking(false)
            if (routeIpv6) {
                builder.addAddress("fdfe:dcba:9876:1::2", 126)
                builder.addRoute("::", 0)
            }

            runCatching { builder.addDisallowedApplication(packageName) }

            val pfd = builder.establish()
                ?: throw IllegalStateException("Android VPN permission was denied or revoked.")
            tunInterface = pfd

            // 4. Write hev-socks5-tunnel YAML config & start native JNI tunnel bridge
            val tproxyConf = File(filesDir, "tproxy.yml")
            val hevIpv6 = if (routeIpv6) "fdfe:dcba:9876:1::2" else "''"
            tproxyConf.writeText(
                """
                tunnel:
                  mtu: $mtu
                  ipv4: 10.10.0.2
                  ipv6: $hevIpv6
                socks5:
                  port: $socksPort
                  address: 127.0.0.1
                  udp: 'udp'
                misc:
                  task-stack-size: 81920
                  connect-timeout: 5000
                  read-write-timeout: 60000
                  log-level: warn
                """.trimIndent()
            )

            val tproxyOk = startHevSocks5Tunnel(tproxyConf.absolutePath, pfd.fd)
            if (!tproxyOk) {
                throw IllegalStateException("hev-socks5-tunnel native bridge failed to start.")
            }

            // 5. Mark CONNECTED only after BOTH Xray-core AND hev-socks5-tunnel are live
            _snapshot.value = VpnTunnelSnapshot(
                state = MuxConnectionState.CONNECTED,
                serverName = serverName,
                protocol = protocol,
                engineSummary = if (xrayStarted) "Xray-core + hev-socks5-tunnel Active" else "Tunnel Active",
                killSwitchArmed = false
            )
            updateNotification("Connected · $serverName ($protocol)")
            startTelemetryLoop()
        } catch (t: Throwable) {
            tearDownTunnel(keepKillSwitch = true)
            _snapshot.value = VpnTunnelSnapshot(
                state = MuxConnectionState.ERROR,
                serverName = serverName,
                protocol = protocol,
                engineSummary = "Connection Failed",
                killSwitchArmed = true,
                error = t.message ?: "Tunnel negotiation failed."
            )
            updateNotification("Max VPN Error: ${t.message?.take(60) ?: "Failed"}")
        }
    }

    private fun startTelemetryLoop() {
        telemetryJob?.cancel()
        telemetryJob = serviceScope.launch {
            var lastRx = 0L
            var lastTx = 0L
            var elapsed = 0L
            while (isActive && _snapshot.value.state == MuxConnectionState.CONNECTED) {
                delay(1000)
                elapsed += 1
                val stats = getHevSocks5Stats()
                val tx = stats?.getOrNull(1) ?: lastTx
                val rx = stats?.getOrNull(3) ?: lastRx
                val rxDelta = (rx - lastRx).coerceAtLeast(0L)
                val txDelta = (tx - lastTx).coerceAtLeast(0L)
                lastRx = rx
                lastTx = tx
                _snapshot.value = _snapshot.value.copy(
                    rxBytes = rx,
                    txBytes = tx,
                    rxBps = rxDelta,
                    txBps = txDelta,
                    durationSec = elapsed
                )
            }
        }
    }

    private fun tearDownTunnel(keepKillSwitch: Boolean) {
        telemetryJob?.cancel()
        telemetryJob = null
        stopHevSocks5Tunnel()
        runCatching { xrayProcess?.destroy() }
        xrayProcess = null
        runCatching { tunInterface?.close() }
        tunInterface = null
        if (_snapshot.value.state != MuxConnectionState.ERROR) {
            _snapshot.value = _snapshot.value.copy(
                state = MuxConnectionState.DISCONNECTED,
                rxBps = 0L,
                txBps = 0L,
                killSwitchArmed = keepKillSwitch,
                engineSummary = if (keepKillSwitch) "Emergency Stop · Fail-Closed" else "Disconnected"
            )
        }
    }

    private fun isLocalPortOpen(port: Int): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 250)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * VpnService.addDnsServer only accepts IP literals; an invalid custom DNS
     * would crash establish() and break every connection. Fall back safely.
     */
    private fun sanitizeDnsServer(dns: String): String {
        val d = dns.trim()
        val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
        val ipv6 = d.contains(":")
        return if (ipv4.matches(d) || ipv6) d else "1.1.1.1"
    }

    // Reflection bridge into hev-socks5-tunnel.aar (hev.htproxy.TProxyService)
    private fun startHevSocks5Tunnel(configPath: String, fd: Int): Boolean {
        return try {
            val cls = Class.forName("hev.htproxy.TProxyService")
            val method = cls.getDeclaredMethod("TProxyStartService", String::class.java, Int::class.javaPrimitiveType)
            method.isAccessible = true
            (method.invoke(null, configPath, fd) as? Boolean) ?: false
        } catch (_: Throwable) {
            false
        }
    }

    private fun stopHevSocks5Tunnel() {
        runCatching {
            val cls = Class.forName("hev.htproxy.TProxyService")
            val method = cls.getDeclaredMethod("TProxyStopService")
            method.isAccessible = true
            method.invoke(null)
        }
    }

    private fun getHevSocks5Stats(): LongArray? {
        return try {
            val cls = Class.forName("hev.htproxy.TProxyService")
            val method = cls.getDeclaredMethod("TProxyGetStats")
            method.isAccessible = true
            method.invoke(null) as? LongArray
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildNotification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Max VPN Tunnel Status", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MuxVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("Max VPN")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openIntent)
            .addAction(Notification.Action.Builder(null, "Disconnect", stopIntent).build())
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFICATION_ID, buildNotification(text))
        }
    }

    override fun onDestroy() {
        tearDownTunnel(keepKillSwitch = false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private val _snapshot = MutableStateFlow(VpnTunnelSnapshot())
        val snapshot: StateFlow<VpnTunnelSnapshot> = _snapshot.asStateFlow()

        private const val CHANNEL_ID = "muxvpn_tunnel_channel"
        private const val NOTIFICATION_ID = 2001

        const val ACTION_START = "com.cybermux.muxvpn.ACTION_START"
        const val ACTION_STOP = "com.cybermux.muxvpn.ACTION_STOP"
        const val ACTION_EMERGENCY_STOP = "com.cybermux.muxvpn.ACTION_EMERGENCY_STOP"
        const val EXTRA_SERVER_NAME = "extra_server_name"
        const val EXTRA_PROTOCOL = "extra_protocol"
        const val EXTRA_XRAY_CONFIG = "extra_xray_config"
        const val EXTRA_MTU = "extra_mtu"
        const val EXTRA_DNS = "extra_dns"
        const val EXTRA_SOCKS_PORT = "extra_socks_port"
        const val EXTRA_ROUTE_IPV6 = "extra_route_ipv6"
    }
}
