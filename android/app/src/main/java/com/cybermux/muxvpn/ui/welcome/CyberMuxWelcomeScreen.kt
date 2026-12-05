package com.cybermux.muxvpn.ui.welcome

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermux.muxvpn.ui.theme.MuxColors
import com.cybermux.muxvpn.ui.theme.tr

/**
 * CyberMux Cinematic Welcome Screen.
 * The animated shield and lock are purely decorative and NEVER restrict access,
 * block VPN functionality, or demand YouTube sign-in/verification.
 */
@Composable
fun CyberMuxWelcomeScreen(
    isPersian: Boolean,
    onToggleLanguage: () -> Unit,
    onEnterMuxVpn: () -> Unit
) {
    val context = LocalContext.current
    val infinite = rememberInfiniteTransition(label = "welcome_motion")
    val pulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shield_pulse"
    )

    val bgBrush = Brush.verticalGradient(
        colors = listOf(MuxColors.Obsidian, Color(0xFF121724), MuxColors.Obsidian)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar with language toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MuxVPN PROMAX",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                OutlinedButton(
                    onClick = onToggleLanguage,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isPersian) "English" else "فارسی",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 3D-Inspired Metallic Shield + Large Animated Decorative Lock
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(196.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(180.dp)
                        .scale(pulse)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    MuxColors.SignalOrange.copy(alpha = 0.30f),
                                    MuxColors.ElectricBlue.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            ),
                            shape = CircleShape
                        )
                )
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MuxColors.GraphiteCard,
                    border = BorderStroke(1.5.dp, MuxColors.SignalOrange.copy(alpha = 0.45f)),
                    modifier = Modifier.size(136.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "MuxVPN Shield",
                            tint = MuxColors.ElectricBlue,
                            modifier = Modifier.size(72.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MuxColors.GraphiteElevated,
                    border = BorderStroke(1.dp, MuxColors.SignalOrange.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MuxColors.SignalOrange,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "CyberMux · AGPL-3.0 Open Source",
                color = MuxColors.SignalOrange,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = tr(isPersian, "Welcome to MuxVPN", "به MuxVPN خوش آمدید"),
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = tr(
                    isPersian,
                    "Your Privacy. Your Connection. Your Freedom.",
                    "حریم خصوصی شما. اتصال شما. آزادی شما."
                ),
                color = Color(0xFFCBD5E1),
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = tr(
                    isPersian,
                    "Decorative emblem — full access is open immediately with no login required.",
                    "قفل تزئینی است — دسترسی کامل به تمام امکانات برنامه بدون ورود باز است."
                ),
                color = MuxColors.MutedDark,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Support CyberMux Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MuxColors.GraphiteCard,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr(isPersian, "Support CyberMux", "حمایت از CyberMux"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = tr(
                            isPersian,
                            "Subscribe to our YouTube channel to support future development.",
                            "برای حمایت از توسعه آینده، کانال یوتیوب ما را سابسکرایب کنید."
                        ),
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )

                    Button(
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://www.youtube.com/@CyberMux")
                            )
                            context.startActivity(intent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MuxColors.SignalOrange),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr(isPersian, "Subscribe on YouTube", "سابسکرایب در یوتیوب"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onEnterMuxVpn,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = tr(isPersian, "Enter MuxVPN", "ورود به MuxVPN"),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White)
                    }
                }
            }
        }
    }
}
