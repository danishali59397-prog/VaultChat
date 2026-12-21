package com.example.core.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import com.example.domain.model.SoundEmoji
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Off-main-thread expressive audio engine for VaultChat Sound Emojis.
 *
 * Strategy:
 * 1. If a custom `.ogg`/`.mp3`/`.wav` file exists in `res/raw/<rawResName>`, load and play it via SoundPool.
 * 2. Otherwise synthesize a crisp, punchy 16-bit PCM waveform played via AudioTrack (MODE_STATIC).
 * 3. Respects the "Silent Sound Emojis (Play only in headphones / Mute)" privacy setting.
 */
class SoundEmojiEngine(private val context: Context) {

  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val audioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

  private val soundPool: SoundPool by lazy {
    SoundPool.Builder()
      .setMaxStreams(3)
      .setAudioAttributes(audioAttributes)
      .build()
  }

  private val loadedRawSoundIds = ConcurrentHashMap<SoundEmoji, Int>()
  private val synthesizedCache = ConcurrentHashMap<SoundEmoji, ShortArray>()

  @Volatile
  private var activeTrack: AudioTrack? = null

  private fun isHeadphonesConnected(): Boolean {
    val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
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

    // Check optional custom raw resource first (.ogg/.mp3/.wav)
    val rawResId = resolveRawResourceId(emoji.rawResName)
    if (rawResId != 0) {
      val soundId = loadedRawSoundIds.getOrPut(emoji) {
        soundPool.load(context, rawResId, 1)
      }
      if (soundId != 0) {
        soundPool.play(soundId, 0.85f, 0.85f, 1, 0, 1.0f)
        return@withContext true
      }
    }

    // Synthesize crisp PCM waveform on Dispatchers.IO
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
    runCatching {
      activeTrack?.let { prev ->
        runCatching { prev.stop() }
        runCatching { prev.release() }
      }
      val byteSize = samples.size * 2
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
      track.setVolume(0.78f)
      track.play()
      activeTrack = track
    }
  }

  private fun synthesizeWaveform(emoji: SoundEmoji): ShortArray {
    return when (emoji) {
      SoundEmoji.POP -> synthPop()
      SoundEmoji.LAUGH -> synthLaugh()
      SoundEmoji.APPLAUSE -> synthApplause()
      SoundEmoji.HEARTBEAT -> synthHeartbeat()
      SoundEmoji.SAD_TROMBONE -> synthSadTrombone()
      SoundEmoji.PARTY_HORN -> synthPartyHorn()
    }
  }

  private fun synthPop(): ShortArray {
    val count = (SAMPLE_RATE * 0.16).toInt()
    val out = ShortArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      val freq = 220.0 + 960.0 * exp(-t * 36.0)
      phase += 2.0 * PI * freq / SAMPLE_RATE
      val env = (1.0 - exp(-t * 320.0)) * exp(-t * 24.0)
      val click = if (t < 0.008) sin(2.0 * PI * 2200.0 * t) * 0.35 * exp(-t * 500.0) else 0.0
      out[i] = ((sin(phase) * env + click) * 0.85 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return out
  }

  private fun synthLaugh(): ShortArray {
    val duration = 0.72
    val count = (SAMPLE_RATE * duration).toInt()
    val out = ShortArray(count)
    val bursts = listOf(0.0 to 520.0, 0.14 to 560.0, 0.28 to 610.0, 0.42 to 540.0, 0.56 to 490.0)
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var sum = 0.0
      for ((start, baseFreq) in bursts) {
        val dt = t - start
        if (dt in 0.0..0.11) {
          val env = sin(PI * dt / 0.11) * exp(-dt * 6.0)
          val f = baseFreq + 120.0 * sin(2.0 * PI * 14.0 * dt)
          val voice = sin(2.0 * PI * f * dt) * 0.7 + sin(2.0 * PI * f * 2.0 * dt) * 0.3
          sum += voice * env
        }
      }
      out[i] = (sum * 0.72 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return out
  }

  private fun synthApplause(): ShortArray {
    val duration = 0.78
    val count = (SAMPLE_RATE * duration).toInt()
    val out = ShortArray(count)
    val rng = Random(42)
    val clapTimes = listOf(0.0, 0.09, 0.13, 0.21, 0.27, 0.34, 0.41, 0.46, 0.54, 0.62)
    val noise = DoubleArray(count) { rng.nextDouble(-1.0, 1.0) }
    var lp = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var env = 0.0
      for (ct in clapTimes) {
        val dt = t - ct
        if (dt >= 0.0 && dt < 0.085) {
          env += exp(-dt * 62.0) * (1.0 - exp(-dt * 600.0))
        }
      }
      // Gentle bandpass-like shaping for warm clap tone
      val raw = noise[i]
      lp += 0.22 * (raw - lp)
      val shaped = (raw - lp * 0.55)
      out[i] = (shaped * env.coerceAtMost(1.3) * 0.58 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return out
  }

  private fun synthHeartbeat(): ShortArray {
    val duration = 0.85
    val count = (SAMPLE_RATE * duration).toInt()
    val out = ShortArray(count)
    var phase1 = 0.0
    var phase2 = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      // Lub
      val f1 = 55.0 + 38.0 * exp(-t * 16.0)
      phase1 += 2.0 * PI * f1 / SAMPLE_RATE
      val lub = if (t < 0.26) sin(phase1) * (1.0 - exp(-t * 95.0)) * exp(-t * 15.0) else 0.0
      // Dub
      val dt = t - 0.27
      val f2 = 64.0 + 44.0 * exp(-dt.coerceAtLeast(0.0) * 19.0)
      if (dt >= 0.0) phase2 += 2.0 * PI * f2 / SAMPLE_RATE
      val dub = if (dt in 0.0..0.32) sin(phase2) * (1.0 - exp(-dt * 110.0)) * exp(-dt * 18.0) * 0.82 else 0.0

      out[i] = ((lub + dub) * 0.92 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return out
  }

  private fun synthSadTrombone(): ShortArray {
    val notes = listOf(
      Triple(0.0, 0.24, 293.66),  // D4
      Triple(0.25, 0.24, 277.18), // C#4
      Triple(0.50, 0.24, 261.63), // C4
      Triple(0.76, 0.56, 246.94)  // B3 downward slide
    )
    val duration = 1.38
    val count = (SAMPLE_RATE * duration).toInt()
    val out = ShortArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      var sample = 0.0
      for ((idx, note) in notes.withIndex()) {
        val (start, len, freq) = note
        val dt = t - start
        if (dt in 0.0..len) {
          val slideFreq = if (idx == 3) {
            freq * (1.0 - 0.09 * (dt / len)) + 4.5 * sin(2.0 * PI * 6.0 * dt)
          } else {
            freq
          }
          phase += 2.0 * PI * slideFreq / SAMPLE_RATE
          val attack = (1.0 - exp(-dt * 60.0))
          val decay = exp(-dt * (if (idx == 3) 2.2 else 4.5))
          val brass = sin(phase) * 0.55 + sin(phase * 2.0) * 0.30 + sin(phase * 3.0) * 0.15
          sample = brass * attack * decay
        }
      }
      out[i] = (sample * 0.72 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return out
  }

  private fun synthPartyHorn(): ShortArray {
    val duration = 0.65
    val count = (SAMPLE_RATE * duration).toInt()
    val out = ShortArray(count)
    val chord = listOf(523.25, 659.25, 783.99) // C5 major bright burst
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      val env = (1.0 - exp(-t * 95.0)) * exp(-t * 3.6)
      val glide = if (t < 0.08) 0.85 + 0.15 * (t / 0.08) else 1.0
      var sum = 0.0
      for (f in chord) {
        val vib = 1.0 + 0.012 * sin(2.0 * PI * 18.0 * t)
        val freq = f * glide * vib
        sum += (sin(2.0 * PI * freq * t) * 0.6 + sin(2.0 * PI * freq * 2.0 * t) * 0.28 + sin(2.0 * PI * freq * 3.0 * t) * 0.12)
      }
      out[i] = ((sum / chord.size) * env * 0.85 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return out
  }

  fun release() {
    runCatching {
      activeTrack?.stop()
      activeTrack?.release()
    }
    activeTrack = null
    runCatching { soundPool.release() }
  }

  companion object {
    private const val SAMPLE_RATE = 44_100
  }
}
