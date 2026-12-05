package com.cybermux.muxvpn.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermux.muxvpn.model.*
import com.cybermux.muxvpn.network.NetworkToolsEngine
import com.cybermux.muxvpn.ui.theme.MuxColors
import com.cybermux.muxvpn.ui.theme.tr
import com.cybermux.muxvpn.vpn.MuxConnectionState
import com.cybermux.muxvpn.vpn.VpnTunnelSnapshot
import kotlinx.coroutines.launch

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    if (bytes < 1024L * 1024L) return String.format("%.1f KB", bytes / 1024.0)
    if (bytes < 1024L * 1024L * 1024L) return String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    return String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

private fun formatDuration(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return String.format("%02d:%02d:%02d", h, m, s)
}

@Composable
fun HomeDashboardScreen(
    isFa: Boolean,
    snapshot: VpnTunnelSnapshot,
    activeServer: ServerProfile?,
    proxyIp: ProxyIpReport,
    onToggleConnect: () -> Unit,
    onSmartConnect: () -> Unit,
    onNavigateTab: (Int) -> Unit
) {
    val isConnected = snapshot.state == MuxConnectionState.CONNECTED
    val isBusy = snapshot.state == MuxConnectionState.CONNECTING ||
        snapshot.state == MuxConnectionState.RECONNECTING ||
        snapshot.state == MuxConnectionState.DISCONNECTING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Primary Connect Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeServer?.name ?: tr(isFa, "Import a VPN Config First", "ابتدا یک کانفیگ VPN اضافه کنید"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeServer?.let { "${it.protocol.displayName} · ${it.host}:${it.port}" }
                                ?: tr(isFa, "Go to VPN tab to paste VLESS, VMess, Trojan, SS, or WireGuard", "به تب وی‌پی‌ان بروید و کانفیگ خود را وارد کنید"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Text(
                        text = snapshot.state.name,
                        color = when (snapshot.state) {
                            MuxConnectionState.CONNECTED -> MuxColors.EmeraldOk
                            MuxConnectionState.ERROR -> MuxColors.CrimsonErr
                            MuxConnectionState.CONNECTING, MuxConnectionState.RECONNECTING -> MuxColors.AmberWarn
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Large Circular Connect Button
                val btnColor = when {
                    isConnected -> MuxColors.EmeraldOk
                    isBusy -> MuxColors.AmberWarn
                    snapshot.state == MuxConnectionState.ERROR -> MuxColors.CrimsonErr
                    else -> MuxColors.SignalOrange
                }
                Button(
                    onClick = onToggleConnect,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = btnColor),
                    modifier = Modifier.size(148.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = "Connect VPN",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when {
                                isConnected -> tr(isFa, "Disconnect", "قطع اتصال")
                                isBusy -> tr(isFa, "Connecting", "در حال اتصال")
                                else -> tr(isFa, "Connect", "اتصال")
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                Text(
                    text = snapshot.engineSummary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )

                snapshot.error?.let { err ->
                    Text(
                        text = err,
                        color = MuxColors.CrimsonErr,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Button(
                    onClick = onSmartConnect,
                    colors = ButtonDefaults.buttonColors(containerColor = MuxColors.ElectricBlue),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr(isFa, "Smart Connect (Best Verified Route)", "اتصال هوشمند (بهترین مسیر)"),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Live Telemetry Grid
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = tr(isFa, "Live Tunnel Telemetry", "آمار زنده تونل"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricBlock(tr(isFa, "Download", "دانلود"), "${formatBytes(snapshot.rxBps)}/s", Modifier.weight(1f))
                    MetricBlock(tr(isFa, "Upload", "آپلود"), "${formatBytes(snapshot.txBps)}/s", Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricBlock(tr(isFa, "Duration", "مدت"), formatDuration(snapshot.durationSec), Modifier.weight(1f))
                    MetricBlock(tr(isFa, "Data Used", "حجم"), formatBytes(snapshot.rxBytes + snapshot.txBytes), Modifier.weight(1f))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                Text(
                    text = "${tr(isFa, "Public IP", "آی‌پی عمومی")}: ${proxyIp.ip} · ${proxyIp.country} (${proxyIp.latencyMs} ms)",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Shortcuts Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShortcutCard(tr(isFa, "VPN Import", "افزودن کانفیگ"), Icons.Default.Shield, MuxColors.SignalOrange, Modifier.weight(1f)) { onNavigateTab(1) }
            ShortcutCard(tr(isFa, "CF Scanner", "اسکنر کلودفلر"), Icons.Default.Radar, MuxColors.ElectricBlue, Modifier.weight(1f)) { onNavigateTab(2) }
            ShortcutCard(tr(isFa, "Tor & Tools", "ابزارها و تور"), Icons.Default.Build, MuxColors.TorViolet, Modifier.weight(1f)) { onNavigateTab(3) }
        }
    }
}

@Composable
private fun MetricBlock(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun ShortcutCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(22.dp))
            Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
fun VpnHubScreen(
    isFa: Boolean,
    servers: List<ServerProfile>,
    activeServerId: String?,
    onSelectServer: (ServerProfile) -> Unit,
    onAddServer: (ServerProfile) -> Unit,
    onDeleteServer: (String) -> Unit
) {
    val context = LocalContext.current
    var importText by remember { mutableStateOf("") }
    var importStatus by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Importer Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(isFa, "Import VPN Configuration", "افزودن کانفیگ VPN"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "VLESS (REALITY/TLS) · VMess · Trojan · Shadowsocks · SOCKS5 · WireGuard / WARP",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("Paste vless://, vmess://, trojan://, ss://, or WireGuard INI...", fontSize = 12.sp) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()
                            if (!clip.isNullOrBlank()) importText = clip
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr(isFa, "Paste Clipboard", "چسباندن از کلیپ‌بورد"), fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val res = MuxConfigParser.parse(importText)
                            if (res.valid && res.profile != null) {
                                onAddServer(res.profile)
                                importStatus = "Added: ${res.redactedSummary}"
                                importText = ""
                            } else {
                                importStatus = "Error: ${res.error}"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MuxColors.SignalOrange),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr(isFa, "Validate & Add", "بررسی و افزودن"), color = Color.White, fontSize = 12.sp)
                    }
                }
                importStatus?.let {
                    Text(
                        text = it,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (it.startsWith("Added")) MuxColors.EmeraldOk else MuxColors.CrimsonErr
                    )
                }
            }
        }

        Text(
            text = "${tr(isFa, "Saved Profiles", "پروفایل‌های ذخیره‌شده")} (${servers.size})",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(servers, key = { it.id }) { srv ->
                val isSelected = srv.id == activeServerId
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) MuxColors.SignalOrange else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectServer(srv) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(srv.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                text = "${srv.protocol.displayName} · ${srv.transport} · ${srv.host}:${srv.port}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isSelected) {
                                Text("Active", color = MuxColors.EmeraldOk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { onDeleteServer(srv.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScannerScreen(
    isFa: Boolean,
    onApplyEndpoint: (ScannedEndpointItem) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var profile by remember { mutableStateOf("consumer_warp") }
    var ipFamily by remember { mutableStateOf("ipv4") }
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var results by remember { mutableStateOf<List<ScannedEndpointItem>>(emptyList()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(isFa, "Cloudflare Endpoint Intelligence", "اسکنر هوشمند اندپوینت کلودفلر"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = tr(
                        isFa,
                        "Real TCP/TLS edge probing across Consumer WARP, Zero Trust WireGuard, and MASQUE pools. Ping alone never grants Verified Tunnel.",
                        "تست واقعی اندپوینت‌های کلودفلر (WARP / WireGuard / MASQUE). پینگ به‌تنهایی تایید تونل نیست."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("consumer_warp" to "WARP", "cf_one_wireguard" to "WireGuard", "cf_one_masque" to "MASQUE").forEach { (id, label) ->
                        FilterChip(
                            selected = profile == id,
                            onClick = { profile = id },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                    listOf("ipv4" to "IPv4", "ipv6" to "IPv6", "all" to "All").forEach { (id, label) ->
                        FilterChip(
                            selected = ipFamily == id,
                            onClick = { ipFamily = id },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !scanning,
                        onClick = {
                            scope.launch {
                                scanning = true
                                progress = 0.05f
                                results = emptyList()
                                val pool = NetworkToolsEngine.getDocumentedCloudflareCandidates(profile, ipFamily)
                                val list = mutableListOf<ScannedEndpointItem>()
                                pool.forEachIndexed { idx, cand ->
                                    val item = NetworkToolsEngine.probeEndpoint(cand)
                                    list.add(item)
                                    results = list.sortedByDescending { it.score }
                                    progress = (idx + 1).toFloat() / pool.size.coerceAtLeast(1)
                                }
                                scanning = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MuxColors.SignalOrange),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (scanning) "Scanning..." else tr(isFa, "Start Live Scan", "شروع اسکن واقعی"), color = Color.White)
                    }

                    OutlinedButton(
                        enabled = results.isNotEmpty(),
                        onClick = {
                            val txt = results.joinToString("\n") { "${it.ip}:${it.port} # score=${it.score} ${it.latencyMs}ms ${it.status}" }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("MuxVPN Endpoints", txt))
                        }
                    ) {
                        Text("Copy TXT", fontSize = 12.sp)
                    }
                }

                if (scanning) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results) { ep ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${ep.ip}:${ep.port}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = "${ep.protocol} · ${ep.latencyMs}ms (jitter ${ep.jitterMs}ms) · ${ep.status}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${ep.score}/100", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MuxColors.ElectricBlue)
                            TextButton(onClick = { onApplyEndpoint(ep) }) {
                                Text("Use", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToolsScreen(
    isFa: Boolean,
    proxyIp: ProxyIpReport,
    torMode: TorChainMode,
    staticProxy: StaticProxyItem?,
    onSelectTorMode: (TorChainMode) -> Unit,
    onSaveStaticProxy: (StaticProxyItem) -> Unit,
    onRefreshProxyIp: () -> Unit,
    onEmergencyStop: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableIntStateOf(0) }
    var dnsDomain by remember { mutableStateOf("cloudflare.com") }
    var dnsType by remember { mutableStateOf("A") }
    var dnsOutput by remember { mutableStateOf("") }
    var probeHost by remember { mutableStateOf("cloudflare.com") }
    var probePort by remember { mutableStateOf("443") }
    var probeOutput by remember { mutableStateOf("") }
    var proxyHost by remember { mutableStateOf(staticProxy?.host ?: "") }
    var proxyPort by remember { mutableStateOf((staticProxy?.port ?: 1080).toString()) }
    var proxyUser by remember { mutableStateOf(staticProxy?.username ?: "") }
    var backupPass by remember { mutableStateOf("") }
    var backupOut by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Tor Chain", "ProxyIP", "DNS / DoH", "TCP / TLS", "Backup").forEachIndexed { idx, label ->
                FilterChip(selected = subTab == idx, onClick = { subTab = idx }, label = { Text(label, fontSize = 12.sp) })
            }
        }

        when (subTab) {
            0 -> {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tr(isFa, "Tor Proxy Chain Topology", "زنجیره پروکسی تور"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        TorChainMode.entries.forEach { mode ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (torMode == mode) MuxColors.TorViolet.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (torMode == mode) MuxColors.TorViolet else Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTorMode(mode) }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(mode.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(mode.summary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        HorizontalDivider()
                        Text("Authorized Static Egress Proxy (SOCKS5 / HTTP CONNECT)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        OutlinedTextField(value = proxyHost, onValueChange = { proxyHost = it }, label = { Text("Proxy Host / IP") }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = proxyPort, onValueChange = { proxyPort = it }, label = { Text("Port") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = proxyUser, onValueChange = { proxyUser = it }, label = { Text("Username") }, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (proxyHost.isNotBlank()) {
                                        onSaveStaticProxy(
                                            StaticProxyItem(
                                                id = "static-1",
                                                name = "Authorized Egress",
                                                provider = "User Infrastructure",
                                                type = "SOCKS5",
                                                host = proxyHost.trim(),
                                                port = proxyPort.toIntOrNull() ?: 1080,
                                                username = proxyUser.trim()
                                            )
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MuxColors.TorViolet),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save Static Proxy", color = Color.White)
                            }
                            Button(
                                onClick = onEmergencyStop,
                                colors = ButtonDefaults.buttonColors(containerColor = MuxColors.CrimsonErr),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Emergency Stop", color = Color.White)
                            }
                        }
                        Text(
                            text = "Note: Tor exit IPs rotate and are never static. A static IP requires your authorized upstream proxy. Universal AI service acceptance is never guaranteed.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            1 -> {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("ProxyIP Intelligence", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            TextButton(onClick = onRefreshProxyIp) { Text("Refresh Live") }
                        }
                        Text("Public IP: ${proxyIp.ip}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Text("Country / Edge PoP: ${proxyIp.country} · ${proxyIp.colo}", fontSize = 12.sp)
                        Text("Reverse DNS: ${proxyIp.reverseDns}", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Text("TLS / Latency: ${proxyIp.tlsVersion} · ${proxyIp.latencyMs} ms", fontSize = 12.sp)
                        Text("Classification: ${proxyIp.classification} · Clean IP Score: ${proxyIp.cleanScore}/100", fontWeight = FontWeight.SemiBold, color = MuxColors.ElectricBlue)
                        Text(proxyIp.aiCompatibilityNote, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            2 -> {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Live DNS over HTTPS (1.1.1.1)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        OutlinedTextField(value = dnsDomain, onValueChange = { dnsDomain = it }, label = { Text("Domain") }, modifier = Modifier.fillMaxWidth())
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("A", "AAAA", "CNAME", "MX", "TXT", "NS").forEach { rt ->
                                FilterChip(selected = dnsType == rt, onClick = { dnsType = rt }, label = { Text(rt) })
                            }
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    dnsOutput = "Resolving..."
                                    dnsOutput = try {
                                        val (rtt, recs) = NetworkToolsEngine.queryDoH(dnsDomain, dnsType)
                                        "RTT: ${rtt}ms\n" + if (recs.isEmpty()) "No records found." else recs.joinToString("\n")
                                    } catch (e: Exception) {
                                        "DNS error: ${e.message}"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MuxColors.SignalOrange),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Run DoH Query", color = Color.White)
                        }
                        if (dnsOutput.isNotBlank()) {
                            Text(dnsOutput, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                    }
                }
            }

            3 -> {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Authorized TCP & TLS Diagnostics", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        OutlinedTextField(value = probeHost, onValueChange = { probeHost = it }, label = { Text("Public Host") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = probePort, onValueChange = { probePort = it }, label = { Text("Port") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                scope.launch {
                                    probeOutput = "Probing..."
                                    probeOutput = NetworkToolsEngine.probeTcpAndTls(probeHost.trim(), probePort.toIntOrNull() ?: 443, true)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MuxColors.ElectricBlue),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Test TCP + TLS Handshake", color = Color.White)
                        }
                        if (probeOutput.isNotBlank()) {
                            Text(probeOutput, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                    }
                }
            }

            4 -> {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("AES-256-GCM Encrypted Backup", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        OutlinedTextField(value = backupPass, onValueChange = { backupPass = it }, label = { Text("Passphrase (min 8 chars)") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                backupOut = try {
                                    NetworkToolsEngine.encryptBackupAesGcm(
                                        """{"app":"MuxVPN PROMAX","torMode":"${torMode.name}"}""",
                                        backupPass
                                    )
                                } catch (e: Exception) {
                                    "Error: ${e.message}"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MuxColors.SignalOrange),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Encrypt Local Profile", color = Color.White)
                        }
                        if (backupOut.isNotBlank()) {
                            Text(backupOut, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    isFa: Boolean,
    darkTheme: Boolean,
    killSwitch: Boolean,
    customDns: String,
    mtu: Int,
    onToggleLanguage: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleKillSwitch: (Boolean) -> Unit,
    onUpdateDns: (String) -> Unit,
    onUpdateMtu: (Int) -> Unit,
    onRevisitWelcome: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr(isFa, "Appearance & Language", "ظاهر و زبان برنامه"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(isFa, "Language (EN / فارسی RTL)", "زبان (انگلیسی / فارسی)"))
                    OutlinedButton(onClick = onToggleLanguage) { Text(if (isFa) "English" else "فارسی (RTL)") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(isFa, "Dark Graphite Theme", "تم تاریک"))
                    Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(isFa, "Kill Switch (Fail-Closed)", "کیل سوئیچ (قطع ترافیک نشتی)"))
                    Switch(checked = killSwitch, onCheckedChange = onToggleKillSwitch)
                }
                OutlinedTextField(value = customDns, onValueChange = onUpdateDns, label = { Text("DNS Server") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = mtu.toString(),
                    onValueChange = { v -> v.toIntOrNull()?.let { onUpdateMtu(it.coerceIn(1280, 1500)) } },
                    label = { Text("Tunnel MTU (1280–1500)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = onRevisitWelcome, modifier = Modifier.fillMaxWidth()) {
                    Text(tr(isFa, "Revisit CyberMux Welcome Screen", "مشاهده مجدد صفحه خوش‌آمدگویی CyberMux"))
                }
            }
        }

        // About CyberMux & AGPL-3.0 Attribution
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("About MuxVPN PROMAX · v2.1.0", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Brand: CyberMux · License: GNU AGPL-3.0-or-later", fontSize = 12.sp, color = MuxColors.SignalOrange)
                Text(
                    "Derived from QW-AI-Code/Aether (Copyright © 2026 Aether Mobile contributors). Includes Xray-core (MPL-2.0) and hev-socks5-tunnel (Apache-2.0/MIT).",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/@CyberMux"))) },
                        modifier = Modifier.weight(1f)
                    ) { Text("YouTube", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Cyber_Mux"))) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Telegram", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/ArJeyDev"))) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Support", fontSize = 12.sp) }
                }
            }
        }
    }
}
