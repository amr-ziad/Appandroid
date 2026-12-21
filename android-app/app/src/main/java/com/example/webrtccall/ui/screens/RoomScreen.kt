package com.example.webrtccall.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.compose.material.icons.rounded.PermMedia
import com.example.webrtccall.media.LinkPreviewFetcher
import com.example.webrtccall.ui.components.GlobalMiniAudioPlayerBar
import com.example.webrtccall.ui.components.PinchToZoomImageViewerDialog
import com.example.webrtccall.ui.components.SharedMediaEntry
import com.example.webrtccall.ui.components.SharedMediaGallerySheet
import com.example.webrtccall.ui.components.SwipeToReplyContainer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.MessageKind
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.model.RoomMessage
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.ui.components.WaslAlertSheet
import com.example.webrtccall.ui.components.WaslAvatar
import com.example.webrtccall.ui.components.WaslBottomSheet
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.WaslGold

@Composable
fun RoomScreen(
    room: ChatRoom,
    myPhone: String,
    availableContacts: List<OnlineUser> = emptyList(),
    isRecordingVoice: Boolean = false,
    voiceRecordingSeconds: Int = 0,
    playingVoiceMsgId: String? = null,
    onToggleRoomVoiceRecord: () -> Unit = {},
    onTogglePlayRoomVoice: (messageId: String, base64Audio: String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onSendTopicMessage: (text: String, topicName: String) -> Unit = { t, _ -> onSendMessage(t) },
    onPickRoomImage: () -> Unit = {},
    onPickRoomFile: () -> Unit = {},
    onCreatePoll: (question: String, options: List<String>) -> Unit,
    onCreateQuizPoll: (question: String, options: List<String>, correctIndex: Int) -> Unit = { q, o, _ -> onCreatePoll(q, o) },
    onVotePoll: (messageId: String, optionIndex: Int) -> Unit,
    onAddMember: (phone: String) -> Unit = {},
    onAddMembers: (phones: List<String>) -> Unit = { list -> list.forEach { onAddMember(it) } },
    onShareInviteCode: (roomName: String, inviteCode: String) -> Unit = { _, _ -> },
    onRemoveMember: (phone: String) -> Unit = {},
    onToggleAdmin: (phone: String) -> Unit = {},
    onUpdateRoomInfo: (name: String, description: String) -> Unit = { _, _ -> },
    onUpdateRoomSettings: (slowModeSec: Int, protectContent: Boolean) -> Unit = { _, _ -> },
    onUpdateRoomPermissions: (allowMedia: Boolean, allowPolls: Boolean, signMessages: Boolean, requireApproval: Boolean) -> Unit = { _, _, _, _ -> },
    onToggleMuteMember: (phone: String) -> Unit = {},
    onRevokeInviteCode: () -> Unit = {},
    onHandleJoinRequest: (phone: String, approve: Boolean) -> Unit = { _, _ -> },
    onPinRoomMessage: (messageId: String?) -> Unit = {},
    onDeleteRoomMessage: (messageId: String) -> Unit = {},
    onReactRoomMessage: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onAddRoomComment: (messageId: String, text: String) -> Unit = { _, _ -> },
    onLeaveOrDeleteRoom: () -> Unit = {},
    onAddTopic: (topicName: String) -> Unit = {},
    onStartGroupCall: (CallType) -> Unit = {}
) {
    val colors = LocalWaslColors.current
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var draft by remember { mutableStateOf("") }
    var activeTopic by remember(room.id) { mutableStateOf("عام") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRoomSearch by remember { mutableStateOf(false) }
    var roomSearchQuery by remember { mutableStateOf("") }
    var replyingToRoomMsg by remember { mutableStateOf<RoomMessage?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showAddMembersDialog by remember { mutableStateOf(false) }
    var showManageDialog by remember { mutableStateOf(false) }
    var showAttachDialog by remember { mutableStateOf(false) }
    var showAuditLogDialog by remember { mutableStateOf(false) }
    var selectedMsgForAction by remember { mutableStateOf<RoomMessage?>(null) }
    var commentTargetMsg by remember { mutableStateOf<RoomMessage?>(null) }

    val isOwner = room.ownerPhone == myPhone
    val isAdmin = isOwner || myPhone in room.admins
    val isMutedMe = !isAdmin && myPhone in room.mutedMembers
    val canPost = (!room.isChannel || isAdmin) && !isMutedMe
    val canAttach = isAdmin || room.allowMemberMedia
    val canPoll = isAdmin || room.allowMemberPolls
    val pinnedMsg = remember(room.messages, room.pinnedMessageId) {
        room.messages.firstOrNull { it.id == room.pinnedMessageId }
    }
    var showRoomSharedMedia by remember { mutableStateOf(false) }
    var roomViewerBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val topicMessages = remember(room.messages, activeTopic, room.topics, roomSearchQuery) {
        val base = if (room.topics.size <= 1) room.messages
        else room.messages.filter { it.topicName == activeTopic || (activeTopic == "عام" && it.topicName.isBlank()) }
        val q = roomSearchQuery.trim()
        if (q.isEmpty()) base else base.filter {
            it.text.contains(q, ignoreCase = true) || it.senderName.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .imePadding()
    ) {
        Surface(color = colors.surface, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 36.dp, bottom = 10.dp, start = 6.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع", tint = colors.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (room.isChannel) WaslGold else colors.primary)
                        .clickable { showManageDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (room.isChannel) Icons.Rounded.Campaign else Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = Color.White
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showManageDialog = true }
                ) {
                    Text(room.name, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = if (room.description.isNotBlank()) room.description
                        else if (room.isChannel) "قناة • ${room.memberCount} مشترك"
                        else "مجموعة • ${room.memberCount} عضو",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!room.isChannel) {
                    IconButton(onClick = { onStartGroupCall(CallType.AUDIO) }) {
                        Icon(Icons.Rounded.Call, contentDescription = "مكالمة جماعية صوتية", tint = AcceptGreen)
                    }
                    IconButton(onClick = { onStartGroupCall(CallType.VIDEO) }) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "مكالمة جماعية فيديو", tint = colors.accent)
                    }
                }
                if (isAdmin) {
                    IconButton(onClick = { showAddMembersDialog = true }) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = "إضافة أعضاء", tint = AcceptGreen)
                    }
                }
                Box {
                    IconButton(onClick = { showOverflowMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "خيارات المجموعة", tint = colors.textPrimary)
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("بحث داخل المجموعة") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.accent) },
                            onClick = {
                                showOverflowMenu = false
                                showRoomSearch = !showRoomSearch
                                if (!showRoomSearch) roomSearchQuery = ""
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("الوسائط المشتركة") },
                            leadingIcon = { Icon(Icons.Rounded.PermMedia, null, tint = colors.accent) },
                            onClick = {
                                showOverflowMenu = false
                                showRoomSharedMedia = true
                            }
                        )
                        if (canPost && canPoll) {
                            DropdownMenuItem(
                                text = { Text("إنشاء استطلاع رأي / اختبار") },
                                leadingIcon = { Icon(Icons.Rounded.Poll, null, tint = WaslGold) },
                                onClick = {
                                    showOverflowMenu = false
                                    showPollDialog = true
                                }
                            )
                        }
                        if (isAdmin) {
                            DropdownMenuItem(
                                text = { Text("إضافة أعضاء") },
                                leadingIcon = { Icon(Icons.Rounded.GroupAdd, null, tint = AcceptGreen) },
                                onClick = {
                                    showOverflowMenu = false
                                    showAddMembersDialog = true
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("إدارة ${if (room.isChannel) "القناة" else "المجموعة"} والصلاحيات") },
                            leadingIcon = { Icon(Icons.Rounded.AdminPanelSettings, null, tint = colors.textPrimary) },
                            onClick = {
                                showOverflowMenu = false
                                showManageDialog = true
                            }
                        )
                    }
                }
            }
        }

        GlobalMiniAudioPlayerBar()

        if (showRoomSearch) {
            Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = roomSearchQuery,
                    onValueChange = { roomSearchQuery = it },
                    placeholder = { Text("ابحث في رسائل المجموعة...", fontSize = 13.sp) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = {
                            roomSearchQuery = ""
                            showRoomSearch = false
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "إغلاق البحث")
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Topics & Slow-Mode / Protect-Content Strip
        if (room.topics.size > 1 || room.slowModeSeconds > 0 || room.protectContent) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface.copy(alpha = 0.7f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                room.topics.forEach { topic ->
                    FilterChip(
                        selected = activeTopic == topic,
                        onClick = { activeTopic = topic },
                        label = { Text("# $topic", fontSize = 11.sp) }
                    )
                }
                if (room.slowModeSeconds > 0) {
                    Text("⏱️ وضع بطيء ${room.slowModeSeconds}ث", color = WaslGold, fontSize = 11.sp)
                }
                if (room.protectContent) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, tint = AcceptGreen, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("محتوى محمي", color = AcceptGreen, fontSize = 11.sp)
                    }
                }
            }
        }

        // Pinned Message Banner in Room
        if (pinnedMsg != null) {
            Surface(color = colors.surface.copy(alpha = 0.94f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PushPin, null, tint = WaslGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("مثبّت في الأعلى", color = WaslGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(pinnedMsg.text.ifBlank { pinnedMsg.pollQuestion ?: "مرفق" }, color = colors.textPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (isAdmin) {
                        IconButton(onClick = { onPinRoomMessage(null) }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "إلغاء التثبيت", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Welcome Card for New Group/Channel with only Creator — Quick Add Friends / Phone / Invite
        if (isAdmin && room.memberCount <= 1) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (room.isChannel) "🎉 تم إنشاء القناة — اختر من تضيفه" else "🎉 تم إنشاء المجموعة — أضف من تختارهم",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "لم تتم إضافة أي شخص تلقائيًا. يمكنك الآن اختيار أصدقائك من وَصل أو إضافة رقم جوال أو مشاركة كود الدعوة.",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showAddMembersDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.GroupAdd, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إضافة أعضاء", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        if (room.inviteCode.isNotBlank()) {
                            Button(
                                onClick = { onShareInviteCode(room.name, room.inviteCode) },
                                colors = ButtonDefaults.buttonColors(containerColor = WaslGold.copy(alpha = 0.22f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, null, tint = WaslGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("مشاركة الدعوة", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(topicMessages, key = { _, it -> it.id }) { idx, msg ->
                val prev = topicMessages.getOrNull(idx - 1)
                if (prev == null || !isSameCalendarDay(prev.timestampMillis, msg.timestampMillis)) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                        Surface(shape = RoundedCornerShape(50), color = colors.surface.copy(alpha = 0.88f)) {
                            Text(
                                text = formatChatDateDivider(msg.timestampMillis),
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                SwipeToReplyContainer(
                    enabled = canPost,
                    onReply = { replyingToRoomMsg = msg }
                ) {
                    RoomMessageBubble(
                        message = msg,
                        isFromMe = msg.senderPhone == myPhone,
                        myPhone = myPhone,
                        isChannel = room.isChannel,
                        isPlayingVoice = playingVoiceMsgId == msg.id,
                        onTogglePlayVoice = {
                            val b64 = msg.mediaData
                            if (!b64.isNullOrBlank()) onTogglePlayRoomVoice(msg.id, b64)
                        },
                        onVote = { optIdx -> onVotePoll(msg.id, optIdx) },
                        onTapMessage = { selectedMsgForAction = msg },
                        onOpenComments = { commentTargetMsg = msg }
                    )
                }
            }
        }

        if (canPost) {
            replyingToRoomMsg?.let { rMsg ->
                Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Reply, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("رد على ${rMsg.senderName}", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(rMsg.text.take(50), color = colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { replyingToRoomMsg = null }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "إلغاء الرد", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canAttach) {
                        IconButton(onClick = { showAttachDialog = true }) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = "إرفاق صورة أو ملف", tint = colors.accent)
                        }
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            val recTimer = String.format("%02d:%02d", voiceRecordingSeconds / 60, voiceRecordingSeconds % 60)
                            Text(
                                text = if (isRecordingVoice) "🔴 تسجيل صوتي $recTimer — اضغط للإرسال"
                                else if (room.isChannel) "انشر في القناة..." else "رسالة للمجموعة...",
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
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    if (draft.trim().isNotEmpty() || !canAttach) {
                        IconButton(
                            onClick = {
                                val t = draft.trim()
                                if (t.isNotEmpty()) {
                                    val r = replyingToRoomMsg
                                    val finalBody = if (r != null) "↩️ ${r.senderName}: ${r.text.take(36)}\n$t" else t
                                    onSendTopicMessage(finalBody, activeTopic)
                                    replyingToRoomMsg = null
                                    draft = ""
                                }
                            },
                            modifier = Modifier.size(46.dp).clip(CircleShape).background(colors.primary)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "إرسال", tint = Color.White)
                        }
                    } else {
                        IconButton(
                            onClick = onToggleRoomVoiceRecord,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(if (isRecordingVoice) RejectRed else colors.primary)
                        ) {
                            Icon(
                                imageVector = if (isRecordingVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = "رسالة صوتية للمجموعة",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        } else {
            Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isMutedMe) "تم تقييدك مؤقتًا من الكتابة بواسطة المشرف" else "النشر في هذه القناة مخصص للمشرفين فقط",
                        color = if (isMutedMe) RejectRed else colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    // Room Attachment Dialog
    if (showAttachDialog) {
        WaslAlertSheet(
            onDismissRequest = { showAttachDialog = false },
            containerColor = colors.surface,
            title = { Text("إرسال مرفق للمجموعة", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showAttachDialog = false
                                onPickRoomImage()
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Image, null, tint = colors.accent)
                        Spacer(Modifier.width(12.dp))
                        Text("إرسال صورة من المعرض", color = colors.textPrimary, fontSize = 14.sp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showAttachDialog = false
                                onPickRoomFile()
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Description, null, tint = WaslGold)
                        Spacer(Modifier.width(12.dp))
                        Text("إرسال ملف أو مستند", color = colors.textPrimary, fontSize = 14.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAttachDialog = false }) {
                    Text("إغلاق", color = colors.textSecondary)
                }
            }
        )
    }

    // Room Members, Admins, Topics, Slow Mode, Protect Content & Invite Code Dialog
    if (showAddMembersDialog) {
        var mode by remember { mutableStateOf(0) } // 0 = أصدقاء وَصل, 1 = رقم جوال, 2 = دعوة
        var searchQuery by remember { mutableStateOf("") }
        var selectedPhones by remember { mutableStateOf<Set<String>>(emptySet()) }
        var manualPhone by remember { mutableStateOf("") }

        val candidates = remember(availableContacts, room.members, searchQuery) {
            val q = searchQuery.trim()
            availableContacts.filter { c ->
                val alreadyMember = room.members.any { CallStorage.phonesMatch(it, c.userId) } ||
                    CallStorage.phonesMatch(myPhone, c.userId)
                !alreadyMember && (q.isEmpty() || c.name.contains(q, ignoreCase = true) || c.userId.contains(q, ignoreCase = true))
            }
        }

        WaslAlertSheet(
            onDismissRequest = { showAddMembersDialog = false },
            containerColor = colors.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GroupAdd, null, tint = AcceptGreen, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (room.isChannel) "إضافة مشتركين للقناة" else "إضافة أعضاء للمجموعة",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = mode == 0,
                            onClick = { mode = 0 },
                            label = { Text("أصدقاء وَصل (${candidates.size})", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = mode == 1,
                            onClick = { mode = 1 },
                            label = { Text("إضافة رقم", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = mode == 2,
                            onClick = { mode = 2 },
                            label = { Text("دعوة بكود", fontSize = 11.sp) }
                        )
                    }

                    when (mode) {
                        0 -> {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("ابحث في أصدقائك على وَصل...", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (candidates.isEmpty()) {
                                Surface(shape = RoundedCornerShape(12.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "لا يوجد أصدقاء إضافيون متاحون حاليًا — يمكنك استخدام تبويب «إضافة رقم» أو «دعوة بكود».",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    candidates.forEach { friend ->
                                        val isChecked = friend.userId in selectedPhones
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isChecked) colors.primary.copy(alpha = 0.14f) else colors.bg,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    selectedPhones = if (isChecked) selectedPhones - friend.userId else selectedPhones + friend.userId
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = isChecked,
                                                    onCheckedChange = { checked ->
                                                        selectedPhones = if (checked) selectedPhones + friend.userId else selectedPhones - friend.userId
                                                    }
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                WaslAvatar(
                                                    seed = friend.userId,
                                                    name = friend.name,
                                                    size = 36.dp,
                                                    avatarRef = friend.avatarBase64,
                                                    isOnline = friend.isOnline,
                                                    borderBg = colors.bg
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(friend.name, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        text = if (friend.isOnline) "متصل الآن • ${friend.userId}" else friend.userId,
                                                        color = if (friend.isOnline) AcceptGreen else colors.textSecondary,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            Text(
                                "أدخل رقم الجوال لإضافته مباشرة إلى «${room.name}»:",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                            OutlinedTextField(
                                value = manualPhone,
                                onValueChange = { manualPhone = it },
                                label = { Text("رقم الجوال (مع أو بدون مقدمة)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        else -> {
                            Surface(shape = RoundedCornerShape(14.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("رمز الدعوة للانضمام المباشر", color = colors.textSecondary, fontSize = 12.sp)
                                    Text(
                                        text = room.inviteCode.ifBlank { "غير متوفر" },
                                        color = WaslGold,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                if (room.inviteCode.isNotBlank()) {
                                                    clipboard.setText(AnnotatedString(room.inviteCode))
                                                    Toast.makeText(ctx, "تم نسخ رمز الدعوة ✓", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.card)
                                        ) {
                                            Text("نسخ الرمز", color = colors.accent, fontSize = 12.sp)
                                        }
                                        Button(
                                            onClick = {
                                                if (room.inviteCode.isNotBlank()) {
                                                    onShareInviteCode(room.name, room.inviteCode)
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                                        ) {
                                            Icon(Icons.Rounded.Share, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("مشاركة الدعوة", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                when (mode) {
                    0 -> Button(
                        onClick = {
                            if (selectedPhones.isNotEmpty()) {
                                onAddMembers(selectedPhones.toList())
                                showAddMembersDialog = false
                            }
                        },
                        enabled = selectedPhones.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("إضافة (${selectedPhones.size})", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    1 -> Button(
                        onClick = {
                            if (manualPhone.trim().length >= 7) {
                                onAddMember(manualPhone.trim())
                                showAddMembersDialog = false
                            }
                        },
                        enabled = manualPhone.trim().length >= 7,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("إضافة الرقم", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    else -> TextButton(onClick = { showAddMembersDialog = false }) {
                        Text("تم", color = colors.accent, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMembersDialog = false }) {
                    Text("إغلاق", color = colors.textSecondary)
                }
            }
        )
    }

    if (showManageDialog) {
        var nameDraft by remember(room.name) { mutableStateOf(room.name) }
        var descDraft by remember(room.description) { mutableStateOf(room.description) }
        var newMemberPhone by remember { mutableStateOf("") }
        var newTopicName by remember { mutableStateOf("") }
        var slowSec by remember(room.slowModeSeconds) { mutableStateOf(room.slowModeSeconds) }
        var protect by remember(room.protectContent) { mutableStateOf(room.protectContent) }
        var allowMedia by remember(room.allowMemberMedia) { mutableStateOf(room.allowMemberMedia) }
        var allowPolls by remember(room.allowMemberPolls) { mutableStateOf(room.allowMemberPolls) }
        var signMsgs by remember(room.signChannelMessages) { mutableStateOf(room.signChannelMessages) }
        var reqApproval by remember(room.requireJoinApproval) { mutableStateOf(room.requireJoinApproval) }

        WaslAlertSheet(
            onDismissRequest = { showManageDialog = false },
            containerColor = colors.surface,
            title = { Text("إدارة ${if (room.isChannel) "القناة" else "المجموعة"}", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (room.inviteCode.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "رمز الدعوة: ${room.inviteCode}",
                                    color = WaslGold,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.clickable { clipboard.setText(AnnotatedString(room.inviteCode)) }
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        clipboard.setText(AnnotatedString(room.inviteCode))
                                        Toast.makeText(ctx, "تم نسخ رمز الدعوة ✓", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Text("نسخ", color = colors.accent, fontSize = 11.sp)
                                    }
                                    if (isAdmin) {
                                        IconButton(onClick = onRevokeInviteCode, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "تجديد الرمز", tint = RejectRed, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (isAdmin) {
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            label = { Text("الاسم") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = descDraft,
                            onValueChange = { descDraft = it },
                            label = { Text("الوصف") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (nameDraft.trim().isNotEmpty()) {
                                    onUpdateRoomInfo(nameDraft.trim(), descDraft.trim())
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                        ) {
                            Text("حفظ الاسم والوصف", color = Color.White, fontSize = 12.sp)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0 to "بدون بطء", 10 to "10ث", 30 to "30ث", 60 to "1د").forEach { (sec, lbl) ->
                                FilterChip(
                                    selected = slowSec == sec,
                                    onClick = {
                                        slowSec = sec
                                        onUpdateRoomSettings(sec, protect)
                                    },
                                    label = { Text(lbl, fontSize = 11.sp) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("حماية المحتوى (منع النسخ والتوجيه)", color = colors.textPrimary, fontSize = 12.sp)
                            Switch(checked = protect, onCheckedChange = {
                                protect = it
                                onUpdateRoomSettings(slowSec, it)
                            })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("السماح بالوسائط والملفات للأعضاء", color = colors.textPrimary, fontSize = 12.sp)
                            Switch(checked = allowMedia, onCheckedChange = {
                                allowMedia = it
                                onUpdateRoomPermissions(it, allowPolls, signMsgs, reqApproval)
                            })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("السماح بالاستطلاعات للأعضاء", color = colors.textPrimary, fontSize = 12.sp)
                            Switch(checked = allowPolls, onCheckedChange = {
                                allowPolls = it
                                onUpdateRoomPermissions(allowMedia, it, signMsgs, reqApproval)
                            })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("طلب موافقة المشرف عند الانضمام بالرمز", color = colors.textPrimary, fontSize = 12.sp)
                            Switch(checked = reqApproval, onCheckedChange = {
                                reqApproval = it
                                onUpdateRoomPermissions(allowMedia, allowPolls, signMsgs, it)
                            })
                        }
                        if (room.isChannel) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("توقيع اسم المشرف على المنشورات", color = colors.textPrimary, fontSize = 12.sp)
                                Switch(checked = signMsgs, onCheckedChange = {
                                    signMsgs = it
                                    onUpdateRoomPermissions(allowMedia, allowPolls, it, reqApproval)
                                })
                            }
                        }
                        if (room.pendingRequests.isNotEmpty()) {
                            HorizontalDivider(color = colors.divider)
                            Text("طلبات انضمام معلّقة (${room.pendingRequests.size})", color = WaslGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            room.pendingRequests.forEach { reqPhone ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(reqPhone, color = colors.textPrimary, fontSize = 12.sp)
                                    Row {
                                        TextButton(onClick = { onHandleJoinRequest(reqPhone, true) }) { Text("قبول", color = AcceptGreen, fontSize = 11.sp) }
                                        TextButton(onClick = { onHandleJoinRequest(reqPhone, false) }) { Text("رفض", color = RejectRed, fontSize = 11.sp) }
                                    }
                                }
                            }
                        }
                        TextButton(onClick = { showAuditLogDialog = true }) {
                            Icon(Icons.Rounded.History, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("سجل أحداث المشرفين (${room.recentActions.size})", color = colors.accent, fontSize = 12.sp)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newTopicName,
                                onValueChange = { newTopicName = it },
                                label = { Text("إضافة موضوع (#Topic)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (newTopicName.trim().isNotEmpty()) {
                                        onAddTopic(newTopicName.trim())
                                        newTopicName = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                            ) {
                                Text("+", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        HorizontalDivider(color = colors.divider)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newMemberPhone,
                                onValueChange = { newMemberPhone = it },
                                label = { Text("إضافة عضو برقم الجوال") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (newMemberPhone.filter { it.isDigit() }.length >= 7) {
                                        onAddMember(newMemberPhone.trim())
                                        newMemberPhone = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AcceptGreen)
                            ) {
                                Text("إضافة", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }

                    Text("الأعضاء (${room.members.size})", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    room.members.forEach { member ->
                        val memberIsOwner = member == room.ownerPhone
                        val memberIsAdmin = memberIsOwner || member in room.admins
                        val memberIsMuted = member in room.mutedMembers
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member, color = colors.textPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = when {
                                        memberIsOwner -> "المالك"
                                        memberIsAdmin -> "مشرف"
                                        memberIsMuted -> "مقيّد (مكتوم)"
                                        else -> "عضو"
                                    },
                                    color = when {
                                        memberIsMuted -> RejectRed
                                        memberIsAdmin -> WaslGold
                                        else -> colors.textSecondary
                                    },
                                    fontSize = 11.sp
                                )
                            }
                            if (isAdmin && !memberIsOwner) {
                                IconButton(onClick = { onToggleMuteMember(member) }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Rounded.MicOff,
                                        contentDescription = "كتم/فك كتم",
                                        tint = if (memberIsMuted) RejectRed else colors.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            if (isOwner && !memberIsOwner) {
                                IconButton(onClick = { onToggleAdmin(member) }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Rounded.AdminPanelSettings,
                                        contentDescription = "ترقية/إزالة مشرف",
                                        tint = if (memberIsAdmin) WaslGold else colors.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            if (isAdmin && !memberIsOwner) {
                                IconButton(onClick = { onRemoveMember(member) }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Rounded.PersonRemove,
                                        contentDescription = "إزالة العضو",
                                        tint = RejectRed,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = colors.divider)
                    Button(
                        onClick = {
                            showManageDialog = false
                            onLeaveOrDeleteRoom()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = RejectRed.copy(alpha = 0.16f))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ExitToApp, null, tint = RejectRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isOwner) "حذف ${if (room.isChannel) "القناة" else "المجموعة"} نهائيًا" else "مغادرة ${if (room.isChannel) "القناة" else "المجموعة"}", color = RejectRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showManageDialog = false }) {
                    Text("إغلاق", color = colors.accent)
                }
            }
        )
    }

    if (showPollDialog) {
        var question by remember { mutableStateOf("") }
        var opt1 by remember { mutableStateOf("") }
        var opt2 by remember { mutableStateOf("") }
        var opt3 by remember { mutableStateOf("") }
        var isQuiz by remember { mutableStateOf(false) }
        var correctIdx by remember { mutableStateOf(0) }

        WaslAlertSheet(
            onDismissRequest = { showPollDialog = false },
            containerColor = colors.surface,
            title = { Text(if (isQuiz) "إنشاء اختبار (Quiz)" else "إنشاء استطلاع رأي (Poll)", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("وضع الاختبار (إجابة صحيحة)", color = WaslGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Switch(checked = isQuiz, onCheckedChange = { isQuiz = it })
                    }
                    OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("السؤال") }, singleLine = true)
                    OutlinedTextField(value = opt1, onValueChange = { opt1 = it }, label = { Text("الخيار الأول") }, singleLine = true)
                    OutlinedTextField(value = opt2, onValueChange = { opt2 = it }, label = { Text("الخيار الثاني") }, singleLine = true)
                    OutlinedTextField(value = opt3, onValueChange = { opt3 = it }, label = { Text("الخيار الثالث (اختياري)") }, singleLine = true)
                    if (isQuiz) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "الأول", 1 to "الثاني", 2 to "الثالث").forEach { (idx, lbl) ->
                                FilterChip(selected = correctIdx == idx, onClick = { correctIdx = idx }, label = { Text("صح: $lbl", fontSize = 11.sp) })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val opts = listOf(opt1, opt2, opt3).map { it.trim() }.filter { it.isNotEmpty() }
                        if (question.isNotBlank() && opts.size >= 2) {
                            if (isQuiz) onCreateQuizPoll(question.trim(), opts, correctIdx.coerceIn(0, opts.lastIndex))
                            else onCreatePoll(question.trim(), opts)
                            showPollDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text(if (isQuiz) "نشر الاختبار" else "نشر الاستطلاع", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPollDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }

    if (showRoomSharedMedia) {
        val roomSharedEntries = remember(room.messages) {
            buildList {
                room.messages.asReversed().forEach { m ->
                    when (m.kind) {
                        MessageKind.IMAGE -> if (!m.mediaData.isNullOrBlank()) add(SharedMediaEntry(m.id, "IMAGE", m.mediaData, "صورة"))
                        MessageKind.VIDEO -> if (!m.mediaData.isNullOrBlank()) add(SharedMediaEntry(m.id, "VIDEO", m.mediaData, m.fileName ?: "فيديو"))
                        MessageKind.FILE -> if (!m.mediaData.isNullOrBlank()) add(SharedMediaEntry(m.id, "FILE", m.mediaData, m.fileName ?: "ملف مرفق"))
                        MessageKind.VOICE -> if (!m.mediaData.isNullOrBlank()) add(SharedMediaEntry(m.id, "VOICE", m.mediaData, m.senderName.ifBlank { "رسالة صوتية" }))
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
            title = room.name,
            entries = roomSharedEntries,
            onOpenImage = { bmp ->
                showRoomSharedMedia = false
                roomViewerBitmap = bmp
            },
            onOpenUrl = { url ->
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            },
            onOpenFile = { _ ->
                Toast.makeText(ctx, "افتح الملف من داخل المحادثة", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showRoomSharedMedia = false }
        )
    }

    roomViewerBitmap?.let { bmp ->
        PinchToZoomImageViewerDialog(
            bitmaps = listOf(bmp),
            initialIndex = 0,
            onDismiss = { roomViewerBitmap = null }
        )
    }

    // Room Message Actions Sheet (React, Reply, Copy, Comments, Pin, Delete)
    selectedMsgForAction?.let { msg ->
        WaslBottomSheet(
            title = "خيارات الرسالة",
            subtitle = msg.senderName,
            onDismiss = { selectedMsgForAction = null },
            headerExtra = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("❤️", "👍", "🔥", "😂", "👏").forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 24.sp,
                            modifier = Modifier.clip(CircleShape).clickable {
                                onReactRoomMessage(msg.id, emoji)
                                selectedMsgForAction = null
                            }.padding(6.dp)
                        )
                    }
                }
            }
        ) {
            if (canPost) {
                TextButton(
                    onClick = {
                        replyingToRoomMsg = msg
                        selectedMsgForAction = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.Reply, null, tint = colors.accent)
                        Spacer(Modifier.width(12.dp))
                        Text("رد على الرسالة", color = colors.textPrimary)
                    }
                }
            }
            if (msg.text.isNotBlank()) {
                TextButton(
                    onClick = {
                        if (room.protectContent && !isAdmin) {
                            Toast.makeText(ctx, "🔒 النسخ معطّل في هذه المجموعة المحمية", Toast.LENGTH_SHORT).show()
                        } else {
                            clipboard.setText(AnnotatedString(msg.text))
                            Toast.makeText(ctx, "تم نسخ النص ✓", Toast.LENGTH_SHORT).show()
                        }
                        selectedMsgForAction = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, tint = if (room.protectContent && !isAdmin) RejectRed else colors.textSecondary)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (room.protectContent && !isAdmin) "النسخ محمي ومقفل" else "نسخ النص",
                            color = if (room.protectContent && !isAdmin) RejectRed else colors.textPrimary
                        )
                    }
                }
            }
            TextButton(
                onClick = {
                    commentTargetMsg = msg
                    selectedMsgForAction = null
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.Comment, null, tint = colors.accent)
                    Spacer(Modifier.width(12.dp))
                    Text("التعليقات (${msg.comments.size})", color = colors.textPrimary)
                }
            }
            if (isAdmin) {
                TextButton(
                    onClick = {
                        onPinRoomMessage(msg.id)
                        selectedMsgForAction = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PushPin, null, tint = WaslGold)
                        Spacer(Modifier.width(12.dp))
                        Text("تثبيت في أعلى المجموعة", color = WaslGold)
                    }
                }
            }
            if (isAdmin || msg.senderPhone == myPhone) {
                TextButton(
                    onClick = {
                        onDeleteRoomMessage(msg.id)
                        selectedMsgForAction = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Delete, null, tint = RejectRed)
                        Spacer(Modifier.width(12.dp))
                        Text("حذف الرسالة", color = RejectRed)
                    }
                }
            }
        }
    }

    // Comments Thread Sheet
    commentTargetMsg?.let { target ->
        val freshMsg = room.messages.firstOrNull { it.id == target.id } ?: target
        var commentDraft by remember { mutableStateOf("") }
        WaslBottomSheet(
            title = "التعليقات (${freshMsg.comments.size})",
            subtitle = freshMsg.senderName,
            onDismiss = { commentTargetMsg = null }
        ) {
            if (freshMsg.comments.isEmpty()) {
                Text("لا توجد تعليقات بعد. كن أول من يعلّق!", color = colors.textSecondary, fontSize = 12.sp)
            } else {
                freshMsg.comments.forEach { c ->
                    Surface(color = colors.bg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(c, color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = { commentDraft = it },
                    label = { Text("اكتب تعليقًا...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (commentDraft.trim().isNotEmpty()) {
                            onAddRoomComment(freshMsg.id, commentDraft.trim())
                            commentDraft = ""
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("إرسال", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Admin Audit Log Dialog
    if (showAuditLogDialog) {
        WaslAlertSheet(
            onDismissRequest = { showAuditLogDialog = false },
            containerColor = colors.surface,
            title = { Text("سجل أحداث المشرفين", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                if (room.recentActions.isEmpty()) {
                    Text("لا توجد إجراءات إدارية مسجلة بعد.", color = colors.textSecondary, fontSize = 12.sp)
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        room.recentActions.forEach { act ->
                            Surface(color = colors.bg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("• $act", color = colors.textPrimary, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAuditLogDialog = false }) { Text("إغلاق", color = colors.accent) }
            }
        )
    }
}

@Composable
private fun RoomMessageBubble(
    message: RoomMessage,
    isFromMe: Boolean,
    myPhone: String,
    isChannel: Boolean = false,
    isPlayingVoice: Boolean = false,
    onTogglePlayVoice: () -> Unit = {},
    onVote: (Int) -> Unit,
    onTapMessage: () -> Unit = {},
    onOpenComments: () -> Unit = {}
) {
    val colors = LocalWaslColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isFromMe) colors.outgoingBubble else colors.incomingBubble,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .widthIn(min = 160.dp, max = 300.dp)
                .clickable(onClick = onTapMessage)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isFromMe) {
                    Text(message.senderName, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                }
                if (!message.pollQuestion.isNullOrBlank()) {
                    Text("📊 ${message.pollQuestion}", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    val totalVotes = message.pollOptions.sumOf { it.votes.size }.coerceAtLeast(1)
                    message.pollOptions.forEachIndexed { idx, opt ->
                        val votedByMe = myPhone in opt.votes
                        val ratio = opt.votes.size.toFloat() / totalVotes.toFloat()
                        val percent = (ratio * 100).toInt()
                        Surface(
                            color = if (votedByMe) AcceptGreen.copy(alpha = 0.12f) else colors.bg.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onVote(idx) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val isQuizCorrect = message.quizCorrectIndex == idx
                                    val anyVoted = message.pollOptions.any { myPhone in it.votes }
                                    Text(
                                        text = when {
                                            anyVoted && isQuizCorrect -> "✅ ${opt.label}"
                                            votedByMe -> "✓ ${opt.label}"
                                            else -> opt.label
                                        },
                                        color = if (votedByMe || (anyVoted && isQuizCorrect)) AcceptGreen else colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (votedByMe) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Text(
                                        text = "$percent% (${opt.votes.size})",
                                        color = if (votedByMe) AcceptGreen else colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = if (votedByMe) AcceptGreen else colors.primary,
                                    trackColor = colors.surface,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
                                )
                            }
                        }
                    }
                } else if (message.kind == MessageKind.VOICE && !message.mediaData.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onTogglePlayVoice)
                            .padding(vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlayingVoice) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "تشغيل الرسالة الصوتية",
                                tint = Color.White
                            )
                        }
                        Column {
                            Text(
                                text = message.text.ifBlank { "🎤 رسالة صوتية" },
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isPlayingVoice) "جارٍ التشغيل..." else "اضغط للاستماع",
                                color = colors.accent,
                                fontSize = 11.sp
                            )
                        }
                    }
                } else if (message.kind == MessageKind.IMAGE && !message.mediaData.isNullOrBlank()) {
                    val bmp = remember(message.id) {
                        runCatching {
                            val bytes = Base64.decode(message.mediaData, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }.getOrNull()
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "صورة في المجموعة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 220.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Text("🖼️ صورة", color = colors.textPrimary, fontSize = 14.sp)
                    }
                } else if (message.kind == MessageKind.FILE) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Description, null, tint = WaslGold, modifier = Modifier.size(22.dp))
                        Text(message.fileName ?: message.text.ifBlank { "ملف مرفق" }, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                } else {
                    Text(message.text, color = colors.textPrimary, fontSize = 15.sp)
                }

                if (message.reactions.isNotEmpty() || message.comments.isNotEmpty() || isChannel) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            message.reactions.forEach { (emoji, count) ->
                                Surface(shape = RoundedCornerShape(50), color = colors.surface.copy(alpha = 0.7f)) {
                                    Text("$emoji $count", fontSize = 11.sp, color = colors.textPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (message.comments.isNotEmpty() || isChannel) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable(onClick = onOpenComments)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Comment, null, tint = colors.accent, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("${message.comments.size}", color = colors.accent, fontSize = 11.sp)
                                }
                            }
                            if (isChannel) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Visibility, null, tint = colors.textSecondary, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("${message.viewsCount}", color = colors.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
