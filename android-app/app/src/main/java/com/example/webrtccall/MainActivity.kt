package com.example.webrtccall

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.CallPhase
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.service.CallNotificationManager
import com.example.webrtccall.ui.CallViewModel
import com.example.webrtccall.ui.screens.AppLockScreen
import com.example.webrtccall.ui.screens.ChatScreen
import com.example.webrtccall.ui.screens.HomeScreen
import com.example.webrtccall.ui.screens.RoomScreen
import com.example.webrtccall.ui.screens.VideoCallScreen
import com.example.webrtccall.ui.screens.VoiceCallScreen
import com.example.webrtccall.ui.theme.WebRtcCallTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CallViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully */ }

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.sendImageMessage(uri)
        }
    }

    private val profilePhotoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.addProfilePhoto(uri)
        }
    }

    private val contactsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.syncDeviceContacts()
        }
    }

    private val screenShareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startScreenShare(data)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRequiredPermissions()
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()
            WebRtcCallTheme(darkTheme = state.isDarkTheme) {
                val inActiveCall = state.phase != CallPhase.IDLE && state.phase != CallPhase.ENDED

                DisposableEffect(inActiveCall) {
                    if (inActiveCall) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                DisposableEffect(state.isScreenshotBlocked) {
                    if (state.isScreenshotBlocked) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    onDispose {}
                }

                when {
                    state.isAppLocked && !inActiveCall -> {
                        AppLockScreen(
                            onVerifyPin = { pin -> viewModel.unlockWithPin(pin) },
                            getLockoutRemainingSeconds = { viewModel.getPinLockoutRemainingSeconds() }
                        )
                    }
                    inActiveCall && state.callType == CallType.VIDEO -> {
                        VideoCallScreen(
                            state = state,
                            eglBase = viewModel.webRtcClient.eglBase,
                            onAttachLocalRenderer = { viewModel.attachLocalRenderer(it) },
                            onDetachLocalRenderer = { viewModel.detachLocalRenderer(it) },
                            onAttachRemoteRenderer = { viewModel.attachRemoteRenderer(it) },
                            onDetachRemoteRenderer = { viewModel.detachRemoteRenderer(it) },
                            onToggleMute = { viewModel.toggleMute() },
                            onToggleCamera = { viewModel.toggleCamera() },
                            onSwitchCamera = { viewModel.switchCamera() },
                            onToggleScreenShare = {
                                if (state.isScreenSharing) {
                                    viewModel.stopScreenShare()
                                } else {
                                    val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                    screenShareLauncher.launch(mpm.createScreenCaptureIntent())
                                }
                            },
                            onToggleChat = { viewModel.toggleChatSheet() },
                            onSendChatMessage = { viewModel.sendChatMessage(it) },
                            onEnterPip = { enterVideoPipMode() },
                            onEndCall = { viewModel.endCall() }
                        )
                    }
                    inActiveCall -> {
                        VoiceCallScreen(
                            state = state,
                            onToggleMute = { viewModel.toggleMute() },
                            onCycleAudioRoute = { viewModel.cycleAudioRoute() },
                            onUpgradeToVideo = { viewModel.upgradeToVideo() },
                            onToggleChat = { viewModel.toggleChatSheet() },
                            onSendChatMessage = { viewModel.sendChatMessage(it) },
                            onEndCall = { viewModel.endCall() }
                        )
                    }
                    state.openChatPeerPhone != null -> {
                        val peerPhone = state.openChatPeerPhone!!
                        val normPeer = CallStorage.normalizePhone(peerPhone)
                        val matchedPeer = state.onlineUsers.firstOrNull {
                            CallStorage.normalizePhone(it.userId) == normPeer
                        }
                        val isOnline = matchedPeer?.isOnline == true
                        val isTyping = normPeer in state.typingPeers
                        val isBlocked = normPeer in state.blockedPhones

                        BackHandler { viewModel.closeChat() }

                        ChatScreen(
                            peerPhone = peerPhone,
                            peerName = state.openChatPeerName,
                            peerAvatarBase64 = matchedPeer?.avatarBase64,
                            peerLastSeenMillis = matchedPeer?.lastSeenMillis ?: 0L,
                            internetStatus = state.internetStatus,
                            serverPingMs = state.serverPingMs,
                            fontScale = state.chatFontScale,
                            isPeerOnline = isOnline,
                            isPeerTyping = isTyping,
                            isPeerBlocked = isBlocked,
                            safetyNumber = state.activeChatSafetyNumber,
                            wallpaper = state.chatWallpaper,
                            pinnedMessageId = state.pinnedMessageId,
                            selfDestructSeconds = state.selfDestructSeconds,
                            isRecordingVoice = state.isRecordingVoice,
                            playingVoiceMsgId = state.playingVoiceMsgId,
                            messages = state.activeThreadMessages,
                            onBack = { viewModel.closeChat() },
                            onSendMessage = { text, replyId, replyPreview ->
                                viewModel.sendDirectMessage(text, replyId, replyPreview)
                            },
                            onEditMessage = { msgId, newText ->
                                viewModel.editMessage(msgId, newText)
                            },
                            onDeleteMessage = { msgId, forAll ->
                                viewModel.deleteMessage(msgId, forAll)
                            },
                            onReactMessage = { msgId, emoji ->
                                viewModel.reactToMessage(msgId, emoji)
                            },
                            onPinMessage = { msgId ->
                                viewModel.pinMessage(msgId)
                            },
                            onSetSelfDestructSeconds = { sec ->
                                viewModel.setSelfDestructSeconds(sec)
                            },
                            onPickImage = {
                                imagePickerLauncher.launch("image/*")
                            },
                            onToggleVoiceRecord = {
                                viewModel.toggleVoiceRecording()
                            },
                            onTogglePlayVoice = { msgId, b64 ->
                                viewModel.togglePlayVoiceNote(msgId, b64)
                            },
                            onTypingChanged = { viewModel.onChatTextTyping(it) },
                            onToggleBlock = {
                                if (isBlocked) viewModel.unblockUser(peerPhone)
                                else viewModel.blockUser(peerPhone)
                            },
                            onStartAudioCall = {
                                viewModel.startOutgoingCall(
                                    OnlineUser(peerPhone, state.openChatPeerName),
                                    CallType.AUDIO
                                )
                            },
                            onStartVideoCall = {
                                viewModel.startOutgoingCall(
                                    OnlineUser(peerPhone, state.openChatPeerName),
                                    CallType.VIDEO
                                )
                            }
                        )
                    }
                    state.openRoomId != null -> {
                        val activeRoom = state.rooms.firstOrNull { it.id == state.openRoomId }
                        BackHandler { viewModel.closeRoom() }
                        if (activeRoom != null) {
                            RoomScreen(
                                room = activeRoom,
                                myPhone = state.localUserId,
                                onBack = { viewModel.closeRoom() },
                                onSendMessage = { viewModel.sendRoomMessage(it) },
                                onCreatePoll = { q, opts -> viewModel.createRoomPoll(q, opts) },
                                onVotePoll = { msgId, idx -> viewModel.voteRoomPoll(msgId, idx) }
                            )
                        }
                    }
                    else -> {
                        HomeScreen(
                            state = state,
                            onLoginWithPhone = { phone, name ->
                                viewModel.loginWithPhone(phone, name)
                            },
                            onDisconnect = {
                                viewModel.disconnectSession()
                            },
                            onSelectTab = { tab ->
                                viewModel.selectTab(tab)
                            },
                            onSelectFolder = { folder ->
                                viewModel.selectFolder(folder)
                            },
                            onSearchQueryChange = { query ->
                                viewModel.onSearchQueryChanged(query)
                            },
                            onOpenChat = { phone, name ->
                                viewModel.openChat(phone, name)
                            },
                            onOpenRoom = { roomId ->
                                viewModel.openRoom(roomId)
                            },
                            onCreateRoom = { name, isChannel ->
                                viewModel.createRoom(name, isChannel)
                            },
                            onToggleArchiveChat = { phone ->
                                viewModel.toggleArchiveChat(phone)
                            },
                            onToggleMuteChat = { phone ->
                                viewModel.toggleMuteChat(phone)
                            },
                            onOpenSavedMessages = {
                                viewModel.openSavedMessages()
                            },
                            onSyncDeviceContacts = {
                                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            },
                            onAddContact = { phone, name ->
                                viewModel.addContactByPhone(phone, name)
                            },
                            onStartCall = { user, type ->
                                viewModel.startOutgoingCall(user, type)
                            },
                            onCallFromHistory = { item, type ->
                                viewModel.startOutgoingCall(
                                    OnlineUser(userId = item.remoteUserId, name = item.remoteUserName),
                                    type
                                )
                            },
                            onClearHistory = {
                                viewModel.clearCallHistory()
                            },
                            onToggleDarkTheme = {
                                viewModel.toggleDarkTheme()
                            },
                            onSelectWallpaper = { wp ->
                                viewModel.setChatWallpaper(wp)
                            },
                            onToggleScreenshotBlocked = {
                                viewModel.toggleScreenshotBlocked()
                            },
                            onSetAppPin = { pin ->
                                viewModel.setAppPin(pin)
                            },
                            onUnblockUser = { phone ->
                                viewModel.unblockUser(phone)
                            },
                            onPickProfilePhoto = {
                                profilePhotoPickerLauncher.launch("image/*")
                            },
                            onSelectActivePhoto = { id ->
                                viewModel.selectActiveProfilePhoto(id)
                            },
                            onDeleteProfilePhoto = { id ->
                                viewModel.deleteProfilePhoto(id)
                            },
                            onUpdateProfileInfo = { name, username, bio ->
                                viewModel.updateProfileInfo(name, username, bio)
                            },
                            onChangePhoneNumber = { newPhone ->
                                viewModel.changePhoneNumber(newPhone)
                            },
                            onSetPhotoVisibility = { v ->
                                viewModel.setPhotoVisibility(v)
                            },
                            onSetLastSeenVisibility = { v ->
                                viewModel.setLastSeenVisibility(v)
                            },
                            onSetPhoneVisibility = { v ->
                                viewModel.setPhoneVisibility(v)
                            },
                            onSetCallVisibility = { v ->
                                viewModel.setCallVisibility(v)
                            },
                            onToggleNotifications = {
                                viewModel.toggleNotificationsEnabled()
                            },
                            onSetFontScale = { scale ->
                                viewModel.setChatFontScale(scale)
                            },
                            onRefreshStorageStats = {
                                viewModel.refreshStorageStats()
                            },
                            onClearCache = {
                                viewModel.clearTempCache()
                            },
                            onClearLocalMedia = {
                                viewModel.clearLocalMediaFiles()
                            },
                            onForceReconnectSync = {
                                viewModel.forceReconnectSync()
                            },
                            onDismissStatus = {
                                viewModel.clearStatusMessage()
                            },
                            onPreviewVoiceUi = {
                                viewModel.launchVoiceUiDemo()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = viewModel.uiState.value
        val inActiveVideoCall = state.callType == CallType.VIDEO &&
            (state.phase == CallPhase.CONNECTED || state.phase == CallPhase.CONNECTING)
        if (inActiveVideoCall) {
            enterVideoPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.setInPipMode(isInPictureInPictureMode)
    }

    private fun enterVideoPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(9, 16))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            CallNotificationManager.ACTION_ACCEPT_CALL -> {
                val callId = intent.getStringExtra(CallNotificationManager.EXTRA_CALL_ID).orEmpty()
                val callerId = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_ID).orEmpty()
                val callerName = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_NAME) ?: callerId
                val callType = CallType.fromRaw(intent.getStringExtra(CallNotificationManager.EXTRA_CALL_TYPE))
                if (callId.isNotEmpty() && callerId.isNotEmpty()) {
                    viewModel.acceptIncomingCall(callId, callerId, callerName, callType)
                }
            }
            CallNotificationManager.ACTION_CALL_BACK -> {
                val callerId = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_ID).orEmpty()
                val callerName = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_NAME) ?: callerId
                val callType = CallType.fromRaw(intent.getStringExtra(CallNotificationManager.EXTRA_CALL_TYPE))
                if (callerId.isNotEmpty()) {
                    viewModel.startOutgoingCall(OnlineUser(callerId, callerName), callType)
                }
            }
            CallNotificationManager.ACTION_OPEN_CHAT -> {
                val peerPhone = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_ID).orEmpty()
                val peerName = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_NAME) ?: peerPhone
                if (peerPhone.isNotEmpty()) {
                    viewModel.openChat(peerPhone, peerName)
                }
            }
        }
    }

    private fun requestRequiredPermissions() {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}
