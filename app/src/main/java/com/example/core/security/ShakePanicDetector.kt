package com.example.core.security

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.sqrt

/**
 * Global activity-level shake detector for instant panic-lock from any screen.
 * Prefers TYPE_LINEAR_ACCELERATION (gravity-free) with a high-pass gravity-filtered
 * TYPE_ACCELEROMETER fallback, sampled at SENSOR_DELAY_GAME only while unlocked in foreground.
 */
class ShakePanicDetector(
  context: Context,
  initialSensitivity: ShakeSensitivity = ShakeSensitivity.MEDIUM,
  private val onShakeDetected: () -> Unit
) : SensorEventListener {

  private val appContext = context.applicationContext
  private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val linearAccelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
  private val fallbackAccelSensor = if (linearAccelSensor == null) {
    sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
  } else null
  private val activeSensor = linearAccelSensor ?: fallbackAccelSensor

  @Volatile
  var sensitivity: ShakeSensitivity = initialSensitivity

  private val gravity = FloatArray(3)
  private var gravityInitialized = false
  private var firstPeakAtMs = 0L
  private var lastPeakAtMs = 0L
  private var lastTriggerAtMs = 0L
  private var isRegistered = false

  fun start() {
    val sm = sensorManager ?: return
    val sensor = activeSensor ?: return
    if (isRegistered) return
    gravityInitialized = false
    firstPeakAtMs = 0L
    lastPeakAtMs = 0L
    isRegistered = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
  }

  fun stop() {
    val sm = sensorManager ?: return
    if (!isRegistered) return
    runCatching { sm.unregisterListener(this) }
    isRegistered = false
  }

  override fun onSensorChanged(event: SensorEvent?) {
    val ev = event ?: return
    val gForce = when (ev.sensor.type) {
      Sensor.TYPE_LINEAR_ACCELERATION -> {
        val lx = ev.values[0]
        val ly = ev.values[1]
        val lz = ev.values[2]
        sqrt(lx * lx + ly * ly + lz * lz) / SensorManager.GRAVITY_EARTH
      }
      Sensor.TYPE_ACCELEROMETER -> {
        if (!gravityInitialized) {
          gravity[0] = ev.values[0]
          gravity[1] = ev.values[1]
          gravity[2] = ev.values[2]
          gravityInitialized = true
          return
        }
        val alpha = 0.8f
        gravity[0] = alpha * gravity[0] + (1f - alpha) * ev.values[0]
        gravity[1] = alpha * gravity[1] + (1f - alpha) * ev.values[1]
        gravity[2] = alpha * gravity[2] + (1f - alpha) * ev.values[2]
        val lx = ev.values[0] - gravity[0]
        val ly = ev.values[1] - gravity[1]
        val lz = ev.values[2] - gravity[2]
        sqrt(lx * lx + ly * ly + lz * lz) / SensorManager.GRAVITY_EARTH
      }
      else -> return
    }

    val now = SystemClock.elapsedRealtime()
    if (now - lastTriggerAtMs < COOLDOWN_MS) return

    val threshold = sensitivity.thresholdG
    val crispFlickThreshold = threshold + 0.7f

    // Trigger immediately on 1 crisp flick above threshold + 0.7g
    if (gForce >= crispFlickThreshold) {
      fireShake(now)
      return
    }

    // Or trigger on 2 quick shakes within 500ms above threshold
    if (gForce >= threshold && now - lastPeakAtMs >= PEAK_DEBOUNCE_MS) {
      lastPeakAtMs = now
      if (firstPeakAtMs > 0L && now - firstPeakAtMs <= DOUBLE_SHAKE_WINDOW_MS) {
        fireShake(now)
      } else {
        firstPeakAtMs = now
      }
    } else if (firstPeakAtMs > 0L && now - firstPeakAtMs > DOUBLE_SHAKE_WINDOW_MS) {
      firstPeakAtMs = 0L
    }
  }

  private fun fireShake(nowMs: Long) {
    lastTriggerAtMs = nowMs
    firstPeakAtMs = 0L
    lastPeakAtMs = 0L
    triggerSubtleHaptic()
    onShakeDetected()
  }

  private fun triggerSubtleHaptic() {
    runCatching {
      val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      } ?: return@runCatching
      if (!vibrator.hasVibrator()) return@runCatching
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(32L, VibrationEffect.DEFAULT_AMPLITUDE))
      } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(32L)
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  companion object {
    private const val DOUBLE_SHAKE_WINDOW_MS = 500L
    private const val PEAK_DEBOUNCE_MS = 85L
    private const val COOLDOWN_MS = 1_500L
  }
}
