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
      SoundEmoji.LAUGH -> synthLaugh()
      SoundEmoji.CLAP -> synthClap()
      SoundEmoji.DRUMROLL -> synthDrumroll()
      SoundEmoji.BOING -> synthBoing()
      SoundEmoji.SAD_TROMBONE -> synthSadTrombone()
      SoundEmoji.WOW -> synthWow()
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

  private fun synthDrumroll(): DoubleArray {
    val count = (SAMPLE_RATE * 0.95).toInt()
    val out = DoubleArray(count)
    val rng = Random(31)
    var lp = 0.0
    // Rapid snare buzz crescendo ending with a crisp cymbal/rim crash hit
    val hitTimes = mutableListOf<Double>()
    var cursor = 0.0
    var idx = 0
    while (cursor < 0.72) {
      hitTimes.add(cursor)
      cursor += (0.048 - idx * 0.0012).coerceAtLeast(0.022)
      idx++
    }
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var env = 0.0
      for (ht in hitTimes) {
        val dt = t - ht
        if (dt in 0.0..0.05) {
          val build = 0.35 + (ht / 0.72) * 0.65
          env += (1.0 - exp(-dt * 420.0)) * exp(-dt * 65.0) * build
        }
      }
      val noise = rng.nextDouble(-1.0, 1.0)
      lp += 0.35 * (noise - lp)
      val snare = (noise - lp * 0.3) * env.coerceAtMost(1.2) * 0.55
      val boom = if (t >= 0.72) {
        val dt = t - 0.72
        val bEnv = (1.0 - exp(-dt * 500.0)) * exp(-dt * 12.0)
        val body = sin(2.0 * PI * (120.0 * exp(-dt * 10.0) + 52.0) * dt) * 0.75
        val sizzle = noise * exp(-dt * 18.0) * 0.38
        (body + sizzle) * bEnv
      } else 0.0
      out[i] = snare + boom
    }
    return out
  }

  private fun synthBoing(): DoubleArray {
    val count = (SAMPLE_RATE * 0.65).toInt()
    val out = DoubleArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      // Classic cartoon springy pitch-bent wobble
      val sweep = 190.0 + 360.0 * (1.0 - exp(-t * 8.0))
      val wobble = 115.0 * sin(2.0 * PI * 14.5 * t) * exp(-t * 2.2)
      val freq = (sweep + wobble).coerceAtLeast(110.0)
      phase += 2.0 * PI * freq / SAMPLE_RATE
      val env = (1.0 - exp(-t * 180.0)) * exp(-t * 3.1)
      out[i] = (sin(phase) * 0.78 + sin(phase * 2.0) * 0.16 + sin(phase * 3.0) * 0.06) * env
    }
    return out
  }

  private fun synthSadTrombone(): DoubleArray {
    val count = (SAMPLE_RATE * 1.18).toInt()
    val out = DoubleArray(count)
    // Classic "wah - wah - wah - waaaaaah" descending brass slides
    val notes = listOf(
      Triple(0.00, 0.24, 293.66), // D4
      Triple(0.26, 0.24, 277.18), // C#4
      Triple(0.52, 0.24, 261.63), // C4
      Triple(0.78, 0.40, 246.94)  // B3 drooping down
    )
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var valOut = 0.0
      for ((idx, note) in notes.withIndex()) {
        val (start, dur, baseFreq) = note
        val dt = t - start
        if (dt in 0.0..dur) {
          val p = dt / dur
          val bend = if (idx == 3) {
            baseFreq - (34.0 * p) + 4.5 * sin(2.0 * PI * 6.5 * dt)
          } else {
            baseFreq - (6.0 * p)
          }
          phase += 2.0 * PI * bend / SAMPLE_RATE
          val env = (1.0 - exp(-dt * 45.0)) * exp(-dt * (if (idx == 3) 2.2 else 4.5))
          val brass = sin(phase) * 0.60 + sin(phase * 2.0) * 0.24 + sin(phase * 3.0) * 0.11 + sin(phase * 4.0) * 0.05
          valOut += brass * env
        }
      }
      out[i] = valOut * 0.85
    }
    return out
  }

  private fun synthWow(): DoubleArray {
    val count = (SAMPLE_RATE * 0.72).toInt()
    val out = DoubleArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      // Expressive upward-then-downward vocal "WOOOW" glide
      val freq = when {
        t < 0.25 -> 280.0 + 380.0 * sin(PI * (t / 0.25) * 0.5)
        else -> 660.0 - 260.0 * ((t - 0.25) / 0.47)
      } + 12.0 * sin(2.0 * PI * 5.8 * t)
      phase += 2.0 * PI * freq / SAMPLE_RATE
      val env = (1.0 - exp(-t * 38.0)) *
        if (t > 0.50) ((0.72 - t) / 0.22).coerceIn(0.0, 1.0) else 1.0
      val vowel = sin(phase) * 0.65 + sin(phase * 2.0) * 0.22 + sin(phase * 3.0) * 0.08
      out[i] = vowel * env * 0.82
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
