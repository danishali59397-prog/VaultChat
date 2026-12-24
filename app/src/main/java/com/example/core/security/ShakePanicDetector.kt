package com.example.core.security

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Cross-device calibrated shake detector using SENSOR_DELAY_GAME (~20ms / 50Hz) with zero batching
 * latency, preferring TYPE_LINEAR_ACCELERATION with GRAVITY_EARTH-normalized accelerometer fallback
 * and nanosecond event.timestamp windowing.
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
  private var firstPeakAtNs = 0L
  private var lastPeakAtNs = 0L
  private var lastTriggerAtNs = 0L
  private var isRegistered = false

  fun start() {
    val sm = sensorManager ?: return
    val sensor = activeSensor ?: return
    if (isRegistered) return
    gravityInitialized = false
    firstPeakAtNs = 0L
    lastPeakAtNs = 0L
    isRegistered = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME, 0)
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
        val ax = ev.values[0]
        val ay = ev.values[1]
        val az = ev.values[2]
        val totalG = sqrt(ax * ax + ay * ay + az * az)
        val deltaFromEarthG = abs(totalG - SensorManager.GRAVITY_EARTH) / SensorManager.GRAVITY_EARTH
        if (!gravityInitialized) {
          gravity[0] = ax
          gravity[1] = ay
          gravity[2] = az
          gravityInitialized = true
          deltaFromEarthG
        } else {
          val alpha = 0.8f
          gravity[0] = alpha * gravity[0] + (1f - alpha) * ax
          gravity[1] = alpha * gravity[1] + (1f - alpha) * ay
          gravity[2] = alpha * gravity[2] + (1f - alpha) * az
          val lx = ax - gravity[0]
          val ly = ay - gravity[1]
          val lz = az - gravity[2]
          val linearG = sqrt(lx * lx + ly * ly + lz * lz) / SensorManager.GRAVITY_EARTH
          maxOf(linearG, deltaFromEarthG)
        }
      }
      else -> return
    }

    val eventNs = ev.timestamp
    if (lastTriggerAtNs > 0L && (eventNs - lastTriggerAtNs) in 0L until COOLDOWN_NS) {
      return
    }
    // Guard against sensor clock reset across devices
    if (eventNs < lastPeakAtNs || eventNs < firstPeakAtNs) {
      firstPeakAtNs = 0L
      lastPeakAtNs = 0L
    }

    val threshold = sensitivity.thresholdG

    // Time-based 2-hit window using event.timestamp (nanoseconds) so 20Hz and 100Hz phones behave identically.
    if (gForce >= threshold && (lastPeakAtNs == 0L || eventNs - lastPeakAtNs >= PEAK_DEBOUNCE_NS)) {
      lastPeakAtNs = eventNs
      if (firstPeakAtNs > 0L && (eventNs - firstPeakAtNs) <= DOUBLE_SHAKE_WINDOW_NS) {
        fireShake(eventNs)
      } else {
        firstPeakAtNs = eventNs
      }
    } else if (firstPeakAtNs > 0L && (eventNs - firstPeakAtNs) > DOUBLE_SHAKE_WINDOW_NS) {
      firstPeakAtNs = 0L
    }
  }

  private fun fireShake(eventNs: Long) {
    lastTriggerAtNs = eventNs
    firstPeakAtNs = 0L
    lastPeakAtNs = 0L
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
    // 600ms rolling window for 2 distinct peak hits, 90ms debounce per swing, 1000ms cooldown
    private const val DOUBLE_SHAKE_WINDOW_NS = 600_000_000L
    private const val PEAK_DEBOUNCE_NS = 90_000_000L
    private const val COOLDOWN_NS = 1_000_000_000L
  }
}
