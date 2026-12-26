package com.example.webrtccall.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.webrtccall.media.GlobalAudioPlayerManager
import com.example.webrtccall.media.ImageMediaHelper
import com.example.webrtccall.media.LinkPreviewData
import com.example.webrtccall.media.LinkPreviewFetcher
import com.example.webrtccall.security.SafetyNumberHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 1) Global Mini Audio Player Bar — stays visible across screens while a voice note is playing.
 */
@Composable
fun GlobalMiniAudioPlayerBar(modifier: Modifier = Modifier) {
    val audioState by GlobalAudioPlayerManager.state.collectAsState()
    AnimatedVisibility(
        visible = audioState.activeId != null,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            color = Color(0xFF14213D),
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (audioState.isPlaying) GlobalAudioPlayerManager.pause()
                            else GlobalAudioPlayerManager.resume()
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0088CC))
                    ) {
                        Icon(
                            imageVector = if (audioState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "تشغيل أو إيقاف",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = audioState.title.ifBlank { "رسالة صوتية" },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val curSec = audioState.currentMs / 1000
                        val totSec = (audioState.durationMs / 1000).coerceAtLeast(1)
                        Text(
                            text = "${curSec / 60}:${"%02d".format(curSec % 60)} / ${totSec / 60}:${"%02d".format(totSec % 60)}",
                            color = Color(0xFF9FB3C8),
                            fontSize = 11.sp
                        )
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { GlobalAudioPlayerManager.cycleSpeed() }
                    ) {
                        Text(
                            text = when (audioState.speed) {
                                1.5f -> "1.5x"
                                2.0f -> "2x"
                                else -> "1x"
                            },
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { GlobalAudioPlayerManager.stop() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "إغلاق المشغل",
                            tint = Color(0xFF9FB3C8),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { audioState.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = Color(0xFF38BDF8),
                    trackColor = Color.White.copy(alpha = 0.1f)
                )
            }
        }
    }
}

/**
 * 2) Interactive Seekable Waveform Voice Note Player with 1x / 1.5x / 2x speed toggle.
 */
@Composable
fun VoiceNoteWaveformPlayer(
    messageId: String,
    title: String,
    storedRef: String,
    durationSec: Int,
    isFromMe: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioState by GlobalAudioPlayerManager.state.collectAsState()
    val isThisActive = audioState.activeId == messageId
    val isPlaying = isThisActive && audioState.isPlaying
    val progress = if (isThisActive) audioState.progress else 0f

    // Deterministic waveform heights based on messageId hash
    val bars = remember(messageId) {
        val seed = messageId.hashCode()
        List(26) { idx ->
            val v = abs((seed * 31 + idx * 17) xor (idx * 73)) % 100
            (0.22f + (v / 100f) * 0.78f).coerceIn(0.2f, 1f)
        }
    }

    val activeColor = if (isFromMe) Color.White else Color(0xFF38BDF8)
    val inactiveColor = if (isFromMe) Color.White.copy(alpha = 0.35f) else Color(0xFF64748B)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isFromMe) Color.White.copy(alpha = 0.2f) else Color(0xFF0088CC))
                .clickable {
                    GlobalAudioPlayerManager.togglePlay(context, messageId, title, storedRef)
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "تشغيل صوتي",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(messageId, isThisActive) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            if (!isThisActive) {
                                GlobalAudioPlayerManager.togglePlay(context, messageId, title, storedRef)
                            }
                            GlobalAudioPlayerManager.seekToFraction(frac)
                        }
                    }
            ) {
                val count = bars.size
                val barSpacing = 3.dp.toPx()
                val totalSpacing = barSpacing * (count - 1)
                val barWidth = ((size.width - totalSpacing) / count).coerceAtLeast(2.dp.toPx())
                bars.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / count.toFloat()
                    val h = (size.height * amp).coerceAtLeast(4.dp.toPx())
                    val x = idx * (barWidth + barSpacing)
                    val y = (size.height - h) / 2f
                    drawRoundRect(
                        color = if (frac <= progress) activeColor else inactiveColor,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val displaySec = if (isThisActive && audioState.durationMs > 0) {
                    audioState.currentMs / 1000
                } else {
                    durationSec.coerceAtLeast(1)
                }
                Text(
                    text = "${displaySec / 60}:${"%02d".format(displaySec % 60)}",
                    color = if (isFromMe) Color.White.copy(alpha = 0.85f) else Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
                if (isThisActive) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { GlobalAudioPlayerManager.cycleSpeed() }
                    ) {
                        Text(
                            text = when (audioState.speed) {
                                1.5f -> "1.5x"
                                2.0f -> "2x"
                                else -> "1x"
                            },
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3) Telegram-style Swipe-to-Reply wrapper with spring snap-back and haptic feedback.
 */
@Composable
fun SwipeToReplyContainer(
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }
    val thresholdPx = 110f

    Box(modifier = modifier.fillMaxWidth()) {
        val progress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
        if (progress > 0.08f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0088CC).copy(alpha = 0.2f + progress * 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Reply,
                    contentDescription = com.example.webrtccall.ui.tr("رد سريع", "Quick Reply"),
                    tint = Color.White.copy(alpha = progress),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (triggered) {
                                onReply()
                            }
                            triggered = false
                            scope.launch {
                                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        },
                        onDragCancel = {
                            triggered = false
                            scope.launch {
                                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            val next = (offsetX.value + dragAmount).coerceIn(-160f, 160f)
                            scope.launch { offsetX.snapTo(next) }
                            if (!triggered && abs(next) >= thresholdPx) {
                                triggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    )
                }
        ) {
            content()
        }
    }
}

/**
 * 4) Rich OpenGraph Link Preview card inside chat bubbles.
 */
@Composable
fun LinkPreviewCard(
    text: String,
    enabled: Boolean,
    isFromMe: Boolean,
    onOpenUrl: (String) -> Unit,
    allowAutoFetch: Boolean = true
) {
    if (!enabled) return
    val url = remember(text) { LinkPreviewFetcher.extractFirstUrl(text) } ?: return
    if (!LinkPreviewFetcher.isSafePublicUrl(url)) return
    var userRequestedFetch by remember(url) { mutableStateOf(allowAutoFetch) }
    var preview by remember(url) { mutableStateOf<LinkPreviewData?>(null) }

    LaunchedEffect(url, userRequestedFetch) {
        if (userRequestedFetch) {
            preview = LinkPreviewFetcher.fetchPreview(url)
        }
    }

    if (!userRequestedFetch) {
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F172A))
                .clickable { userRequestedFetch = true }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Link, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "معاينة الرابط محجوبة لحماية IP — اضغط للتحميل",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        return
    }

    val data = preview ?: return
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isFromMe) Color.Black.copy(alpha = 0.18f) else Color(0xFF0F172A))
            .clickable { onOpenUrl(data.url) }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (isFromMe) Color.White else Color(0xFF38BDF8))
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = data.domain,
                color = if (isFromMe) Color(0xFFE0F2FE) else Color(0xFF38BDF8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = data.title,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (data.description.isNotBlank()) {
                Text(
                    text = data.description,
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 5) Full-screen Pinch-to-Zoom Image Gallery Viewer with swipe/next/prev & Save to Gallery.
 */
@Composable
fun PinchToZoomImageViewerDialog(
    bitmaps: List<Bitmap>,
    initialIndex: Int = 0,
    onDismiss: () -> Unit
) {
    if (bitmaps.isEmpty()) return
    val context = LocalContext.current
    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, bitmaps.lastIndex)) }
    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex) { mutableStateOf(Offset.Zero) }
    var dismissDragY by remember(currentIndex) { mutableFloatStateOf(0f) }
    val backdropAlpha = (1f - (kotlin.math.abs(dismissDragY) / 520f)).coerceIn(0.25f, 1f)
    val currentBmp = bitmaps[currentIndex]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = backdropAlpha))
        ) {
            Image(
                bitmap = currentBmp.asImageBitmap(),
                contentDescription = "عرض الصورة",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y + dismissDragY
                    }
                    .pointerInput(currentIndex) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            if (newScale > 1.05f) {
                                dismissDragY = 0f
                                offset = Offset(
                                    (offset.x + pan.x).coerceIn(-600f * newScale, 600f * newScale),
                                    (offset.y + pan.y).coerceIn(-600f * newScale, 600f * newScale)
                                )
                            } else {
                                offset = Offset.Zero
                                dismissDragY += pan.y
                                if (kotlin.math.abs(dismissDragY) > 190f) {
                                    onDismiss()
                                }
                            }
                        }
                    }
                    .pointerInput(currentIndex) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
            )

            // Top bar: Close, Counter, Save to gallery
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White)
                }
                Text(
                    text = if (bitmaps.size > 1) "${currentIndex + 1} / ${bitmaps.size}" else "عرض الصورة",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                IconButton(
                    onClick = {
                        val saved = ImageMediaHelper.saveBitmapToGallery(context, currentBmp)
                        Toast.makeText(
                            context,
                            if (saved) "تم حفظ الصورة في المعرض" else "تعذّر حفظ الصورة",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Icon(Icons.Default.Download, contentDescription = "حفظ", tint = Color.White)
                }
            }

            // Prev / Next navigation arrows when gallery has multiple images
            if (bitmaps.size > 1) {
                if (currentIndex > 0) {
                    IconButton(
                        onClick = { currentIndex-- },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "السابق", tint = Color.White)
                    }
                }
                if (currentIndex < bitmaps.lastIndex) {
                    IconButton(
                        onClick = { currentIndex++ },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "التالي", tint = Color.White)
                    }
                }
            }
        }
    }
}

/**
 * 6) Quick Image Editor Sheet before sending (Rotate 90°, Crop presets, Compression quality, Caption).
 */
@Composable
fun QuickImageEditorSheet(
    imageUri: Uri,
    onDismiss: () -> Unit,
    onSendEdited: (base64Webp: String, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var baseBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var rotation by remember(imageUri) { mutableIntStateOf(0) }
    var cropMode by remember(imageUri) { mutableStateOf("أصلي") } // أصلي | 1:1 | 4:3 | 16:9
    var qualityMode by remember(imageUri) { mutableStateOf("متوازنة") } // عالية | متوازنة | توفير
    var caption by remember(imageUri) { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }

    LaunchedEffect(imageUri) {
        baseBitmap = withContext(Dispatchers.IO) {
            ImageMediaHelper.decodeUriBitmap(context, imageUri, maxDim = 1080)
        }
    }

    val previewBitmap = remember(baseBitmap, rotation, cropMode) {
        val src = baseBitmap ?: return@remember null
        val ratio = when (cropMode) {
            "1:1" -> 1f
            "4:3" -> 4f / 3f
            "16:9" -> 16f / 9f
            else -> null
        }
        ImageMediaHelper.applyRotationAndCrop(src, rotation, ratio)
    }

    WaslBottomSheet(
        title = "تعديل الصورة قبل الإرسال",
        subtitle = "تدوير، قص، اختيار الجودة وإضافة تعليق",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 280.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0B1220)),
                contentAlignment = Alignment.Center
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "معاينة الصورة",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("جاري تحميل الصورة...", color = Color(0xFF94A3B8), fontSize = 13.sp)
                }
            }

            // Rotate + Crop preset row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFF1E293B),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { rotation = (rotation + 90) % 360 }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تدوير", color = Color.White, fontSize = 12.sp)
                    }
                }
                listOf("أصلي", "1:1", "4:3", "16:9").forEach { preset ->
                    FilterChip(
                        selected = cropMode == preset,
                        onClick = { cropMode = preset },
                        label = { Text(preset, fontSize = 11.sp) },
                        leadingIcon = if (cropMode == preset) {
                            { Icon(Icons.Default.Crop, null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )
                }
            }

            // Quality preset row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الجودة:", color = Color(0xFF94A3B8), fontSize = 12.sp)
                listOf("عالية", "متوازنة", "توفير").forEach { q ->
                    FilterChip(
                        selected = qualityMode == q,
                        onClick = { qualityMode = q },
                        label = { Text(q, fontSize = 12.sp) }
                    )
                }
            }

            // Caption input
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                placeholder = { Text("إضافة تعليق (اختياري)...", color = Color(0xFF64748B), fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF38BDF8),
                    unfocusedBorderColor = Color(0xFF334155)
                )
            )

            Button(
                enabled = previewBitmap != null && !isProcessing,
                onClick = {
                    val bmp = previewBitmap ?: return@Button
                    isProcessing = true
                    scope.launch {
                        val (maxDim, quality) = when (qualityMode) {
                            "عالية" -> 1080 to 85
                            "توفير" -> 540 to 55
                            else -> 720 to 72
                        }
                        val b64 = withContext(Dispatchers.IO) {
                            ImageMediaHelper.compressBitmapWithQuality(bmp, maxDim, quality)
                        }
                        isProcessing = false
                        if (b64 != null) {
                            onSendEdited(b64, caption.trim())
                            onDismiss()
                        } else {
                            Toast.makeText(context, "تعذّر تجهيز الصورة", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0088CC))
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isProcessing) "جاري المعالجة..." else "إرسال الصورة", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * 7) Shared Media Gallery Sheet (Images & Videos / Files / Links / Voice Notes).
 */
data class SharedMediaEntry(
    val id: String,
    val type: String, // "IMAGE" | "VIDEO" | "FILE" | "LINK" | "VOICE"
    val refOrText: String,
    val title: String,
    val durationSec: Int = 0
)

@Composable
fun SharedMediaGallerySheet(
    title: String,
    entries: List<SharedMediaEntry>,
    onOpenImage: (Bitmap) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenFile: (SharedMediaEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("الوسائط", "الملفات", "الروابط", "الصوتيات")

    val mediaItems = remember(entries) { entries.filter { it.type == "IMAGE" || it.type == "VIDEO" } }
    val fileItems = remember(entries) { entries.filter { it.type == "FILE" } }
    val linkItems = remember(entries) { entries.filter { it.type == "LINK" } }
    val voiceItems = remember(entries) { entries.filter { it.type == "VOICE" } }

    WaslBottomSheet(
        title = "الوسائط المشتركة",
        subtitle = title,
        scrollable = false,
        onDismiss = onDismiss
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = Color(0xFF38BDF8)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val count = when (idx) {
                        0 -> mediaItems.size
                        1 -> fileItems.size
                        2 -> linkItems.size
                        else -> voiceItems.size
                    }
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = "$label ($count)",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            when (selectedTab) {
                0 -> {
                    if (mediaItems.isEmpty()) {
                        EmptySharedMediaState("لا توجد صور أو فيديوهات مشتركة بعد")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 420.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(mediaItems) { _, item ->
                                val bmp = remember(item.id) {
                                    if (item.type == "IMAGE") {
                                        ImageMediaHelper.decodeMediaToBitmap(context, item.id, item.refOrText)
                                    } else null
                                }
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1E293B))
                                        .clickable {
                                            if (bmp != null) onOpenImage(bmp) else onOpenFile(item)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "صورة",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (item.type == "VIDEO") Icons.Default.Videocam else Icons.Default.Image,
                                            contentDescription = null,
                                            tint = Color(0xFF38BDF8),
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (fileItems.isEmpty()) {
                        EmptySharedMediaState("لا توجد ملفات مشتركة")
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(fileItems, key = { it.id }) { f ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF1E293B))
                                        .clickable { onOpenFile(f) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.AttachFile, null, tint = Color(0xFF38BDF8))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = f.title.ifBlank { "ملف مرفق" },
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (linkItems.isEmpty()) {
                        EmptySharedMediaState("لا توجد روابط مشتركة")
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(linkItems, key = { it.id }) { l ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF1E293B))
                                        .clickable { onOpenUrl(l.refOrText) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Link, null, tint = Color(0xFF38BDF8))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = l.refOrText,
                                        color = Color(0xFF38BDF8),
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (voiceItems.isEmpty()) {
                        EmptySharedMediaState("لا توجد رسائل صوتية")
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(voiceItems, key = { it.id }) { v ->
                                Surface(
                                    color = Color(0xFF1E293B),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(modifier = Modifier.padding(10.dp)) {
                                        VoiceNoteWaveformPlayer(
                                            messageId = v.id,
                                            title = v.title,
                                            storedRef = v.refOrText,
                                            durationSec = v.durationSec,
                                            isFromMe = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySharedMediaState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(message, color = Color(0xFF94A3B8), fontSize = 13.sp)
    }
}

/**
 * 8) Signal-style Safety Number & Visual QR Pattern Verification Sheet.
 */
@Composable
fun SafetyNumberSheet(
    peerName: String,
    bundle: SafetyNumberHelper.SafetyNumberBundle,
    isVerified: Boolean,
    onToggleVerified: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    WaslBottomSheet(
        title = "التحقق من الأمان",
        subtitle = "قارن الرمز مع $peerName للتأكد من تطابق الجلسة",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Genuine ISO/IEC 18004 Scannable QR Code encoding the 60-digit Safety Number
            val safetyQrPayload = remember(bundle.groups) {
                "wasl-safety:" + bundle.groups.joinToString("")
            }
            val safetyQrBitmap = remember(safetyQrPayload) {
                com.example.webrtccall.security.RealQrCodeEncoder.renderBitmap(
                    text = safetyQrPayload,
                    sizePx = 560,
                    foregroundColor = android.graphics.Color.parseColor("#0F172A"),
                    backgroundColor = android.graphics.Color.WHITE
                )
            }
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.size(210.dp)
            ) {
                Image(
                    bitmap = safetyQrBitmap.asImageBitmap(),
                    contentDescription = "رمز QR للتحقق من الأمان",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )
            }

            // 60-digit Safety Number in 3 rows x 4 groups
            Surface(
                color = Color(0xFF1E293B),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    bundle.groups.chunked(4).forEach { rowGroups ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            rowGroups.forEach { g ->
                                Text(
                                    text = g,
                                    color = Color.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "إذا تطابقت هذه الأرقام مع شاشة $peerName فالمحادثة والمكالمات مؤمّنة بالكامل بين جهازيكما.",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )

            Button(
                onClick = { onToggleVerified(!isVerified) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isVerified) Color(0xFF10B981) else Color(0xFF0088CC)
                )
            ) {
                Icon(
                    imageVector = if (isVerified) Icons.Default.CheckCircle else Icons.Default.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isVerified) "تم التحقق من جهة الاتصال ✓" else "تأكيد المطابقة كجهة موثّقة",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
