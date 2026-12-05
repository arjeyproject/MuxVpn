package com.cybermux.muxvpn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

object MuxColors {
    val Obsidian = Color(0xFF090B10)
    val GraphiteCard = Color(0xFF11141C)
    val GraphiteElevated = Color(0xFF171B26)
    val SignalOrange = Color(0xFFFF6A1A)
    val ElectricBlue = Color(0xFF2D8CFF)
    val TorViolet = Color(0xFF8B5CF6)
    val EmeraldOk = Color(0xFF16A34A)
    val AmberWarn = Color(0xFFD97706)
    val CrimsonErr = Color(0xFFDC2626)
    val MutedDark = Color(0xFF94A3B8)
    val LightCanvas = Color(0xFFF6F7F9)
    val LightCard = Color(0xFFFFFFFF)
}

private val DarkColors = darkColorScheme(
    primary = MuxColors.SignalOrange,
    secondary = MuxColors.ElectricBlue,
    tertiary = MuxColors.TorViolet,
    background = MuxColors.Obsidian,
    surface = MuxColors.GraphiteCard,
    surfaceVariant = MuxColors.GraphiteElevated,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFFF2F5FA),
    onSurface = Color(0xFFF2F5FA),
    onSurfaceVariant = MuxColors.MutedDark
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFEA580C),
    secondary = Color(0xFF1D6FE2),
    tertiary = Color(0xFF7C3AED),
    background = MuxColors.LightCanvas,
    surface = MuxColors.LightCard,
    surfaceVariant = Color(0xFFEDF0F5),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFF0D1117),
    onSurface = Color(0xFF0D1117),
    onSurfaceVariant = Color(0xFF475467)
)

@Composable
fun MuxVpnTheme(
    darkTheme: Boolean = true,
    isPersianRtl: Boolean = false,
    content: @Composable () -> Unit
) {
    val layoutDir = if (isPersianRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content
        )
    }
}

fun tr(isFa: Boolean, en: String, fa: String): String = if (isFa) fa else en
