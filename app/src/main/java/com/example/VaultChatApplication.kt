package com.example

import android.app.Application
import com.example.core.runtime.VaultTransportHub
import com.example.core.security.StealthNotificationHelper

/**
 * Custom Application ensuring notification channels and the Application-scoped
 * P2P/Relay transport singleton exist from cold start.
 */
class VaultChatApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    StealthNotificationHelper.ensureChannels(this)
    VaultTransportHub.get(this).ensureStarted()
  }
}
