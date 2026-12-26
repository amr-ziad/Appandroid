package com.example.webrtccall.model

import android.graphics.Bitmap
import android.net.Uri

enum class CallType(val raw: String) {
    AUDIO("audio"),
    VIDEO("video");

    companion object {
        fun fromRaw(value: String?): CallType =
            if (value.equals("video", ignoreCase = true)) VIDEO else AUDIO
    }
}

enum class CallPhase {
    IDLE,
    OUTGOING_CALLING,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    CONNECTED,
    ENDED
}

enum class CallDirection {
    OUTGOING,
    INCOMING,
    MISSED,
    REJECTED
}

enum class AudioOutputRoute {
    EARPIECE,
    SPEAKER,
    BLUETOOTH
}

enum class NetworkQuality(private val ar: String, private val en: String) {
    EXCELLENT("ممتاز", "Excellent"),
    GOOD("جيد", "Good"),
    FAIR("متوسط", "Fair"),
    POOR("ضعيف", "Poor");

    val labelAr: String get() = com.example.webrtccall.ui.WaslLocale.t(ar, en)
}

enum class InternetStatus(private val ar: String, private val en: String) {
    NO_INTERNET("بلا إنترنت", "Offline"),
    CONNECTING("جاري الاتصال...", "Connecting..."),
    WEAK("اتصال ضعيف", "Weak"),
    GOOD("متصل", "Online");

    val labelAr: String get() = com.example.webrtccall.ui.WaslLocale.t(ar, en)
}

enum class AppTab {
    CHATS,
    CALLS,
    CONTACTS,
    SETTINGS
}

enum class ChatWallpaper(private val ar: String, private val en: String) {
    DEFAULT("افتراضي", "Default"),
    EMERALD("زمردي", "Emerald"),
    MIDNIGHT("ليلي عميق", "Midnight"),
    OCEAN("سماوي", "Ocean");

    val labelAr: String get() = com.example.webrtccall.ui.WaslLocale.t(ar, en)
}

enum class ChatFolder(private val ar: String, private val en: String) {
    ALL("الكل", "All"),
    PERSONAL("شخصي", "Personal"),
    GROUPS("مجموعات وقنوات", "Groups"),
    UNREAD("غير مقروء", "Unread"),
    ARCHIVED("الأرشيف", "Archived");

    val labelAr: String get() = com.example.webrtccall.ui.WaslLocale.t(ar, en)
}

enum class SearchCategory(private val ar: String, private val en: String) {
    ALL("الكل", "All"),
    CHATS("محادثات", "Chats"),
    MEDIA("وسائط", "Media"),
    FILES("ملفات", "Files"),
    VOICE("صوتيات", "Voice"),
    STARRED("بنجوم", "Starred");

    val labelAr: String get() = com.example.webrtccall.ui.WaslLocale.t(ar, en)
}

data class CustomChatFolder(
    val id: String,
    val name: String,
    val peerPhones: Set<String> = emptySet()
)

data class AccountProfile(
    val phone: String,
    val name: String
)

data class StoryItem(
    val id: String,
    val userId: String,
    val userName: String,
    val caption: String = "",
    val imageBase64: String? = null,
    val bgColorIndex: Int = 0,
    val privacy: String = "contacts",
    val durationHours: Int = 24,
    val viewersCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val expiresAtMillis: Long = System.currentTimeMillis() + 86_400_000L
)

enum class PrivacyVisibility(val raw: String, private val ar: String, private val en: String) {
    EVERYONE("everyone", "الجميع", "Everyone"),
    CONTACTS("contacts", "جهات اتصالي", "My Contacts"),
    NOBODY("nobody", "لا أحد", "Nobody");

    val labelAr: String get() = com.example.webrtccall.ui.WaslLocale.t(ar, en)

    companion object {
        fun fromRaw(raw: String?): PrivacyVisibility =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: EVERYONE
    }
}

data class ProfilePhotoItem(
    val id: String,
    val storedRef: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class PollOptionItem(
    val id: Int,
    val label: String,
    val votes: List<String> = emptyList()
)

data class RoomMessage(
    val id: String,
    val roomId: String,
    val senderPhone: String,
    val senderName: String,
    val text: String,
    val kind: MessageKind = MessageKind.TEXT,
    val mediaData: String? = null,
    val fileName: String? = null,
    val topicName: String = "عام",
    val pollQuestion: String? = null,
    val quizCorrectIndex: Int = -1,
    val pollOptions: List<PollOptionItem> = emptyList(),
    val reactions: Map<String, Int> = emptyMap(),
    val comments: List<String> = emptyList(),
    val viewsCount: Int = 1,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class ChatRoom(
    val id: String,
    val name: String,
    val description: String = "",
    val isChannel: Boolean,
    val ownerPhone: String,
    val admins: List<String> = emptyList(),
    val members: List<String> = emptyList(),
    val mutedMembers: List<String> = emptyList(),
    val pendingRequests: List<String> = emptyList(),
    val memberCount: Int,
    val slowModeSeconds: Int = 0,
    val protectContent: Boolean = false,
    val allowMemberMedia: Boolean = true,
    val allowMemberPolls: Boolean = true,
    val signChannelMessages: Boolean = true,
    val requireJoinApproval: Boolean = false,
    val pinnedMessageId: String? = null,
    val recentActions: List<String> = emptyList(),
    val inviteCode: String = "",
    val topics: List<String> = listOf("عام"),
    val messages: List<RoomMessage> = emptyList()
)

data class GroupCallPeer(
    val userId: String,
    val name: String,
    val isMuted: Boolean = false,
    val isCameraOn: Boolean = false,
    val isHandRaised: Boolean = false
)

data class GroupCallState(
    val roomId: String,
    val roomName: String,
    val callType: CallType = CallType.AUDIO,
    val peers: List<GroupCallPeer> = emptyList(),
    val isMuted: Boolean = false,
    val isCameraOn: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isHandRaised: Boolean = false,
    val isAdmin: Boolean = false,
    val stageMode: Boolean = false,
    val elapsedSeconds: Long = 0L
)

enum class MessageKind(val raw: String) {
    TEXT("text"),
    VOICE("voice"),
    IMAGE("image"),
    VIDEO("video"),
    FILE("file"),
    LOCATION("location"),
    CONTACT("contact");

    companion object {
        fun fromRaw(value: String?): MessageKind = when (value?.lowercase()) {
            "voice" -> VOICE
            "image" -> IMAGE
            "video" -> VIDEO
            "file" -> FILE
            "location" -> LOCATION
            "contact" -> CONTACT
            else -> TEXT
        }
    }
}

data class PendingAttachment(
    val kind: MessageKind,
    val displayName: String,
    val sizeLabel: String = "",
    val previewBitmap: Bitmap? = null,
    val uri: Uri? = null,
    val cameraBitmap: Bitmap? = null,
    val voiceBase64: String? = null,
    val voiceDurationSec: Int = 0
)

data class DirectMessage(
    val id: String,
    val peerPhone: String,
    val peerName: String,
    val text: String,
    val isFromMe: Boolean,
    val kind: MessageKind = MessageKind.TEXT,
    val replyToId: String? = null,
    val replyToPreview: String? = null,
    val isEdited: Boolean = false,
    val isStarred: Boolean = false,
    val reaction: String? = null,
    val expiresAtMillis: Long? = null,
    val durationSec: Int = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isDelivered: Boolean = false,
    val isRead: Boolean = false
)

data class ChatThread(
    val peerPhone: String,
    val peerName: String,
    val avatarBase64: String? = null,
    val lastMessage: String,
    val lastTimestampMillis: Long,
    val unreadCount: Int = 0,
    val isOnline: Boolean = false,
    val lastSeenMillis: Long = 0L,
    val isTyping: Boolean = false,
    val isArchived: Boolean = false,
    val isMuted: Boolean = false,
    val isPinned: Boolean = false,
    val isHiddenVault: Boolean = false,
    val draftText: String = ""
)

data class CallChatMessage(
    val id: String,
    val senderName: String,
    val text: String,
    val isFromMe: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class CallHistoryItem(
    val id: String,
    val remoteUserId: String,
    val remoteUserName: String,
    val callType: CallType,
    val direction: CallDirection,
    val durationSeconds: Long,
    val timestampMillis: Long
)

data class OnlineUser(
    val userId: String,
    val name: String,
    val username: String = "",
    val bio: String = "",
    val avatarBase64: String? = null,
    val isOnline: Boolean = true,
    val inCall: Boolean = false,
    val lastSeenMillis: Long = 0L,
    val publicKey: String? = null
)

data class IncomingCallInfo(
    val callId: String,
    val callerId: String,
    val callerName: String,
    val callType: CallType
)

data class StorageUsageStats(
    val messagesCount: Int = 0,
    val mediaFilesCount: Int = 0,
    val mediaSizeBytes: Long = 0L,
    val cacheSizeBytes: Long = 0L
)

data class DeviceLoginRequest(
    val requestId: String,
    val userId: String,
    val deviceLabel: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class ActiveSessionItem(
    val sessionId: String,
    val deviceId: String,
    val deviceName: String,
    val platform: String = "Android",
    val connectedAtMillis: Long = System.currentTimeMillis(),
    val lastSeenMillis: Long = System.currentTimeMillis(),
    val isCurrent: Boolean = false
)

data class CallUiState(
    val localUserId: String = "",
    val localUserName: String = "",
    val localUsername: String = "",
    val localBio: String = "",
    val profilePhotos: List<ProfilePhotoItem> = emptyList(),
    val activeProfilePhotoId: String? = null,
    val photoVisibility: PrivacyVisibility = PrivacyVisibility.EVERYONE,
    val lastSeenVisibility: PrivacyVisibility = PrivacyVisibility.EVERYONE,
    val phoneVisibility: PrivacyVisibility = PrivacyVisibility.CONTACTS,
    val callVisibility: PrivacyVisibility = PrivacyVisibility.EVERYONE,
    val notificationsEnabled: Boolean = true,
    val chatFontScale: Float = 1.0f,
    val bubbleCornerDp: Int = 16,
    val autoLockMinutes: Int = 0,
    val autoCacheCleanDays: Int = 7,
    val powerSavingMode: Boolean = false,
    val privacyAllowExceptions: Set<String> = emptySet(),
    val privacyDenyExceptions: Set<String> = emptySet(),
    val savedAccounts: List<AccountProfile> = emptyList(),
    val stories: List<StoryItem> = emptyList(),
    val searchCategory: SearchCategory = SearchCategory.ALL,
    val storageStats: StorageUsageStats = StorageUsageStats(),
    val deviceKeyFingerprint: String = "",
    val isRegistered: Boolean = false,
    val isSocketConnected: Boolean = false,
    val internetStatus: InternetStatus = InternetStatus.CONNECTING,
    val serverPingMs: Int? = null,
    val isBackgroundServiceRunning: Boolean = false,
    val isFcmReady: Boolean = false,
    val isTurnEnabled: Boolean = false,
    val isDarkTheme: Boolean = true,
    val chatWallpaper: ChatWallpaper = ChatWallpaper.DEFAULT,
    val isAppLockEnabled: Boolean = false,
    val isAppLocked: Boolean = false,
    val isDuressPinEnabled: Boolean = false,
    val wipeOnFailedPin: Boolean = false,
    val hideNotificationPreview: Boolean = false,
    val deviceIntegritySummary: String = "",
    val isScreenshotBlocked: Boolean = false,
    val blockedPhones: Set<String> = emptySet(),
    val activeChatSafetyNumber: String? = null,
    val isActiveChatE2ee: Boolean = false,
    val activeTab: AppTab = AppTab.CHATS,
    val activeFolder: ChatFolder = ChatFolder.ALL,
    val activeCustomFolderId: String? = null,
    val customFolders: List<CustomChatFolder> = emptyList(),
    val isVaultUnlocked: Boolean = false,
    val quickReplies: List<String> = listOf(
        "السلام عليكم، كيف حالك؟",
        "مشغول الآن، سأتصل بك لاحقًا.",
        "تم الاستلام، شكرًا لك!",
        "في الطريق الآن."
    ),
    val onlineUsers: List<OnlineUser> = emptyList(),
    val searchQuery: String = "",
    val chatThreads: List<ChatThread> = emptyList(),
    val rooms: List<ChatRoom> = emptyList(),
    val openRoomId: String? = null,
    val openChatPeerPhone: String? = null,
    val openChatPeerName: String = "",
    val activeThreadMessages: List<DirectMessage> = emptyList(),
    val starredMessages: List<DirectMessage> = emptyList(),
    val pinnedMessageId: String? = null,
    val selfDestructSeconds: Int = 0,
    val isRecordingVoice: Boolean = false,
    val playingVoiceMsgId: String? = null,
    val voicePlaybackSpeed: Float = 1.0f,
    val voicePlaybackProgress: Float = 0f,
    val pendingAttachment: PendingAttachment? = null,
    val uploadingMessageIds: Set<String> = emptySet(),
    val uploadProgressMap: Map<String, Int> = emptyMap(),
    val groupCall: GroupCallState? = null,
    val deviceContacts: List<OnlineUser> = emptyList(),
    val savedUnjoinedContacts: List<OnlineUser> = emptyList(),
    val favoriteContacts: Set<String> = emptySet(),
    val isSyncingContacts: Boolean = false,
    val syncedPhonebookCount: Int = 0,
    val typingPeers: Set<String> = emptySet(),
    val callHistory: List<CallHistoryItem> = emptyList(),
    val phase: CallPhase = CallPhase.IDLE,
    val callId: String? = null,
    val remoteUserId: String? = null,
    val remoteUserName: String = "",
    val callType: CallType = CallType.AUDIO,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val audioRoute: AudioOutputRoute = AudioOutputRoute.EARPIECE,
    val isBluetoothAvailable: Boolean = false,
    val isCameraOn: Boolean = true,
    val isFrontCamera: Boolean = true,
    val isScreenSharing: Boolean = false,
    val isRemoteMuted: Boolean = false,
    val isRemoteCameraOn: Boolean = true,
    val elapsedSeconds: Long = 0L,
    val networkQuality: NetworkQuality = NetworkQuality.EXCELLENT,
    val rttMs: Int? = null,
    val connectionQualityLabel: String = "HD",
    val securityCode: String? = null,
    val chatMessages: List<CallChatMessage> = emptyList(),
    val unreadChatCount: Int = 0,
    val isChatOpen: Boolean = false,
    val isInPipMode: Boolean = false,
    val isCallMinimized: Boolean = false,
    val voiceRecordingSeconds: Int = 0,
    val recoveryKey: String = "",
    val pendingDeviceLoginRequest: DeviceLoginRequest? = null,
    val identityKeyChangedPeers: Set<String> = emptySet(),
    val lastSeenCallsTabMillis: Long = 0L,
    val linkPreviewsEnabled: Boolean = true,
    val adaptiveVideoBitrateEnabled: Boolean = true,
    val verifiedPeers: Set<String> = emptySet(),
    val hasVaultPin: Boolean = false,
    val activeSessions: List<ActiveSessionItem> = emptyList(),
    val backupSchedule: String = "off",
    val lastBackupTimestamp: Long = 0L,
    val isIceRestarting: Boolean = false,
    val hasMoreOlderMessages: Boolean = false,
    val use24HourFormat: Boolean = false,
    val appLanguage: com.example.webrtccall.ui.AppLanguage = com.example.webrtccall.ui.AppLanguage.SYSTEM,
    val accentPalette: com.example.webrtccall.ui.theme.WaslAccentPalette = com.example.webrtccall.ui.theme.WaslAccentPalette.EMERALD,
    val opaqueQrToken: String = "",
    val proxyEnabled: Boolean = false,
    val proxyHost: String = "127.0.0.1",
    val proxyPort: Int = 9050,
    val proxyType: String = "SOCKS5",
    val statusMessage: String? = null
)
