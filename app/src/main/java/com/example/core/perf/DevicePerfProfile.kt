package com.example.core.perf

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Runtime hardware profile allowing VaultChat to stay buttery-smooth on budget Android phones
 * with under 4GB RAM / 64GB storage (API 24+).
 */
@Immutable
data class DevicePerfProfile(
  val isLowRamDevice: Boolean = false,
  val totalRamMb: Int = 4096,
  val bitmapCacheMaxBytes: Int = 8 * 1024 * 1024,
  val maxThumbnailPx: Int = 512,
  val enableRichShadowsAndGradients: Boolean = true
) {
  companion object {
    fun detect(context: Context): DevicePerfProfile {
      val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      val memInfo = ActivityManager.MemoryInfo()
      val totalMb = runCatching {
        am?.getMemoryInfo(memInfo)
        (memInfo.totalMem / (1024L * 1024L)).toInt()
      }.getOrDefault(4096)

      val lowRamFlag = am?.isLowRamDevice == true
      val lowHeap = (am?.memoryClass ?: 256) <= 192
      val sub2_5Gb = totalMb in 1..2650
      val sub4Gb = totalMb in 1..3800
      val isLow = lowRamFlag || lowHeap || sub4Gb

      return DevicePerfProfile(
        isLowRamDevice = isLow,
        totalRamMb = totalMb,
        // Cap in-memory decrypted bitmap LRU tightly: 2.5 MB on 2GB phones, 3 MB on <4GB, 8 MB otherwise
        bitmapCacheMaxBytes = when {
          sub2_5Gb -> (2.5 * 1024 * 1024).toInt()
          isLow -> 3 * 1024 * 1024
          else -> 8 * 1024 * 1024
        },
        // Aggressive thumbnail downsampling keeps decode latency & GC pauses minimal
        maxThumbnailPx = when {
          sub2_5Gb -> 320
          isLow -> 384
          else -> 576
        },
        enableRichShadowsAndGradients = !isLow
      )
    }
  }
}

val LocalDevicePerf = staticCompositionLocalOf { DevicePerfProfile() }
