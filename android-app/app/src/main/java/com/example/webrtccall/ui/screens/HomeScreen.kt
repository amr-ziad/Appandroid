package com.example.webrtccall.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.model.AppTab
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.CallUiState
import com.example.webrtccall.model.ChatFolder
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.ChatThread
import com.example.webrtccall.model.ChatWallpaper
import com.example.webrtccall.model.InternetStatus
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.model.PrivacyVisibility
import com.example.webrtccall.ui.components.ConnectivityStatusBanner
import com.example.webrtccall.ui.components.WaslAvatar
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.CardDark
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.MidnightBg
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.SurfaceDark
import com.example.webrtccall.ui.theme.TextPrimary
import com.example.webrtccall.ui.theme.TextSecondary
import com.example.webrtccall.ui.theme.TgBlue
import com.example.webrtccall.ui.theme.TgDivider
import com.example.webrtccall.ui.theme.WaslGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: CallUiState,
    onLoginWithPhone: (phone: String, name: String) -> Unit,
    onDisconnect: () -> Unit,
    onSelectTab: (AppTab) -> Unit,
    onSelectFolder: (ChatFolder) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenChat: (peerPhone: String, peerName: String) -> Unit,
    onOpenRoom: (roomId: String) -> Unit,
    onCreateRoom: (name: String, isChannel: Boolean) -> Unit,
    onToggleArchiveChat: (String) -> Unit,
    onToggleMuteChat: (String) -> Unit,
    onOpenSavedMessages: () -> Unit,
    onSyncDeviceContacts: () -> Unit,
    onAddContact: (phone: String, name: String) -> Unit,
    onStartCall: (OnlineUser, CallType) -> Unit,
    onCallFromHistory: (CallHistoryItem, CallType) -> Unit,
    onClearHistory: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    onSelectWallpaper: (ChatWallpaper) -> Unit,
    onToggleScreenshotBlocked: () -> Unit,
    onSetAppPin: (String?) -> Unit,
    onUnblockUser: (String) -> Unit,
    onPickProfilePhoto: () -> Unit,
    onSelectActivePhoto: (String) -> Unit,
    onDeleteProfilePhoto: (String) -> Unit,
    onUpdateProfileInfo: (name: String, username: String, bio: String) -> Unit,
    onSetPhotoVisibility: (PrivacyVisibility) -> Unit,
    onSetLastSeenVisibility: (PrivacyVisibility) -> Unit,
    onSetPhoneVisibility: (PrivacyVisibility) -> Unit,
    onSetCallVisibility: (PrivacyVisibility) -> Unit,
    onToggleNotifications: () -> Unit,
    onSetFontScale: (Float) -> Unit,
    onClearCache: () -> Unit,
    onPreviewVoiceUi: () -> Unit
) {
    val colors = LocalWaslColors.current
    if (!state.isRegistered) {
        TelegramPhoneLoginScreen(
            initialPhone = state.localUserId,
            initialName = state.localUserName,
            statusMessage = state.statusMessage,
            onLogin = onLoginWithPhone,
            onPreviewVoiceUi = onPreviewVoiceUi
        )
        return
    }

    var isSearchVisible by remember { mutableStateOf(false) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showAddContactDialog by remember { mutableStateOf(false) }
    var threadOptionsTarget by remember { mutableStateOf<ChatThread?>(null) }

    val filteredUsers = remember(state.onlineUsers, state.searchQuery) {
        val q = state.searchQuery.trim()
        if (q.isEmpty()) state.onlineUsers
        else state.onlineUsers.filter {
            it.name.contains(q, ignoreCase = true) || it.userId.contains(q, ignoreCase = true)
        }
    }

    val filteredThreads = remember(state.chatThreads, state.searchQuery, state.activeFolder) {
        val q = state.searchQuery.trim()
        state.chatThreads.filter { t ->
            val matchesQuery = q.isEmpty() ||
                t.peerName.contains(q, ignoreCase = true) ||
                t.peerPhone.contains(q, ignoreCase = true) ||
                t.lastMessage.contains(q, ignoreCase = true)
            val matchesFolder = when (state.activeFolder) {
                ChatFolder.ALL -> !t.isArchived
                ChatFolder.PERSONAL -> !t.isArchived
                ChatFolder.GROUPS -> false
                ChatFolder.UNREAD -> !t.isArchived && t.unreadCount > 0
                ChatFolder.ARCHIVED -> t.isArchived
            }
            matchesQuery && matchesFolder
        }
    }

    val filteredRooms = remember(state.rooms, state.searchQuery, state.activeFolder) {
        val q = state.searchQuery.trim()
        if (state.activeFolder != ChatFolder.ALL && state.activeFolder != ChatFolder.GROUPS) {
            emptyList()
        } else {
            state.rooms.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
        }
    }

    val filteredDeviceContacts = remember(state.deviceContacts, state.searchQuery) {
        val q = state.searchQuery.trim()
        if (q.isEmpty()) state.deviceContacts
        else state.deviceContacts.filter { c ->
            c.name.contains(q, ignoreCase = true) || c.userId.contains(q, ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = colors.bg,
        topBar = {
            Surface(color = colors.surface, shadowElevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp, bottom = 10.dp, start = 16.dp, end = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = when (state.activeTab) {
                                        AppTab.CHATS -> "وَصل • المحادثات"
                                        AppTab.CALLS -> "وَصل • المكالمات"
                                        AppTab.CONTACTS -> "وَصل • المتصلون"
                                        AppTab.SETTINGS -> "وَصل • الإعدادات"
                                    },
                                    color = colors.textPrimary,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "مشفّر",
                                    tint = WaslGold,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val dotColor = when (state.internetStatus) {
                                    InternetStatus.GOOD -> AcceptGreen
                                    InternetStatus.WEAK -> WaslGold
                                    InternetStatus.CONNECTING -> colors.accent
                                    InternetStatus.NO_INTERNET -> RejectRed
                                }
                                val statusSubtitle = when (state.internetStatus) {
                                    InternetStatus.GOOD -> if (state.serverPingMs != null) {
                                        "متصل • ${state.serverPingMs}ms • E2EE"
                                    } else {
                                        "متصل بأمان • E2EE"
                                    }
                                    InternetStatus.WEAK -> "اتصال ضعيف (${state.serverPingMs ?: "..."}ms)"
                                    InternetStatus.CONNECTING -> "جارٍ الاتصال والمزامنة..."
                                    InternetStatus.NO_INTERNET -> "لا يوجد اتصال بالإنترنت"
                                }
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = statusSubtitle,
                                    color = if (state.internetStatus == InternetStatus.NO_INTERNET) RejectRed else colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (state.activeTab == AppTab.CHATS || state.activeTab == AppTab.CONTACTS) {
                            IconButton(onClick = {
                                isSearchVisible = !isSearchVisible
                                if (!isSearchVisible) onSearchQueryChange("")
                            }) {
                                Icon(
                                    imageVector = if (isSearchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = "بحث",
                                    tint = TextPrimary
                                )
                            }
                        }
                    }

                    if (isSearchVisible) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("ابحث بالاسم أو رقم الجوال...", color = TextSecondary, fontSize = 13.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            ConnectivityStatusBanner(status = state.internetStatus, pingMs = state.serverPingMs)
        },
        floatingActionButton = {
            if (state.activeTab == AppTab.CHATS || state.activeTab == AppTab.CONTACTS) {
                FloatingActionButton(
                    onClick = { showNewChatDialog = true },
                    containerColor = TgBlue,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.AddComment, contentDescription = "محادثة جديدة")
                }
            }
        },
        bottomBar = {
            Surface(
                color = colors.surface,
                shadowElevation = 10.dp,
                modifier = Modifier.border(
                    width = 0.5.dp,
                    color = colors.divider,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                )
            ) {
                NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.CHATS,
                        onClick = { onSelectTab(AppTab.CHATS) },
                        icon = { Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null) },
                        label = { Text("المحادثات", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = tgNavItemColors()
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.CALLS,
                        onClick = { onSelectTab(AppTab.CALLS) },
                        icon = { Icon(Icons.Rounded.Call, contentDescription = null) },
                        label = { Text("المكالمات", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = tgNavItemColors()
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.CONTACTS,
                        onClick = { onSelectTab(AppTab.CONTACTS) },
                        icon = { Icon(Icons.Rounded.People, contentDescription = null) },
                        label = { Text("المتصلون", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = tgNavItemColors()
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.SETTINGS,
                        onClick = { onSelectTab(AppTab.SETTINGS) },
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        label = { Text("الإعدادات", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = tgNavItemColors()
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.activeTab) {
                AppTab.CHATS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Chat Folders Bar (All / Personal / Groups & Channels / Unread / Archived)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ChatFolder.entries.forEach { folder ->
                                FilterChip(
                                    selected = state.activeFolder == folder,
                                    onClick = { onSelectFolder(folder) },
                                    label = { Text(folder.labelAr, fontSize = 12.sp) }
                                )
                            }
                        }

                        LazyColumn(modifier = Modifier.weight(1f).fillMaxSize()) {
                            if (state.activeFolder == ChatFolder.ALL || state.activeFolder == ChatFolder.PERSONAL) {
                                item(key = "saved_messages") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onOpenSavedMessages)
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(Brush.linearGradient(listOf(AccentCyan, TgBlue))),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = Color.White)
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text("الرسائل المحفوظة", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                            Text("مساحة مشفّرة خاصة بملاحظاتك وملفاتك", color = colors.textSecondary, fontSize = 12.sp)
                                        }
                                    }
                                    HorizontalDivider(color = colors.divider, thickness = 0.8.dp)
                                }
                            }

                            items(filteredRooms, key = { "room_${it.id}" }) { room ->
                                WaslRoomRow(room = room, onClick = { onOpenRoom(room.id) })
                                HorizontalDivider(color = colors.divider, thickness = 0.8.dp)
                            }

                            items(filteredThreads, key = { it.peerPhone }) { thread ->
                                TelegramChatThreadRow(
                                    thread = thread,
                                    onClick = { onOpenChat(thread.peerPhone, thread.peerName) },
                                    onLongClick = { threadOptionsTarget = thread }
                                )
                                HorizontalDivider(color = colors.divider, thickness = 0.8.dp)
                            }

                            if (filteredThreads.isEmpty() && filteredRooms.isEmpty()) {
                                item {
                                    EmptyStateBox(
                                        title = "لا توجد محادثات في هذا المجلد",
                                        subtitle = "اضغط زر (+) بالأسفل لبدء محادثة جديدة أو إنشاء مجموعة أو قناة بث."
                                    )
                                }
                            }
                        }
                    }
                }

                AppTab.CALLS -> {
                    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (state.callHistory.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = onClearHistory) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = RejectRed, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("مسح السجل", color = RejectRed, fontSize = 13.sp)
                                }
                            }
                        }
                        if (state.callHistory.isEmpty()) {
                            EmptyStateBox(
                                title = "سجل المكالمات فارغ",
                                subtitle = "ستظهر هنا جميع مكالماتك الصوتية والفيديو الصادرة والواردة والفائتة."
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                AppTab.CONTACTS -> {
                    val onlineContacts = remember(filteredUsers) { filteredUsers.filter { it.isOnline } }
                    val offlineContacts = remember(filteredUsers) { filteredUsers.filter { !it.isOnline } }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onSyncDeviceContacts,
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Rounded.Contacts, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("مزامنة المنضمين", color = colors.accent, fontSize = 12.sp, maxLines = 1)
                                }
                                Button(
                                    onClick = { showAddContactDialog = true },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                                ) {
                                    Text("+ إضافة رقم", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (state.syncedPhonebookCount > 0) {
                            item {
                                Text(
                                    text = "تم فحص ${state.syncedPhonebookCount} رقم — يظهر أدناه المنضمون إلى وَصل فقط (${filteredUsers.size})",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (onlineContacts.isNotEmpty()) {
                            item {
                                Text("متصلون الآن (${onlineContacts.size})", color = AcceptGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            items(onlineContacts, key = { "online_${it.userId}" }) { user ->
                                OnlineUserCard(
                                    user = user,
                                    onChat = { onOpenChat(user.userId, user.name) },
                                    onAudioCall = { onStartCall(user, CallType.AUDIO) },
                                    onVideoCall = { onStartCall(user, CallType.VIDEO) }
                                )
                            }
                        }

                        if (offlineContacts.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text("غير متصلين • على وَصل (${offlineContacts.size})", color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            items(offlineContacts, key = { "offline_${it.userId}" }) { user ->
                                OnlineUserCard(
                                    user = user,
                                    onChat = { onOpenChat(user.userId, user.name) },
                                    onAudioCall = { onStartCall(user, CallType.AUDIO) },
                                    onVideoCall = { onStartCall(user, CallType.VIDEO) }
                                )
                            }
                        }

                        if (!state.isSocketConnected && filteredUsers.isEmpty()) {
                            items(4, key = { "skeleton_$it" }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.surface.copy(alpha = 0.65f))
                                )
                            }
                        } else if (filteredUsers.isEmpty()) {
                            item {
                                EmptyStateBox(
                                    title = "لا توجد جهات اتصال منضمة بعد",
                                    subtitle = "خصوصيتك محمية: لا يظهر الغرباء أبدًا. اضغط «مزامنة المنضمين» أو «+ إضافة رقم» لإظهار معارفك المسجلين في وَصل فقط."
                                )
                            }
                        }
                    }
                }

                AppTab.SETTINGS -> {
                    TelegramFullSettingsScreen(
                        state = state,
                        onPickProfilePhoto = onPickProfilePhoto,
                        onSelectActivePhoto = onSelectActivePhoto,
                        onDeleteProfilePhoto = onDeleteProfilePhoto,
                        onUpdateProfileInfo = onUpdateProfileInfo,
                        onSetPhotoVisibility = onSetPhotoVisibility,
                        onSetLastSeenVisibility = onSetLastSeenVisibility,
                        onSetPhoneVisibility = onSetPhoneVisibility,
                        onSetCallVisibility = onSetCallVisibility,
                        onToggleNotifications = onToggleNotifications,
                        onToggleDarkTheme = onToggleDarkTheme,
                        onSelectWallpaper = onSelectWallpaper,
                        onSetFontScale = onSetFontScale,
                        onToggleScreenshotBlocked = onToggleScreenshotBlocked,
                        onSetAppPin = onSetAppPin,
                        onUnblockUser = onUnblockUser,
                        onClearCache = onClearCache,
                        onPreviewVoiceUi = onPreviewVoiceUi,
                        onLogout = onDisconnect
                    )
                }
            }
        }
    }

    if (showNewChatDialog) {
        NewChatByPhoneDialog(
            onDismiss = { showNewChatDialog = false },
            onStartChat = { phone ->
                showNewChatDialog = false
                onOpenChat(phone, phone)
            },
            onStartAudioCall = { phone ->
                showNewChatDialog = false
                onStartCall(OnlineUser(phone, phone), CallType.AUDIO)
            },
            onCreateRoom = { name, isChannel ->
                showNewChatDialog = false
                onCreateRoom(name, isChannel)
            }
        )
    }

    if (showAddContactDialog) {
        var newPhone by remember { mutableStateOf("+970") }
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddContactDialog = false },
            containerColor = colors.surface,
            title = { Text("إضافة جهة اتصال", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("الاسم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text("رقم الجوال مع المقدمة") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPhone.length >= 7) {
                            onAddContact(newPhone, newName)
                            showAddContactDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("إضافة وفحص", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddContactDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }

    threadOptionsTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { threadOptionsTarget = null },
            containerColor = colors.surface,
            title = { Text(target.peerName, color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        onToggleMuteChat(target.peerPhone)
                        threadOptionsTarget = null
                    }) {
                        Icon(Icons.Rounded.NotificationsOff, null, tint = colors.accent)
                        Spacer(Modifier.width(8.dp))
                        Text(if (target.isMuted) "إلغاء كتم الإشعارات" else "كتم إشعارات المحادثة", color = colors.textPrimary)
                    }
                    TextButton(onClick = {
                        onToggleArchiveChat(target.peerPhone)
                        threadOptionsTarget = null
                    }) {
                        Icon(Icons.Rounded.Archive, null, tint = WaslGold)
                        Spacer(Modifier.width(8.dp))
                        Text(if (target.isArchived) "إخراج من الأرشيف" else "نقل إلى الأرشيف", color = colors.textPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { threadOptionsTarget = null }) {
                    Text("إغلاق", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun TelegramPhoneLoginScreen(
    initialPhone: String,
    initialName: String,
    statusMessage: String?,
    onLogin: (phone: String, name: String) -> Unit,
    onPreviewVoiceUi: () -> Unit
) {
    var countryCode by remember { mutableStateOf("+970") }
    var phoneNumber by remember { mutableStateOf(initialPhone.removePrefix("+970")) }
    var fullName by remember { mutableStateOf(initialName) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E2C39), Color(0xFF091823), MidnightBg),
                    radius = 1200f
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(106.dp)
                            .clip(CircleShape)
                            .background(AccentCyan.copy(alpha = 0.12f))
                    )
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(AccentCyan, TgBlue, Color(0xFF0EA5E9))))
                            .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = "وَصل • Wasl",
                    color = TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "تواصل خاص ومكالمات مشفّرة من جهاز لجهاز (E2EE)",
                    color = TextSecondary,
                    fontSize = 13.sp
                )

                Spacer(Modifier.height(26.dp))

                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.92f)),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("الاسم الكامل") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = countryCode,
                                onValueChange = { countryCode = it },
                                label = { Text("المقدمة") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.width(100.dp)
                            )
                            OutlinedTextField(
                                value = phoneNumber,
                                onValueChange = { phoneNumber = it },
                                label = { Text("رقم الجوال") },
                                leadingIcon = { Icon(Icons.Rounded.Phone, null, tint = AccentCyan) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        statusMessage?.let { msg ->
                            Spacer(Modifier.height(10.dp))
                            Text(msg, color = RejectRed, fontSize = 12.sp)
                        }

                        Spacer(Modifier.height(18.dp))

                        Button(
                            onClick = {
                                val combined = if (phoneNumber.trim().startsWith("+")) {
                                    phoneNumber.trim()
                                } else {
                                    "${countryCode.trim()}${phoneNumber.trim().trimStart('0')}"
                                }
                                onLogin(combined, fullName)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TgBlue)
                        ) {
                            Text("متابعة والدخول الآمن", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.06f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = WaslGold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "ECDH P-256 + AES-256-GCM + DTLS-SRTP",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onPreviewVoiceUi,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AccentCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("معاينة شاشة المكالمة الصوتية", color = AccentCyan, fontSize = 13.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TelegramChatThreadRow(
    thread: ChatThread,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalWaslColors.current
    val timeText = remember(thread.lastTimestampMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(thread.lastTimestampMillis))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WaslAvatar(
            seed = thread.peerPhone,
            name = thread.peerName,
            size = 52.dp,
            avatarRef = thread.avatarBase64,
            isOnline = if (thread.isOnline) true else null,
            borderBg = colors.bg
        )

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = thread.peerName,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (thread.isMuted) {
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            Icons.Rounded.NotificationsOff,
                            contentDescription = "مكتوم",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(timeText, color = colors.textSecondary, fontSize = 11.sp)
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (thread.isTyping) "يكتب الآن..." else thread.lastMessage,
                    color = if (thread.isTyping) colors.accent else colors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (thread.unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${thread.unreadCount}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineUserCard(
    user: OnlineUser,
    onChat: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit
) {
    val colors = LocalWaslColors.current
    val statusText = remember(user.isOnline, user.inCall, user.lastSeenMillis) {
        when {
            user.inCall -> "في مكالمة حاليًا"
            user.isOnline -> "متصل الآن"
            user.lastSeenMillis > 0L -> {
                val fmt = SimpleDateFormat("HH:mm • dd/MM", Locale.getDefault())
                "آخر ظهور ${fmt.format(Date(user.lastSeenMillis))}"
            }
            else -> "غير متصل • مسجّل في وَصل"
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.card),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onChat)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                WaslAvatar(
                    seed = user.userId,
                    name = user.name,
                    size = 46.dp,
                    avatarRef = user.avatarBase64,
                    isOnline = user.isOnline,
                    borderBg = colors.card
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(user.name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        text = statusText,
                        color = when {
                            user.inCall -> WaslGold
                            user.isOnline -> AcceptGreen
                            else -> colors.textSecondary
                        },
                        fontSize = 12.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onChat,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(TgBlue.copy(alpha = 0.2f))
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "محادثة", tint = AccentCyan, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onAudioCall,
                    enabled = !user.inCall,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AcceptGreen.copy(alpha = 0.18f))
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "مكالمة صوتية", tint = AcceptGreen, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onVideoCall,
                    enabled = !user.inCall,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AccentCyan.copy(alpha = 0.18f))
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "مكالمة فيديو", tint = AccentCyan, modifier = Modifier.size(18.dp))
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
        CallDirection.OUTGOING -> Triple(Icons.AutoMirrored.Rounded.CallMade, AccentCyan, "صادرة")
        CallDirection.INCOMING -> Triple(Icons.AutoMirrored.Rounded.CallReceived, AcceptGreen, "واردة")
        CallDirection.MISSED -> Triple(Icons.AutoMirrored.Rounded.CallMissed, RejectRed, "فائتة")
        CallDirection.REJECTED -> Triple(Icons.AutoMirrored.Rounded.CallMissed, Color(0xFFFBBF24), "مرفوضة")
    }
    val formattedTime = remember(item.timestampMillis) {
        SimpleDateFormat("HH:mm • dd/MM", Locale.getDefault()).format(Date(item.timestampMillis))
    }
    val durationText = if (item.durationSeconds > 0) " • ${formatDuration(item.durationSeconds)}" else ""

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(dirColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(dirIcon, contentDescription = dirLabel, tint = dirColor, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(item.remoteUserName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "$dirLabel (${if (item.callType == CallType.VIDEO) "فيديو" else "صوت"})$durationText",
                        color = dirColor,
                        fontSize = 12.sp
                    )
                    Text(formattedTime, color = TextSecondary, fontSize = 11.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onAudioRedial,
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(AcceptGreen.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "اتصال صوتي", tint = AcceptGreen, modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = onVideoRedial,
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(AccentCyan.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "اتصال فيديو", tint = AccentCyan, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

@Composable
private fun TelegramSettingsTab(
    state: CallUiState,
    onToggleDarkTheme: () -> Unit,
    onSelectWallpaper: (ChatWallpaper) -> Unit,
    onToggleScreenshotBlocked: () -> Unit,
    onSetAppPin: (String?) -> Unit,
    onUnblockUser: (String) -> Unit,
    onPickProfilePhoto: () -> Unit,
    onSelectActivePhoto: (String) -> Unit,
    onDeleteProfilePhoto: (String) -> Unit,
    onUpdateProfileInfo: (name: String, username: String, bio: String) -> Unit,
    onSetPhotoVisibility: (PrivacyVisibility) -> Unit,
    onSetLastSeenVisibility: (PrivacyVisibility) -> Unit,
    onSetPhoneVisibility: (PrivacyVisibility) -> Unit,
    onSetCallVisibility: (PrivacyVisibility) -> Unit,
    onToggleNotifications: () -> Unit,
    onSetFontScale: (Float) -> Unit,
    onClearCache: () -> Unit,
    onPreviewVoiceUi: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = LocalWaslColors.current
    var showPinDialog by remember { mutableStateOf(false) }
    var pinDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Profile Hero Card with Gradient Banner
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        if (colors.isDark) listOf(Color(0xFF0E3440), Color(0xFF102438))
                        else listOf(Color(0xFF0D9488), Color(0xFF0284C7))
                    )
                )
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WaslAvatar(
                    seed = state.localUserId,
                    name = state.localUserName,
                    size = 62.dp,
                    isOnline = state.isSocketConnected,
                    borderBg = Color(0xFF0E3440)
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(state.localUserName, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(state.localUserId, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "🔑 مفتاح العتاد نشط (AndroidKeyStore)",
                            color = WaslGold,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // Appearance Card (Theme + Wallpapers)
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("المظهر والتخصيص", color = colors.accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الوضع الليلي (Dark Mode)", color = colors.textPrimary, fontSize = 14.sp)
                    Switch(checked = state.isDarkTheme, onCheckedChange = { onToggleDarkTheme() })
                }
                Text("خلفية المحادثات", color = colors.textSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ChatWallpaper.entries.forEach { wp ->
                        FilterChip(
                            selected = state.chatWallpaper == wp,
                            onClick = { onSelectWallpaper(wp) },
                            label = { Text(wp.labelAr, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        // Security & Privacy Controls Card
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الأمان والخصوصية (وَصل E2EE)", color = colors.accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                SettingsStatusRow("تشفير الجهازين", "ECDH P-256 + AES-256-GCM", true)
                SettingsStatusRow("تشفير المكالمات", "DTLS-SRTP + رمز أمان SAS", true)
                SettingsStatusRow("العمل في الخلفية", if (state.isBackgroundServiceRunning) "نشط 24/7" else "متوقف", state.isBackgroundServiceRunning)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("منع لقطات الشاشة (FLAG_SECURE)", color = colors.textPrimary, fontSize = 13.sp)
                    Switch(checked = state.isScreenshotBlocked, onCheckedChange = { onToggleScreenshotBlocked() })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("قفل التطبيق برمز أمان (PIN)", color = colors.textPrimary, fontSize = 13.sp)
                        Text(
                            text = if (state.isAppLockEnabled) "مفعّل (4 أرقام)" else "غير مفعّل",
                            color = if (state.isAppLockEnabled) AcceptGreen else colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    TextButton(onClick = {
                        if (state.isAppLockEnabled) {
                            onSetAppPin(null)
                        } else {
                            pinDraft = ""
                            showPinDialog = true
                        }
                    }) {
                        Text(
                            text = if (state.isAppLockEnabled) "إلغاء القفل" else "تعيين رمز",
                            color = if (state.isAppLockEnabled) RejectRed else colors.accent
                        )
                    }
                }

                if (state.blockedPhones.isNotEmpty()) {
                    HorizontalDivider(color = colors.divider)
                    Text("الأرقام المحظورة (${state.blockedPhones.size})", color = RejectRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    state.blockedPhones.forEach { phone ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(phone, color = colors.textPrimary, fontSize = 13.sp)
                            TextButton(onClick = { onUnblockUser(phone) }) {
                                Text("إلغاء الحظر", color = colors.accent, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onPreviewVoiceUi,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colors.accent)
            Spacer(Modifier.width(8.dp))
            Text("معاينة شاشة المكالمة الصوتية", color = colors.accent)
        }

        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RejectRed.copy(alpha = 0.18f))
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = RejectRed)
            Spacer(Modifier.width(8.dp))
            Text("تسجيل الخروج", color = RejectRed, fontWeight = FontWeight.Bold)
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = colors.surface,
            title = { Text("تعيين رمز قفل (4 أرقام)", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinDraft = it },
                    label = { Text("أدخل 4 أرقام") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinDraft.length == 4) {
                            onSetAppPin(pinDraft)
                            showPinDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("حفظ القفل", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsStatusRow(label: String, value: String, active: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextPrimary, fontSize = 13.sp)
        Text(
            text = value,
            color = if (active) AcceptGreen else TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun WaslRoomRow(room: ChatRoom, onClick: () -> Unit) {
    val colors = LocalWaslColors.current
    val lastText = room.messages.lastOrNull()?.let { m ->
        if (!m.pollQuestion.isNullOrBlank()) "📊 ${m.pollQuestion}" else "${m.senderName}: ${m.text}"
    } ?: if (room.isChannel) "قناة بث جديدة" else "مجموعة جديدة"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(if (room.isChannel) WaslGold else colors.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (room.isChannel) Icons.Rounded.Campaign else Icons.Rounded.Groups,
                contentDescription = null,
                tint = Color.White
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(room.name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(
                    text = if (room.isChannel) "قناة" else "مجموعة",
                    color = if (room.isChannel) WaslGold else colors.accent,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(lastText, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NewChatByPhoneDialog(
    onDismiss: () -> Unit,
    onStartChat: (String) -> Unit,
    onStartAudioCall: (String) -> Unit,
    onCreateRoom: (name: String, isChannel: Boolean) -> Unit
) {
    val colors = LocalWaslColors.current
    var mode by remember { mutableStateOf(0) } // 0 = direct phone, 1 = group, 2 = channel
    var targetPhone by remember { mutableStateOf("+970") }
    var roomName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text("جديد في وَصل", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("محادثة", fontSize = 11.sp) })
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("مجموعة", fontSize = 11.sp) })
                    FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("قناة", fontSize = 11.sp) })
                }
                if (mode == 0) {
                    OutlinedTextField(
                        value = targetPhone,
                        onValueChange = { targetPhone = it },
                        label = { Text("رقم الجوال مع المقدمة") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it },
                        label = { Text(if (mode == 2) "اسم قناة البث" else "اسم المجموعة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (mode == 0) {
                        if (targetPhone.length >= 7) onStartChat(targetPhone)
                    } else {
                        if (roomName.trim().isNotEmpty()) onCreateRoom(roomName.trim(), mode == 2)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text(if (mode == 0) "بدء المحادثة" else "إنشاء", color = Color.White)
            }
        },
        dismissButton = {
            if (mode == 0) {
                TextButton(onClick = { if (targetPhone.length >= 7) onStartAudioCall(targetPhone) }) {
                    Text("اتصال صوتي", color = AcceptGreen)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        }
    )
}

@Composable
private fun EmptyStateBox(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun tgNavItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = AccentCyan,
    selectedTextColor = AccentCyan,
    unselectedIconColor = TextSecondary,
    unselectedTextColor = TextSecondary,
    indicatorColor = TgBlue.copy(alpha = 0.2f)
)
