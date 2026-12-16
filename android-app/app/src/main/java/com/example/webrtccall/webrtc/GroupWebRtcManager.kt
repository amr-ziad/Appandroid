package com.example.webrtccall.webrtc

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.example.webrtccall.model.CallType
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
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
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.util.concurrent.ConcurrentHashMap

/**
 * Multi-peer WebRTC Mesh manager for Group Audio/Video Calls (up to 6 participants).
 * Shares a single local audio track across all peer connections for optimal battery & CPU usage.
 */
class GroupWebRtcManager(
    context: Context,
    private val eglBase: EglBase,
    private val listener: Listener
) {
    interface Listener {
        fun onOfferCreated(targetUserId: String, sdp: SessionDescription)
        fun onAnswerCreated(targetUserId: String, sdp: SessionDescription)
        fun onIceCandidateGenerated(targetUserId: String, candidate: IceCandidate)
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var factory: PeerConnectionFactory? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private val peerConnections = ConcurrentHashMap<String, PeerConnection>()
    private var iceServers: List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
    )

    fun updateIceServers(servers: List<PeerConnection.IceServer>) {
        if (servers.isNotEmpty()) iceServers = servers
    }

    fun startGroupSession(callType: CallType) {
        ensureFactory()
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = true

        if (audioSource == null) {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            }
            audioSource = factory?.createAudioSource(constraints)
            localAudioTrack = factory?.createAudioTrack("wasl_grp_audio", audioSource)
            localAudioTrack?.setEnabled(true)
        }
        Log.d(TAG, "Group call session started ($callType)")
    }

    fun connectToPeer(targetUserId: String, createOffer: Boolean) {
        val pc = getOrCreatePeerConnection(targetUserId) ?: return
        if (createOffer) {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            }
            pc.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(sdp: SessionDescription) {
                    pc.setLocalDescription(SimpleSdpObserver(), sdp)
                    listener.onOfferCreated(targetUserId, sdp)
                }
            }, constraints)
        }
    }

    fun handleRemoteOffer(fromUserId: String, sdp: SessionDescription) {
        val pc = getOrCreatePeerConnection(fromUserId) ?: return
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answer: SessionDescription) {
                        pc.setLocalDescription(SimpleSdpObserver(), answer)
                        listener.onAnswerCreated(fromUserId, answer)
                    }
                }, constraints)
            }
        }, sdp)
    }

    fun handleRemoteAnswer(fromUserId: String, sdp: SessionDescription) {
        peerConnections[fromUserId]?.setRemoteDescription(SimpleSdpObserver(), sdp)
    }

    fun addIceCandidate(fromUserId: String, candidate: IceCandidate) {
        peerConnections[fromUserId]?.addIceCandidate(candidate)
    }

    fun removePeer(userId: String) {
        peerConnections.remove(userId)?.close()
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setSpeakerOn(on: Boolean) {
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = on
    }

    fun endGroupSession() {
        peerConnections.values.forEach { runCatching { it.close() } }
        peerConnections.clear()
        runCatching { localAudioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        localAudioTrack = null
        audioSource = null
        audioManager.mode = AudioManager.MODE_NORMAL
    }

    private fun ensureFactory() {
        if (factory != null) return
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    private fun getOrCreatePeerConnection(peerId: String): PeerConnection? {
        peerConnections[peerId]?.let { return it }
        ensureFactory()
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null) listener.onIceCandidateGenerated(peerId, candidate)
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dc: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
        }) ?: return null

        localAudioTrack?.let { pc.addTrack(it, listOf("wasl_group_stream")) }
        peerConnections[peerId] = pc
        return pc
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(err: String?) { Log.w(TAG, "SDP create failure: $err") }
        override fun onSetFailure(err: String?) { Log.w(TAG, "SDP set failure: $err") }
    }

    companion object {
        private const val TAG = "GroupWebRtcManager"
    }
}
