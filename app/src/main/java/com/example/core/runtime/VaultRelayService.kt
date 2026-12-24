package com.example.core.runtime

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.core.security.StealthNotificationHelper

/**
 * Lightweight Foreground Service keeping VaultChat's Application-scoped Firebase RTDB relay
 * listener and active WebRTC DataChannel alive during app switches and screen-off periods.
 */
class VaultRelayService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    val fgOk = startQuietForeground()
    VaultTransportHub.get(applicationContext).ensureStarted()
    if (!fgOk) {
      stopSelf()
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopSelf()
      return START_NOT_STICKY
    }
    val fgOk = startQuietForeground()
    VaultTransportHub.get(applicationContext).ensureStarted()
    if (!fgOk) {
      stopSelf()
      return START_NOT_STICKY
    }
    return START_STICKY
  }

  private fun startQuietForeground(): Boolean {
    return runCatching {
      val notification = StealthNotificationHelper.buildServiceNotification(this)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
        } else {
          0
        }
        ServiceCompat.startForeground(
          this,
          StealthNotificationHelper.SERVICE_NOTIFICATION_ID,
          notification,
          type
        )
      } else {
        startForeground(StealthNotificationHelper.SERVICE_NOTIFICATION_ID, notification)
      }
      true
    }.getOrElse { false }
  }

  companion object {
    private const val ACTION_STOP = "com.example.vaultchat.STOP_RELAY_SERVICE"

    fun startSafely(context: Context) {
      if (!StealthNotificationHelper.hasNotificationPermission(context) &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
      ) {
        // Still attempt starting if allowed; Android handles quiet FGS without crashing on most APIs,
        // and we catch BackgroundServiceStartNotAllowedException defensively.
      }
      runCatching {
        val intent = Intent(context.applicationContext, VaultRelayService::class.java)
        ContextCompat.startForegroundService(context.applicationContext, intent)
      }
    }

    fun stopSafely(context: Context) {
      runCatching {
        context.applicationContext.stopService(
          Intent(context.applicationContext, VaultRelayService::class.java)
        )
      }
    }
  }
}
