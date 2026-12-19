package com.example.webrtccall.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.AppTab
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallPhase
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.CallUiState
import com.example.webrtccall.model.ChatFolder
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.ChatThread
import com.example.webrtccall.model.ChatWallpaper
import com.example.webrtccall.model.InternetStatus
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.model.PrivacyVisibility
import com.example.webrtccall.model.SearchCategory
import com.example.webrtccall.model.StoryItem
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
    onLoginWithPhone: (phone: String, name: String, recoveryKey: String?) -> Unit,
    onRespondDeviceApproval: (requestId: String, approved: Boolean) -> Unit = { _, _ -> },
    onRegenerateRecoveryKey: () -> Unit = {},
    onRestoreActiveCall: () -> Unit = {},
    onToggleActiveCallMute: () -> Unit = {},
    onEndActiveCall: () -> Unit = {},
    onDisconnect: () -> Unit,
    onSelectTab: (AppTab) -> Unit,
    onSelectFolder: (ChatFolder) -> Unit,
    onSelectCustomFolder: (String?) -> Unit = {},
    onCreateCustomFolder: (String) -> Unit = {},
    onAssignChatToCustomFolder: (folderId: String, peerPhone: String) -> Unit = { _, _ -> },
    onToggleHiddenVaultChat: (String) -> Unit = {},
    onRequestToggleVaultUnlock: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onOpenChat: (peerPhone: String, peerName: String) -> Unit,
    onOpenRoom: (roomId: String) -> Unit,
    onCreateRoom: (name: String, isChannel: Boolean) -> Unit,
    onJoinRoomByCode: (String) -> Unit = {},
    onTogglePinChat: (String) -> Unit = {},
    onToggleArchiveChat: (String) -> Unit,
    onToggleMuteChat: (String) -> Unit,
    onPublishTextStory: (caption: String, bgColorIndex: Int, privacy: String, durationHours: Int) -> Unit = { _, _, _, _ -> },
    onPickImageStory: () -> Unit = {},
    onPickImageStoryWithMeta: (caption: String, privacy: String, durationHours: Int) -> Unit = { _, _, _ -> onPickImageStory() },
    onMarkStoryViewed: (StoryItem) -> Unit = {},
    onReplyToStory: (StoryItem, String) -> Unit = { _, _ -> },
    onDeleteStory: (String) -> Unit = {},
    onSelectSearchCategory: (SearchCategory) -> Unit = {},
    onSwitchAccount: (phone: String, name: String) -> Unit = { _, _ -> },
    onAddAccount: (phone: String, name: String) -> Unit = { _, _ -> },
    onSetBubbleCornerDp: (Int) -> Unit = {},
    onSetAutoLockMinutes: (Int) -> Unit = {},
    onSetAutoCacheDays: (Int) -> Unit = {},
    onTogglePowerSaving: () -> Unit = {},
    onAddPrivacyException: (phone: String, allow: Boolean) -> Unit = { _, _ -> },
    onRemovePrivacyException: (phone: String, allow: Boolean) -> Unit = { _, _ -> },
    onRequestBatteryExemption: () -> Unit = {},
    onOpenSavedMessages: () -> Unit,
    onSyncDeviceContacts: () -> Unit,
    onAddContact: (phone: String, name: String) -> Unit,
    onLookupUsername: (username: String) -> Unit = {},
    onToggleFavoriteContact: (phone: String) -> Unit = {},
    onRenameContact: (phone: String, newName: String) -> Unit = { _, _ -> },
    onDeleteContact: (phone: String) -> Unit = {},
    onInviteContact: (phone: String, name: String) -> Unit = { _, _ -> },
    onStartCall: (OnlineUser, CallType) -> Unit,
    onCallFromHistory: (CallHistoryItem, CallType) -> Unit,
    onClearHistory: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    onSelectWallpaper: (ChatWallpaper) -> Unit,
    onToggleScreenshotBlocked: () -> Unit,
    onSetAppPin: (String?) -> Unit,
    onLockAppNow: () -> Boolean = { false },
    onSetPinAndLock: (String) -> Unit = {},
    onUnblockUser: (String) -> Unit,
    onPickProfilePhoto: () -> Unit,
    onSelectActivePhoto: (String) -> Unit,
    onDeleteProfilePhoto: (String) -> Unit,
    onUpdateProfileInfo: (name: String, username: String, bio: String) -> Unit,
    onChangePhoneNumber: (String) -> Boolean,
    onSetPhotoVisibility: (PrivacyVisibility) -> Unit,
    onSetLastSeenVisibility: (PrivacyVisibility) -> Unit,
    onSetPhoneVisibility: (PrivacyVisibility) -> Unit,
    onSetCallVisibility: (PrivacyVisibility) -> Unit,
    onToggleNotifications: () -> Unit,
    onSetFontScale: (Float) -> Unit,
    onRefreshStorageStats: () -> Unit,
    onClearCache: () -> Unit,
    onClearLocalMedia: () -> Unit,
    onForceReconnectSync: () -> Unit,
    onDismissStatus: () -> Unit,
    onRequestExportBackup: (String) -> Unit = {},
    onRequestImportBackup: (String) -> Unit = {},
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
    var showAddStoryDialog by remember { mutableStateOf(false) }
    var showStarredDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showQuickLockSetupDialog by remember { mutableStateOf(false) }
    var quickLockPinDraft by remember { mutableStateOf("") }
    var callFilterMissedOnly by remember { mutableStateOf(false) }
    var lastSwipedArchivedPhone by remember { mutableStateOf<Pair<String, String>?>(null) }
    var viewingStoryList by remember { mutableStateOf<List<StoryItem>>(emptyList()) }

    BackHandler(enabled = isSearchVisible || state.activeTab != AppTab.CHATS) {
        when {
            isSearchVisible -> {
                isSearchVisible = false
                onSearchQueryChange("")
            }
            state.activeTab != AppTab.CHATS -> onSelectTab(AppTab.CHATS)
        }
    }
    var viewingStoryStartIndex by remember { mutableIntStateOf(0) }
    var seenStoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var threadOptionsTarget by remember { mutableStateOf<ChatThread?>(null) }
    var contactOptionsTarget by remember { mutableStateOf<OnlineUser?>(null) }

    val filteredUsers = remember(state.onlineUsers, state.searchQuery) {
        val q = state.searchQuery.trim()
        if (q.isEmpty()) state.onlineUsers
        else state.onlineUsers.filter {
            it.name.contains(q, ignoreCase = true) || it.userId.contains(q, ignoreCase = true)
        }
    }

    val filteredThreads = remember(
        state.chatThreads, state.searchQuery, state.activeFolder, state.activeCustomFolderId, state.customFolders, state.isVaultUnlocked
    ) {
        val q = state.searchQuery.trim()
        val activeCustom = state.customFolders.firstOrNull { it.id == state.activeCustomFolderId }
        state.chatThreads.filter { t ->
            val vaultMatch = if (state.isVaultUnlocked) t.isHiddenVault else !t.isHiddenVault
            val matchesQuery = q.isEmpty() ||
                t.peerName.contains(q, ignoreCase = true) ||
                t.peerPhone.contains(q, ignoreCase = true) ||
                t.lastMessage.contains(q, ignoreCase = true)
            val matchesFolder = when {
                state.isVaultUnlocked -> true
                activeCustom != null -> t.peerPhone in activeCustom.peerPhones
                state.activeFolder == ChatFolder.ALL -> !t.isArchived
                state.activeFolder == ChatFolder.PERSONAL -> !t.isArchived
                state.activeFolder == ChatFolder.GROUPS -> false
                state.activeFolder == ChatFolder.UNREAD -> !t.isArchived && t.unreadCount > 0
                state.activeFolder == ChatFolder.ARCHIVED -> t.isArchived
                else -> true
            }
            vaultMatch && matchesQuery && matchesFolder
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
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // One-Tap App Lock Button (visible across all tabs — Telegram style!)
                            Surface(
                                shape = CircleShape,
                                color = if (state.isAppLockEnabled) WaslGold.copy(alpha = 0.16f) else colors.card,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 1.dp,
                                        color = if (state.isAppLockEnabled) WaslGold.copy(alpha = 0.45f) else colors.divider,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        if (state.isAppLockEnabled) {
                                            onLockAppNow()
                                        } else {
                                            quickLockPinDraft = ""
                                            showQuickLockSetupDialog = true
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (state.isAppLockEnabled) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = if (state.isAppLockEnabled) "قفل التطبيق الآن" else "تفعيل قفل التطبيق",
                                        tint = if (state.isAppLockEnabled) WaslGold else colors.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            if (state.activeTab == AppTab.CHATS) {
                                IconButton(
                                    onClick = onRequestToggleVaultUnlock,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.isVaultUnlocked) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = "الخزنة السرية",
                                        tint = if (state.isVaultUnlocked) colors.accent else colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (state.activeTab == AppTab.CHATS || state.activeTab == AppTab.CONTACTS) {
                                IconButton(
                                    onClick = {
                                        isSearchVisible = !isSearchVisible
                                        if (!isSearchVisible) onSearchQueryChange("")
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSearchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = "بحث",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isSearchVisible) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("ابحث بالاسم أو رقم الجوال أو الرسائل...", color = colors.textSecondary, fontSize = 13.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (state.activeTab == AppTab.CHATS) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SearchCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = state.searchCategory == cat,
                                        onClick = { onSelectSearchCategory(cat) },
                                        label = { Text(cat.labelAr, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            ConnectivityStatusBanner(status = state.internetStatus, pingMs = state.serverPingMs)
            val hasMinimizedCall = state.isCallMinimized &&
                state.phase != CallPhase.IDLE && state.phase != CallPhase.ENDED
            if (hasMinimizedCall) {
                Surface(
                    color = AcceptGreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRestoreActiveCall)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Call, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            val mins = state.elapsedSeconds / 60
                            val secs = state.elapsedSeconds % 60
                            Text(
                                text = "مكالمة جارية • ${state.remoteUserName} (${String.format("%02d:%02d", mins, secs)}) — اضغط للعودة",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onToggleActiveCallMute, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    imageVector = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    contentDescription = "كتم الصوت",
                                    tint = if (state.isMuted) WaslGold else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onEndActiveCall, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.CallEnd, contentDescription = "إنهاء", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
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
            val totalUnread = remember(state.chatThreads) {
                state.chatThreads.sumOf { if (!it.isArchived && !it.isHiddenVault) it.unreadCount else 0 }
            }
            val missedCalls = remember(state.callHistory, state.lastSeenCallsTabMillis, state.activeTab) {
                if (state.activeTab == AppTab.CALLS) 0
                else state.callHistory.count {
                    it.direction == CallDirection.MISSED && it.timestampMillis > state.lastSeenCallsTabMillis
                }
            }
            Surface(
                color = colors.surface,
                shadowElevation = 12.dp,
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                modifier = Modifier.border(
                    width = 0.6.dp,
                    color = colors.divider,
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                )
            ) {
                NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.CHATS,
                        onClick = { onSelectTab(AppTab.CHATS) },
                        icon = {
                            Box {
                                Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null)
                                if (totalUnread > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .clip(CircleShape)
                                            .background(colors.primary)
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (totalUnread > 99) "99+" else "$totalUnread",
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        },
                        label = { Text("المحادثات", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        colors = tgNavItemColors()
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.CALLS,
                        onClick = { onSelectTab(AppTab.CALLS) },
                        icon = {
                            Box {
                                Icon(Icons.Rounded.Call, contentDescription = null)
                                if (missedCalls > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(RejectRed)
                                    )
                                }
                            }
                        },
                        label = { Text("المكالمات", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        colors = tgNavItemColors()
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.CONTACTS,
                        onClick = { onSelectTab(AppTab.CONTACTS) },
                        icon = { Icon(Icons.Rounded.People, contentDescription = null) },
                        label = { Text("المتصلون", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        colors = tgNavItemColors()
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.SETTINGS,
                        onClick = { onSelectTab(AppTab.SETTINGS) },
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        label = { Text("الإعدادات", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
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
            Crossfade(
                targetState = state.activeTab,
                animationSpec = tween(220),
                label = "home_tab_transition"
            ) { currentTab ->
            when (currentTab) {
                AppTab.CHATS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Telegram-Style Stories Strip (Grouped by Author + Unseen Glowing Rings)
                        val storiesByAuthor = remember(state.stories) {
                            state.stories.groupBy { it.userId }.values.toList()
                        }
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "add_story") {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(66.dp).clickable { showAddStoryDialog = true }
                                ) {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        Box(
                                            modifier = Modifier
                                                .size(58.dp)
                                                .clip(CircleShape)
                                                .border(2.dp, colors.primary.copy(alpha = 0.45f), CircleShape)
                                                .padding(3.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            WaslAvatar(
                                                seed = state.localUserId,
                                                name = state.localUserName,
                                                size = 50.dp,
                                                avatarRef = state.profilePhotos.firstOrNull { it.id == state.activeProfilePhotoId }?.storedRef,
                                                borderBg = colors.bg
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(21.dp)
                                                .clip(CircleShape)
                                                .background(colors.primary)
                                                .border(2.dp, colors.bg, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "إضافة قصة", tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("قصتي", color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                }
                            }
                            items(storiesByAuthor, key = { it.first().userId }) { authorStories ->
                                val latest = authorStories.first()
                                val allSeen = authorStories.all { it.id in seenStoryIds }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(66.dp).clickable {
                                        viewingStoryList = authorStories
                                        viewingStoryStartIndex = 0
                                    }
                                ) {
                                    Box(contentAlignment = Alignment.TopEnd) {
                                        Box(
                                            modifier = Modifier
                                                .size(58.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    width = if (allSeen) 1.5.dp else 2.5.dp,
                                                    brush = if (allSeen) {
                                                        Brush.linearGradient(listOf(colors.divider, colors.textSecondary.copy(alpha = 0.4f)))
                                                    } else {
                                                        Brush.linearGradient(listOf(AcceptGreen, AccentCyan, WaslGold))
                                                    },
                                                    shape = CircleShape
                                                )
                                                .padding(3.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            WaslAvatar(
                                                seed = latest.userId,
                                                name = latest.userName,
                                                size = 50.dp,
                                                avatarRef = latest.imageBase64,
                                                borderBg = colors.bg
                                            )
                                        }
                                        if (authorStories.size > 1) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(colors.primary)
                                                    .border(1.5.dp, colors.bg, CircleShape)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            ) {
                                                Text("${authorStories.size}", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (latest.userId == state.localUserId) "قصصي" else latest.userName,
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = if (allSeen) FontWeight.Normal else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Chat Folders Bar (Default + User Custom Folders + New Folder button)
                        if (state.isVaultUnlocked) {
                            Surface(color = WaslGold.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "🔐 الخزنة السرية مفتوحة — تعرض المحادثات المخفية فقط (اضغط القفل للإغلاق)",
                                    color = WaslGold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChatFolder.entries.forEach { folder ->
                                    FilterChip(
                                        selected = state.activeCustomFolderId == null && state.activeFolder == folder,
                                        onClick = {
                                            onSelectCustomFolder(null)
                                            onSelectFolder(folder)
                                        },
                                        label = { Text(folder.labelAr, fontSize = 12.sp) }
                                    )
                                }
                                state.customFolders.forEach { cf ->
                                    FilterChip(
                                        selected = state.activeCustomFolderId == cf.id,
                                        onClick = { onSelectCustomFolder(cf.id) },
                                        label = { Text("📁 ${cf.name}", fontSize = 12.sp) }
                                    )
                                }
                                FilterChip(
                                    selected = false,
                                    onClick = { showCreateFolderDialog = true },
                                    label = { Text("+ مجلد", fontSize = 12.sp, color = colors.accent) }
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
                                if (state.starredMessages.isNotEmpty()) {
                                    item(key = "starred_messages") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showStarredDialog = true }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape)
                                                    .background(WaslGold.copy(alpha = 0.2f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.Star, contentDescription = null, tint = WaslGold)
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text("الرسائل المميزة بنجمة", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                                Text("${state.starredMessages.size} رسالة محفوظة للرجوع السريع", color = colors.textSecondary, fontSize = 12.sp)
                                            }
                                        }
                                        HorizontalDivider(color = colors.divider, thickness = 0.8.dp)
                                    }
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
                                    onLongClick = { threadOptionsTarget = thread },
                                    onSwipePin = { onTogglePinChat(thread.peerPhone) },
                                    onSwipeArchive = {
                                        onToggleArchiveChat(thread.peerPhone)
                                        lastSwipedArchivedPhone = thread.peerPhone to thread.peerName
                                    }
                                )
                                HorizontalDivider(color = colors.divider, thickness = 0.8.dp)
                            }

                            if (filteredThreads.isEmpty() && filteredRooms.isEmpty()) {
                                if (state.internetStatus == InternetStatus.CONNECTING) {
                                    items(5, key = { "skel_$it" }) {
                                        SkeletonChatRow()
                                        HorizontalDivider(color = colors.divider, thickness = 0.6.dp)
                                    }
                                } else {
                                    item {
                                        EmptyStateBox(
                                            icon = Icons.AutoMirrored.Rounded.Chat,
                                            title = "لا توجد محادثات في هذا المجلد",
                                            subtitle = "ابدأ محادثة مشفّرة من جهاز لجهاز أو أنشئ مجموعة أو قناة بث بضغطة واحدة.",
                                            actionLabel = "بدء محادثة جديدة",
                                            onAction = { showNewChatDialog = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AppTab.CALLS -> {
                    val displayedCalls = remember(state.callHistory, callFilterMissedOnly) {
                        if (callFilterMissedOnly) state.callHistory.filter { it.direction == CallDirection.MISSED }
                        else state.callHistory
                    }
                    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !callFilterMissedOnly,
                                    onClick = { callFilterMissedOnly = false },
                                    label = { Text("الكل", fontSize = 12.sp) }
                                )
                                FilterChip(
                                    selected = callFilterMissedOnly,
                                    onClick = { callFilterMissedOnly = true },
                                    label = { Text("الفائتة فقط", fontSize = 12.sp) }
                                )
                            }
                            if (state.callHistory.isNotEmpty()) {
                                TextButton(onClick = onClearHistory) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = RejectRed, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("مسح السجل", color = RejectRed, fontSize = 13.sp)
                                }
                            }
                        }
                        if (displayedCalls.isEmpty()) {
                            EmptyStateBox(
                                icon = Icons.Rounded.Call,
                                title = if (callFilterMissedOnly) "لا توجد مكالمات فائتة" else "سجل المكالمات فارغ",
                                subtitle = "ستظهر هنا جميع مكالماتك الصوتية والفيديو المشفّرة (DTLS-SRTP) الصادرة والواردة والفائتة.",
                                actionLabel = "تصفح المتصلين",
                                onAction = { onSelectTab(AppTab.CONTACTS) }
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(displayedCalls, key = { "${it.id}_${it.timestampMillis}" }) { item ->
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
                    val favoriteList = remember(filteredUsers, state.favoriteContacts) {
                        filteredUsers.filter { u -> state.favoriteContacts.any { CallStorage.phonesMatch(it, u.userId) } }
                    }
                    val onlineContacts = remember(filteredUsers) { filteredUsers.filter { it.isOnline } }
                    val offlineContacts = remember(filteredUsers) { filteredUsers.filter { !it.isOnline } }
                    val filteredUnjoined = remember(state.savedUnjoinedContacts, state.searchQuery) {
                        val q = state.searchQuery.trim()
                        if (q.isEmpty()) state.savedUnjoinedContacts
                        else state.savedUnjoinedContacts.filter {
                            it.name.contains(q, ignoreCase = true) || it.userId.contains(q, ignoreCase = true)
                        }
                    }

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
                                    enabled = !state.isSyncingContacts,
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    if (state.isSyncingContacts) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.accent
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("جارٍ المزامنة...", color = colors.accent, fontSize = 12.sp, maxLines = 1)
                                    } else {
                                        Icon(Icons.Rounded.Contacts, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("مزامنة المنضمين", color = colors.accent, fontSize = 12.sp, maxLines = 1)
                                    }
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

                        if (!state.statusMessage.isNullOrBlank()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.primary.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = state.statusMessage,
                                            color = colors.accent,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = onDismissStatus, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        if (state.syncedPhonebookCount > 0 || filteredUnjoined.isNotEmpty()) {
                            item {
                                Text(
                                    text = "المنضمون إلى وَصل: ${filteredUsers.size} • غير منضمين بعد: ${filteredUnjoined.size}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (favoriteList.isNotEmpty()) {
                            item {
                                Text("المفضلة ⭐ (${favoriteList.size})", color = WaslGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            items(favoriteList, key = { "fav_${it.userId}" }) { user ->
                                OnlineUserCard(
                                    user = user,
                                    isFavorite = true,
                                    onChat = { onOpenChat(user.userId, user.name) },
                                    onLongPress = { contactOptionsTarget = user },
                                    onAudioCall = { onStartCall(user, CallType.AUDIO) },
                                    onVideoCall = { onStartCall(user, CallType.VIDEO) }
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
                                    isFavorite = state.favoriteContacts.any { CallStorage.phonesMatch(it, user.userId) },
                                    onChat = { onOpenChat(user.userId, user.name) },
                                    onLongPress = { contactOptionsTarget = user },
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
                                    isFavorite = state.favoriteContacts.any { CallStorage.phonesMatch(it, user.userId) },
                                    onChat = { onOpenChat(user.userId, user.name) },
                                    onLongPress = { contactOptionsTarget = user },
                                    onAudioCall = { onStartCall(user, CallType.AUDIO) },
                                    onVideoCall = { onStartCall(user, CallType.VIDEO) }
                                )
                            }
                        }

                        if (filteredUnjoined.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "جهات اتصال محفوظة غير منضمة بعد (${filteredUnjoined.size})",
                                    color = WaslGold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            items(filteredUnjoined.take(40), key = { "unjoined_${it.userId}" }) { contact ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = colors.card.copy(alpha = 0.72f)),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            WaslAvatar(
                                                seed = contact.userId,
                                                name = contact.name,
                                                size = 42.dp,
                                                borderBg = colors.card
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text(contact.name, color = colors.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${contact.userId} • غير مسجّل بعد", color = colors.textSecondary, fontSize = 11.sp)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { onInviteContact(contact.userId, contact.name) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Text("دعوة", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }

                        if (!state.isSocketConnected && filteredUsers.isEmpty() && filteredUnjoined.isEmpty()) {
                            items(4, key = { "skeleton_$it" }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.surface.copy(alpha = 0.65f))
                                )
                            }
                        } else if (filteredUsers.isEmpty() && filteredUnjoined.isEmpty()) {
                            item {
                                EmptyStateBox(
                                    icon = Icons.Rounded.People,
                                    title = "لا توجد جهات اتصال مزامنة بعد",
                                    subtitle = "خصوصيتك محمية: لا يظهر الغرباء أبدًا. اضغط «مزامنة المنضمين الآن» لقراءة دفتر هاتفك وفحص معارفك المسجلين في وَصل.",
                                    actionLabel = "مزامنة المنضمين الآن",
                                    onAction = onSyncDeviceContacts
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
                        onChangePhoneNumber = onChangePhoneNumber,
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
                        onRefreshStorageStats = onRefreshStorageStats,
                        onClearCache = onClearCache,
                        onClearLocalMedia = onClearLocalMedia,
                        onClearCallHistory = onClearHistory,
                        onForceReconnectSync = onForceReconnectSync,
                        onDismissStatus = onDismissStatus,
                        onRequestExportBackup = onRequestExportBackup,
                        onRequestImportBackup = onRequestImportBackup,
                        onSwitchAccount = onSwitchAccount,
                        onAddAccount = onAddAccount,
                        onSetBubbleCornerDp = onSetBubbleCornerDp,
                        onSetAutoLockMinutes = onSetAutoLockMinutes,
                        onSetAutoCacheDays = onSetAutoCacheDays,
                        onTogglePowerSaving = onTogglePowerSaving,
                        onAddPrivacyException = onAddPrivacyException,
                        onRemovePrivacyException = onRemovePrivacyException,
                        onRequestBatteryExemption = onRequestBatteryExemption,
                        onRegenerateRecoveryKey = onRegenerateRecoveryKey,
                        onQuickLockApp = {
                            if (state.isAppLockEnabled) {
                                onLockAppNow()
                            } else {
                                quickLockPinDraft = ""
                                showQuickLockSetupDialog = true
                            }
                        },
                        onPreviewVoiceUi = onPreviewVoiceUi,
                        onLogout = onDisconnect
                    )
                }
            }
            }

            // Floating Undo Banner after Swipe-to-Archive
            lastSwipedArchivedPhone?.let { (archivedPhone, archivedName) ->
                LaunchedEffect(archivedPhone) {
                    delay(4500L)
                    if (lastSwipedArchivedPhone?.first == archivedPhone) {
                        lastSwipedArchivedPhone = null
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .fillMaxWidth()
                        .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "تمت أرشفة محادثة $archivedName",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            onToggleArchiveChat(archivedPhone)
                            lastSwipedArchivedPhone = null
                        }) {
                            Text("تراجع", color = WaslGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    state.pendingDeviceLoginRequest?.let { req ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = colors.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, null, tint = RejectRed, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("🚨 محاولة دخول من جهاز جديد!", color = RejectRed, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "يحاول «${req.deviceLabel}» تسجيل الدخول باستخدام رقمك (${req.userId}).",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "إذا لم تكن أنت من يحاول الدخول من جهاز آخر، اضغط «رفض وحظر» فورًا لحماية حسابك.",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onRespondDeviceApproval(req.requestId, true) },
                    colors = ButtonDefaults.buttonColors(containerColor = AcceptGreen)
                ) {
                    Text("نعم، هذا أنا (موافقة)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Button(
                    onClick = { onRespondDeviceApproval(req.requestId, false) },
                    colors = ButtonDefaults.buttonColors(containerColor = RejectRed)
                ) {
                    Text("رفض وحظر 🛡️", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showQuickLockSetupDialog) {
        AlertDialog(
            onDismissRequest = { showQuickLockSetupDialog = false },
            containerColor = colors.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(WaslGold.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = WaslGold, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("قفل التطبيق السريع", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "اختر رمز أمان من 4 أرقام لقفل تطبيق «وَصل» فورًا بضغطة واحدة من الشريط العلوي (مع دعم فتح البصمة).",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = quickLockPinDraft,
                        onValueChange = { input ->
                            if (input.length <= 4 && input.all { it.isDigit() }) {
                                quickLockPinDraft = input
                            }
                        },
                        label = { Text("رمز القفل (4 أرقام)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (quickLockPinDraft.length == 4) {
                            val pin = quickLockPinDraft
                            showQuickLockSetupDialog = false
                            quickLockPinDraft = ""
                            onSetPinAndLock(pin)
                        }
                    },
                    enabled = quickLockPinDraft.length == 4,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("تفعيل وقفل الآن", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickLockSetupDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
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
            },
            onJoinByCode = { code ->
                showNewChatDialog = false
                onJoinRoomByCode(code)
            }
        )
    }

    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            containerColor = colors.surface,
            title = { Text("إنشاء مجلد محادثات مخصص", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { if (it.length <= 20) folderName = it },
                    label = { Text("اسم المجلد (مثال: العمل، العائلة)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (folderName.trim().isNotEmpty()) {
                            onCreateCustomFolder(folderName.trim())
                            showCreateFolderDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("إنشاء", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("إلغاء", color = colors.textSecondary) }
            }
        )
    }

    if (showStarredDialog) {
        AlertDialog(
            onDismissRequest = { showStarredDialog = false },
            containerColor = colors.surface,
            title = { Text("الرسائل المميزة بنجمة ⭐", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.starredMessages, key = { it.id }) { m ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.bg,
                            modifier = Modifier.fillMaxWidth().clickable {
                                showStarredDialog = false
                                onOpenChat(m.peerPhone, m.peerName)
                            }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(m.peerName, color = WaslGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(2.dp))
                                Text(m.text, color = colors.textPrimary, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStarredDialog = false }) { Text("إغلاق", color = colors.accent) }
            }
        )
    }

    if (showAddStoryDialog) {
        var storyCaption by remember { mutableStateOf("") }
        var selectedBgIndex by remember { mutableIntStateOf(0) }
        var selectedPrivacy by remember { mutableStateOf("contacts") }
        var selectedHours by remember { mutableIntStateOf(24) }
        val bgGradients = remember { telegramStoryGradients() }

        AlertDialog(
            onDismissRequest = { showAddStoryDialog = false },
            containerColor = colors.surface,
            title = { Text("إنشاء قصة جديدة ✨", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Live Telegram-Style Gradient Preview Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(118.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(bgGradients[selectedBgIndex % bgGradients.size]))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = storyCaption.ifBlank { "اكتب نص قصتك هنا لتظهر بهذا الشكل..." },
                            color = Color.White.copy(alpha = if (storyCaption.isBlank()) 0.7f else 1f),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Gradient Color Swatches
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        bgGradients.forEachIndexed { idx, pair ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(pair))
                                    .border(
                                        width = if (selectedBgIndex == idx) 2.5.dp else 1.dp,
                                        color = if (selectedBgIndex == idx) Color.White else Color.White.copy(alpha = 0.3f),
                                        shape = CircleShape
                                    )
                                    .clickable { selectedBgIndex = idx }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = storyCaption,
                        onValueChange = { if (it.length <= 200) storyCaption = it },
                        label = { Text("نص القصة (${storyCaption.length}/200)") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Privacy Selector (Like Telegram)
                    Text("من يمكنه مشاهدة القصة؟", color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("contacts" to "جهات اتصالي", "everyone" to "الجميع", "favorites" to "المفضلون").forEach { (key, lbl) ->
                            FilterChip(
                                selected = selectedPrivacy == key,
                                onClick = { selectedPrivacy = key },
                                label = { Text(lbl, fontSize = 11.sp) }
                            )
                        }
                    }

                    // Duration Selector (6h / 12h / 24h / 48h)
                    Text("مدة بقاء القصة", color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(6, 12, 24, 48).forEach { hrs ->
                            FilterChip(
                                selected = selectedHours == hrs,
                                onClick = { selectedHours = hrs },
                                label = { Text("${hrs}س", fontSize = 11.sp) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            showAddStoryDialog = false
                            onPickImageStoryWithMeta(storyCaption.trim(), selectedPrivacy, selectedHours)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📷 اختر صورة كقصة (مع التعليق والخصوصية والمدة أعلاه)", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (storyCaption.trim().isNotEmpty()) {
                            onPublishTextStory(storyCaption.trim(), selectedBgIndex, selectedPrivacy, selectedHours)
                            showAddStoryDialog = false
                        }
                    },
                    enabled = storyCaption.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("نشر القصة", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddStoryDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }

    if (viewingStoryList.isNotEmpty()) {
        TelegramFullScreenStoryViewer(
            stories = viewingStoryList,
            initialIndex = viewingStoryStartIndex,
            myPhone = state.localUserId,
            onStoryShown = { st ->
                seenStoryIds = seenStoryIds + st.id
                onMarkStoryViewed(st)
            },
            onReply = { st, txt ->
                onReplyToStory(st, txt)
            },
            onDeleteMyStory = { id ->
                onDeleteStory(id)
                viewingStoryList = viewingStoryList.filterNot { it.id == id }
            },
            onDismiss = { viewingStoryList = emptyList() }
        )
    }

    if (showAddContactDialog) {
        var newPhone by remember { mutableStateOf("") }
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
                        label = { Text("رقم الجوال أو @username") },
                        placeholder = { Text("مثال: 0599123456 أو @ahmad") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "مطابقة ذكية وآمنة (SHA-256): يتخطى وَصل اختلاف المقدمة (+970 / +972 / 05...) أو يبحث بالـ @username دون كشف أرقامك.",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newPhone.trim()
                        if (trimmed.startsWith("@") && trimmed.length >= 3) {
                            onLookupUsername(trimmed)
                            showAddContactDialog = false
                        } else if (trimmed.filter { it.isDigit() }.length >= 7) {
                            onAddContact(trimmed, newName)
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

    contactOptionsTarget?.let { target ->
        var nicknameDraft by remember(target.userId) { mutableStateOf(target.name) }
        val isFav = state.favoriteContacts.any { CallStorage.phonesMatch(it, target.userId) }
        AlertDialog(
            onDismissRequest = { contactOptionsTarget = null },
            containerColor = colors.surface,
            title = { Text("إدارة جهة الاتصال", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nicknameDraft,
                        onValueChange = { nicknameDraft = it },
                        label = { Text("الاسم المستعار (Nickname)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (nicknameDraft.trim().isNotEmpty()) {
                                onRenameContact(target.userId, nicknameDraft.trim())
                                contactOptionsTarget = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("حفظ الاسم الجديد", color = Color.White, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        onToggleFavoriteContact(target.userId)
                        contactOptionsTarget = null
                    }) {
                        Icon(Icons.Rounded.Star, null, tint = WaslGold)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isFav) "إزالة من المفضلة" else "تثبيت في المفضلة ⭐", color = colors.textPrimary)
                    }
                    TextButton(onClick = {
                        onDeleteContact(target.userId)
                        contactOptionsTarget = null
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = RejectRed)
                        Spacer(Modifier.width(8.dp))
                        Text("حذف من جهات الاتصال المحفوظة", color = RejectRed)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { contactOptionsTarget = null }) { Text("إغلاق", color = colors.textSecondary) }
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
                        onTogglePinChat(target.peerPhone)
                        threadOptionsTarget = null
                    }) {
                        Icon(Icons.Rounded.PushPin, null, tint = WaslGold)
                        Spacer(Modifier.width(8.dp))
                        Text(if (target.isPinned) "إلغاء تثبيت المحادثة" else "تثبيت في أعلى المحادثات", color = colors.textPrimary)
                    }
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
                    TextButton(onClick = {
                        onToggleHiddenVaultChat(target.peerPhone)
                        threadOptionsTarget = null
                    }) {
                        Icon(Icons.Rounded.Lock, null, tint = AccentCyan)
                        Spacer(Modifier.width(8.dp))
                        Text(if (target.isHiddenVault) "إخراج من الخزنة السرية" else "إخفاء في الخزنة السرية 🔐", color = colors.textPrimary)
                    }
                    state.customFolders.forEach { cf ->
                        val inFolder = target.peerPhone in cf.peerPhones
                        TextButton(onClick = {
                            onAssignChatToCustomFolder(cf.id, target.peerPhone)
                            threadOptionsTarget = null
                        }) {
                            Icon(Icons.Rounded.Folder, null, tint = colors.accent)
                            Spacer(Modifier.width(8.dp))
                            Text(if (inFolder) "إزالة من مجلد «${cf.name}»" else "إضافة إلى مجلد «${cf.name}»", color = colors.textPrimary)
                        }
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
    onLogin: (phone: String, name: String, recoveryKey: String?) -> Unit,
    onPreviewVoiceUi: () -> Unit
) {
    var countryCode by remember { mutableStateOf("+970") }
    var phoneNumber by remember { mutableStateOf(initialPhone.removePrefix("+970")) }
    var fullName by remember { mutableStateOf(initialName) }
    var showRecoveryField by remember { mutableStateOf(false) }
    var recoveryKeyInput by remember { mutableStateOf("") }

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
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "+970" to "🇵🇸 +970",
                                "+972" to "+972",
                                "+966" to "🇸🇦 +966",
                                "+20" to "🇪🇬 +20",
                                "+971" to "🇦🇪 +971",
                                "+962" to "🇯🇴 +962",
                                "+965" to "🇰🇼 +965"
                            ).forEach { (code, label) ->
                                FilterChip(
                                    selected = countryCode == code,
                                    onClick = { countryCode = code },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }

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

                        Spacer(Modifier.height(8.dp))

                        TextButton(
                            onClick = { showRecoveryField = !showRecoveryField },
                            modifier = Modifier.align(Alignment.Start)
                        ) {
                            Text(
                                text = if (showRecoveryField) "إخفاء رمز الاسترداد" else "🔐 تنتقل من جهاز قديم؟ أدخل رمز الاسترداد",
                                color = WaslGold,
                                fontSize = 11.sp
                            )
                        }

                        if (showRecoveryField) {
                            OutlinedTextField(
                                value = recoveryKeyInput,
                                onValueChange = { recoveryKeyInput = it.uppercase() },
                                label = { Text("رمز الاسترداد (WASL-XXXX-XXXX-XXXX)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        statusMessage?.let { msg ->
                            Spacer(Modifier.height(10.dp))
                            Text(msg, color = RejectRed, fontSize = 12.sp)
                        }

                        Spacer(Modifier.height(14.dp))

                        Button(
                            onClick = {
                                val combined = if (phoneNumber.trim().startsWith("+")) {
                                    phoneNumber.trim()
                                } else {
                                    "${countryCode.trim()}${phoneNumber.trim().trimStart('0')}"
                                }
                                onLogin(combined, fullName, recoveryKeyInput.trim().takeIf { it.isNotBlank() })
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
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TelegramChatThreadRow(
    thread: ChatThread,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipePin: () -> Unit = {},
    onSwipeArchive: () -> Unit = {}
) {
    val colors = LocalWaslColors.current
    val haptics = LocalHapticFeedback.current
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val timeText = remember(thread.lastTimestampMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(thread.lastTimestampMillis))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(thread.peerPhone) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragAccum > 130f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSwipePin()
                            }
                            dragAccum < -130f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSwipeArchive()
                            }
                        }
                        dragAccum = 0f
                    },
                    onDragCancel = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount }
                )
            }
            .combinedClickable(onClick = onClick, onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            })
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
                    if (thread.isPinned) {
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "مثبّتة",
                            tint = WaslGold,
                            modifier = Modifier.size(14.dp)
                        )
                    }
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
                    color = when {
                        thread.isTyping -> colors.accent
                        thread.draftText.isNotBlank() -> RejectRed
                        else -> colors.textSecondary
                    },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OnlineUserCard(
    user: OnlineUser,
    isFavorite: Boolean = false,
    onChat: () -> Unit,
    onLongPress: () -> Unit = {},
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit
) {
    val colors = LocalWaslColors.current
    val statusText = remember(user.isOnline, user.inCall, user.lastSeenMillis) {
        when {
            user.inCall -> "في مكالمة حاليًا"
            user.isOnline -> "متصل الآن"
            else -> CallStorage.formatSmartLastSeen(user.lastSeenMillis)
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.card),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onChat, onLongClick = onLongPress)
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
    val colors = LocalWaslColors.current
    val (dirIcon, dirColor, dirLabel) = when (item.direction) {
        CallDirection.OUTGOING -> Triple(Icons.AutoMirrored.Rounded.CallMade, colors.accent, "صادرة")
        CallDirection.INCOMING -> Triple(Icons.AutoMirrored.Rounded.CallReceived, AcceptGreen, "واردة")
        CallDirection.MISSED -> Triple(Icons.AutoMirrored.Rounded.CallMissed, RejectRed, "فائتة")
        CallDirection.REJECTED -> Triple(Icons.AutoMirrored.Rounded.CallMissed, WaslGold, "مرفوضة")
    }
    val formattedTime = remember(item.timestampMillis) {
        SimpleDateFormat("HH:mm • dd/MM", Locale.getDefault()).format(Date(item.timestampMillis))
    }
    val durationText = if (item.durationSeconds > 0) " • ${formatDuration(item.durationSeconds)}" else ""

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.card),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(0.6.dp, colors.divider, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    WaslAvatar(
                        seed = item.remoteUserId,
                        name = item.remoteUserName,
                        size = 46.dp,
                        borderBg = colors.card
                    )
                    Box(
                        modifier = Modifier
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(colors.card)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(dirColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(dirIcon, contentDescription = dirLabel, tint = dirColor, modifier = Modifier.size(12.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = item.remoteUserName,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$dirLabel (${if (item.callType == CallType.VIDEO) "فيديو" else "صوت"})$durationText",
                        color = dirColor,
                        fontSize = 12.sp
                    )
                    Text(formattedTime, color = colors.textSecondary, fontSize = 11.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onAudioRedial,
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(AcceptGreen.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "اتصال صوتي", tint = AcceptGreen, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onVideoRedial,
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(colors.accent.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "اتصال فيديو", tint = colors.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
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
    onCreateRoom: (name: String, isChannel: Boolean) -> Unit,
    onJoinByCode: (String) -> Unit = {}
) {
    val colors = LocalWaslColors.current
    var mode by remember { mutableStateOf(0) } // 0 = direct phone, 1 = group, 2 = channel, 3 = join by code
    var targetPhone by remember { mutableStateOf("") }
    var roomName by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text("جديد في وَصل", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("محادثة", fontSize = 11.sp) })
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("مجموعة", fontSize = 11.sp) })
                    FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("قناة", fontSize = 11.sp) })
                    FilterChip(selected = mode == 3, onClick = { mode = 3 }, label = { Text("انضمام برمز", fontSize = 11.sp) })
                }
                when (mode) {
                    0 -> OutlinedTextField(
                        value = targetPhone,
                        onValueChange = { targetPhone = it },
                        label = { Text("رقم الجوال (مع أو بدون مقدمة)") },
                        placeholder = { Text("0599123456 أو +970...") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    3 -> OutlinedTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it.uppercase() },
                        label = { Text("رمز دعوة المجموعة/القناة") },
                        placeholder = { Text("مثال: A1B2C3") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    else -> OutlinedTextField(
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
                    when (mode) {
                        0 -> if (targetPhone.filter { it.isDigit() }.length >= 7) onStartChat(targetPhone)
                        3 -> if (inviteCode.trim().length >= 4) onJoinByCode(inviteCode.trim())
                        else -> if (roomName.trim().isNotEmpty()) onCreateRoom(roomName.trim(), mode == 2)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text(
                    when (mode) {
                        0 -> "بدء المحادثة"
                        3 -> "انضمام"
                        else -> "إنشاء"
                    },
                    color = Color.White
                )
            }
        },
        dismissButton = {
            if (mode == 0) {
                TextButton(onClick = { if (targetPhone.filter { it.isDigit() }.length >= 7) onStartAudioCall(targetPhone) }) {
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
private fun EmptyStateBox(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = LocalWaslColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                colors.primary.copy(alpha = 0.22f),
                                colors.accent.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .border(1.dp, colors.accent.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text(actionLabel, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun tgNavItemColors(): androidx.compose.material3.NavigationBarItemColors {
    val colors = LocalWaslColors.current
    return NavigationBarItemDefaults.colors(
        selectedIconColor = colors.accent,
        selectedTextColor = colors.accent,
        unselectedIconColor = colors.textSecondary,
        unselectedTextColor = colors.textSecondary,
        indicatorColor = colors.primary.copy(alpha = 0.18f)
    )
}

private fun telegramStoryGradients(): List<List<Color>> = listOf(
    listOf(Color(0xFF0F766E), Color(0xFF0284C7)), // Teal Ocean
    listOf(Color(0xFFEC4899), Color(0xFFF97316)), // Sunset Coral
    listOf(Color(0xFF4F46E5), Color(0xFF9333EA)), // Royal Indigo
    listOf(Color(0xFF059669), Color(0xFF10B981)), // Emerald Forest
    listOf(Color(0xFF1E293B), Color(0xFFB45309)), // Midnight Gold
    listOf(Color(0xFFBE123C), Color(0xFF7C3AED))  // Berry Rose
)

@Composable
private fun SkeletonChatRow() {
    val colors = LocalWaslColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(colors.card)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.card)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.card.copy(alpha = 0.65f))
            )
        }
    }
}

@Composable
private fun TelegramFullScreenStoryViewer(
    stories: List<StoryItem>,
    initialIndex: Int,
    myPhone: String,
    onStoryShown: (StoryItem) -> Unit,
    onReply: (StoryItem, String) -> Unit,
    onDeleteMyStory: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    var currentIndex by remember(stories) { mutableIntStateOf(initialIndex.coerceIn(0, (stories.size - 1).coerceAtLeast(0))) }
    var progress by remember(currentIndex) { mutableFloatStateOf(0f) }
    var isPausedByHold by remember { mutableStateOf(false) }
    var replyDraft by remember { mutableStateOf("") }
    val story = stories.getOrNull(currentIndex) ?: return
    val isMine = story.userId == myPhone
    val gradients = remember { telegramStoryGradients() }

    LaunchedEffect(story.id) {
        onStoryShown(story)
    }

    // Auto-advance segmented progress bar (pauses on Hold-to-Pause or while typing a reply)
    LaunchedEffect(currentIndex, replyDraft.isNotEmpty(), isPausedByHold) {
        if (replyDraft.isNotEmpty() || isPausedByHold) return@LaunchedEffect
        val steps = 100
        val startStep = (progress * steps).toInt()
        for (i in startStep..steps) {
            progress = i / steps.toFloat()
            delay(55L)
        }
        if (currentIndex + 1 < stories.size) {
            currentIndex++
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (story.imageBase64.isNullOrBlank()) {
                        Brush.linearGradient(gradients[story.bgColorIndex.coerceAtLeast(0) % gradients.size])
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFF060C12), Color.Black))
                    }
                )
        ) {
            // Story Image or Bold Centered Text
            if (!story.imageBase64.isNullOrBlank()) {
                val bmp = remember(story.id) {
                    runCatching {
                        val bytes = Base64.decode(story.imageBase64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }.getOrNull()
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "قصة",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (story.caption.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 132.dp, start = 20.dp, end = 20.dp)
                    ) {
                        Text(
                            text = story.caption,
                            color = Color.White,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = story.caption,
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        lineHeight = 36.sp
                    )
                }
            }

            // Left/Right Tap Zones + Press-and-Hold to Pause (like Telegram)
            Row(modifier = Modifier.fillMaxSize().padding(top = 110.dp, bottom = 140.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pointerInput(currentIndex) {
                            detectTapGestures(
                                onPress = {
                                    isPausedByHold = true
                                    tryAwaitRelease()
                                    isPausedByHold = false
                                },
                                onTap = {
                                    if (currentIndex > 0) currentIndex-- else progress = 0f
                                }
                            )
                        }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pointerInput(currentIndex, stories.size) {
                            detectTapGestures(
                                onPress = {
                                    isPausedByHold = true
                                    tryAwaitRelease()
                                    isPausedByHold = false
                                },
                                onTap = {
                                    if (currentIndex + 1 < stories.size) currentIndex++ else onDismiss()
                                }
                            )
                        }
                )
            }

            // Top Segmented Progress Bars + Author Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)))
                    .padding(top = 38.dp, start = 14.dp, end = 14.dp, bottom = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { idx, _ ->
                        val segProgress = when {
                            idx < currentIndex -> 1f
                            idx == currentIndex -> progress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { segProgress },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WaslAvatar(
                        seed = story.userId,
                        name = story.userName,
                        size = 40.dp,
                        avatarRef = story.imageBase64,
                        borderBg = Color.Black
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isMine) "قصتي" else story.userName,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        val relTime = remember(story.createdAtMillis) {
                            CallStorage.formatSmartLastSeen(story.createdAtMillis)
                                .replace("آخر ظهور ", "")
                        }
                        val privacyLabel = when (story.privacy) {
                            "everyone" -> "الجميع"
                            "favorites" -> "المفضلون"
                            else -> "جهات اتصالي"
                        }
                        Text(
                            text = "$relTime • $privacyLabel • ${story.durationHours}س",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp
                        )
                    }
                    if (isMine) {
                        IconButton(onClick = { onDeleteMyStory(story.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف قصتي", tint = RejectRed)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = Color.White)
                    }
                }
            }

            // Bottom Bar: Viewers Count (for own stories) OR Quick Reactions + Encrypted Reply (for friends)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                    .padding(horizontal = 16.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isMine) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Visibility, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "شاهدها ${story.viewersCount} شخص",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    // Quick Emoji Reactions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("❤️", "🔥", "😂", "😍", "👏").forEach { emoji ->
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        onReply(story, emoji)
                                        onDismiss()
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(emoji, fontSize = 20.sp)
                                }
                            }
                        }
                    }

                    // Encrypted Reply Input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = replyDraft,
                            onValueChange = { replyDraft = it },
                            placeholder = { Text("الرد على قصة ${story.userName}...", color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White.copy(alpha = 0.14f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.12f),
                                focusedBorderColor = AccentCyan,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (replyDraft.trim().isNotEmpty()) {
                                    onReply(story, replyDraft.trim())
                                    replyDraft = ""
                                    onDismiss()
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(TgBlue)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "إرسال رد", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
