package com.example.webrtccall.model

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

enum class NetworkQuality(val labelAr: String) {
    EXCELLENT("ممتاز"),
    GOOD("جيد"),
    FAIR("متوسط"),
    POOR("ضعيف")
}

enum class AppTab {
    CHATS,
    CALLS,
    CONTACTS,
    SETTINGS
}

data class DirectMessage(
    val id: String,
    val peerPhone: String,
    val peerName: String,
    val text: String,
    val isFromMe: Boolean,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isDelivered: Boolean = false,
    val isRead: Boolean = false
)

data class ChatThread(
    val peerPhone: String,
    val peerName: String,
    val lastMessage: String,
    val lastTimestampMillis: Long,
    val unreadCount: Int = 0,
    val isOnline: Boolean = false,
    val isTyping: Boolean = false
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
    val inCall: Boolean = false
)

data class IncomingCallInfo(
    val callId: String,
    val callerId: String,
    val callerName: String,
    val callType: CallType
)

data class CallUiState(
    val localUserId: String = "",
    val localUserName: String = "",
    val isRegistered: Boolean = false,
    val isSocketConnected: Boolean = false,
    val isBackgroundServiceRunning: Boolean = false,
    val isFcmReady: Boolean = false,
    val isTurnEnabled: Boolean = false,
    val activeTab: AppTab = AppTab.CHATS,
    val onlineUsers: List<OnlineUser> = emptyList(),
    val searchQuery: String = "",
    val chatThreads: List<ChatThread> = emptyList(),
    val openChatPeerPhone: String? = null,
    val openChatPeerName: String = "",
    val activeThreadMessages: List<DirectMessage> = emptyList(),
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
    val statusMessage: String? = null
)
