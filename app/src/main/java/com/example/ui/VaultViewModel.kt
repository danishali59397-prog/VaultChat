package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.CryptoEngine
import com.example.core.crypto.EncryptedMediaStore
import com.example.core.media.SoundEmojiEngine
import com.example.core.media.StickerProcessor
import com.example.core.media.VoiceNoteManager
import com.example.core.perf.DevicePerfProfile
import com.example.data.VaultRepository
import com.example.data.local.PinCheckResult
import com.example.data.local.VaultDatabase
import com.example.data.local.VaultPreferences
import com.example.data.local.VaultSecuritySettings
import com.example.data.transport.LocalHybridRelayRepository
import com.example.data.transport.LocalOnlyRealTimeTransport
import com.example.data.transport.TransportConnectionState
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.BuiltInSticker
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.ConversationSummary
import com.example.domain.model.MastiCard
import com.example.domain.model.RapidFirePoll
import com.example.domain.model.SoundEmoji
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.StickerBorderStyle
import com.example.domain.model.TransportMode
import com.example.domain.model.VaultContact
import com.example.domain.model.VaultStatusUpdate
import com.example.domain.model.VoiceSpeed
import com.example.domain.model.VoluntaryMoodVibe
import com.example.ui.theme.BubbleAccentPreset
import com.example.ui.theme.VaultThemePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface LockUiState {
  data object Initializing : LockUiState
  data class SetupPin(val entered: String = "", val firstPin: String? = null, val error: String? = null) : LockUiState
  data class Locked(val entered: String = "", val failedAttempts: Int = 0, val error: String? = null) : LockUiState
  data object Unlocked : LockUiState
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {

  private val devicePerf = DevicePerfProfile.detect(application)
  private val cryptoEngine = CryptoEngine()
  private val database = VaultDatabase.getInstance(application)
  private val vaultDao = database.vaultDao()
  private val mediaStore = EncryptedMediaStore(application, cryptoEngine)
  private val preferences = VaultPreferences(application, cryptoEngine)
  private val relayRepository = LocalHybridRelayRepository(vaultDao)
  private val realTimeTransport = LocalOnlyRealTimeTransport(application, relayRepository)
  private val repository = VaultRepository(
    vaultDao = vaultDao,
    cryptoEngine = cryptoEngine,
    mediaStore = mediaStore,
    preferences = preferences,
    relayRepository = relayRepository,
    realTimeTransport = realTimeTransport
  )
  private val voiceNoteManager = VoiceNoteManager(application)
  private val soundEmojiEngine = SoundEmojiEngine(application)

  val settings: StateFlow<VaultSecuritySettings> = repository.settings
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VaultSecuritySettings())

  val connectionState: StateFlow<TransportConnectionState> = repository.connectionState

  val conversations: StateFlow<List<ConversationSummary>> = repository.visibleConversations
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val hiddenConversations: StateFlow<List<ConversationSummary>> = repository.hiddenConversations
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val contacts: StateFlow<List<VaultContact>> = repository.contacts
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val statusUpdates: StateFlow<List<VaultStatusUpdate>> = repository.activeStatuses
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val relayQueueCount: StateFlow<Int> = repository.relayQueueCount
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  val voluntaryMood: StateFlow<VoluntaryMoodVibe> = repository.voluntaryMood
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VoluntaryMoodVibe.NONE)

  val customStickers: StateFlow<List<ChatMessage>> = repository.observeCustomStickers()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val globalChatTheme: StateFlow<ChatThemeConfig> = repository.globalChatTheme
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChatThemeConfig())

  private val _lockState = MutableStateFlow<LockUiState>(LockUiState.Initializing)
  val lockState: StateFlow<LockUiState> = _lockState.asStateFlow()

  private val _isRecordingVoice = MutableStateFlow(false)
  val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

  private val _isVoiceLocked = MutableStateFlow(false)
  val isVoiceLocked: StateFlow<Boolean> = _isVoiceLocked.asStateFlow()

  private val _recordingWaveform = MutableStateFlow<List<Float>>(emptyList())
  val recordingWaveform: StateFlow<List<Float>> = _recordingWaveform.asStateFlow()

  private val _recordingElapsedSec = MutableStateFlow(0)
  val recordingElapsedSec: StateFlow<Int> = _recordingElapsedSec.asStateFlow()

  private val _playingMessageId = MutableStateFlow<String?>(null)
  val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

  private val _voiceSpeed = MutableStateFlow(VoiceSpeed.X1)
  val voiceSpeed: StateFlow<VoiceSpeed> = _voiceSpeed.asStateFlow()

  private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

  private val _wipeUnlockedSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  val wipeUnlockedSignal: SharedFlow<Unit> = _wipeUnlockedSignal.asSharedFlow()

  private var amplitudeJob: Job? = null
  private var draftJob: Job? = null
  private var recordingStartedAtMs: Long = 0L

  @Volatile
  private var backgroundedAtMs: Long = 0L

  // Byte-sized LRU cache scaled to device RAM (3 MB on <4GB phones, 8 MB otherwise)
  private val decryptedBitmapCache = object : LruCache<String, Bitmap>(devicePerf.bitmapCacheMaxBytes) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
  }

  init {
    viewModelScope.launch {
      repository.initializeIdentity()
      repository.purgeExpiredMessages()
      repository.dispatchDueScheduledMessages()
      val current = repository.settings.first()
      if (_lockState.value is LockUiState.Initializing) {
        _lockState.value = if (current.hasVaultPin) {
          LockUiState.Locked()
        } else {
          LockUiState.SetupPin()
        }
      }
    }
    startBackgroundMaintenanceLoop()
  }

  private fun startBackgroundMaintenanceLoop() {
    viewModelScope.launch {
      while (isActive) {
        delay(5_000L)
        repository.purgeExpiredMessages()
        val sent = repository.dispatchDueScheduledMessages()
        if (sent > 0) {
          _toastEvents.tryEmit("$sent scheduled encrypted message sent")
        }
      }
    }
  }

  @Volatile
  private var suppressAutoLockUntilMs: Long = 0L

  fun suppressAutoLockForSystemPicker() {
    suppressAutoLockUntilMs = System.currentTimeMillis() + 180_000L
  }

  fun onAppBackgrounded() {
    val now = System.currentTimeMillis()
    if (now < suppressAutoLockUntilMs) {
      suppressAutoLockUntilMs = 0L
      return
    }
    if (!settings.value.autoLockOnBackground || _lockState.value !is LockUiState.Unlocked) {
      return
    }
    if (settings.value.autoLockTimeout == AutoLockTimeout.IMMEDIATE) {
      lockVaultNow()
    } else if (backgroundedAtMs == 0L) {
      backgroundedAtMs = now
    }
  }

  fun onAppResumed() {
    suppressAutoLockUntilMs = 0L
    val bgAt = backgroundedAtMs
    if (bgAt == 0L) return
    backgroundedAtMs = 0L
    if (!settings.value.autoLockOnBackground || _lockState.value !is LockUiState.Unlocked) return
    val elapsed = System.currentTimeMillis() - bgAt
    if (elapsed >= settings.value.autoLockTimeout.millis) {
      lockVaultNow()
    }
  }

  fun unlockViaBiometric() {
    if (_lockState.value is LockUiState.Locked) {
      backgroundedAtMs = 0L
      _lockState.value = LockUiState.Unlocked
    }
  }

  fun lockVaultNow() {
    stopAmplitudePolling()
    voiceNoteManager.release()
    _isRecordingVoice.value = false
    _isVoiceLocked.value = false
    _recordingWaveform.value = emptyList()
    _recordingElapsedSec.value = 0
    _playingMessageId.value = null
    decryptedBitmapCache.evictAll()
    _lockState.value = if (settings.value.hasVaultPin) {
      LockUiState.Locked()
    } else {
      LockUiState.SetupPin()
    }
  }

  fun onPinDigit(digit: String) {
    when (val current = _lockState.value) {
      is LockUiState.SetupPin -> {
        if (current.entered.length >= 4) return
        val updated = current.entered + digit
        if (updated.length < 4) {
          _lockState.value = current.copy(entered = updated, error = null)
        } else {
          if (current.firstPin == null) {
            _lockState.value = LockUiState.SetupPin(entered = "", firstPin = updated, error = null)
          } else if (current.firstPin == updated) {
            viewModelScope.launch {
              repository.setVaultPin(updated)
              _lockState.value = LockUiState.Unlocked
            }
          } else {
            _lockState.value = LockUiState.SetupPin(
              entered = "",
              firstPin = null,
              error = "PINs did not match. Try again."
            )
          }
        }
      }
      is LockUiState.Locked -> {
        if (current.entered.length >= 4) return
        val updated = current.entered + digit
        if (updated.length < 4) {
          _lockState.value = current.copy(entered = updated, error = null)
        } else {
          viewModelScope.launch {
            when (repository.checkPin(updated)) {
              PinCheckResult.UNLOCKED -> _lockState.value = LockUiState.Unlocked
              PinCheckResult.DURESS_WIPE -> {
                stopAmplitudePolling()
                voiceNoteManager.release()
                decryptedBitmapCache.evictAll()
                repository.executePanicWipe(isDuressTrigger = true)
                _wipeUnlockedSignal.tryEmit(Unit)
                _lockState.value = LockUiState.Unlocked
              }
              PinCheckResult.INVALID -> {
                val attempts = current.failedAttempts + 1
                _lockState.value = LockUiState.Locked(
                  entered = "",
                  failedAttempts = attempts,
                  error = "Incorrect PIN"
                )
              }
            }
          }
        }
      }
      else -> Unit
    }
  }

  fun onPinBackspace() {
    when (val current = _lockState.value) {
      is LockUiState.SetupPin -> if (current.entered.isNotEmpty()) {
        _lockState.value = current.copy(entered = current.entered.dropLast(1), error = null)
      }
      is LockUiState.Locked -> if (current.entered.isNotEmpty()) {
        _lockState.value = current.copy(entered = current.entered.dropLast(1), error = null)
      }
      else -> Unit
    }
  }

  fun observeContact(vaultId: String): Flow<VaultContact?> = repository.observeContact(vaultId)
  fun observeMessages(contactId: String): Flow<List<ChatMessage>> = repository.observeMessages(contactId)
  fun observeRecentMessages(contactId: String, limit: Int): Flow<List<ChatMessage>> =
    repository.observeRecentMessages(contactId, limit)
  fun observeMessageCount(contactId: String): Flow<Int> = repository.observeMessageCount(contactId)
  fun observeChatTheme(contactId: String): Flow<ChatThemeConfig> = repository.observeChatTheme(contactId)

  fun markThreadReadLocally(contactId: String) {
    viewModelScope.launch { repository.markThreadReadLocally(contactId) }
  }

  fun saveDraftDebounced(contactId: String, draft: String) {
    draftJob?.cancel()
    draftJob = viewModelScope.launch {
      delay(400L)
      repository.saveEncryptedDraft(contactId, draft)
    }
  }

  fun sendTextMessage(
    contactId: String,
    text: String,
    replyToId: String? = null,
    replyPreview: String? = null
  ) {
    draftJob?.cancel()
    viewModelScope.launch {
      repository.sendTextMessage(contactId, text, replyToId, replyPreview)
    }
  }

  fun scheduleTextMessage(
    contactId: String,
    text: String,
    scheduledAtMs: Long,
    replyToId: String? = null,
    replyPreview: String? = null
  ) {
    draftJob?.cancel()
    viewModelScope.launch {
      val result = repository.scheduleTextMessage(contactId, text, scheduledAtMs, replyToId, replyPreview)
      if (result.isSuccess) {
        _toastEvents.tryEmit("Encrypted message scheduled")
      }
    }
  }

  fun toggleReaction(messageId: String, emoji: String) {
    viewModelScope.launch { repository.toggleReaction(messageId, emoji) }
  }

  fun togglePin(messageId: String) {
    viewModelScope.launch { repository.togglePin(messageId) }
  }

  fun toggleStar(messageId: String) {
    viewModelScope.launch { repository.toggleStar(messageId) }
  }

  fun editTextMessage(messageId: String, newText: String) {
    viewModelScope.launch {
      val res = repository.editTextMessage(messageId, newText)
      if (res.isSuccess) _toastEvents.tryEmit("Message updated")
      else _toastEvents.tryEmit("Could not edit message")
    }
  }

  fun deleteMessageForEveryone(messageId: String) {
    viewModelScope.launch {
      decryptedBitmapCache.remove(messageId)
      val res = repository.deleteMessageForEveryone(messageId)
      if (res.isSuccess) _toastEvents.tryEmit("Deleted for everyone")
      else _toastEvents.tryEmit("Could not delete message")
    }
  }

  fun updateContactAlias(vaultId: String, newAlias: String) {
    viewModelScope.launch {
      val res = repository.updateContactAlias(vaultId, newAlias)
      if (res.isSuccess) _toastEvents.tryEmit("Nickname saved")
      else _toastEvents.tryEmit("Could not update nickname")
    }
  }

  fun setContactHidden(contactId: String, hidden: Boolean) {
    viewModelScope.launch {
      repository.setContactHidden(contactId, hidden)
      _toastEvents.tryEmit(if (hidden) "Chat moved to hidden Vault" else "Chat restored to Inbox")
    }
  }

  fun setChatVaultPin(pin: String, onResult: (Boolean) -> Unit) {
    viewModelScope.launch { onResult(repository.setChatVaultPin(pin)) }
  }

  fun verifyChatVaultPin(pin: String, onResult: (Boolean) -> Unit) {
    viewModelScope.launch { onResult(repository.verifyChatVaultPin(pin)) }
  }

  fun postStatusUpdate(
    text: String,
    accentKey: String,
    privacyMode: StatusPrivacyMode,
    selectedAudienceIds: Set<String>
  ) {
    viewModelScope.launch {
      repository.postStatusUpdate(text, accentKey, privacyMode, selectedAudienceIds)
      _toastEvents.tryEmit("Status sealed with unique AES-256-GCM key · 24h TTL")
    }
  }

  fun setStatusPrivacyConfig(
    mode: StatusPrivacyMode,
    excludedIds: Set<String>,
    includedIds: Set<String>
  ) {
    viewModelScope.launch {
      repository.setStatusPrivacyConfig(mode, excludedIds, includedIds)
    }
  }

  fun deleteStatusUpdate(id: String) {
    viewModelScope.launch {
      repository.deleteStatusUpdate(id)
      _toastEvents.tryEmit("Status deleted")
    }
  }

  fun setThemePreset(preset: VaultThemePreset) {
    viewModelScope.launch { repository.setThemePreset(preset) }
  }

  fun setBubbleAccent(accent: BubbleAccentPreset) {
    viewModelScope.launch { repository.setBubbleAccent(accent) }
  }

  fun sendSoundEmoji(contactId: String, emoji: SoundEmoji) {
    viewModelScope.launch {
      repository.sendSoundEmoji(contactId, emoji)
      playSoundEmoji(emoji)
    }
  }

  fun playSoundEmoji(emoji: SoundEmoji) {
    viewModelScope.launch {
      val silent = settings.value.silentSoundEmojis
      val played = soundEmojiEngine.play(emoji, silentUnlessHeadphones = silent)
      if (!played && silent) {
        _toastEvents.tryEmit("Muted — connect headphones to hear ${emoji.label}")
      }
    }
  }

  fun sendBuiltInSticker(contactId: String, sticker: BuiltInSticker) {
    viewModelScope.launch { repository.sendBuiltInSticker(contactId, sticker) }
  }

  fun resendCustomSticker(contactId: String, source: ChatMessage) {
    viewModelScope.launch {
      val result = repository.resendCustomSticker(contactId, source)
      if (result.isFailure) _toastEvents.tryEmit("Could not resend custom sticker")
    }
  }

  fun saveChatTheme(
    contactId: String,
    config: ChatThemeConfig,
    shareForBoth: Boolean,
    galleryPhotoUri: Uri? = null
  ) {
    viewModelScope.launch {
      val res = repository.saveChatTheme(contactId, config, shareForBoth, galleryPhotoUri)
      if (res.isSuccess) {
        _toastEvents.tryEmit(
          if (shareForBoth) "Encrypted theme saved · Synced for both of us" else "Personal chat wallpaper updated"
        )
      } else {
        _toastEvents.tryEmit("Could not save chat wallpaper")
      }
    }
  }

  fun saveGlobalChatTheme(
    config: ChatThemeConfig,
    galleryPhotoUri: Uri? = null
  ) {
    viewModelScope.launch {
      val res = repository.saveGlobalChatTheme(config, galleryPhotoUri)
      if (res.isSuccess) {
        _toastEvents.tryEmit("Default chat customization saved")
      } else {
        _toastEvents.tryEmit("Could not save chat wallpaper")
      }
    }
  }

  suspend fun loadWallpaperBitmap(contactId: String, blobName: String?): Bitmap? =
    withContext(Dispatchers.IO) {
      if (blobName.isNullOrBlank()) return@withContext null
      val cacheKey = "wp:$contactId:$blobName"
      decryptedBitmapCache.get(cacheKey)?.let { return@withContext it }
      val bytes = repository.loadWallpaperBytes(contactId, blobName) ?: return@withContext null
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
      val maxPx = if (devicePerf.isLowRamDevice) 640 else 960
      var inSample = 1
      while (bounds.outWidth / inSample > maxPx || bounds.outHeight / inSample > maxPx) {
        inSample *= 2
      }
      val opts = BitmapFactory.Options().apply {
        inSampleSize = inSample
        inPreferredConfig = Bitmap.Config.RGB_565
      }
      val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
      bytes.fill(0)
      if (bitmap != null) decryptedBitmapCache.put(cacheKey, bitmap)
      bitmap
    }

  fun saveVoluntaryMood(mood: VoluntaryMoodVibe) {
    viewModelScope.launch { repository.saveVoluntaryMood(mood) }
  }

  fun sendMastiCard(contactId: String, card: MastiCard) {
    viewModelScope.launch { repository.sendMastiCard(contactId, card) }
  }

  fun sendRapidFirePoll(contactId: String, poll: RapidFirePoll) {
    viewModelScope.launch { repository.sendRapidFirePoll(contactId, poll) }
  }

  fun voteRapidFirePoll(messageId: String, optionIndex: Int) {
    viewModelScope.launch { repository.voteRapidFirePoll(messageId, optionIndex) }
  }

  fun sendSecretNote(contactId: String, secretText: String) {
    viewModelScope.launch { repository.sendSecretNote(contactId, secretText) }
  }

  fun revealSecretNote(messageId: String) {
    viewModelScope.launch { repository.revealSecretNote(messageId) }
  }

  fun createAndSendCustomSticker(
    contactId: String,
    sourceUri: Uri,
    borderStyle: StickerBorderStyle,
    onComplete: (Boolean) -> Unit
  ) {
    viewModelScope.launch {
      val result = StickerProcessor.createStickerFromUri(
        context = getApplication(),
        uri = sourceUri,
        borderStyle = borderStyle
      )
      if (result.isSuccess) {
        val sent = repository.sendCustomStickerBytes(contactId, result.getOrThrow())
        onComplete(sent.isSuccess)
        if (sent.isFailure) _toastEvents.tryEmit("Could not encrypt custom sticker")
      } else {
        onComplete(false)
        _toastEvents.tryEmit("Could not crop selected photo")
      }
    }
  }

  fun sendMediaUri(contactId: String, uri: Uri, isVideo: Boolean, isViewOnce: Boolean) {
    viewModelScope.launch {
      val result = repository.sendMediaAttachment(contactId, uri, isVideo, isViewOnce)
      if (result.isFailure) _toastEvents.tryEmit("Could not encrypt selected media (16 MB max)")
    }
  }

  fun sendCameraPhoto(contactId: String, bitmap: Bitmap, isViewOnce: Boolean) {
    viewModelScope.launch {
      val result = repository.sendCameraPhoto(contactId, bitmap, isViewOnce)
      if (result.isFailure) _toastEvents.tryEmit("Could not encrypt captured photo")
    }
  }

  fun sendAudioUri(contactId: String, uri: Uri, isViewOnce: Boolean) {
    viewModelScope.launch {
      val result = repository.sendAudioAttachment(contactId, uri, isViewOnce)
      if (result.isFailure) _toastEvents.tryEmit("Could not encrypt selected audio (16 MB max)")
    }
  }

  fun sendFileUri(contactId: String, uri: Uri) {
    viewModelScope.launch {
      val result = repository.sendFileAttachment(contactId, uri)
      if (result.isFailure) _toastEvents.tryEmit("Could not encrypt selected file (16 MB max)")
    }
  }

  fun startOrStopVoiceRecording(contactId: String, isViewOnce: Boolean) {
    if (_isRecordingVoice.value) {
      stopAmplitudePolling()
      val waveformSnapshot = _recordingWaveform.value
      val recorded = voiceNoteManager.stopRecordingAndReadBytes()
      _isRecordingVoice.value = false
      _isVoiceLocked.value = false
      _recordingWaveform.value = emptyList()
      _recordingElapsedSec.value = 0
      if (recorded != null) {
        viewModelScope.launch {
          val result = repository.sendVoiceNote(
            contactId = contactId,
            audioBytes = recorded.bytes,
            durationMs = recorded.durationMs,
            waveform = waveformSnapshot.ifEmpty { listOf(0.25f, 0.45f, 0.65f, 0.4f, 0.7f, 0.3f) },
            isViewOnce = isViewOnce
          )
          if (result.isFailure) _toastEvents.tryEmit("Could not encrypt voice note")
        }
      }
    } else {
      voiceNoteManager.stopPlayback()
      _playingMessageId.value = null
      val started = voiceNoteManager.startRecording()
      if (started.isSuccess) {
        _isRecordingVoice.value = true
        _isVoiceLocked.value = false
        _recordingWaveform.value = emptyList()
        _recordingElapsedSec.value = 0
        recordingStartedAtMs = System.currentTimeMillis()
        startAmplitudePolling()
      } else {
        _toastEvents.tryEmit("Microphone unavailable on this device")
      }
    }
  }

  fun lockVoiceRecording() {
    if (_isRecordingVoice.value) _isVoiceLocked.value = true
  }

  fun cancelVoiceRecording() {
    stopAmplitudePolling()
    voiceNoteManager.cancelRecording()
    _isRecordingVoice.value = false
    _isVoiceLocked.value = false
    _recordingWaveform.value = emptyList()
    _recordingElapsedSec.value = 0
  }

  private fun startAmplitudePolling() {
    stopAmplitudePolling()
    amplitudeJob = viewModelScope.launch {
      while (isActive && _isRecordingVoice.value) {
        val amp = voiceNoteManager.pollNormalizedAmplitude()
        _recordingWaveform.value = (_recordingWaveform.value + amp).takeLast(28)
        _recordingElapsedSec.value = ((System.currentTimeMillis() - recordingStartedAtMs) / 1000L).toInt()
        delay(85L)
      }
    }
  }

  private fun stopAmplitudePolling() {
    amplitudeJob?.cancel()
    amplitudeJob = null
  }

  fun cycleVoiceSpeed() {
    val next = _voiceSpeed.value.next()
    _voiceSpeed.value = next
    voiceNoteManager.updatePlaybackSpeed(next.factor)
  }

  fun toggleVoicePlayback(message: ChatMessage) {
    if (message.isConsumed) {
      _toastEvents.tryEmit("One-time voice note already shredded")
      return
    }
    if (_playingMessageId.value == message.id) {
      voiceNoteManager.stopPlayback()
      _playingMessageId.value = null
      if (message.isViewOnce) shredViewOnceMessage(message.id)
      return
    }
    viewModelScope.launch {
      val decrypted = repository.decryptMediaBytes(message)
      if (decrypted.isSuccess) {
        val bytes = decrypted.getOrThrow()
        _playingMessageId.value = message.id
        val playResult = voiceNoteManager.playDecryptedAudio(bytes, _voiceSpeed.value.factor) {
          _playingMessageId.value = null
          bytes.fill(0)
          if (message.isViewOnce) shredViewOnceMessage(message.id)
        }
        if (playResult.isFailure) {
          _playingMessageId.value = null
          bytes.fill(0)
          _toastEvents.tryEmit("Unable to play encrypted voice note")
        }
      } else {
        _toastEvents.tryEmit("Voice note key rotated or already shredded")
      }
    }
  }

  suspend fun loadDecryptedThumbnail(message: ChatMessage): Bitmap? = withContext(Dispatchers.IO) {
    if (message.isConsumed) return@withContext null
    if (!message.isViewOnce) {
      decryptedBitmapCache.get(message.id)?.let { return@withContext it }
    }
    val bytes = repository.decryptMediaBytes(message).getOrNull() ?: return@withContext null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val maxPx = if (message.isViewOnce) 960 else devicePerf.maxThumbnailPx
    var inSample = 1
    while (bounds.outWidth / inSample > maxPx || bounds.outHeight / inSample > maxPx) {
      inSample *= 2
    }
    val opts = BitmapFactory.Options().apply {
      inSampleSize = inSample
      // RGB_565 uses 50% less RAM than ARGB_8888 for photo thumbnails
      if (message.type != com.example.domain.model.MessageType.STICKER && !message.isViewOnce) {
        inPreferredConfig = Bitmap.Config.RGB_565
      }
    }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    bytes.fill(0)
    if (bitmap != null && !message.isViewOnce) {
      decryptedBitmapCache.put(message.id, bitmap)
    }
    bitmap
  }

  fun shredViewOnceMessage(messageId: String) {
    viewModelScope.launch {
      decryptedBitmapCache.remove(messageId)
      repository.consumeAndShredViewOnce(messageId)
    }
  }

  fun simulateIncomingMessage(contactId: String) {
    viewModelScope.launch { repository.simulateIncomingPeerMessage(contactId) }
  }

  fun addContact(
    vaultId: String,
    alias: String,
    mutualAccepted: Boolean = false,
    onResult: (Result<VaultContact>) -> Unit
  ) {
    viewModelScope.launch {
      onResult(
        repository.addContact(
          rawVaultId = vaultId,
          alias = alias,
          verified = mutualAccepted,
          isAccepted = mutualAccepted,
          isMutual = mutualAccepted
        )
      )
    }
  }

  fun setContactMutualAccepted(vaultId: String, mutualAccepted: Boolean) {
    viewModelScope.launch {
      repository.setContactMutualAccepted(vaultId, mutualAccepted)
      _toastEvents.tryEmit(
        if (mutualAccepted) "Peer marked mutual & accepted" else "Mutual status revoked"
      )
    }
  }

  fun deleteContactAndThread(vaultId: String) {
    viewModelScope.launch {
      decryptedBitmapCache.evictAll()
      repository.deleteContactAndThread(vaultId)
    }
  }

  fun updateContactTimer(vaultId: String, timer: AutoDestructTimer) {
    viewModelScope.launch { repository.updateContactTimer(vaultId, timer) }
  }

  fun updateContactTransport(vaultId: String, mode: TransportMode) {
    viewModelScope.launch { repository.updateContactTransport(vaultId, mode) }
  }

  fun setContactVerified(vaultId: String, verified: Boolean) {
    viewModelScope.launch {
      repository.setContactVerified(vaultId, verified)
      _toastEvents.tryEmit(if (verified) "Safety Number verified" else "Verification cleared")
    }
  }

  fun setDefaultTimer(timer: AutoDestructTimer) {
    viewModelScope.launch { repository.setDefaultTimer(timer) }
  }

  fun setTransportMode(mode: TransportMode) {
    viewModelScope.launch { repository.setTransportMode(mode) }
  }

  fun setAutoLockOnBackground(enabled: Boolean) {
    viewModelScope.launch { repository.setAutoLockOnBackground(enabled) }
  }

  fun setAutoLockTimeout(timeout: AutoLockTimeout) {
    viewModelScope.launch { repository.setAutoLockTimeout(timeout) }
  }

  fun setBiometricEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.setBiometricEnabled(enabled) }
  }

  fun setSilentSoundEmojis(silent: Boolean) {
    viewModelScope.launch { repository.setSilentSoundEmojis(silent) }
  }

  fun updateVaultPin(newPin: String, onResult: (Boolean) -> Unit) {
    viewModelScope.launch { onResult(repository.setVaultPin(newPin)) }
  }

  fun updateDuressPin(duressPin: String, onResult: (Boolean) -> Unit) {
    viewModelScope.launch { onResult(repository.setDuressPin(duressPin)) }
  }

  fun clearDuressPin() {
    viewModelScope.launch {
      repository.clearDuressPin()
      _toastEvents.tryEmit("Duress PIN disabled")
    }
  }

  fun flushRelayQueue() {
    viewModelScope.launch {
      repository.flushRelayQueue()
      _toastEvents.tryEmit("Ephemeral relay queue purged")
    }
  }

  fun executeManualPanicWipe() {
    viewModelScope.launch {
      stopAmplitudePolling()
      voiceNoteManager.release()
      decryptedBitmapCache.evictAll()
      repository.executePanicWipe(isDuressTrigger = false)
      _wipeUnlockedSignal.tryEmit(Unit)
      _toastEvents.tryEmit("Vault shredded & hardware key rotated")
    }
  }

  fun computeFingerprint(material: String): String = repository.computeFingerprint(material)
  fun generateInviteCode(vaultId: String): String = repository.generateInviteCode(vaultId)
  fun computeSafetyNumber(localVaultId: String, remoteVaultId: String): String =
    repository.computeSafetyNumber(localVaultId, remoteVaultId)
  fun isKeystoreActive(): Boolean = repository.isKeystoreActive()
  fun isValidVaultId(id: String): Boolean = repository.isValidVaultId(id)

  override fun onCleared() {
    super.onCleared()
    stopAmplitudePolling()
    voiceNoteManager.release()
    soundEmojiEngine.release()
    decryptedBitmapCache.evictAll()
  }
}
