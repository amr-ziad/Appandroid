package com.example.webrtccall.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.data.EncryptedMediaStore
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.WaslGold

/**
 * Pure-Kotlin Rich Chat Content Engine:
 * - Markdown formatting: *bold*, _italic_, `code`, ||spoiler|| (tap to reveal)
 * - Interactive Checklists: [WASL_CHECKLIST_V1]|title|0:item1;;1:item2
 * - Multi-Photo Media Albums: [WASL_ALBUM_V1]|caption|ref1,ref2,...
 * - Circular Video Notes: [WASL_VIDNOTE_V1]|durationSec|ref
 */
object WaslRichChatCodec {
    const val CHECKLIST_PREFIX = "[WASL_CHECKLIST_V1]|"
    const val ALBUM_PREFIX = "[WASL_ALBUM_V1]|"
    const val VIDNOTE_PREFIX = "[WASL_VIDNOTE_V1]|"

    data class ChecklistData(
        val title: String,
        val items: List<Pair<Boolean, String>>
    )

    data class AlbumData(
        val caption: String,
        val mediaRefs: List<String>
    )

    data class VideoNoteData(
        val durationSec: Int,
        val mediaRef: String
    )

    fun encodeChecklist(title: String, items: List<Pair<Boolean, String>>): String {
        val cleanTitle = title.trim().replace("|", " ").ifBlank { "قائمة مهام" }
        val encodedItems = items
            .filter { it.second.isNotBlank() }
            .take(12)
            .joinToString(";;") { (done, label) ->
                val flag = if (done) "1" else "0"
                "$flag:${label.trim().replace(";;", " ").replace("|", " ")}"
            }
        return "$CHECKLIST_PREFIX$cleanTitle|$encodedItems"
    }

    fun parseChecklist(raw: String): ChecklistData? {
        if (!raw.startsWith(CHECKLIST_PREFIX)) return null
        val rest = raw.removePrefix(CHECKLIST_PREFIX)
        val sep = rest.indexOf('|')
        if (sep < 0) return null
        val title = rest.substring(0, sep).ifBlank { "قائمة مهام" }
        val itemsPart = rest.substring(sep + 1)
        val items = itemsPart.split(";;").mapNotNull { entry ->
            val colon = entry.indexOf(':')
            if (colon <= 0) null
            else (entry.substring(0, colon) == "1") to entry.substring(colon + 1)
        }
        if (items.isEmpty()) return null
        return ChecklistData(title, items)
    }

    fun toggleChecklistItem(raw: String, index: Int): String? {
        val parsed = parseChecklist(raw) ?: return null
        if (index !in parsed.items.indices) return null
        val updated = parsed.items.mapIndexed { i, pair ->
            if (i == index) (!pair.first) to pair.second else pair
        }
        return encodeChecklist(parsed.title, updated)
    }

    fun encodeAlbum(caption: String, mediaRefs: List<String>): String {
        val cleanCaption = caption.trim().replace("|", " ")
        return "$ALBUM_PREFIX$cleanCaption|${mediaRefs.filter { it.isNotBlank() }.take(6).joinToString(",")}"
    }

    fun parseAlbum(raw: String): AlbumData? {
        if (!raw.startsWith(ALBUM_PREFIX)) return null
        val rest = raw.removePrefix(ALBUM_PREFIX)
        val sep = rest.indexOf('|')
        if (sep < 0) return null
        val caption = rest.substring(0, sep)
        val refs = rest.substring(sep + 1).split(",").filter { it.isNotBlank() }
        if (refs.isEmpty()) return null
        return AlbumData(caption, refs)
    }

    fun encodeVideoNote(durationSec: Int, mediaRef: String): String {
        return "$VIDNOTE_PREFIX${durationSec.coerceAtLeast(1)}|$mediaRef"
    }

    fun parseVideoNote(raw: String): VideoNoteData? {
        if (!raw.startsWith(VIDNOTE_PREFIX)) return null
        val parts = raw.removePrefix(VIDNOTE_PREFIX).split("|", limit = 2)
        if (parts.size != 2 || parts[1].isBlank()) return null
        return VideoNoteData(parts[0].toIntOrNull() ?: 5, parts[1])
    }

    fun hasSpoiler(raw: String): Boolean = raw.contains("||") && raw.indexOf("||") != raw.lastIndexOf("||")

    /**
     * Parses *bold*, _italic_, `code`, and ||spoiler|| into a styled Compose AnnotatedString.
     */
    fun formatRichText(
        raw: String,
        spoilerRevealed: Boolean,
        codeBgColor: Color = Color(0x33000000),
        spoilerMaskColor: Color = Color(0xFF475569)
    ): AnnotatedString {
        return buildAnnotatedString {
            var i = 0
            val n = raw.length
            while (i < n) {
                when {
                    raw.startsWith("||", i) -> {
                        val end = raw.indexOf("||", i + 2)
                        if (end > i + 2) {
                            val inner = raw.substring(i + 2, end)
                            if (spoilerRevealed) {
                                pushStyle(SpanStyle(background = codeBgColor))
                                append(inner)
                                pop()
                            } else {
                                pushStyle(SpanStyle(color = spoilerMaskColor, background = spoilerMaskColor))
                                append(inner)
                                pop()
                            }
                            i = end + 2
                        } else {
                            append(raw[i]); i++
                        }
                    }
                    raw[i] == '*' -> {
                        val end = raw.indexOf('*', i + 1)
                        if (end > i + 1) {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                            append(raw.substring(i + 1, end))
                            pop()
                            i = end + 1
                        } else {
                            append(raw[i]); i++
                        }
                    }
                    raw[i] == '_' -> {
                        val end = raw.indexOf('_', i + 1)
                        if (end > i + 1) {
                            pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                            append(raw.substring(i + 1, end))
                            pop()
                            i = end + 1
                        } else {
                            append(raw[i]); i++
                        }
                    }
                    raw[i] == '`' -> {
                        val end = raw.indexOf('`', i + 1)
                        if (end > i + 1) {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBgColor))
                            append(" ${raw.substring(i + 1, end)} ")
                            pop()
                            i = end + 1
                        } else {
                            append(raw[i]); i++
                        }
                    }
                    else -> {
                        append(raw[i]); i++
                    }
                }
            }
        }
    }
}

@Composable
fun WaslRichFormattedText(
    text: String,
    color: Color,
    fontSizeSp: Float
) {
    var revealed by remember(text) { mutableStateOf(false) }
    val containsSpoiler = remember(text) { WaslRichChatCodec.hasSpoiler(text) }
    val annotated = remember(text, revealed) {
        WaslRichChatCodec.formatRichText(text, spoilerRevealed = revealed)
    }
    Column {
        Text(
            text = annotated,
            color = color,
            fontSize = fontSizeSp.sp,
            modifier = if (containsSpoiler) {
                Modifier.clickable { revealed = !revealed }
            } else {
                Modifier
            }
        )
        if (containsSpoiler && !revealed) {
            Text(
                text = "اضغط لكشف النص المخفي",
                color = WaslGold,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun WaslChecklistBubble(
    data: WaslRichChatCodec.ChecklistData,
    textColor: Color,
    onToggleItem: (Int) -> Unit
) {
    val colors = LocalWaslColors.current
    val completed = data.items.count { it.first }
    val progress = if (data.items.isNotEmpty()) completed.toFloat() / data.items.size else 0f

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☑️ ${data.title}", color = textColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("$completed/${data.items.size}", color = AcceptGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
            color = AcceptGreen,
            trackColor = colors.divider
        )
        data.items.forEachIndexed { idx, (done, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggleItem(idx) }
                    .padding(vertical = 3.dp)
            ) {
                Icon(
                    imageVector = if (done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = if (done) AcceptGreen else textColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    color = if (done) textColor.copy(alpha = 0.6f) else textColor,
                    fontSize = 13.sp,
                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None
                )
            }
        }
    }
}

@Composable
fun WaslMediaAlbumBubble(
    data: WaslRichChatCodec.AlbumData,
    textColor: Color,
    onOpenPhoto: (String) -> Unit
) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val rows = data.mediaRefs.chunked(2)
        rows.forEach { rowRefs ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                rowRefs.forEach { ref ->
                    val bmp = remember(ref) {
                        runCatching {
                            val bytes = EncryptedMediaStore.readDecryptedBytes(ctx, ref)
                            if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
                        }.getOrNull()
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(if (data.mediaRefs.size <= 2) 135.dp else 100.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.25f))
                            .clickable { onOpenPhoto(ref) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "صورة ألبوم",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text("🖼️", fontSize = 20.sp)
                        }
                    }
                }
            }
        }
        if (data.caption.isNotBlank()) {
            Text(data.caption, color = textColor, fontSize = 13.sp)
        }
        Text("ألبوم صور (${data.mediaRefs.size})", color = textColor.copy(alpha = 0.7f), fontSize = 10.sp)
    }
}

@Composable
fun WaslVideoNoteBubble(
    data: WaslRichChatCodec.VideoNoteData,
    onPlay: (String) -> Unit
) {
    val colors = LocalWaslColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(164.dp)
                .clip(CircleShape)
                .background(Color(0xFF0F172A))
                .border(3.dp, colors.accent, CircleShape)
                .clickable { onPlay(data.mediaRef) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = null,
                tint = colors.accent.copy(alpha = 0.25f),
                modifier = Modifier.size(68.dp)
            )
            Surface(
                shape = CircleShape,
                color = colors.primary.copy(alpha = 0.9f),
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "تشغيل رسالة الفيديو", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            Text(
                text = "0:${data.durationSec.toString().padStart(2, '0')}",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Text("رسالة فيديو دائرية", color = colors.textSecondary, fontSize = 10.sp)
    }
}
