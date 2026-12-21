package com.example.webrtccall.webrtc

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.projection.MediaProjection
import android.os.Build
import android.util.Log
import com.example.webrtccall.model.AudioOutputRoute
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.NetworkQuality
import com.example.webrtccall.security.CallSecurity
import javax.crypto.SecretKey
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

class WebRtcClient(
    private val context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onLocalIceCandidate(candidate: IceCandidate)
        fun onRemoteVideoTrack(videoTrack: VideoTrack)
        fun onIceConnectionStateChanged(state: PeerConnection.IceConnectionState)
        fun onChatMessageReceived(message: String)
        fun onSecurityCodeVerified(code: String)
    }

    val eglBase: EglBase = EglBase.create()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var chatDataChannel: DataChannel? = null

    @Volatile
    private var localDtlsFingerprint: String? = null
    @Volatile
    private var remoteDtlsFingerprint: String? = null
    @Volatile
    private var chatSecretKey: SecretKey? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private var videoCapturer: CameraVideoCapturer? = null
    private var screenCapturer: VideoCapturer? = null
    private var screenTextureHelper: SurfaceTextureHelper? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    @Volatile
    private var iceServers: List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
    )

    init {
        initPeerConnectionFactory()
    }

    fun updateIceServers(servers: List<PeerConnection.IceServer>) {
        if (servers.isNotEmpty()) {
            iceServers = servers
            Log.d(TAG, "Updated ICE servers (${servers.size} entries)")
        }
    }

    private fun initPeerConnectionFactory() {
        if (isWebRtcInitialized.compareAndSet(false, true)) {
            val initOptions = PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(initOptions)
        }

        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    fun startSession(callType: CallType, isCaller: Boolean) {
        val defaultRoute = when {
            isBluetoothAvailable() -> AudioOutputRoute.BLUETOOTH
            callType == CallType.VIDEO -> AudioOutputRoute.SPEAKER
            else -> AudioOutputRoute.EARPIECE
        }
        configureAudioForCall(defaultRoute)
        createPeerConnection()
        if (isCaller) {
            createChatDataChannel()
        }
        setupLocalAudio()
        if (callType == CallType.VIDEO) {
            setupLocalVideo()
        }
    }

    fun isBluetoothAvailable(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.availableCommunicationDevices.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoAvailableOffCall
        }
    }

    private fun configureAudioForCall(route: AudioOutputRoute) {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        setAudioRoute(route)
    }

    fun setAudioRoute(route: AudioOutputRoute) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val targetTypes = when (route) {
                AudioOutputRoute.BLUETOOTH -> listOf(
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_BLE_HEADSET
                )
                AudioOutputRoute.SPEAKER -> listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                AudioOutputRoute.EARPIECE -> listOf(
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                )
            }
            val device = audioManager.availableCommunicationDevices.firstOrNull { it.type in targetTypes }
            if (device != null) {
                audioManager.setCommunicationDevice(device)
                return
            }
        }
        @Suppress("DEPRECATION")
        when (route) {
            AudioOutputRoute.BLUETOOTH -> {
                audioManager.isSpeakerphoneOn = false
                audioManager.startBluetoothSco()
                audioManager.isBluetoothScoOn = true
            }
            AudioOutputRoute.SPEAKER -> {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
                audioManager.isSpeakerphoneOn = true
            }
            AudioOutputRoute.EARPIECE -> {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
                audioManager.isSpeakerphoneOn = false
            }
        }
    }

    fun setSpeakerphone(enabled: Boolean) {
        setAudioRoute(if (enabled) AudioOutputRoute.SPEAKER else AudioOutputRoute.EARPIECE)
    }

    private fun createPeerConnection() {
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = peerConnectionFactory?.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    listener.onLocalIceCandidate(candidate)
                }

                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                    Log.d(TAG, "ICE state: $state")
                    listener.onIceConnectionStateChanged(state)
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        remoteVideoTrack = track
                        remoteRenderer?.let { track.addSink(it) }
                        listener.onRemoteVideoTrack(track)
                    }
                }

                override fun onDataChannel(dc: DataChannel?) {
                    if (dc != null) {
                        attachChatDataChannel(dc)
                    }
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit
            }
        )
    }

    private fun createChatDataChannel() {
        val init = DataChannel.Init().apply { ordered = true }
        val channel = peerConnection?.createDataChannel("chat", init) ?: return
        attachChatDataChannel(channel)
    }

    private fun attachChatDataChannel(channel: DataChannel) {
        chatDataChannel = channel
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onStateChange() {
                Log.d(TAG, "DataChannel state: ${channel.state()}")
            }

            override fun onMessage(buffer: DataChannel.Buffer) {
                val data = buffer.data
                val bytes = ByteArray(data.remaining())
                data.get(bytes)
                val rawText = String(bytes, StandardCharsets.UTF_8)
                val plainText = CallSecurity.decryptChatMessage(rawText, chatSecretKey)
                if (plainText.isNotBlank()) {
                    listener.onChatMessageReceived(plainText)
                }
            }
        })
    }

    fun sendChatMessage(text: String): Boolean {
        val channel = chatDataChannel ?: return false
        if (channel.state() != DataChannel.State.OPEN) return false
        val key = chatSecretKey
        val payload = if (key != null) CallSecurity.encryptChatMessage(text, key) else text
        val buffer = ByteBuffer.wrap(payload.toByteArray(StandardCharsets.UTF_8))
        return channel.send(DataChannel.Buffer(buffer, false))
    }

    private fun updateSecurityVerification() {
        val localFp = localDtlsFingerprint ?: return
        val remoteFp = remoteDtlsFingerprint ?: return
        chatSecretKey = CallSecurity.deriveChatKey(localFp, remoteFp)
        val sasCode = CallSecurity.computeVerificationCode(localFp, remoteFp)
        listener.onSecurityCodeVerified(sasCode)
    }

    private fun setupLocalAudio() {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        audioSource = peerConnectionFactory?.createAudioSource(constraints)
        localAudioTrack = peerConnectionFactory?.createAudioTrack("ARDAMSa0", audioSource)
        localAudioTrack?.setEnabled(true)
        localAudioTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
    }

    private fun setupLocalVideo() {
        if (localVideoTrack != null) return
        // Fall back to Camera1Enumerator on older Android 6-7 / OEM devices without full Camera2 support
        val enumerator = if (Camera2Enumerator.isSupported(context)) {
            Camera2Enumerator(context)
        } else {
            Camera1Enumerator(true)
        }
        val frontCamera = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: return

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val isLowEndDevice = am?.isLowRamDevice == true || Build.VERSION.SDK_INT < Build.VERSION_CODES.O
        val captureW = if (isLowEndDevice) 640 else 1280
        val captureH = if (isLowEndDevice) 480 else 720
        val captureFps = if (isLowEndDevice) 24 else 30

        videoCapturer = enumerator.createCapturer(frontCamera, null)
        surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase.eglBaseContext)
        videoSource = peerConnectionFactory?.createVideoSource(videoCapturer?.isScreencast ?: false)
        videoCapturer?.initialize(surfaceTextureHelper, context, videoSource?.capturerObserver)
        videoCapturer?.startCapture(captureW, captureH, captureFps)

        localVideoTrack = peerConnectionFactory?.createVideoTrack("ARDAMSv0", videoSource)
        localVideoTrack?.setEnabled(true)
        localRenderer?.let { localVideoTrack?.addSink(it) }
        localVideoTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
    }

    /**
     * Dynamically enables camera and attaches a video track to an active audio call.
     */
    fun enableVideoMidCall() {
        setupLocalVideo()
        setAudioRoute(if (isBluetoothAvailable()) AudioOutputRoute.BLUETOOTH else AudioOutputRoute.SPEAKER)
    }

    fun startScreenShare(mediaProjectionPermissionData: Intent, onStopped: () -> Unit = {}) {
        stopScreenShareInternal()
        try {
            videoCapturer?.stopCapture()
        } catch (e: Exception) {
            Log.w(TAG, "Could not pause camera for screen share", e)
        }
        val source = videoSource ?: peerConnectionFactory?.createVideoSource(true).also { videoSource = it } ?: return
        screenTextureHelper = SurfaceTextureHelper.create("ScreenCaptureThread", eglBase.eglBaseContext)
        screenCapturer = ScreenCapturerAndroid(
            mediaProjectionPermissionData,
            object : MediaProjection.Callback() {
                override fun onStop() {
                    stopScreenShareInternal()
                    onStopped()
                }
            }
        ).apply {
            initialize(screenTextureHelper, context, source.capturerObserver)
            startCapture(720, 1280, 24)
        }
        localVideoTrack?.setEnabled(true)
    }

    fun stopScreenShare() {
        stopScreenShareInternal()
        try {
            videoCapturer?.startCapture(1280, 720, 30)
        } catch (e: Exception) {
            Log.w(TAG, "Could not resume camera after screen share", e)
        }
    }

    private fun stopScreenShareInternal() {
        try {
            screenCapturer?.stopCapture()
            screenCapturer?.dispose()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping screen capturer", e)
        }
        screenCapturer = null
        screenTextureHelper?.dispose()
        screenTextureHelper = null
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        localRenderer = renderer
        localVideoTrack?.addSink(renderer)
    }

    fun detachLocalRenderer(renderer: SurfaceViewRenderer) {
        localVideoTrack?.removeSink(renderer)
        if (localRenderer == renderer) localRenderer = null
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        remoteRenderer = renderer
        remoteVideoTrack?.addSink(renderer)
    }

    fun detachRemoteRenderer(renderer: SurfaceViewRenderer) {
        remoteVideoTrack?.removeSink(renderer)
        if (remoteRenderer == renderer) remoteRenderer = null
    }

    fun createOffer(iceRestart: Boolean = false, onOfferCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        peerConnection?.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription) {
                peerConnection?.setLocalDescription(SimpleSdpObserver(), sdp)
                CallSecurity.extractDtlsFingerprint(sdp.description)?.let {
                    localDtlsFingerprint = it
                    updateSecurityVerification()
                }
                onOfferCreated(sdp)
            }
        }, constraints)
    }

    fun createAnswer(onAnswerCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        peerConnection?.createAnswer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription) {
                peerConnection?.setLocalDescription(SimpleSdpObserver(), sdp)
                CallSecurity.extractDtlsFingerprint(sdp.description)?.let {
                    localDtlsFingerprint = it
                    updateSecurityVerification()
                }
                onAnswerCreated(sdp)
            }
        }, constraints)
    }

    fun setRemoteDescription(sdp: SessionDescription, onSuccess: () -> Unit = {}) {
        CallSecurity.extractDtlsFingerprint(sdp.description)?.let {
            remoteDtlsFingerprint = it
            updateSecurityVerification()
        }
        peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                onSuccess()
            }
        }, sdp)
    }

    fun addIceCandidate(candidate: IceCandidate) {
        peerConnection?.addIceCandidate(candidate)
    }

    fun collectCallStats(onResult: (rttMs: Int?, quality: NetworkQuality) -> Unit) {
        val pc = peerConnection ?: return
        pc.getStats { report ->
            var rttMs: Int? = null
            var packetsLost = 0L
            var packetsReceived = 0L

            for (stat in report.statsMap.values) {
                if (stat.type == "candidate-pair" && stat.members["state"] == "succeeded") {
                    val rttSec = (stat.members["currentRoundTripTime"] as? Number)?.toDouble()
                    if (rttSec != null) {
                        rttMs = (rttSec * 1000.0).toInt().coerceAtLeast(1)
                    }
                } else if (stat.type == "inbound-rtp") {
                    packetsLost += (stat.members["packetsLost"] as? Number)?.toLong() ?: 0L
                    packetsReceived += (stat.members["packetsReceived"] as? Number)?.toLong() ?: 0L
                }
            }

            val totalPackets = packetsLost + packetsReceived
            val lossRatio = if (totalPackets > 0) packetsLost.toDouble() / totalPackets else 0.0
            val quality = when {
                (rttMs != null && rttMs > 300) || lossRatio > 0.08 -> NetworkQuality.POOR
                (rttMs != null && rttMs > 160) || lossRatio > 0.04 -> NetworkQuality.FAIR
                (rttMs != null && rttMs > 80) || lossRatio > 0.015 -> NetworkQuality.GOOD
                else -> NetworkQuality.EXCELLENT
            }
            onResult(rttMs, quality)
        }
    }

    fun setMicrophoneMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    /**
     * Dynamically adapts outgoing WebRTC video bitrate, framerate, and resolution scaling
     * according to live network quality to keep audio crystal clear on weak networks.
     */
    fun applyAdaptiveVideoBitrate(quality: NetworkQuality) {
        val pc = peerConnection ?: return
        val videoSender = pc.senders.firstOrNull { it.track()?.kind() == "video" } ?: return
        runCatching {
            val params = videoSender.parameters
            val (maxBps, maxFps, scaleDown) = when (quality) {
                NetworkQuality.EXCELLENT -> Triple(1_500_000, 30, 1.0)
                NetworkQuality.GOOD -> Triple(850_000, 24, 1.0)
                NetworkQuality.FAIR -> Triple(420_000, 18, 1.5)
                NetworkQuality.POOR -> Triple(180_000, 12, 2.0)
            }
            params.encodings.forEach { enc ->
                enc.maxBitrateBps = maxBps
                enc.maxFramerate = maxFps
                enc.scaleResolutionDownBy = scaleDown
            }
            videoSender.parameters = params
            Log.d(TAG, "Adaptive video bitrate applied for $quality: ${maxBps / 1000}kbps, ${maxFps}fps, scale=$scaleDown")
        }.onFailure {
            Log.w(TAG, "Failed to apply adaptive video bitrate", it)
        }
    }

    fun switchCamera(onSwitched: (Boolean) -> Unit = {}) {
        videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                onSwitched(isFrontCamera)
            }

            override fun onCameraSwitchError(error: String?) {
                Log.e(TAG, "Camera switch error: $error")
            }
        })
    }

    fun endSession() {
        try {
            chatDataChannel?.close()
            chatDataChannel?.dispose()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing data channel", e)
        }
        chatDataChannel = null
        localDtlsFingerprint = null
        remoteDtlsFingerprint = null
        chatSecretKey = null

        stopScreenShareInternal()
        try {
            videoCapturer?.stopCapture()
            videoCapturer?.dispose()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping capturer", e)
        }
        videoCapturer = null
        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null

        localRenderer?.let { localVideoTrack?.removeSink(it) }
        remoteRenderer?.let { remoteVideoTrack?.removeSink(it) }
        localRenderer = null
        remoteRenderer = null
        remoteVideoTrack = null

        localVideoTrack?.dispose()
        localVideoTrack = null
        videoSource?.dispose()
        videoSource = null

        localAudioTrack?.dispose()
        localAudioTrack = null
        audioSource?.dispose()
        audioSource = null

        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            @Suppress("DEPRECATION")
            audioManager.stopBluetoothSco()
        }
        audioManager.mode = AudioManager.MODE_NORMAL
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = false
    }

    fun release() {
        endSession()
        peerConnectionFactory?.dispose()
        peerConnectionFactory = null
        eglBase.release()
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) {
            Log.e(TAG, "SDP create failure: $error")
        }

        override fun onSetFailure(error: String?) {
            Log.e(TAG, "SDP set failure: $error")
        }
    }

    companion object {
        private const val TAG = "WebRtcClient"
        private val isWebRtcInitialized = AtomicBoolean(false)
    }
}
