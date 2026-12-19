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
import androidx.compose.ui.draw.scale
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.model.GroupCallPeer
import com.example.webrtccall.model.GroupCallState
import com.example.webrtccall.ui.components.WaslAvatar
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.MidnightBg
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.TextPrimary
import com.example.webrtccall.ui.theme.TextSecondary
import com.example.webrtccall.ui.theme.WaslGold

@Composable
fun GroupCallScreen(
    groupCall: GroupCallState,
    localUserName: String,
    localUserId: String,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleRaiseHand: () -> Unit = {},
    onToggleStageMode: () -> Unit = {},
    onAdminMutePeer: (userId: String) -> Unit = {},
    onAdminKickPeer: (userId: String) -> Unit = {},
    onLeaveCall: () -> Unit
) {
    val allParticipants = buildList {
        add(
            GroupCallPeer(
                userId = localUserId,
                name = "$localUserName (أنت)",
                isMuted = groupCall.isMuted,
                isCameraOn = groupCall.isCameraOn,
                isHandRaised = groupCall.isHandRaised
            )
        )
        addAll(groupCall.peers)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF102A3A), MidnightBg, Color(0xFF060A12)),
                    radius = 1200f
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 42.dp, bottom = 28.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = WaslGold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("مكالمة جماعية مشفّرة (WebRTC Mesh)", color = TextPrimary, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Groups, null, tint = AccentCyan, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(groupCall.roomName, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                val mins = groupCall.elapsedSeconds / 60
                val secs = groupCall.elapsedSeconds % 60
                Text(
                    text = "${allParticipants.size} مشارك • %02d:%02d${if (groupCall.stageMode) " • وضع المنصة" else ""}".format(mins, secs),
                    color = AcceptGreen,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                if (groupCall.isAdmin) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (groupCall.stageMode) WaslGold.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onToggleStageMode)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onToggleStageMode, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = "وضع المنصة", tint = if (groupCall.stageMode) WaslGold else TextSecondary, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (groupCall.stageMode) "وضع المنصة مفعّل (كتم الأعضاء)" else "تفعيل وضع المنصة (Stage)",
                                color = if (groupCall.stageMode) WaslGold else TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // Participants Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(allParticipants, key = { it.userId }) { peer ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.08f)),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp)
                            .border(
                                width = 1.dp,
                                color = if (!peer.isMuted) AcceptGreen.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(22.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (!peer.isMuted) {
                                    val pulse = rememberInfiniteTransition(label = "spk_${peer.userId}")
                                    val ringScale by pulse.animateFloat(
                                        initialValue = 1.0f,
                                        targetValue = 1.18f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(900, easing = FastOutSlowInEasing),
                                            repeatMode = RepeatMode.Reverse
                                        ),
                                        label = "ring"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(68.dp)
                                            .scale(ringScale)
                                            .clip(CircleShape)
                                            .border(2.dp, AcceptGreen.copy(alpha = 0.65f), CircleShape)
                                    )
                                }
                                WaslAvatar(
                                    seed = peer.userId,
                                    name = peer.name,
                                    size = 64.dp,
                                    isOnline = true,
                                    borderBg = MidnightBg
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = peer.name,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    imageVector = if (peer.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = if (peer.isMuted) RejectRed else AcceptGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                if (peer.isCameraOn) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = AccentCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (peer.isHandRaised) {
                                    Icon(
                                        imageVector = Icons.Rounded.PanTool,
                                        contentDescription = "رفع اليد",
                                        tint = WaslGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (groupCall.isAdmin && peer.userId != localUserId) {
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconButton(
                                        onClick = { onAdminMutePeer(peer.userId) },
                                        modifier = Modifier.size(28.dp).clip(CircleShape).background(WaslGold.copy(alpha = 0.2f))
                                    ) {
                                        Icon(Icons.Rounded.MicOff, contentDescription = "كتم المشارك", tint = WaslGold, modifier = Modifier.size(15.dp))
                                    }
                                    IconButton(
                                        onClick = { onAdminKickPeer(peer.userId) },
                                        modifier = Modifier.size(28.dp).clip(CircleShape).background(RejectRed.copy(alpha = 0.2f))
                                    ) {
                                        Icon(Icons.Rounded.PersonRemove, contentDescription = "إخراج المشارك", tint = RejectRed, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Glass Controls Dock
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(30.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (groupCall.isMuted) Color.White else Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = if (groupCall.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = "كتم",
                            tint = if (groupCall.isMuted) MidnightBg else Color.White
                        )
                    }

                    IconButton(
                        onClick = onToggleCamera,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (groupCall.isCameraOn) AccentCyan else Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = if (groupCall.isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            contentDescription = "كاميرا",
                            tint = if (groupCall.isCameraOn) MidnightBg else Color.White
                        )
                    }

                    IconButton(
                        onClick = onToggleSpeaker,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (groupCall.isSpeakerOn) AccentCyan else Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = if (groupCall.isSpeakerOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = "مكبر الصوت",
                            tint = if (groupCall.isSpeakerOn) MidnightBg else Color.White
                        )
                    }

                    IconButton(
                        onClick = onToggleRaiseHand,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (groupCall.isHandRaised) WaslGold else Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PanTool,
                            contentDescription = "رفع اليد",
                            tint = if (groupCall.isHandRaised) MidnightBg else Color.White
                        )
                    }

                    IconButton(
                        onClick = onLeaveCall,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(RejectRed)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "مغادرة المكالمة الجماعية",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}
