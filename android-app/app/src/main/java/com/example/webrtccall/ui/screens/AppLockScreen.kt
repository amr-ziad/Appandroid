package com.example.webrtccall.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.AccentIndigo
import com.example.webrtccall.ui.theme.MidnightBg
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.TextPrimary
import com.example.webrtccall.ui.theme.TextSecondary
import com.example.webrtccall.ui.theme.TgBlue
import com.example.webrtccall.ui.theme.WaslGold
import kotlin.math.roundToInt

@Composable
fun AppLockScreen(
    onVerifyPin: (String) -> Boolean,
    getLockoutRemainingSeconds: () -> Long = { 0L },
    getRemainingAttempts: () -> Int = { 5 },
    isPowerSaving: Boolean = false,
    isBiometricAvailable: Boolean = false,
    onBiometricUnlockRequest: (onError: (String) -> Unit) -> Unit = {}
) {
    var entered by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(isBiometricAvailable) {
        if (isBiometricAvailable) {
            onBiometricUnlockRequest { msg ->
                errorText = msg
            }
        }
    }

    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f).forEach { target ->
                shakeOffset.animateTo(target, animationSpec = tween(42))
            }
        }
    }

    val haloScale = if (isPowerSaving) {
        1.0f
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "lock_glow")
        pulseTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.16f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "halo"
        ).value
    }

    fun onDigit(d: String) {
        val lockout = getLockoutRemainingSeconds()
        if (lockout > 0L) {
            errorText = "تم قفل المحاولات مؤقتًا — انتظر ${lockout} ثانية"
            shakeTrigger++
            return
        }
        if (entered.length >= 4) return
        errorText = null
        val next = entered + d
        entered = next
        if (next.length == 4) {
            if (!onVerifyPin(next)) {
                val rem = getLockoutRemainingSeconds()
                errorText = if (rem > 0L) {
                    "محاولات خاطئة كثيرة — انتظر ${rem} ثانية"
                } else {
                    val left = getRemainingAttempts()
                    "رمز الأمان غير صحيح (متبقي $left محاولات)"
                }
                shakeTrigger++
                entered = ""
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0F2D3A), Color(0xFF091722), MidnightBg),
                    radius = 1200f
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Brand & Glowing Lock Emblem
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.06f),
                    modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Shield, null, tint = WaslGold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("وَصل", color = TextPrimary.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(Modifier.height(26.dp))

                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .scale(haloScale)
                            .clip(CircleShape)
                            .background(AccentCyan.copy(alpha = 0.14f))
                    )
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(AccentCyan, TgBlue, AccentIndigo)))
                            .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = "أدخل رمز المرور",
                    color = TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "أدخل رمز المرور للمتابعة",
                    color = TextSecondary,
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(28.dp))

                // Animated PIN Dots with Shake on Error
                Row(
                    modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { idx ->
                        val filled = idx < entered.length
                        val dotScale by animateFloatAsState(
                            targetValue = if (filled) 1.25f else 1f,
                            animationSpec = tween(140),
                            label = "dot_$idx"
                        )
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .scale(dotScale)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        errorText != null -> RejectRed.copy(alpha = 0.8f)
                                        filled -> AccentCyan
                                        else -> Color.White.copy(alpha = 0.12f)
                                    }
                                )
                                .border(
                                    width = 1.8.dp,
                                    color = when {
                                        errorText != null -> RejectRed
                                        filled -> AccentCyan
                                        else -> Color.White.copy(alpha = 0.3f)
                                    },
                                    shape = CircleShape
                                )
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (errorText != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = RejectRed.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = errorText!!,
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.height(28.dp))
                }
            }

            // Telegram-style Glass Numeric Keypad with Sub-Letters
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val keypadRows = listOf(
                    listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                    listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                    listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                    listOf(if (isBiometricAvailable) "BIO" to "" else "" to "", "0" to "+", "DEL" to "")
                )

                keypadRows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        row.forEach { (digit, letters) ->
                            when (digit) {
                                "" -> Spacer(Modifier.size(76.dp))
                                "BIO" -> Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(AccentCyan.copy(alpha = 0.15f))
                                        .border(1.dp, AccentCyan.copy(alpha = 0.4f), CircleShape)
                                        .clickable {
                                            errorText = null
                                            onBiometricUnlockRequest { msg -> errorText = msg }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fingerprint,
                                        contentDescription = "فتح بالبصمة",
                                        tint = AccentCyan,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                "DEL" -> Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .clickable { if (entered.isNotEmpty()) entered = entered.dropLast(1) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = "مسح",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                else -> Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, Color.White.copy(alpha = 0.13f), CircleShape)
                                        .clickable { onDigit(digit) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = digit,
                                            color = TextPrimary,
                                            fontSize = 27.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (letters.isNotEmpty()) {
                                            Text(
                                                text = letters,
                                                color = TextSecondary,
                                                fontSize = 9.sp,
                                                letterSpacing = 1.2.sp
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
}
