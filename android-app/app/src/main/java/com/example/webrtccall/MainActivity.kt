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
import com.example.webrtccall.security.BiometricHelper
import com.example.webrtccall.service.CallNotificationManager
import com.example.webrtccall.ui.CallViewModel
import com.example.webrtccall.ui.screens.AppLockScreen
import com.example.webrtccall.ui.screens.ChatScreen
import com.example.webrtccall.ui.screens.GroupCallScreen
import com.example.webrtccall.ui.screens.HomeScreen
import com.example.webrtccall.ui.screens.RoomScreen
import com.example.webrtccall.ui.screens.VideoCallScreen
import com.example.webrtccall.ui.screens.VoiceCallScreen
import com.example.webrtccall.ui.theme.WebRtcCallTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CallViewModel by viewModels()
    private var pendingBackupPassphrase: String = ""
    private var lastBackgroundedAtMillis: Long = 0L
    private var pendingStoryCaption: String = ""
    private var pendingStoryPrivacy: String = "contacts"
    private var pendingStoryHours: Int = 24

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully */ }

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.stageImageForConfirm(uri)
        }
    }

    private val cameraCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            viewModel.stageCameraBitmapForConfirm(bitmap)
        }
    }

    private val videoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.stageVideoForConfirm(uri)
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.stageFileForConfirm(uri)
        }
    }

    private val roomImagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.sendRoomImage(uri)
        }
    }

    private val roomFilePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.sendRoomFile(uri)
        }
    }

    private val storyImagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.publishImageStory(
                uri = uri,
                caption = pendingStoryCaption,
                privacy = pendingStoryPrivacy,
                durationHours = pendingStoryHours
            )
            pendingStoryCaption = ""
        }
    }

    private val backupExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pass = pendingBackupPassphrase
        pendingBackupPassphrase = ""
        if (uri != null && pass.isNotBlank()) {
            viewModel.exportEncryptedBackup(uri, pass)
        }
    }

    private val backupImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val pass = pendingBackupPassphrase
        pendingBackupPassphrase = ""
        if (uri != null && pass.isNotBlank()) {
            viewModel.importEncryptedBackup(uri, pass)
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
            WebRtcCallTheme(
                darkTheme = state.isDarkTheme,
                appLanguage = state.appLanguage,
                accentPalette = state.accentPalette
            ) {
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

                val openRoomProtected = state.openRoomId != null &&
                    state.rooms.firstOrNull { it.id == state.openRoomId }?.protectContent == true
                val shouldBlockScreenshots = state.isScreenshotBlocked || openRoomProtected
                DisposableEffect(shouldBlockScreenshots) {
                    if (shouldBlockScreenshots) {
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
                            getLockoutRemainingSeconds = { viewModel.getPinLockoutRemainingSeconds() },
                            getRemainingAttempts = { viewModel.getRemainingPinAttempts() },
                            isPowerSaving = state.powerSavingMode,
                            isBiometricAvailable = BiometricHelper.isAvailable(this@MainActivity),
                            onBiometricUnlockRequest = { onErr ->
                                BiometricHelper.authenticate(
                                    context = this@MainActivity,
                                    onSuccess = { viewModel.unlockWithBiometric() },
                                    onError = onErr
                                )
                            }
                        )
                    }
                    state.groupCall != null -> {
                        val gc = state.groupCall!!
                        GroupCallScreen(
                            groupCall = gc,
                            localUserName = state.localUserName.ifBlank { state.localUserId },
                            localUserId = state.localUserId,
                            onToggleMute = { viewModel.toggleGroupCallMute() },
                            onToggleCamera = { viewModel.toggleGroupCallCamera() },
                            onToggleSpeaker = { viewModel.toggleGroupCallSpeaker() },
                            onToggleRaiseHand = { viewModel.toggleGroupCallRaiseHand() },
                            onToggleStageMode = { viewModel.toggleGroupCallStageMode() },
                            onAdminMutePeer = { uid -> viewModel.adminMuteGroupPeer(uid) },
                            onAdminKickPeer = { uid -> viewModel.adminKickGroupPeer(uid) },
                            onLeaveCall = { viewModel.leaveGroupCall() }
                        )
                    }
                    inActiveCall && !state.isCallMinimized && state.callType == CallType.VIDEO -> {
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
                            onAcceptCall = {
                                val cid = state.callId
                                val rid = state.remoteUserId
                                if (!cid.isNullOrBlank() && !rid.isNullOrBlank()) {
                                    viewModel.acceptIncomingCall(cid, rid, state.remoteUserName, state.callType)
                                }
                            },
                            onRejectCall = {
                                val cid = state.callId
                                val rid = state.remoteUserId
                                if (!cid.isNullOrBlank() && !rid.isNullOrBlank()) {
                                    viewModel.rejectIncomingCall(cid, rid)
                                } else {
                                    viewModel.endCall()
                                }
                            },
                            onDeclineWithMessage = { msg ->
                                val cid = state.callId
                                val rid = state.remoteUserId
                                if (!cid.isNullOrBlank() && !rid.isNullOrBlank()) {
                                    viewModel.declineIncomingCallWithMessage(cid, rid, state.remoteUserName, msg)
                                } else {
                                    viewModel.endCall()
                                }
                            },
                            onEndCall = { viewModel.endCall() }
                        )
                    }
                    inActiveCall && !state.isCallMinimized -> {
                        BackHandler { viewModel.minimizeActiveCall() }
                        VoiceCallScreen(
                            state = state,
                            onToggleMute = { viewModel.toggleMute() },
                            onCycleAudioRoute = { viewModel.cycleAudioRoute() },
                            onUpgradeToVideo = { viewModel.upgradeToVideo() },
                            onMinimizeCall = { viewModel.minimizeActiveCall() },
                            onToggleChat = { viewModel.toggleChatSheet() },
                            onSendChatMessage = { viewModel.sendChatMessage(it) },
                            onAcceptCall = {
                                val cid = state.callId
                                val rid = state.remoteUserId
                                if (!cid.isNullOrBlank() && !rid.isNullOrBlank()) {
                                    viewModel.acceptIncomingCall(cid, rid, state.remoteUserName, state.callType)
                                }
                            },
                            onRejectCall = {
                                val cid = state.callId
                                val rid = state.remoteUserId
                                if (!cid.isNullOrBlank() && !rid.isNullOrBlank()) {
                                    viewModel.rejectIncomingCall(cid, rid)
                                } else {
                                    viewModel.endCall()
                                }
                            },
                            onDeclineWithMessage = { msg ->
                                val cid = state.callId
                                val rid = state.remoteUserId
                                if (!cid.isNullOrBlank() && !rid.isNullOrBlank()) {
                                    viewModel.declineIncomingCallWithMessage(cid, rid, state.remoteUserName, msg)
                                } else {
                                    viewModel.endCall()
                                }
                            },
                            onEndCall = { viewModel.endCall() }
                        )
                    }
                    state.openChatPeerPhone != null -> {
                        val peerPhone = state.openChatPeerPhone!!
                        val normPeer = CallStorage.normalizePhone(peerPhone)
                        val matchedPeer = state.onlineUsers.firstOrNull {
                            CallStorage.phonesMatch(it.userId, normPeer)
                        }
                        val isOnline = matchedPeer?.isOnline == true
                        val isTyping = normPeer in state.typingPeers
                        val isBlocked = state.blockedPhones.any { CallStorage.phonesMatch(it, normPeer) }
                        val isMuted = state.chatThreads.firstOrNull { CallStorage.phonesMatch(it.peerPhone, normPeer) }?.isMuted == true
                        val forwardTargets = buildList {
                            if (state.localUserId.isNotBlank()) {
                                add(state.localUserId to "الرسائل المحفوظة")
                            }
                            state.chatThreads.forEach { t ->
                                if (!CallStorage.phonesMatch(t.peerPhone, normPeer) && none { it.first == t.peerPhone }) {
                                    add(t.peerPhone to t.peerName)
                                }
                            }
                            state.onlineUsers.forEach { u ->
                                if (!CallStorage.phonesMatch(u.userId, normPeer) && none { CallStorage.phonesMatch(it.first, u.userId) }) {
                                    add(u.userId to u.name)
                                }
                            }
                        }

                        BackHandler { viewModel.closeChat() }

                        ChatScreen(
                            peerPhone = peerPhone,
                            peerName = state.openChatPeerName,
                            peerUsername = matchedPeer?.username.orEmpty(),
                            peerBio = matchedPeer?.bio.orEmpty(),
                            peerAvatarBase64 = matchedPeer?.avatarBase64,
                            peerLastSeenMillis = matchedPeer?.lastSeenMillis ?: 0L,
                            internetStatus = state.internetStatus,
                            serverPingMs = state.serverPingMs,
                            fontScale = state.chatFontScale,
                            bubbleCornerDp = state.bubbleCornerDp,
                            initialDraft = viewModel.getChatDraft(peerPhone),
                            isPeerOnline = isOnline,
                            isPeerTyping = isTyping,
                            isPeerBlocked = isBlocked,
                            isPeerMuted = isMuted,
                            safetyNumber = state.activeChatSafetyNumber,
                            wallpaper = state.chatWallpaper,
                            pinnedMessageId = state.pinnedMessageId,
                            selfDestructSeconds = state.selfDestructSeconds,
                            isRecordingVoice = state.isRecordingVoice,
                            voiceRecordingSeconds = state.voiceRecordingSeconds,
                            isIdentityKeyChanged = CallStorage.normalizePhone(peerPhone) in state.identityKeyChangedPeers,
                            onDismissIdentityKeyAlert = { viewModel.dismissIdentityKeyAlert(peerPhone) },
                            playingVoiceMsgId = state.playingVoiceMsgId,
                            voicePlaybackSpeed = state.voicePlaybackSpeed,
                            voicePlaybackProgress = state.voicePlaybackProgress,
                            pendingAttachment = state.pendingAttachment,
                            uploadingMessageIds = state.uploadingMessageIds,
                            uploadProgressMap = state.uploadProgressMap,
                            messages = state.activeThreadMessages,
                            forwardTargets = forwardTargets,
                            availableContacts = state.onlineUsers,
                            quickReplies = state.quickReplies,
                            onAddQuickReply = { qr -> viewModel.addQuickReply(qr) },
                            onBack = { viewModel.closeChat() },
                            onSendMessage = { text, replyId, replyPreview ->
                                viewModel.sendDirectMessage(text, replyId, replyPreview)
                            },
                            onSendSilentMessage = { text ->
                                viewModel.sendSilentMessage(text)
                            },
                            onSendLocationMessage = { label ->
                                viewModel.sendLocationMessage(label)
                            },
                            onSendContactCard = { name, phone ->
                                viewModel.sendContactCard(name, phone)
                            },
                            onDraftChanged = { text ->
                                viewModel.updateChatDraft(peerPhone, text)
                            },
                            onScheduleMessage = { text, mins ->
                                viewModel.scheduleDirectMessage(text, mins)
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
                            onToggleStarMessage = { msgId ->
                                viewModel.toggleStarMessage(msgId)
                            },
                            onForwardMessage = { msg, tPhone, tName ->
                                viewModel.forwardMessage(msg, tPhone, tName)
                            },
                            onPinMessage = { msgId ->
                                viewModel.pinMessage(msgId)
                            },
                            onSetSelfDestructSeconds = { sec ->
                                viewModel.setSelfDestructSeconds(sec)
                            },
                            linkPreviewsEnabled = state.linkPreviewsEnabled,
                            isPeerVerified = CallStorage.normalizePhone(peerPhone) in state.verifiedPeers,
                            safetyNumberBundle = viewModel.getSafetyNumberBundle(peerPhone),
                            onTogglePeerVerified = { verified -> viewModel.togglePeerVerified(peerPhone, verified) },
                            hasMoreOlderMessages = state.hasMoreOlderMessages,
                            onLoadMoreOlderMessages = { viewModel.loadMoreOlderMessages() },
                            onForwardMultipleMessages = { ids, tPhone, tName -> viewModel.forwardMultipleMessages(ids, tPhone, tName) },
                            onDeleteMultipleMessages = { ids -> viewModel.deleteMultipleMessages(ids) },
                            onSendEditedImage = { b64, caption -> viewModel.sendEditedImageMessage(b64, caption) },
                            onCancelUpload = { msgId -> viewModel.cancelAttachmentUpload(msgId) },
                            onPickImage = {
                                imagePickerLauncher.launch("image/*")
                            },
                            onTakePhoto = {
                                cameraCaptureLauncher.launch(null)
                            },
                            onPickVideo = {
                                videoPickerLauncher.launch("video/*")
                            },
                            onPickFile = {
                                filePickerLauncher.launch(arrayOf("*/*"))
                            },
                            onConfirmPendingAttachment = {
                                viewModel.confirmSendPendingAttachment()
                            },
                            onConfirmPendingWithCaption = { cap ->
                                viewModel.confirmSendPendingWithCaption(cap)
                            },
                            onCancelPendingAttachment = {
                                viewModel.cancelPendingAttachment()
                            },
                            onPreviewPendingVoice = {
                                viewModel.previewPendingVoice()
                            },
                            onToggleVoiceRecord = {
                                viewModel.toggleVoiceRecording()
                            },
                            onTogglePlayVoice = { msgId, b64 ->
                                viewModel.togglePlayVoiceNote(msgId, b64)
                            },
                            onCycleVoiceSpeed = {
                                viewModel.cycleVoicePlaybackSpeed()
                            },
                            onTypingChanged = { viewModel.onChatTextTyping(it) },
                            onToggleMute = { viewModel.toggleMuteChat(peerPhone) },
                            onToggleBlock = {
                                if (isBlocked) viewModel.unblockUser(peerPhone)
                                else viewModel.blockUser(peerPhone)
                            },
                            onClearChatHistory = { viewModel.clearActiveChatHistory() },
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
                                availableContacts = state.onlineUsers,
                                isRecordingVoice = state.isRecordingVoice,
                                voiceRecordingSeconds = state.voiceRecordingSeconds,
                                playingVoiceMsgId = state.playingVoiceMsgId,
                                onToggleRoomVoiceRecord = { viewModel.toggleRoomVoiceRecording() },
                                onTogglePlayRoomVoice = { msgId, b64 -> viewModel.togglePlayVoiceNote(msgId, b64) },
                                onBack = { viewModel.closeRoom() },
                                onSendMessage = { viewModel.sendRoomMessage(it) },
                                onSendTopicMessage = { t, topic -> viewModel.sendRoomTopicMessage(t, topic) },
                                onPickRoomImage = { roomImagePickerLauncher.launch("image/*") },
                                onPickRoomFile = { roomFilePickerLauncher.launch(arrayOf("*/*")) },
                                onCreatePoll = { q, opts -> viewModel.createRoomPoll(q, opts) },
                                onCreateQuizPoll = { q, opts, idx -> viewModel.createRoomQuizPoll(q, opts, idx) },
                                onVotePoll = { msgId, idx -> viewModel.voteRoomPoll(msgId, idx) },
                                onAddMember = { phone -> viewModel.addRoomMember(phone) },
                                onAddMembers = { phones -> viewModel.addRoomMembers(phones) },
                                onShareInviteCode = { roomName, code ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "انضمّ إلينا في «$roomName» على تطبيق وَصل المشفّر (E2EE)!\nرمز الدعوة للانضمام: $code"
                                        )
                                    }
                                    startActivity(Intent.createChooser(shareIntent, "مشاركة دعوة $roomName"))
                                },
                                onRemoveMember = { phone -> viewModel.removeRoomMember(phone) },
                                onToggleAdmin = { phone -> viewModel.toggleRoomAdmin(phone) },
                                onUpdateRoomInfo = { n, d -> viewModel.updateRoomInfo(n, d) },
                                onUpdateRoomSettings = { slow, prot -> viewModel.updateRoomSettings(slow, prot) },
                                onUpdateRoomPermissions = { m, p, s, a -> viewModel.updateRoomPermissions(m, p, s, a) },
                                onToggleMuteMember = { ph -> viewModel.toggleMuteRoomMember(ph) },
                                onRevokeInviteCode = { viewModel.revokeRoomInviteCode() },
                                onHandleJoinRequest = { ph, ok -> viewModel.handleRoomJoinRequest(ph, ok) },
                                onPinRoomMessage = { mid -> viewModel.pinRoomMessage(mid) },
                                onDeleteRoomMessage = { mid -> viewModel.deleteRoomMessage(mid) },
                                onReactRoomMessage = { mid, em -> viewModel.reactRoomMessage(mid, em) },
                                onAddRoomComment = { mid, txt -> viewModel.addRoomComment(mid, txt) },
                                onLeaveOrDeleteRoom = { viewModel.leaveOrDeleteOpenRoom() },
                                onAddTopic = { topic -> viewModel.addRoomTopic(topic) },
                                onStartGroupCall = { callType ->
                                    viewModel.startGroupCall(activeRoom.id, activeRoom.name, callType)
                                }
                            )
                        }
                    }
                    else -> {
                        HomeScreen(
                            state = state,
                            onLoginWithPhone = { phone, name, recoveryKey ->
                                viewModel.loginWithPhone(phone, name, recoveryKey)
                            },
                            onRespondDeviceApproval = { reqId, approved ->
                                viewModel.respondDeviceLoginApproval(reqId, approved)
                            },
                            onRegenerateRecoveryKey = {
                                viewModel.regenerateRecoveryKey()
                            },
                            onUnlockVaultWithPin = { pin -> viewModel.unlockVaultWithPin(pin) },
                            onLockVault = { viewModel.lockVault() },
                            onToggleLinkPreviews = { viewModel.setLinkPreviewsEnabled(!state.linkPreviewsEnabled) },
                            onToggleAdaptiveVideoBitrate = { viewModel.setAdaptiveVideoBitrateEnabled(!state.adaptiveVideoBitrateEnabled) },
                            onSetVaultPin = { pin -> viewModel.setVaultPin(pin) },
                            onRequestActiveSessions = { viewModel.requestActiveSessions() },
                            onRevokeSession = { sid -> viewModel.revokeSession(sid) },
                            onSetBackupSchedule = { mode -> viewModel.setBackupSchedule(mode) },
                            onToggle24HourFormat = { viewModel.setUse24HourFormat(!state.use24HourFormat) },
                            onSetAppLanguage = { lang -> viewModel.setAppLanguage(lang) },
                            onSetAccentPalette = { p -> viewModel.setAccentPalette(p) },
                            onRotateQrToken = { viewModel.rotateOpaqueQrToken() },
                            onResolveQrLink = { link -> viewModel.resolveQrLinkOrToken(link) },
                            onSaveProxyConfig = { en, h, p, t -> viewModel.saveProxyConfig(en, h, p, t) },
                            onRestoreActiveCall = {
                                viewModel.restoreActiveCall()
                            },
                            onToggleActiveCallMute = {
                                viewModel.toggleMute()
                            },
                            onEndActiveCall = {
                                viewModel.endCall()
                            },
                            onDisconnect = {
                                viewModel.disconnectSession()
                            },
                            onSelectTab = { tab ->
                                viewModel.selectTab(tab)
                                if (tab == com.example.webrtccall.model.AppTab.CONTACTS &&
                                    androidx.core.content.ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.READ_CONTACTS
                                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
                                    state.syncedPhonebookCount == 0
                                ) {
                                    viewModel.syncDeviceContacts()
                                }
                            },
                            onSelectFolder = { folder ->
                                viewModel.selectFolder(folder)
                            },
                            onSelectCustomFolder = { id ->
                                viewModel.selectCustomFolder(id)
                            },
                            onCreateCustomFolder = { name ->
                                viewModel.createCustomFolder(name)
                            },
                            onAssignChatToCustomFolder = { fid, ph ->
                                viewModel.toggleChatInCustomFolder(fid, ph)
                            },
                            onToggleHiddenVaultChat = { ph ->
                                viewModel.toggleHiddenVaultChat(ph)
                            },
                            onRequestToggleVaultUnlock = {
                                if (state.isVaultUnlocked) {
                                    viewModel.setVaultUnlocked(false)
                                } else if (BiometricHelper.isAvailable(this@MainActivity)) {
                                    BiometricHelper.authenticate(
                                        context = this@MainActivity,
                                        title = "فتح الخزنة السرية 🔐",
                                        subtitle = "تحقق بالبصمة لإظهار المحادثات المخفية",
                                        onSuccess = { viewModel.setVaultUnlocked(true) },
                                        onError = {}
                                    )
                                } else {
                                    viewModel.setVaultUnlocked(true)
                                }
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
                            onJoinRoomByCode = { code ->
                                viewModel.joinRoomByCode(code)
                            },
                            onTogglePinChat = { phone ->
                                viewModel.togglePinChat(phone)
                            },
                            onToggleArchiveChat = { phone ->
                                viewModel.toggleArchiveChat(phone)
                            },
                            onToggleMuteChat = { phone ->
                                viewModel.toggleMuteChat(phone)
                            },
                            onPublishTextStory = { caption, bgIdx, privacy, hours ->
                                viewModel.publishTextStory(caption, bgIdx, privacy, hours)
                            },
                            onPickImageStoryWithMeta = { cap, priv, hrs ->
                                pendingStoryCaption = cap
                                pendingStoryPrivacy = priv
                                pendingStoryHours = hrs
                                storyImagePickerLauncher.launch("image/*")
                            },
                            onPickImageStory = {
                                pendingStoryCaption = ""
                                pendingStoryPrivacy = "contacts"
                                pendingStoryHours = 24
                                storyImagePickerLauncher.launch("image/*")
                            },
                            onMarkStoryViewed = { story ->
                                viewModel.markStoryViewed(story)
                            },
                            onReplyToStory = { story, replyText ->
                                viewModel.replyToStory(story, replyText)
                            },
                            onDeleteStory = { storyId ->
                                viewModel.deleteStory(storyId)
                            },
                            onSelectSearchCategory = { cat ->
                                viewModel.selectSearchCategory(cat)
                            },
                            onSwitchAccount = { p, n ->
                                viewModel.switchOrAddAccount(p, n)
                            },
                            onAddAccount = { p, n ->
                                viewModel.switchOrAddAccount(p, n)
                            },
                            onSetBubbleCornerDp = { dp ->
                                viewModel.setBubbleCornerDp(dp)
                            },
                            onSetAutoLockMinutes = { m ->
                                viewModel.setAutoLockMinutes(m)
                            },
                            onSetAutoCacheDays = { d ->
                                viewModel.setAutoCacheDays(d)
                            },
                            onTogglePowerSaving = {
                                viewModel.togglePowerSaving()
                            },
                            onAddPrivacyException = { p, allow ->
                                viewModel.addPrivacyException(p, allow)
                            },
                            onRemovePrivacyException = { p, allow ->
                                viewModel.removePrivacyException(p, allow)
                            },
                            onRequestBatteryExemption = {
                                runCatching {
                                    val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = android.net.Uri.parse("package:$packageName")
                                    }
                                    startActivity(intent)
                                }.onFailure {
                                    runCatching {
                                        startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                    }
                                }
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
                            onLookupUsername = { username ->
                                viewModel.lookupByUsername(username)
                            },
                            onToggleFavoriteContact = { ph ->
                                viewModel.toggleFavoriteContact(ph)
                            },
                            onRenameContact = { ph, newName ->
                                viewModel.renameSavedContact(ph, newName)
                            },
                            onDeleteContact = { ph ->
                                viewModel.deleteSavedContact(ph)
                            },
                            onInviteContact = { phone, name ->
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "مرحباً $name، أنضمّ إلينا على تطبيق «وَصل» للمحادثات والمكالمات المشفّرة من جهاز لجهاز (E2EE)!"
                                    )
                                }
                                startActivity(Intent.createChooser(shareIntent, "دعوة $name إلى وَصل"))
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
                            onToggleHideNotificationPreview = {
                                viewModel.toggleHideNotificationPreview()
                            },
                            onToggleWipeOnFailedPin = {
                                viewModel.toggleWipeOnFailedPin()
                            },
                            onSetDuressPin = { pin ->
                                viewModel.setDuressPin(pin)
                            },
                            onSetAppPin = { pin ->
                                viewModel.setAppPin(pin)
                            },
                            onLockAppNow = {
                                viewModel.lockAppNow()
                            },
                            onSetPinAndLock = { pin ->
                                viewModel.setAppPinAndLock(pin)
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
                            onRequestExportBackup = { pass ->
                                pendingBackupPassphrase = pass
                                backupExportLauncher.launch("wasl_backup_${System.currentTimeMillis()}.waslenc")
                            },
                            onRequestImportBackup = { pass ->
                                pendingBackupPassphrase = pass
                                backupImportLauncher.launch(arrayOf("*/*"))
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        val state = viewModel.uiState.value
        val openRoomProtected = state.openRoomId != null &&
            state.rooms.firstOrNull { it.id == state.openRoomId }?.protectContent == true
        if (!hasFocus && state.isAppLockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else if (hasFocus && !state.isScreenshotBlocked && !openRoomProtected) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onStop() {
        super.onStop()
        lastBackgroundedAtMillis = System.currentTimeMillis()
        com.example.webrtccall.service.AppConnectionManager.onAppBackgrounded()
    }

    override fun onResume() {
        super.onResume()
        com.example.webrtccall.service.AppConnectionManager.onAppForegrounded(this)
        val state = viewModel.uiState.value
        val mins = state.autoLockMinutes
        if (state.isAppLockEnabled && mins > 0 && lastBackgroundedAtMillis > 0L) {
            val elapsedMs = System.currentTimeMillis() - lastBackgroundedAtMillis
            if (elapsedMs >= mins * 60_000L) {
                viewModel.lockAppNow()
            }
        }
        lastBackgroundedAtMillis = 0L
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
        if (intent?.action == Intent.ACTION_VIEW || intent?.action == "android.nfc.action.NDEF_DISCOVERED") {
            val data = intent.data
            if (data != null && data.scheme == "wasl" && data.host == "connect") {
                val token = data.getQueryParameter("t").orEmpty()
                if (token.isNotBlank()) {
                    viewModel.resolveQrLinkOrToken(token)
                }
                return
            }
            if (data != null && data.scheme == "wasl-key" && data.host == "exchange") {
                val card = com.example.webrtccall.service.WaslMeshProtocol.parseOfflineKeyUri(data.toString())
                if (card != null) {
                    val norm = CallStorage.normalizePhone(card.phone)
                    CallStorage(applicationContext).addSavedContact(norm, card.displayName)
                    com.example.webrtccall.security.DeviceCryptoManager(applicationContext).savePeerPublicKey(norm, card.publicKeyBase64)
                    android.widget.Toast.makeText(
                        this,
                        "تم حفظ ${card.displayName} للتواصل والمكالمات بدون إنترنت ✓",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    viewModel.openChat(norm, card.displayName)
                }
                return
            }
        }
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
