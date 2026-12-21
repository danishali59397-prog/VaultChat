package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.crypto.CryptoEngine
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.TransportMode
import com.example.ui.theme.BubbleAccentPreset
import com.example.ui.theme.VaultThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore by preferencesDataStore(name = "vaultchat_prefs")

data class VaultSecuritySettings(
  val vaultId: String = "",
  val hasVaultPin: Boolean = false,
  val hasDuressPin: Boolean = false,
  val hasChatVaultPin: Boolean = false,
  val defaultTimer: AutoDestructTimer = AutoDestructTimer.TWENTY_FOUR_HOURS,
  val transportMode: TransportMode = TransportMode.DIRECT_P2P,
  val autoLockOnBackground: Boolean = true,
  val isDuressDummyMode: Boolean = false,
  val silentSoundEmojis: Boolean = false,
  val themePreset: VaultThemePreset = VaultThemePreset.OBSIDIAN_GLASS,
  val bubbleAccent: BubbleAccentPreset = BubbleAccentPreset.CYAN,
  val statusPrivacyMode: StatusPrivacyMode = StatusPrivacyMode.ONLY_MY_CONTACTS,
  val statusExcludedIds: Set<String> = emptySet(),
  val statusIncludedIds: Set<String> = emptySet()
)

enum class PinCheckResult {
  UNLOCKED,
  DURESS_WIPE,
  INVALID
}

class VaultPreferences(
  private val context: Context,
  private val cryptoEngine: CryptoEngine
) {

  private object Keys {
    val VAULT_ID = stringPreferencesKey("vault_id")
    val PIN_SALT = stringPreferencesKey("pin_salt")
    val PIN_HASH = stringPreferencesKey("pin_hash")
    val DURESS_SALT = stringPreferencesKey("duress_salt")
    val DURESS_HASH = stringPreferencesKey("duress_hash")
    val CHAT_VAULT_SALT = stringPreferencesKey("chat_vault_salt")
    val CHAT_VAULT_HASH = stringPreferencesKey("chat_vault_hash")
    val DEFAULT_TIMER_SEC = longPreferencesKey("default_timer_sec")
    val TRANSPORT_MODE = stringPreferencesKey("transport_mode")
    val AUTO_LOCK_BG = booleanPreferencesKey("auto_lock_bg")
    val DURESS_DUMMY_MODE = booleanPreferencesKey("duress_dummy_mode")
    val SILENT_SOUND_EMOJIS = booleanPreferencesKey("silent_sound_emojis")
    val THEME_PRESET = stringPreferencesKey("theme_preset")
    val BUBBLE_ACCENT = stringPreferencesKey("bubble_accent")
    val STATUS_PRIVACY_MODE = stringPreferencesKey("status_privacy_mode")
    val STATUS_EXCLUDED_IDS = stringSetPreferencesKey("status_excluded_ids")
    val STATUS_INCLUDED_IDS = stringSetPreferencesKey("status_included_ids")
  }

  val settingsFlow: Flow<VaultSecuritySettings> = context.vaultDataStore.data.map { prefs ->
    VaultSecuritySettings(
      vaultId = prefs[Keys.VAULT_ID].orEmpty(),
      hasVaultPin = !prefs[Keys.PIN_HASH].isNullOrBlank(),
      hasDuressPin = !prefs[Keys.DURESS_HASH].isNullOrBlank(),
      hasChatVaultPin = !prefs[Keys.CHAT_VAULT_HASH].isNullOrBlank(),
      defaultTimer = AutoDestructTimer.fromSeconds(
        prefs[Keys.DEFAULT_TIMER_SEC] ?: AutoDestructTimer.TWENTY_FOUR_HOURS.seconds
      ),
      transportMode = TransportMode.fromName(
        prefs[Keys.TRANSPORT_MODE] ?: TransportMode.DIRECT_P2P.name
      ),
      autoLockOnBackground = prefs[Keys.AUTO_LOCK_BG] ?: true,
      isDuressDummyMode = prefs[Keys.DURESS_DUMMY_MODE] ?: false,
      silentSoundEmojis = prefs[Keys.SILENT_SOUND_EMOJIS] ?: false,
      themePreset = VaultThemePreset.fromId(prefs[Keys.THEME_PRESET]),
      bubbleAccent = BubbleAccentPreset.fromId(prefs[Keys.BUBBLE_ACCENT]),
      statusPrivacyMode = StatusPrivacyMode.fromId(prefs[Keys.STATUS_PRIVACY_MODE]),
      statusExcludedIds = prefs[Keys.STATUS_EXCLUDED_IDS] ?: emptySet(),
      statusIncludedIds = prefs[Keys.STATUS_INCLUDED_IDS] ?: emptySet()
    )
  }

  suspend fun ensureVaultIdentity(): String {
    val existing = context.vaultDataStore.data.first()[Keys.VAULT_ID]
    if (!existing.isNullOrBlank()) return existing
    val fresh = cryptoEngine.generateVaultId()
    context.vaultDataStore.edit { it[Keys.VAULT_ID] = fresh }
    return fresh
  }

  suspend fun setVaultPin(pin: String): Boolean {
    if (pin.length != 4 || !pin.all(Char::isDigit)) return false
    val prefs = context.vaultDataStore.data.first()
    val duressSalt = prefs[Keys.DURESS_SALT].orEmpty()
    val duressHash = prefs[Keys.DURESS_HASH].orEmpty()
    if (duressHash.isNotBlank() && cryptoEngine.verifyPin(pin, duressSalt, duressHash)) {
      return false
    }
    val salt = cryptoEngine.generateSalt()
    val hash = cryptoEngine.hashPin(pin, salt)
    context.vaultDataStore.edit {
      it[Keys.PIN_SALT] = cryptoEngine.encodeB64(salt)
      it[Keys.PIN_HASH] = cryptoEngine.encodeB64(hash)
      it[Keys.DURESS_DUMMY_MODE] = false
    }
    return true
  }

  suspend fun setDuressPin(duressPin: String): Boolean {
    if (duressPin.length != 4 || !duressPin.all(Char::isDigit)) return false
    val prefs = context.vaultDataStore.data.first()
    val pinSalt = prefs[Keys.PIN_SALT].orEmpty()
    val pinHash = prefs[Keys.PIN_HASH].orEmpty()
    if (pinHash.isNotBlank() && cryptoEngine.verifyPin(duressPin, pinSalt, pinHash)) {
      return false
    }
    val salt = cryptoEngine.generateSalt()
    val hash = cryptoEngine.hashPin(duressPin, salt)
    context.vaultDataStore.edit {
      it[Keys.DURESS_SALT] = cryptoEngine.encodeB64(salt)
      it[Keys.DURESS_HASH] = cryptoEngine.encodeB64(hash)
    }
    return true
  }

  suspend fun clearDuressPin() {
    context.vaultDataStore.edit {
      it.remove(Keys.DURESS_SALT)
      it.remove(Keys.DURESS_HASH)
    }
  }

  suspend fun setChatVaultPin(pin: String): Boolean {
    if (pin.length != 4 || !pin.all(Char::isDigit)) return false
    val salt = cryptoEngine.generateSalt()
    val hash = cryptoEngine.hashPin(pin, salt)
    context.vaultDataStore.edit {
      it[Keys.CHAT_VAULT_SALT] = cryptoEngine.encodeB64(salt)
      it[Keys.CHAT_VAULT_HASH] = cryptoEngine.encodeB64(hash)
    }
    return true
  }

  suspend fun verifyChatVaultPin(inputPin: String): Boolean {
    val prefs = context.vaultDataStore.data.first()
    val salt = prefs[Keys.CHAT_VAULT_SALT].orEmpty()
    val hash = prefs[Keys.CHAT_VAULT_HASH].orEmpty()
    if (salt.isBlank() || hash.isBlank()) return false
    return cryptoEngine.verifyPin(inputPin, salt, hash)
  }

  suspend fun checkPin(inputPin: String): PinCheckResult {
    val prefs = context.vaultDataStore.data.first()
    val duressSalt = prefs[Keys.DURESS_SALT].orEmpty()
    val duressHash = prefs[Keys.DURESS_HASH].orEmpty()
    if (duressHash.isNotBlank() && cryptoEngine.verifyPin(inputPin, duressSalt, duressHash)) {
      return PinCheckResult.DURESS_WIPE
    }
    val pinSalt = prefs[Keys.PIN_SALT].orEmpty()
    val pinHash = prefs[Keys.PIN_HASH].orEmpty()
    if (pinHash.isNotBlank() && cryptoEngine.verifyPin(inputPin, pinSalt, pinHash)) {
      return PinCheckResult.UNLOCKED
    }
    return PinCheckResult.INVALID
  }

  suspend fun setDefaultTimer(timer: AutoDestructTimer) {
    context.vaultDataStore.edit { it[Keys.DEFAULT_TIMER_SEC] = timer.seconds }
  }

  suspend fun setTransportMode(mode: TransportMode) {
    context.vaultDataStore.edit { it[Keys.TRANSPORT_MODE] = mode.name }
  }

  suspend fun setAutoLockOnBackground(enabled: Boolean) {
    context.vaultDataStore.edit { it[Keys.AUTO_LOCK_BG] = enabled }
  }

  suspend fun setSilentSoundEmojis(silent: Boolean) {
    context.vaultDataStore.edit { it[Keys.SILENT_SOUND_EMOJIS] = silent }
  }

  suspend fun setThemePreset(preset: VaultThemePreset) {
    context.vaultDataStore.edit { it[Keys.THEME_PRESET] = preset.id }
  }

  suspend fun setBubbleAccent(accent: BubbleAccentPreset) {
    context.vaultDataStore.edit { it[Keys.BUBBLE_ACCENT] = accent.id }
  }

  suspend fun setStatusPrivacyConfig(
    mode: StatusPrivacyMode,
    excludedIds: Set<String>,
    includedIds: Set<String>
  ) {
    context.vaultDataStore.edit {
      it[Keys.STATUS_PRIVACY_MODE] = mode.id
      it[Keys.STATUS_EXCLUDED_IDS] = excludedIds
      it[Keys.STATUS_INCLUDED_IDS] = includedIds
    }
  }

  suspend fun enterDuressDummyMode() {
    val newId = cryptoEngine.generateVaultId()
    context.vaultDataStore.edit {
      it[Keys.VAULT_ID] = newId
      it[Keys.DURESS_DUMMY_MODE] = true
      it.remove(Keys.CHAT_VAULT_SALT)
      it.remove(Keys.CHAT_VAULT_HASH)
      it.remove(Keys.STATUS_PRIVACY_MODE)
      it.remove(Keys.STATUS_EXCLUDED_IDS)
      it.remove(Keys.STATUS_INCLUDED_IDS)
    }
  }

  suspend fun resetAfterManualWipe() {
    val newId = cryptoEngine.generateVaultId()
    context.vaultDataStore.edit {
      it[Keys.VAULT_ID] = newId
      it[Keys.DURESS_DUMMY_MODE] = false
      it.remove(Keys.CHAT_VAULT_SALT)
      it.remove(Keys.CHAT_VAULT_HASH)
      it.remove(Keys.STATUS_PRIVACY_MODE)
      it.remove(Keys.STATUS_EXCLUDED_IDS)
      it.remove(Keys.STATUS_INCLUDED_IDS)
    }
  }
}
