package com.example.core.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import com.example.domain.model.SoundEmoji
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Rich, pleasant, low-memory expressive audio engine for VaultChat Sound Emojis.
 *
 * Uses soft one-pole low-pass filtering, layered harmonic sine partials, and raised-cosine
 * envelopes to eliminate harsh/beepy artifacts. Auto-releases static AudioTracks promptly
 * to keep native memory minimal on 2GB RAM Android devices.
 */
class SoundEmojiEngine(private val context: Context) {

  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  private val audioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

  private val soundPool: SoundPool by lazy {
    SoundPool.Builder()
      .setMaxStreams(2)
      .setAudioAttributes(audioAttributes)
      .build()
  }

  private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val loadedRawSoundIds = ConcurrentHashMap<SoundEmoji, Int>()
  private val synthesizedCache = ConcurrentHashMap<SoundEmoji, ShortArray>()

  @Volatile
  private var activeTrack: AudioTrack? = null
  @Volatile
  private var cleanupJob: Job? = null

  private fun isHeadphonesConnected(): Boolean {
    val outputs = runCatching { audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
      ?: return false
    return outputs.any { device ->
      when (device.type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_HEARING_AID -> true
        else -> false
      }
    }
  }

  suspend fun play(
    emoji: SoundEmoji,
    silentUnlessHeadphones: Boolean
  ): Boolean = withContext(Dispatchers.IO) {
    if (silentUnlessHeadphones && !isHeadphonesConnected()) {
      return@withContext false
    }

    val rawResId = resolveRawResourceId(emoji.rawResName)
    if (rawResId != 0) {
      val played = runCatching {
        val soundId = loadedRawSoundIds.getOrPut(emoji) {
          soundPool.load(context, rawResId, 1)
        }
        if (soundId != 0) {
          soundPool.play(soundId, 0.85f, 0.85f, 1, 0, 1.0f)
          true
        } else false
      }.getOrDefault(false)
      if (played) return@withContext true
    }

    val samples = synthesizedCache.getOrPut(emoji) { synthesizeWaveform(emoji) }
    playPcmStatic(samples)
    true
  }

  private fun resolveRawResourceId(name: String): Int {
    return runCatching {
      context.resources.getIdentifier(name, "raw", context.packageName)
    }.getOrDefault(0)
  }

  private fun playPcmStatic(samples: ShortArray) {
    cleanupJob?.cancel()
    runCatching {
      activeTrack?.let { prev ->
        runCatching { prev.stop() }
        runCatching { prev.release() }
      }
      activeTrack = null

      val byteSize = (samples.size * 2).coerceAtLeast(2)
      val track = AudioTrack.Builder()
        .setAudioAttributes(audioAttributes)
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(byteSize)
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()

      track.write(samples, 0, samples.size)
      track.setVolume(0.76f)
      track.play()
      activeTrack = track

      val durationMs = ((samples.size * 1000L) / SAMPLE_RATE) + 180L
      cleanupJob = cleanupScope.launch {
        delay(durationMs)
        if (activeTrack === track) {
          runCatching { track.stop() }
          runCatching { track.release() }
          activeTrack = null
        }
      }
    }
  }

  private fun synthesizeWaveform(emoji: SoundEmoji): ShortArray {
    val raw = when (emoji) {
      SoundEmoji.POP -> synthPop()
      SoundEmoji.LAUGH -> synthLaugh()
      SoundEmoji.CHIME -> synthChime()
      SoundEmoji.CLAP -> synthClap()
      SoundEmoji.HEARTBEAT -> synthHeartbeat()
      SoundEmoji.WHISTLE -> synthWhistle()
      SoundEmoji.SPARKLE -> synthSparkle()
      SoundEmoji.APPLAUSE -> synthApplause()
    }
    return applySoftMasterFilter(raw)
  }

  private fun applySoftMasterFilter(samples: DoubleArray): ShortArray {
    val out = ShortArray(samples.size)
    var lp = 0.0
    val fadeLen = (SAMPLE_RATE * 0.012).toInt().coerceAtLeast(1)
    for (i in samples.indices) {
      // Gentle one-pole smoothing to eliminate digital harshness
      lp += 0.42 * (samples[i] - lp)
      // Smooth raised-cosine fade-in / fade-out eliminates clicks
      val fade = when {
        i < fadeLen -> 0.5 * (1.0 - cos(PI * i / fadeLen))
        i > samples.size - fadeLen -> 0.5 * (1.0 - cos(PI * (samples.size - i) / fadeLen))
        else -> 1.0
      }
      val warm = tanh(lp * 1.15) * fade * 0.84
      out[i] = (warm * Short.MAX_VALUE).toInt()
        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        .toShort()
    }
    return out
  }

  private fun synthPop(): DoubleArray {
    val count = (SAMPLE_RATE * 0.22).toInt()
    val out = DoubleArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      // Warm upward bubble resonance
      val freq = 260.0 + 740.0 * (1.0 - exp(-t * 28.0))
      phase += 2.0 * PI * freq / SAMPLE_RATE
      val env = (1.0 - exp(-t * 240.0)) * exp(-t * 17.5)
      val body = sin(phase) * 0.82 + sin(phase * 1.5) * 0.18 * exp(-t * 32.0)
      out[i] = body * env
    }
    return out
  }

  private fun synthLaugh(): DoubleArray {
    val count = (SAMPLE_RATE * 0.68).toInt()
    val out = DoubleArray(count)
    val notes = listOf(0.0 to 440.0, 0.13 to 493.88, 0.26 to 554.37, 0.39 to 493.88, 0.52 to 466.16)
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var sum = 0.0
      for ((start, baseFreq) in notes) {
        val dt = t - start
        if (dt in 0.0..0.115) {
          val env = sin(PI * dt / 0.115) * exp(-dt * 4.5)
          val f = baseFreq + 52.0 * sin(2.0 * PI * 9.0 * dt)
          val warm = sin(2.0 * PI * f * dt) * 0.68 +
            sin(2.0 * PI * f * 2.0 * dt) * 0.22 +
            sin(2.0 * PI * f * 0.5 * dt) * 0.10
          sum += warm * env
        }
      }
      out[i] = sum * 0.78
    }
    return out
  }

  private fun synthChime(): DoubleArray {
    val count = (SAMPLE_RATE * 0.92).toInt()
    val out = DoubleArray(count)
    val partials = listOf(
      Triple(0.0, 659.25, 0.48),  // E5
      Triple(0.09, 987.77, 0.40), // B5
      Triple(0.18, 1318.51, 0.32) // E6
    )
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var sum = 0.0
      for ((start, freq, gain) in partials) {
        val dt = t - start
        if (dt >= 0.0) {
          val env = (1.0 - exp(-dt * 120.0)) * exp(-dt * 3.8)
          val bell = sin(2.0 * PI * freq * dt) * 0.72 +
            sin(2.0 * PI * freq * 2.002 * dt) * 0.20 * exp(-dt * 5.0) +
            sin(2.0 * PI * freq * 3.0 * dt) * 0.08 * exp(-dt * 9.0)
          sum += bell * env * gain
        }
      }
      out[i] = sum
    }
    return out
  }

  private fun synthClap(): DoubleArray {
    val count = (SAMPLE_RATE * 0.28).toInt()
    val out = DoubleArray(count)
    val rng = Random(17)
    val taps = listOf(0.0, 0.012, 0.025, 0.042)
    var bp = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var env = 0.0
      for (tap in taps) {
        val dt = t - tap
        if (dt >= 0.0 && dt < 0.16) {
          env += (1.0 - exp(-dt * 550.0)) * exp(-dt * 38.0)
        }
      }
      val noise = rng.nextDouble(-1.0, 1.0)
      bp += 0.32 * (noise - bp)
      val body = (noise - bp * 0.45) * 0.65 + sin(2.0 * PI * 320.0 * t) * exp(-t * 50.0) * 0.25
      out[i] = body * env.coerceAtMost(1.2) * 0.72
    }
    return out
  }

  private fun synthHeartbeat(): DoubleArray {
    val count = (SAMPLE_RATE * 0.88).toInt()
    val out = DoubleArray(count)
    var phase1 = 0.0
    var phase2 = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      val f1 = 58.0 + 34.0 * exp(-t * 14.0)
      phase1 += 2.0 * PI * f1 / SAMPLE_RATE
      val lub = if (t < 0.28) {
        (sin(phase1) * 0.85 + sin(phase1 * 2.0) * 0.15) * (1.0 - exp(-t * 80.0)) * exp(-t * 13.5)
      } else 0.0

      val dt = t - 0.28
      val f2 = 66.0 + 40.0 * exp(-dt.coerceAtLeast(0.0) * 16.0)
      if (dt >= 0.0) phase2 += 2.0 * PI * f2 / SAMPLE_RATE
      val dub = if (dt in 0.0..0.34) {
        (sin(phase2) * 0.86 + sin(phase2 * 2.0) * 0.14) * (1.0 - exp(-dt * 95.0)) * exp(-dt * 16.0) * 0.80
      } else 0.0

      out[i] = (lub + dub) * 0.96
    }
    return out
  }

  private fun synthWhistle(): DoubleArray {
    val count = (SAMPLE_RATE * 0.62).toInt()
    val out = DoubleArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      // Gentle melodic upward-downward whistle glide
      val freq = when {
        t < 0.24 -> 980.0 + 540.0 * (t / 0.24)
        else -> 1520.0 - 220.0 * sin(PI * ((t - 0.24) / 0.38).coerceIn(0.0, 1.0))
      } + 16.0 * sin(2.0 * PI * 6.5 * t)
      phase += 2.0 * PI * freq / SAMPLE_RATE
      val env = (1.0 - exp(-t * 40.0)) * exp(-t * 2.2) *
        if (t > 0.45) ((0.62 - t) / 0.17).coerceIn(0.0, 1.0) else 1.0
      out[i] = (sin(phase) * 0.88 + sin(phase * 2.0) * 0.08) * env * 0.68
    }
    return out
  }

  private fun synthSparkle(): DoubleArray {
    val count = (SAMPLE_RATE * 0.72).toInt()
    val out = DoubleArray(count)
    val arp = listOf(1046.50, 1318.51, 1567.98, 2093.00, 1760.00) // C6 pentatonic shimmer
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var sum = 0.0
      arp.forEachIndexed { idx, freq ->
        val dt = t - (idx * 0.065)
        if (dt >= 0.0) {
          val env = (1.0 - exp(-dt * 200.0)) * exp(-dt * 6.5)
          sum += (sin(2.0 * PI * freq * dt) * 0.78 + sin(2.0 * PI * freq * 1.5 * dt) * 0.14) * env * 0.34
        }
      }
      out[i] = sum
    }
    return out
  }

  private fun synthApplause(): DoubleArray {
    val count = (SAMPLE_RATE * 0.88).toInt()
    val out = DoubleArray(count)
    val rng = Random(42)
    val clapTimes = listOf(0.0, 0.07, 0.12, 0.18, 0.24, 0.31, 0.38, 0.44, 0.51, 0.58, 0.66)
    var lp = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var env = 0.0
      for (ct in clapTimes) {
        val dt = t - ct
        if (dt >= 0.0 && dt < 0.095) {
          env += exp(-dt * 52.0) * (1.0 - exp(-dt * 420.0))
        }
      }
      val raw = rng.nextDouble(-1.0, 1.0)
      lp += 0.26 * (raw - lp)
      val clap = (raw - lp * 0.48) * env.coerceAtMost(1.3) * 0.48
      // Subtle celebratory chime underneath for rich polish
      val chord = if (t < 0.75) {
        val cEnv = (1.0 - exp(-t * 80.0)) * exp(-t * 3.8) * 0.18
        (sin(2.0 * PI * 523.25 * t) + sin(2.0 * PI * 659.25 * t) + sin(2.0 * PI * 783.99 * t)) * cEnv
      } else 0.0
      out[i] = clap + chord
    }
    return out
  }

  fun release() {
    cleanupJob?.cancel()
    cleanupJob = null
    runCatching {
      activeTrack?.stop()
      activeTrack?.release()
    }
    activeTrack = null
    synthesizedCache.clear()
    runCatching { soundPool.release() }
    cleanupScope.cancel()
  }

  companion object {
    private const val SAMPLE_RATE = 44_100
  }
}
