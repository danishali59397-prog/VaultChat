package com.example.core.security

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.domain.model.AppDisguiseMode

/**
 * Safely switches the active launcher `activity-alias` via PackageManager.
 * Uses `DONT_KILL_APP` to minimize disruption; Android launchers may still refresh
 * the home shortcut within ~1 second.
 */
object AppDisguiseManager {

  fun applyDisguiseMode(context: Context, mode: AppDisguiseMode): Result<Unit> = runCatching {
    val pm = context.packageManager
    val pkg = context.packageName
    // Enable the target alias first so there is never zero launcher entry points
    val targetComponent = ComponentName(pkg, mode.aliasClassName)
    if (pm.getComponentEnabledSetting(targetComponent) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
      pm.setComponentEnabledSetting(
        targetComponent,
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        PackageManager.DONT_KILL_APP
      )
    }
    AppDisguiseMode.entries
      .filter { it != mode }
      .forEach { other ->
        val otherComponent = ComponentName(pkg, other.aliasClassName)
        if (pm.getComponentEnabledSetting(otherComponent) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
          pm.setComponentEnabledSetting(
            otherComponent,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
          )
        }
      }
  }
}
