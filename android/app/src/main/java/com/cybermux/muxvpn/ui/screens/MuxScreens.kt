package com.cybermux.muxvpn.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.ui.text.style.TextAlign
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
    tunnelIp: ProxyIpReport?,
    warpCreating: Boolean,
    warpStatus: String?,
    torMode: TorChainMode,
    staticProxySet: Boolean,
    onToggleConnect: () -> Unit,
    onSmartConnect: () -> Unit,
    onConnectWarp: () -> Unit,
    onConnectTor: () -> Unit,
    onConnectPsiphon: () -> Unit,
    onSelectTorMode: (TorChainMode) -> Unit,
    onNavigateTab: (Int) -> Unit
) {
    val isConnected = snapshot.state == MuxConnectionState.CONNECTED
    val isBusy = snapshot.state == MuxConnectionState.CONNECTING ||
        snapshot.state == MuxConnectionState.RECONNECTING ||
        snapshot.state == MuxConnectionState.DISCONNECTING
    val hasProfiles = activeServer != null
    val context = LocalContext.current
    var showTorGuide by remember { mutableStateOf(false) }
    var showPsiphonGuide by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---- Primary Connect Card ----
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = tr(isFa, "One tap · Safe connection", "یک لمس · اتصال امن"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )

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
                    modifier = Modifier.size(156.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (isConnected) Icons.Default.Block else Icons.Default.PowerSettingsNew,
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
                    text = when (snapshot.state) {
                        MuxConnectionState.CONNECTED -> tr(
                            isFa,
                            "Connected to ${snapshot.serverName}",
                            "متصل به ${snapshot.serverName}"
                        )
                        MuxConnectionState.ERROR -> snapshot.error ?: tr(isFa, "Connection failed", "اتصال ناموفق")
                        else -> tr(isFa, "Not connected — your traffic is exposed", "متصل نیستید — ترافیک شما بدون محافظت است")
                    },
                    color = when (snapshot.state) {
                        MuxConnectionState.CONNECTED -> MuxColors.EmeraldOk
                        MuxConnectionState.ERROR -> MuxColors.CrimsonErr
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )

                if (hasProfiles) {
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
                            text = tr(isFa, "Smart Connect (best available profile)", "اتصال هوشمند (بهترین پروفایل)"),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // ---- Aether Core: every free route directly on the first screen ----
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MuxColors.ElectricBlue.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Aether Core", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            tr(
                                isFa,
                                "All free routes: WARP · WireGuard · Tor chain · Psiphon",
                                "همه‌ی مسیرهای رایگان: WARP · وایرگارد · زنجیره تور · سایفون"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = MuxColors.EmeraldOk.copy(alpha = 0.16f)) {
                        Text(
                            tr(isFa, "100% FREE", "کاملاً رایگان"),
                            color = MuxColors.EmeraldOk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AetherRouteCard(
                        title = "WARP",
                        subtitle = tr(isFa, "One tap · account made for you", "یک لمس · ساخت خودکار حساب"),
                        icon = Icons.Default.Cloud,
                        tint = MuxColors.ElectricBlue,
                        busy = warpCreating,
                        modifier = Modifier.weight(1f),
                        onClick = onConnectWarp
                    )
                    AetherRouteCard(
                        title = "WireGuard",
                        subtitle = tr(isFa, "My config / subscription", "کانفیگ خودم / اشتراک"),
                        icon = Icons.Default.VpnKey,
                        tint = MuxColors.SignalOrange,
                        busy = false,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(1) }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AetherRouteCard(
                        title = "Tor Chain",
                        subtitle = tr(isFa, "Onion proxy chain (Orbot)", "زنجیره پروکسی پیازی (Orbot)"),
                        icon = Icons.Default.Public,
                        tint = MuxColors.TorViolet,
                        busy = false,
                        modifier = Modifier.weight(1f),
                        onClick = { showTorGuide = true }
                    )
                    AetherRouteCard(
                        title = "Psiphon",
                        subtitle = tr(isFa, "Free Psiphon app chain", "زنجیره اپ رایگان سایفون"),
                        icon = Icons.Default.Security,
                        tint = MuxColors.EmeraldOk,
                        busy = false,
                        modifier = Modifier.weight(1f),
                        onClick = { showPsiphonGuide = true }
                    )
                }

                // Tor proxy chain topology — applied when connecting with Tor
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    Text(
                        tr(isFa, "Tor chain mode:", "حالت زنجیره تور:"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TorChainMode.entries.forEach { mode ->
                        FilterChip(
                            selected = torMode == mode,
                            onClick = { onSelectTorMode(mode) },
                            label = { Text(mode.title.substringBefore(" ·"), fontSize = 11.sp) }
                        )
                    }
                }
                if (torMode == TorChainMode.MODE_B_TOR_STATIC_EGRESS && !staticProxySet) {
                    Text(
                        text = tr(
                            isFa,
                            "Mode B needs an egress proxy — save one in Tools → Tor chain.",
                            "حالت B به پروکسی خروجی نیاز دارد — آن را در ابزارها ← زنجیره تور ذخیره کنید."
                        ),
                        fontSize = 11.sp,
                        color = MuxColors.AmberWarn
                    )
                }

                warpStatus?.let {
                    Text(
                        text = it,
                        fontSize = 11.sp,
                        color = if (it.startsWith("حساب") || it.startsWith("Free")) MuxColors.EmeraldOk else MuxColors.CrimsonErr
                    )
                }
            }
        }

        // ---- Tor guide dialog ----
        if (showTorGuide) {
            AlertDialog(
                onDismissRequest = { showTorGuide = false },
                title = { Text(tr(isFa, "Free Tor connection", "اتصال رایگان تور"), fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr(isFa, "1. Install and open the free Orbot app.", "۱. اپ رایگان Orbot را نصب و اجرا کنید."), fontSize = 12.sp)
                        Text(tr(isFa, "2. Tap Start inside Orbot until it connects.", "۲. داخل Orbot دکمه‌ی شروع را بزنید تا وصل شود."), fontSize = 12.sp)
                        Text(tr(isFa, "3. Return here and tap Connect — traffic chains App → Orbot → Tor exit.", "۳. برگردید و اتصال را بزنید — ترافیک زنجیره‌ای از اپ ← Orbot ← خروجی تور می‌رود."), fontSize = 12.sp)
                        Text(
                            tr(isFa, "Tor exit IP rotates automatically — different exit country on each reconnect.", "آی‌پی خروجی تور خودکار عوض می‌شود — با هر اتصال مجدد، کشور خروجی متفاوت است."),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showTorGuide = false; onConnectTor() },
                        colors = ButtonDefaults.buttonColors(containerColor = MuxColors.TorViolet)
                    ) {
                        Text(tr(isFa, "Connect with Tor", "اتصال با تور"), color = Color.White)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=org.torproject.android")))
                            }
                        }) { Text(tr(isFa, "Install Orbot", "نصب Orbot"), fontSize = 12.sp) }
                        TextButton(onClick = { showTorGuide = false }) { Text(tr(isFa, "Later", "بعداً")) }
                    }
                }
            )
        }

        // ---- Psiphon guide dialog ----
        if (showPsiphonGuide) {
            AlertDialog(
                onDismissRequest = { showPsiphonGuide = false },
                title = { Text(tr(isFa, "Free Psiphon connection", "اتصال رایگان سایفون"), fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr(isFa, "1. Install and open the free Psiphon app.", "۱. اپ رایگان سایفون را نصب و اجرا کنید."), fontSize = 12.sp)
                        Text(tr(isFa, "2. In Psiphon settings, turn OFF whole-device (VPN) mode so its local SOCKS proxy on port 1080 becomes active.", "۲. در تنظیمات سایفون، حالت VPN کل دستگاه را خاموش کنید تا پروکسی محلی SOCKS روی پورت ۱۰۸۰ فعال شود."), fontSize = 12.sp)
                        Text(tr(isFa, "3. Connect Psiphon, return here and tap Connect — traffic chains App → Psiphon → destination.", "۳. سایفون را وصل کنید، برگردید و اتصال را بزنید — ترافیک زنجیره‌ای از اپ ← سایفون ← مقصد می‌رود."), fontSize = 12.sp)
                        Text(
                            tr(isFa, "Psiphon picks its egress automatically; Android allows only one VPN at a time, so Psiphon must run in proxy mode for chaining.", "سایفون کشور خروجی را خودکار انتخاب می‌کند؛ اندروید فقط یک VPN فعال را می‌پذیرد، پس سایفون باید در حالت پروکسی اجرا شود تا زنجیره کار کند."),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showPsiphonGuide = false; onConnectPsiphon() },
                        colors = ButtonDefaults.buttonColors(containerColor = MuxColors.EmeraldOk)
                    ) {
                        Text(tr(isFa, "Connect with Psiphon", "اتصال با سایفون"), color = Color.White)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.psiphon3")))
                            }
                        }) { Text(tr(isFa, "Install Psiphon", "نصب سایفون"), fontSize = 12.sp) }
                        TextButton(onClick = { showPsiphonGuide = false }) { Text(tr(isFa, "Later", "بعداً")) }
                    }
                }
            )
        }

        // ---- IP / leak status card ----
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = tr(isFa, "IP & Leak Status", "وضعیت آی‌پی و نشتی"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${tr(isFa, "Without VPN", "بدون فیلترشکن")}: ${proxyIp.ip} · ${proxyIp.country}",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = null,
                        tint = if (isConnected) MuxColors.EmeraldOk else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isConnected && tunnelIp != null) {
                            "${tr(isFa, "Tunnel IP", "آی‌پی تونل")}: ${tunnelIp.ip} · ${tunnelIp.country} · ${tunnelIp.latencyMs} ms"
                        } else if (isConnected) {
                            tr(isFa, "Tunnel IP: checking…", "آی‌پی تونل: در حال بررسی…")
                        } else {
                            tr(isFa, "Tunnel IP: connect to see your exit country", "آی‌پی تونل: برای دیدن کشور خروجی وصل شوید")
                        },
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (isConnected) MuxColors.EmeraldOk else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = tr(
                        isFa,
                        "IPv6 is routed through the tunnel and DNS is resolved remotely — both leak vectors are covered.",
                        "ترافیک IPv6 هم از داخل تونل می‌رود و DNS هم به‌صورت ریموت حل می‌شود — هر دو مسیر نشتی مسدود هستند."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- Live telemetry ----
        if (isConnected) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = tr(isFa, "Live tunnel telemetry", "آمار زنده تونل"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricBlock(tr(isFa, "Download", "دانلود"), "${formatBytes(snapshot.rxBps)}/s", Modifier.weight(1f))
                        MetricBlock(tr(isFa, "Upload", "آپلود"), "${formatBytes(snapshot.txBps)}/s", Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricBlock(tr(isFa, "Duration", "مدت"), formatDuration(snapshot.durationSec), Modifier.weight(1f))
                        MetricBlock(tr(isFa, "Data used", "حجم"), formatBytes(snapshot.rxBytes + snapshot.txBytes), Modifier.weight(1f))
                    }
                }
            }
        }

        // ---- Shortcuts ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShortcutCard(tr(isFa, "My configs", "کانفیگ‌های من"), Icons.Default.Shield, MuxColors.SignalOrange, Modifier.weight(1f)) { onNavigateTab(1) }
            ShortcutCard(tr(isFa, "Free WARP scan", "اسکن WARP"), Icons.Default.Radar, MuxColors.ElectricBlue, Modifier.weight(1f)) { onNavigateTab(2) }
            ShortcutCard(tr(isFa, "Tor & tools", "تور و ابزارها"), Icons.Default.Build, MuxColors.TorViolet, Modifier.weight(1f)) { onNavigateTab(3) }
        }
    }
}

@Composable
private fun AetherRouteCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    busy: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tint.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.40f)),
        modifier = modifier.clickable(enabled = !busy, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = tint)
            } else {
                Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(24.dp))
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            Text(
                subtitle,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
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
    onAddServers: (List<ServerProfile>) -> Unit,
    onDeleteServer: (String) -> Unit,
    warpCreating: Boolean,
    warpStatus: String?,
    onCreateFreeWarp: () -> Unit
) {
    val context = LocalContext.current
    var importText by remember { mutableStateOf("") }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var importOk by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Free WARP quick-create
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MuxColors.ElectricBlue.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, MuxColors.ElectricBlue.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = tr(isFa, "Free config — Cloudflare WARP", "کانفیگ رایگان — Cloudflare WARP"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = tr(
                        isFa,
                        "Creates a real free WARP account on your device (WireGuard). Works without any server.",
                        "یک حساب واقعی و رایگان WARP روی دستگاه شما ساخته می‌شود (وایرگارد). بدون نیاز به هیچ سروری کار می‌کند."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    enabled = !warpCreating,
                    onClick = onCreateFreeWarp,
                    colors = ButtonDefaults.buttonColors(containerColor = MuxColors.ElectricBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (warpCreating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr(isFa, "Creating…", "در حال ساخت…"), color = Color.White, fontSize = 12.sp)
                    } else {
                        Text(tr(isFa, "Create free WARP config", "ساخت کانفیگ رایگان WARP"), color = Color.White, fontSize = 12.sp)
                    }
                }
                warpStatus?.let {
                    Text(it, fontSize = 11.sp, color = if (it.startsWith("حساب") || it.startsWith("Free")) MuxColors.EmeraldOk else MuxColors.CrimsonErr)
                }
            }
        }

        // Importer card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(isFa, "Import VPN configuration", "افزودن کانفیگ VPN"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "VLESS (REALITY/TLS) · VMess · Trojan · Shadowsocks · SOCKS5 · WireGuard / WARP · subscription",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = {
                        Text(
                            tr(
                                isFa,
                                "Paste one or many configs, or a subscription text…",
                                "یک یا چند کانفیگ، یا متن اشتراک را اینجا بچسبانید…"
                            ),
                            fontSize = 12.sp
                        )
                    },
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
                        Text(tr(isFa, "Paste", "چسباندن"), fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val res = MuxConfigParser.parse(importText)
                            if (res.valid && res.profile != null) {
                                onAddServer(res.profile)
                                importOk = true
                                importStatus = "${tr(isFa, "Added", "افزوده شد")}: ${res.redactedSummary}"
                                importText = ""
                            } else {
                                importOk = false
                                importStatus = "Error: ${res.error}"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MuxColors.SignalOrange),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr(isFa, "Add config", "افزودن"), color = Color.White, fontSize = 12.sp)
                    }
                }
                Button(
                    onClick = {
                        val (list, skipped) = MuxConfigParser.parseMany(importText)
                        if (list.isNotEmpty()) {
                            onAddServers(list)
                            importOk = true
                            importStatus = tr(
                                isFa,
                                "Added ${list.size} configs." + if (skipped.isNotBlank()) " ($skipped)" else "",
                                "${list.size} کانفیگ اضافه شد." + if (skipped.isNotBlank()) " ($skipped)" else ""
                            )
                            importText = ""
                        } else {
                            importOk = false
                            importStatus = tr(isFa, "No valid config found in the text.", "هیچ کانفیگ معتبری در متن پیدا نشد.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MuxColors.ElectricBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(tr(isFa, "Import all (subscription / multi-line)", "افزودن همه (اشتراک / چند خطی)"), color = Color.White, fontSize = 12.sp)
                }
                importStatus?.let {
                    Text(
                        text = it,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (importOk) MuxColors.EmeraldOk else MuxColors.CrimsonErr
                    )
                }
            }
        }

        Text(
            text = "${tr(isFa, "Saved profiles", "پروفایل‌های ذخیره‌شده")} (${servers.size})",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )

        if (servers.isEmpty()) {
            Text(
                text = tr(
                    isFa,
                    "No profiles yet — create a free WARP config above, or paste your own.",
                    "هنوز پروفایلی ندارید — از بالای صفحه کانفیگ رایگان WARP بسازید یا کانفیگ خودتان را وارد کنید."
                ),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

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
                            Text(srv.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${srv.protocol.displayName} · ${srv.transport} · ${srv.host}:${srv.port}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isSelected) {
                                Text(tr(isFa, "Active", "فعال"), color = MuxColors.EmeraldOk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                    text = tr(isFa, "Cloudflare endpoint intelligence", "اسکنر هوشمند اندپوینت کلودفلر"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = tr(
                        isFa,
                        "Finds the fastest reachable Cloudflare edge for your WARP/WireGuard connection. TCP reachability is honestly labeled — it is not a verified handshake.",
                        "سریع‌ترین لبه‌ی قابل دسترس کلودفلر برای اتصال WARP/وایرگارد شما را پیدا می‌کند. دسترسی TCP صادقانه لیبل‌گذاری می‌شود — هندشیک تأییدشده نیست."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("consumer_warp" to "WARP", "cf_one_wireguard" to "WireGuard").forEach { (id, label) ->
                        FilterChip(
                            selected = profile == id,
                            onClick = { profile = id },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                    listOf("ipv4" to "IPv4", "ipv6" to "IPv6", "all" to tr(isFa, "All", "همه")).forEach { (id, label) ->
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
                        Text(if (scanning) tr(isFa, "Scanning…", "در حال اسکن…") else tr(isFa, "Start scan", "شروع اسکن"), color = Color.White)
                    }

                    OutlinedButton(
                        enabled = results.isNotEmpty(),
                        onClick = {
                            val txt = results.joinToString("\n") { "${it.ip}:${it.port} # score=${it.score} ${it.latencyMs}ms ${it.status}" }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("MuxVPN Endpoints", txt))
                        }
                    ) {
                        Text(tr(isFa, "Copy", "کپی"), fontSize = 12.sp)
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
                                Text(tr(isFa, "Use", "استفاده"), fontSize = 12.sp)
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
            listOf(
                tr(isFa, "Tor chain", "زنجیره تور"),
                "ProxyIP",
                "DNS / DoH",
                "TCP / TLS",
                tr(isFa, "Backup", "پشتیبان")
            ).forEachIndexed { idx, label ->
                FilterChip(selected = subTab == idx, onClick = { subTab = idx }, label = { Text(label, fontSize = 12.sp) })
            }
        }

        when (subTab) {
            0 -> {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tr(isFa, "Tor proxy chain", "زنجیره پروکسی تور"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            text = tr(
                                isFa,
                                "Tor runs through the free Orbot app (127.0.0.1:9050). Install Orbot, start it, then pick a mode below and connect with the Tor profile.",
                                "تور از طریق اپ رایگان Orbot اجرا می‌شود (127.0.0.1:9050). Orbot را نصب و اجرا کنید، سپس یکی از حالت‌های زیر را انتخاب و با پروفایل تور وصل شوید."
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                        Text(tr(isFa, "Authorized static egress proxy (SOCKS5)", "پروکسی خروجی ثابت مجاز (SOCKS5)"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        OutlinedTextField(value = proxyHost, onValueChange = { proxyHost = it }, label = { Text(tr(isFa, "Proxy host / IP", "هاست یا آی‌پی پروکسی")) }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = proxyPort, onValueChange = { proxyPort = it }, label = { Text(tr(isFa, "Port", "پورت")) }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = proxyUser, onValueChange = { proxyUser = it }, label = { Text(tr(isFa, "Username", "نام کاربری")) }, modifier = Modifier.weight(1f))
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
                                Text(tr(isFa, "Save static proxy", "ذخیره پروکسی"), color = Color.White)
                            }
                            Button(
                                onClick = onEmergencyStop,
                                colors = ButtonDefaults.buttonColors(containerColor = MuxColors.CrimsonErr),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr(isFa, "Emergency stop", "توقف اضطراری"), color = Color.White)
                            }
                        }
                        Text(
                            text = tr(
                                isFa,
                                "Note: Tor exit IPs rotate and are never static. A static IP requires your own authorized upstream proxy.",
                                "توجه: آی‌پی خروجی تور مدام عوض می‌شود و هرگز ثابت نیست. آی‌پی ثابت نیازمند پروکسی بالادستی مجاز خودتان است."
                            ),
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
                            TextButton(onClick = onRefreshProxyIp) { Text(tr(isFa, "Refresh", "بروزرسانی")) }
                        }
                        Text("${tr(isFa, "Public IP", "آی‌پی عمومی")}: ${proxyIp.ip}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Text("${tr(isFa, "Country / edge PoP", "کشور / لبه")}: ${proxyIp.country} · ${proxyIp.colo}", fontSize = 12.sp)
                        Text("${tr(isFa, "Reverse DNS", "رکورد معکوس")}: ${proxyIp.reverseDns}", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Text("${tr(isFa, "TLS / latency", "TLS / تأخیر")}: ${proxyIp.tlsVersion} · ${proxyIp.latencyMs} ms", fontSize = 12.sp)
                        Text("${tr(isFa, "Classification", "طبقه‌بندی")}: ${proxyIp.classification} · ${proxyIp.cleanScore}/100", fontWeight = FontWeight.SemiBold, color = MuxColors.ElectricBlue)
                        Text(
                            text = tr(
                                isFa,
                                "This shows the direct (unfiltered) connection. Your true tunnel IP appears on the Home screen while connected.",
                                "این مقدار اتصال مستقیم (بدون فیلترشکن) را نشان می‌دهد. آی‌پی واقعی تونل هنگام اتصال در صفحه‌ی خانه نمایش داده می‌شود."
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            2 -> {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tr(isFa, "Live DNS over HTTPS (1.1.1.1)", "DNS زنده روی HTTPS (1.1.1.1)"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        OutlinedTextField(value = dnsDomain, onValueChange = { dnsDomain = it }, label = { Text(tr(isFa, "Domain", "دامنه")) }, modifier = Modifier.fillMaxWidth())
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("A", "AAAA", "CNAME", "MX", "TXT", "NS").forEach { rt ->
                                FilterChip(selected = dnsType == rt, onClick = { dnsType = rt }, label = { Text(rt) })
                            }
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    dnsOutput = tr(isFa, "Resolving…", "در حال استعلام…")
                                    dnsOutput = try {
                                        val (rtt, recs) = NetworkToolsEngine.queryDoH(dnsDomain, dnsType)
                                        "RTT: ${rtt}ms\n" + if (recs.isEmpty()) tr(isFa, "No records found.", "رکوردی پیدا نشد.") else recs.joinToString("\n")
                                    } catch (e: Exception) {
                                        "DNS error: ${e.message}"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MuxColors.SignalOrange),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tr(isFa, "Run DoH query", "اجرای استعلام DoH"), color = Color.White)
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
                        Text(tr(isFa, "TCP & TLS diagnostics", "تشخیص TCP و TLS"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        OutlinedTextField(value = probeHost, onValueChange = { probeHost = it }, label = { Text(tr(isFa, "Public host", "هاست عمومی")) }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = probePort, onValueChange = { probePort = it }, label = { Text(tr(isFa, "Port", "پورت")) }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                scope.launch {
                                    probeOutput = tr(isFa, "Probing…", "در حال تست…")
                                    probeOutput = NetworkToolsEngine.probeTcpAndTls(probeHost.trim(), probePort.toIntOrNull() ?: 443, true)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MuxColors.ElectricBlue),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tr(isFa, "Test TCP + TLS handshake", "تست TCP + هندشیک TLS"), color = Color.White)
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
                        Text(tr(isFa, "AES-256-GCM encrypted backup", "پشتیبان رمزنگاری‌شده AES-256-GCM"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        OutlinedTextField(value = backupPass, onValueChange = { backupPass = it }, label = { Text(tr(isFa, "Passphrase (min 8 chars)", "عبارت عبور (حداقل ۸ کاراکتر)")) }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                backupOut = try {
                                    NetworkToolsEngine.encryptBackupAesGcm(
                                        """{"app":"MuxVPN","torMode":"${torMode.name}"}""",
                                        backupPass
                                    )
                                } catch (e: Exception) {
                                    "Error: ${e.message}"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MuxColors.SignalOrange),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tr(isFa, "Encrypt local profile", "رمزنگاری پروفایل محلی"), color = Color.White)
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
    routeIpv6: Boolean,
    onToggleLanguage: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleKillSwitch: (Boolean) -> Unit,
    onToggleIpv6: (Boolean) -> Unit,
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
                Text(tr(isFa, "Appearance & language", "ظاهر و زبان برنامه"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(isFa, "Language (EN / فارسی RTL)", "زبان (انگلیسی / فارسی)"))
                    OutlinedButton(onClick = onToggleLanguage) { Text(if (isFa) "English" else "فارسی (RTL)") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(isFa, "Dark graphite theme", "تم تاریک"))
                    Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                }
            }
        }

        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr(isFa, "Leak protection", "محافظت در برابر نشتی"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr(isFa, "Route IPv6 through tunnel", "مسیریابی IPv6 از داخل تونل"))
                        Text(
                            tr(
                                isFa,
                                "Recommended ON — prevents IPv6 leaks on dual-stack networks.",
                                "روشن بماند — جلوی نشتی IPv6 در شبکه‌های دواستک را می‌گیرد."
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = routeIpv6, onCheckedChange = onToggleIpv6)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr(isFa, "Kill switch (fail-closed)", "کیل سوئیچ (قطع در خرابی)"))
                        Text(
                            tr(
                                isFa,
                                "For guaranteed blocking, also enable Always-on VPN in Android settings.",
                                "برای قطع قطعی، گزینه‌ی Always-on VPN را هم در تنظیمات اندروید فعال کنید."
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = killSwitch, onCheckedChange = onToggleKillSwitch)
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(tr(isFa, "Open Android VPN settings (Always-on + Block without VPN)", "باز کردن تنظیمات VPN اندروید (Always-on + قطع بدون VPN)"), fontSize = 12.sp)
                }
            }
        }

        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr(isFa, "Tunnel settings", "تنظیمات تونل"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                OutlinedTextField(
                    value = customDns,
                    onValueChange = onUpdateDns,
                    label = { Text(tr(isFa, "DNS server (IPv4/IPv6)", "سرور DNS (IPv4/IPv6)")) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mtu.toString(),
                    onValueChange = { v -> v.toIntOrNull()?.let { onUpdateMtu(it.coerceIn(1280, 1500)) } },
                    label = { Text(tr(isFa, "Tunnel MTU (1280–1500)", "MTU تونل (۱۲۸۰–۱۵۰۰)")) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = onRevisitWelcome, modifier = Modifier.fillMaxWidth()) {
                    Text(tr(isFa, "Revisit welcome screen", "مشاهده مجدد صفحه خوش‌آمدگویی"))
                }
            }
        }

        // About CyberMux & AGPL-3.0 Attribution
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("About MuxVPN · v3.0.1", fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                    ) { Text(tr(isFa, "Support", "پشتیبانی"), fontSize = 12.sp) }
                }
            }
        }
    }
}
