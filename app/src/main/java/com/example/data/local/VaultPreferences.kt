package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.crypto.CryptoEngine
import com.example.core.security.LockGatePrefs
import com.example.core.security.ShakeSensitivity
import com.example.domain.model.AppDisguiseMode
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.StealthNotificationConfig
import com.example.domain.model.TransportMode
import com.example.domain.model.VoluntaryMoodVibe
import com.example.ui.theme.BubbleAccentPreset
import com.example.ui.theme.VaultThemePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val Context.vaultDataStore by preferencesDataStore(name = "vaultchat_prefs")

enum class MediaSizeLimit(val mb: Int, val label: String) {
  LIMIT_100_MB(100, "100 MB"),
  LIMIT_500_MB(500, "500 MB"),
  LIMIT_1_GB(1024, "1 GB");

  val bytes: Long get() = mb.toLong() * 1024L * 1024L

  companion object {
    fun fromMb(value: Int?): MediaSizeLimit = entries.firstOrNull { it.mb == value } ?: LIMIT_500_MB
  }
}

data class VaultSecuritySettings(
  val vaultId: String = "",
  val hasVaultPin: Boolean = false,
  val hasDuressPin: Boolean = false,
  val hasChatVaultPin: Boolean = false,
  val defaultTimer: AutoDestructTimer = AutoDestructTimer.OFF,
  val transportMode: TransportMode = TransportMode.DIRECT_P2P,
  val autoLockOnBackground: Boolean = true,
  val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.IMMEDIATE,
  val biometricEnabled: Boolean = false,
  val isDuressDummyMode: Boolean = false,
  val silentSoundEmojis: Boolean = false,
  val themePreset: VaultThemePreset = VaultThemePreset.OBSIDIAN_GLASS,
  val bubbleAccent: BubbleAccentPreset = BubbleAccentPreset.CYAN,
  val statusPrivacyMode: StatusPrivacyMode = StatusPrivacyMode.ONLY_MY_CONTACTS,
  val statusExcludedIds: Set<String> = emptySet(),
  val statusIncludedIds: Set<String> = emptySet(),
  val disguiseMode: AppDisguiseMode = AppDisguiseMode.VAULTCHAT,
  val calculatorLockEnabled: Boolean = false,
  val hasDecoyPin: Boolean = false,
  val panicWipeEnabled: Boolean = false,
  val hasPanicCode: Boolean = false,
  val stealthNotification: StealthNotificationConfig = StealthNotificationConfig(),
  val dataSaverEnabled: Boolean = false,
  val sendOriginalImages: Boolean = false,
  val maxMediaLimit: MediaSizeLimit = MediaSizeLimit.LIMIT_500_MB,
  val appLockEnabled: Boolean = true,
  val shakeToPanicEnabled: Boolean = false,
  val shakeSensitivity: ShakeSensitivity = ShakeSensitivity.MEDIUM,
  val turnUrl: String = "",
  val turnUsername: String = "",
  val turnCredential: String = ""
)

enum class PinCheckResult {
  UNLOCKED,
  DECOY_UNLOCK,
  DURESS_WIPE,
  PANIC_WIPE,
  INVALID
}

class VaultPreferences(
  private val context: Context,
  private val cryptoEngine: CryptoEngine
) {

  private val identityMutex = Mutex()

  @Volatile
  private var cachedVaultId: String? = null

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
    val AUTO_LOCK_TIMEOUT_MS = longPreferencesKey("auto_lock_timeout_ms")
    val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
    val DURESS_DUMMY_MODE = booleanPreferencesKey("duress_dummy_mode")
    val SILENT_SOUND_EMOJIS = booleanPreferencesKey("silent_sound_emojis")
    val THEME_PRESET = stringPreferencesKey("theme_preset")
    val BUBBLE_ACCENT = stringPreferencesKey("bubble_accent")
    val STATUS_PRIVACY_MODE = stringPreferencesKey("status_privacy_mode")
    val STATUS_EXCLUDED_IDS = stringSetPreferencesKey("status_excluded_ids")
    val STATUS_INCLUDED_IDS = stringSetPreferencesKey("status_included_ids")
    val VOLUNTARY_MOOD_ENC = stringPreferencesKey("voluntary_mood_enc")
    val GLOBAL_CHAT_THEME_ENC = stringPreferencesKey("global_chat_theme_enc")
    val DISGUISE_MODE = stringPreferencesKey("disguise_mode")
    val CALCULATOR_LOCK_ENABLED = booleanPreferencesKey("calculator_lock_enabled")
    val DECOY_SALT = stringPreferencesKey("decoy_salt")
    val DECOY_HASH = stringPreferencesKey("decoy_hash")
    val PANIC_WIPE_ENABLED = booleanPreferencesKey("panic_wipe_enabled")
    val PANIC_SALT = stringPreferencesKey("panic_salt")
    val PANIC_HASH = stringPreferencesKey("panic_hash")
    val STEALTH_NOTIF_ENC = stringPreferencesKey("stealth_notif_enc")
    val DATA_SAVER_ENABLED = booleanPreferencesKey("data_saver_enabled")
    val SEND_ORIGINAL_IMAGES = booleanPreferencesKey("send_original_images")
    val MAX_MEDIA_LIMIT_MB = intPreferencesKey("max_media_limit_mb")
    val MY_ECDH_PRIV_ENC = stringPreferencesKey("my_ecdh_priv_enc")
    val MY_ECDH_PUB_B64 = stringPreferencesKey("my_ecdh_pub_b64")
    val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    val SHAKE_TO_PANIC = booleanPreferencesKey("shake_to_panic")
    val SHAKE_SENSITIVITY = stringPreferencesKey("shake_sensitivity")
    val TURN_URL = stringPreferencesKey("turn_url")
    val TURN_USERNAME = stringPreferencesKey("turn_username")
    val TURN_CREDENTIAL_ENC = stringPreferencesKey("turn_credential_enc")
    fun peerPublicKeyKey(vaultId: String) = stringPreferencesKey("peer_pubkey_enc_${vaultId.trim().uppercase()}")
    fun chatThemeKey(vaultId: String) = stringPreferencesKey("chat_theme_enc_$vaultId")
  }

  val settingsFlow: Flow<VaultSecuritySettings> = context.vaultDataStore.data.map { prefs ->
    VaultSecuritySettings(
      vaultId = prefs[Keys.VAULT_ID].orEmpty(),
      hasVaultPin = !prefs[Keys.PIN_HASH].isNullOrBlank(),
      hasDuressPin = !prefs[Keys.DURESS_HASH].isNullOrBlank(),
      hasChatVaultPin = !prefs[Keys.CHAT_VAULT_HASH].isNullOrBlank(),
      defaultTimer = AutoDestructTimer.fromSeconds(
        prefs[Keys.DEFAULT_TIMER_SEC] ?: AutoDestructTimer.OFF.seconds
      ),
      transportMode = TransportMode.fromName(
        prefs[Keys.TRANSPORT_MODE] ?: TransportMode.DIRECT_P2P.name
      ),
      autoLockOnBackground = prefs[Keys.AUTO_LOCK_BG] ?: true,
      autoLockTimeout = AutoLockTimeout.fromMillis(
        prefs[Keys.AUTO_LOCK_TIMEOUT_MS] ?: AutoLockTimeout.IMMEDIATE.millis
      ),
      biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
      isDuressDummyMode = prefs[Keys.DURESS_DUMMY_MODE] ?: false,
      silentSoundEmojis = prefs[Keys.SILENT_SOUND_EMOJIS] ?: false,
      themePreset = VaultThemePreset.fromId(prefs[Keys.THEME_PRESET]),
      bubbleAccent = BubbleAccentPreset.fromId(prefs[Keys.BUBBLE_ACCENT]),
      statusPrivacyMode = StatusPrivacyMode.fromId(prefs[Keys.STATUS_PRIVACY_MODE]),
      statusExcludedIds = prefs[Keys.STATUS_EXCLUDED_IDS] ?: emptySet(),
      statusIncludedIds = prefs[Keys.STATUS_INCLUDED_IDS] ?: emptySet(),
      disguiseMode = AppDisguiseMode.fromId(prefs[Keys.DISGUISE_MODE]),
      calculatorLockEnabled = prefs[Keys.CALCULATOR_LOCK_ENABLED] ?: false,
      hasDecoyPin = !prefs[Keys.DECOY_HASH].isNullOrBlank(),
      panicWipeEnabled = prefs[Keys.PANIC_WIPE_ENABLED] ?: false,
      hasPanicCode = !prefs[Keys.PANIC_HASH].isNullOrBlank(),
      stealthNotification = prefs[Keys.STEALTH_NOTIF_ENC]?.let { enc ->
        val raw = cryptoEngine.decryptText(enc, "stealth_notif").getOrNull()
        StealthNotificationConfig.fromJson(raw)
      } ?: StealthNotificationConfig(),
      dataSaverEnabled = prefs[Keys.DATA_SAVER_ENABLED] ?: false,
      sendOriginalImages = prefs[Keys.SEND_ORIGINAL_IMAGES] ?: false,
      maxMediaLimit = MediaSizeLimit.fromMb(prefs[Keys.MAX_MEDIA_LIMIT_MB]),
      appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: true,
      shakeToPanicEnabled = prefs[Keys.SHAKE_TO_PANIC] ?: false,
      shakeSensitivity = ShakeSensitivity.fromId(prefs[Keys.SHAKE_SENSITIVITY]),
      turnUrl = prefs[Keys.TURN_URL].orEmpty(),
      turnUsername = prefs[Keys.TURN_USERNAME].orEmpty(),
      turnCredential = prefs[Keys.TURN_CREDENTIAL_ENC]?.let { enc ->
        cryptoEngine.decryptText(enc, "turn_cred_v1").getOrNull()
      }.orEmpty()
    ).also { snapshot ->
      LockGatePrefs.syncAll(
        context = context,
        appLockEnabled = snapshot.appLockEnabled,
        calculatorDisguiseEnabled = snapshot.calculatorLockEnabled || snapshot.disguiseMode == AppDisguiseMode.CALCULATOR,
        selectedDisguiseModeId = when {
          snapshot.disguiseMode != AppDisguiseMode.VAULTCHAT -> snapshot.disguiseMode.id
          snapshot.calculatorLockEnabled -> AppDisguiseMode.CALCULATOR.id
          else -> AppDisguiseMode.VAULTCHAT.id
        },
        lockOnBackground = snapshot.autoLockOnBackground,
        shakeLockEnabled = snapshot.shakeToPanicEnabled,
        shakeSensitivity = snapshot.shakeSensitivity,
        hasVaultPin = snapshot.hasVaultPin,
        panicWipeEnabled = snapshot.panicWipeEnabled,
        biometricEnabled = snapshot.biometricEnabled,
        themePresetId = snapshot.themePreset.id,
        bubbleAccentId = snapshot.bubbleAccent.id
      )
    }
  }

  fun getCanonicalVaultIdSync(): String {
    cachedVaultId?.takeIf { it.isNotBlank() }?.let { return it }
    val persisted = LockGatePrefs.getCanonicalVaultId(context)
    if (persisted.isNotBlank()) {
      cachedVaultId = persisted
      return persisted
    }
    return ""
  }

  suspend fun ensureVaultIdentity(): String {
    cachedVaultId?.takeIf { it.isNotBlank() }?.let {
      LockGatePrefs.setCanonicalVaultId(context, it)
      return it
    }
    return identityMutex.withLock {
      cachedVaultId?.takeIf { it.isNotBlank() }?.let {
        LockGatePrefs.setCanonicalVaultId(context, it)
        return@withLock it
      }
      val existing = context.vaultDataStore.data.first()[Keys.VAULT_ID]
      if (!existing.isNullOrBlank()) {
        val normalized = existing.trim().uppercase()
        cachedVaultId = normalized
        LockGatePrefs.setCanonicalVaultId(context, normalized)
        return@withLock normalized
      }
      val fresh = cryptoEngine.generateVaultId().trim().uppercase()
      context.vaultDataStore.edit { it[Keys.VAULT_ID] = fresh }
      cachedVaultId = fresh
      LockGatePrefs.setCanonicalVaultId(context, fresh)
      fresh
    }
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

  suspend fun setDecoyPin(pin: String): Boolean {
    if (pin.length !in 4..8 || !pin.all(Char::isDigit)) return false
    val prefs = context.vaultDataStore.data.first()
    val pinSalt = prefs[Keys.PIN_SALT].orEmpty()
    val pinHash = prefs[Keys.PIN_HASH].orEmpty()
    if (pinHash.isNotBlank() && cryptoEngine.verifyPin(pin, pinSalt, pinHash)) return false
    val duressSalt = prefs[Keys.DURESS_SALT].orEmpty()
    val duressHash = prefs[Keys.DURESS_HASH].orEmpty()
    if (duressHash.isNotBlank() && cryptoEngine.verifyPin(pin, duressSalt, duressHash)) return false
    val panicSalt = prefs[Keys.PANIC_SALT].orEmpty()
    val panicHash = prefs[Keys.PANIC_HASH].orEmpty()
    if (panicHash.isNotBlank() && cryptoEngine.verifyPin(pin, panicSalt, panicHash)) return false
    val salt = cryptoEngine.generateSalt()
    val hash = cryptoEngine.hashPin(pin, salt)
    context.vaultDataStore.edit {
      it[Keys.DECOY_SALT] = cryptoEngine.encodeB64(salt)
      it[Keys.DECOY_HASH] = cryptoEngine.encodeB64(hash)
    }
    return true
  }

  suspend fun clearDecoyPin() {
    context.vaultDataStore.edit {
      it.remove(Keys.DECOY_SALT)
      it.remove(Keys.DECOY_HASH)
    }
  }

  suspend fun setPanicWipeEnabled(enabled: Boolean) {
    LockGatePrefs.setPanicWipeEnabled(context, enabled)
    context.vaultDataStore.edit { it[Keys.PANIC_WIPE_ENABLED] = enabled }
  }

  suspend fun setPanicCode(code: String): Boolean {
    if (code.length !in 4..8 || !code.all(Char::isDigit)) return false
    val prefs = context.vaultDataStore.data.first()
    val pinSalt = prefs[Keys.PIN_SALT].orEmpty()
    val pinHash = prefs[Keys.PIN_HASH].orEmpty()
    if (pinHash.isNotBlank() && cryptoEngine.verifyPin(code, pinSalt, pinHash)) return false
    val decoySalt = prefs[Keys.DECOY_SALT].orEmpty()
    val decoyHash = prefs[Keys.DECOY_HASH].orEmpty()
    if (decoyHash.isNotBlank() && cryptoEngine.verifyPin(code, decoySalt, decoyHash)) return false
    val salt = cryptoEngine.generateSalt()
    val hash = cryptoEngine.hashPin(code, salt)
    context.vaultDataStore.edit {
      it[Keys.PANIC_SALT] = cryptoEngine.encodeB64(salt)
      it[Keys.PANIC_HASH] = cryptoEngine.encodeB64(hash)
      it[Keys.PANIC_WIPE_ENABLED] = true
    }
    return true
  }

  suspend fun clearPanicCode() {
    context.vaultDataStore.edit {
      it.remove(Keys.PANIC_SALT)
      it.remove(Keys.PANIC_HASH)
    }
  }

  suspend fun setDisguiseMode(mode: AppDisguiseMode) {
    val isCalc = mode == AppDisguiseMode.CALCULATOR
    LockGatePrefs.setSelectedDisguiseModeId(context, mode.id)
    LockGatePrefs.setCalculatorDisguiseEnabled(context, isCalc)
    context.vaultDataStore.edit {
      it[Keys.DISGUISE_MODE] = mode.id
      it[Keys.CALCULATOR_LOCK_ENABLED] = isCalc
    }
  }

  suspend fun setCalculatorLockEnabled(enabled: Boolean) {
    LockGatePrefs.setCalculatorDisguiseEnabled(context, enabled)
    if (enabled) {
      LockGatePrefs.setSelectedDisguiseModeId(context, AppDisguiseMode.CALCULATOR.id)
    }
    context.vaultDataStore.edit {
      it[Keys.CALCULATOR_LOCK_ENABLED] = enabled
      if (enabled && (it[Keys.DISGUISE_MODE].isNullOrBlank() || it[Keys.DISGUISE_MODE] == AppDisguiseMode.VAULTCHAT.id)) {
        it[Keys.DISGUISE_MODE] = AppDisguiseMode.CALCULATOR.id
      }
    }
  }

  suspend fun saveStealthNotificationConfig(config: StealthNotificationConfig) {
    val enc = cryptoEngine.encryptText(config.toJson(), "stealth_notif")
    context.vaultDataStore.edit { it[Keys.STEALTH_NOTIF_ENC] = enc }
  }

  suspend fun checkPin(inputPin: String): PinCheckResult = withContext(Dispatchers.Default) {
    val prefs = context.vaultDataStore.data.first()
    val panicEnabled = prefs[Keys.PANIC_WIPE_ENABLED] ?: false
    if (panicEnabled) {
      val panicSalt = prefs[Keys.PANIC_SALT].orEmpty()
      val panicHash = prefs[Keys.PANIC_HASH].orEmpty()
      if (panicHash.isNotBlank() && cryptoEngine.verifyPin(inputPin, panicSalt, panicHash)) {
        return@withContext PinCheckResult.PANIC_WIPE
      }
    }
    val duressSalt = prefs[Keys.DURESS_SALT].orEmpty()
    val duressHash = prefs[Keys.DURESS_HASH].orEmpty()
    if (duressHash.isNotBlank() && cryptoEngine.verifyPin(inputPin, duressSalt, duressHash)) {
      return@withContext PinCheckResult.DURESS_WIPE
    }
    val decoySalt = prefs[Keys.DECOY_SALT].orEmpty()
    val decoyHash = prefs[Keys.DECOY_HASH].orEmpty()
    if (decoyHash.isNotBlank() && cryptoEngine.verifyPin(inputPin, decoySalt, decoyHash)) {
      return@withContext PinCheckResult.DECOY_UNLOCK
    }
    val pinSalt = prefs[Keys.PIN_SALT].orEmpty()
    val pinHash = prefs[Keys.PIN_HASH].orEmpty()
    if (pinHash.isNotBlank() && cryptoEngine.verifyPin(inputPin, pinSalt, pinHash)) {
      return@withContext PinCheckResult.UNLOCKED
    }
    PinCheckResult.INVALID
  }

  suspend fun setDefaultTimer(timer: AutoDestructTimer) {
    context.vaultDataStore.edit { it[Keys.DEFAULT_TIMER_SEC] = timer.seconds }
  }

  suspend fun setTransportMode(mode: TransportMode) {
    context.vaultDataStore.edit { it[Keys.TRANSPORT_MODE] = mode.name }
  }

  suspend fun setAutoLockOnBackground(enabled: Boolean) {
    LockGatePrefs.setLockOnBackground(context, enabled)
    context.vaultDataStore.edit { it[Keys.AUTO_LOCK_BG] = enabled }
  }

  suspend fun setAutoLockTimeout(timeout: AutoLockTimeout) {
    context.vaultDataStore.edit { it[Keys.AUTO_LOCK_TIMEOUT_MS] = timeout.millis }
  }

  suspend fun setBiometricEnabled(enabled: Boolean) {
    LockGatePrefs.setBiometricEnabled(context, enabled)
    context.vaultDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
  }

  suspend fun setSilentSoundEmojis(silent: Boolean) {
    context.vaultDataStore.edit { it[Keys.SILENT_SOUND_EMOJIS] = silent }
  }

  suspend fun setDataSaverEnabled(enabled: Boolean) {
    context.vaultDataStore.edit { it[Keys.DATA_SAVER_ENABLED] = enabled }
  }

  suspend fun setSendOriginalImages(enabled: Boolean) {
    context.vaultDataStore.edit { it[Keys.SEND_ORIGINAL_IMAGES] = enabled }
  }

  suspend fun setMaxMediaLimit(limit: MediaSizeLimit) {
    context.vaultDataStore.edit { it[Keys.MAX_MEDIA_LIMIT_MB] = limit.mb }
  }

  suspend fun setAppLockEnabled(enabled: Boolean) {
    LockGatePrefs.setAppLockEnabled(context, enabled)
    context.vaultDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
  }

  suspend fun setShakeToPanicEnabled(enabled: Boolean) {
    LockGatePrefs.setShakeLockEnabled(context, enabled)
    context.vaultDataStore.edit { it[Keys.SHAKE_TO_PANIC] = enabled }
  }

  suspend fun setShakeSensitivity(sensitivity: ShakeSensitivity) {
    LockGatePrefs.setShakeSensitivity(context, sensitivity)
    context.vaultDataStore.edit { it[Keys.SHAKE_SENSITIVITY] = sensitivity.id }
  }

  suspend fun setTurnConfig(url: String, username: String, credential: String) {
    val cleanUrl = url.trim()
    val cleanUser = username.trim()
    val cleanCred = credential.trim()
    context.vaultDataStore.edit {
      it[Keys.TURN_URL] = cleanUrl
      it[Keys.TURN_USERNAME] = cleanUser
      if (cleanCred.isBlank()) {
        it.remove(Keys.TURN_CREDENTIAL_ENC)
      } else {
        it[Keys.TURN_CREDENTIAL_ENC] = cryptoEngine.encryptText(cleanCred, "turn_cred_v1")
      }
    }
  }

  suspend fun setThemePreset(preset: VaultThemePreset) {
    LockGatePrefs.setThemePresetId(context, preset.id)
    context.vaultDataStore.edit { it[Keys.THEME_PRESET] = preset.id }
  }

  suspend fun setBubbleAccent(accent: BubbleAccentPreset) {
    LockGatePrefs.setBubbleAccentId(context, accent.id)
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

  val globalChatThemeFlow: Flow<ChatThemeConfig> =
    context.vaultDataStore.data.map { prefs ->
      val enc = prefs[Keys.GLOBAL_CHAT_THEME_ENC] ?: return@map ChatThemeConfig()
      val json = cryptoEngine.decryptText(enc, "global_chat_theme").getOrNull()
      ChatThemeConfig.fromJson(json)
    }

  suspend fun saveGlobalChatTheme(config: ChatThemeConfig) {
    val enc = cryptoEngine.encryptText(config.toJson(), "global_chat_theme")
    context.vaultDataStore.edit { it[Keys.GLOBAL_CHAT_THEME_ENC] = enc }
  }

  fun observeChatTheme(vaultId: String): Flow<ChatThemeConfig> =
    context.vaultDataStore.data.map { prefs ->
      val enc = prefs[Keys.chatThemeKey(vaultId)]
      if (enc != null) {
        val json = cryptoEngine.decryptText(enc, "chat_theme:$vaultId").getOrNull()
        return@map ChatThemeConfig.fromJson(json)
      }
      val globalEnc = prefs[Keys.GLOBAL_CHAT_THEME_ENC] ?: return@map ChatThemeConfig()
      val globalJson = cryptoEngine.decryptText(globalEnc, "global_chat_theme").getOrNull()
      ChatThemeConfig.fromJson(globalJson)
    }

  suspend fun saveChatTheme(vaultId: String, config: ChatThemeConfig) {
    val enc = cryptoEngine.encryptText(config.toJson(), "chat_theme:$vaultId")
    context.vaultDataStore.edit { it[Keys.chatThemeKey(vaultId)] = enc }
  }

  val voluntaryMoodFlow: Flow<VoluntaryMoodVibe> =
    context.vaultDataStore.data.map { prefs ->
      val enc = prefs[Keys.VOLUNTARY_MOOD_ENC] ?: return@map VoluntaryMoodVibe.NONE
      val raw = cryptoEngine.decryptText(enc, "voluntary_mood").getOrNull()
      VoluntaryMoodVibe.fromId(raw)
    }

  suspend fun saveVoluntaryMood(mood: VoluntaryMoodVibe) {
    val enc = cryptoEngine.encryptText(mood.id, "voluntary_mood")
    context.vaultDataStore.edit { it[Keys.VOLUNTARY_MOOD_ENC] = enc }
  }

  suspend fun saveMyEcdhKeyPairEncrypted(privEncrypted: String, pubBase64: String) {
    context.vaultDataStore.edit {
      it[Keys.MY_ECDH_PRIV_ENC] = privEncrypted
      it[Keys.MY_ECDH_PUB_B64] = pubBase64
    }
  }

  suspend fun loadMyEcdhKeyPairEncrypted(): Pair<String, String>? {
    val prefs = context.vaultDataStore.data.first()
    val priv = prefs[Keys.MY_ECDH_PRIV_ENC] ?: return null
    val pub = prefs[Keys.MY_ECDH_PUB_B64] ?: return null
    if (priv.isBlank() || pub.isBlank()) return null
    return priv to pub
  }

  suspend fun savePeerPublicKeyEncrypted(vaultId: String, publicKeyBase64: String) {
    val cleanId = vaultId.trim().uppercase()
    val enc = cryptoEngine.encryptText(publicKeyBase64, "peer_pubkey:$cleanId")
    context.vaultDataStore.edit { it[Keys.peerPublicKeyKey(cleanId)] = enc }
  }

  suspend fun loadPeerPublicKeyEncrypted(vaultId: String): String? {
    val cleanId = vaultId.trim().uppercase()
    val enc = context.vaultDataStore.data.first()[Keys.peerPublicKeyKey(cleanId)] ?: return null
    return cryptoEngine.decryptText(enc, "peer_pubkey:$cleanId").getOrNull()
  }

  suspend fun enterDuressDummyMode() {
    identityMutex.withLock {
      val newId = cryptoEngine.generateVaultId()
      context.vaultDataStore.edit {
        it[Keys.VAULT_ID] = newId
        it[Keys.DURESS_DUMMY_MODE] = true
        it.remove(Keys.CHAT_VAULT_SALT)
        it.remove(Keys.CHAT_VAULT_HASH)
        it.remove(Keys.DECOY_SALT)
        it.remove(Keys.DECOY_HASH)
        it.remove(Keys.PANIC_SALT)
        it.remove(Keys.PANIC_HASH)
        it.remove(Keys.PANIC_WIPE_ENABLED)
        it.remove(Keys.STEALTH_NOTIF_ENC)
        it.remove(Keys.STATUS_PRIVACY_MODE)
        it.remove(Keys.STATUS_EXCLUDED_IDS)
        it.remove(Keys.STATUS_INCLUDED_IDS)
        it.remove(Keys.VOLUNTARY_MOOD_ENC)
        it.remove(Keys.GLOBAL_CHAT_THEME_ENC)
        it.remove(Keys.MY_ECDH_PRIV_ENC)
        it.remove(Keys.MY_ECDH_PUB_B64)
        val themeKeys = it.asMap().keys.filter { k ->
          k.name.startsWith("chat_theme_enc_") || k.name.startsWith("peer_pubkey_enc_")
        }
        themeKeys.forEach { key -> it.remove(key) }
      }
      cachedVaultId = newId
    }
  }

  suspend fun resetAfterManualWipe() {
    identityMutex.withLock {
      val newId = cryptoEngine.generateVaultId()
      context.vaultDataStore.edit {
        it[Keys.VAULT_ID] = newId
        it[Keys.DURESS_DUMMY_MODE] = false
        it.remove(Keys.CHAT_VAULT_SALT)
        it.remove(Keys.CHAT_VAULT_HASH)
        it.remove(Keys.DECOY_SALT)
        it.remove(Keys.DECOY_HASH)
        it.remove(Keys.PANIC_SALT)
        it.remove(Keys.PANIC_HASH)
        it.remove(Keys.PANIC_WIPE_ENABLED)
        it.remove(Keys.STEALTH_NOTIF_ENC)
        it.remove(Keys.STATUS_PRIVACY_MODE)
        it.remove(Keys.STATUS_EXCLUDED_IDS)
        it.remove(Keys.STATUS_INCLUDED_IDS)
        it.remove(Keys.VOLUNTARY_MOOD_ENC)
        it.remove(Keys.GLOBAL_CHAT_THEME_ENC)
        it.remove(Keys.MY_ECDH_PRIV_ENC)
        it.remove(Keys.MY_ECDH_PUB_B64)
        val themeKeys = it.asMap().keys.filter { k ->
          k.name.startsWith("chat_theme_enc_") || k.name.startsWith("peer_pubkey_enc_")
        }
        themeKeys.forEach { key -> it.remove(key) }
      }
      cachedVaultId = newId
    }
  }
}
