package com.example.webrtccall.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.StoryItem
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.TgBlue
import kotlinx.coroutines.delay

fun telegramStoryGradients(): List<List<Color>> = listOf(
    listOf(Color(0xFF0F766E), Color(0xFF0284C7)), // Teal Ocean
    listOf(Color(0xFFEC4899), Color(0xFFF97316)), // Sunset Coral
    listOf(Color(0xFF4F46E5), Color(0xFF9333EA)), // Royal Indigo
    listOf(Color(0xFF059669), Color(0xFF10B981)), // Emerald Forest
    listOf(Color(0xFF1E293B), Color(0xFFB45309)), // Midnight Gold
    listOf(Color(0xFFBE123C), Color(0xFF7C3AED))  // Berry Rose
)

@Composable
fun SkeletonChatRow() {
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
fun TelegramFullScreenStoryViewer(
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
