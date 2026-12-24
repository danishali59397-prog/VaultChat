package com.example.core.security

import android.content.Context
import android.content.SharedPreferences

enum class ShakeSensitivity(
  val id: String,
  val label: String,
  val thresholdG: Float
) {
  LIGHT("light", "Light", 0.85f),
  MEDIUM("medium", "Medium", 1.10f),
  HARD("hard", "Hard", 1.45f);

  companion object {
    fun fromId(id: String?): ShakeSensitivity =
      entries.firstOrNull { it.id == id } ?: MEDIUM
  }
}

data class LockGateSnapshot(
  val appLockEnabled: Boolean = true,
  val calculatorDisguiseEnabled: Boolean = false,
  val selectedDisguiseModeId: String = "vaultchat",
  val lockOnBackground: Boolean = true,
  val shakeLockEnabled: Boolean = false,
  val shakeSensitivity: ShakeSensitivity = ShakeSensitivity.MEDIUM,
  val hasVaultPin: Boolean = false,
  val panicWipeEnabled: Boolean = false,
  val biometricEnabled: Boolean = false,
  val themePresetId: String = "obsidian_glass",
  val bubbleAccentId: String = "cyan"
) {
  val isDisguiseActive: Boolean
    get() = calculatorDisguiseEnabled || selectedDisguiseModeId != "vaultchat"

  val mustStartLocked: Boolean
    get() = appLockEnabled || isDisguiseActive
}

/**
 * Synchronous SharedPreferences mirror of lightweight lock, stealth, and theme flags.
 * Cached in memory and written with commit() for critical gate keys so cold launch,
 * activity-alias disguise switches, and background resume always fail closed on Frame 0.
 */
object LockGatePrefs {
  private const val PREFS_NAME = "vaultchat_lock_gate"
  private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
  private const val KEY_CALCULATOR_DISGUISE = "calculator_disguise_enabled"
  private const val KEY_SELECTED_DISGUISE_MODE = "selected_disguise_mode"
  private const val KEY_LOCK_ON_BG = "lock_on_background"
  private const val KEY_SHAKE_LOCK_ENABLED = "shake_lock_enabled"
  private const val KEY_SHAKE_SENSITIVITY = "shake_sensitivity"
  private const val KEY_HAS_VAULT_PIN = "has_vault_pin"
  private const val KEY_PANIC_WIPE_ENABLED = "panic_wipe_enabled"
  private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
  private const val KEY_THEME_PRESET_ID = "theme_preset_id"
  private const val KEY_BUBBLE_ACCENT_ID = "bubble_accent_id"
  private const val KEY_CANONICAL_VAULT_ID = "canonical_vault_id"
  private const val KEY_HAS_SEEN_WELCOME_GUIDE = "has_seen_welcome_guide"

  @Volatile
  private var cachedSnapshot: LockGateSnapshot? = null

  private fun prefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun read(context: Context): LockGateSnapshot {
    cachedSnapshot?.let { return it }
    val p = prefs(context)
    val calcFlag = p.getBoolean(KEY_CALCULATOR_DISGUISE, false)
    val rawMode = p.getString(KEY_SELECTED_DISGUISE_MODE, null)
    val resolvedMode = when {
      !rawMode.isNullOrBlank() -> rawMode
      calcFlag -> "calculator"
      else -> "vaultchat"
    }
    return LockGateSnapshot(
      appLockEnabled = p.getBoolean(KEY_APP_LOCK_ENABLED, true),
      calculatorDisguiseEnabled = calcFlag,
      selectedDisguiseModeId = resolvedMode,
      lockOnBackground = p.getBoolean(KEY_LOCK_ON_BG, true),
      shakeLockEnabled = p.getBoolean(KEY_SHAKE_LOCK_ENABLED, false),
      shakeSensitivity = ShakeSensitivity.fromId(p.getString(KEY_SHAKE_SENSITIVITY, null)),
      hasVaultPin = p.getBoolean(KEY_HAS_VAULT_PIN, false),
      panicWipeEnabled = p.getBoolean(KEY_PANIC_WIPE_ENABLED, false),
      biometricEnabled = p.getBoolean(KEY_BIOMETRIC_ENABLED, false),
      themePresetId = p.getString(KEY_THEME_PRESET_ID, null).takeUnless { it.isNullOrBlank() } ?: "obsidian_glass",
      bubbleAccentId = p.getString(KEY_BUBBLE_ACCENT_ID, null).takeUnless { it.isNullOrBlank() } ?: "cyan"
    ).also { cachedSnapshot = it }
  }

  private fun updateCache(transform: (LockGateSnapshot) -> LockGateSnapshot) {
    cachedSnapshot?.let { cachedSnapshot = transform(it) }
  }

  fun setAppLockEnabled(context: Context, enabled: Boolean) {
    updateCache { it.copy(appLockEnabled = enabled) }
    prefs(context).edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).commit()
  }

  fun setCalculatorDisguiseEnabled(context: Context, enabled: Boolean) {
    updateCache { it.copy(calculatorDisguiseEnabled = enabled) }
    prefs(context).edit().putBoolean(KEY_CALCULATOR_DISGUISE, enabled).commit()
  }

  fun setSelectedDisguiseModeId(context: Context, modeId: String) {
    updateCache { it.copy(selectedDisguiseModeId = modeId) }
    prefs(context).edit().putString(KEY_SELECTED_DISGUISE_MODE, modeId).commit()
  }

  fun setLockOnBackground(context: Context, enabled: Boolean) {
    updateCache { it.copy(lockOnBackground = enabled) }
    prefs(context).edit().putBoolean(KEY_LOCK_ON_BG, enabled).commit()
  }

  fun setShakeLockEnabled(context: Context, enabled: Boolean) {
    updateCache { it.copy(shakeLockEnabled = enabled) }
    prefs(context).edit().putBoolean(KEY_SHAKE_LOCK_ENABLED, enabled).apply()
  }

  fun setShakeSensitivity(context: Context, sensitivity: ShakeSensitivity) {
    updateCache { it.copy(shakeSensitivity = sensitivity) }
    prefs(context).edit().putString(KEY_SHAKE_SENSITIVITY, sensitivity.id).apply()
  }

  fun setHasVaultPin(context: Context, hasPin: Boolean) {
    updateCache { it.copy(hasVaultPin = hasPin) }
    prefs(context).edit().putBoolean(KEY_HAS_VAULT_PIN, hasPin).commit()
  }

  fun setPanicWipeEnabled(context: Context, enabled: Boolean) {
    updateCache { it.copy(panicWipeEnabled = enabled) }
    prefs(context).edit().putBoolean(KEY_PANIC_WIPE_ENABLED, enabled).commit()
  }

  fun setBiometricEnabled(context: Context, enabled: Boolean) {
    updateCache { it.copy(biometricEnabled = enabled) }
    prefs(context).edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).commit()
  }

  fun setThemePresetId(context: Context, presetId: String) {
    updateCache { it.copy(themePresetId = presetId) }
    prefs(context).edit().putString(KEY_THEME_PRESET_ID, presetId).apply()
  }

  fun setBubbleAccentId(context: Context, accentId: String) {
    updateCache { it.copy(bubbleAccentId = accentId) }
    prefs(context).edit().putString(KEY_BUBBLE_ACCENT_ID, accentId).apply()
  }

  fun getCanonicalVaultId(context: Context): String =
    prefs(context).getString(KEY_CANONICAL_VAULT_ID, null)?.trim()?.uppercase().orEmpty()

  fun setCanonicalVaultId(context: Context, vaultId: String) {
    val clean = vaultId.trim().uppercase()
    if (clean.isNotBlank()) {
      prefs(context).edit().putString(KEY_CANONICAL_VAULT_ID, clean).commit()
    } else {
      prefs(context).edit().remove(KEY_CANONICAL_VAULT_ID).commit()
    }
  }

  fun hasSeenWelcomeGuide(context: Context): Boolean =
    prefs(context).getBoolean(KEY_HAS_SEEN_WELCOME_GUIDE, false)

  fun setHasSeenWelcomeGuide(context: Context, seen: Boolean) {
    prefs(context).edit().putBoolean(KEY_HAS_SEEN_WELCOME_GUIDE, seen).apply()
  }

  fun syncAll(
    context: Context,
    appLockEnabled: Boolean,
    calculatorDisguiseEnabled: Boolean,
    selectedDisguiseModeId: String,
    lockOnBackground: Boolean,
    shakeLockEnabled: Boolean,
    shakeSensitivity: ShakeSensitivity,
    hasVaultPin: Boolean,
    panicWipeEnabled: Boolean,
    biometricEnabled: Boolean,
    themePresetId: String,
    bubbleAccentId: String
  ) {
    cachedSnapshot = LockGateSnapshot(
      appLockEnabled = appLockEnabled,
      calculatorDisguiseEnabled = calculatorDisguiseEnabled,
      selectedDisguiseModeId = selectedDisguiseModeId,
      lockOnBackground = lockOnBackground,
      shakeLockEnabled = shakeLockEnabled,
      shakeSensitivity = shakeSensitivity,
      hasVaultPin = hasVaultPin,
      panicWipeEnabled = panicWipeEnabled,
      biometricEnabled = biometricEnabled,
      themePresetId = themePresetId,
      bubbleAccentId = bubbleAccentId
    )
    prefs(context).edit()
      .putBoolean(KEY_APP_LOCK_ENABLED, appLockEnabled)
      .putBoolean(KEY_CALCULATOR_DISGUISE, calculatorDisguiseEnabled)
      .putString(KEY_SELECTED_DISGUISE_MODE, selectedDisguiseModeId)
      .putBoolean(KEY_LOCK_ON_BG, lockOnBackground)
      .putBoolean(KEY_SHAKE_LOCK_ENABLED, shakeLockEnabled)
      .putString(KEY_SHAKE_SENSITIVITY, shakeSensitivity.id)
      .putBoolean(KEY_HAS_VAULT_PIN, hasVaultPin)
      .putBoolean(KEY_PANIC_WIPE_ENABLED, panicWipeEnabled)
      .putBoolean(KEY_BIOMETRIC_ENABLED, biometricEnabled)
      .putString(KEY_THEME_PRESET_ID, themePresetId)
      .putString(KEY_BUBBLE_ACCENT_ID, bubbleAccentId)
      .commit()
  }
}
