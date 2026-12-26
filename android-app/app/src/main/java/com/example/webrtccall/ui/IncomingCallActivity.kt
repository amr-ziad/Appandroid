package com.example.webrtccall.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.MainActivity
import com.example.webrtccall.model.CallType
import com.example.webrtccall.service.CallActionReceiver
import com.example.webrtccall.service.CallNotificationManager
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.AccentCyan
import com.example.webrtccall.ui.theme.AccentIndigo
import com.example.webrtccall.ui.theme.MidnightBg
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.TextPrimary
import com.example.webrtccall.ui.theme.TextSecondary
import com.example.webrtccall.ui.theme.WaslGold
import com.example.webrtccall.ui.theme.WebRtcCallTheme

/**
 * Native Full-Screen Incoming Call Activity.
 * Appears directly over the lock screen when woken by Socket.IO or FCM in terminated state.
 */
class IncomingCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()

        val callId = intent.getStringExtra(CallNotificationManager.EXTRA_CALL_ID).orEmpty()
        val callerId = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_ID).orEmpty()
        val callerName = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_NAME) ?: "متصل"
        val callType = CallType.fromRaw(intent.getStringExtra(CallNotificationManager.EXTRA_CALL_TYPE))

        setContent {
            WebRtcCallTheme {
                IncomingCallScreen(
                    callerName = callerName,
                    callType = callType,
                    onAccept = {
                        CallNotificationManager.cancelIncomingNotification(this)
                        val mainIntent = Intent(this, MainActivity::class.java).apply {
                            action = CallNotificationManager.ACTION_ACCEPT_CALL
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(CallNotificationManager.EXTRA_CALL_ID, callId)
                            putExtra(CallNotificationManager.EXTRA_CALLER_ID, callerId)
                            putExtra(CallNotificationManager.EXTRA_CALLER_NAME, callerName)
                            putExtra(CallNotificationManager.EXTRA_CALL_TYPE, callType.raw)
                        }
                        startActivity(mainIntent)
                        finish()
                    },
                    onReject = {
                        val rejectBroadcast = Intent(this, CallActionReceiver::class.java).apply {
                            action = CallNotificationManager.ACTION_REJECT_CALL
                            putExtra(CallNotificationManager.EXTRA_CALL_ID, callId)
                            putExtra(CallNotificationManager.EXTRA_CALLER_ID, callerId)
                        }
                        sendBroadcast(rejectBroadcast)
                        finish()
                    }
                )
            }
        }
    }

    private fun enableLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }
}

@Composable
private fun IncomingCallScreen(
    callerName: String,
    callType: CallType,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "incoming_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg)
            .padding(horizontal = 28.dp, vertical = 52.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = WaslGold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(com.example.webrtccall.ui.tr("مكالمة وَصل", "Wasl Call"), color = TextPrimary.copy(alpha = 0.9f), fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (callType == CallType.VIDEO)
                        com.example.webrtccall.ui.tr("مكالمة فيديو واردة...", "Incoming Video Call...")
                    else
                        com.example.webrtccall.ui.tr("مكالمة صوتية واردة...", "Incoming Voice Call..."),
                    color = AcceptGreen,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = callerName,
                    color = TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .scale(pulse)
                        .clip(CircleShape)
                        .background(AccentCyan.copy(alpha = 0.14f))
                )
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .background(com.example.webrtccall.ui.theme.TgBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = callerName.take(1).uppercase(),
                        color = Color.White,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onReject,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(RejectRed)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "رفض",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(com.example.webrtccall.ui.tr("رفض", "Decline"), color = RejectRed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .scale(pulse)
                                .clip(CircleShape)
                                .background(AcceptGreen.copy(alpha = 0.28f))
                        )
                        IconButton(
                            onClick = onAccept,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(AcceptGreen)
                        ) {
                            Icon(
                                imageVector = if (callType == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                contentDescription = "رد",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(com.example.webrtccall.ui.tr("رد", "Answer"), color = AcceptGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
