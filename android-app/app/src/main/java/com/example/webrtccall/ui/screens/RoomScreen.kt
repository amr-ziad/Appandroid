package com.example.webrtccall.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.webrtccall.model.RoomMessage
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.WaslGold

@Composable
fun RoomScreen(
    room: ChatRoom,
    myPhone: String,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onPickRoomImage: () -> Unit = {},
    onPickRoomFile: () -> Unit = {},
    onCreatePoll: (question: String, options: List<String>) -> Unit,
    onVotePoll: (messageId: String, optionIndex: Int) -> Unit,
    onAddMember: (phone: String) -> Unit = {},
    onRemoveMember: (phone: String) -> Unit = {},
    onToggleAdmin: (phone: String) -> Unit = {},
    onUpdateRoomInfo: (name: String, description: String) -> Unit = { _, _ -> },
    onStartGroupCall: (CallType) -> Unit = {}
) {
    val colors = LocalWaslColors.current
    var draft by remember { mutableStateOf("") }
    var showPollDialog by remember { mutableStateOf(false) }
    var showManageDialog by remember { mutableStateOf(false) }
    var showAttachDialog by remember { mutableStateOf(false) }

    val isOwner = room.ownerPhone == myPhone
    val isAdmin = isOwner || myPhone in room.admins
    val canPost = !room.isChannel || isAdmin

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
                        else if (room.isChannel) "قناة بث • ${room.memberCount} مشترك"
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
                if (canPost) {
                    IconButton(onClick = { showPollDialog = true }) {
                        Icon(Icons.Rounded.Poll, contentDescription = "استطلاع رأي", tint = WaslGold)
                    }
                }
                IconButton(onClick = { showManageDialog = true }) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = "إدارة المجموعة", tint = colors.textPrimary)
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
            items(room.messages, key = { it.id }) { msg ->
                RoomMessageBubble(
                    message = msg,
                    isFromMe = msg.senderPhone == myPhone,
                    myPhone = myPhone,
                    onVote = { optIdx -> onVotePoll(msg.id, optIdx) }
                )
            }
        }

        if (canPost) {
            Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showAttachDialog = true }) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = "إرفاق صورة أو ملف", tint = colors.accent)
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(
                                if (room.isChannel) "انشر في القناة..." else "رسالة للمجموعة...",
                                color = colors.textSecondary,
                                fontSize = 14.sp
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
                    IconButton(
                        onClick = {
                            val t = draft.trim()
                            if (t.isNotEmpty()) {
                                onSendMessage(t)
                                draft = ""
                            }
                        },
                        modifier = Modifier.size(46.dp).clip(CircleShape).background(colors.primary)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "إرسال", tint = Color.White)
                    }
                }
            }
        } else {
            Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                    Text("النشر في هذه القناة مخصص للمشرفين فقط", color = colors.textSecondary, fontSize = 12.sp)
                }
            }
        }
    }

    // Room Attachment Dialog
    if (showAttachDialog) {
        AlertDialog(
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

    // Room Members, Admins & Info Management Dialog
    if (showManageDialog) {
        var nameDraft by remember(room.name) { mutableStateOf(room.name) }
        var descDraft by remember(room.description) { mutableStateOf(room.description) }
        var newMemberPhone by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showManageDialog = false },
            containerColor = colors.surface,
            title = { Text("إدارة ${if (room.isChannel) "القناة" else "المجموعة"}", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                        items(room.members, key = { it }) { member ->
                            val memberIsOwner = member == room.ownerPhone
                            val memberIsAdmin = memberIsOwner || member in room.admins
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
                                            else -> "عضو"
                                        },
                                        color = if (memberIsAdmin) WaslGold else colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                if (isOwner && !memberIsOwner) {
                                    IconButton(onClick = { onToggleAdmin(member) }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            Icons.Rounded.AdminPanelSettings,
                                            contentDescription = "ترقية/إزالة مشرف",
                                            tint = if (memberIsAdmin) WaslGold else colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (isAdmin && !memberIsOwner) {
                                    IconButton(onClick = { onRemoveMember(member) }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            Icons.Rounded.PersonRemove,
                                            contentDescription = "إزالة العضو",
                                            tint = RejectRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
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

        AlertDialog(
            onDismissRequest = { showPollDialog = false },
            containerColor = colors.surface,
            title = { Text("إنشاء استطلاع رأي (Poll)", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("السؤال") }, singleLine = true)
                    OutlinedTextField(value = opt1, onValueChange = { opt1 = it }, label = { Text("الخيار الأول") }, singleLine = true)
                    OutlinedTextField(value = opt2, onValueChange = { opt2 = it }, label = { Text("الخيار الثاني") }, singleLine = true)
                    OutlinedTextField(value = opt3, onValueChange = { opt3 = it }, label = { Text("الخيار الثالث (اختياري)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val opts = listOf(opt1, opt2, opt3).map { it.trim() }.filter { it.isNotEmpty() }
                        if (question.isNotBlank() && opts.size >= 2) {
                            onCreatePoll(question.trim(), opts)
                            showPollDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("نشر الاستطلاع", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPollDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun RoomMessageBubble(
    message: RoomMessage,
    isFromMe: Boolean,
    myPhone: String,
    onVote: (Int) -> Unit
) {
    val colors = LocalWaslColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isFromMe) colors.outgoingBubble else colors.incomingBubble,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(min = 160.dp, max = 300.dp)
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
                                    Text(
                                        text = if (votedByMe) "✓ ${opt.label}" else opt.label,
                                        color = if (votedByMe) AcceptGreen else colors.textPrimary,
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
            }
        }
    }
}
