package com.example.webrtccall.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.webrtccall.data.EncryptedMediaStore
import java.io.File

/**
 * Records AAC voice notes and plays decrypted Base64 voice notes locally.
 */
class VoiceNoteManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordStartMs: Long = 0L

    private var mediaPlayer: MediaPlayer? = null
    private var currentSpeed: Float = 1.0f

    fun startRecording(): Boolean {
        stopRecordingInternal(discard = true)
        return runCatching {
            val outFile = File(context.cacheDir, "wasl_voice_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(48000)
            r.setAudioSamplingRate(22050)
            r.setOutputFile(outFile.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            recordingFile = outFile
            recordStartMs = System.currentTimeMillis()
            true
        }.onFailure {
            Log.e(TAG, "Failed to start voice recording", it)
        }.getOrDefault(false)
    }

    /**
     * Stops recording and returns Pair(base64Audio, durationSeconds), or null if failed/too short.
     */
    fun stopAndEncode(): Pair<String, Int>? {
        val file = recordingFile ?: return null
        val durationSec = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt().coerceAtLeast(1)
        stopRecordingInternal(discard = false)
        return runCatching {
            val bytes = file.readBytes()
            file.delete()
            if (bytes.size < 200) return null
            Base64.encodeToString(bytes, Base64.NO_WRAP) to durationSec
        }.onFailure {
            Log.e(TAG, "Failed to encode voice note", it)
        }.getOrNull()
    }

    fun cancelRecording() {
        stopRecordingInternal(discard = true)
    }

    private fun stopRecordingInternal(discard: Boolean) {
        runCatching {
            recorder?.stop()
        }
        runCatching {
            recorder?.release()
        }
        recorder = null
        if (discard) {
            recordingFile?.delete()
        }
        recordingFile = null
    }

    fun playBase64Audio(base64Audio: String, onFinished: () -> Unit) {
        stopPlayback()
        runCatching {
            val bytes = Base64.decode(base64Audio, Base64.DEFAULT)
            val tmp = File(context.cacheDir, "wasl_preview_${System.currentTimeMillis()}.m4a")
            tmp.writeBytes(bytes)
            mediaPlayer = MediaPlayer().apply {
                setDataSource(tmp.absolutePath)
                setOnCompletionListener {
                    tmp.delete()
                    stopPlayback()
                    onFinished()
                }
                prepare()
                start()
            }
        }.onFailure {
            Log.e(TAG, "Failed to preview voice note", it)
            onFinished()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        currentSpeed = speed
        runCatching {
            val mp = mediaPlayer ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && mp.isPlaying) {
                mp.playbackParams = PlaybackParams().setSpeed(speed)
            }
        }
    }

    fun getPlaybackProgress(): Float {
        return runCatching {
            val mp = mediaPlayer ?: return 0f
            val dur = mp.duration.coerceAtLeast(1)
            (mp.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }.getOrDefault(0f)
    }

    fun playStoredAudio(storedRef: String, speed: Float = currentSpeed, onFinished: () -> Unit) {
        stopPlayback()
        currentSpeed = speed
        runCatching {
            val bytes = EncryptedMediaStore.readDecryptedBytes(context, storedRef) ?: run {
                onFinished()
                return
            }
            val tmp = File(context.cacheDir, "wasl_play_${System.currentTimeMillis()}.m4a")
            tmp.writeBytes(bytes)
            mediaPlayer = MediaPlayer().apply {
                setDataSource(tmp.absolutePath)
                setOnCompletionListener {
                    tmp.delete()
                    stopPlayback()
                    onFinished()
                }
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && speed != 1.0f) {
                    runCatching { playbackParams = PlaybackParams().setSpeed(speed) }
                }
                start()
            }
        }.onFailure {
            Log.e(TAG, "Failed to play voice note", it)
            onFinished()
        }
    }

    fun stopPlayback() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    fun release() {
        cancelRecording()
        stopPlayback()
    }

    companion object {
        private const val TAG = "VoiceNoteManager"
    }
}
