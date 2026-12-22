package com.example.core.security

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt

/**
 * Lightweight, low-battery accelerometer shake detector for instant panic-lock.
 * Registers ONLY while VaultChat is unlocked and the user enables Shake-to-Panic Lock.
 */
class ShakePanicDetector(
  context: Context,
  private val onShakeDetected: () -> Unit
) : SensorEventListener {

  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  private var lastShakeAtMs = 0L
  private var filteredG = 1.0f
  private var isRegistered = false

  fun start() {
    if (isRegistered || accelerometer == null || sensorManager == null) return
    filteredG = 1.0f
    isRegistered = sensorManager.registerListener(
      this,
      accelerometer,
      SensorManager.SENSOR_DELAY_UI
    )
  }

  fun stop() {
    val sm = sensorManager ?: return
    if (!isRegistered) return
    runCatching { sm.unregisterListener(this) }
    isRegistered = false
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
    val ax = event.values[0] / SensorManager.GRAVITY_EARTH
    val ay = event.values[1] / SensorManager.GRAVITY_EARTH
    val az = event.values[2] / SensorManager.GRAVITY_EARTH
    val totalG = sqrt(ax * ax + ay * ay + az * az)
    val delta = totalG - filteredG
    filteredG = filteredG * 0.8f + totalG * 0.2f

    // Require a firm deliberate shake (> ~2.7g sudden impulse) to avoid pocket false positives
    if (totalG > 2.75f && delta > 1.35f) {
      val now = SystemClock.elapsedRealtime()
      if (now - lastShakeAtMs > COOLDOWN_MS) {
        lastShakeAtMs = now
        onShakeDetected()
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  companion object {
    private const val COOLDOWN_MS = 1_400L
  }
}
