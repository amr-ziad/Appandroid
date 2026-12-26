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
            toneGenerator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 72)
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

    fun playBusyTone(scope: CoroutineScope) {
        stop()
        runCatching {
            toneGenerator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 75)
            toneJob = scope.launch {
                repeat(3) {
                    if (!isActive) return@launch
                    toneGenerator?.startTone(ToneGenerator.TONE_SUP_BUSY, 420)
                    delay(800L)
                }
                stop()
            }
        }.onFailure {
            Log.w(TAG, "Unable to play busy tone", it)
        }
    }

    fun playConnectedCue() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 65)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 180)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching { tg.release() }
            }, 260L)
        }
    }

    fun playEndCallCue() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 65)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 240)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching { tg.release() }
            }, 340L)
        }
    }

    fun playReconnectingCue() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 140)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching { tg.release() }
            }, 220L)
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
