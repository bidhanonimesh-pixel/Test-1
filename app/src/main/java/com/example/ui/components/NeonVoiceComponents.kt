package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppTab
import com.example.service.LiveVoiceState
import com.example.ui.theme.LocalOmniTokens
import com.example.ui.theme.NeonEmerald
import kotlin.math.sin

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val tokens = LocalOmniTokens.current
    val shape = RoundedCornerShape(tokens.cornerRadiusDp.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .border(1.dp, tokens.cardBorder, shape)
            .let { if (onClick != null) it.clickable { onClick() } else it },
        color = tokens.cardSurface,
        shape = shape,
        tonalElevation = 2.dp
    ) {
        content()
    }
}

@Composable
fun LiveMicStatusPill(
    isLive: Boolean,
    voiceState: LiveVoiceState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    val pulse by rememberInfiniteTransition(label = "liveDot").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )
    val dotColor = if (isLive) NeonEmerald else Color(0xFF6B7280)
    val label = when {
        !isLive -> "অফ আছে"
        voiceState == LiveVoiceState.SPEAKING -> "বলছি • শুনছি"
        voiceState == LiveVoiceState.THINKING -> "ভাবছি • শুনছি"
        else -> "শুনছি (LIVE)"
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .border(
                1.dp,
                if (isLive) NeonEmerald.copy(alpha = 0.55f) else tokens.cardBorder,
                RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .testTag("master_voice_pill"),
        color = if (isLive) Color(0x3310B981) else tokens.cardSurface,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = if (isLive) pulse else 0.7f))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isLive) Color(0xFFA7F3D0) else tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun NeonGradientMicRing(
    voiceState: LiveVoiceState,
    isMasterOn: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    val transition = rememberInfiniteTransition(label = "micRing")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (voiceState) {
                    LiveVoiceState.SPEAKING -> 2200
                    LiveVoiceState.THINKING -> 1600
                    LiveVoiceState.LISTENING -> 3800
                    else -> 11000
                },
                easing = LinearEasing
            )
        ),
        label = "ringRot"
    )
    val glowScale by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = if (isMasterOn) 1.07f else 0.98f,
        animationSpec = infiniteRepeatable(tween(1150, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glowScale"
    )

    Box(
        modifier = modifier
            .size(164.dp)
            .clickable { onTap() }
            .testTag("main_mic_ring_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(164.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.41f
            // Outer radial ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tokens.accentPrimary.copy(alpha = if (isMasterOn) 0.42f else 0.16f),
                        tokens.accentTertiary.copy(alpha = if (isMasterOn) 0.22f else 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.56f * glowScale
                ),
                center = center,
                radius = size.minDimension * 0.56f * glowScale
            )
            // Rotating conic neon gradient ring
            rotate(degrees = rotation, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            tokens.accentPrimary,
                            tokens.accentSecondary,
                            tokens.accentTertiary,
                            tokens.accentPrimary
                        ),
                        center = center
                    ),
                    radius = baseRadius,
                    center = center,
                    style = Stroke(width = if (isMasterOn) 13.dp.toPx() else 9.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            // Inner obsidian circle
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A1034),
                        Color(0xFF0A0518)
                    )
                ),
                radius = baseRadius - 10.dp.toPx(),
                center = center
            )
        }
        Icon(
            imageVector = when (voiceState) {
                LiveVoiceState.SPEAKING -> Icons.Filled.GraphicEq
                LiveVoiceState.OFF -> Icons.Filled.MicOff
                else -> Icons.Filled.Mic
            },
            contentDescription = if (isMasterOn) "Stop or interrupt voice" else "Start hands-free live voice",
            tint = if (isMasterOn) Color.White else tokens.textSecondary,
            modifier = Modifier.size(44.dp)
        )
    }
}

@Composable
fun EqualizerBars(
    isActive: Boolean,
    amplitude: Float,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    val transition = rememberInfiniteTransition(label = "eq")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "eqPhase"
    )
    Row(
        modifier = modifier.height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val barCount = 15
        for (i in 0 until barCount) {
            val wave = if (isActive) {
                val base = (sin(phase + i * 0.7f) + 1f) / 2f
                (0.22f + base * (0.45f + amplitude * 0.45f)).coerceIn(0.18f, 1f)
            } else {
                0.16f + (i % 3) * 0.06f
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((32f * wave).dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(tokens.accentTertiary, tokens.accentPrimary)
                        )
                    )
            )
        }
    }
}

@Composable
fun FloatingOmniBottomBar(
    currentTab: AppTab,
    isLiveVoiceOn: Boolean,
    onSelectTab: (AppTab) -> Unit,
    onCenterOrbClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .shadow(16.dp, RoundedCornerShape(32.dp))
                .border(1.dp, tokens.cardBorder, RoundedCornerShape(32.dp)),
            shape = RoundedCornerShape(32.dp),
            color = tokens.cardSurface.copy(alpha = 0.92f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                NavItem(
                    label = "Home",
                    selected = currentTab == AppTab.HOME,
                    icon = if (currentTab == AppTab.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                    onClick = { onSelectTab(AppTab.HOME) },
                    testTag = "nav_home"
                )
                NavItem(
                    label = "Chat",
                    selected = currentTab == AppTab.CHAT,
                    icon = if (currentTab == AppTab.CHAT) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                    onClick = { onSelectTab(AppTab.CHAT) },
                    testTag = "nav_chat"
                )
                Spacer(modifier = Modifier.width(64.dp))
                NavItem(
                    label = "Tasks",
                    selected = currentTab == AppTab.TASKS,
                    icon = if (currentTab == AppTab.TASKS) Icons.Filled.TaskAlt else Icons.Outlined.TaskAlt,
                    onClick = { onSelectTab(AppTab.TASKS) },
                    testTag = "nav_tasks"
                )
                NavItem(
                    label = "Evolve",
                    selected = currentTab == AppTab.EVOLVE,
                    icon = if (currentTab == AppTab.EVOLVE) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                    onClick = { onSelectTab(AppTab.EVOLVE) },
                    testTag = "nav_evolve"
                )
            }
        }

        // Elevated center glowing Orb button
        Box(
            modifier = Modifier
                .offset(y = (-22).dp)
                .size(64.dp)
                .shadow(18.dp, CircleShape, ambientColor = tokens.accentPrimary, spotColor = tokens.accentTertiary)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        if (isLiveVoiceOn) {
                            listOf(NeonEmerald, tokens.accentTertiary, tokens.accentPrimary)
                        } else {
                            listOf(tokens.accentPrimary, tokens.accentSecondary, tokens.accentTertiary)
                        }
                    )
                )
                .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                .clickable { onCenterOrbClick() }
                .testTag("center_orb_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isLiveVoiceOn) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                contentDescription = "Master Hands-Free Voice Toggle",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    val tokens = LocalOmniTokens.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) tokens.accentTertiary else tokens.textSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.sp
            ),
            color = if (selected) tokens.textPrimary else tokens.textSecondary.copy(alpha = 0.72f),
            maxLines = 1
        )
    }
}
