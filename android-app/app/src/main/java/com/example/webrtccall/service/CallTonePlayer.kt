package com.example.webrtccall.service

import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays a standard native ringback tone while waiting for the remote peer to answer.
 */
class CallTonePlayer {

    private var toneGenerator: ToneGenerator? = null
    private var toneJob: Job? = null

    fun startRingback(scope: CoroutineScope) {
        stop()
        runCatching {
            toneGenerator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70)
            toneJob = scope.launch {
                while (isActive) {
                    toneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1400)
                    delay(3400L)
                }
            }
        }.onFailure {
            Log.w(TAG, "Unable to start ringback tone", it)
        }
    }

    fun stop() {
        toneJob?.cancel()
        toneJob = null
        runCatching {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        }
        toneGenerator = null
    }

    companion object {
        private const val TAG = "CallTonePlayer"
    }
}
