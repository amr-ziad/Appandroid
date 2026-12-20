package com.example.webrtccall.media

import android.content.Context
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.util.Log
import com.example.webrtccall.data.EncryptedMediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class GlobalAudioState(
    val activeId: String? = null,
    val title: String = "",
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val currentMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1.0f
)

/**
 * App-wide audio playback controller for voice notes so playback continues seamlessly
 * across screens with seekable progress, speed control (1x / 1.5x / 2x), and a global mini-bar.
 */
object GlobalAudioPlayerManager {

    private const val TAG = "GlobalAudioPlayer"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var currentTempFile: File? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(GlobalAudioState())
    val state: StateFlow<GlobalAudioState> = _state.asStateFlow()

    fun togglePlay(context: Context, id: String, title: String, storedRef: String) {
        val current = _state.value
        if (current.activeId == id && mediaPlayer != null) {
            if (current.isPlaying) {
                pause()
            } else {
                resume()
            }
            return
        }
        playNew(context.applicationContext, id, title, storedRef)
    }

    private fun playNew(context: Context, id: String, title: String, storedRef: String) {
        val savedSpeed = _state.value.speed
        stop()
        runCatching {
            val bytes = EncryptedMediaStore.readDecryptedBytes(context, storedRef) ?: return
            val tmp = File(context.cacheDir, "wasl_global_audio_${System.currentTimeMillis()}.m4a")
            tmp.writeBytes(bytes)
            currentTempFile = tmp

            val mp = MediaPlayer().apply {
                setDataSource(tmp.absolutePath)
                setOnCompletionListener {
                    stop()
                }
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && savedSpeed != 1.0f) {
                    runCatching { playbackParams = PlaybackParams().setSpeed(savedSpeed) }
                }
                start()
            }
            mediaPlayer = mp
            _state.value = GlobalAudioState(
                activeId = id,
                title = title,
                isPlaying = true,
                progress = 0f,
                currentMs = 0,
                durationMs = mp.duration.coerceAtLeast(1),
                speed = savedSpeed
            )
            startProgressTicker()
        }.onFailure {
            Log.e(TAG, "Failed to play voice note", it)
            stop()
        }
    }

    fun pause() {
        runCatching {
            mediaPlayer?.takeIf { it.isPlaying }?.pause()
            _state.update { it.copy(isPlaying = false) }
        }
    }

    fun resume() {
        runCatching {
            val mp = mediaPlayer ?: return
            if (!mp.isPlaying) {
                mp.start()
                val speed = _state.value.speed
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && speed != 1.0f) {
                    runCatching { mp.playbackParams = PlaybackParams().setSpeed(speed) }
                }
                _state.update { it.copy(isPlaying = true) }
                startProgressTicker()
            }
        }
    }

    fun seekToFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        runCatching {
            val mp = mediaPlayer ?: return
            val dur = mp.duration.coerceAtLeast(1)
            val targetMs = (dur * clamped).toInt()
            mp.seekTo(targetMs)
            _state.update { it.copy(progress = clamped, currentMs = targetMs, durationMs = dur) }
        }
    }

    fun cycleSpeed(): Float {
        val next = when (_state.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _state.update { it.copy(speed = next) }
        runCatching {
            val mp = mediaPlayer ?: return@runCatching
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && mp.isPlaying) {
                mp.playbackParams = PlaybackParams().setSpeed(next)
            }
        }
        return next
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { currentTempFile?.delete() }
        currentTempFile = null
        val keepSpeed = _state.value.speed
        _state.value = GlobalAudioState(speed = keepSpeed)
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (_state.value.isPlaying && mediaPlayer != null) {
                runCatching {
                    val mp = mediaPlayer ?: return@launch
                    val dur = mp.duration.coerceAtLeast(1)
                    val pos = mp.currentPosition.coerceIn(0, dur)
                    _state.update {
                        it.copy(
                            progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                            currentMs = pos,
                            durationMs = dur
                        )
                    }
                }
                delay(120L)
            }
        }
    }
}
