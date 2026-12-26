package com.example.webrtccall.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.viewinterop.AndroidView
import com.example.webrtccall.model.CallPhase
import com.example.webrtccall.model.CallUiState
import com.example.webrtccall.ui.components.InCallChatOverlay
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.AccentIndigo
import com.example.webrtccall.ui.theme.MidnightBg
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.TextPrimary
import com.example.webrtccall.ui.theme.TextSecondary
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun VideoCallScreen(
    state: CallUiState,
    eglBase: EglBase,
    onAttachLocalRenderer: (SurfaceViewRenderer) -> Unit,
    onDetachLocalRenderer: (SurfaceViewRenderer) -> Unit,
    onAttachRemoteRenderer: (SurfaceViewRenderer) -> Unit,
    onDetachRemoteRenderer: (SurfaceViewRenderer) -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onToggleChat: () -> Unit,
    onSendChatMessage: (String) -> Unit,
    onEnterPip: () -> Unit,
    onAcceptCall: () -> Unit = {},
    onRejectCall: () -> Unit = {},
    onDeclineWithMessage: (String) -> Unit = {},
    onEndCall: () -> Unit
) {
    val isIncomingRinging = state.phase == CallPhase.INCOMING_RINGING
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg)
    ) {
        // Full-Screen Remote Video Renderer
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceViewRenderer(ctx).apply {
                    init(eglBase.eglBaseContext, null)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setEnableHardwareScaler(true)
                    onAttachRemoteRenderer(this)
                }
            },
            onRelease = { renderer ->
                onDetachRemoteRenderer(renderer)
                renderer.release()
            }
        )

        // Overlay when remote user turned camera off
        if (!state.isRemoteCameraOn) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MidnightBg.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(if (state.isInPipMode) 56.dp else 110.dp)
                            .clip(CircleShape)
                            .background(com.example.webrtccall.ui.theme.TgBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.remoteUserName.ifEmpty { "م" }.take(1).uppercase(),
                            color = Color.White,
                            fontSize = if (state.isInPipMode) 22.sp else 42.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!state.isInPipMode) {
                        Spacer(Modifier.height(14.dp))
                        Text("كاميرا الطرف الآخر مغلقة", color = TextSecondary, fontSize = 14.sp)
                    }
                }
            }
        }

        // Hide all HUD controls in System Picture-in-Picture mode
        if (!state.isInPipMode) {
            // Top Scrim with Remote Name + Call Duration + PiP Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .padding(top = 44.dp, start = 20.dp, end = 20.dp, bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = state.remoteUserName.ifEmpty { "مكالمة فيديو" },
                            color = TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when (state.phase) {
                                CallPhase.CONNECTED -> if (state.isIceRestarting) com.example.webrtccall.ui.tr("جاري إعادة الاتصال...", "Reconnecting...") else "${formatDuration(state.elapsedSeconds)} • ${state.connectionQualityLabel}"
                                CallPhase.INCOMING_RINGING -> com.example.webrtccall.ui.tr("مكالمة فيديو واردة...", "Incoming Video Call...")
                                CallPhase.OUTGOING_CALLING -> state.connectionQualityLabel.ifBlank { com.example.webrtccall.ui.tr("جاري الاتصال...", "Calling...") }
                                CallPhase.OUTGOING_RINGING -> com.example.webrtccall.ui.tr("يرن... 🔔", "Ringing... 🔔")
                                CallPhase.CONNECTING -> com.example.webrtccall.ui.tr("جاري تأمين الاتصال...", "Securing call...")
                                else -> com.example.webrtccall.ui.tr("جاري الاتصال...", "Calling...")
                            },
                            color = when {
                                state.isIceRestarting -> Color(0xFFFDE68A)
                                isIncomingRinging || state.phase == CallPhase.OUTGOING_RINGING -> AcceptGreen
                                else -> AccentCyan
                            },
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isIncomingRinging || state.phase == CallPhase.OUTGOING_RINGING) FontWeight.Bold else FontWeight.Normal
                        )
                        state.securityCode?.let { code ->
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "رمز الأمان: $code",
                                color = Color(0xFF86EFAC),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (state.isRemoteMuted) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = RejectRed.copy(alpha = 0.22f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MicOff,
                                        contentDescription = null,
                                        tint = RejectRed,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text("الميكروفون مكتوم", color = Color(0xFFFCA5A5), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onEnterPip,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "تصغير في نافذة عائمة",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Local Camera Picture-in-Picture Preview (Draggable anywhere on screen!)
            if (state.isCameraOn) {
                var pipOffsetX by remember { mutableFloatStateOf(0f) }
                var pipOffsetY by remember { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 100.dp, end = 16.dp)
                        .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                        .width(114.dp)
                        .height(164.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(2.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                pipOffsetX = (pipOffsetX + dragAmount.x).coerceIn(-650f, 120f)
                                pipOffsetY = (pipOffsetY + dragAmount.y).coerceIn(-120f, 950f)
                            }
                        }
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(eglBase.eglBaseContext, null)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setMirror(state.isFrontCamera)
                                setZOrderMediaOverlay(true)
                                onAttachLocalRenderer(this)
                            }
                        },
                        update = { renderer ->
                            renderer.setMirror(state.isFrontCamera)
                        },
                        onRelease = { renderer ->
                            onDetachLocalRenderer(renderer)
                            renderer.release()
                        }
                    )
                }
            }

            // Bottom Floating Video Controls
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 30.dp)
                    .fillMaxWidth()
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(30.dp))
            ) {
                if (isIncomingRinging) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 10.dp, start = 8.dp, end = 8.dp)
                        ) {
                            listOf("مشغول الآن", "في اجتماع", "أرسل رسالة").forEach { quickMsg ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onDeclineWithMessage("$quickMsg، سأتواصل معك لاحقًا") }
                                ) {
                                    Text(quickMsg, color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp, horizontal = 34.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onRejectCall,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(RejectRed)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CallEnd,
                                    contentDescription = "رفض",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("رفض", color = RejectRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val videoAcceptPulse = rememberInfiniteTransition(label = "video_accept_pulse")
                            val videoHaloScale by videoAcceptPulse.animateFloat(
                                initialValue = 1.0f,
                                targetValue = 1.24f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(950, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "video_accept_scale"
                            )
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .scale(videoHaloScale)
                                        .clip(CircleShape)
                                        .background(AcceptGreen.copy(alpha = 0.28f))
                                )
                                IconButton(
                                    onClick = onAcceptCall,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(AcceptGreen)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = "رد بالفيديو",
                                        tint = Color.White,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("رد بالفيديو", color = AcceptGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isMuted) Color.White else Color.White.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    contentDescription = "صوت",
                                    tint = if (state.isMuted) MidnightBg else Color.White
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(if (state.isMuted) "مكتوم" else "صوت", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onToggleCamera,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(if (!state.isCameraOn) Color.White else Color.White.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = if (state.isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                    contentDescription = "كاميرا",
                                    tint = if (!state.isCameraOn) MidnightBg else Color.White
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text("كاميرا", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onSwitchCamera,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "تبديل الكاميرا",
                                    tint = Color.White
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text("تبديل", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onToggleScreenShare,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isScreenSharing) AccentCyan else Color.White.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = if (state.isScreenSharing) Icons.AutoMirrored.Rounded.StopScreenShare else Icons.AutoMirrored.Rounded.ScreenShare,
                                    contentDescription = "مشاركة الشاشة",
                                    tint = if (state.isScreenSharing) MidnightBg else Color.White
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text("شاشة", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                IconButton(
                                    onClick = onToggleChat,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(if (state.isChatOpen) AccentCyan else Color.White.copy(alpha = 0.16f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = "دردشة",
                                        tint = if (state.isChatOpen) MidnightBg else Color.White
                                    )
                                }
                                if (state.unreadChatCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(RejectRed),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${state.unreadChatCount}",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text("دردشة", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                        }

                        IconButton(
                            onClick = onEndCall,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(RejectRed)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "إنهاء",
                                tint = Color.White
                            )
                        }
                    }
                }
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
}
