package com.example.core.security

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.domain.model.StealthNotificationConfig
import com.example.domain.model.VibrationPattern

/**
 * Builds and dispatches neutral stealth notifications that never reveal VaultChat,
 * sender names, Vault IDs, or message previews.
 */
object StealthNotificationHelper {

  private const val CHANNEL_ID = "system_sync_stealth"
  private const val CHANNEL_NAME = "System Sync"
  private const val STEALTH_NOTIFICATION_ID = 7401

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      val existing = manager.getNotificationChannel(CHANNEL_ID)
      if (existing == null) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          CHANNEL_NAME,
          NotificationManager.IMPORTANCE_LOW
        ).apply {
          description = "Background maintenance notifications"
          setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
      }
    }
  }

  fun showStealthNotification(
    context: Context,
    config: StealthNotificationConfig,
    isPreview: Boolean = false,
    vibrationPattern: VibrationPattern = VibrationPattern.DEFAULT,
    silent: Boolean = false
  ): Result<Unit> = runCatching {
    if (!hasNotificationPermission(context)) {
      error("Notification permission required")
    }
    ensureChannel(context)
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      0,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val title = config.displayText
    val body = if (isPreview) "All checks completed normally." else "Status updated."
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
      .setContentTitle(title)
      .setContentText(body)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .setSilent(silent)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) != PackageManager.PERMISSION_GRANTED
    ) {
      error("Notification permission required")
    }
    try {
      NotificationManagerCompat.from(context).notify(STEALTH_NOTIFICATION_ID, notification)
      if (!silent && vibrationPattern != VibrationPattern.SILENT) {
        VaultHaptics.preview(context, vibrationPattern)
      }
    } catch (e: SecurityException) {
      throw IllegalStateException("Notification permission denied", e)
    }
  }
}
