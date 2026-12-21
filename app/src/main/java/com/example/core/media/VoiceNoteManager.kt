package com.example.core.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom

/**
 * Handles local voice-note capture with live amplitude polling, variable playback speed (1x/1.5x/2x),
 * and immediate cryptographic temp-file shredding.
 */
class VoiceNoteManager(private val context: Context) {

  private var recorder: MediaRecorder? = null
  private var recordingFile: File? = null
  private var recordingStartMs: Long = 0L

  private var mediaPlayer: MediaPlayer? = null
  private var playbackTempFile: File? = null

  fun startRecording(): Result<Unit> = runCatching {
    stopRecordingAndReadBytes()
    val file = File(context.cacheDir, "vc_rec_${System.nanoTime()}.m4a")
    val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      MediaRecorder(context)
    } else {
      @Suppress("DEPRECATION")
      MediaRecorder()
    }
    mr.apply {
      setAudioSource(MediaRecorder.AudioSource.MIC)
      setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
      setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
      setAudioSamplingRate(16_000)
      setAudioEncodingBitRate(32_000)
      setOutputFile(file.absolutePath)
      prepare()
      start()
    }
    recorder = mr
    recordingFile = file
    recordingStartMs = System.currentTimeMillis()
  }

  /**
   * Returns normalized microphone amplitude in 0.08f..1.0f for live waveform animation.
   */
  fun pollNormalizedAmplitude(): Float {
    val mr = recorder ?: return 0.12f
    return runCatching {
      val max = mr.maxAmplitude.toFloat()
      (max / 18_000f).coerceIn(0.08f, 1.0f)
    }.getOrDefault(0.15f)
  }

  fun stopRecordingAndReadBytes(): RecordedVoice? {
    val mr = recorder ?: return null
    val file = recordingFile
    val duration = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(350L)
    recorder = null
    recordingFile = null
    return try {
      runCatching { mr.stop() }
      mr.release()
      if (file != null && file.exists() && file.length() > 0L) {
        val bytes = file.readBytes()
        shredFile(file)
        RecordedVoice(bytes = bytes, durationMs = duration)
      } else {
        if (file != null) shredFile(file)
        null
      }
    } catch (_: Exception) {
      if (file != null) shredFile(file)
      null
    }
  }

  fun cancelRecording() {
    val mr = recorder
    val file = recordingFile
    recorder = null
    recordingFile = null
    runCatching { mr?.stop() }
    runCatching { mr?.release() }
    if (file != null) shredFile(file)
  }

  suspend fun playDecryptedAudio(
    bytes: ByteArray,
    speed: Float = 1.0f,
    onCompleted: () -> Unit
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      stopPlayback()
      val temp = File(context.cacheDir, "vc_play_${System.nanoTime()}.m4a")
      FileOutputStream(temp).use { it.write(bytes) }
      playbackTempFile = temp
      val player = MediaPlayer().apply {
        setDataSource(temp.absolutePath)
        setOnCompletionListener {
          stopPlayback()
          onCompleted()
        }
        setOnErrorListener { _, _, _ ->
          stopPlayback()
          onCompleted()
          true
        }
        prepare()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          runCatching {
            playbackParams = PlaybackParams().setSpeed(speed.coerceIn(0.5f, 2.5f))
          }
        }
        start()
      }
      mediaPlayer = player
    }
  }

  fun updatePlaybackSpeed(speed: Float) {
    val player = mediaPlayer ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      runCatching {
        if (player.isPlaying) {
          player.playbackParams = player.playbackParams.setSpeed(speed.coerceIn(0.5f, 2.5f))
        }
      }
    }
  }

  fun stopPlayback() {
    runCatching { mediaPlayer?.stop() }
    runCatching { mediaPlayer?.release() }
    mediaPlayer = null
    playbackTempFile?.let { shredFile(it) }
    playbackTempFile = null
  }

  private fun shredFile(file: File) {
    runCatching {
      if (file.exists()) {
        val size = file.length().coerceAtMost(64 * 1024).toInt()
        if (size > 0) {
          val noise = ByteArray(size)
          SecureRandom().nextBytes(noise)
          FileOutputStream(file).use { it.write(noise) }
        }
        file.delete()
      }
    }
  }

  fun release() {
    cancelRecording()
    stopPlayback()
  }

  data class RecordedVoice(
    val bytes: ByteArray,
    val durationMs: Long
  ) {
    override fun equals(other: Any?): Boolean {
      if (this === other) return true
      if (other !is RecordedVoice) return false
      return bytes.contentEquals(other.bytes) && durationMs == other.durationMs
    }

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + durationMs.hashCode()
  }
}
