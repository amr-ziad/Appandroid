package com.example.webrtccall.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.model.InternetStatus
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.TgBlue
import com.example.webrtccall.ui.theme.WaslGold

@Composable
fun ConnectivityStatusBanner(
    status: InternetStatus,
    pingMs: Int?
) {
    val visible = status != InternetStatus.GOOD
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(),
        exit = shrinkVertically()
    ) {
        val (bgColor, icon, text) = when (status) {
            InternetStatus.NO_INTERNET -> Triple(
                RejectRed.copy(alpha = 0.92f),
                Icons.Rounded.WifiOff,
                com.example.webrtccall.ui.tr("بلا إنترنت", "Offline")
            )
            InternetStatus.WEAK -> Triple(
                WaslGold.copy(alpha = 0.92f),
                Icons.Rounded.WarningAmber,
                if (pingMs != null) com.example.webrtccall.ui.tr("اتصال ضعيف • ${pingMs}ms", "Weak • ${pingMs}ms")
                else com.example.webrtccall.ui.tr("اتصال ضعيف", "Weak")
            )
            InternetStatus.CONNECTING -> Triple(
                TgBlue.copy(alpha = 0.92f),
                Icons.Rounded.Sync,
                com.example.webrtccall.ui.tr("جاري الاتصال...", "Connecting...")
            )
            InternetStatus.GOOD -> Triple(Color.Transparent, Icons.Rounded.Sync, "")
        }

        val contentColor = if (status == InternetStatus.WEAK) Color(0xFF0F172A) else Color.White

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgColor)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                text = text,
                color = contentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
