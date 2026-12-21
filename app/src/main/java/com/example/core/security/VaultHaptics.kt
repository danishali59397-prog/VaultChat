package com.example.core.security

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.domain.model.VibrationPattern

/**
 * Lightweight, crash-safe haptic helper for previewing and triggering per-contact vibration patterns.
 * Uses only the normal `VIBRATE` manifest permission.
 */
object VaultHaptics {

  fun preview(context: Context, pattern: VibrationPattern) {
    if (pattern == VibrationPattern.SILENT || pattern.timings.isEmpty()) return
    runCatching {
      val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator ?: return
      } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
      }
      if (!vibrator.hasVibrator()) return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createWaveform(pattern.timings, -1))
      } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(pattern.timings, -1)
      }
    }
  }
}
