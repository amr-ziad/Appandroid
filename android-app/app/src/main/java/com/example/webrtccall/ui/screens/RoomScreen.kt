package com.example.webrtccall.ui.screens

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
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.RoomMessage
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.WaslGold

@Composable
fun RoomScreen(
    room: ChatRoom,
    myPhone: String,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onCreatePoll: (question: String, options: List<String>) -> Unit,
    onVotePoll: (messageId: String, optionIndex: Int) -> Unit
) {
    val colors = LocalWaslColors.current
    var draft by remember { mutableStateOf("") }
    var showPollDialog by remember { mutableStateOf(false) }
    val canPost = !room.isChannel || room.ownerPhone == myPhone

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
                    .padding(top = 36.dp, bottom = 10.dp, start = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع", tint = colors.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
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
                    Text(room.name, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        text = if (room.isChannel) "قناة بث • ${room.memberCount} مشترك" else "مجموعة • ${room.memberCount} عضو",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
                if (canPost) {
                    IconButton(onClick = { showPollDialog = true }) {
                        Icon(Icons.Rounded.Poll, contentDescription = "استطلاع رأي", tint = colors.accent)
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
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                    Text("النشر في هذه القناة مخصص للمشرف فقط", color = colors.textSecondary, fontSize = 12.sp)
                }
            }
        }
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
                } else {
                    Text(message.text, color = colors.textPrimary, fontSize = 15.sp)
                }
            }
        }
    }
}
