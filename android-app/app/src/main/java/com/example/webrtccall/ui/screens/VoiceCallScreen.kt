package com.example.webrtccall.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import com.example.webrtccall.ui.components.WaslAlertSheet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.model.AudioOutputRoute
import com.example.webrtccall.model.CallPhase
import com.example.webrtccall.model.CallUiState
import com.example.webrtccall.model.NetworkQuality
import com.example.webrtccall.ui.components.InCallChatOverlay
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.AccentIndigo
import com.example.webrtccall.ui.theme.MidnightBg
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.TextPrimary
import com.example.webrtccall.ui.theme.TextSecondary

@Composable
fun VoiceCallScreen(
    state: CallUiState,
    onToggleMute: () -> Unit,
    onCycleAudioRoute: () -> Unit,
    onUpgradeToVideo: () -> Unit,
    onMinimizeCall: () -> Unit = {},
    onToggleChat: () -> Unit,
    onSendChatMessage: (String) -> Unit,
    onAcceptCall: () -> Unit = {},
    onRejectCall: () -> Unit = {},
    onDeclineWithMessage: (String) -> Unit = {},
    onEndCall: () -> Unit
) {
    val isConnected = state.phase == CallPhase.CONNECTED
    val isIncomingRinging = state.phase == CallPhase.INCOMING_RINGING
    val haptics = LocalHapticFeedback.current
    var showUpgradeVideoConfirm by remember { mutableStateOf(false) }
    val qualityColor = when (state.networkQuality) {
        NetworkQuality.EXCELLENT -> AcceptGreen
        NetworkQuality.GOOD -> AccentCyan
        NetworkQuality.FAIR -> Color(0xFFFBBF24)
        NetworkQuality.POOR -> RejectRed
    }

    val (audioIcon, audioLabel, audioActive) = when (state.audioRoute) {
        AudioOutputRoute.BLUETOOTH -> Triple(Icons.Rounded.BluetoothAudio, "بلوتوث", true)
        AudioOutputRoute.SPEAKER -> Triple(Icons.AutoMirrored.Rounded.VolumeUp, "المكبر", true)
        AudioOutputRoute.EARPIECE -> Triple(Icons.AutoMirrored.Rounded.VolumeOff, "السماعة", false)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Encrypted & Live Network Quality Badge + Minimize Button + DTLS-SRTP Code
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (!isIncomingRinging) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onMinimizeCall()
                            },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "تصغير المكالمة للخلفية",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = qualityColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "مكالمة صوتية • ${state.connectionQualityLabel}",
                                color = TextPrimary.copy(alpha = 0.92f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                state.securityCode?.let { code ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "رمز الأمان: $code",
                        color = AcceptGreen.copy(alpha = 0.9f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Center Pulsing Avatar + Caller Name + Live Equalizer + Timer
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PulsingVoiceAvatar(
                    name = state.remoteUserName.ifEmpty { "متصل" },
                    active = isConnected && !state.isRemoteMuted
                )

                Spacer(Modifier.height(24.dp))

                Text(
                    text = state.remoteUserName.ifEmpty { "مكالمة صوتية" },
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(10.dp))

                if (isConnected) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(qualityColor)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatDuration(state.elapsedSeconds),
                            color = AccentCyan,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    VoiceEqualizerBars(isActive = !state.isMuted)
                } else {
                    Text(
                        text = when (state.phase) {
                            CallPhase.INCOMING_RINGING -> com.example.webrtccall.ui.tr("مكالمة صوتية واردة...", "Incoming Voice Call...")
                            CallPhase.OUTGOING_CALLING -> state.connectionQualityLabel.ifBlank { com.example.webrtccall.ui.tr("جاري الاتصال...", "Calling...") }
                            CallPhase.OUTGOING_RINGING -> com.example.webrtccall.ui.tr("يرن... 🔔", "Ringing... 🔔")
                            CallPhase.CONNECTING -> com.example.webrtccall.ui.tr("جاري تأمين الاتصال...", "Securing call...")
                            else -> state.statusMessage ?: com.example.webrtccall.ui.tr("جاري الاتصال...", "Calling...")
                        },
                        color = when (state.phase) {
                            CallPhase.INCOMING_RINGING, CallPhase.OUTGOING_RINGING -> AcceptGreen
                            else -> AccentCyan
                        },
                        fontSize = 16.sp,
                        fontWeight = if (isIncomingRinging || state.phase == CallPhase.OUTGOING_RINGING) FontWeight.SemiBold else FontWeight.Normal
                    )
                }

                if (state.isIceRestarting) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFF59E0B).copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "جاري إعادة الاتصال...",
                            color = Color(0xFFFDE68A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                if (state.isRemoteMuted) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = RejectRed.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MicOff,
                                contentDescription = null,
                                tint = RejectRed,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "الطرف الآخر كتم الميكروفون",
                                color = Color(0xFFFCA5A5),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Bottom Action Pills (Upgrade to Video + P2P Chat) & Main Dock
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isIncomingRinging) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        listOf(
                            "مشغول الآن، سأتصل لاحقًا",
                            "في اجتماع حالياً",
                            "أرسل لي رسالة"
                        ).forEach { quickMsg ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onDeclineWithMessage(quickMsg) }
                            ) {
                                Text(
                                    text = quickMsg,
                                    color = TextPrimary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                if (isConnected) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        QuickPillAction(
                            icon = Icons.Rounded.Videocam,
                            label = "تحويل لفيديو",
                            badgeCount = 0,
                            onClick = { showUpgradeVideoConfirm = true }
                        )
                        QuickPillAction(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            label = "دردشة P2P",
                            badgeCount = state.unreadChatCount,
                            onClick = onToggleChat
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(32.dp)
                        )
                ) {
                    if (isIncomingRinging) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = onRejectCall,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(RejectRed)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CallEnd,
                                        contentDescription = "رفض المكالمة",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("رفض", color = RejectRed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val acceptPulse = rememberInfiniteTransition(label = "voice_accept_pulse")
                                val acceptHaloScale by acceptPulse.animateFloat(
                                    initialValue = 1.0f,
                                    targetValue = 1.24f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(950, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse
                                    ),
                                    label = "voice_accept_scale"
                                )
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .scale(acceptHaloScale)
                                            .clip(CircleShape)
                                            .background(AcceptGreen.copy(alpha = 0.28f))
                                    )
                                    IconButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onAcceptCall()
                                        },
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(AcceptGreen)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Call,
                                            contentDescription = "رد على المكالمة",
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("رد", color = AcceptGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VoiceControlButton(
                                icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                label = if (state.isMuted) "مكتوم" else "الميكروفون",
                                isActive = state.isMuted,
                                onClick = onToggleMute
                            )

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = onEndCall,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(RejectRed)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CallEnd,
                                        contentDescription = "إنهاء المكالمة",
                                        tint = Color.White,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("إنهاء", color = TextSecondary, fontSize = 12.sp)
                            }

                            VoiceControlButton(
                                icon = audioIcon,
                                label = audioLabel,
                                isActive = audioActive,
                                onClick = onCycleAudioRoute
                            )
                        }
                    }
                }
            }
        }

        if (showUpgradeVideoConfirm) {
            WaslAlertSheet(
                onDismissRequest = { showUpgradeVideoConfirm = false },
                containerColor = Color(0xFF0E1B26),
                title = { Text("التحويل لمكالمة فيديو؟", color = TextPrimary, fontWeight = FontWeight.Bold) },
                text = { Text("سيتم تشغيل الكاميرا الأمامية فورًا ومشاركة الفيديو مع ${state.remoteUserName}.", color = TextSecondary, fontSize = 13.sp) },
                confirmButton = {
                    Button(
                        onClick = {
                            showUpgradeVideoConfirm = false
                            onUpgradeToVideo()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AcceptGreen)
                    ) {
                        Text("تشغيل الكاميرا", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showUpgradeVideoConfirm = false }) {
                        Text("إلغاء", color = TextSecondary)
                    }
                }
            )
        }

        if (state.isChatOpen) {
            InCallChatOverlay(
                messages = state.chatMessages,
                onSendMessage = onSendChatMessage,
                onClose = onToggleChat,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun QuickPillAction(
    icon: ImageVector,
    label: String,
    badgeCount: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.1f),
        modifier = Modifier
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            if (badgeCount > 0) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(RejectRed),
                    contentAlignment = Alignment.Center
                ) {
                    Text("$badgeCount", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PulsingVoiceAvatar(name: String, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "voice_rings")
    val ring1 by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (active) 1.55f else 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1"
    )
    val ring2 by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (active) 1.38f else 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, delayMillis = 450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2"
    )

    Box(
        modifier = Modifier.size(190.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(122.dp)
                .scale(ring1)
                .alpha((1.6f - ring1).coerceIn(0f, 0.35f))
                .clip(CircleShape)
                .background(AccentCyan)
        )
        Box(
            modifier = Modifier
                .size(122.dp)
                .scale(ring2)
                .alpha((1.45f - ring2).coerceIn(0f, 0.45f))
                .clip(CircleShape)
                .background(AccentIndigo)
        )
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(com.example.webrtccall.ui.theme.TgBlue)
                .border(2.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.take(1).uppercase(),
                color = Color.White,
                fontSize = 46.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun VoiceEqualizerBars(isActive: Boolean) {
    val transition = rememberInfiniteTransition(label = "eq")
    val heights = listOf(380, 520, 440, 610, 470).mapIndexed { idx, dur ->
        val animated by transition.animateFloat(
            initialValue = 6f,
            targetValue = if (isActive) (18f + (idx % 3) * 8f) else 6f,
            animationSpec = infiniteRepeatable(
                animation = tween(dur, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar_$idx"
        )
        animated
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = AccentCyan.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp)
        )
        heights.forEach { h ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(h.dp)
                    .clip(RoundedCornerShape(50))
                    .background(AccentCyan)
            )
        }
    }
}

@Composable
private fun VoiceControlButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    if (isActive) Color.White else Color.White.copy(alpha = 0.14f)
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) MidnightBg else Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = TextSecondary, fontSize = 12.sp)
    }
}

fun formatDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
