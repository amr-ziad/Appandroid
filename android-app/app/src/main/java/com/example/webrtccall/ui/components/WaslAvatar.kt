package com.example.webrtccall.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.media.ImageMediaHelper
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.LocalWaslColors
import kotlin.math.abs

private val AvatarGradients = listOf(
    listOf(Color(0xFF14B8A6), Color(0xFF0284C7)),
    listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)),
    listOf(Color(0xFFEC4899), Color(0xFFF43F5E)),
    listOf(Color(0xFFF59E0B), Color(0xFFEA580C)),
    listOf(Color(0xFF10B981), Color(0xFF059669)),
    listOf(Color(0xFF06B6D4), Color(0xFF2563EB))
)

@Composable
fun WaslAvatar(
    seed: String,
    name: String,
    size: Dp = 48.dp,
    avatarRef: String? = null,
    isOnline: Boolean? = null,
    borderBg: Color? = null
) {
    val colors = LocalWaslColors.current
    val context = LocalContext.current
    val gradient = remember(seed) {
        val idx = abs(seed.hashCode()) % AvatarGradients.size
        Brush.linearGradient(AvatarGradients[idx])
    }
    val bitmap = remember(seed, avatarRef) {
        if (!avatarRef.isNullOrBlank()) {
            ImageMediaHelper.decodeMediaToBitmap(context, "avatar_${seed}_${avatarRef.hashCode()}", avatarRef)
        } else {
            null
        }
    }
    val initial = name.trim().ifBlank { seed }.take(1).uppercase()

    Box {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(gradient)
                .border(1.2.dp, Color.White.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            } else {
                Text(
                    text = initial,
                    color = Color.White,
                    fontSize = (size.value * 0.4f).sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (isOnline != null) {
            Box(
                modifier = Modifier
                    .size(size * 0.27f)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(if (isOnline) AcceptGreen else colors.textSecondary.copy(alpha = 0.7f))
                    .border(2.dp, borderBg ?: colors.bg, CircleShape)
            )
        }
    }
}
