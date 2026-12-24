@file:Suppress("DEPRECATION")

package com.example.webrtccall.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Camera
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.webrtccall.security.RealQrCodeDecoder
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.LocalWaslColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Built-in Zero-Dependency Live Camera QR Scanner (works on Android 6.0 Galaxy J6 through Android 15!).
 * Scans NV21 preview frames directly on Dispatchers.Default via RealQrCodeDecoder.
 */
@Composable
fun WaslQrCameraScannerSheet(
    title: String = "مسح رمز QR بالكاميرا",
    subtitle: String = "وجّه الكاميرا نحو رمز QR للتعرف الفوري بدون إنترنت",
    onQrDecoded: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val colors = LocalWaslColors.current
    val haptic = LocalHapticFeedback.current

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var flashOn by remember { mutableStateOf(false) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }
    val decodingBusy = remember { AtomicBoolean(false) }
    val alreadyFound = remember { AtomicBoolean(false) }
    var lastScanAt by remember { mutableStateOf(0L) }

    val camPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm) {
            camPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                activeCamera?.setPreviewCallback(null)
                activeCamera?.stopPreview()
                activeCamera?.release()
                activeCamera = null
            }
        }
    }

    WaslBottomSheet(
        title = title,
        subtitle = subtitle,
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!hasCameraPerm) {
                Text(
                    text = "يلزم منح إذن الكاميرا لمسح رمز QR.",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
                Button(
                    onClick = { camPermLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("منح إذن الكاميرا", color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { viewCtx ->
                            SurfaceView(viewCtx).apply {
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(holder: SurfaceHolder) {
                                        runCatching {
                                            val cam = Camera.open(Camera.CameraInfo.CAMERA_FACING_BACK)
                                            activeCamera = cam
                                            cam.setDisplayOrientation(90)
                                            val params = cam.parameters
                                            if (params.supportedFocusModes?.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) == true) {
                                                params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                                            }
                                            cam.parameters = params
                                            cam.setPreviewDisplay(holder)
                                            cam.setPreviewCallback { data, camera ->
                                                if (alreadyFound.get() || data == null) return@setPreviewCallback
                                                val now = System.currentTimeMillis()
                                                if (now - lastScanAt < 220L) return@setPreviewCallback
                                                if (!decodingBusy.compareAndSet(false, true)) return@setPreviewCallback
                                                lastScanAt = now
                                                val pSize = runCatching { camera.parameters.previewSize }.getOrNull()
                                                if (pSize == null) {
                                                    decodingBusy.set(false)
                                                    return@setPreviewCallback
                                                }
                                                val frameCopy = data.copyOf(pSize.width * pSize.height)
                                                CoroutineScope(Dispatchers.Default).launch {
                                                    try {
                                                        val decoded = RealQrCodeDecoder.decodeGrayscale(frameCopy, pSize.width, pSize.height)
                                                        if (!decoded.isNullOrBlank() && alreadyFound.compareAndSet(false, true)) {
                                                            withContext(Dispatchers.Main) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                onQrDecoded(decoded)
                                                            }
                                                        }
                                                    } finally {
                                                        decodingBusy.set(false)
                                                    }
                                                }
                                            }
                                            cam.startPreview()
                                        }
                                    }

                                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) = Unit

                                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                                        runCatching {
                                            activeCamera?.setPreviewCallback(null)
                                            activeCamera?.stopPreview()
                                            activeCamera?.release()
                                            activeCamera = null
                                        }
                                    }
                                })
                            }
                        }
                    )

                    // Viewfinder target box
                    Box(
                        modifier = Modifier
                            .size(210.dp)
                            .border(2.5.dp, AcceptGreen, RoundedCornerShape(18.dp))
                    )

                    // Flash toggle button
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    ) {
                        IconButton(
                            onClick = {
                                runCatching {
                                    val cam = activeCamera ?: return@runCatching
                                    val p = cam.parameters
                                    val next = !flashOn
                                    p.flashMode = if (next) Camera.Parameters.FLASH_MODE_TORCH else Camera.Parameters.FLASH_MODE_OFF
                                    cam.parameters = p
                                    flashOn = next
                                }
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = if (flashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = "فلاش",
                                tint = if (flashOn) Color(0xFFFACC15) else Color.White
                            )
                        }
                    }

                    Text(
                        text = "ضع رمز QR داخل الإطار الأخضر",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
