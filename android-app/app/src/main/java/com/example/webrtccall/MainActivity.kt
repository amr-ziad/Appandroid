package com.example.webrtccall

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.webrtccall.model.CallPhase
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.service.CallNotificationManager
import com.example.webrtccall.ui.CallViewModel
import com.example.webrtccall.ui.screens.HomeScreen
import com.example.webrtccall.ui.screens.VideoCallScreen
import com.example.webrtccall.ui.screens.VoiceCallScreen
import com.example.webrtccall.ui.theme.WebRtcCallTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CallViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRequiredPermissions()
        handleIncomingIntent(intent)

        setContent {
            WebRtcCallTheme {
                val state by viewModel.uiState.collectAsState()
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

                when {
                    !inActiveCall -> {
                        HomeScreen(
                            state = state,
                            onConnect = { id, name, url ->
                                viewModel.connectAndRegister(id, name, url)
                            },
                            onDisconnect = {
                                viewModel.disconnectSession()
                            },
                            onSearchQueryChange = { query ->
                                viewModel.onSearchQueryChanged(query)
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
                            onPreviewVoiceUi = {
                                viewModel.launchVoiceUiDemo()
                            }
                        )
                    }
                    state.callType == CallType.VIDEO -> {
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
                            onToggleChat = { viewModel.toggleChatSheet() },
                            onSendChatMessage = { viewModel.sendChatMessage(it) },
                            onEnterPip = { enterVideoPipMode() },
                            onEndCall = { viewModel.endCall() }
                        )
                    }
                    else -> {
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
