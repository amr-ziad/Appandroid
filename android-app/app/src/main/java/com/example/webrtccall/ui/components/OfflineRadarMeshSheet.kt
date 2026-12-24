package com.example.webrtccall.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.media.ImageMediaHelper
import com.example.webrtccall.media.VoiceNoteManager
import com.example.webrtccall.security.RealQrCodeEncoder
import com.example.webrtccall.service.OfflineNearbyMeshManager
import com.example.webrtccall.service.WaslBleMeshTransport
import com.example.webrtccall.service.WaslWifiDirectTransport
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.WaslGold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-Featured Offline Radar & Multi-Hop Mesh Hub:
 * - Animated Pulse Radar plotting Wi-Fi, BLE (with RSSI proximity), Wi-Fi Direct, and LoRa peers
 * - Push-to-Talk Offline Walkie-Talkie (encrypted AAC voice broadcast + auto-play)
 * - Encrypted Local Room QR Code (ISO/IEC 18004) for 1-second room joining
 * - Offline Compressed WebP Images + Multi-Hop Relay & Internet Bridge contribution stats
 */
@Composable
fun OfflineRadarMeshSheet(
    localUserName: String,
    localUserId: String,
    onDismiss: () -> Unit,
    onOpenOfflinePeerChat: (peerId: String, peerName: String) -> Unit = { _, _ -> }
) {
    val colors = LocalWaslColors.current
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val requiredMeshPermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.toTypedArray()
    }

    val meshPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        OfflineNearbyMeshManager.start(
            context = ctx,
            displayName = localUserName.ifBlank { "مستخدم وَصل" },
            myPhoneOrId = localUserId,
            forceRestartTransports = true
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(ctx, "يلزم إذن الميكروفون لتشغيل اللاسلكي", Toast.LENGTH_SHORT).show()
        }
    }

    val meshActive by OfflineNearbyMeshManager.isActive.collectAsState()
    val relayEnabled by OfflineNearbyMeshManager.isRelayEnabled.collectAsState()
    val autoWakeOffline by OfflineNearbyMeshManager.autoWakeOnNoInternet.collectAsState()
    val maxHops by OfflineNearbyMeshManager.maxHops.collectAsState()
    val directDeliveredCount by OfflineNearbyMeshManager.directDeliveredCount.collectAsState()
    val offlineAckCount by OfflineNearbyMeshManager.offlineAckCount.collectAsState()
    val downlinkCount by OfflineNearbyMeshManager.downlinkDeliveredCount.collectAsState()
    val localProxLinks by OfflineNearbyMeshManager.localProximityLinks.collectAsState()
    val serverProxLinks by com.example.webrtccall.service.AppConnectionManager.serverProximityLinks.collectAsState()
    val proxGraphError by com.example.webrtccall.service.AppConnectionManager.proximityGraphError.collectAsState()
    val autoPlayWt by OfflineNearbyMeshManager.autoPlayWalkieTalkie.collectAsState()
    val meshPeers by OfflineNearbyMeshManager.nearbyPeers.collectAsState()
    val meshMessages by OfflineNearbyMeshManager.nearbyMessages.collectAsState()
    val relayedCount by OfflineNearbyMeshManager.relayedPacketsCount.collectAsState()
    val carryCount by OfflineNearbyMeshManager.storedCarryCount.collectAsState()
    val bridgedCount by OfflineNearbyMeshManager.bridgedToInternetCount.collectAsState()
    val roomName by OfflineNearbyMeshManager.activeRoomName.collectAsState()

    val blePeers by WaslBleMeshTransport.blePeers.collectAsState()
    val bleStatus by WaslBleMeshTransport.bleStatus.collectAsState()
    val btEnabledLive by WaslBleMeshTransport.isBluetoothEnabled.collectAsState()
    val locEnabledLive by WaslBleMeshTransport.isLocationEnabled.collectAsState()
    val loraName by WaslBleMeshTransport.connectedLoraName.collectAsState()
    val p2pPeers by WaslWifiDirectTransport.peers.collectAsState()
    val p2pStatus by WaslWifiDirectTransport.status.collectAsState()

    // Start real-time Bluetooth & Location state monitor the moment Radar opens!
    LaunchedEffect(Unit) {
        WaslBleMeshTransport.startHardwareStateWatcher(ctx) {
            if (OfflineNearbyMeshManager.isActive.value) {
                OfflineNearbyMeshManager.start(
                    context = ctx,
                    displayName = localUserName.ifBlank { "مستخدم وَصل" },
                    myPhoneOrId = localUserId,
                    forceRestartTransports = true
                )
            }
        }
    }

    val voiceManager = remember { VoiceNoteManager(ctx.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { voiceManager.release() }
    }

    var isRecordingWalkie by remember { mutableStateOf(false) }
    var meshDraft by remember { mutableStateOf("") }
    var selectedTargetName by remember { mutableStateOf<String?>(null) }
    var selectedTargetIp by remember { mutableStateOf<String?>(null) }
    var selectedTargetBt by remember { mutableStateOf<String?>(null) }
    var showRoomQr by remember { mutableStateOf(false) }
    var showOfflineKeyCard by remember { mutableStateOf(false) }
    var showQrCameraScanner by remember { mutableStateOf(false) }
    var showProximityVault by remember { mutableStateOf(false) }
    var joinQrDraft by remember { mutableStateOf("") }
    var offlineKeyImportDraft by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val b64 = withContext(Dispatchers.IO) {
                    val bmp = ImageMediaHelper.decodeUriBitmap(ctx, uri, maxDim = 640)
                    bmp?.let { ImageMediaHelper.compressBitmapWithQuality(it, maxDim = 540, quality = 60) }
                }
                if (!b64.isNullOrBlank()) {
                    OfflineNearbyMeshManager.sendOfflineImage(b64)
                    Toast.makeText(ctx, "تم بث الصورة عبر الشبكة المحلية", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val totalPeersCount = meshPeers.size + blePeers.size + p2pPeers.size

    WaslBottomSheet(
        title = "الرادار المحلي بدون إنترنت",
        subtitle = if (meshActive) "$roomName • أجهزة قريبة: $totalPeersCount • عبور: $carryCount"
        else "تواصل مباشر بدون إنترنت (رادار + لاسلكي + Mesh + LoRa)",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 1. Animated Pulse Radar Display
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF0E2A38), Color(0xFF07131D))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                PulseRadarCanvas(
                    isScanning = meshActive,
                    wifiCount = meshPeers.size,
                    bleDistances = blePeers.map { rssiToRadiusFraction(it.rssi) },
                    p2pCount = p2pPeers.size
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (meshActive) "● الرادار نشط" else "○ متوقف",
                        color = if (meshActive) AcceptGreen else Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Wi-Fi: ${meshPeers.size} • BLE: ${blePeers.size} • Direct: ${p2pPeers.size}",
                        color = Color(0xFFCBD5E1),
                        fontSize = 10.sp
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (showProximityVault) {
                                showProximityVault = false
                            } else {
                                val openMap = {
                                    showProximityVault = true
                                    showRoomQr = false
                                    showOfflineKeyCard = false
                                    com.example.webrtccall.service.AppConnectionManager.requestProximityGraph("ecdsa_session")
                                }
                                if (com.example.webrtccall.security.BiometricHelper.isAvailable(ctx)) {
                                    com.example.webrtccall.security.BiometricHelper.authenticate(
                                        context = ctx,
                                        title = "خريطة القرب والوسطاء",
                                        subtitle = "تأكيد الهوية بالبصمة أو الوجه",
                                        onSuccess = { openMap() },
                                        onError = { openMap() }
                                    )
                                } else {
                                    openMap()
                                }
                            }
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "خريطة القرب والوسطاء", tint = if (showProximityVault) AcceptGreen else WaslGold)
                    }
                    IconButton(
                        onClick = { showOfflineKeyCard = !showOfflineKeyCard; if (showOfflineKeyCard) { showRoomQr = false; showProximityVault = false } },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = "تعارف فوري بدون إنترنت", tint = AcceptGreen)
                    }
                    IconButton(
                        onClick = { showRoomQr = !showRoomQr; if (showRoomQr) { showOfflineKeyCard = false; showProximityVault = false } },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = "QR الغرفة المحلية", tint = WaslGold)
                    }
                }
                // Clear 1-line color legend so every user instantly recognizes Wi-Fi / BLE / Direct / LoRa dots
                Text(
                    text = "🟢 Wi-Fi   •   🟡 بلوتوث BLE   •   🔵 Wi-Fi Direct   •   📡 LoRa",
                    color = Color(0xFFCBD5E1),
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }

            // 2. Start / Stop Main Mesh Toggle (with automatic runtime permission request)
            Button(
                onClick = {
                    if (meshActive) {
                        OfflineNearbyMeshManager.stop()
                    } else {
                        val missing = requiredMeshPermissions.filter {
                            ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED
                        }
                        if (missing.isNotEmpty()) {
                            meshPermissionLauncher.launch(missing.toTypedArray())
                        } else {
                            OfflineNearbyMeshManager.start(ctx, localUserName.ifBlank { "مستخدم وَصل" }, localUserId)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (meshActive) RejectRed else AcceptGreen)
            ) {
                Text(
                    text = if (meshActive) "إيقاف الرادار والشبكة المحلية" else "تشغيل الرادار والتواصل بدون إنترنت",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            // 3. Contribution & Internet Bridge Stats Badge
            Surface(shape = RoundedCornerShape(12.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "عبور: $relayedCount • مباشر: $directDeliveredCount • استلام ✓✓: $offlineAckCount • جسر صاعد/هابط: $bridgedCount/$downlinkCount",
                        color = AcceptGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "BLE: $bleStatus • Wi-Fi Direct: $p2pStatus",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                    if (loraName != null) {
                        Text("جسر LoRa متصل: $loraName (5–30 كم)", color = WaslGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    if (meshActive) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { WaslBleMeshTransport.triggerLegacyClassicDiscovery(ctx) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("مسح بلوتوث قديم (J6)", color = colors.accent, fontSize = 10.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    OfflineNearbyMeshManager.start(
                                        context = ctx,
                                        displayName = localUserName.ifBlank { "مستخدم وَصل" },
                                        myPhoneOrId = localUserId,
                                        forceRestartTransports = true
                                    )
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("إعادة تنشيط القنوات", color = AcceptGreen, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            // 4. Local Room QR Code (1-Second Encrypted Room Join)
            if (showRoomQr) {
                val roomQrPayload = remember(roomName) { OfflineNearbyMeshManager.getRoomQrPayload() }
                val roomQrBmp = remember(roomQrPayload) {
                    RealQrCodeEncoder.renderBitmap(roomQrPayload, sizePx = 560)
                }
                Surface(shape = RoundedCornerShape(14.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("رمز QR للغرفة المحلية الخاصة", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(170.dp)) {
                            Image(
                                bitmap = roomQrBmp.asImageBitmap(),
                                contentDescription = "QR الغرفة المحلية",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(8.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showQrCameraScanner = true },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                            ) {
                                Icon(Icons.Rounded.CameraAlt, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("مسح QR بالكاميرا", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(roomQrPayload))
                                    Toast.makeText(ctx, "تم نسخ رمز الغرفة المحلية", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("نسخ الرمز", color = colors.accent, fontSize = 12.sp)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = joinQrDraft,
                                onValueChange = { joinQrDraft = it },
                                placeholder = { Text("ألصق رمز غرفة محلية للانضمام...", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = joinQrDraft.contains("k="),
                                onClick = {
                                    if (OfflineNearbyMeshManager.joinRoomFromQrPayload(joinQrDraft)) {
                                        Toast.makeText(ctx, "تم الانضمام للغرفة المحلية بنجاح", Toast.LENGTH_SHORT).show()
                                        joinQrDraft = ""
                                        showRoomQr = false
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("انضمام", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // 4b. Zero-Internet First-Contact Key Exchange Card (QR / Copy / Import)
            if (showOfflineKeyCard) {
                val myPubKey = remember {
                    com.example.webrtccall.security.DeviceCryptoManager(ctx.applicationContext).getDevicePublicKeyBase64()
                }
                val offlineKeyUri = remember(localUserId, localUserName, myPubKey) {
                    com.example.webrtccall.service.WaslMeshProtocol.buildOfflineKeyUri(
                        phone = localUserId,
                        displayName = localUserName.ifBlank { "مستخدم وَصل" },
                        publicKeyBase64 = myPubKey
                    )
                }
                val keyQrBmp = remember(offlineKeyUri) {
                    RealQrCodeEncoder.renderBitmap(offlineKeyUri, sizePx = 560)
                }
                Surface(shape = RoundedCornerShape(14.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("تعارف فوري بدون إنترنت (بطاقة المفتاح)", color = AcceptGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            text = "شارك هذه البطاقة مع صديقك لبدء المحادثة والمكالمات المحلية فوراً دون الحاجة للإنترنت مسبقاً.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(170.dp)) {
                            Image(
                                bitmap = keyQrBmp.asImageBitmap(),
                                contentDescription = "QR التعارف المحلي",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(8.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showQrCameraScanner = true },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AcceptGreen)
                            ) {
                                Icon(Icons.Rounded.CameraAlt, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("مسح QR صديق بالكاميرا", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(offlineKeyUri))
                                    Toast.makeText(ctx, "تم نسخ بطاقة التعارف المحلية", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("نسخ البطاقة", color = AcceptGreen, fontSize = 12.sp)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = offlineKeyImportDraft,
                                onValueChange = { offlineKeyImportDraft = it },
                                placeholder = { Text("ألصق بطاقة صديق (wasl-key://...)", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = offlineKeyImportDraft.trim().startsWith("wasl-key://"),
                                onClick = {
                                    val card = com.example.webrtccall.service.WaslMeshProtocol.parseOfflineKeyUri(offlineKeyImportDraft)
                                    if (card != null) {
                                        val norm = com.example.webrtccall.data.CallStorage.normalizePhone(card.phone)
                                        com.example.webrtccall.data.CallStorage(ctx.applicationContext).addSavedContact(norm, card.displayName)
                                        com.example.webrtccall.security.DeviceCryptoManager(ctx.applicationContext).savePeerPublicKey(norm, card.publicKeyBase64)
                                        Toast.makeText(ctx, "تم حفظ ${card.displayName} للتواصل الفوري بدون إنترنت ✓", Toast.LENGTH_SHORT).show()
                                        offlineKeyImportDraft = ""
                                        showOfflineKeyCard = false
                                    } else {
                                        Toast.makeText(ctx, "بطاقة تعارف غير صالحة", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("حفظ", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // 4c. Live Cryptographically Authenticated Proximity & Relay Graph ("من قريب من من" — Passwordless Biometric + ECDSA)
            if (showProximityVault) {
                Surface(shape = RoundedCornerShape(14.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🛡️ خريطة القرب والوسطاء الحية",
                                color = WaslGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            OutlinedButton(
                                onClick = {
                                    com.example.webrtccall.service.AppConnectionManager.requestProximityGraph("ecdsa_session")
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("تحديث", color = colors.accent, fontSize = 11.sp)
                            }
                        }
                        Text(
                            text = "توثيق تشفيري مباشر بدون كلمة مرور • يعرض من قريب من من ومسار العبور الحي.",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                        proxGraphError?.let { err ->
                            Text(err, color = RejectRed, fontSize = 11.sp)
                        }
                        val combinedLinks = remember(serverProxLinks, localProxLinks) {
                            (serverProxLinks + localProxLinks).distinctBy { "${it.bridgeUserId}_${it.targetHash}" }
                        }
                        if (combinedLinks.isEmpty()) {
                            Text(
                                text = "لا توجد روابط قرب مسجّلة حالياً. عند اقتراب أجهزة وَصل من بعضها ستظهر هنا فوراً (متصل ⇄ بدون نت).",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        } else {
                            combinedLinks.take(20).forEach { link ->
                                val bridgeDot = if (link.bridgeOnline) "🟢" else "⚪"
                                val targetDot = if (link.targetOnline) "🟢 متصل" else "📡 بدون نت"
                                val minsAgo = ((System.currentTimeMillis() - link.lastSeenMillis) / 60_000L).coerceAtLeast(0L)
                                val recency = if (minsAgo == 0L) "الآن" else "منذ ${minsAgo}د"
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "$bridgeDot ${link.bridgeName}  ⇄  ${link.targetName} ($targetDot)",
                                                color = colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "المسار: ${link.transport} • $recency",
                                                color = colors.textSecondary,
                                                fontSize = 10.sp
                                            )
                                        }
                                        if (link.targetUserId.isNotBlank() && link.targetUserId != link.targetHash) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = colors.primary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onOpenOfflinePeerChat(link.targetUserId, link.targetName) }
                                            ) {
                                                Text(
                                                    text = "محادثة",
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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

            // 5. Relay, Hop Reach & Walkie-Talkie Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الناقل التلقائي ($maxHops قفزة) + التسليم المباشر", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Switch(checked = relayEnabled, onCheckedChange = { OfflineNearbyMeshManager.setRelayEnabled(it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("مدى القفزات:", color = colors.textSecondary, fontSize = 11.sp)
                listOf(15, 32, 64, 128).forEach { hopOption ->
                    val selected = maxHops == hopOption
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.primary else colors.bg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { OfflineNearbyMeshManager.setMaxHops(hopOption) }
                    ) {
                        Text(
                            text = "$hopOption قفزة",
                            color = if (selected) Color.White else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("التشغيل التلقائي في الخلفية عند انقطاع الإنترنت", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Switch(
                    checked = autoWakeOffline,
                    onCheckedChange = { OfflineNearbyMeshManager.setAutoWakeOnNoInternet(ctx, it) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("تشغيل صوت اللاسلكي تلقائيًا عند الوصول", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Switch(checked = autoPlayWt, onCheckedChange = { OfflineNearbyMeshManager.setAutoPlayWalkieTalkie(it) })
            }

            // Real-Time Bluetooth State Banner (appears/disappears INSTANTLY when Bluetooth toggles!)
            if (!btEnabledLive) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RejectRed.copy(alpha = 0.18f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            runCatching {
                                ctx.startActivity(
                                    android.content.Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.onFailure {
                                runCatching {
                                    ctx.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🔴 البلوتوث مغلق حالياً — شغّله للتعرف اللحظي على الأجهزة القريبة",
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text("تشغيل", color = RejectRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (!locEnabledLive) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WaslGold.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            runCatching {
                                ctx.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "⚠️ فعّل الموقع (GPS) لاكتشاف البلوتوث والواي فاي على هذا الجهاز",
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text("تفعيل", color = WaslGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (meshActive) {
                // Separate CONFIRMED Wasl users (Wi-Fi + BLE + SDP-verified Classic BT) from ordinary non-Wasl Bluetooth devices!
                val nonLoraBlePeers = blePeers.filter { !it.isLoraBridge }
                val confirmedWaslBt = nonLoraBlePeers.filter { it.hasWaslApp }
                val otherBtDevices = nonLoraBlePeers.filter { !it.hasWaslApp }
                val totalWaslNearby = meshPeers.size + confirmedWaslBt.size

                if (totalWaslNearby > 0) {
                    Surface(shape = RoundedCornerShape(12.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "✅ مستخدمو وَصل القريبون الآن ($totalWaslNearby) — اضغط لفتح المحادثة",
                                color = AcceptGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            meshPeers.forEach { peer ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val peerKey = "offline_${peer.nodeId}"
                                            OfflineNearbyMeshManager.registerOfflinePeerRoute(
                                                OfflineNearbyMeshManager.OfflinePeerRoute(
                                                    peerKey = peerKey,
                                                    displayName = peer.displayName,
                                                    ipAddress = peer.ipAddress
                                                )
                                            )
                                            onOpenOfflinePeerChat(peerKey, peer.displayName)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("🟢 ${peer.displayName}", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text("لديه وَصل نشط ✓ • Wi-Fi مباشر (نفس الشبكة)", color = AcceptGreen, fontSize = 10.sp)
                                    }
                                    Surface(shape = RoundedCornerShape(8.dp), color = colors.primary) {
                                        Text(
                                            text = "محادثة",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            confirmedWaslBt.forEach { ble ->
                                val distLabel = formatDistanceMeters(ble.estimatedMeters, ble.rssi)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val savedMap = com.example.webrtccall.data.CallStorage(ctx.applicationContext).getSavedContactsMap()
                                            val matchedSaved = if (ble.recipientHash.length == 16) {
                                                savedMap.entries.firstOrNull {
                                                    com.example.webrtccall.service.WaslMeshProtocol.computeRecipientHash(it.key) == ble.recipientHash
                                                }
                                            } else null
                                            val peerKey = matchedSaved?.key ?: "bt_${ble.address.replace(":", "")}"
                                            val peerLabel = matchedSaved?.value ?: ble.name
                                            OfflineNearbyMeshManager.registerOfflinePeerRoute(
                                                OfflineNearbyMeshManager.OfflinePeerRoute(
                                                    peerKey = peerKey,
                                                    displayName = peerLabel,
                                                    btAddress = ble.address,
                                                    recipientHash = ble.recipientHash.takeIf { it.length == 16 }
                                                )
                                            )
                                            onOpenOfflinePeerChat(peerKey, peerLabel)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("🟢 ${ble.name}", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        val btTag = if (ble.isClassicBt) "بلوتوث شامل" else "BLE"
                                        Text("لديه وَصل نشط ✓ • $distLabel ($btTag)", color = AcceptGreen, fontSize = 10.sp)
                                    }
                                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF0284C7)) {
                                        Text(
                                            text = "محادثة",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Separate transparent list for nearby Bluetooth devices that do NOT have Wasl active
                if (otherBtDevices.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(12.dp), color = colors.bg.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "⚪ أجهزة بلوتوث أخرى حولك (${otherBtDevices.size}) — لا تعمل على وَصل",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            otherBtDevices.take(6).forEach { dev ->
                                val distLabel = formatDistanceMeters(dev.estimatedMeters, dev.rssi)
                                val statusTxt = if (dev.isProbingWasl) "جارٍ فحص وجود وَصل..." else "بدون تطبيق وَصل"
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("⚪ ${dev.name}", color = colors.textSecondary, fontSize = 11.sp)
                                        Text("$statusTxt • $distLabel", color = colors.textSecondary.copy(alpha = 0.75f), fontSize = 10.sp)
                                    }
                                    Text(
                                        text = if (dev.isProbingWasl) "فحص..." else "غير متاح",
                                        color = if (dev.isProbingWasl) WaslGold else colors.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Wi-Fi Direct quick-connect cards (100m high-speed link with zero router/hotspot)
                if (p2pPeers.isNotEmpty()) {
                    p2pPeers.take(4).forEach { p2p ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0284C7).copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { WaslWifiDirectTransport.connectToPeer(p2p.deviceAddress) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📶 ${p2p.deviceName} (${p2p.statusLabel})", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("ربط مباشر", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // LoRa Bridge quick connect if discovered
                val loraCandidates = blePeers.filter { it.isLoraBridge }
                if (loraCandidates.isNotEmpty() && loraName == null) {
                    loraCandidates.forEach { dev ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = WaslGold.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { WaslBleMeshTransport.connectToLoraBridge(ctx, dev.address) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📡 ${dev.name} (${rssiDistanceLabel(dev.rssi)})", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("ربط بـ LoRa", color = WaslGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 6. True Press-and-Hold Push-to-Talk Offline Walkie-Talkie!
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isRecordingWalkie) RejectRed else Color(0xFF0284C7),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        ctx,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!hasMic) {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        return@detectTapGestures
                                    }
                                    if (voiceManager.startRecording()) {
                                        isRecordingWalkie = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            if (isRecordingWalkie) {
                                                isRecordingWalkie = false
                                                val encoded = voiceManager.stopAndEncode()
                                                if (encoded != null && encoded.second >= 1) {
                                                    OfflineNearbyMeshManager.sendWalkieTalkieVoice(encoded.first, encoded.second)
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    Toast.makeText(ctx, "تم بث اللاسلكي الصوتي (${encoded.second}ث)", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    } else {
                                        Toast.makeText(ctx, "تعذر تشغيل الميكروفون حالياً", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isRecordingWalkie) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isRecordingWalkie) "جارٍ البث... ارفع إصبعك للإرسال" else "اضغط مطولاً للتحدث باللاسلكي (بدون إنترنت)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                // 7. Messages Feed (Text + Walkie-Talkie Voice + Offline WebP Images)
                if (meshMessages.isNotEmpty()) {
                    HorizontalDivider(color = colors.divider)
                    meshMessages.takeLast(10).forEach { m ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (m.isFromMe) colors.primary.copy(alpha = 0.22f) else colors.bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val hopBadge = if (m.hops > 0) " • ${m.hops} قفزة (${m.transport})" else " • مباشر"
                                Text(
                                    text = (if (m.isFromMe) "أنت" else m.senderName) + hopBadge,
                                    color = colors.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                when (m.kind) {
                                    "VOICE" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    m.mediaBase64?.let { b64 -> voiceManager.playBase64Audio(b64) {} }
                                                }
                                                .padding(vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = AcceptGreen, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(m.text, color = colors.textPrimary, fontSize = 13.sp)
                                        }
                                    }
                                    "IMAGE" -> {
                                        val bmp = remember(m.id) {
                                            m.mediaBase64?.let { b64 ->
                                                runCatching {
                                                    val bytes = Base64.decode(b64, Base64.NO_WRAP)
                                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                                }.getOrNull()
                                            }
                                        }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "صورة محلية",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(150.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        } else {
                                            Text(m.text, color = colors.textPrimary, fontSize = 12.sp)
                                        }
                                    }
                                    else -> Text(m.text, color = colors.textPrimary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // 8. Text + Offline Image Composer (Direct Target OR Broadcast to All)
                if (selectedTargetName != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.primary.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📩 إرسال مباشر إلى: $selectedTargetName",
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "بث للكل ✕",
                                color = RejectRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable {
                                    selectedTargetName = null
                                    selectedTargetIp = null
                                    selectedTargetBt = null
                                }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = { imagePicker.launch("image/*") }) {
                        Icon(Icons.Rounded.Image, contentDescription = "إرسال صورة محلية", tint = colors.accent)
                    }
                    OutlinedTextField(
                        value = meshDraft,
                        onValueChange = { meshDraft = it },
                        placeholder = {
                            Text(
                                text = if (selectedTargetName != null) "رسالة إلى $selectedTargetName..." else "اكتب رسالة بدون إنترنت...",
                                fontSize = 12.sp
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = meshDraft.isNotBlank(),
                        onClick = {
                            val target = selectedTargetName
                            if (target != null) {
                                OfflineNearbyMeshManager.sendDirectToRadarTarget(
                                    plainText = meshDraft,
                                    targetName = target,
                                    targetIp = selectedTargetIp,
                                    targetBtAddress = selectedTargetBt
                                )
                            } else {
                                OfflineNearbyMeshManager.sendMultiHopMessage(meshDraft)
                            }
                            meshDraft = ""
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text(if (selectedTargetName != null) "إرسال" else "بث", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showQrCameraScanner) {
        WaslQrCameraScannerSheet(
            title = "مسح رمز QR بالكاميرا",
            subtitle = "وجّه الكاميرا نحو بطاقة تعارف صديقك أو رمز الغرفة المحلية",
            onQrDecoded = { scanned ->
                showQrCameraScanner = false
                val keyCard = com.example.webrtccall.service.WaslMeshProtocol.parseOfflineKeyUri(scanned)
                if (keyCard != null) {
                    val norm = com.example.webrtccall.data.CallStorage.normalizePhone(keyCard.phone)
                    com.example.webrtccall.data.CallStorage(ctx.applicationContext).addSavedContact(norm, keyCard.displayName)
                    com.example.webrtccall.security.DeviceCryptoManager(ctx.applicationContext).savePeerPublicKey(norm, keyCard.publicKeyBase64)
                    Toast.makeText(ctx, "تم التعرف على ${keyCard.displayName} وحفظه للتواصل بدون إنترنت ✓", Toast.LENGTH_SHORT).show()
                    showOfflineKeyCard = false
                    onOpenOfflinePeerChat(norm, keyCard.displayName)
                } else if (OfflineNearbyMeshManager.joinRoomFromQrPayload(scanned)) {
                    Toast.makeText(ctx, "تم الانضمام للغرفة المحلية بنجاح ✓", Toast.LENGTH_SHORT).show()
                    showRoomQr = false
                } else {
                    Toast.makeText(ctx, "تم قراءة الرمز: ${scanned.take(40)}", Toast.LENGTH_SHORT).show()
                    offlineKeyImportDraft = scanned
                }
            },
            onDismiss = { showQrCameraScanner = false }
        )
    }
}

@Composable
private fun PulseRadarCanvas(
    isScanning: Boolean,
    wifiCount: Int,
    bleDistances: List<Float>,
    p2pCount: Int
) {
    val transition = rememberInfiniteTransition(label = "radar")
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "pulse"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = minOf(size.width, size.height) * 0.44f
        val ringColor = if (isScanning) Color(0xFF10B981) else Color(0xFF475569)

        listOf(0.33f, 0.66f, 1.0f).forEach { frac ->
            drawCircle(
                color = ringColor.copy(alpha = 0.28f),
                radius = maxR * frac,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )
        }

        if (isScanning) {
            drawCircle(
                color = ringColor.copy(alpha = (1f - pulse) * 0.45f),
                radius = maxR * pulse,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            rotate(degrees = sweepAngle, pivot = center) {
                drawLine(
                    color = Color(0xFF34D399).copy(alpha = 0.75f),
                    start = center,
                    end = Offset(center.x + maxR, center.y),
                    strokeWidth = 2.2.dp.toPx()
                )
            }
        }

        // Center device dot
        drawCircle(color = Color(0xFF38BDF8), radius = 6.dp.toPx(), center = center)

        // Plot Wi-Fi peers (green blips)
        for (i in 0 until wifiCount.coerceAtMost(8)) {
            val angle = Math.toRadians((i * 45.0) + 20.0)
            val r = maxR * 0.45f
            drawCircle(
                color = Color(0xFF10B981),
                radius = 5.dp.toPx(),
                center = Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat())
            )
        }
        // Plot BLE peers by RSSI proximity (amber blips)
        bleDistances.take(8).forEachIndexed { idx, distFrac ->
            val angle = Math.toRadians((idx * 50.0) + 110.0)
            val r = maxR * distFrac.coerceIn(0.25f, 0.92f)
            drawCircle(
                color = Color(0xFFF59E0B),
                radius = 5.dp.toPx(),
                center = Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat())
            )
        }
        // Plot Wi-Fi Direct peers (cyan blips)
        for (i in 0 until p2pCount.coerceAtMost(6)) {
            val angle = Math.toRadians((i * 60.0) + 220.0)
            val r = maxR * 0.72f
            drawCircle(
                color = Color(0xFF38BDF8),
                radius = 4.5.dp.toPx(),
                center = Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat())
            )
        }
    }
}

private fun rssiToRadiusFraction(rssi: Int): Float = when {
    rssi >= -55 -> 0.32f
    rssi >= -75 -> 0.62f
    else -> 0.88f
}

private fun formatDistanceMeters(estimatedMeters: Float, rssi: Int): String {
    val m = if (estimatedMeters > 0f) estimatedMeters else WaslBleMeshTransport.estimateDistanceMeters(rssi)
    return when {
        m <= 0f -> rssiDistanceLabel(rssi)
        m < 10f -> "~${String.format(java.util.Locale.US, "%.1f", m)} متر"
        else -> "~${m.toInt()} متر"
    }
}

private fun rssiDistanceLabel(rssi: Int): String = when {
    rssi >= -55 -> "قريب جدًا"
    rssi >= -75 -> "متوسط المسافة"
    else -> "بعيد نسبيًا"
}
