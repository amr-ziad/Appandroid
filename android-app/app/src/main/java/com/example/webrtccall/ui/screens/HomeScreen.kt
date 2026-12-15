package com.example.webrtccall.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.BuildConfig
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.CallUiState
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.AccentIndigo
import com.example.webrtccall.ui.theme.CardDark
import com.example.webrtccall.ui.theme.MidnightBg
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.SurfaceDark
import com.example.webrtccall.ui.theme.TextPrimary
import com.example.webrtccall.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: CallUiState,
    onConnect: (userId: String, userName: String, serverUrl: String) -> Unit,
    onDisconnect: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onStartCall: (OnlineUser, CallType) -> Unit,
    onCallFromHistory: (CallHistoryItem, CallType) -> Unit,
    onClearHistory: () -> Unit,
    onPreviewVoiceUi: () -> Unit
) {
    var userId by remember { mutableStateOf(state.localUserId.ifBlank { "user_1" }) }
    var userName by remember { mutableStateOf(state.localUserName.ifBlank { "أحمد" }) }
    var serverUrl by remember { mutableStateOf(state.serverUrl.ifBlank { BuildConfig.SIGNALING_URL }) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val filteredUsers = remember(state.onlineUsers, state.searchQuery) {
        val q = state.searchQuery.trim()
        if (q.isEmpty()) {
            state.onlineUsers
        } else {
            state.onlineUsers.filter {
                it.name.contains(q, ignoreCase = true) || it.userId.contains(q, ignoreCase = true)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg)
            .padding(horizontal = 20.dp, vertical = 32.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "WebRTC Call",
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "مكالمات صوتية وفيديو نيتيف بدون تكلفة للدقيقة",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            }
            if (state.isRegistered) {
                IconButton(
                    onClick = onDisconnect,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(CardDark)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Logout,
                        contentDescription = "تسجيل الخروج",
                        tint = TextSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (!state.isRegistered) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    OutlinedTextField(
                        value = userName,
                        onValueChange = { userName = it },
                        label = { Text("الاسم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = userId,
                        onValueChange = { userId = it },
                        label = { Text("معرّف المستخدم (User ID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("رابط Signaling Server") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { onConnect(userId, userName, serverUrl) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                    ) {
                        Text("اتصال بالسيرفر", color = MidnightBg, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            OutlinedButton(
                onClick = onPreviewVoiceUi,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AccentCyan)
                Spacer(Modifier.width(8.dp))
                Text("معاينة تصميم شاشة المكالمة الصوتية", color = AccentCyan)
            }
        } else {
            // Connection + FCM + TURN Status Chips
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                StatusChip(
                    label = if (state.isSocketConnected) state.localUserName else "إعادة اتصال...",
                    active = state.isSocketConnected
                )
                StatusChip(
                    label = if (state.isFcmReady) "FCM مفعّل" else "FCM محلي",
                    active = state.isFcmReady
                )
                StatusChip(
                    label = if (state.isTurnEnabled) "TURN جاهز" else "STUN فقط",
                    active = state.isTurnEnabled
                )
            }

            state.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    color = AccentCyan,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            // Tabs: Online Users vs Call History
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = SurfaceDark,
                contentColor = AccentCyan,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("المتصلون (${state.onlineUsers.size})", fontSize = 13.sp) },
                    icon = { Icon(Icons.Rounded.People, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("السجل (${state.callHistory.size})", fontSize = 13.sp) },
                    icon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            Spacer(Modifier.height(14.dp))

            if (selectedTab == 0) {
                // Search bar for Online Users
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("ابحث بالاسم أو User ID...", color = TextSecondary) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AccentCyan) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "مسح", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )

                if (filteredUsers.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (state.onlineUsers.isEmpty()) {
                                "لا يوجد مستخدمون آخرون متصلون الآن.\nافتح التطبيق على جهاز أو محاكي آخر بمعرّف مختلف."
                            } else {
                                "لا توجد نتائج مطابقة للبحث «${state.searchQuery}»."
                            },
                            color = TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filteredUsers, key = { it.userId }) { user ->
                            OnlineUserCard(
                                user = user,
                                onAudioCall = { onStartCall(user, CallType.AUDIO) },
                                onVideoCall = { onStartCall(user, CallType.VIDEO) }
                            )
                        }
                    }
                }
            } else {
                // Call History Tab
                if (state.callHistory.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onClearHistory) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = RejectRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("مسح السجل", color = RejectRed, fontSize = 13.sp)
                        }
                    }
                }

                if (state.callHistory.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "سجل المكالمات فارغ حاليًا.",
                            color = TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.callHistory, key = { "${it.id}_${it.timestampMillis}" }) { item ->
                            CallHistoryCard(
                                item = item,
                                onAudioRedial = { onCallFromHistory(item, CallType.AUDIO) },
                                onVideoRedial = { onCallFromHistory(item, CallType.VIDEO) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, active: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) AcceptGreen.copy(alpha = 0.14f) else CardDark,
        modifier = Modifier.border(
            width = 1.dp,
            color = if (active) AcceptGreen.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.1f),
            shape = RoundedCornerShape(50)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) AcceptGreen else TextSecondary)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = if (active) TextPrimary else TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun OnlineUserCard(
    user: OnlineUser,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(AccentIndigo),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = user.name.take(1).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(user.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (user.inCall) "في مكالمة" else "متاح • ${user.userId}",
                        color = if (user.inCall) Color(0xFFFBBF24) else AcceptGreen,
                        fontSize = 12.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onAudioCall,
                    enabled = !user.inCall,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(AcceptGreen.copy(alpha = 0.18f))
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "مكالمة صوتية", tint = AcceptGreen)
                }
                IconButton(
                    onClick = onVideoCall,
                    enabled = !user.inCall,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(AccentCyan.copy(alpha = 0.18f))
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "مكالمة فيديو", tint = AccentCyan)
                }
            }
        }
    }
}

@Composable
private fun CallHistoryCard(
    item: CallHistoryItem,
    onAudioRedial: () -> Unit,
    onVideoRedial: () -> Unit
) {
    val (dirIcon, dirColor, dirLabel) = when (item.direction) {
        CallDirection.OUTGOING -> Triple(Icons.Rounded.CallMade, AccentCyan, "صادرة")
        CallDirection.INCOMING -> Triple(Icons.Rounded.CallReceived, AcceptGreen, "واردة")
        CallDirection.MISSED -> Triple(Icons.Rounded.CallMissed, RejectRed, "فائتة")
        CallDirection.REJECTED -> Triple(Icons.Rounded.CallMissed, Color(0xFFFBBF24), "مرفوضة")
    }
    val formattedTime = remember(item.timestampMillis) {
        SimpleDateFormat("HH:mm • dd/MM", Locale.getDefault()).format(Date(item.timestampMillis))
    }
    val durationText = if (item.durationSeconds > 0) " • ${formatDuration(item.durationSeconds)}" else ""

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(dirColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = dirIcon,
                        contentDescription = dirLabel,
                        tint = dirColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(item.remoteUserName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "$dirLabel (${if (item.callType == CallType.VIDEO) "فيديو" else "صوت"})$durationText",
                        color = dirColor,
                        fontSize = 12.sp
                    )
                    Text(
                        text = formattedTime,
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onAudioRedial,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AcceptGreen.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "إعادة اتصال صوتي", tint = AcceptGreen, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onVideoRedial,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AccentCyan.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "إعادة اتصال فيديو", tint = AccentCyan, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
