package com.example.webrtccall.ui.screens

import android.os.Build
import android.os.PowerManager
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.webrtccall.media.ImageMediaHelper
import com.example.webrtccall.model.CallUiState
import com.example.webrtccall.model.ChatWallpaper
import com.example.webrtccall.model.PrivacyVisibility
import com.example.webrtccall.model.ProfilePhotoItem
import com.example.webrtccall.ui.components.WaslAlertSheet
import com.example.webrtccall.ui.components.WaslAvatar
import com.example.webrtccall.ui.components.WaslBottomSheet
import com.example.webrtccall.ui.theme.AcceptGreen
import com.example.webrtccall.ui.theme.LocalWaslColors
import com.example.webrtccall.ui.theme.RejectRed
import com.example.webrtccall.ui.theme.WaslGold
import com.example.webrtccall.ui.theme.waslPressable

@Composable
fun TelegramFullSettingsScreen(
    state: CallUiState,
    onPickProfilePhoto: () -> Unit,
    onSelectActivePhoto: (String) -> Unit,
    onDeleteProfilePhoto: (String) -> Unit,
    onUpdateProfileInfo: (name: String, username: String, bio: String) -> Unit,
    onChangePhoneNumber: (String) -> Boolean,
    onSetPhotoVisibility: (PrivacyVisibility) -> Unit,
    onSetLastSeenVisibility: (PrivacyVisibility) -> Unit,
    onSetPhoneVisibility: (PrivacyVisibility) -> Unit,
    onSetCallVisibility: (PrivacyVisibility) -> Unit,
    onToggleNotifications: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    onSelectWallpaper: (ChatWallpaper) -> Unit,
    onSetFontScale: (Float) -> Unit,
    onToggleScreenshotBlocked: () -> Unit,
    onToggleHideNotificationPreview: () -> Unit = {},
    onToggleWipeOnFailedPin: () -> Unit = {},
    onSetDuressPin: (String?) -> Unit = {},
    onSetAppPin: (String?) -> Unit,
    onUnblockUser: (String) -> Unit,
    onRefreshStorageStats: () -> Unit,
    onClearCache: () -> Unit,
    onClearLocalMedia: () -> Unit,
    onClearCallHistory: () -> Unit,
    onForceReconnectSync: () -> Unit,
    onDismissStatus: () -> Unit,
    onRequestExportBackup: (passphrase: String) -> Unit = {},
    onRequestImportBackup: (passphrase: String) -> Unit = {},
    onSwitchAccount: (phone: String, name: String) -> Unit = { _, _ -> },
    onAddAccount: (phone: String, name: String) -> Unit = { _, _ -> },
    onSetBubbleCornerDp: (Int) -> Unit = {},
    onSetAutoLockMinutes: (Int) -> Unit = {},
    onSetAutoCacheDays: (Int) -> Unit = {},
    onTogglePowerSaving: () -> Unit = {},
    onAddPrivacyException: (phone: String, allow: Boolean) -> Unit = { _, _ -> },
    onRemovePrivacyException: (phone: String, allow: Boolean) -> Unit = { _, _ -> },
    onRequestBatteryExemption: () -> Unit = {},
    onRegenerateRecoveryKey: () -> Unit = {},
    onToggleLinkPreviews: () -> Unit = {},
    onToggleAdaptiveVideoBitrate: () -> Unit = {},
    onSetVaultPin: (String?) -> Unit = {},
    onRequestActiveSessions: () -> Unit = {},
    onRevokeSession: (String) -> Unit = {},
    onSetBackupSchedule: (String) -> Unit = {},
    onToggle24HourFormat: () -> Unit = {},
    onSetAppLanguage: (com.example.webrtccall.ui.AppLanguage) -> Unit = {},
    onSetAccentPalette: (com.example.webrtccall.ui.theme.WaslAccentPalette) -> Unit = {},
    onRotateQrToken: () -> Unit = {},
    onResolveQrLink: (String) -> Unit = {},
    onSaveProxyConfig: (Boolean, String, Int, String) -> Unit = { _, _, _, _ -> },
    onQuickLockApp: () -> Unit = {},
    onPreviewVoiceUi: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = LocalWaslColors.current
    val activePhotoRef = remember(state.profilePhotos, state.activeProfilePhotoId) {
        state.profilePhotos.firstOrNull { it.id == state.activeProfilePhotoId }?.storedRef
            ?: state.profilePhotos.firstOrNull()?.storedRef
    }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showChangePhoneDialog by remember { mutableStateOf(false) }
    var showPhotoGalleryDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showChatSettingsDialog by remember { mutableStateOf(false) }
    var showStorageDialog by remember { mutableStateOf(false) }
    var showDevicesDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showBlockedDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showAccountsDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showAdvancedDialog by remember { mutableStateOf(false) }
    var showRecoveryKeyDialog by remember { mutableStateOf(false) }
    var showDuressPinDialog by remember { mutableStateOf(false) }
    var duressPinDraft by remember { mutableStateOf("") }
    var showVaultPinSetupDialog by remember { mutableStateOf(false) }
    var vaultPinSetupDraft by remember { mutableStateOf("") }
    var showProxySheet by remember { mutableStateOf(false) }
    var showNearbyMeshSheet by remember { mutableStateOf(false) }
    var showInstructionsSheet by remember { mutableStateOf(false) }
    var showLanMigrationSheet by remember { mutableStateOf(false) }
    var showLanMigrationScanner by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showAccentSheet by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    var pinDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live confirmation feedback banner
        state.statusMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AcceptGreen.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDismissStatus)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(msg, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("إخفاء", color = colors.accent, fontSize = 11.sp)
                }
            }
        }

        // 1. Clean Brand Profile Header (Zero loud gradients, crisp elevated card + subtle border)
        Card(
            colors = CardDefaults.cardColors(containerColor = if (colors.isDark) colors.surface else colors.primary),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, if (colors.isDark) colors.divider else Color.Transparent, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(modifier = Modifier.clickable { showPhotoGalleryDialog = true }) {
                        WaslAvatar(
                            seed = state.localUserId,
                            name = state.localUserName,
                            size = 88.dp,
                            avatarRef = activePhotoRef,
                            borderBg = Color(0xFF0E3440)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.primary)
                            .border(2.dp, Color(0xFF0E3440), CircleShape)
                            .clickable(onClick = onPickProfilePhoto),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = "رفع صورة شخصية",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = state.localUserName,
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(state.localUserId)
                        if (state.localUsername.isNotBlank()) append(" • @${state.localUsername}")
                    },
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp
                )
                if (state.localBio.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = state.localBio,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                            .clickable { showPhotoGalleryDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.AddAPhoto, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("صوري (${state.profilePhotos.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                            .clickable { showEditProfileDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Edit, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("تعديل", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = WaslGold.copy(alpha = 0.22f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, WaslGold.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable(onClick = onQuickLockApp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = WaslGold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("قفل الآن", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 2. Account Info Card (Like Telegram's "الحساب" Block)
        SettingsGroupCard(title = "الحساب") {
            TelegramSettingsRow(
                icon = Icons.Rounded.Phone,
                iconBg = Color(0xFF10B981),
                title = state.localUserId,
                subtitle = "اضغط لتغيير رقم الجوال",
                onClick = { showChangePhoneDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.AlternateEmail,
                iconBg = Color(0xFF0EA5E9),
                title = if (state.localUsername.isNotBlank()) "@${state.localUsername}" else "لا يوجد اسم مستخدم",
                subtitle = "اسم المستخدم",
                onClick = { showEditProfileDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.QrCode2,
                iconBg = Color(0xFF8B5CF6),
                title = "نقل المحادثات لهاتف جديد (Wi-Fi + QR)",
                subtitle = "نقل كامل ومشفّر بين هاتفين بدون إنترنت ولا سحابة",
                onClick = { showLanMigrationSheet = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Info,
                iconBg = Color(0xFF8B5CF6),
                title = state.localBio.ifBlank { "أضف نبذة تعريفية عنك..." },
                subtitle = "النبذة التعريفية (Bio)",
                onClick = { showEditProfileDialog = true }
            )
        }

        // 3. Main Telegram Settings Block
        SettingsGroupCard(title = com.example.webrtccall.ui.tr("الإعدادات", "Settings")) {
            TelegramSettingsRow(
                icon = Icons.Rounded.Public,
                iconBg = Color(0xFF0EA5E9),
                title = com.example.webrtccall.ui.tr("اللغة / Language", "Language / اللغة"),
                subtitle = com.example.webrtccall.ui.WaslLocale.languageDisplayName(state.appLanguage, com.example.webrtccall.ui.LocalWaslIsArabic.current),
                onClick = { showLanguageSheet = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Palette,
                iconBg = state.accentPalette.primaryDark,
                title = com.example.webrtccall.ui.tr("لون الهوية المخصص", "App Accent Color"),
                subtitle = if (com.example.webrtccall.ui.LocalWaslIsArabic.current) state.accentPalette.nameAr else state.accentPalette.nameEn,
                onClick = { showAccentSheet = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Lock,
                iconBg = Color(0xFF64748B),
                title = com.example.webrtccall.ui.tr("الخصوصية والأمان", "Privacy & Security"),
                subtitle = com.example.webrtccall.ui.tr(
                    "الصورة: ${state.photoVisibility.labelAr} • الظهور: ${state.lastSeenVisibility.labelAr}",
                    "Photo: ${state.photoVisibility.labelAr} • Last Seen: ${state.lastSeenVisibility.labelAr}"
                ),
                onClick = { showPrivacyDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Notifications,
                iconBg = Color(0xFFEF4444),
                title = com.example.webrtccall.ui.tr("الإشعارات والأصوات", "Notifications & Sounds"),
                subtitle = if (state.notificationsEnabled)
                    com.example.webrtccall.ui.tr("مفعّلة • الخدمة الخلفية نشطة", "Enabled • Background service active")
                else com.example.webrtccall.ui.tr("مكتومة", "Muted"),
                trailing = {
                    Switch(checked = state.notificationsEnabled, onCheckedChange = { onToggleNotifications() })
                },
                onClick = onToggleNotifications
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Palette,
                iconBg = Color(0xFF06B6D4),
                title = com.example.webrtccall.ui.tr("إعدادات المحادثات والمظهر", "Chat & Appearance"),
                subtitle = com.example.webrtccall.ui.tr(
                    "${if (state.isDarkTheme) "داكن" else "فاتح"} • خلفية ${state.chatWallpaper.labelAr}",
                    "${if (state.isDarkTheme) "Dark" else "Light"} • ${state.chatWallpaper.labelAr} wallpaper"
                ),
                onClick = { showChatSettingsDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Storage,
                iconBg = Color(0xFF22C55E),
                title = com.example.webrtccall.ui.tr("البيانات والتخزين", "Data & Storage"),
                subtitle = com.example.webrtccall.ui.tr("إدارة الوسائط والكاش وسجل المكالمات", "Manage media, cache & call logs"),
                onClick = {
                    onRefreshStorageStats()
                    showStorageDialog = true
                }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            val batteryCtx = androidx.compose.ui.platform.LocalContext.current
            val isIgnoringBattery = remember {
                runCatching {
                    val pm = batteryCtx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M ||
                        pm?.isIgnoringBatteryOptimizations(batteryCtx.packageName) == true
                }.getOrDefault(true)
            }
            TelegramSettingsRow(
                icon = Icons.Rounded.Shield,
                iconBg = if (isIgnoringBattery) Color(0xFF10B981) else Color(0xFFF59E0B),
                title = "ثبات العمل في الخلفية والرادار",
                subtitle = if (isIgnoringBattery) "مستثنى من إغلاق البطارية ✓ (يعمل بسلاسة)" else "اضغط للاستثناء حتى لا يغلق النظام الرادار والمكالمات",
                onClick = {
                    runCatching {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                android.net.Uri.parse("package:${batteryCtx.packageName}")
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            batteryCtx.startActivity(intent)
                        }
                    }.onFailure {
                        runCatching {
                            batteryCtx.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.QrCode2,
                iconBg = Color(0xFF8B5CF6),
                title = "نقل المحادثات لهاتف جديد (Wi-Fi + QR)",
                subtitle = "نقل كامل ومشفّر بين هاتفين بدون إنترنت ولا سحابة",
                onClick = { showLanMigrationSheet = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Info,
                iconBg = Color(0xFF0EA5E9),
                title = com.example.webrtccall.ui.tr("تعليمات", "Guide & Help"),
                subtitle = com.example.webrtccall.ui.tr("شرح مختصر وبسيط لكل ميزات تطبيق وَصل", "Simple overview of all Wasl features"),
                onClick = { showInstructionsSheet = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Devices,
                iconBg = Color(0xFFF59E0B),
                title = com.example.webrtccall.ui.tr("الأجهزة وحالة التشفير", "Devices & Encryption"),
                subtitle = "${Build.MANUFACTURER} ${Build.MODEL} • Keystore",
                onClick = { showDevicesDialog = true }
            )
        }

        // 4. Quick Security Toggles Card
        SettingsGroupCard(title = com.example.webrtccall.ui.tr("حماية سريعة", "Quick Security & Preferences")) {
            TelegramSettingsRow(
                icon = Icons.Rounded.Key,
                iconBg = WaslGold,
                title = com.example.webrtccall.ui.tr("قفل رمز المرور (PIN + البصمة)", "App Lock (PIN + Biometric)"),
                subtitle = if (state.isAppLockEnabled)
                    com.example.webrtccall.ui.tr("مفعّل • مع الفتح بالبصمة/الوجه", "Enabled • Biometric unlock active")
                else com.example.webrtccall.ui.tr("غير مفعّل", "Disabled"),
                onClick = {
                    if (state.isAppLockEnabled) onSetAppPin(null)
                    else {
                        pinDraft = ""
                        showPinDialog = true
                    }
                }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Key,
                iconBg = WaslGold,
                title = "الحماية من الانتحال ورمز الاسترداد",
                subtitle = state.deviceIntegritySummary.ifBlank { "جهازك موثّق • اعرض رمز الاسترداد" },
                onClick = { showRecoveryKeyDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Notifications,
                iconBg = Color(0xFF8B5CF6),
                title = "إخفاء محتوى الإشعارات",
                subtitle = if (state.hideNotificationPreview) "يظهر «لديك رسالة جديدة» فقط على شاشة القفل" else "يعرض اسم المرسل ونص الرسالة",
                trailing = { Switch(checked = state.hideNotificationPreview, onCheckedChange = { onToggleHideNotificationPreview() }) },
                onClick = onToggleHideNotificationPreview
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Public,
                iconBg = Color(0xFF0EA5E9),
                title = "معاينة الروابط تلقائيًا",
                subtitle = if (state.linkPreviewsEnabled) "عرض عنوان ووصف الروابط داخل المحادثات" else "متوقف لحماية الخصوصية وتوفير البيانات",
                trailing = { Switch(checked = state.linkPreviewsEnabled, onCheckedChange = { onToggleLinkPreviews() }) },
                onClick = onToggleLinkPreviews
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Schedule,
                iconBg = Color(0xFFF59E0B),
                title = com.example.webrtccall.ui.tr("نظام عرض الوقت (12 / 24 ساعة)", "Time Format (12h / 24h)"),
                subtitle = if (state.use24HourFormat)
                    com.example.webrtccall.ui.tr("نظام 24 ساعة (مثال: 13:25)", "24-hour clock (e.g. 13:25)")
                else com.example.webrtccall.ui.tr("نظام 12 ساعة (مثال: 1:25 م)", "12-hour clock (e.g. 1:25 PM)"),
                trailing = { Switch(checked = state.use24HourFormat, onCheckedChange = { onToggle24HourFormat() }) },
                onClick = onToggle24HourFormat
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Wifi,
                iconBg = AcceptGreen,
                title = "ضبط جودة الفيديو تلقائيًا",
                subtitle = if (state.adaptiveVideoBitrateEnabled) "يخفض استهلاك البيانات تلقائيًا عند ضعف الشبكة" else "جودة ثابتة عالية",
                trailing = { Switch(checked = state.adaptiveVideoBitrateEnabled, onCheckedChange = { onToggleAdaptiveVideoBitrate() }) },
                onClick = onToggleAdaptiveVideoBitrate
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Lock,
                iconBg = Color(0xFF6366F1),
                title = "رمز الخزنة المخفية",
                subtitle = if (state.hasVaultPin) "مُفعّل برمز منفصل عن رمز التطبيق" else "تعيين رمز سري خاص لإخفاء المحادثات",
                onClick = {
                    vaultPinSetupDraft = ""
                    showVaultPinSetupDialog = true
                }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Lock,
                iconBg = RejectRed,
                title = "رمز الطوارئ (مسح الخزنة صامتًا)",
                subtitle = if (state.isDuressPinEnabled) "مُفعّل • اضغط لتعديله أو إلغائه" else "رمز ثانٍ يمسح الخزنة السرية بصمت عند الحاجة",
                onClick = {
                    duressPinDraft = ""
                    showDuressPinDialog = true
                }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Delete,
                iconBg = Color(0xFFDC2626),
                title = "مسح الخزنة بعد 10 محاولات خاطئة",
                subtitle = if (state.wipeOnFailedPin) "مُفعّل لحماية بياناتك تلقائيًا" else "متوقف",
                trailing = { Switch(checked = state.wipeOnFailedPin, onCheckedChange = { onToggleWipeOnFailedPin() }) },
                onClick = onToggleWipeOnFailedPin
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Backup,
                iconBg = Color(0xFF0EA5E9),
                title = "النسخ الاحتياطي والاستعادة",
                subtitle = "تصدير أو استيراد المحادثات وجهات الاتصال بكلمة مرور",
                onClick = { showBackupDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.SwitchAccount,
                iconBg = Color(0xFF8B5CF6),
                title = "تعدد الحسابات والتبديل السريع",
                subtitle = "${state.savedAccounts.size.coerceAtLeast(1)} حساب محفوظ على الجهاز",
                onClick = { showAccountsDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.QrCode2,
                iconBg = Color(0xFF14B8A6),
                title = "رمز QR الشخصي الآمن",
                subtitle = "رابط مجهول بدون رقم جوالك أو اسمك للإضافة السريعة",
                onClick = { showQrDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Shield,
                iconBg = Color(0xFF7C3AED),
                title = "البروكسي وإخفاء الـ IP (Tor / SOCKS5)",
                subtitle = if (state.proxyEnabled) "مُفعّل • ${state.proxyType} (${state.proxyHost}:${state.proxyPort})" else "اتصال مباشر — اضغط لتفعيل Tor أو SOCKS5",
                onClick = { showProxySheet = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Wifi,
                iconBg = Color(0xFF059669),
                title = "التواصل المحلي بدون إنترنت (Nearby Mesh)",
                subtitle = "اكتشاف ومراسلة أجهزة وَصل القريبة عبر Wi-Fi / Hotspot",
                onClick = { showNearbyMeshSheet = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            val ctx = LocalContext.current
            val isIgnoringBattery = remember {
                val pm = ctx.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
                pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true
            }
            TelegramSettingsRow(
                icon = Icons.Rounded.BatterySaver,
                iconBg = if (isIgnoringBattery) AcceptGreen else Color(0xFFF59E0B),
                title = "استثناء تحسين البطارية (مكالمات 24/7)",
                subtitle = if (isIgnoringBattery) "مُستثنى ✓ — المكالمات تصل في الخلفية بأعلى ثبات" else "مقيّد — اضغط لاستثناء وَصل من قيود البطارية",
                onClick = onRequestBatteryExemption
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.BatterySaver,
                iconBg = Color(0xFF10B981),
                title = "التخصيص المتقدم وتوفير الطاقة",
                subtitle = "الفقاعات ${state.bubbleCornerDp}dp • قفل تلقائي ${if (state.autoLockMinutes == 0) "فوري" else "${state.autoLockMinutes}د"} • كاش ${state.autoCacheCleanDays} أيام",
                onClick = { showAdvancedDialog = true }
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Screenshot,
                iconBg = Color(0xFF6366F1),
                title = "منع لقطات الشاشة (FLAG_SECURE)",
                subtitle = if (state.isScreenshotBlocked) "مفعّل — التصوير محجوب" else "غير مفعّل",
                trailing = {
                    Switch(checked = state.isScreenshotBlocked, onCheckedChange = { onToggleScreenshotBlocked() })
                },
                onClick = onToggleScreenshotBlocked
            )
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(start = 62.dp))
            TelegramSettingsRow(
                icon = Icons.Rounded.Block,
                iconBg = RejectRed,
                title = "المستخدمون المحظورون",
                subtitle = "${state.blockedPhones.size} مستخدم",
                onClick = { showBlockedDialog = true }
            )
        }

        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RejectRed.copy(alpha = 0.16f))
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = RejectRed)
            Spacer(Modifier.width(8.dp))
            Text("تسجيل الخروج من الحساب", color = RejectRed, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))
    }

    // --- Backup & Restore Bottom Sheet (with Schedule & Password Protection) ---
    if (showBackupDialog) {
        var backupPass by remember { mutableStateOf("") }
        var backupErr by remember { mutableStateOf<String?>(null) }
        val lastBackupLabel = remember(state.lastBackupTimestamp, state.use24HourFormat) {
            if (state.lastBackupTimestamp <= 0L) "لم يتم إنشاء نسخة احتياطية بعد"
            else "آخر نسخة: " + com.example.webrtccall.ui.TimeFormatHelper.formatDateTime(state.lastBackupTimestamp, is24Hour = state.use24HourFormat)
        }
        WaslBottomSheet(
            title = "النسخ الاحتياطي والاستعادة",
            subtitle = lastBackupLabel,
            onDismiss = { showBackupDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "احفظ محادثاتك ومجموعاتك وجهات اتصالك في ملف محمي بكلمة مرور لاستعادتها على أي جهاز بضغطة زر.",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                Text("الجدولة التلقائية:", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("off" to "إيقاف", "daily" to "يوميًا", "weekly" to "أسبوعيًا").forEach { (key, label) ->
                        FilterChip(
                            selected = state.backupSchedule == key,
                            onClick = { onSetBackupSchedule(key) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = backupPass,
                    onValueChange = {
                        backupPass = it
                        backupErr = null
                    },
                    label = { Text("كلمة مرور النسخة (6 أحرف فأكثر)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                backupErr?.let { err ->
                    Text(err, color = RejectRed, fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (backupPass.length < 6) {
                                backupErr = "أدخل كلمة مرور من 6 أحرف على الأقل"
                            } else {
                                showBackupDialog = false
                                onRequestExportBackup(backupPass)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("تصدير نسخة", color = Color.White, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            if (backupPass.isBlank()) {
                                backupErr = "أدخل كلمة مرور النسخة لاستعادتها"
                            } else {
                                showBackupDialog = false
                                onRequestImportBackup(backupPass)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("استعادة نسخة", color = colors.accent, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    // --- Hidden Vault PIN Setup Sheet ---
    if (showVaultPinSetupDialog) {
        WaslBottomSheet(
            title = "رمز الخزنة المخفية",
            subtitle = "رمز منفصل لفتح المحادثات المخفية وإخفائها عن البحث",
            onDismiss = { showVaultPinSetupDialog = false },
            allowExpandToggle = false
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = vaultPinSetupDraft,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) vaultPinSetupDraft = it },
                    label = { Text("أدخل رمز الخزنة الجديد (4–8 أرقام)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.hasVaultPin) {
                        OutlinedButton(
                            onClick = {
                                onSetVaultPin(null)
                                showVaultPinSetupDialog = false
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("إلغاء الرمز", color = RejectRed)
                        }
                    }
                    Button(
                        enabled = vaultPinSetupDraft.length >= 4,
                        onClick = {
                            onSetVaultPin(vaultPinSetupDraft)
                            showVaultPinSetupDialog = false
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("حفظ الرمز", color = Color.White)
                    }
                }
            }
        }
    }

    // --- Multi-Account Switcher Dialog (No SMS required) ---
    if (showAccountsDialog) {
        var newAccName by remember { mutableStateOf("") }
        var newAccPhone by remember { mutableStateOf("") }
        WaslAlertSheet(
            onDismissRequest = { showAccountsDialog = false },
            containerColor = colors.surface,
            title = { Text("تعدد الحسابات (Multi-Account)", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.savedAccounts.forEach { acc ->
                        val isCurrent = acc.phone == state.localUserId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) colors.primary.copy(alpha = 0.16f) else colors.bg,
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (!isCurrent) {
                                    onSwitchAccount(acc.phone, acc.name)
                                    showAccountsDialog = false
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(acc.name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(acc.phone, color = colors.textSecondary, fontSize = 11.sp)
                                }
                                Text(
                                    text = if (isCurrent) "نشط الآن ✓" else "تبديل",
                                    color = if (isCurrent) AcceptGreen else colors.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = colors.divider)
                    Text("إضافة حساب آخر (بدون SMS):", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = newAccName, onValueChange = { newAccName = it }, label = { Text("الاسم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newAccPhone, onValueChange = { newAccPhone = it }, label = { Text("رقم الجوال") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (newAccPhone.filter { it.isDigit() }.length >= 7) {
                                onAddAccount(newAccPhone.trim(), newAccName.trim().ifBlank { newAccPhone.trim() })
                                showAccountsDialog = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("إضافة والتبديل فورًا", color = Color.White, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountsDialog = false }) { Text("إغلاق", color = colors.textSecondary) }
            }
        )
    }

    // --- Personal Genuine ISO/IEC 18004 Anonymous QR Card (ZERO phone & ZERO name in QR!) ---
    if (showQrDialog) {
        val ctx = LocalContext.current
        var peerQrLinkDraft by remember { mutableStateOf("") }
        val qrPayload = remember(state.opaqueQrToken) {
            "wasl://connect?t=${state.opaqueQrToken}"
        }
        val qrBitmap = remember(qrPayload) {
            com.example.webrtccall.security.RealQrCodeEncoder.renderBitmap(
                text = qrPayload,
                sizePx = 720,
                foregroundColor = android.graphics.Color.parseColor("#0A1622"),
                backgroundColor = android.graphics.Color.WHITE
            )
        }
        WaslAlertSheet(
            onDismissRequest = { showQrDialog = false },
            containerColor = colors.surface,
            title = { Text("بطاقة QR الآمنة — وَصل", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(230.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "رمز QR الآمن المجهول",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                    }
                    Surface(
                        color = AcceptGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "رابط مجهول آمن — لا يحتوي على رقم جوالك ولا اسمك",
                            color = AcceptGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                val saved = com.example.webrtccall.media.ImageMediaHelper.saveBitmapToGallery(
                                    ctx,
                                    qrBitmap,
                                    "Wasl_QR_Safe"
                                )
                                android.widget.Toast.makeText(
                                    ctx,
                                    if (saved) "تم حفظ رمز QR في معرض الصور" else "تعذّر حفظ الصورة",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                        ) {
                            Text("حفظ كصورة", color = Color.White, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(qrPayload))
                                android.widget.Toast.makeText(ctx, "تم نسخ الرابط المجهول الآمن", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("نسخ الرابط", color = colors.accent, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onRotateQrToken,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("تجديد الرمز", color = WaslGold, fontSize = 11.sp)
                        }
                    }
                    HorizontalDivider(color = colors.divider)
                    OutlinedTextField(
                        value = peerQrLinkDraft,
                        onValueChange = { peerQrLinkDraft = it },
                        label = { Text("ألصق رابط QR لصديق (wasl://connect?t=...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = peerQrLinkDraft.trim().length >= 10,
                        onClick = {
                            onResolveQrLink(peerQrLinkDraft.trim())
                            peerQrLinkDraft = ""
                            showQrDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AcceptGreen)
                    ) {
                        Text("التواصل عبر رمز QR", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialog = false }) { Text("إغلاق", color = colors.accent) }
            }
        )
    }

    // --- SOCKS5 / Tor Proxy Configuration Sheet ---
    if (showProxySheet) {
        var enabled by remember(state.proxyEnabled) { mutableStateOf(state.proxyEnabled) }
        var host by remember(state.proxyHost) { mutableStateOf(state.proxyHost) }
        var portStr by remember(state.proxyPort) { mutableStateOf(state.proxyPort.toString()) }
        var type by remember(state.proxyType) { mutableStateOf(state.proxyType) }

        WaslBottomSheet(
            title = "البروكسي وإخفاء الـ IP",
            subtitle = "تمرير الاتصال عبر Tor (Orbot) أو خادم SOCKS5 / HTTP",
            onDismiss = { showProxySheet = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("تفعيل البروكسي", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SOCKS5" to "SOCKS5 (Tor/Orbot)", "HTTP" to "HTTP Proxy").forEach { (k, lbl) ->
                        FilterChip(selected = type == k, onClick = { type = k }, label = { Text(lbl, fontSize = 12.sp) })
                    }
                }
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("عنوان الخادم (مثال Orbot: 127.0.0.1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = portStr,
                    onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) portStr = it },
                    label = { Text("المنفذ (مثال Tor: 9050)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onSaveProxyConfig(enabled, host, portStr.toIntOrNull() ?: 9050, type)
                        showProxySheet = false
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("حفظ وتطبيق إعدادات البروكسي", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // --- Multi-Hop Offline Radar Hub (Radar + Walkie-Talkie + QR Room + Images + Wi-Fi Direct + LoRa) ---
    if (showNearbyMeshSheet) {
        com.example.webrtccall.ui.components.OfflineRadarMeshSheet(
            localUserName = state.localUserName,
            localUserId = state.localUserId,
            onDismiss = { showNearbyMeshSheet = false }
        )
    }

    if (showLanMigrationSheet) {
        val migCtx = androidx.compose.ui.platform.LocalContext.current
        val migScope = androidx.compose.runtime.rememberCoroutineScope()
        val migStatus by com.example.webrtccall.service.WaslLanMigrationManager.status.collectAsState()
        val migQr by com.example.webrtccall.service.WaslLanMigrationManager.qrPayload.collectAsState()
        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose { com.example.webrtccall.service.WaslLanMigrationManager.stopSenderServer() }
        }
        WaslBottomSheet(
            title = "نقل المحادثات لهاتف جديد",
            subtitle = "مباشرةً عبر Wi-Fi + QR مشفّر بدون إنترنت ولا سحابة",
            onDismiss = {
                com.example.webrtccall.service.WaslLanMigrationManager.stopSenderServer()
                showLanMigrationSheet = false
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(migStatus, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (!migQr.isNullOrBlank()) {
                    val bmp = remember(migQr) {
                        com.example.webrtccall.security.RealQrCodeEncoder.renderBitmap(migQr!!, sizePx = 560)
                    }
                    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(190.dp)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "QR نقل المحادثات",
                            modifier = Modifier.fillMaxSize().padding(8.dp)
                        )
                    }
                }
                Button(
                    onClick = { com.example.webrtccall.service.WaslLanMigrationManager.startSenderServer(migCtx) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("أنا الهاتف القديم (توليد رمز QR للنقل)", color = Color.White, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { showLanMigrationScanner = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("أنا الهاتف الجديد (مسح رمز QR بالكاميرا)", color = AcceptGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showLanMigrationScanner) {
        val migCtx = androidx.compose.ui.platform.LocalContext.current
        val migScope = androidx.compose.runtime.rememberCoroutineScope()
        com.example.webrtccall.ui.components.WaslQrCameraScannerSheet(
            title = "مسح رمز نقل المحادثات",
            subtitle = "وجّه الكاميرا نحو شاشة هاتفك القديم المتصل بنفس Wi-Fi",
            onQrDecoded = { scanned ->
                showLanMigrationScanner = false
                migScope.launch {
                    val (_, msg) = com.example.webrtccall.service.WaslLanMigrationManager.receiveAndRestore(migCtx, scanned)
                    android.widget.Toast.makeText(migCtx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { showLanMigrationScanner = false }
        )
    }

    if (showAccentSheet) {
        WaslBottomSheet(
            title = com.example.webrtccall.ui.tr("اختر لون التطبيق المفضل", "Choose Accent Color"),
            subtitle = com.example.webrtccall.ui.tr("يتغير لون الأزرار والفقاعات والشارات فورياً", "Updates buttons, bubbles, and badges instantly"),
            onDismiss = { showAccentSheet = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.example.webrtccall.ui.theme.WaslAccentPalette.entries.forEach { pal ->
                    val selected = state.accentPalette == pal
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) pal.primaryDark.copy(alpha = 0.16f) else colors.card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) pal.primaryDark else colors.divider,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                onSetAccentPalette(pal)
                                showAccentSheet = false
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(pal.primaryDark)
                                    .border(2.dp, pal.accentDark, CircleShape)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = if (com.example.webrtccall.ui.LocalWaslIsArabic.current) pal.nameAr else pal.nameEn,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Text("✓", color = pal.accentDark, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLanguageSheet) {
        WaslBottomSheet(
            title = com.example.webrtccall.ui.tr("اختر لغة التطبيق", "Choose App Language"),
            subtitle = com.example.webrtccall.ui.tr(
                "يتبع التطبيق لغة الجهاز تلقائياً أو يمكنك اختيار اللغة يدوياً",
                "Follows your device language automatically or choose manually"
            ),
            onDismiss = { showLanguageSheet = false }
        ) {
            val options = listOf(
                Triple(
                    com.example.webrtccall.ui.AppLanguage.SYSTEM,
                    com.example.webrtccall.ui.tr("تلقائي (حسب لغة الجهاز)", "System Default (Device Language)"),
                    com.example.webrtccall.ui.tr("يعرض العربية إذا كان الجهاز عربي والإنجليزية إذا كان إنجليزي", "Matches Arabic or English automatically from your phone")
                ),
                Triple(
                    com.example.webrtccall.ui.AppLanguage.ARABIC,
                    "العربية",
                    "Arabic (RTL)"
                ),
                Triple(
                    com.example.webrtccall.ui.AppLanguage.ENGLISH,
                    "English",
                    "الإنجليزية (LTR)"
                )
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (lang, title, desc) ->
                    val selected = state.appLanguage == lang
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) colors.primary.copy(alpha = 0.16f) else colors.card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) colors.primary else colors.divider,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                onSetAppLanguage(lang)
                                showLanguageSheet = false
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = desc,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            if (selected) {
                                Text("✓", color = colors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInstructionsSheet) {
        val guideItems = listOf(
            "💬 المحادثات والمكالمات اليومية" to
                "تواصل برسائل نصية وصوتية وصور وفيديوهات وملفات وموقع جغرافي ومكالمات صوت وفيديو عالية الجودة، وكلها محمية تلقائياً بين جهازك وجهاز الطرف الآخر دون أن يطّلع عليها أحد.",
            "📡 التواصل بدون إنترنت (الرادار المحلي)" to
                "افتح الرادار من الشريط العلوي واضغط «تشغيل الرادار». سيظهر لك فوراً مستخدمو «وَصل» القريبون منك بالاسم والمسافة التقريبية بالأمتار، ومع أي شخص يظهر اضغط «محادثة» لفتح محادثته فوراً بدون إنترنت.",
            "🔗 كيف تعمل القفزات (افتراضي 64 وحتى 128 قفزة)؟" to
                "إذا كان صديقك بعيداً أو بدون إنترنت، تنتقل رسالتك تلقائياً وبأمان عبر هواتف مستخدمي «وَصل» القريبين (حتى 64 أو 128 قفزة ولمدة 72 ساعة) دون أن يقرأها أي وسيط، وأول هاتف يتصل بالإنترنت يمرّرها للخادم تلقائياً.",
            "📷 التعارف الفوري بدون إنترنت (رمز QR)" to
                "من داخل الرادار اضغط أيقونة المفتاح لعرض رمز QR الخاص بك أو اضغط «مسح QR صديق بالكاميرا» لمسح رمز صديقك وبدء المحادثة والمكالمات المحلية معه فوراً دون الحاجة لأي إنترنت مسبق.",
            "🎙️ اللاسلكي الصوتي والغرف المحلية" to
                "داخل الرادار يمكنك الضغط مطوّلاً على زر اللاسلكي للتحدث وإفلاته للإرسال الفوري لكل من حولك، أو إنشاء غرفة محلية خاصة والانضمام لها عبر رمز QR.",
            "🛡️ الخصوصية والخزنة السرية وخريطة القرب" to
                "يمكنك قفل التطبيق بالبصمة أو PIN، إخفاء محادثات خاصة داخل الخزنة السرية، وفتح خريطة القرب والوسطاء مباشرةً بالبصمة والتوثيق التشفيري لجهازك دون الحاجة لكلمة مرور يدوية.",
            "🔋 نصيحة مهمة لأفضل أداء وثبات" to
                "فعّل خيار «ثبات العمل في الخلفية والرادار» في الإعدادات لمنع إغلاق التطبيق عند قفل الشاشة، وعلى الأجهزة القديمة مثل Galaxy J6 تأكد من تشغيل البلوتوث والموقع (GPS) معاً عند استخدام الرادار."
        )
        WaslBottomSheet(
            title = "تعليمات استخدام وَصل",
            subtitle = "دليل مختصر وبسيط لكل ميزات التطبيق",
            onDismiss = { showInstructionsSheet = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                guideItems.forEach { (heading, desc) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = heading,
                                color = colors.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = desc,
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Advanced Customization, Privacy Exceptions, Auto-Lock, Auto-Cache & Power Saving ---
    if (showAdvancedDialog) {
        var exPhone by remember { mutableStateOf("") }
        WaslAlertSheet(
            onDismissRequest = { showAdvancedDialog = false },
            containerColor = colors.surface,
            title = { Text("التخصيص المتقدم والخصوصية", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("استدارة زوايا فقاعات المحادثة:", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10 to "حادة", 16 to "متوازنة", 22 to "دائرية").forEach { (dp, lbl) ->
                            FilterChip(selected = state.bubbleCornerDp == dp, onClick = { onSetBubbleCornerDp(dp) }, label = { Text(lbl, fontSize = 11.sp) })
                        }
                    }

                    Text("القفل التلقائي بعد الخمول:", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "فوري", 1 to "1د", 5 to "5د", 15 to "15د").forEach { (m, lbl) ->
                            FilterChip(selected = state.autoLockMinutes == m, onClick = { onSetAutoLockMinutes(m) }, label = { Text(lbl, fontSize = 11.sp) })
                        }
                    }

                    Text("الحذف التلقائي للكاش القديم:", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1 to "يوم", 7 to "أسبوع", 30 to "شهر").forEach { (d, lbl) ->
                            FilterChip(selected = state.autoCacheCleanDays == d, onClick = { onSetAutoCacheDays(d) }, label = { Text(lbl, fontSize = 11.sp) })
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("وضع توفير الطاقة والبطارية", color = colors.textPrimary, fontSize = 13.sp)
                        Switch(checked = state.powerSavingMode, onCheckedChange = { onTogglePowerSaving() })
                    }

                    HorizontalDivider(color = colors.divider)
                    Text("استثناءات الخصوصية (السماح/المنع الدائم):", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = exPhone,
                        onValueChange = { exPhone = it },
                        label = { Text("رقم الجوال للاستثناء") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (exPhone.filter { it.isDigit() }.length >= 7) {
                                    onAddPrivacyException(exPhone.trim(), true)
                                    exPhone = ""
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = AcceptGreen)
                        ) {
                            Text("سماح دائم", color = Color.White, fontSize = 11.sp)
                        }
                        Button(
                            onClick = {
                                if (exPhone.filter { it.isDigit() }.length >= 7) {
                                    onAddPrivacyException(exPhone.trim(), false)
                                    exPhone = ""
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = RejectRed)
                        ) {
                            Text("منع دائم", color = Color.White, fontSize = 11.sp)
                        }
                    }
                    if (state.privacyAllowExceptions.isNotEmpty()) {
                        Text("مسموح لهم دائمًا: ${state.privacyAllowExceptions.joinToString(", ")}", color = AcceptGreen, fontSize = 11.sp)
                    }
                    if (state.privacyDenyExceptions.isNotEmpty()) {
                        Text("ممنوعون دائمًا: ${state.privacyDenyExceptions.joinToString(", ")}", color = RejectRed, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdvancedDialog = false }) { Text("إغلاق", color = colors.accent) }
            }
        )
    }

    // --- Dialog 1: Multi-Photo Profile Gallery (Upload, Choose Active, Delete) ---
    if (showPhotoGalleryDialog) {
        ProfilePhotosGalleryDialog(
            photos = state.profilePhotos,
            activePhotoId = state.activeProfilePhotoId,
            photoVisibility = state.photoVisibility,
            onDismiss = { showPhotoGalleryDialog = false },
            onAddPhoto = {
                showPhotoGalleryDialog = false
                onPickProfilePhoto()
            },
            onSelectActive = onSelectActivePhoto,
            onDeletePhoto = onDeleteProfilePhoto,
            onChangeVisibility = onSetPhotoVisibility
        )
    }

    // --- Dialog 2: Edit Profile (Name, @username, Bio) ---
    if (showEditProfileDialog) {
        var nameDraft by remember { mutableStateOf(state.localUserName) }
        var userDraft by remember { mutableStateOf(state.localUsername) }
        var bioDraft by remember { mutableStateOf(state.localBio) }

        WaslAlertSheet(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = colors.surface,
            title = { Text("تعديل الملف الشخصي", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("الاسم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = userDraft,
                        onValueChange = { userDraft = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' } },
                        label = { Text("اسم المستخدم (@username)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bioDraft,
                        onValueChange = { if (it.length <= 140) bioDraft = it },
                        label = { Text("النبذة التعريفية (Bio)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameDraft.trim().isNotEmpty()) {
                            onUpdateProfileInfo(nameDraft.trim(), userDraft.trim(), bioDraft.trim())
                            showEditProfileDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("حفظ", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }

    // --- Dialog 3: Telegram Privacy & Visibility Controls ---
    if (showPrivacyDialog) {
        WaslAlertSheet(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = colors.surface,
            title = { Text("الخصوصية ومن يرى بياناتك", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PrivacySelectorBlock(
                        icon = Icons.Rounded.Person,
                        title = "من يرى صورتي الشخصية؟",
                        selected = state.photoVisibility,
                        onSelect = onSetPhotoVisibility
                    )
                    PrivacySelectorBlock(
                        icon = Icons.Rounded.Visibility,
                        title = "من يرى آخر ظهور ومتصل الآن؟",
                        selected = state.lastSeenVisibility,
                        onSelect = onSetLastSeenVisibility
                    )
                    PrivacySelectorBlock(
                        icon = Icons.Rounded.Phone,
                        title = "من يرى رقم جوالي؟",
                        selected = state.phoneVisibility,
                        onSelect = onSetPhoneVisibility
                    )
                    PrivacySelectorBlock(
                        icon = Icons.Rounded.Call,
                        title = "من يستطيع الاتصال بي؟",
                        selected = state.callVisibility,
                        onSelect = onSetCallVisibility
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPrivacyDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("تم الحفظ", color = Color.White)
                }
            }
        )
    }

    // --- Dialog 4: Chat Appearance Settings ---
    if (showChatSettingsDialog) {
        WaslAlertSheet(
            onDismissRequest = { showChatSettingsDialog = false },
            containerColor = colors.surface,
            title = { Text("إعدادات المحادثات والمظهر", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.DarkMode, null, tint = colors.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("الوضع الليلي", color = colors.textPrimary, fontSize = 14.sp)
                        }
                        Switch(checked = state.isDarkTheme, onCheckedChange = { onToggleDarkTheme() })
                    }
                    Text("خلفية المحادثات", color = colors.textSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChatWallpaper.entries.forEach { wp ->
                            FilterChip(
                                selected = state.chatWallpaper == wp,
                                onClick = { onSelectWallpaper(wp) },
                                label = { Text(wp.labelAr, fontSize = 11.sp) }
                            )
                        }
                    }
                    Text("حجم الخط", color = colors.textSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.9f to "صغير", 1.0f to "متوسط", 1.15f to "كبير").forEach { (scale, label) ->
                            FilterChip(
                                selected = state.chatFontScale == scale,
                                onClick = { onSetFontScale(scale) },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChatSettingsDialog = false }) {
                    Text("إغلاق", color = colors.accent)
                }
            }
        )
    }

    if (showRecoveryKeyDialog) {
        WaslBottomSheet(
            title = "الحماية من الانتحال ورمز الاسترداد",
            subtitle = state.deviceIntegritySummary.ifBlank { "حسابك مرتبط بمفتاح هذا الجهاز" },
            onDismiss = { showRecoveryKeyDialog = false }
        ) {
            Text(
                "احتفظ برمز الاسترداد التالي في مكان آمن لتتمكن من استعادة حسابك إذا انتقلت لهاتف جديد:",
                color = colors.textSecondary,
                fontSize = 12.sp
            )
            Surface(shape = RoundedCornerShape(14.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = state.recoveryKey.ifBlank { "WASL-XXXX-XXXX-XXXX" },
                    color = WaslGold,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(14.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val settingsCtx = LocalContext.current
                Button(
                    onClick = {
                        if (state.recoveryKey.isNotBlank()) {
                            clipboard.setText(AnnotatedString(state.recoveryKey))
                            Toast.makeText(settingsCtx, "تم نسخ رمز الاسترداد ✓", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Text("نسخ الرمز", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRegenerateRecoveryKey,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Text("توليد جديد", color = colors.accent, fontSize = 13.sp)
                }
            }
        }
    }

    if (showDuressPinDialog) {
        WaslBottomSheet(
            title = "رمز الطوارئ (4 أرقام)",
            subtitle = "يمسح الخزنة السرية بصمت عند الحاجة",
            onDismiss = { showDuressPinDialog = false }
        ) {
            Text(
                "إذا أدخلت هذا الرمز في شاشة القفل، سيفتح التطبيق بشكل طبيعي تمامًا لكنه سيمسح محادثات الخزنة السرية بصمت.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )
            OutlinedTextField(
                value = duressPinDraft,
                onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) duressPinDraft = it },
                label = { Text("رمز الطوارئ (4 أرقام)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.isDuressPinEnabled) {
                    OutlinedButton(
                        onClick = {
                            onSetDuressPin(null)
                            showDuressPinDialog = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("إلغاء التفعيل", color = RejectRed)
                    }
                }
                Button(
                    onClick = {
                        if (duressPinDraft.length == 4) {
                            onSetDuressPin(duressPinDraft)
                            showDuressPinDialog = false
                        }
                    },
                    enabled = duressPinDraft.length == 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RejectRed),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Text("حفظ الرمز", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // --- Dialog 5: PIN Setup ---
    if (showPinDialog) {
        WaslAlertSheet(
            onDismissRequest = { showPinDialog = false },
            containerColor = colors.surface,
            title = { Text("تعيين رمز قفل (4 أرقام)", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinDraft = it },
                    label = { Text("أدخل 4 أرقام") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinDraft.length == 4) {
                            onSetAppPin(pinDraft)
                            showPinDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("حفظ القفل", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }

    // --- Dialog 6: Blocked Users ---
    if (showBlockedDialog) {
        WaslAlertSheet(
            onDismissRequest = { showBlockedDialog = false },
            containerColor = colors.surface,
            title = { Text("المستخدمون المحظورون", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                if (state.blockedPhones.isEmpty()) {
                    Text("لا يوجد مستخدمون محظورون حاليًا.", color = colors.textSecondary, fontSize = 13.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.blockedPhones.forEach { phone ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(phone, color = colors.textPrimary, fontSize = 14.sp)
                                TextButton(onClick = { onUnblockUser(phone) }) {
                                    Text("إلغاء الحظر", color = colors.accent)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBlockedDialog = false }) {
                    Text("إغلاق", color = colors.accent)
                }
            }
        )
    }

    // --- Dialog 7: Change Phone Number ---
    if (showChangePhoneDialog) {
        var newPhoneDraft by remember { mutableStateOf(state.localUserId) }
        WaslAlertSheet(
            onDismissRequest = { showChangePhoneDialog = false },
            containerColor = colors.surface,
            title = { Text("تغيير رقم الجوال", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "أدخل رقم الجوال الجديد مع المقدمة الدولية. سيتم إعادة تسجيل جلستك وتحديث مفتاح التشفير تلقائيًا.",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = newPhoneDraft,
                        onValueChange = { newPhoneDraft = it },
                        label = { Text("رقم الجوال الجديد") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onChangePhoneNumber(newPhoneDraft)) {
                            showChangePhoneDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("تحديث الرقم", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePhoneDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            }
        )
    }

    // --- Dialog 8: Data & Storage Manager ---
    if (showStorageDialog) {
        val st = state.storageStats
        fun formatBytes(bytes: Long): String = when {
            bytes >= 1024 * 1024 -> String.format("%.2f MB", bytes / (1024f * 1024f))
            bytes >= 1024 -> "${bytes / 1024} KB"
            else -> "$bytes B"
        }

        WaslAlertSheet(
            onDismissRequest = { showStorageDialog = false },
            containerColor = colors.surface,
            title = { Text("البيانات والتخزين", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = RoundedCornerShape(14.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("عدد الرسائل المحفوظة: ${st.messagesCount}", color = colors.textPrimary, fontSize = 13.sp)
                            Text("ملفات الوسائط المحفوظة: ${st.mediaFilesCount} (${formatBytes(st.mediaSizeBytes)})", color = colors.textPrimary, fontSize = 13.sp)
                            Text("الكاش المؤقت: ${formatBytes(st.cacheSizeBytes)}", color = colors.accent, fontSize = 13.sp)
                        }
                    }

                    Button(
                        onClick = onClearCache,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("مسح الكاش المؤقت", color = Color.White)
                    }

                    OutlinedButton(
                        onClick = onClearLocalMedia,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("مسح وسائط المحادثات المحلية", color = WaslGold)
                    }

                    OutlinedButton(
                        onClick = onClearCallHistory,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("مسح سجل المكالمات", color = RejectRed)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStorageDialog = false }) {
                    Text("إغلاق", color = colors.accent)
                }
            }
        )
    }

    // --- Active Sessions & Linked Devices Sheet ---
    if (showDevicesDialog) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            onRequestActiveSessions()
        }
        WaslBottomSheet(
            title = "الأجهزة والجلسات النشطة",
            subtitle = "${Build.MANUFACTURER} ${Build.MODEL} • ${state.internetStatus.labelAr}",
            onDismiss = { showDevicesDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = RoundedCornerShape(14.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("الجهاز الحالي", color = AcceptGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("الحالة: ${state.internetStatus.labelAr} ${state.serverPingMs?.let { "(${it}ms)" }.orEmpty()}", color = colors.textSecondary, fontSize = 12.sp)
                        Text("الخدمة الخلفية: ${if (state.isBackgroundServiceRunning) "نشطة 24/7" else "متوقفة"}", color = colors.textSecondary, fontSize = 12.sp)
                        Text("بصمة الجهاز: ${state.deviceKeyFingerprint}", color = WaslGold, fontSize = 11.sp)
                    }
                }

                if (state.activeSessions.isNotEmpty()) {
                    Text("الجلسات المسجّلة على الخادم (${state.activeSessions.size})", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    state.activeSessions.forEach { sess ->
                        Surface(shape = RoundedCornerShape(12.dp), color = colors.bg, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sess.deviceName, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (sess.isCurrent) "الجلسة الحالية • متصل الآن" else "${sess.platform} • نشط",
                                        color = if (sess.isCurrent) AcceptGreen else colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                if (!sess.isCurrent) {
                                    TextButton(onClick = { onRevokeSession(sess.sessionId) }) {
                                        Text("إنهاء الجلسة", color = RejectRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onForceReconnectSync()
                        onRequestActiveSessions()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("تحديث ومزامنة الجلسات الآن", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ProfilePhotosGalleryDialog(
    photos: List<ProfilePhotoItem>,
    activePhotoId: String?,
    photoVisibility: PrivacyVisibility,
    onDismiss: () -> Unit,
    onAddPhoto: () -> Unit,
    onSelectActive: (String) -> Unit,
    onDeletePhoto: (String) -> Unit,
    onChangeVisibility: (PrivacyVisibility) -> Unit
) {
    val colors = LocalWaslColors.current
    val context = LocalContext.current

    WaslAlertSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("صور الملف الشخصي", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                TextButton(onClick = onAddPhoto) {
                    Icon(Icons.Rounded.AddAPhoto, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("رفع صورة", color = colors.accent, fontSize = 12.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (photos.isEmpty()) {
                    Text(
                        text = "لم ترفع أي صورة شخصية بعد. اضغط «رفع صورة» لإضافة صورتك الأولى، ويمكنك رفع عدة صور واختيار أيها تظهر للآخرين.",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    Text("اختر الصورة التي تريد إظهارها كصورة رئيسية:", color = colors.textSecondary, fontSize = 12.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(photos, key = { it.id }) { item ->
                            val isActive = item.id == activePhotoId
                            val bmp = remember(item.id, item.storedRef) {
                                ImageMediaHelper.decodeMediaToBitmap(context, "pf_${item.id}", item.storedRef)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(
                                            width = if (isActive) 3.dp else 1.dp,
                                            color = if (isActive) AcceptGreen else colors.divider,
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable { onSelectActive(item.id) }
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    if (isActive) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "الصورة النشطة",
                                            tint = AcceptGreen,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(20.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isActive) "نشطة" else "تعيين",
                                        color = if (isActive) AcceptGreen else colors.accent,
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .clickable { onSelectActive(item.id) }
                                            .padding(4.dp)
                                    )
                                    IconButton(
                                        onClick = { onDeletePhoto(item.id) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = RejectRed, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colors.divider)
                PrivacySelectorBlock(
                    icon = Icons.Rounded.Visibility,
                    title = "من يستطيع رؤية صورتك الشخصية؟",
                    selected = photoVisibility,
                    onSelect = onChangeVisibility
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text("تم", color = Color.White)
            }
        }
    )
}

@Composable
private fun PrivacySelectorBlock(
    icon: ImageVector,
    title: String,
    selected: PrivacyVisibility,
    onSelect: (PrivacyVisibility) -> Unit
) {
    val colors = LocalWaslColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = colors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PrivacyVisibility.entries.forEach { option ->
                FilterChip(
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    label = { Text(option.labelAr, fontSize = 11.sp) }
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalWaslColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                text = title,
                color = colors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            content()
        }
    }
}

@Composable
private fun TelegramSettingsRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = LocalWaslColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .waslPressable(haptic = true, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}
