package com.example.webrtccall.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Forward
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.media.FileMediaHelper
import com.example.webrtccall.media.ImageMediaHelper
import com.example.webrtccall.media.LinkPreviewFetcher
import com.example.webrtccall.security.SafetyNumberHelper
import com.example.webrtccall.ui.components.GlobalMiniAudioPlayerBar
import com.example.webrtccall.ui.components.LinkPreviewCard
import com.example.webrtccall.ui.components.PinchToZoomImageViewerDialog
import com.example.webrtccall.ui.components.QuickImageEditorSheet
import com.example.webrtccall.ui.components.SafetyNumberSheet
import com.example.webrtccall.ui.components.SharedMediaEntry
import com.example.webrtccall.ui.components.SharedMediaGallerySheet
import com.example.webrtccall.ui.components.SwipeToReplyContainer
import com.example.webrtccall.ui.components.VoiceNoteWaveformPlayer
import kotlin.math.roundToInt
import com.example.webrtccall.model.ChatWallpaper
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.InternetStatus
import com.example.webrtccall.model.MessageKind
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.model.PendingAttachment
import com.example.webrtccall.ui.components.ConnectivityStatusBanner
import com.example.webrtccall.ui.components.WaslAlertSheet
import com.example.webrtccall.ui.components.WaslAvatar
import com.example.webrtccall.ui.components.WaslBottomSheet
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.WaslGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    peerPhone: String,
    peerName: String,
    peerUsername: String = "",
    peerBio: String = "",
    peerAvatarBase64: String?,
    peerLastSeenMillis: Long,
    internetStatus: InternetStatus,
    serverPingMs: Int?,
    fontScale: Float,
    bubbleCornerDp: Int = 16,
    initialDraft: String = "",
    isPeerOnline: Boolean,
    isPeerTyping: Boolean,
    isPeerBlocked: Boolean,
    isPeerMuted: Boolean = false,
    safetyNumber: String?,
    wallpaper: ChatWallpaper,
    pinnedMessageId: String?,
    selfDestructSeconds: Int,
    isRecordingVoice: Boolean,
    voiceRecordingSeconds: Int = 0,
    isIdentityKeyChanged: Boolean = false,
    onDismissIdentityKeyAlert: () -> Unit = {},
    playingVoiceMsgId: String?,
    voicePlaybackSpeed: Float = 1.0f,
    voicePlaybackProgress: Float = 0f,
    pendingAttachment: PendingAttachment? = null,
    uploadingMessageIds: Set<String> = emptySet(),
    uploadProgressMap: Map<String, Int> = emptyMap(),
    messages: List<DirectMessage>,
    forwardTargets: List<Pair<String, String>> = emptyList(),
    availableContacts: List<OnlineUser> = emptyList(),
    quickReplies: List<String> = emptyList(),
    onAddQuickReply: (String) -> Unit = {},
    onBack: () -> Unit,
    onSendMessage: (text: String, replyToId: String?, replyToPreview: String?) -> Unit,
    onSendSilentMessage: (text: String) -> Unit = {},
    onSendLocationMessage: (label: String) -> Unit = {},
    onSendContactCard: (name: String, phone: String) -> Unit = { _, _ -> },
    onDraftChanged: (String) -> Unit = {},
    onScheduleMessage: (text: String, delayMinutes: Int) -> Unit = { _, _ -> },
    onEditMessage: (messageId: String, newText: String) -> Unit,
    onDeleteMessage: (messageId: String, forEveryone: Boolean) -> Unit,
    onReactMessage: (messageId: String, emoji: String) -> Unit,
    onToggleStarMessage: (messageId: String) -> Unit = {},
    onForwardMessage: (message: DirectMessage, targetPhone: String, targetName: String) -> Unit = { _, _, _ -> },
    onPinMessage: (messageId: String?) -> Unit,
    onSetSelfDestructSeconds: (Int) -> Unit,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit = {},
    onPickVideo: () -> Unit = {},
    onPickFile: () -> Unit = {},
    onConfirmPendingAttachment: () -> Unit = {},
    onConfirmPendingWithCaption: (caption: String) -> Unit = { onConfirmPendingAttachment() },
    onCancelPendingAttachment: () -> Unit = {},
    onPreviewPendingVoice: () -> Unit = {},
    onToggleVoiceRecord: () -> Unit,
    onTogglePlayVoice: (messageId: String, base64Audio: String) -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    onTypingChanged: (Boolean) -> Unit,
    onToggleMute: () -> Unit = {},
    onToggleBlock: () -> Unit,
    onClearChatHistory: () -> Unit = {},
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    linkPreviewsEnabled: Boolean = true,
    isPeerVerified: Boolean = false,
    safetyNumberBundle: SafetyNumberHelper.SafetyNumberBundle? = null,
    onTogglePeerVerified: (Boolean) -> Unit = {},
    hasMoreOlderMessages: Boolean = false,
    onLoadMoreOlderMessages: () -> Unit = {},
    onForwardMultipleMessages: (Set<String>, String, String) -> Unit = { _, _, _ -> },
    onDeleteMultipleMessages: (Set<String>) -> Unit = {},
    onSendEditedImage: (String, String) -> Unit = { _, _ -> },
    onCancelUpload: (String) -> Unit = {}
) {
    val colors = LocalWaslColors.current
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    var highlightedMsgId by remember { mutableStateOf<String?>(null) }
    var nowTickMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            nowTickMillis = System.currentTimeMillis()
        }
    }
    var showChatOverflowMenu by remember { mutableStateOf(false) }
    var draft by remember(peerPhone) { mutableStateOf(initialDraft) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showAttachDialog by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var showSharedMediaSheet by remember { mutableStateOf(false) }
    var showSafetyNumberSheet by remember { mutableStateOf(false) }
    var showMultiForwardSheet by remember { mutableStateOf(false) }
    var showChecklistDialog by remember { mutableStateOf(false) }
    var searchFilter by remember { mutableStateOf("ALL") } // ALL | IMAGE | VOICE | FILE | LINK | CHECKLIST | TODAY
    var editingImageUri by remember { mutableStateOf<Uri?>(null) }
    val editImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) editingImageUri = uri
    }
    val albumScope = rememberCoroutineScope()
    val albumPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            albumScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val refs = uris.take(6).mapIndexedNotNull { idx, uri ->
                    val bmp = com.example.webrtccall.media.ImageMediaHelper.decodeUriBitmap(ctx, uri, maxDim = 960)
                    val b64 = bmp?.let { com.example.webrtccall.media.ImageMediaHelper.compressBitmapWithQuality(it, maxDim = 820, quality = 72) }
                    if (!b64.isNullOrBlank()) {
                        com.example.webrtccall.data.EncryptedMediaStore.saveBase64AsEncryptedFile(
                            ctx,
                            "alb_${System.currentTimeMillis()}_$idx",
                            b64
                        )
                    } else null
                }
                if (refs.isNotEmpty()) {
                    val encoded = com.example.webrtccall.ui.components.WaslRichChatCodec.encodeAlbum("", refs)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        onSendMessage(encoded, null, null)
                        Toast.makeText(ctx, "تم إرسال ألبوم (${refs.size} صور)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
    val videoNoteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val encoded = com.example.webrtccall.ui.components.WaslRichChatCodec.encodeVideoNote(12, uri.toString())
            onSendMessage(encoded, null, null)
            Toast.makeText(ctx, "تم إرسال رسالة فيديو دائرية", Toast.LENGTH_SHORT).show()
        }
    }
    var showContactCardDialog by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showQuickRepliesDialog by remember { mutableStateOf(false) }
    var multiSelectIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var fullScreenBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var inChatQuery by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<DirectMessage?>(null) }
    var editingMsg by remember { mutableStateOf<DirectMessage?>(null) }
    var actionTargetMsg by remember { mutableStateOf<DirectMessage?>(null) }
    var forwardTargetMsg by remember { mutableStateOf<DirectMessage?>(null) }
    var visibleLimit by remember(peerPhone) { mutableStateOf(40) }

    val listState = rememberLazyListState()

    val displayedMessages = remember(messages, inChatQuery, showSearchBar, searchFilter) {
        val q = if (showSearchBar) inChatQuery.trim() else ""
        val dayStart = System.currentTimeMillis() - 86_400_000L
        messages.filter { msg ->
            val matchesQuery = q.isEmpty() || (msg.kind == MessageKind.TEXT && msg.text.contains(q, ignoreCase = true))
            val matchesFilter = if (!showSearchBar || searchFilter == "ALL") true else when (searchFilter) {
                "IMAGE" -> msg.kind == MessageKind.IMAGE || msg.text.startsWith(com.example.webrtccall.ui.components.WaslRichChatCodec.ALBUM_PREFIX)
                "VOICE" -> msg.kind == MessageKind.VOICE
                "FILE" -> msg.kind == MessageKind.FILE || msg.kind == MessageKind.VIDEO
                "LINK" -> msg.kind == MessageKind.TEXT && (msg.text.contains("http://") || msg.text.contains("https://"))
                "CHECKLIST" -> msg.text.startsWith(com.example.webrtccall.ui.components.WaslRichChatCodec.CHECKLIST_PREFIX)
                "TODAY" -> msg.timestampMillis >= dayStart
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }
    val paginatedMessages = remember(displayedMessages, visibleLimit) {
        if (displayedMessages.size <= visibleLimit) displayedMessages
        else displayedMessages.takeLast(visibleLimit)
    }
    val pinnedMsg = remember(messages, pinnedMessageId) {
        messages.firstOrNull { it.id == pinnedMessageId }
    }

    val bgBrush = when (wallpaper) {
        ChatWallpaper.DEFAULT -> Brush.verticalGradient(listOf(colors.bg, colors.bg))
        ChatWallpaper.EMERALD -> Brush.verticalGradient(
            if (colors.isDark) listOf(Color(0xFF061B1D), Color(0xFF07111A))
            else listOf(Color(0xFFECFDF5), Color(0xFFF0FDFA))
        )
        ChatWallpaper.MIDNIGHT -> Brush.verticalGradient(
            if (colors.isDark) listOf(Color(0xFF0B1124), Color(0xFF060913))
            else listOf(Color(0xFFEEF2FF), Color(0xFFF8FAFC))
        )
        ChatWallpaper.OCEAN -> Brush.verticalGradient(
            if (colors.isDark) listOf(Color(0xFF082032), Color(0xFF07111A))
            else listOf(Color(0xFFE0F2FE), Color(0xFFF0F9FF))
        )
    }

    var hasDoneInitialScroll by remember(peerPhone) { mutableStateOf(false) }
    LaunchedEffect(peerPhone, paginatedMessages.size) {
        if (paginatedMessages.isNotEmpty() && inChatQuery.isBlank()) {
            val targetIdx = (listState.layoutInfo.totalItemsCount - 1)
                .coerceAtLeast(paginatedMessages.size)
            if (!hasDoneInitialScroll) {
                listState.scrollToItem(targetIdx)
                hasDoneInitialScroll = true
            } else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val isNearBottom = lastVisible >= (listState.layoutInfo.totalItemsCount - 4).coerceAtLeast(0)
                val newestIsFromMe = paginatedMessages.lastOrNull()?.isFromMe == true
                if (isNearBottom || newestIsFromMe) {
                    listState.animateScrollToItem(targetIdx)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .imePadding()
    ) {
        // Wasl Top Bar
        Surface(color = colors.surface, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 8.dp, start = 6.dp, end = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع", tint = colors.textPrimary)
                    }

                    Box(modifier = Modifier.clickable { showProfileDialog = true }) {
                        WaslAvatar(
                            seed = peerPhone,
                            name = peerName,
                            size = 42.dp,
                            avatarRef = peerAvatarBase64,
                            isOnline = isPeerOnline,
                            borderBg = colors.surface
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showProfileDialog = true }
                    ) {
                        Text(
                            text = peerName.ifBlank { peerPhone },
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val offlineLabel = remember(
                            peerLastSeenMillis,
                            peerPhone,
                            nowTickMillis,
                            com.example.webrtccall.ui.TimeFormatHelper.use24Hour
                        ) {
                            if (peerLastSeenMillis != 0L) {
                                CallStorage.formatSmartLastSeen(peerLastSeenMillis, nowTickMillis)
                            } else if (peerPhone.startsWith("bt_") || peerPhone.startsWith("offline_")) {
                                "متصل محلياً عبر الرادار 📡"
                            } else {
                                peerPhone
                            }
                        }
                        val statusColor = when {
                            isPeerBlocked -> RejectRed
                            isPeerTyping -> colors.accent
                            isPeerOnline -> AcceptGreen
                            else -> colors.textSecondary
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = when {
                                    isPeerBlocked -> com.example.webrtccall.ui.tr("محظور", "Blocked")
                                    isPeerTyping -> com.example.webrtccall.ui.tr("يكتب الآن...", "Typing...")
                                    isPeerOnline -> com.example.webrtccall.ui.tr("متصل الآن", "Online")
                                    else -> offlineLabel
                                },
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = if (isPeerOnline || isPeerTyping) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(onClick = onStartAudioCall) {
                        Icon(Icons.Rounded.Call, contentDescription = "مكالمة صوتية", tint = colors.accent)
                    }
                    IconButton(onClick = onStartVideoCall) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "مكالمة فيديو", tint = colors.accent)
                    }
                    Box {
                        IconButton(onClick = { showChatOverflowMenu = true }) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "خيارات المحادثة",
                                tint = colors.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = showChatOverflowMenu,
                            onDismissRequest = { showChatOverflowMenu = false },
                            modifier = Modifier.background(colors.surface)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (showSearchBar) com.example.webrtccall.ui.tr("إغلاق البحث", "Close Search")
                                        else com.example.webrtccall.ui.tr("بحث في المحادثة", "Search in Chat"),
                                        color = colors.textPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = colors.accent
                                    )
                                },
                                onClick = {
                                    showChatOverflowMenu = false
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) inChatQuery = ""
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(com.example.webrtccall.ui.tr("الوسائط والملفات المشتركة", "Shared Media & Files"), color = colors.textPrimary) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.PermMedia, contentDescription = null, tint = colors.accent)
                                },
                                onClick = {
                                    showChatOverflowMenu = false
                                    showSharedMediaSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(com.example.webrtccall.ui.tr("الأمان والخصوصية", "Security & Privacy"), color = colors.textPrimary) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = if (safetyNumber != null) WaslGold else colors.textSecondary
                                    )
                                },
                                onClick = {
                                    showChatOverflowMenu = false
                                    showSecurityDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isPeerMuted) com.example.webrtccall.ui.tr("إلغاء كتم الإشعارات", "Unmute Notifications")
                                        else com.example.webrtccall.ui.tr("كتم الإشعارات", "Mute Notifications"),
                                        color = colors.textPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (isPeerMuted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff,
                                        contentDescription = null,
                                        tint = colors.textSecondary
                                    )
                                },
                                onClick = {
                                    showChatOverflowMenu = false
                                    onToggleMute()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(com.example.webrtccall.ui.tr("عرض الملف الشخصي", "View Profile"), color = colors.textPrimary) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.textSecondary)
                                },
                                onClick = {
                                    showChatOverflowMenu = false
                                    showProfileDialog = true
                                }
                            )
                            HorizontalDivider(color = colors.textSecondary.copy(alpha = 0.16f))
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isPeerBlocked) com.example.webrtccall.ui.tr("إلغاء الحظر", "Unblock User")
                                        else com.example.webrtccall.ui.tr("حظر المستخدم", "Block User"),
                                        color = if (isPeerBlocked) colors.accent else RejectRed
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Block,
                                        contentDescription = null,
                                        tint = if (isPeerBlocked) colors.accent else RejectRed
                                    )
                                },
                                onClick = {
                                    showChatOverflowMenu = false
                                    onToggleBlock()
                                }
                            )
                        }
                    }
                }

                if (showSearchBar) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = inChatQuery,
                        onValueChange = { inChatQuery = it },
                        placeholder = { Text("ابحث داخل المحادثة...", color = colors.textSecondary, fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    )
                }
            }
        }

        // Live Internet Health Banner
        ConnectivityStatusBanner(status = internetStatus, pingMs = serverPingMs)

        // Global Mini Audio Player Bar (stays active across chats)
        GlobalMiniAudioPlayerBar()

        // Multi-Select Action Bar
        if (multiSelectIds.isNotEmpty()) {
            Surface(color = colors.primary, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { multiSelectIds = emptySet() }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "إلغاء التحديد", tint = Color.White)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("تم تحديد ${multiSelectIds.size}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = {
                            val combined = messages.filter { it.id in multiSelectIds && it.kind == MessageKind.TEXT }
                                .joinToString("\n") { it.text }
                            if (combined.isNotBlank()) {
                                clipboard.setText(AnnotatedString(combined))
                                Toast.makeText(ctx, "تم نسخ ${multiSelectIds.size} رسالة", Toast.LENGTH_SHORT).show()
                            }
                            multiSelectIds = emptySet()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ المحدد", tint = Color.White)
                        }
                        IconButton(onClick = { showMultiForwardSheet = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = com.example.webrtccall.ui.tr("إعادة توجيه المحدد", "Forward selected"), tint = Color.White)
                        }
                        IconButton(onClick = {
                            onDeleteMultipleMessages(multiSelectIds)
                            multiSelectIds = emptySet()
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف المحدد", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Live Resumable Upload Progress Banner (persists exact % across offline drops & supports 1-tap cancel)
        if (uploadingMessageIds.isNotEmpty()) {
            val activeUploadId = uploadingMessageIds.first()
            val activePct = (uploadProgressMap[activeUploadId] ?: 0).coerceIn(0, 100)
            val isPausedOffline = internetStatus == InternetStatus.NO_INTERNET ||
                com.example.webrtccall.media.EncryptedChunkedMediaClient.getCheckpoint(activeUploadId)?.isPausedOffline == true
            Surface(
                color = if (isPausedOffline) WaslGold.copy(alpha = 0.16f) else colors.primary.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            progress = { (activePct / 100f).coerceAtLeast(0.08f) },
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = if (isPausedOffline) WaslGold else colors.accent
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (isPausedOffline) {
                                com.example.webrtccall.ui.tr(
                                    "متوقف عند $activePct% • سيكمل تلقائياً عند عودة الإنترنت",
                                    "Paused at $activePct% • Auto-resumes when online"
                                )
                            } else {
                                com.example.webrtccall.ui.tr(
                                    "جاري رفع المرفق ($activePct%)...",
                                    "Uploading attachment ($activePct%)..."
                                )
                            },
                            color = if (isPausedOffline) WaslGold else colors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onCancelUpload(activeUploadId) },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = com.example.webrtccall.ui.tr("إلغاء الرفع", "Cancel upload"),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { activePct / 100f },
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                        color = if (isPausedOffline) WaslGold else colors.accent,
                        trackColor = Color.Transparent
                    )
                }
            }
        }

        // Super Search Filter Bar
        if (showSearchBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ALL" to "الكل",
                    "IMAGE" to "صور",
                    "VOICE" to "صوت",
                    "FILE" to "ملفات",
                    "LINK" to "روابط",
                    "CHECKLIST" to "مهام",
                    "TODAY" to "اليوم"
                ).forEach { (key, label) ->
                    val active = searchFilter == key
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) colors.primary else colors.bg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { searchFilter = key }
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
        // Pinned Message Banner
        if (pinnedMsg != null) {
            Surface(color = colors.surface.copy(alpha = 0.94f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PushPin, null, tint = WaslGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("رسالة مثبّتة", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = when (pinnedMsg.kind) {
                                MessageKind.VOICE -> "🎤 رسالة صوتية"
                                MessageKind.IMAGE -> "🖼️ صورة"
                                MessageKind.VIDEO -> "🎬 فيديو"
                                MessageKind.FILE -> "📎 ملف"
                                MessageKind.LOCATION -> "📍 موقع جغرافي"
                                MessageKind.CONTACT -> "👤 بطاقة جهة اتصال"
                                MessageKind.TEXT -> pinnedMsg.text
                            },
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onPinMessage(null) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "إلغاء التثبيت", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Messages Area with Date Dividers + Floating Scroll-to-Bottom Button
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.surface.copy(alpha = 0.9f),
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showSecurityDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = WaslGold, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(6.dp))
                            val ttlNote = if (selfDestructSeconds > 0) " • اختفاء تلقائي ${selfDestructSeconds}ث" else ""
                            Text(
                                text = "محادثة خاصة وآمنة$ttlNote",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            if (displayedMessages.size > visibleLimit || hasMoreOlderMessages) {
                item(key = "load_older") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = {
                            visibleLimit += 40
                            onLoadMoreOlderMessages()
                        }) {
                            Text(
                                text = "تحميل رسائل أقدم",
                                color = colors.accent,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (isIdentityKeyChanged) {
                item(key = "identity_key_changed") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = WaslGold.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Shield, null, tint = WaslGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "تغيّر مفتاح تشفير جهاز $peerName",
                                    color = WaslGold,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                "قد يكون انتقل لجهاز جديد أو أعاد تثبيت وَصل. يُنصح بالتحقق من رمز الأمان.",
                                color = colors.textPrimary,
                                fontSize = 11.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { showSecurityDialog = true }) {
                                    Text("التحقق من رقم الأمان", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = onDismissIdentityKeyAlert) {
                                    Text("فهمت", color = colors.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(paginatedMessages, key = { _, it -> it.id }) { idx, msg ->
                val prevMsg = paginatedMessages.getOrNull(idx - 1)
                val showDateHeader = prevMsg == null || !isSameCalendarDay(prevMsg.timestampMillis, msg.timestampMillis)
                val isGroupedWithPrev = prevMsg != null && !showDateHeader &&
                    prevMsg.isFromMe == msg.isFromMe &&
                    (msg.timestampMillis - prevMsg.timestampMillis) in 0L..90_000L
                val isFirstUnread = !msg.isFromMe && !msg.isRead && (prevMsg == null || prevMsg.isFromMe || prevMsg.isRead)
                if (isFirstUnread) {
                    val unreadBelowCount = paginatedMessages.drop(idx).count { !it.isFromMe && !it.isRead }
                    if (unreadBelowCount > 0) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = com.example.webrtccall.ui.tr(
                                        "$unreadBelowCount رسائل غير مقروءة",
                                        "$unreadBelowCount unread messages"
                                    ),
                                    color = colors.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                if (showDateHeader) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.surface.copy(alpha = 0.88f)
                        ) {
                            Text(
                                text = formatChatDateDivider(msg.timestampMillis),
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (msg.text.startsWith("[WASL_CALL_CARD]|")) {
                    val parts = msg.text.split("|")
                    val isVideoCard = parts.getOrNull(1).equals("video", ignoreCase = true)
                    val dirRaw = parts.getOrNull(2).orEmpty()
                    val durSec = parts.getOrNull(3)?.toLongOrNull() ?: 0L
                    val isMissedOrRejected = dirRaw == "MISSED" || dirRaw == "REJECTED"
                    val cardTint = if (isMissedOrRejected) RejectRed else AcceptGreen
                    val titleText = when {
                        dirRaw == "MISSED" && isVideoCard -> "مكالمة فيديو فائتة"
                        dirRaw == "MISSED" -> "مكالمة صوتية فائتة"
                        dirRaw == "REJECTED" -> "مكالمة مرفوضة"
                        isVideoCard -> "مكالمة فيديو"
                        else -> "مكالمة صوتية"
                    }
                    val durFormatted = if (durSec > 0L) {
                        val m = durSec / 60
                        val s = durSec % 60
                        String.format(Locale.US, "%02d:%02d", m, s)
                    } else if (dirRaw == "MISSED") "لم يتم الرد" else "ملغاة"
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surface.copy(alpha = 0.94f),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (isVideoCard) onStartVideoCall() else onStartAudioCall()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(cardTint.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isVideoCard) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                        contentDescription = null,
                                        tint = cardTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = titleText,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$durFormatted • ${com.example.webrtccall.ui.TimeFormatHelper.formatClockTime(msg.timestampMillis)}",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = colors.accent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "معاودة",
                                        color = colors.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                    return@itemsIndexed
                }
                val isUploading = msg.id in uploadingMessageIds ||
                    (msg.isFromMe && !msg.isDelivered && msg.kind != MessageKind.TEXT && internetStatus != InternetStatus.GOOD)
                val uploadPct = uploadProgressMap[msg.id]
                val isSelected = msg.id in multiSelectIds
                val isHighlighted = highlightedMsgId == msg.id
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (isGroupedWithPrev) 0.dp else 3.dp)
                        .background(
                            when {
                                isSelected -> colors.primary.copy(alpha = 0.22f)
                                isHighlighted -> WaslGold.copy(alpha = 0.25f)
                                else -> Color.Transparent
                            }
                        )
                        .then(
                            if (multiSelectIds.isNotEmpty()) {
                                Modifier.clickable {
                                    multiSelectIds = if (isSelected) multiSelectIds - msg.id else multiSelectIds + msg.id
                                }
                            } else Modifier
                        )
                ) {
                    WaslMessageBubble(
                        message = msg,
                        fontScale = fontScale,
                        bubbleCornerDp = bubbleCornerDp,
                        isPlayingVoice = playingVoiceMsgId == msg.id,
                        voicePlaybackSpeed = voicePlaybackSpeed,
                        voicePlaybackProgress = if (playingVoiceMsgId == msg.id) voicePlaybackProgress else 0f,
                        isUploading = isUploading,
                        uploadPercent = uploadPct,
                        linkPreviewsEnabled = linkPreviewsEnabled,
                        isPeerVerified = isPeerVerified,
                        onLongPress = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            actionTargetMsg = msg
                        },
                        onDoubleTapReact = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onReactMessage(msg.id, "❤️")
                        },
                        onSwipeReply = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            editingMsg = null
                            replyingTo = msg
                        },
                        onJumpToReply = { replyId ->
                            val targetIdx = paginatedMessages.indexOfFirst { it.id == replyId }
                            if (targetIdx >= 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                coroutineScope.launch {
                                    val headerOffset = 1 + (if (displayedMessages.size > visibleLimit) 1 else 0) + (if (isIdentityKeyChanged) 1 else 0)
                                    listState.animateScrollToItem(targetIdx + headerOffset)
                                    highlightedMsgId = replyId
                                    delay(1400L)
                                    if (highlightedMsgId == replyId) highlightedMsgId = null
                                }
                            }
                        },
                        onOpenImageFullScreen = { bmp -> fullScreenBitmap = bmp },
                        onTogglePlayVoice = { onTogglePlayVoice(msg.id, msg.text) },
                        onCycleVoiceSpeed = onCycleVoiceSpeed,
                        onEditMessageInline = onEditMessage
                    )
                }
            }
        }

            val showScrollDown = paginatedMessages.size > 6 &&
                (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) < (listState.layoutInfo.totalItemsCount - 2)
            var lastSeenCountAtBottom by remember(peerPhone) { mutableStateOf(messages.size) }
            if (!showScrollDown) {
                lastSeenCountAtBottom = messages.size
            }
            val newMessagesWhileScrolled = (messages.size - lastSeenCountAtBottom).coerceAtLeast(0)
            if (showScrollDown) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surface,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                lastSeenCountAtBottom = messages.size
                                coroutineScope.launch {
                                    val lastIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                                    listState.animateScrollToItem(lastIdx)
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "النزول لآخر رسالة",
                                tint = colors.accent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    if (newMessagesWhileScrolled > 0) {
                        Surface(
                            shape = CircleShape,
                            color = colors.accent,
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Text(
                                text = if (newMessagesWhileScrolled > 99) "99+" else "$newMessagesWhileScrolled",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        // Reply / Edit Preview Strip
        if (replyingTo != null || editingMsg != null) {
            Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (editingMsg != null) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (editingMsg != null) "تعديل الرسالة" else "رد على رسالة",
                            color = colors.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val preview = editingMsg?.text ?: replyingTo?.let {
                            when (it.kind) {
                                MessageKind.VOICE -> "🎤 رسالة صوتية"
                                MessageKind.IMAGE -> "🖼️ صورة"
                                MessageKind.VIDEO -> "🎬 فيديو"
                                MessageKind.FILE -> "📎 ${FileMediaHelper.parseLocalRef(it.text)?.name ?: "ملف"}"
                                MessageKind.LOCATION -> "📍 موقع جغرافي"
                                MessageKind.CONTACT -> "👤 بطاقة جهة اتصال"
                                MessageKind.TEXT -> it.text
                            }
                        }.orEmpty()
                        Text(preview, color = colors.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(
                        onClick = {
                            replyingTo = null
                            editingMsg = null
                            draft = ""
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "إلغاء", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Composer Bar (Image + Input + Voice Note / Send)
        Surface(
            color = colors.surface,
            shadowElevation = 8.dp,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showAttachDialog = true }) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = "إرفاق صورة أو كاميرا أو ملف", tint = colors.accent)
                }
                IconButton(onClick = { showQuickRepliesDialog = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Bolt, contentDescription = "ردود سريعة", tint = WaslGold, modifier = Modifier.size(20.dp))
                }

                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        onDraftChanged(it)
                        onTypingChanged(it.isNotBlank())
                    },
                    placeholder = {
                        val recMin = voiceRecordingSeconds / 60
                        val recSec = voiceRecordingSeconds % 60
                        val recTimer = String.format("%02d:%02d", recMin, recSec)
                        Text(
                            text = if (isRecordingVoice) "🔴 جاري التسجيل $recTimer — اضغط للإيقاف" else "رسالة...",
                            color = if (isRecordingVoice) RejectRed else colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (isRecordingVoice) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.bg,
                        unfocusedContainerColor = colors.bg,
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    maxLines = 4,
                    modifier = Modifier.weight(1f)
                )

                Spacer(Modifier.width(6.dp))

                if (draft.trim().isNotEmpty()) {
                    IconButton(
                        onClick = { showScheduleDialog = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = "جدولة الإرسال", tint = WaslGold, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = {
                            val trimmed = draft.trim()
                            val editTarget = editingMsg
                            if (editTarget != null) {
                                onEditMessage(editTarget.id, trimmed)
                                editingMsg = null
                            } else {
                                val r = replyingTo
                                val rPreview = r?.let {
                                    when (it.kind) {
                                        MessageKind.VOICE -> "🎤 رسالة صوتية"
                                        MessageKind.IMAGE -> "🖼️ صورة"
                                        MessageKind.VIDEO -> "🎬 فيديو"
                                        MessageKind.FILE -> "📎 ${FileMediaHelper.parseLocalRef(it.text)?.name ?: "ملف"}"
                                        MessageKind.LOCATION -> "📍 موقع جغرافي"
                                        MessageKind.CONTACT -> "👤 بطاقة جهة اتصال"
                                        MessageKind.TEXT -> it.text.take(60)
                                    }
                                }
                                onSendMessage(trimmed, r?.id, rPreview)
                                replyingTo = null
                            }
                            draft = ""
                            onDraftChanged("")
                        },
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.primary)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "إرسال", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                } else {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleVoiceRecord()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isRecordingVoice) RejectRed else colors.primary)
                    ) {
                        Icon(
                            imageVector = if (isRecordingVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = "رسالة صوتية",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }

    // Message Long-Press Actions Sheet (React, Reply, Edit, Pin, Delete)
    actionTargetMsg?.let { msg ->
        WaslBottomSheet(
            title = "خيارات الرسالة",
            subtitle = if (msg.kind == MessageKind.TEXT) msg.text.take(40) else null,
            onDismiss = { actionTargetMsg = null },
            headerExtra = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("❤️", "👍", "🔥", "😂", "😮", "🙏").forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 24.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onReactMessage(msg.id, emoji)
                                    actionTargetMsg = null
                                }
                                .padding(6.dp)
                        )
                    }
                }
            }
        ) {
            MessageActionItem(Icons.AutoMirrored.Rounded.Reply, "رد على الرسالة", colors.textPrimary) {
                editingMsg = null
                replyingTo = msg
                actionTargetMsg = null
            }
            MessageActionItem(Icons.AutoMirrored.Rounded.Forward, "إعادة توجيه الرسالة", colors.accent) {
                forwardTargetMsg = msg
                actionTargetMsg = null
            }
            if (msg.kind == MessageKind.TEXT) {
                MessageActionItem(Icons.Rounded.ContentCopy, "نسخ النص", colors.textPrimary) {
                    clipboard.setText(AnnotatedString(msg.text))
                    Toast.makeText(ctx, "تم نسخ النص ✓", Toast.LENGTH_SHORT).show()
                    actionTargetMsg = null
                }
            }
            MessageActionItem(
                if (msg.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                if (msg.isStarred) "إزالة النجمة" else "تمييز بنجمة",
                WaslGold
            ) {
                onToggleStarMessage(msg.id)
                actionTargetMsg = null
            }
            if (msg.isFromMe && msg.kind == MessageKind.TEXT) {
                MessageActionItem(Icons.Rounded.Edit, "تعديل الرسالة", colors.textPrimary) {
                    replyingTo = null
                    editingMsg = msg
                    draft = msg.text
                    actionTargetMsg = null
                }
            }
            MessageActionItem(Icons.Rounded.CheckBox, "تحديد متعدد", colors.accent) {
                multiSelectIds = multiSelectIds + msg.id
                actionTargetMsg = null
            }
            MessageActionItem(Icons.Rounded.PushPin, "تثبيت في أعلى المحادثة", WaslGold) {
                onPinMessage(msg.id)
                actionTargetMsg = null
            }
            MessageActionItem(Icons.Rounded.Delete, "حذف لدي فقط", RejectRed) {
                onDeleteMessage(msg.id, false)
                actionTargetMsg = null
            }
            if (msg.isFromMe) {
                MessageActionItem(Icons.Rounded.Delete, "حذف لدى الطرفين", RejectRed) {
                    onDeleteMessage(msg.id, true)
                    actionTargetMsg = null
                }
            }
        }
    }

    // Security Verification + Self-Destruct Timer + Block Dialog
    if (showSecurityDialog) {
        WaslAlertSheet(
            onDismissRequest = { showSecurityDialog = false },
            containerColor = colors.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, null, tint = WaslGold)
                    Spacer(Modifier.width(8.dp))
                    Text("أمان وتشفير وَصل", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "جميع رسائلك ومكالماتك وصورك محمية بالكامل بين جهازيكما ولا يمكن لأي طرف ثالث الاطلاع عليها.",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showSecurityDialog = false
                                showSafetyNumberSheet = true
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.VerifiedUser, null, tint = if (isPeerVerified) AcceptGreen else colors.accent, modifier = Modifier.size(16.dp))
                                Text(
                                    if (isPeerVerified) "جهة اتصال موثّقة ✓ — عرض رمز QR" else "عرض رقم الأمان ورمز التحقق (QR)",
                                    color = if (isPeerVerified) AcceptGreen else colors.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = safetyNumber ?: "اضغط لعرض رمز التحقق الكامل",
                                color = colors.textPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Timer, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("الرسائل ذاتية التدمير:", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "إيقاف", 15 to "15ث", 60 to "1د", 3600 to "1س").forEach { (sec, label) ->
                            FilterChip(
                                selected = selfDestructSeconds == sec,
                                onClick = { onSetSelfDestructSeconds(sec) },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSecurityDialog = false }) {
                    Text("حسنًا", color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onToggleBlock()
                    showSecurityDialog = false
                }) {
                    Icon(Icons.Rounded.Block, null, tint = RejectRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPeerBlocked) "إلغاء الحظر" else "حظر", color = RejectRed)
                }
            }
        )
    }

    // Contact Profile Dialog (Telegram-style peer info sheet)
    if (showProfileDialog) {
        val sharedImages = remember(messages) { messages.count { it.kind == MessageKind.IMAGE } }
        val sharedFiles = remember(messages) { messages.count { it.kind == MessageKind.FILE } }
        val sharedVoice = remember(messages) { messages.count { it.kind == MessageKind.VOICE } }
        WaslAlertSheet(
            onDismissRequest = { showProfileDialog = false },
            containerColor = colors.surface,
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WaslAvatar(
                        seed = peerPhone,
                        name = peerName,
                        size = 84.dp,
                        avatarRef = peerAvatarBase64,
                        isOnline = isPeerOnline,
                        borderBg = colors.surface
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = peerName.ifBlank { peerPhone },
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    )
                    if (peerUsername.isNotBlank()) {
                        Text("@$peerUsername", color = colors.accent, fontSize = 13.sp)
                    }
                    Text(
                        text = peerPhone,
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (peerBio.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("النبذة التعريفية", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                                Text(peerBio, color = colors.textPrimary, fontSize = 13.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$sharedImages", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("صور", color = colors.textSecondary, fontSize = 11.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$sharedFiles", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("ملفات", color = colors.textSecondary, fontSize = 11.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$sharedVoice", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("صوتيات", color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }

                    HorizontalDivider(color = colors.divider)

                    MessageActionItem(Icons.Rounded.Call, "مكالمة صوتية", AcceptGreen) {
                        showProfileDialog = false
                        onStartAudioCall()
                    }
                    MessageActionItem(Icons.Rounded.Videocam, "مكالمة فيديو HD", colors.accent) {
                        showProfileDialog = false
                        onStartVideoCall()
                    }
                    MessageActionItem(Icons.Rounded.NotificationsOff, if (isPeerMuted) "إلغاء كتم الإشعارات" else "كتم إشعارات المحادثة", colors.textPrimary) {
                        onToggleMute()
                        showProfileDialog = false
                    }
                    MessageActionItem(Icons.Rounded.Shield, "التحقق من رمز الأمان", WaslGold) {
                        showProfileDialog = false
                        showSecurityDialog = true
                    }
                    MessageActionItem(Icons.Rounded.Block, if (isPeerBlocked) "إلغاء حظر المستخدم" else "حظر المستخدم", RejectRed) {
                        onToggleBlock()
                        showProfileDialog = false
                    }
                    MessageActionItem(Icons.Rounded.Delete, "مسح سجل المحادثة بالكامل", RejectRed) {
                        onClearChatHistory()
                        showProfileDialog = false
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProfileDialog = false }) {
                    Text("إغلاق", color = colors.accent)
                }
            }
        )
    }

    // Telegram-Style Modern Attachment Sheet (2x3 Colorful Grid)
    if (showAttachDialog) {
        WaslBottomSheet(
            title = "إرسال مرفق",
            onDismiss = { showAttachDialog = false },
            allowExpandToggle = false
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AttachGridItem(Icons.Rounded.Image, "صورة", colors.accent) {
                    showAttachDialog = false
                    editImageLauncher.launch("image/*")
                }
                AttachGridItem(Icons.Rounded.PhotoCamera, "كاميرا", AcceptGreen) {
                    showAttachDialog = false; onTakePhoto()
                }
                AttachGridItem(Icons.Rounded.VideoLibrary, "فيديو", Color(0xFFA855F7)) {
                    showAttachDialog = false; onPickVideo()
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AttachGridItem(Icons.Rounded.Description, "ملف", WaslGold) {
                    showAttachDialog = false; onPickFile()
                }
                AttachGridItem(Icons.Rounded.LocationOn, "موقع", Color(0xFFEF4444)) {
                    showAttachDialog = false; showLocationDialog = true
                }
                AttachGridItem(Icons.Rounded.Person, "جهة اتصال", Color(0xFF0EA5E9)) {
                    showAttachDialog = false; showContactCardDialog = true
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AttachGridItem(Icons.Rounded.Image, "ألبوم صور", Color(0xFF10B981)) {
                    showAttachDialog = false; albumPickerLauncher.launch("image/*")
                }
                AttachGridItem(Icons.Rounded.Videocam, "فيديو دائري", Color(0xFFEC4899)) {
                    showAttachDialog = false; videoNoteLauncher.launch("video/*")
                }
                AttachGridItem(Icons.Rounded.DoneAll, "قائمة مهام", Color(0xFF6366F1)) {
                    showAttachDialog = false; showChecklistDialog = true
                }
            }
        }
    }

    if (showChecklistDialog) {
        var checklistTitle by remember { mutableStateOf("") }
        var checklistLines by remember { mutableStateOf("") }
        WaslBottomSheet(
            title = "إنشاء قائمة مهام تفاعلية",
            subtitle = "اكتب كل مهمة في سطر منفصل ليتمكن الطرفان من تعليمها",
            onDismiss = { showChecklistDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = checklistTitle,
                    onValueChange = { checklistTitle = it },
                    label = { Text("عنوان القائمة (مثلاً: مهام اليوم)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = checklistLines,
                    onValueChange = { checklistLines = it },
                    label = { Text("البنود (كل بند في سطر)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = checklistLines.isNotBlank(),
                    onClick = {
                        val items = checklistLines.lines()
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .map { false to it }
                        if (items.isNotEmpty()) {
                            val encoded = com.example.webrtccall.ui.components.WaslRichChatCodec.encodeChecklist(
                                checklistTitle.ifBlank { "قائمة مهام" },
                                items
                            )
                            onSendMessage(encoded, null, null)
                            showChecklistDialog = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("إرسال القائمة", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Forward Message Sheet
    forwardTargetMsg?.let { msgToForward ->
        WaslBottomSheet(
            title = "إعادة توجيه إلى...",
            onDismiss = { forwardTargetMsg = null }
        ) {
            if (forwardTargets.isEmpty()) {
                Text("لا توجد محادثات أخرى متاحة حاليًا.", color = colors.textSecondary, fontSize = 13.sp)
            } else {
                forwardTargets.forEach { (phone, name) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onForwardMessage(msgToForward, phone, name)
                                forwardTargetMsg = null
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WaslAvatar(seed = phone, name = name, size = 38.dp, borderBg = colors.surface)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(name, color = colors.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(phone, color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }

    // Beautiful Confirmation & Preview Dialog before sending ANY attachment or voice note (with optional Caption)
    pendingAttachment?.let { pending ->
        var captionDraft by remember(pending) { mutableStateOf("") }
        val kindTitle = when (pending.kind) {
            MessageKind.IMAGE -> "تأكيد إرسال الصورة"
            MessageKind.VIDEO -> "تأكيد إرسال الفيديو"
            MessageKind.VOICE -> "معاينة وتأكيد التسجيل الصوتي"
            MessageKind.FILE -> "تأكيد إرسال الملف"
            MessageKind.LOCATION -> "تأكيد إرسال الموقع"
            MessageKind.CONTACT -> "تأكيد إرسال بطاقة الاتصال"
            MessageKind.TEXT -> "تأكيد الإرسال"
        }
        WaslAlertSheet(
            onDismissRequest = onCancelPendingAttachment,
            containerColor = colors.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = WaslGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(kindTitle, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (pending.previewBitmap != null) {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = pending.previewBitmap.asImageBitmap(),
                                contentDescription = pending.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 140.dp, max = 220.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            if (pending.kind == MessageKind.VIDEO) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                    } else if (pending.kind == MessageKind.VOICE) {
                        val isPreviewPlaying = playingVoiceMsgId == "__pending_voice__"
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconButton(
                                    onClick = onPreviewPendingVoice,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary)
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "استماع",
                                        tint = Color.White
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pending.displayName, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(
                                        text = if (isPreviewPlaying) "جارٍ تشغيل المعاينة..." else "اضغط للاستماع قبل الإرسال",
                                        color = colors.accent,
                                        fontSize = 12.sp
                                    )
                                }
                                Icon(Icons.Rounded.GraphicEq, null, tint = colors.accent)
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(WaslGold.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Description, null, tint = WaslGold, modifier = Modifier.size(24.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pending.displayName, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (pending.sizeLabel.isNotBlank()) {
                                        Text(pending.sizeLabel, color = colors.textSecondary, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primary.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = "سيتم تشفيره وإرساله إلى: ${peerName.ifBlank { peerPhone }}",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (pending.sizeLabel.isNotBlank() && pending.kind != MessageKind.FILE) {
                                Text(
                                    text = "${pending.displayName} • ${pending.sizeLabel}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (pending.kind == MessageKind.IMAGE || pending.kind == MessageKind.VIDEO) {
                        OutlinedTextField(
                            value = captionDraft,
                            onValueChange = { if (it.length <= 200) captionDraft = it },
                            label = { Text("إضافة تعليق اختياري (Caption)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmPendingWithCaption(captionDraft.trim()) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AcceptGreen)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تأكيد وإرسال", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelPendingAttachment) {
                    Text("إلغاء وحذف", color = RejectRed)
                }
            }
        )
    }

    // Scheduled & Silent Send Dialog
    if (showScheduleDialog && draft.trim().isNotEmpty()) {
        WaslAlertSheet(
            onDismissRequest = { showScheduleDialog = false },
            containerColor = colors.surface,
            title = { Text("خيارات الإرسال الذكي", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MessageActionItem(Icons.Rounded.NotificationsOff, "إرسال صامت (بدون رنين عند الطرف الآخر)", WaslGold) {
                        onSendSilentMessage(draft.trim())
                        draft = ""
                        onDraftChanged("")
                        showScheduleDialog = false
                        Toast.makeText(ctx, "تم الإرسال الصامت", Toast.LENGTH_SHORT).show()
                    }
                    HorizontalDivider(color = colors.divider)
                    Text("أو جدولة الإرسال التلقائي:", color = colors.textSecondary, fontSize = 12.sp)
                    listOf(1 to "بعد دقيقة واحدة", 5 to "بعد 5 دقائق", 15 to "بعد 15 دقيقة", 60 to "بعد ساعة").forEach { (mins, label) ->
                        MessageActionItem(Icons.Rounded.Schedule, label, colors.accent) {
                            onScheduleMessage(draft.trim(), mins)
                            draft = ""
                            onDraftChanged("")
                            showScheduleDialog = false
                            Toast.makeText(ctx, "تمت الجدولة ($label)", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showScheduleDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }

    // Quick Replies Picker & Creator Dialog
    if (showQuickRepliesDialog) {
        var newReply by remember { mutableStateOf("") }
        WaslAlertSheet(
            onDismissRequest = { showQuickRepliesDialog = false },
            containerColor = colors.surface,
            title = { Text("الردود السريعة الجاهزة ⚡", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickReplies.forEach { qr ->
                        Surface(
                            color = colors.bg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().clickable {
                                onSendMessage(qr, null, null)
                                showQuickRepliesDialog = false
                            }
                        ) {
                            Text(qr, color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                        }
                    }
                    HorizontalDivider(color = colors.divider)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newReply,
                            onValueChange = { newReply = it },
                            label = { Text("إضافة رد سريع جديد") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newReply.trim().isNotEmpty()) {
                                    onAddQuickReply(newReply.trim())
                                    newReply = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                        ) {
                            Text("+", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuickRepliesDialog = false }) { Text("إغلاق", color = colors.textSecondary) }
            }
        )
    }

    // Location Share Dialog
    if (showLocationDialog) {
        var locLabel by remember { mutableStateOf("") }
        WaslAlertSheet(
            onDismissRequest = { showLocationDialog = false },
            containerColor = colors.surface,
            title = { Text("مشاركة الموقع الجغرافي", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = locLabel,
                    onValueChange = { locLabel = it },
                    label = { Text("اسم المكان أو رابط الخريطة") },
                    placeholder = { Text("مثال: وسط المدينة / 31.5017, 34.4668") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (locLabel.trim().isNotEmpty()) {
                            onSendLocationMessage(locLabel.trim())
                            showLocationDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("إرسال الموقع", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationDialog = false }) { Text("إلغاء", color = colors.textSecondary) }
            }
        )
    }

    // Contact Card Share Dialog (Pick from Wasl Friends OR Enter Manually)
    if (showContactCardDialog) {
        var cName by remember { mutableStateOf("") }
        var cPhone by remember { mutableStateOf("") }
        WaslAlertSheet(
            onDismissRequest = { showContactCardDialog = false },
            containerColor = colors.surface,
            title = { Text("مشاركة بطاقة جهة اتصال", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (availableContacts.isNotEmpty()) {
                        Text("اختر بسرعة من أصدقائك على وَصل:", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        LazyColumn(modifier = Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(availableContacts.take(15), key = { it.userId }) { friend ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.bg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSendContactCard(friend.name, friend.userId)
                                            showContactCardDialog = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        WaslAvatar(seed = friend.userId, name = friend.name, size = 30.dp, avatarRef = friend.avatarBase64, borderBg = colors.bg)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(friend.name, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text(friend.userId, color = colors.textSecondary, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = colors.divider)
                    }
                    OutlinedTextField(value = cName, onValueChange = { cName = it }, label = { Text("أو أدخل الاسم يدويًا") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cPhone, onValueChange = { cPhone = it }, label = { Text("رقم الجوال") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (cName.trim().isNotEmpty() && cPhone.filter { it.isDigit() }.length >= 7) {
                            onSendContactCard(cName.trim(), cPhone.trim())
                            showContactCardDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("إرسال البطاقة", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showContactCardDialog = false }) { Text("إلغاء", color = colors.textSecondary) }
            }
        )
    }

    // Multi-Select Forward Sheet
    if (showMultiForwardSheet && multiSelectIds.isNotEmpty()) {
        WaslBottomSheet(
            title = "إعادة توجيه (${multiSelectIds.size} رسالة)",
            subtitle = "اختر المحادثة المستلمة",
            onDismiss = { showMultiForwardSheet = false }
        ) {
            if (forwardTargets.isEmpty()) {
                Text("لا توجد محادثات متاحة حاليًا", color = colors.textSecondary, fontSize = 13.sp)
            } else {
                forwardTargets.take(25).forEach { (phone, name) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onForwardMultipleMessages(multiSelectIds, phone, name)
                                multiSelectIds = emptySet()
                                showMultiForwardSheet = false
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WaslAvatar(seed = phone, name = name, size = 38.dp, borderBg = colors.surface)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(name, color = colors.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(phone, color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }

    // Quick Image Editor Sheet (Rotate, Crop, Quality, Caption) before sending
    editingImageUri?.let { uri ->
        QuickImageEditorSheet(
            imageUri = uri,
            onDismiss = { editingImageUri = null },
            onSendEdited = { base64Webp, caption ->
                onSendEditedImage(base64Webp, caption)
                editingImageUri = null
            }
        )
    }

    // Shared Media Gallery Sheet (Media / Files / Links / Voice)
    if (showSharedMediaSheet) {
        val sharedEntries = remember(messages) {
            buildList {
                messages.asReversed().forEach { m ->
                    when (m.kind) {
                        MessageKind.IMAGE -> add(SharedMediaEntry(m.id, "IMAGE", m.text, "صورة"))
                        MessageKind.VIDEO -> add(SharedMediaEntry(m.id, "VIDEO", m.text, "فيديو"))
                        MessageKind.FILE -> add(SharedMediaEntry(m.id, "FILE", m.text, m.text.substringAfterLast('/').ifBlank { "ملف مرفق" }))
                        MessageKind.VOICE -> add(SharedMediaEntry(m.id, "VOICE", m.text, if (m.isFromMe) "رسالتك الصوتية" else peerName, m.durationSec))
                        MessageKind.TEXT -> {
                            LinkPreviewFetcher.extractAllUrls(m.text).forEachIndexed { idx, url ->
                                add(SharedMediaEntry("${m.id}_link_$idx", "LINK", url, url))
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
        SharedMediaGallerySheet(
            title = peerName,
            entries = sharedEntries,
            onOpenImage = { bmp ->
                showSharedMediaSheet = false
                fullScreenBitmap = bmp
            },
            onOpenUrl = { url ->
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            },
            onOpenFile = { entry ->
                FileMediaHelper.openDocument(ctx, entry.refOrText)
            },
            onDismiss = { showSharedMediaSheet = false }
        )
    }

    // Safety Number & Visual QR Pattern Verification Sheet
    if (showSafetyNumberSheet && safetyNumberBundle != null) {
        SafetyNumberSheet(
            peerName = peerName,
            bundle = safetyNumberBundle,
            isVerified = isPeerVerified,
            onToggleVerified = onTogglePeerVerified,
            onDismiss = { showSafetyNumberSheet = false }
        )
    }

    // Full-Screen Pinch-to-Zoom Image Gallery Viewer (with Prev/Next + Double-Tap Zoom + Save)
    fullScreenBitmap?.let { bmp ->
        val galleryBitmaps = remember(messages, bmp) {
            val decoded = messages
                .filter { it.kind == MessageKind.IMAGE }
                .mapNotNull { ImageMediaHelper.decodeMediaToBitmap(ctx, it.id, it.text) }
            if (decoded.any { it === bmp }) decoded else listOf(bmp) + decoded
        }
        val initialIdx = galleryBitmaps.indexOfFirst { it === bmp }.coerceAtLeast(0)
        PinchToZoomImageViewerDialog(
            bitmaps = galleryBitmaps,
            initialIndex = initialIdx,
            onDismiss = { fullScreenBitmap = null }
        )
    }
}

@Composable
private fun MessageActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WaslMessageBubble(
    message: DirectMessage,
    fontScale: Float,
    bubbleCornerDp: Int = 16,
    isPlayingVoice: Boolean,
    voicePlaybackSpeed: Float,
    voicePlaybackProgress: Float,
    isUploading: Boolean,
    uploadPercent: Int?,
    onLongPress: () -> Unit,
    onDoubleTapReact: () -> Unit = {},
    onSwipeReply: () -> Unit,
    onJumpToReply: (String) -> Unit = {},
    onOpenImageFullScreen: (Bitmap) -> Unit,
    onTogglePlayVoice: () -> Unit,
    onCycleVoiceSpeed: () -> Unit,
    onEditMessageInline: (String, String) -> Unit = { _, _ -> },
    linkPreviewsEnabled: Boolean = true,
    isPeerVerified: Boolean = false
) {
    val colors = LocalWaslColors.current
    val ctx = LocalContext.current
    val timeText = remember(message.timestampMillis, com.example.webrtccall.ui.TimeFormatHelper.use24Hour) {
        com.example.webrtccall.ui.TimeFormatHelper.formatClockTime(message.timestampMillis)
    }
    SwipeToReplyContainer(
        onReply = onSwipeReply
    ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromMe) Arrangement.End else Arrangement.Start
    ) {
        Column(horizontalAlignment = if (message.isFromMe) Alignment.End else Alignment.Start) {
            Surface(
                color = if (message.isFromMe) colors.outgoingBubble else colors.incomingBubble,
                shape = RoundedCornerShape(
                    topStart = bubbleCornerDp.dp,
                    topEnd = bubbleCornerDp.dp,
                    bottomStart = if (message.isFromMe) bubbleCornerDp.dp else 4.dp,
                    bottomEnd = if (message.isFromMe) 4.dp else bubbleCornerDp.dp
                ),
                modifier = Modifier
                    .widthIn(min = 90.dp, max = 290.dp)
                    .combinedClickable(
                        onClick = {
                            when (message.kind) {
                                MessageKind.VOICE -> onTogglePlayVoice()
                                MessageKind.FILE, MessageKind.VIDEO -> FileMediaHelper.openDocument(ctx, message.text)
                                else -> {}
                            }
                        },
                        onLongClick = onLongPress,
                        onDoubleClick = onDoubleTapReact
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (!message.replyToPreview.isNullOrBlank()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { message.replyToId?.let { onJumpToReply(it) } }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(26.dp)
                                        .background(colors.accent)
                                )
                                Text(
                                    text = message.replyToPreview,
                                    color = colors.accent,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    when (message.kind) {
                        MessageKind.TEXT -> {
                            val cleanText = message.text.removePrefix("[SILENT]").trim()
                            val checklist = remember(cleanText) { com.example.webrtccall.ui.components.WaslRichChatCodec.parseChecklist(cleanText) }
                            val album = remember(cleanText) { com.example.webrtccall.ui.components.WaslRichChatCodec.parseAlbum(cleanText) }
                            val vidNote = remember(cleanText) { com.example.webrtccall.ui.components.WaslRichChatCodec.parseVideoNote(cleanText) }
                            when {
                                checklist != null -> {
                                    com.example.webrtccall.ui.components.WaslChecklistBubble(
                                        data = checklist,
                                        textColor = colors.textPrimary,
                                        onToggleItem = { idx ->
                                            val updated = com.example.webrtccall.ui.components.WaslRichChatCodec.toggleChecklistItem(cleanText, idx)
                                            if (updated != null) onEditMessageInline(message.id, updated)
                                        }
                                    )
                                }
                                album != null -> {
                                    com.example.webrtccall.ui.components.WaslMediaAlbumBubble(
                                        data = album,
                                        textColor = colors.textPrimary,
                                        onOpenPhoto = { ref ->
                                            val bytes = com.example.webrtccall.data.EncryptedMediaStore.readDecryptedBytes(ctx, ref)
                                            val bmp = bytes?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
                                            if (bmp != null) onOpenImageFullScreen(bmp)
                                        }
                                    )
                                }
                                vidNote != null -> {
                                    com.example.webrtccall.ui.components.WaslVideoNoteBubble(
                                        data = vidNote,
                                        onPlay = { ref ->
                                            runCatching {
                                                ctx.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(ref))
                                                        .setDataAndType(Uri.parse(ref), "video/*")
                                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                )
                                            }
                                        }
                                    )
                                }
                                else -> {
                                    com.example.webrtccall.ui.components.WaslRichFormattedText(
                                        text = cleanText,
                                        color = colors.textPrimary,
                                        fontSizeSp = 15f * fontScale
                                    )
                                    LinkPreviewCard(
                                        text = cleanText,
                                        enabled = linkPreviewsEnabled,
                                        isFromMe = message.isFromMe,
                                        allowAutoFetch = message.isFromMe || isPeerVerified,
                                        onOpenUrl = { url ->
                                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                        }
                                    )
                                }
                            }
                        }
                        MessageKind.LOCATION -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        runCatching {
                                            val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(message.text)}")
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(40.dp).clip(CircleShape).background(RejectRed.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.LocationOn, null, tint = RejectRed, modifier = Modifier.size(22.dp))
                                }
                                Column {
                                    Text("موقع جغرافي • اضغط للفتح في الخرائط", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(message.text, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                        MessageKind.CONTACT -> {
                            val parts = message.text.split("|", limit = 2)
                            val cName = parts.getOrNull(0).orEmpty().ifBlank { "جهة اتصال" }
                            val cPhone = parts.getOrNull(1).orEmpty()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                WaslAvatar(seed = cPhone.ifBlank { cName }, name = cName, size = 40.dp, borderBg = colors.surface)
                                Column {
                                    Text(cName, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(cPhone, color = colors.accent, fontSize = 12.sp)
                                }
                            }
                        }
                        MessageKind.VOICE -> {
                            VoiceNoteWaveformPlayer(
                                messageId = message.id,
                                title = if (message.isFromMe) "رسالتك الصوتية" else message.peerName.ifBlank { "رسالة صوتية" },
                                storedRef = message.text,
                                durationSec = message.durationSec,
                                isFromMe = message.isFromMe
                            )
                        }
                        MessageKind.IMAGE -> {
                            val bmp = remember(message.id) {
                                ImageMediaHelper.decodeMediaToBitmap(ctx, message.id, message.text)
                            }
                            Box(contentAlignment = Alignment.Center) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "صورة",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 120.dp, max = 230.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onOpenImageFullScreen(bmp) }
                                    )
                                } else {
                                    Text("🖼️ صورة", color = colors.textPrimary, fontSize = 14.sp)
                                }
                                if (isUploading) {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.Black.copy(alpha = 0.52f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(30.dp),
                                                strokeWidth = 3.dp,
                                                color = Color.White
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = if (uploadPercent != null) "جارٍ الرفع $uploadPercent%" else "جارٍ الرفع...",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        MessageKind.VIDEO -> {
                            val meta = remember(message.text) { FileMediaHelper.parseLocalRef(message.text) }
                            val sizeLabel = remember(meta) { FileMediaHelper.formatSize(meta?.sizeBytes ?: 0L) }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFA855F7).copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isUploading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp,
                                            color = Color(0xFFA855F7)
                                        )
                                    } else {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "تشغيل الفيديو", tint = Color(0xFFA855F7), modifier = Modifier.size(26.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = meta?.name ?: "مقطع فيديو",
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isUploading) "جارٍ الرفع..." else "${sizeLabel.ifBlank { "فيديو" }} • اضغط للتشغيل",
                                        color = colors.accent,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        MessageKind.FILE -> {
                            val meta = remember(message.text) { FileMediaHelper.parseLocalRef(message.text) }
                            val sizeLabel = remember(meta) { FileMediaHelper.formatSize(meta?.sizeBytes ?: 0L) }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(WaslGold.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isUploading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.5.dp,
                                            color = WaslGold
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Description, contentDescription = null, tint = WaslGold, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = meta?.name ?: "ملف",
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isUploading) "جارٍ الرفع..." else "${sizeLabel.ifBlank { "مستند" }} • اضغط للفتح",
                                        color = colors.accent,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(3.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (message.isStarred) {
                            Icon(Icons.Rounded.Star, null, tint = WaslGold, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(3.dp))
                        }
                        if (message.expiresAtMillis != null) {
                            Icon(Icons.Rounded.Timer, null, tint = WaslGold, modifier = Modifier.size(11.dp))
                            Spacer(Modifier.width(3.dp))
                        }
                        if (message.isEdited) {
                            Text("معدّلة • ", color = colors.textSecondary, fontSize = 10.sp)
                        }
                        Text(text = timeText, color = colors.textSecondary, fontSize = 10.sp)
                        if (message.isFromMe) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (message.isRead || message.isDelivered) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                contentDescription = null,
                                tint = if (message.isRead) AccentCyan else colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            if (!message.reaction.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.surface,
                    shadowElevation = 2.dp,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text(
                        text = message.reaction,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
    }
}

private fun formatRichText(raw: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < raw.length) {
        val ch = raw[i]
        if (ch == '*' || ch == '_' || ch == '`') {
            val end = raw.indexOf(ch, i + 1)
            if (end > i + 1) {
                val inner = raw.substring(i + 1, end)
                val style = when (ch) {
                    '*' -> SpanStyle(fontWeight = FontWeight.Bold)
                    '_' -> SpanStyle(fontStyle = FontStyle.Italic)
                    else -> SpanStyle(fontFamily = FontFamily.Monospace, background = Color.Black.copy(alpha = 0.22f))
                }
                withStyle(style) { append(inner) }
                i = end + 1
                continue
            }
        }
        append(ch)
        i++
    }
}

internal fun isSameCalendarDay(t1: Long, t2: Long): Boolean {
    val c1 = java.util.Calendar.getInstance().apply { timeInMillis = t1 }
    val c2 = java.util.Calendar.getInstance().apply { timeInMillis = t2 }
    return c1.get(java.util.Calendar.YEAR) == c2.get(java.util.Calendar.YEAR) &&
        c1.get(java.util.Calendar.DAY_OF_YEAR) == c2.get(java.util.Calendar.DAY_OF_YEAR)
}

internal fun formatChatDateDivider(timestampMillis: Long): String {
    val now = System.currentTimeMillis()
    if (isSameCalendarDay(timestampMillis, now)) return "اليوم"
    val yesterday = now - 86_400_000L
    if (isSameCalendarDay(timestampMillis, yesterday)) return "أمس"
    return SimpleDateFormat("dd MMM yyyy", Locale("ar")).format(Date(timestampMillis))
}

@Composable
private fun AttachGridItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val colors = LocalWaslColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(86.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
