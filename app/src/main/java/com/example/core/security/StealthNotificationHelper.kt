package com.example.core.security

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.LruCache
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.domain.model.StealthNotificationConfig
import com.example.domain.model.VibrationPattern

/**
 * Builds and dispatches privacy-safe VaultChat notifications:
 * - High-importance heads-up message channel with sound, vibration & badge.
 * - Quiet ongoing Foreground Service channel for background relay/P2P reception.
 * - Strict deduplication by messageId so simultaneous P2P + Relay never notifies twice.
 * - Deep-link PendingIntent carrying EXTRA_OPEN_CHAT_ID (App Lock always gates first).
 */
object StealthNotificationHelper {

  const val EXTRA_OPEN_CHAT_ID = "vaultchat_open_chat_id"

  private const val MSG_CHANNEL_PREFIX = "vault_messages_high_"
  private const val SERVICE_CHANNEL_ID = "vault_service_quiet"
  private const val SERVICE_CHANNEL_NAME = "Background Sync"
  private const val STEALTH_PREVIEW_NOTIFICATION_ID = 7401
  const val SERVICE_NOTIFICATION_ID = 7400

  private val notifiedMessageIds = LruCache<String, Boolean>(500)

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

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

    // Quiet ongoing service channel
    if (manager.getNotificationChannel(SERVICE_CHANNEL_ID) == null) {
      val serviceChannel = NotificationChannel(
        SERVICE_CHANNEL_ID,
        SERVICE_CHANNEL_NAME,
        NotificationManager.IMPORTANCE_MIN
      ).apply {
        description = "Keeps encrypted messaging connected in the background"
        setShowBadge(false)
        enableVibration(false)
        enableLights(false)
        setSound(null, null)
      }
      manager.createNotificationChannel(serviceChannel)
    }

    // Default high-importance message channel (heads-up banner, sound, vibration, badge)
    ensureMessageChannel(manager, VibrationPattern.DEFAULT, silent = false)
  }

  private fun channelIdFor(pattern: VibrationPattern, silent: Boolean): String {
    return if (silent) {
      "${MSG_CHANNEL_PREFIX}silent"
    } else {
      "${MSG_CHANNEL_PREFIX}${pattern.name.lowercase()}"
    }
  }

  private fun ensureMessageChannel(
    manager: NotificationManager,
    pattern: VibrationPattern,
    silent: Boolean
  ): String {
    val id = channelIdFor(pattern, silent)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return id
    if (manager.getNotificationChannel(id) != null) return id

    val importance = if (silent) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH
    val label = when {
      silent -> "Silent Encrypted Messages"
      pattern == VibrationPattern.DEFAULT -> "Encrypted Messages"
      else -> "Encrypted Messages (${pattern.label})"
    }
    val channel = NotificationChannel(id, label, importance).apply {
      description = "Incoming encrypted message alerts"
      setShowBadge(true)
      enableLights(true)
      lockscreenVisibility = Notification.VISIBILITY_PRIVATE
      if (silent) {
        enableVibration(false)
        setSound(null, null)
      } else {
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_NOTIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
        setSound(soundUri, audioAttrs)
        if (pattern == VibrationPattern.SILENT) {
          enableVibration(false)
        } else {
          enableVibration(true)
          val timings = pattern.timings
          if (timings.isNotEmpty()) {
            vibrationPattern = timings
          }
        }
      }
    }
    manager.createNotificationChannel(channel)
    return id
  }

  fun buildServiceNotification(context: Context): Notification {
    ensureChannels(context)
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      SERVICE_NOTIFICATION_ID,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    return NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
      .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
      .setContentTitle("Encrypted sync active")
      .setContentText("Listening for incoming messages")
      .setPriority(NotificationCompat.PRIORITY_MIN)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setVisibility(NotificationCompat.VISIBILITY_SECRET)
      .setOngoing(true)
      .setShowWhen(false)
      .setSilent(true)
      .setContentIntent(pendingIntent)
      .build()
  }

  fun clearMessageDedupeCache() {
    notifiedMessageIds.evictAll()
  }

  fun showMessageNotification(
    context: Context,
    contactId: String,
    messageId: String,
    config: StealthNotificationConfig,
    vibrationPattern: VibrationPattern = VibrationPattern.DEFAULT,
    silent: Boolean = false
  ): Result<Unit> = runCatching {
    if (!hasNotificationPermission(context)) {
      return@runCatching
    }
    if (messageId.isNotBlank()) {
      synchronized(notifiedMessageIds) {
        if (notifiedMessageIds.get(messageId) == true) return@runCatching
        notifiedMessageIds.put(messageId, true)
      }
    }
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return@runCatching
    ensureChannels(context)
    val channelId = ensureMessageChannel(manager, vibrationPattern, silent)

    val cleanContact = contactId.trim().uppercase()
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      if (cleanContact.isNotBlank()) {
        putExtra(EXTRA_OPEN_CHAT_ID, cleanContact)
      }
    }
    val notifId = if (cleanContact.isNotBlank()) {
      7500 + (cleanContact.hashCode() and 0x0FFF)
    } else {
      STEALTH_PREVIEW_NOTIFICATION_ID
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      notifId,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    // Privacy-safe metadata-free copy: never reveals sender names, Vault IDs, or plaintext
    val title = if (config.enabled) config.displayText else "New encrypted message"
    val body = if (config.enabled) "New encrypted message" else "Tap to unlock and view"

    val builder = NotificationCompat.Builder(context, channelId)
      .setSmallIcon(android.R.drawable.stat_notify_chat)
      .setContentTitle(title)
      .setContentText(body)
      .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_MESSAGE)
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .setAutoCancel(true)
      .setNumber(1)
      .setSilent(silent)
      .setContentIntent(pendingIntent)

    if (!silent) {
      builder.setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS)
      if (vibrationPattern != VibrationPattern.SILENT && vibrationPattern.timings.isNotEmpty()) {
        builder.setVibrate(vibrationPattern.timings)
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) != PackageManager.PERMISSION_GRANTED
    ) {
      return@runCatching
    }
    try {
      NotificationManagerCompat.from(context).notify(notifId, builder.build())
    } catch (_: SecurityException) {
      // Permission revoked between check and notify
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
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: error("Notification service unavailable")
    ensureChannels(context)
    val channelId = ensureMessageChannel(manager, vibrationPattern, silent)
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      STEALTH_PREVIEW_NOTIFICATION_ID,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val title = config.displayText
    val body = if (isPreview) "All checks completed normally." else "New encrypted message"
    val notification = NotificationCompat.Builder(context, channelId)
      .setSmallIcon(android.R.drawable.stat_notify_chat)
      .setContentTitle(title)
      .setContentText(body)
      .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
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
      NotificationManagerCompat.from(context).notify(STEALTH_PREVIEW_NOTIFICATION_ID, notification)
      if (!silent && vibrationPattern != VibrationPattern.SILENT) {
        VaultHaptics.preview(context, vibrationPattern)
      }
    } catch (e: SecurityException) {
      throw IllegalStateException("Notification permission denied", e)
    }
  }
}
