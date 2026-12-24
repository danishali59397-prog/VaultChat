package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.core.media.SoundEmojiEngine
import com.example.core.media.StickerProcessor
import com.example.core.media.VoiceNoteManager
import com.example.core.network.NetworkMonitor
import com.example.core.perf.DevicePerfProfile
import com.example.core.runtime.VaultTransportHub
import com.example.core.security.AppDisguiseManager
import com.example.core.security.LockGatePrefs
import com.example.core.security.LockGateSnapshot
import com.example.core.security.ShakeSensitivity
import com.example.core.security.StealthNotificationHelper
import com.example.core.update.AppUpdateDialogState
import com.example.core.update.AppUpdateInfo
import com.example.core.update.AppUpdateManager
import com.example.core.update.UpdateCheckResult
import java.io.File
import com.example.data.local.PinCheckResult
import com.example.data.local.VaultSecuritySettings
import com.example.data.transport.P2pTransferProgress
import com.example.data.transport.PeerP2pState
import com.example.data.transport.TransportConnectionState
import com.example.domain.model.AppDisguiseMode
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.BuiltInSticker
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatStorageSummary
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.ConversationSummary
import com.example.domain.model.DeliveryState
import com.example.domain.model.MastiCard
import com.example.domain.model.MessageType
import com.example.domain.model.PendingMediaUpload
import com.example.domain.model.PersonalVaultMedia
import com.example.domain.model.PersonalVaultState
import com.example.domain.model.RapidFirePoll
import com.example.domain.model.SoundEmoji
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.StealthNotificationConfig
import com.example.domain.model.StickerBorderStyle
import com.example.domain.model.TransportMode
import com.example.domain.model.VaultContact
import com.example.domain.model.VaultStatusUpdate
import com.example.domain.model.VibrationPattern
import com.example.domain.model.VoiceChangerPreset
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import java.util.UUID
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VoicePreviewState(
  val contactId: String,
  val bytes: ByteArray,
  val durationMs: Long,
  val waveform: List<Float>,
  val isViewOnce: Boolean,
  val isPlaying: Boolean = false,
  val progress: Float = 0f,
  val voicePreset: VoiceChangerPreset = VoiceChangerPreset.NORMAL
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is VoicePreviewState) return false
    return contactId == other.contactId &&
      durationMs == other.durationMs &&
      isViewOnce == other.isViewOnce &&
      isPlaying == other.isPlaying &&
      progress == other.progress &&
      voicePreset == other.voicePreset &&
      waveform == other.waveform &&
      bytes.contentEquals(other.bytes)
  }

  override fun hashCode(): Int {
    var result = contactId.hashCode()
    result = 31 * result + durationMs.hashCode()
    result = 31 * result + isViewOnce.hashCode()
    result = 31 * result + isPlaying.hashCode()
    result = 31 * result + progress.hashCode()
    result = 31 * result + voicePreset.hashCode()
    result = 31 * result + waveform.hashCode()
    result = 31 * result + bytes.contentHashCode()
    return result
  }
}

sealed interface LockUiState {
  data object Initializing : LockUiState
  data class SetupPin(val entered: String = "", val firstPin: String? = null, val error: String? = null) : LockUiState
  data class Locked(val entered: String = "", val failedAttempts: Int = 0, val error: String? = null) : LockUiState
  data object Unlocked : LockUiState
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {

  private val devicePerf = DevicePerfProfile.detect(application)
  private val transportHub = VaultTransportHub.get(application)
  private val networkMonitor = transportHub.networkMonitor
  private val repository = transportHub.repository
  private val voiceNoteManager = VoiceNoteManager(application)
  private val soundEmojiEngine = SoundEmojiEngine(application)
  val myVaultId: StateFlow<String> = transportHub.myVaultId

  private val initialGate: LockGateSnapshot = LockGatePrefs.read(application)
  private val initialDisguiseMode: AppDisguiseMode = AppDisguiseMode.fromId(initialGate.selectedDisguiseModeId)
  private val initialSettings = VaultSecuritySettings(
    hasVaultPin = initialGate.hasVaultPin,
    autoLockOnBackground = initialGate.lockOnBackground,
    biometricEnabled = initialGate.biometricEnabled,
    themePreset = VaultThemePreset.fromId(initialGate.themePresetId),
    bubbleAccent = BubbleAccentPreset.fromId(initialGate.bubbleAccentId),
    disguiseMode = initialDisguiseMode,
    calculatorLockEnabled = initialGate.calculatorDisguiseEnabled || initialDisguiseMode == AppDisguiseMode.CALCULATOR,
    panicWipeEnabled = initialGate.panicWipeEnabled,
    appLockEnabled = initialGate.appLockEnabled,
    shakeToPanicEnabled = initialGate.shakeLockEnabled,
    shakeSensitivity = initialGate.shakeSensitivity
  )

  val settings: StateFlow<VaultSecuritySettings> = repository.settings
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initialSettings)

  val connectionState: StateFlow<TransportConnectionState> = repository.connectionState
  val peerP2pStates: StateFlow<Map<String, PeerP2pState>> = repository.peerP2pStates
  val p2pTransferProgress: StateFlow<Map<String, P2pTransferProgress>> = repository.p2pTransferProgress
  val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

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

  val personalVaultState: StateFlow<PersonalVaultState> = repository.personalVaultState

  private val _storageSummaries = MutableStateFlow<List<ChatStorageSummary>>(emptyList())
  val storageSummaries: StateFlow<List<ChatStorageSummary>> = _storageSummaries.asStateFlow()

  private val _isDecoySession = MutableStateFlow(false)
  val isDecoySession: StateFlow<Boolean> = _isDecoySession.asStateFlow()

  private val _lockGate = MutableStateFlow(initialGate)
  val lockGate: StateFlow<LockGateSnapshot> = _lockGate.asStateFlow()

  private val _isLocked = MutableStateFlow(_lockGate.value.mustStartLocked)
  val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

  // Synchronous main-thread Compose state so Frame 0 hard-cuts to Lock/Disguise with zero Flow lag
  var isLockedImmediate by mutableStateOf(_lockGate.value.mustStartLocked)
    private set

  private fun setLockedState(locked: Boolean) {
    isLockedImmediate = locked
    _isLocked.value = locked
  }

  // Tracks whether the user has unlocked the real vault at least once in this process so NavHost
  // stays mounted behind the opaque lock overlay across app switches (zero teardown/black flash).
  private val _hasUnlockedRealSession = MutableStateFlow(!_lockGate.value.mustStartLocked)
  val hasUnlockedRealSession: StateFlow<Boolean> = _hasUnlockedRealSession.asStateFlow()

  private val _hasSeenWelcomeGuide = MutableStateFlow(LockGatePrefs.hasSeenWelcomeGuide(application))
  val hasSeenWelcomeGuide: StateFlow<Boolean> = _hasSeenWelcomeGuide.asStateFlow()

  fun markWelcomeGuideSeen() {
    if (!_hasSeenWelcomeGuide.value) {
      LockGatePrefs.setHasSeenWelcomeGuide(getApplication(), true)
      _hasSeenWelcomeGuide.value = true
    }
  }

  @Volatile
  private var isVerifyingPin: Boolean = false

  private val _lockState = MutableStateFlow<LockUiState>(
    when {
      !_lockGate.value.mustStartLocked -> LockUiState.Unlocked
      _lockGate.value.selectedDisguiseModeId != AppDisguiseMode.VAULTCHAT.id -> LockUiState.Locked()
      _lockGate.value.calculatorDisguiseEnabled -> LockUiState.Locked()
      _lockGate.value.hasVaultPin -> LockUiState.Locked()
      else -> LockUiState.Initializing
    }
  )
  val lockState: StateFlow<LockUiState> = _lockState.asStateFlow()

  private val _isRecordingVoice = MutableStateFlow(false)
  val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

  private val _isVoiceLocked = MutableStateFlow(false)
  val isVoiceLocked: StateFlow<Boolean> = _isVoiceLocked.asStateFlow()

  private val _isRecordingPaused = MutableStateFlow(false)
  val isRecordingPaused: StateFlow<Boolean> = _isRecordingPaused.asStateFlow()

  private val _voicePreview = MutableStateFlow<VoicePreviewState?>(null)
  val voicePreview: StateFlow<VoicePreviewState?> = _voicePreview.asStateFlow()

  private val _recordingWaveform = MutableStateFlow<List<Float>>(emptyList())
  val recordingWaveform: StateFlow<List<Float>> = _recordingWaveform.asStateFlow()

  private val _recordingElapsedSec = MutableStateFlow(0)
  val recordingElapsedSec: StateFlow<Int> = _recordingElapsedSec.asStateFlow()

  private val _playingMessageId = MutableStateFlow<String?>(null)
  val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

  private val _playbackProgress = MutableStateFlow(0f)
  val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

  private val _voiceSpeed = MutableStateFlow(VoiceSpeed.X1)
  val voiceSpeed: StateFlow<VoiceSpeed> = _voiceSpeed.asStateFlow()

  private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

  private val _wipeUnlockedSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  val wipeUnlockedSignal: SharedFlow<Unit> = _wipeUnlockedSignal.asSharedFlow()

  private var amplitudeJob: Job? = null
  private var playbackProgressJob: Job? = null
  private var draftJob: Job? = null

  @Volatile
  private var backgroundedAtMs: Long = 0L

  @Volatile
  private var identityReady: Boolean = false

  // Persistent in-memory caches so active chat header, messages & wallpaper render on Frame 1 with zero flicker
  private val cachedContacts = java.util.concurrent.ConcurrentHashMap<String, VaultContact>()
  private val cachedMessages = java.util.concurrent.ConcurrentHashMap<String, List<ChatMessage>>()
  private val cachedChatThemes = java.util.concurrent.ConcurrentHashMap<String, ChatThemeConfig>()
  private var prewarmJob: Job? = null
  private var maintenanceJob: Job? = null
  private var activeChatPollJob: Job? = null
  private var outboxRetryJob: Job? = null
  @Volatile
  private var activeChatPeerId: String? = null

  private val _pendingMediaUploads = MutableStateFlow<Map<String, List<PendingMediaUpload>>>(emptyMap())
  val pendingMediaUploads: StateFlow<Map<String, List<PendingMediaUpload>>> = _pendingMediaUploads.asStateFlow()

  private val _optimisticTextMessages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
  // Real-time stream cache populated directly by VaultRepository on receive so open chats update instantaneously
  private val _liveIncomingByPeer = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
  private val _pendingNotificationChatId = MutableStateFlow<String?>(null)
  val pendingNotificationChatId: StateFlow<String?> = _pendingNotificationChatId.asStateFlow()

  private val _updateDialogState = MutableStateFlow<AppUpdateDialogState>(AppUpdateDialogState.Hidden)
  val updateDialogState: StateFlow<AppUpdateDialogState> = _updateDialogState.asStateFlow()

  private val _isCheckingUpdate = MutableStateFlow(false)
  val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

  private var updateDownloadJob: Job? = null
  @Volatile
  private var pendingInstallApk: File? = null
  @Volatile
  private var awaitingUnknownSourcesPermission = false

  // Byte-sized LRU cache scaled to device RAM (3 MB on <4GB phones, 8 MB otherwise)
  private val decryptedBitmapCache = object : LruCache<String, Bitmap>(devicePerf.bitmapCacheMaxBytes) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
  }

  init {
    transportHub.isVaultLocked = _isLocked.value
    transportHub.isDecoySession = _isDecoySession.value
    transportHub.ensureStarted()
    viewModelScope.launch {
      transportHub.toastEvents.collect { _toastEvents.tryEmit(it) }
    }
    viewModelScope.launch {
      _isLocked.collect { transportHub.isVaultLocked = it }
    }
    viewModelScope.launch {
      _isDecoySession.collect { transportHub.isDecoySession = it }
    }
    viewModelScope.launch(Dispatchers.IO) {
      repository.liveIncomingMessages.collect { incoming ->
        val peerKey = incoming.contactId.trim().uppercase()
        if (peerKey.isBlank()) return@collect
        val currentMap = _liveIncomingByPeer.value
        val existingList = currentMap[peerKey].orEmpty()
        if (existingList.none { it.id == incoming.id }) {
          val updated = (existingList + incoming).takeLast(40)
          _liveIncomingByPeer.value = currentMap + (peerKey to updated)
        }
      }
    }
    startBackgroundMaintenanceLoop()
    viewModelScope.launch(Dispatchers.IO) {
      AppUpdateManager.cleanupOldApks(getApplication())
      checkForUpdates(manual = false)
    }
    viewModelScope.launch(Dispatchers.IO) {
      transportHub.identityReady.first { it }
      identityReady = true
      val current = repository.settings.first()
      if (current.vaultId.isNotBlank()) {
        transportHub.refreshCanonicalVaultId(current.vaultId)
      }
      val resolvedModeId = when {
        current.disguiseMode != AppDisguiseMode.VAULTCHAT -> current.disguiseMode.id
        current.calculatorLockEnabled -> AppDisguiseMode.CALCULATOR.id
        else -> AppDisguiseMode.VAULTCHAT.id
      }
      val updatedGate = LockGateSnapshot(
        appLockEnabled = current.appLockEnabled,
        calculatorDisguiseEnabled = current.calculatorLockEnabled || current.disguiseMode == AppDisguiseMode.CALCULATOR,
        selectedDisguiseModeId = resolvedModeId,
        lockOnBackground = current.autoLockOnBackground,
        shakeLockEnabled = current.shakeToPanicEnabled,
        shakeSensitivity = current.shakeSensitivity,
        hasVaultPin = current.hasVaultPin,
        panicWipeEnabled = current.panicWipeEnabled,
        biometricEnabled = current.biometricEnabled,
        themePresetId = current.themePreset.id,
        bubbleAccentId = current.bubbleAccent.id
      )
      _lockGate.value = updatedGate
      if (_lockState.value is LockUiState.Initializing) {
        if (!current.appLockEnabled && !updatedGate.calculatorDisguiseEnabled && resolvedModeId == AppDisguiseMode.VAULTCHAT.id) {
          transportHub.isVaultLocked = false
          _hasUnlockedRealSession.value = true
          setLockedState(false)
          _lockState.value = LockUiState.Unlocked
          prewarmActiveChats()
        } else if (current.hasVaultPin || updatedGate.calculatorDisguiseEnabled || resolvedModeId != AppDisguiseMode.VAULTCHAT.id) {
          transportHub.isVaultLocked = true
          setLockedState(true)
          _lockState.value = LockUiState.Locked()
        } else {
          transportHub.isVaultLocked = true
          setLockedState(true)
          _lockState.value = LockUiState.SetupPin()
        }
      } else if (!_isLocked.value && _lockState.value is LockUiState.Unlocked) {
        prewarmActiveChats()
      }
    }
  }

  fun onNotificationChatRequested(chatId: String?) {
    val clean = chatId?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: return
    _pendingNotificationChatId.value = clean
  }

  fun consumePendingNotificationChat() {
    _pendingNotificationChatId.value = null
  }

  fun connectPeerP2p(peerVcId: String, forceOffer: Boolean = false) {
    if (forceOffer) {
      repository.connectPeerP2p(peerVcId, forceOffer = true)
    } else {
      repository.retryPeerP2p(peerVcId)
    }
  }

  fun retryAllDisconnectedP2p() {
    val peerIds = contacts.value.map { it.vaultId }.filter { it.isNotBlank() }
    if (peerIds.isNotEmpty()) {
      repository.retryDisconnectedPeers(peerIds)
    }
  }

  private fun startBackgroundMaintenanceLoop() {
    if (maintenanceJob?.isActive == true) return
    maintenanceJob = viewModelScope.launch {
      while (isActive) {
        delay(5_000L)
        repository.purgeExpiredMessages()
        if (networkMonitor.isCurrentlyOnline()) {
          val flushed = repository.flushOfflineOutbox()
          if (flushed > 0) {
            _toastEvents.tryEmit("$flushed queued message(s) sent")
          }
          val sent = repository.dispatchDueScheduledMessages()
          if (sent > 0) {
            _toastEvents.tryEmit("$sent scheduled encrypted message sent")
          }
        }
      }
    }
  }

  private fun stopBackgroundMaintenanceLoop() {
    maintenanceJob?.cancel()
    maintenanceJob = null
  }

  fun setActiveChatPeer(peerId: String?) {
    val clean = peerId?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
    activeChatPeerId = clean
    transportHub.activeChatPeerId = clean
    if (clean == null) {
      stopActiveChatPolling()
    } else {
      startActiveChatPolling()
      triggerCatchUpSyncForPeer(clean)
    }
  }

  private fun triggerCatchUpSyncForPeer(peerKey: String) {
    viewModelScope.launch(Dispatchers.IO) {
      transportHub.identityReady.first { it }
      if (networkMonitor.isCurrentlyOnline()) {
        if (!repository.isRtdbConnected()) {
          repository.connectRtdbAndRegister()
        }
        val notifs = repository.pollInboxNow()
        notifs.forEach { transportHub.maybeNotifyIncoming(it) }
        repository.flushOfflineOutboxForPeer(peerKey)
      }
    }
  }

  private fun scheduleOutboxRetryBurst() {
    if (outboxRetryJob?.isActive == true) return
    outboxRetryJob = viewModelScope.launch(Dispatchers.IO) {
      val delaysMs = longArrayOf(1_500L, 3_500L, 8_000L)
      for (waitMs in delaysMs) {
        delay(waitMs)
        if (!networkMonitor.isCurrentlyOnline()) continue
        if (!repository.isRtdbConnected()) {
          repository.connectRtdbAndRegister()
        }
        val flushed = repository.flushOfflineOutbox()
        if (flushed > 0) {
          val notifs = repository.pollInboxNow()
          notifs.forEach { transportHub.maybeNotifyIncoming(it) }
        }
      }
    }
  }

  private fun startActiveChatPolling() {
    if (activeChatPollJob?.isActive == true) return
    activeChatPollJob = viewModelScope.launch(Dispatchers.IO) {
      while (isActive && activeChatPeerId != null) {
        if (identityReady && !_isLocked.value && networkMonitor.isCurrentlyOnline()) {
          if (!repository.isRtdbConnected()) {
            repository.connectRtdbAndRegister()
          }
          if (repository.isRtdbConnected()) {
            val notifs = repository.pollInboxNow()
            notifs.forEach { transportHub.maybeNotifyIncoming(it) }
          }
        }
        delay(850L)
      }
    }
  }

  private fun stopActiveChatPolling() {
    activeChatPollJob?.cancel()
    activeChatPollJob = null
  }

  private fun triggerImmediateInboxPoll() {
    viewModelScope.launch(Dispatchers.IO) {
      if (identityReady && networkMonitor.isCurrentlyOnline()) {
        if (!repository.isRtdbConnected()) {
          repository.connectRtdbAndRegister()
        }
        if (repository.isRtdbConnected()) {
          val notifs = repository.pollInboxNow()
          notifs.forEach { transportHub.maybeNotifyIncoming(it) }
        }
      }
    }
  }

  @Volatile
  private var suppressAutoLockUntilMs: Long = 0L

  fun suppressAutoLockForSystemPicker() {
    suppressAutoLockUntilMs = System.currentTimeMillis() + 180_000L
  }

  fun isAutoLockSuppressed(): Boolean = System.currentTimeMillis() < suppressAutoLockUntilMs

  fun primeLockGate(snapshot: LockGateSnapshot) {
    _lockGate.value = snapshot
    if (snapshot.mustStartLocked && _lockState.value is LockUiState.Initializing) {
      setLockedState(true)
      _lockState.value = if (
        snapshot.hasVaultPin ||
        snapshot.calculatorDisguiseEnabled ||
        snapshot.selectedDisguiseModeId != AppDisguiseMode.VAULTCHAT.id
      ) {
        LockUiState.Locked()
      } else {
        LockUiState.Initializing
      }
    }
  }

  /**
   * Called synchronously from MainActivity.onStart() and onNewIntent() so any disguise
   * alias launch (Notepad, Clock, Calculator) or warm resume after timeout locks BEFORE
   * Compose renders a single visible frame.
   */
  fun onAppStarted() {
    val latestGate = LockGatePrefs.read(getApplication())
    _lockGate.value = latestGate
    val now = System.currentTimeMillis()
    if (now < suppressAutoLockUntilMs) return
    val bgAt = backgroundedAtMs
    if (bgAt > 0L) {
      val elapsed = now - bgAt
      val mustRelock = latestGate.isDisguiseActive ||
        (latestGate.appLockEnabled && latestGate.lockOnBackground && elapsed >= settings.value.autoLockTimeout.millis)
      if (mustRelock && !_isLocked.value) {
        backgroundedAtMs = 0L
        lockVaultNow()
      }
    } else if (latestGate.isDisguiseActive && !_hasUnlockedRealSession.value && !_isLocked.value) {
      lockVaultNow()
    }
  }

  /**
   * Called synchronously from MainActivity.onPause() so the lock gate flips BEFORE
   * Android captures the Recents thumbnail or displays any frame on resume.
   */
  fun onAppPaused() {
    val now = System.currentTimeMillis()
    if (now < suppressAutoLockUntilMs) {
      return
    }
    val gate = _lockGate.value
    val shouldLockForBg = gate.isDisguiseActive || (gate.lockOnBackground && gate.appLockEnabled)
    if (!shouldLockForBg || _isLocked.value) return
    if (gate.isDisguiseActive || settings.value.autoLockTimeout == AutoLockTimeout.IMMEDIATE) {
      backgroundedAtMs = 0L
      lockVaultNow()
    } else if (backgroundedAtMs == 0L) {
      backgroundedAtMs = now
    }
  }

  fun onAppBackgrounded() {
    val now = System.currentTimeMillis()
    if (now < suppressAutoLockUntilMs) {
      suppressAutoLockUntilMs = 0L
      return
    }
    val gate = _lockGate.value
    val shouldLockForBg = gate.isDisguiseActive || (gate.lockOnBackground && gate.appLockEnabled)
    if (shouldLockForBg && !_isLocked.value) {
      if (gate.isDisguiseActive || settings.value.autoLockTimeout == AutoLockTimeout.IMMEDIATE) {
        backgroundedAtMs = 0L
        lockVaultNow()
      } else if (backgroundedAtMs == 0L) {
        backgroundedAtMs = now
      }
    }
    stopBackgroundMaintenanceLoop()
    stopActiveChatPolling()
    transportHub.onAppBackgrounded()
  }

  fun onAppResumed() {
    suppressAutoLockUntilMs = 0L
    startBackgroundMaintenanceLoop()
    if (activeChatPeerId != null && !_isLocked.value) {
      startActiveChatPolling()
    }
    transportHub.onAppResumed()
    val bgAt = backgroundedAtMs
    if (bgAt != 0L) {
      backgroundedAtMs = 0L
      val gate = _lockGate.value
      val shouldLockForBg = gate.isDisguiseActive || (gate.appLockEnabled && gate.lockOnBackground)
      if (shouldLockForBg && !_isLocked.value) {
        val elapsed = System.currentTimeMillis() - bgAt
        if (gate.isDisguiseActive || elapsed >= settings.value.autoLockTimeout.millis) {
          lockVaultNow()
        }
      }
    }
    if (awaitingUnknownSourcesPermission) {
      val apk = pendingInstallApk
      val currentUpdate = _updateDialogState.value
      if (apk != null && apk.exists() &&
        currentUpdate is AppUpdateDialogState.ReadyToInstall &&
        AppUpdateManager.canInstallPackages(getApplication())
      ) {
        awaitingUnknownSourcesPermission = false
        triggerApkInstallOrPermission(currentUpdate.info, apk)
      }
    }
  }

  fun checkForUpdates(manual: Boolean) {
    if (_isCheckingUpdate.value) return
    val currentState = _updateDialogState.value
    if (currentState is AppUpdateDialogState.Downloading) return
    _isCheckingUpdate.value = true
    viewModelScope.launch(Dispatchers.IO) {
      try {
        when (val result = AppUpdateManager.checkForUpdate()) {
          is UpdateCheckResult.UpdateAvailable -> {
            _updateDialogState.value = AppUpdateDialogState.Available(result.info)
          }
          UpdateCheckResult.UpToDate -> {
            if (manual) {
              _toastEvents.tryEmit("You're on the latest version (v${BuildConfig.VERSION_NAME})")
            }
          }
          UpdateCheckResult.Failed -> {
            if (manual) {
              _toastEvents.tryEmit("Could not check for updates")
            }
          }
        }
      } finally {
        _isCheckingUpdate.value = false
      }
    }
  }

  fun dismissUpdateDialog() {
    updateDownloadJob?.cancel()
    updateDownloadJob = null
    awaitingUnknownSourcesPermission = false
    _updateDialogState.value = AppUpdateDialogState.Hidden
  }

  fun startUpdateDownload() {
    val info = when (val s = _updateDialogState.value) {
      is AppUpdateDialogState.Available -> s.info
      is AppUpdateDialogState.Error -> s.info
      else -> return
    }
    updateDownloadJob?.cancel()
    _updateDialogState.value = AppUpdateDialogState.Downloading(
      info = info,
      progressPercent = 0,
      downloadedBytes = 0L,
      totalBytes = -1L
    )
    updateDownloadJob = viewModelScope.launch(Dispatchers.IO) {
      val result = AppUpdateManager.downloadApk(
        context = getApplication(),
        apkUrl = info.apkUrl
      ) { percent, downloaded, total ->
        _updateDialogState.value = AppUpdateDialogState.Downloading(
          info = info,
          progressPercent = percent,
          downloadedBytes = downloaded,
          totalBytes = total
        )
      }
      result.fold(
        onSuccess = { apkFile ->
          pendingInstallApk = apkFile
          withContext(Dispatchers.Main) {
            triggerApkInstallOrPermission(info, apkFile)
          }
        },
        onFailure = { error ->
          if (error is kotlinx.coroutines.CancellationException) {
            throw error
          }
          _updateDialogState.value = AppUpdateDialogState.Error(
            info = info,
            message = "Download failed. Check your connection and try again."
          )
        }
      )
    }
  }

  fun triggerReadyUpdateInstall() {
    val state = _updateDialogState.value as? AppUpdateDialogState.ReadyToInstall ?: return
    if (!state.apkFile.exists()) {
      _updateDialogState.value = AppUpdateDialogState.Available(state.info)
      return
    }
    triggerApkInstallOrPermission(state.info, state.apkFile)
  }

  private fun triggerApkInstallOrPermission(info: AppUpdateInfo, apkFile: File) {
    val app = getApplication<Application>()
    suppressAutoLockForSystemPicker()
    if (!AppUpdateManager.canInstallPackages(app)) {
      awaitingUnknownSourcesPermission = true
      _updateDialogState.value = AppUpdateDialogState.ReadyToInstall(
        info = info,
        apkFile = apkFile,
        awaitingPermission = true
      )
      runCatching {
        app.startActivity(AppUpdateManager.buildUnknownSourcesIntent(app))
      }.onFailure {
        awaitingUnknownSourcesPermission = false
        _updateDialogState.value = AppUpdateDialogState.Error(
          info = info,
          message = "Open Settings and allow installing unknown apps for VaultChat."
        )
      }
      return
    }
    awaitingUnknownSourcesPermission = false
    _updateDialogState.value = AppUpdateDialogState.ReadyToInstall(
      info = info,
      apkFile = apkFile,
      awaitingPermission = false
    )
    runCatching {
      app.startActivity(AppUpdateManager.buildInstallApkIntent(app, apkFile))
    }.onFailure {
      _updateDialogState.value = AppUpdateDialogState.Error(
        info = info,
        message = "Could not open the Android installer for this APK."
      )
    }
  }

  fun unlockViaBiometric() {
    if (_lockState.value is LockUiState.Locked) {
      backgroundedAtMs = 0L
      transportHub.isDecoySession = false
      transportHub.isVaultLocked = false
      _isDecoySession.value = false
      _hasUnlockedRealSession.value = true
      _lockState.value = LockUiState.Unlocked
      setLockedState(false)
      prewarmActiveChats()
    }
  }

  /**
   * Flips isLocked=true synchronously on the calling (main) thread FIRST so the very next
   * frame covers every screen instantly with zero delay. Keeps the NavHost & in-memory chat
   * snapshot intact behind the opaque lock overlay so unlock/resume is 1-frame instant without
   * flashing an empty screen or recreating the navigation graph. Sensitive caches are still
   * completely shredded on Decoy unlock and Panic/Duress wipe.
   */
  fun lockVaultNow() {
    val gate = _lockGate.value
    val hasPin = settings.value.hasVaultPin || gate.hasVaultPin || gate.calculatorDisguiseEnabled
    // 1. Synchronous fail-closed lock gate FIRST — zero work before this line!
    transportHub.isVaultLocked = true
    transportHub.isDecoySession = false
    setLockedState(true)
    _lockState.value = if (hasPin) LockUiState.Locked() else LockUiState.SetupPin()
    _isDecoySession.value = false
    _isRecordingVoice.value = false
    _isVoiceLocked.value = false
    _isRecordingPaused.value = false
    _playingMessageId.value = null
    _playbackProgress.value = 0f
    prewarmJob?.cancel()
    prewarmJob = null

    // 2. Async non-blocking teardown behind the already-visible Calculator / Lock screen
    viewModelScope.launch(Dispatchers.IO) {
      stopAmplitudePolling()
      stopPlaybackProgressPolling()
      discardVoicePreview()
      voiceNoteManager.release()
      _recordingWaveform.value = emptyList()
      _recordingElapsedSec.value = 0
      decryptedBitmapCache.evictAll()
      repository.clearEphemeralMediaCaches()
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
            if (isVerifyingPin) return
            isVerifyingPin = true
            viewModelScope.launch(Dispatchers.Default) {
              try {
                repository.setVaultPin(updated)
                LockGatePrefs.setHasVaultPin(getApplication(), true)
                _lockGate.value = _lockGate.value.copy(hasVaultPin = true)
                _hasUnlockedRealSession.value = true
                _lockState.value = LockUiState.Unlocked
                setLockedState(false)
              } finally {
                isVerifyingPin = false
              }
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
        if (current.entered.length >= 4 || isVerifyingPin) return
        val updated = current.entered + digit
        if (updated.length < 4) {
          _lockState.value = current.copy(entered = updated, error = null)
        } else {
          isVerifyingPin = true
          viewModelScope.launch(Dispatchers.Default) {
            try {
              when (repository.checkPin(updated)) {
                PinCheckResult.UNLOCKED -> {
                  backgroundedAtMs = 0L
                  _isDecoySession.value = false
                  _hasUnlockedRealSession.value = true
                  _lockState.value = LockUiState.Unlocked
                  setLockedState(false)
                  prewarmActiveChats()
                }
                PinCheckResult.DECOY_UNLOCK -> {
                  cachedContacts.clear()
                  cachedMessages.clear()
                  cachedChatThemes.clear()
                  _liveIncomingByPeer.value = emptyMap()
                  _hasUnlockedRealSession.value = false
                  _isDecoySession.value = true
                  _lockState.value = LockUiState.Unlocked
                  setLockedState(false)
                }
                PinCheckResult.DURESS_WIPE, PinCheckResult.PANIC_WIPE -> {
                  performEmergencyWipeInternal(isDuressTrigger = true)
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
            } finally {
              isVerifyingPin = false
            }
          }
        }
      }
      else -> Unit
    }
  }

  fun submitCalculatorSecretCode(
    rawDigits: String,
    onMatched: () -> Unit = {},
    onNotSecret: () -> Unit
  ) {
    if (rawDigits.length !in 4..8 || !rawDigits.all(Char::isDigit)) {
      onNotSecret()
      return
    }
    if (isVerifyingPin) return
    isVerifyingPin = true
    viewModelScope.launch(Dispatchers.Default) {
      try {
        when (repository.checkPin(rawDigits)) {
          PinCheckResult.UNLOCKED -> {
            withContext(Dispatchers.Main.immediate) { onMatched() }
            backgroundedAtMs = 0L
            _isDecoySession.value = false
            _hasUnlockedRealSession.value = true
            _lockState.value = LockUiState.Unlocked
            setLockedState(false)
            prewarmActiveChats()
          }
          PinCheckResult.DECOY_UNLOCK -> {
            withContext(Dispatchers.Main.immediate) { onMatched() }
            cachedContacts.clear()
            cachedMessages.clear()
            cachedChatThemes.clear()
            _liveIncomingByPeer.value = emptyMap()
            _hasUnlockedRealSession.value = false
            _isDecoySession.value = true
            _lockState.value = LockUiState.Unlocked
            setLockedState(false)
          }
          PinCheckResult.DURESS_WIPE, PinCheckResult.PANIC_WIPE -> {
            withContext(Dispatchers.Main.immediate) { onMatched() }
            performEmergencyWipeInternal(isDuressTrigger = true)
          }
          PinCheckResult.INVALID -> withContext(Dispatchers.Main.immediate) { onNotSecret() }
        }
      } finally {
        isVerifyingPin = false
      }
    }
  }

  fun triggerPanicWipeFromHeader() {
    if (!settings.value.panicWipeEnabled) return
    viewModelScope.launch {
      performEmergencyWipeInternal(isDuressTrigger = true)
      _toastEvents.tryEmit("Emergency wipe complete")
    }
  }

  private suspend fun performEmergencyWipeInternal(isDuressTrigger: Boolean) {
    stopAmplitudePolling()
    stopPlaybackProgressPolling()
    discardVoicePreview()
    voiceNoteManager.release()
    decryptedBitmapCache.evictAll()
    prewarmJob?.cancel()
    prewarmJob = null
    cachedContacts.clear()
    cachedMessages.clear()
    cachedChatThemes.clear()
    _liveIncomingByPeer.value = emptyMap()
    _pendingMediaUploads.value = emptyMap()
    _optimisticTextMessages.value = emptyMap()
    repository.clearEphemeralMediaCaches()
    _isDecoySession.value = false
    repository.executePanicWipe(isDuressTrigger = isDuressTrigger)
    _wipeUnlockedSignal.tryEmit(Unit)
    if (isDuressTrigger) {
      _hasUnlockedRealSession.value = true
      _lockState.value = LockUiState.Unlocked
      setLockedState(false)
    } else if (settings.value.hasVaultPin) {
      _hasUnlockedRealSession.value = false
      _lockState.value = LockUiState.Locked()
      setLockedState(true)
    } else {
      _hasUnlockedRealSession.value = false
      _lockState.value = LockUiState.SetupPin()
      setLockedState(true)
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

  fun getCachedContact(vaultId: String): VaultContact? {
    val key = vaultId.trim().uppercase()
    cachedContacts[key]?.let { return it }
    return contacts.value.firstOrNull { it.vaultId.trim().equals(key, ignoreCase = true) }?.also {
      cachedContacts[key] = it
    }
  }

  fun getCachedMessages(contactId: String): List<ChatMessage> =
    cachedMessages[contactId.trim().uppercase()].orEmpty()

  fun getCachedChatTheme(contactId: String): ChatThemeConfig =
    cachedChatThemes[contactId.trim().uppercase()] ?: globalChatTheme.value

  fun prewarmActiveChats() {
    if (_isLocked.value || _isDecoySession.value) return
    prewarmJob?.cancel()
    prewarmJob = viewModelScope.launch(Dispatchers.IO) {
      val allContacts = runCatching { repository.getAllContactsDecrypted() }.getOrNull().orEmpty()
      allContacts.forEach { contact ->
        if (!isActive || _isLocked.value || _isDecoySession.value) return@launch
        val key = contact.vaultId.uppercase()
        cachedContacts[key] = contact
        runCatching {
          val theme = repository.getChatThemeSnapshot(contact.vaultId)
          if (!_isLocked.value && !_isDecoySession.value) cachedChatThemes[key] = theme
        }
        runCatching {
          val recent = repository.getRecentMessagesSnapshot(contact.vaultId, 40)
          if (!_isLocked.value && !_isDecoySession.value) cachedMessages[key] = recent
        }
      }
    }
  }

  /**
   * Non-blocking Frame-1 cache lookup so Compose never blocks the main thread on Room/crypto.
   * When the cache is cold, Room's async Flow populates the thread on Dispatchers.IO while
   * ChatDetailScreen avoids flashing the empty E2EE banner.
   */
  fun preloadMessagesSync(contactId: String, limit: Int = 40): List<ChatMessage> {
    val key = contactId.trim().uppercase()
    if (key.isBlank() || _isDecoySession.value) return emptyList()
    return cachedMessages[key].orEmpty()
  }

  fun observeContact(vaultId: String): Flow<VaultContact?> {
    val key = vaultId.trim().uppercase()
    return repository.observeContact(key).onEach { found ->
      if (found != null) cachedContacts[key] = found
    }
  }

  private fun mergeOptimisticMessages(
    dbMessages: List<ChatMessage>,
    liveIncoming: List<ChatMessage>,
    optimistic: List<ChatMessage>,
    canonicalMyId: String
  ): List<ChatMessage> {
    val byId = LinkedHashMap<String, ChatMessage>(dbMessages.size + liveIncoming.size + optimistic.size)
    for (msg in dbMessages) {
      val resolved = if (msg.senderId.isNotBlank() && canonicalMyId.isNotBlank()) {
        msg.copy(isOutgoing = msg.senderId.equals(canonicalMyId, ignoreCase = true))
      } else {
        msg
      }
      byId[resolved.id] = resolved
    }
    for (msg in liveIncoming) {
      if (!byId.containsKey(msg.id)) {
        val resolved = if (msg.senderId.isNotBlank() && canonicalMyId.isNotBlank()) {
          msg.copy(isOutgoing = msg.senderId.equals(canonicalMyId, ignoreCase = true))
        } else {
          msg
        }
        byId[resolved.id] = resolved
      }
    }
    for (msg in optimistic) {
      if (!byId.containsKey(msg.id)) {
        byId[msg.id] = msg
      }
    }
    return byId.values.sortedWith(
      compareBy<ChatMessage> { it.createdAt }
        .thenBy { it.sequence }
        .thenBy { it.id }
    )
  }

  private fun prunePersistedLiveIncoming(peerKey: String, dbMessages: List<ChatMessage>) {
    val existingLive = _liveIncomingByPeer.value[peerKey] ?: return
    if (existingLive.isEmpty() || dbMessages.isEmpty()) return
    val dbIds = dbMessages.asSequence().map { it.id }.toHashSet()
    val remaining = existingLive.filterNot { it.id in dbIds }
    if (remaining.size != existingLive.size) {
      _liveIncomingByPeer.value = if (remaining.isEmpty()) {
        _liveIncomingByPeer.value - peerKey
      } else {
        _liveIncomingByPeer.value + (peerKey to remaining)
      }
    }
  }

  private fun prunePersistedOptimistic(peerKey: String, dbMessages: List<ChatMessage>) {
    val existingOpt = _optimisticTextMessages.value[peerKey] ?: return
    if (existingOpt.isEmpty() || dbMessages.isEmpty()) return
    val dbIds = dbMessages.asSequence().map { it.id }.toHashSet()
    val remaining = existingOpt.filterNot { it.id in dbIds }
    if (remaining.size != existingOpt.size) {
      _optimisticTextMessages.value = if (remaining.isEmpty()) {
        _optimisticTextMessages.value - peerKey
      } else {
        _optimisticTextMessages.value + (peerKey to remaining)
      }
    }
  }

  fun observeMessages(contactId: String): Flow<List<ChatMessage>> {
    val key = contactId.trim().uppercase()
    return combine(
      repository.observeMessages(key).onEach {
        prunePersistedLiveIncoming(key, it)
        prunePersistedOptimistic(key, it)
      },
      _liveIncomingByPeer,
      _optimisticTextMessages,
      myVaultId
    ) { list, liveMap, optMap, myId ->
      mergeOptimisticMessages(list, liveMap[key].orEmpty(), optMap[key].orEmpty(), myId)
    }
      .flowOn(Dispatchers.Default)
      .onEach { list ->
        if (list.isNotEmpty() || !cachedMessages.containsKey(key)) {
          cachedMessages[key] = list
        }
      }
  }

  fun observeRecentMessages(contactId: String, limit: Int): Flow<List<ChatMessage>> {
    val key = contactId.trim().uppercase()
    return combine(
      repository.observeRecentMessages(key, limit).onEach {
        prunePersistedLiveIncoming(key, it)
        prunePersistedOptimistic(key, it)
      },
      _liveIncomingByPeer,
      _optimisticTextMessages,
      myVaultId
    ) { list, liveMap, optMap, myId ->
      mergeOptimisticMessages(list, liveMap[key].orEmpty(), optMap[key].orEmpty(), myId)
    }
      .flowOn(Dispatchers.Default)
      .onEach { list ->
        if (list.isNotEmpty() || !cachedMessages.containsKey(key)) {
          cachedMessages[key] = list
        }
      }
  }

  fun observeMessageCount(contactId: String): Flow<Int> = repository.observeMessageCount(contactId.trim().uppercase())

  fun observeChatTheme(contactId: String): Flow<ChatThemeConfig> {
    val key = contactId.uppercase()
    return repository.observeChatTheme(contactId).onEach { cfg ->
      cachedChatThemes[key] = cfg
    }
  }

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
    replyPreview: String? = null,
    isSilent: Boolean = false
  ) {
    draftJob?.cancel()
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    val key = contactId.trim().uppercase()
    val messageId = UUID.randomUUID().toString()
    val tailTs = maxOf(
      cachedMessages[key]?.lastOrNull()?.createdAt ?: 0L,
      _liveIncomingByPeer.value[key]?.lastOrNull()?.createdAt ?: 0L,
      _optimisticTextMessages.value[key]?.lastOrNull()?.createdAt ?: 0L
    )
    // Monotonic timestamp guarantees optimistic -> Room -> Delivered never changes sort order or key
    val sentAt = maxOf(System.currentTimeMillis(), tailTs + 1L)
    val preferredMode = getCachedContact(key)?.transportPreference ?: TransportMode.DIRECT_P2P
    // Insert optimistic bubble synchronously on main thread at tap time — zero delay waiting for AES/Firebase
    val optimistic = ChatMessage(
      id = messageId,
      contactId = key,
      isOutgoing = true,
      type = MessageType.TEXT,
      decryptedBody = trimmed,
      ciphertextPreview = "Encrypting…",
      mediaBlobName = null,
      mediaMimeType = null,
      mediaDurationMs = 0L,
      deliveryState = DeliveryState.SENDING,
      transportMode = preferredMode,
      createdAt = sentAt,
      expiresAt = null,
      replyToMessageId = replyToId,
      replyPreviewText = replyPreview,
      isSilent = isSilent
    )
    _optimisticTextMessages.value = _optimisticTextMessages.value + (
      key to (_optimisticTextMessages.value[key].orEmpty() + optimistic)
    )
    viewModelScope.launch(Dispatchers.IO) {
      val result = repository.sendTextMessage(
        contactId = contactId,
        plainText = trimmed,
        replyToMessageId = replyToId,
        replyPreview = replyPreview,
        isSilent = isSilent,
        preAssignedId = messageId,
        preAssignedCreatedAt = sentAt
      )
      // Only prune immediately on failure; on success let Room's Flow emit swap it atomically
      // with zero 1–2 frame disappear/reappear gap.
      if (result.isFailure) {
        val remaining = _optimisticTextMessages.value[key].orEmpty().filterNot { it.id == messageId }
        _optimisticTextMessages.value = if (remaining.isEmpty()) {
          _optimisticTextMessages.value - key
        } else {
          _optimisticTextMessages.value + (key to remaining)
        }
        _toastEvents.tryEmit("Could not send message")
      } else {
        triggerImmediateInboxPoll()
        scheduleOutboxRetryBurst()
        if (isSilent) {
          _toastEvents.tryEmit("Sent silently · no sound/vibration")
        }
      }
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

  private fun stopPlaybackIfDeleted(deletedIds: Set<String>) {
    if (_playingMessageId.value in deletedIds) {
      stopPlaybackProgressPolling()
      voiceNoteManager.stopPlayback()
      _playingMessageId.value = null
      _playbackProgress.value = 0f
    }
  }

  fun deleteMessageForMe(messageId: String) {
    if (_isDecoySession.value) return
    viewModelScope.launch {
      stopPlaybackIfDeleted(setOf(messageId))
      decryptedBitmapCache.remove(messageId)
      val res = repository.deleteMessageForMe(messageId)
      if (res.isSuccess) {
        refreshStorageBreakdown()
        _toastEvents.tryEmit("Deleted for you")
      } else {
        _toastEvents.tryEmit("Could not delete message")
      }
    }
  }

  fun deleteMessageForEveryone(messageId: String) {
    if (_isDecoySession.value) return
    viewModelScope.launch {
      stopPlaybackIfDeleted(setOf(messageId))
      decryptedBitmapCache.remove(messageId)
      val res = repository.deleteMessageForEveryone(messageId)
      if (res.isSuccess) {
        refreshStorageBreakdown()
        _toastEvents.tryEmit("Deleted for everyone")
      } else {
        _toastEvents.tryEmit("Could not delete message")
      }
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

  fun setContactPinned(contactId: String, pinned: Boolean) {
    viewModelScope.launch {
      repository.setContactPinned(contactId, pinned)
      _toastEvents.tryEmit(if (pinned) "Chat pinned to top" else "Chat unpinned")
    }
  }

  fun updateContactVibration(vaultId: String, pattern: VibrationPattern) {
    viewModelScope.launch {
      repository.updateContactVibration(vaultId, pattern)
      _toastEvents.tryEmit("Vibration set to ${pattern.label}")
    }
  }

  fun addBucketItem(contactId: String, text: String) {
    viewModelScope.launch {
      val res = repository.addBucketListItem(contactId, text)
      if (res.isFailure) _toastEvents.tryEmit("Could not add bucket list item")
    }
  }

  fun toggleBucketItem(contactId: String, itemId: String) {
    viewModelScope.launch { repository.toggleBucketListItem(contactId, itemId) }
  }

  fun deleteBucketItem(contactId: String, itemId: String) {
    viewModelScope.launch { repository.deleteBucketListItem(contactId, itemId) }
  }

  fun batchDeleteMessagesForMe(ids: List<String>) {
    if (_isDecoySession.value || ids.isEmpty()) return
    viewModelScope.launch {
      stopPlaybackIfDeleted(ids.toSet())
      ids.forEach { decryptedBitmapCache.remove(it) }
      val count = repository.batchDeleteMessagesForMe(ids)
      refreshStorageBreakdown()
      _toastEvents.tryEmit("Deleted $count message(s) for you")
    }
  }

  fun batchDeleteMessages(ids: List<String>) {
    if (_isDecoySession.value || ids.isEmpty()) return
    viewModelScope.launch {
      stopPlaybackIfDeleted(ids.toSet())
      ids.forEach { decryptedBitmapCache.remove(it) }
      val count = repository.batchDeleteMessages(ids)
      refreshStorageBreakdown()
      _toastEvents.tryEmit("Deleted $count message(s) for everyone")
    }
  }

  fun batchStarMessages(ids: List<String>, starred: Boolean) {
    viewModelScope.launch {
      repository.batchStarMessages(ids, starred)
      _toastEvents.tryEmit(if (starred) "Starred ${ids.size} message(s)" else "Removed stars")
    }
  }

  fun forwardMessages(targetContactId: String, targetAlias: String, messages: List<ChatMessage>) {
    viewModelScope.launch {
      val res = repository.forwardMessagesToContact(targetContactId, messages)
      if (res.isSuccess) {
        _toastEvents.tryEmit("Forwarded ${res.getOrDefault(0)} message(s) to $targetAlias")
      } else {
        _toastEvents.tryEmit("Could not forward selected messages")
      }
    }
  }

  fun sendDoodleSticker(contactId: String, bytes: ByteArray) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = repository.sendCustomStickerBytes(contactId, bytes)
      if (res.isFailure) _toastEvents.tryEmit("Could not encrypt doodle sticker")
      else triggerImmediateInboxPoll()
    }
  }

  fun refreshStorageBreakdown() {
    viewModelScope.launch {
      _storageSummaries.value = repository.computeStorageBreakdown()
    }
  }

  fun clearChatMediaOnly(contactId: String, alias: String) {
    viewModelScope.launch {
      decryptedBitmapCache.evictAll()
      val count = repository.clearChatMediaOnly(contactId)
      _storageSummaries.value = repository.computeStorageBreakdown()
      _toastEvents.tryEmit(if (count > 0) "Cleared $count media item(s) from $alias · text kept" else "No media to clear in $alias")
    }
  }

  fun setDataSaverEnabled(enabled: Boolean) {
    viewModelScope.launch {
      repository.setDataSaverEnabled(enabled)
      _toastEvents.tryEmit(if (enabled) "Data Saver enabled on mobile data" else "Data Saver disabled")
    }
  }

  fun setSendOriginalImages(enabled: Boolean) {
    viewModelScope.launch {
      repository.setSendOriginalImages(enabled)
      _toastEvents.tryEmit(
        if (enabled) "Sending Original / High Quality images (up to 50 MB)"
        else "Sending Compressed images (Data Saver)"
      )
    }
  }

  fun setMaxMediaLimit(limit: com.example.data.local.MediaSizeLimit) {
    viewModelScope.launch {
      repository.setMaxMediaLimit(limit)
      _toastEvents.tryEmit("Max media size limit set to ${limit.label}")
    }
  }

  fun availableFreeStorageBytes(): Long = repository.availableFreeStorageBytes()

  fun exportVaultBackup(targetUri: Uri, password: String, onDone: (Boolean) -> Unit = {}) {
    viewModelScope.launch {
      val res = repository.exportBackup(targetUri, password)
      if (res.isSuccess) {
        _toastEvents.tryEmit("Encrypted .vault backup exported (${res.getOrDefault(0)} msgs)")
        onDone(true)
      } else {
        _toastEvents.tryEmit(res.exceptionOrNull()?.message ?: "Could not export backup")
        onDone(false)
      }
    }
  }

  fun restoreVaultBackup(sourceUri: Uri, password: String, onDone: (Boolean) -> Unit = {}) {
    viewModelScope.launch {
      val res = repository.restoreBackup(sourceUri, password)
      if (res.isSuccess) {
        val stats = res.getOrThrow()
        _storageSummaries.value = repository.computeStorageBreakdown()
        _toastEvents.tryEmit("Restored ${stats.contactsRestored} chats & ${stats.messagesRestored} msgs")
        onDone(true)
      } else {
        _toastEvents.tryEmit(res.exceptionOrNull()?.message ?: "Could not restore backup")
        onDone(false)
      }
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
    _lockGate.value = _lockGate.value.copy(themePresetId = preset.id)
    LockGatePrefs.setThemePresetId(getApplication(), preset.id)
    viewModelScope.launch { repository.setThemePreset(preset) }
  }

  fun setBubbleAccent(accent: BubbleAccentPreset) {
    _lockGate.value = _lockGate.value.copy(bubbleAccentId = accent.id)
    LockGatePrefs.setBubbleAccentId(getApplication(), accent.id)
    viewModelScope.launch { repository.setBubbleAccent(accent) }
  }

  fun sendSoundEmoji(contactId: String, emoji: SoundEmoji) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.sendSoundEmoji(contactId, emoji)
      triggerImmediateInboxPoll()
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
    viewModelScope.launch(Dispatchers.IO) {
      repository.sendBuiltInSticker(contactId, sticker)
      triggerImmediateInboxPoll()
    }
  }

  fun resendCustomSticker(contactId: String, source: ChatMessage) {
    viewModelScope.launch(Dispatchers.IO) {
      val result = repository.resendCustomSticker(contactId, source)
      if (result.isFailure) _toastEvents.tryEmit("Could not resend custom sticker")
      else triggerImmediateInboxPoll()
    }
  }

  fun saveChatTheme(
    contactId: String,
    config: ChatThemeConfig,
    shareForBoth: Boolean,
    galleryPhotoUri: Uri? = null
  ) {
    cachedChatThemes[contactId.uppercase()] = config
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
    viewModelScope.launch(Dispatchers.IO) {
      repository.sendMastiCard(contactId, card)
      triggerImmediateInboxPoll()
    }
  }

  fun sendRapidFirePoll(contactId: String, poll: RapidFirePoll) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.sendRapidFirePoll(contactId, poll)
      triggerImmediateInboxPoll()
    }
  }

  fun voteRapidFirePoll(messageId: String, optionIndex: Int) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.voteRapidFirePoll(messageId, optionIndex)
      triggerImmediateInboxPoll()
    }
  }

  fun sendSecretNote(contactId: String, secretText: String) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.sendSecretNote(contactId, secretText)
      triggerImmediateInboxPoll()
    }
  }

  fun revealSecretNote(messageId: String) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.revealSecretNote(messageId)
      triggerImmediateInboxPoll()
    }
  }

  fun createAndSendCustomSticker(
    contactId: String,
    sourceUri: Uri,
    borderStyle: StickerBorderStyle,
    onComplete: (Boolean) -> Unit
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val result = StickerProcessor.createStickerFromUri(
        context = getApplication(),
        uri = sourceUri,
        borderStyle = borderStyle
      )
      if (result.isSuccess) {
        val sent = repository.sendCustomStickerBytes(contactId, result.getOrThrow())
        if (sent.isSuccess) {
          triggerImmediateInboxPoll()
        } else {
          _toastEvents.tryEmit("Could not encrypt custom sticker")
        }
        withContext(Dispatchers.Main) { onComplete(sent.isSuccess) }
      } else {
        _toastEvents.tryEmit("Could not crop selected photo")
        withContext(Dispatchers.Main) { onComplete(false) }
      }
    }
  }

  private fun emitMediaQueuedOrStreamingToast(contactId: String) {
    triggerImmediateInboxPoll()
    if (repository.isDirectP2pOpen(contactId)) {
      _toastEvents.tryEmit("Sent encrypted media")
    }
  }

  private fun updatePendingUpload(contactId: String, uploadId: String, transform: (PendingMediaUpload) -> PendingMediaUpload) {
    val key = contactId.uppercase()
    val current = _pendingMediaUploads.value[key].orEmpty()
    if (current.isEmpty()) return
    val next = current.map { if (it.id == uploadId) transform(it) else it }
    _pendingMediaUploads.value = _pendingMediaUploads.value + (key to next)
  }

  private fun removePendingUpload(contactId: String, uploadId: String) {
    val key = contactId.uppercase()
    val current = _pendingMediaUploads.value[key].orEmpty().filterNot { it.id == uploadId }
    _pendingMediaUploads.value = if (current.isEmpty()) {
      _pendingMediaUploads.value - key
    } else {
      _pendingMediaUploads.value + (key to current)
    }
  }

  private fun decodeFastLocalPreview(uri: Uri, isVideo: Boolean): Bitmap? = runCatching {
    val app = getApplication<Application>()
    if (isVideo) {
      val retriever = android.media.MediaMetadataRetriever()
      try {
        retriever.setDataSource(app, uri)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
          retriever.getScaledFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 260, 260)
            ?: retriever.frameAtTime
        } else {
          retriever.frameAtTime
        }
      } finally {
        runCatching { retriever.release() }
      }
    } else {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
      var inSample = 1
      while (bounds.outWidth / inSample > 280 || bounds.outHeight / inSample > 280) {
        inSample *= 2
      }
      val opts = BitmapFactory.Options().apply {
        inSampleSize = inSample
        inPreferredConfig = Bitmap.Config.RGB_565
      }
      app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
  }.getOrNull()

  fun sendMediaUri(contactId: String, uri: Uri, isVideo: Boolean, isViewOnce: Boolean) {
    val key = contactId.uppercase()
    val pendingId = "pending_${java.util.UUID.randomUUID()}"
    val optimistic = PendingMediaUpload(
      id = pendingId,
      contactId = key,
      isVideo = isVideo,
      isViewOnce = isViewOnce,
      previewBitmap = null,
      statusLabel = "Encrypting..."
    )
    // Insert optimistic bubble IMMEDIATELY before returning to UI thread
    _pendingMediaUploads.value = _pendingMediaUploads.value + (key to (_pendingMediaUploads.value[key].orEmpty() + optimistic))

    viewModelScope.launch(Dispatchers.IO) {
      // Decode tiny local preview thumbnail in milliseconds so user sees it instantly
      val preview = decodeFastLocalPreview(uri, isVideo)
      if (preview != null) {
        updatePendingUpload(key, pendingId) { it.copy(previewBitmap = preview) }
      }
      val result = repository.sendMediaAttachment(
        contactId = contactId,
        uri = uri,
        isVideo = isVideo,
        isViewOnce = isViewOnce,
        onStageChanged = { stage ->
          updatePendingUpload(key, pendingId) { it.copy(statusLabel = stage) }
        }
      )
      removePendingUpload(key, pendingId)
      if (result.isFailure) {
        val msg = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
          ?: if (isVideo) "Could not encrypt video (${settings.value.maxMediaLimit.label} max)"
          else "Could not encrypt image (50 MB max)"
        _toastEvents.tryEmit(msg)
      } else {
        emitMediaQueuedOrStreamingToast(contactId)
      }
    }
  }

  fun sendCameraPhoto(contactId: String, bitmap: Bitmap, isViewOnce: Boolean) {
    viewModelScope.launch {
      val result = repository.sendCameraPhoto(contactId, bitmap, isViewOnce)
      if (result.isFailure) {
        _toastEvents.tryEmit("Could not encrypt captured photo")
      } else {
        emitMediaQueuedOrStreamingToast(contactId)
      }
    }
  }

  fun sendAudioUri(contactId: String, uri: Uri, isViewOnce: Boolean) {
    viewModelScope.launch {
      val result = repository.sendAudioAttachment(contactId, uri, isViewOnce)
      if (result.isFailure) {
        val msg = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
          ?: "Could not encrypt audio (${settings.value.maxMediaLimit.label} max)"
        _toastEvents.tryEmit(msg)
      } else {
        emitMediaQueuedOrStreamingToast(contactId)
      }
    }
  }

  fun sendFileUri(contactId: String, uri: Uri) {
    viewModelScope.launch {
      val result = repository.sendFileAttachment(contactId, uri)
      if (result.isFailure) {
        val msg = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
          ?: "Could not encrypt file (${settings.value.maxMediaLimit.label} max)"
        _toastEvents.tryEmit(msg)
      } else {
        emitMediaQueuedOrStreamingToast(contactId)
      }
    }
  }

  fun startOrStopVoiceRecording(contactId: String, isViewOnce: Boolean) {
    if (_isRecordingVoice.value) {
      finishRecordingForPreview(contactId, isViewOnce)
    } else {
      startVoiceRecording()
    }
  }

  fun startVoiceRecording() {
    discardVoicePreview()
    stopPlaybackProgressPolling()
    voiceNoteManager.stopPlayback()
    _playingMessageId.value = null
    _playbackProgress.value = 0f
    val started = voiceNoteManager.startRecording()
    if (started.isSuccess) {
      _isRecordingVoice.value = true
      _isVoiceLocked.value = false
      _isRecordingPaused.value = false
      _recordingWaveform.value = emptyList()
      _recordingElapsedSec.value = 0
      startAmplitudePolling()
    } else {
      _toastEvents.tryEmit("Microphone unavailable on this device")
    }
  }

  fun pauseOrResumeVoiceRecording() {
    if (!_isRecordingVoice.value) return
    if (_isRecordingPaused.value) {
      if (voiceNoteManager.resumeRecording()) {
        _isRecordingPaused.value = false
      }
    } else {
      if (voiceNoteManager.pauseRecording()) {
        _isRecordingPaused.value = true
      }
    }
  }

  fun finishRecordingForPreview(contactId: String, isViewOnce: Boolean) {
    if (!_isRecordingVoice.value) return
    stopAmplitudePolling()
    val waveformSnapshot = _recordingWaveform.value.ifEmpty {
      listOf(0.25f, 0.45f, 0.65f, 0.4f, 0.7f, 0.35f, 0.52f, 0.6f, 0.3f, 0.48f)
    }
    val recorded = voiceNoteManager.stopRecordingAndReadBytes()
    _isRecordingVoice.value = false
    _isVoiceLocked.value = false
    _isRecordingPaused.value = false
    _recordingWaveform.value = emptyList()
    _recordingElapsedSec.value = 0
    if (recorded != null) {
      _voicePreview.value = VoicePreviewState(
        contactId = contactId,
        bytes = recorded.bytes,
        durationMs = recorded.durationMs,
        waveform = waveformSnapshot,
        isViewOnce = isViewOnce,
        isPlaying = false,
        progress = 0f
      )
    }
  }

  private val _bubbleVoicePresetOverrides = MutableStateFlow<Map<String, VoiceChangerPreset>>(emptyMap())
  val bubbleVoicePresetOverrides: StateFlow<Map<String, VoiceChangerPreset>> =
    _bubbleVoicePresetOverrides.asStateFlow()

  fun setShakeToPanicEnabled(enabled: Boolean) {
    _lockGate.value = _lockGate.value.copy(shakeLockEnabled = enabled)
    LockGatePrefs.setShakeLockEnabled(getApplication(), enabled)
    viewModelScope.launch { repository.setShakeToPanicEnabled(enabled) }
  }

  fun setShakeSensitivity(sensitivity: ShakeSensitivity) {
    _lockGate.value = _lockGate.value.copy(shakeSensitivity = sensitivity)
    LockGatePrefs.setShakeSensitivity(getApplication(), sensitivity)
    viewModelScope.launch { repository.setShakeSensitivity(sensitivity) }
  }

  fun setPreviewVoicePreset(preset: VoiceChangerPreset) {
    val preview = _voicePreview.value ?: return
    _voicePreview.value = preview.copy(voicePreset = preset)
    if (preview.isPlaying) {
      voiceNoteManager.updateVoicePreset(preset, _voiceSpeed.value.factor)
    }
  }

  fun cycleBubbleVoicePreset(message: ChatMessage) {
    val current = _bubbleVoicePresetOverrides.value[message.id] ?: message.voiceChangerPreset
    val next = current.next()
    _bubbleVoicePresetOverrides.value = _bubbleVoicePresetOverrides.value + (message.id to next)
    if (_playingMessageId.value == message.id) {
      voiceNoteManager.updateVoicePreset(next, _voiceSpeed.value.factor)
    }
  }

  fun togglePreviewPlayback() {
    val preview = _voicePreview.value ?: return
    if (preview.isPlaying) {
      stopPlaybackProgressPolling()
      voiceNoteManager.stopPlayback()
      _voicePreview.value = preview.copy(isPlaying = false)
      return
    }
    stopPlaybackProgressPolling()
    _playingMessageId.value = null
    _playbackProgress.value = 0f
    viewModelScope.launch {
      val startAt = if (preview.progress >= 0.96f) 0f else preview.progress
      _voicePreview.value = preview.copy(isPlaying = true, progress = startAt)
      val playRes = voiceNoteManager.playDecryptedAudio(
        bytes = preview.bytes,
        speed = _voiceSpeed.value.factor,
        startFraction = startAt,
        preset = preview.voicePreset
      ) {
        stopPlaybackProgressPolling()
        _voicePreview.value = _voicePreview.value?.copy(isPlaying = false, progress = 0f)
      }
      if (playRes.isSuccess) {
        startPlaybackProgressPolling(forPreview = true)
      } else {
        _voicePreview.value = _voicePreview.value?.copy(isPlaying = false)
        _toastEvents.tryEmit("Unable to preview recording")
      }
    }
  }

  fun seekPreview(fraction: Float) {
    val clamped = fraction.coerceIn(0f, 1f)
    val preview = _voicePreview.value ?: return
    _voicePreview.value = preview.copy(progress = clamped)
    if (preview.isPlaying) {
      voiceNoteManager.seekToFraction(clamped)
    }
  }

  fun sendVoicePreview() {
    val preview = _voicePreview.value ?: return
    stopPlaybackProgressPolling()
    if (preview.isPlaying) voiceNoteManager.stopPlayback()
    _voicePreview.value = null
    viewModelScope.launch {
      val result = repository.sendVoiceNote(
        contactId = preview.contactId,
        audioBytes = preview.bytes,
        durationMs = preview.durationMs,
        waveform = preview.waveform,
        isViewOnce = preview.isViewOnce,
        voicePreset = preview.voicePreset
      )
      if (result.isFailure) {
        preview.bytes.fill(0)
        _toastEvents.tryEmit("Could not encrypt voice note")
      } else {
        triggerImmediateInboxPoll()
      }
    }
  }

  fun discardVoicePreview() {
    val preview = _voicePreview.value ?: return
    stopPlaybackProgressPolling()
    if (preview.isPlaying) voiceNoteManager.stopPlayback()
    preview.bytes.fill(0)
    _voicePreview.value = null
  }

  fun lockVoiceRecording() {
    if (_isRecordingVoice.value) _isVoiceLocked.value = true
  }

  fun cancelVoiceRecording() {
    stopAmplitudePolling()
    voiceNoteManager.cancelRecording()
    _isRecordingVoice.value = false
    _isVoiceLocked.value = false
    _isRecordingPaused.value = false
    _recordingWaveform.value = emptyList()
    _recordingElapsedSec.value = 0
  }

  private fun startAmplitudePolling() {
    stopAmplitudePolling()
    amplitudeJob = viewModelScope.launch {
      while (isActive && _isRecordingVoice.value) {
        if (!_isRecordingPaused.value) {
          val amp = voiceNoteManager.pollNormalizedAmplitude()
          _recordingWaveform.value = (_recordingWaveform.value + amp).takeLast(28)
        }
        _recordingElapsedSec.value = (voiceNoteManager.currentRecordingDurationMs() / 1000L).toInt()
        delay(85L)
      }
    }
  }

  private fun stopAmplitudePolling() {
    amplitudeJob?.cancel()
    amplitudeJob = null
  }

  private fun startPlaybackProgressPolling(forPreview: Boolean) {
    stopPlaybackProgressPolling()
    playbackProgressJob = viewModelScope.launch {
      while (isActive) {
        val progress = voiceNoteManager.getPlaybackProgress()
        if (forPreview) {
          val cur = _voicePreview.value ?: break
          if (!cur.isPlaying) break
          _voicePreview.value = cur.copy(progress = progress)
        } else {
          if (_playingMessageId.value == null) break
          _playbackProgress.value = progress
        }
        delay(65L)
      }
    }
  }

  private fun stopPlaybackProgressPolling() {
    playbackProgressJob?.cancel()
    playbackProgressJob = null
  }

  fun seekActiveVoicePlayback(messageId: String, fraction: Float) {
    val clamped = fraction.coerceIn(0f, 1f)
    if (_playingMessageId.value == messageId) {
      _playbackProgress.value = clamped
      voiceNoteManager.seekToFraction(clamped)
    }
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
      stopPlaybackProgressPolling()
      voiceNoteManager.stopPlayback()
      _playingMessageId.value = null
      _playbackProgress.value = 0f
      if (message.isViewOnce) shredViewOnceMessage(message.id)
      return
    }
    // Stop any preview playback cleanly before playing a bubble
    _voicePreview.value?.let { pv ->
      if (pv.isPlaying) _voicePreview.value = pv.copy(isPlaying = false)
    }
    stopPlaybackProgressPolling()
    viewModelScope.launch {
      val decrypted = repository.decryptMediaBytes(message)
      if (decrypted.isSuccess) {
        val bytes = decrypted.getOrThrow()
        val chosenPreset = _bubbleVoicePresetOverrides.value[message.id] ?: message.voiceChangerPreset
        _playingMessageId.value = message.id
        _playbackProgress.value = 0f
        val playResult = voiceNoteManager.playDecryptedAudio(
          bytes = bytes,
          speed = _voiceSpeed.value.factor,
          startFraction = 0f,
          preset = chosenPreset
        ) {
          stopPlaybackProgressPolling()
          _playingMessageId.value = null
          _playbackProgress.value = 0f
          bytes.fill(0)
          if (message.isViewOnce) shredViewOnceMessage(message.id)
        }
        if (playResult.isSuccess) {
          startPlaybackProgressPolling(forPreview = false)
        } else {
          _playingMessageId.value = null
          _playbackProgress.value = 0f
          bytes.fill(0)
          _toastEvents.tryEmit("Unable to play encrypted voice note")
        }
      } else {
        _toastEvents.tryEmit("Voice note key rotated or already shredded")
      }
    }
  }

  suspend fun loadDecryptedThumbnail(message: ChatMessage): Bitmap? = withContext(Dispatchers.IO) {
    if (message.isConsumed || message.type == com.example.domain.model.MessageType.VIDEO) {
      return@withContext null
    }
    if (!message.isViewOnce) {
      decryptedBitmapCache.get(message.id)?.let { return@withContext it }
    }
    val maxPx = if (message.isViewOnce) 960 else devicePerf.maxThumbnailPx
    val preferredConfig = if (message.type != com.example.domain.model.MessageType.STICKER && !message.isViewOnce) {
      Bitmap.Config.RGB_565
    } else {
      Bitmap.Config.ARGB_8888
    }
    val bitmap = repository.decodeMessageBitmap(message, maxPx, preferredConfig)
    if (bitmap != null && !message.isViewOnce) {
      decryptedBitmapCache.put(message.id, bitmap)
    }
    bitmap
  }

  suspend fun loadFullImageBitmap(message: ChatMessage): Bitmap? = withContext(Dispatchers.IO) {
    if (message.isConsumed || message.type == com.example.domain.model.MessageType.VIDEO) {
      return@withContext null
    }
    val maxPx = if (devicePerf.isLowRamDevice) 1280 else 1920
    val preferredConfig = if (devicePerf.isLowRamDevice) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
    repository.decodeMessageBitmap(message, maxPx, preferredConfig, useDiskCache = false)
  }

  suspend fun decryptMessageMediaToTempFile(
    message: ChatMessage,
    onProgress: ((Float) -> Unit)? = null
  ): Result<java.io.File> =
    repository.decryptMessageMediaToTempFile(message, onProgress)

  fun shredTempPreviewFile(file: java.io.File?) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.shredTempPreviewFile(file)
    }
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

  fun setDefaultTimer(timer: AutoDestructTimer, resetExistingChats: Boolean = false) {
    viewModelScope.launch {
      val resetCount = repository.setDefaultTimer(timer, resetExistingChats)
      if (timer == AutoDestructTimer.OFF && resetExistingChats) {
        _toastEvents.tryEmit(
          if (resetCount > 0) "Auto-destruct turned Off for $resetCount existing chat(s)"
          else "Default set to Off · all chats keep messages forever"
        )
      }
    }
  }

  fun setTransportMode(mode: TransportMode) {
    viewModelScope.launch { repository.setTransportMode(mode) }
  }

  fun setAppLockEnabled(enabled: Boolean) {
    _lockGate.value = _lockGate.value.copy(appLockEnabled = enabled)
    LockGatePrefs.setAppLockEnabled(getApplication(), enabled)
    viewModelScope.launch {
      repository.setAppLockEnabled(enabled)
      if (!enabled) {
        backgroundedAtMs = 0L
        _lockState.value = LockUiState.Unlocked
        setLockedState(false)
        _toastEvents.tryEmit("App Lock disabled")
      } else if (!settings.value.hasVaultPin) {
        setLockedState(true)
        _lockState.value = LockUiState.SetupPin()
        _toastEvents.tryEmit("Set a 4-digit PIN to enable App Lock")
      } else {
        _toastEvents.tryEmit("App Lock armed (PIN / Biometric)")
      }
    }
  }

  fun saveTurnConfig(url: String, username: String, credential: String) {
    viewModelScope.launch {
      repository.saveTurnConfig(url, username, credential)
      _toastEvents.tryEmit(
        if (url.isBlank()) "TURN relay cleared (STUN only)" else "TURN relay saved · packets stay E2EE"
      )
    }
  }

  fun setAutoLockOnBackground(enabled: Boolean) {
    _lockGate.value = _lockGate.value.copy(lockOnBackground = enabled)
    LockGatePrefs.setLockOnBackground(getApplication(), enabled)
    viewModelScope.launch { repository.setAutoLockOnBackground(enabled) }
  }

  fun setAutoLockTimeout(timeout: AutoLockTimeout) {
    viewModelScope.launch { repository.setAutoLockTimeout(timeout) }
  }

  fun setBiometricEnabled(enabled: Boolean) {
    _lockGate.value = _lockGate.value.copy(biometricEnabled = enabled)
    LockGatePrefs.setBiometricEnabled(getApplication(), enabled)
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

  fun applyDisguiseMode(mode: AppDisguiseMode) {
    val isCalc = mode == AppDisguiseMode.CALCULATOR
    _lockGate.value = _lockGate.value.copy(
      calculatorDisguiseEnabled = isCalc,
      selectedDisguiseModeId = mode.id
    )
    LockGatePrefs.setSelectedDisguiseModeId(getApplication(), mode.id)
    LockGatePrefs.setCalculatorDisguiseEnabled(getApplication(), isCalc)
    viewModelScope.launch {
      repository.setDisguiseMode(mode)
      val res = AppDisguiseManager.applyDisguiseMode(getApplication(), mode)
      if (res.isSuccess) {
        _toastEvents.tryEmit(
          "Icon set to ${mode.launcherLabel} · launcher refresh may take ~1s"
        )
      } else {
        _toastEvents.tryEmit("Saved disguise preference; icon switch unavailable on this device")
      }
    }
  }

  /**
   * One-tap Hide VaultChat Icon (Calculator Disguise) toggle: switches Android activity-alias
   * between `.AliasCalculator` and `.AliasVaultChat` and keeps Calculator Lock synced.
   */
  fun setCalculatorAppHideEnabled(enabled: Boolean) {
    val targetMode = if (enabled) AppDisguiseMode.CALCULATOR else AppDisguiseMode.VAULTCHAT
    _lockGate.value = _lockGate.value.copy(
      calculatorDisguiseEnabled = enabled,
      selectedDisguiseModeId = targetMode.id
    )
    LockGatePrefs.setSelectedDisguiseModeId(getApplication(), targetMode.id)
    LockGatePrefs.setCalculatorDisguiseEnabled(getApplication(), enabled)
    viewModelScope.launch {
      repository.setDisguiseMode(targetMode)
      repository.setCalculatorLockEnabled(enabled)
      val res = AppDisguiseManager.applyDisguiseMode(getApplication(), targetMode)
      if (enabled) {
        if (!settings.value.hasVaultPin) {
          _toastEvents.tryEmit("Calculator disguise enabled · set a 4-digit PIN to open with PIN + '='")
        } else if (res.isSuccess) {
          _toastEvents.tryEmit("VaultChat hidden as Calculator · type PIN + '=' to open")
        } else {
          _toastEvents.tryEmit("Calculator lock armed · launcher icon switch unavailable on this device")
        }
      } else {
        _toastEvents.tryEmit("VaultChat icon restored on home screen")
      }
    }
  }

  fun setCalculatorLockEnabled(enabled: Boolean) {
    val nextModeId = if (enabled) AppDisguiseMode.CALCULATOR.id else _lockGate.value.selectedDisguiseModeId
    _lockGate.value = _lockGate.value.copy(
      calculatorDisguiseEnabled = enabled,
      selectedDisguiseModeId = nextModeId
    )
    LockGatePrefs.setCalculatorDisguiseEnabled(getApplication(), enabled)
    if (enabled) LockGatePrefs.setSelectedDisguiseModeId(getApplication(), AppDisguiseMode.CALCULATOR.id)
    viewModelScope.launch {
      repository.setCalculatorLockEnabled(enabled)
      _toastEvents.tryEmit(
        if (enabled) "Calculator Lock Screen armed" else "Standard PIN Lock Screen enabled"
      )
    }
  }

  fun updateDecoyPin(pin: String, onResult: (Boolean) -> Unit) {
    viewModelScope.launch { onResult(repository.setDecoyPin(pin)) }
  }

  fun clearDecoyPin() {
    viewModelScope.launch {
      repository.clearDecoyPin()
      _toastEvents.tryEmit("Decoy PIN disabled")
    }
  }

  fun setPanicWipeEnabled(enabled: Boolean) {
    _lockGate.value = _lockGate.value.copy(panicWipeEnabled = enabled)
    LockGatePrefs.setPanicWipeEnabled(getApplication(), enabled)
    viewModelScope.launch {
      repository.setPanicWipeEnabled(enabled)
      _toastEvents.tryEmit(
        if (enabled) "5-tap Panic Wipe armed on lock header" else "Emergency Panic Wipe gesture disabled"
      )
    }
  }

  fun updatePanicCode(code: String, onResult: (Boolean) -> Unit) {
    viewModelScope.launch { onResult(repository.setPanicCode(code)) }
  }

  fun clearPanicCode() {
    viewModelScope.launch {
      repository.clearPanicCode()
      _toastEvents.tryEmit("Custom Panic Code cleared")
    }
  }

  fun saveStealthNotificationConfig(config: StealthNotificationConfig) {
    viewModelScope.launch { repository.saveStealthNotificationConfig(config) }
  }

  fun previewStealthNotification(config: StealthNotificationConfig) {
    val res = StealthNotificationHelper.showStealthNotification(
      context = getApplication(),
      config = config,
      isPreview = true
    )
    if (res.isSuccess) {
      _toastEvents.tryEmit("Stealth preview sent: \"${config.displayText}\"")
    } else {
      _toastEvents.tryEmit("Enable notifications to preview stealth alerts")
    }
  }

  fun importPersonalVaultMedia(
    uri: Uri,
    isVideo: Boolean,
    onResult: (Result<PersonalVaultMedia>) -> Unit = {}
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = repository.importPersonalVaultMedia(uri, isVideo)
      withContext(Dispatchers.Main) {
        if (res.isSuccess) {
          _toastEvents.tryEmit("Encrypted & saved in Personal Vault")
        } else {
          val msg = res.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
            ?: "Could not import item — check available device storage"
          _toastEvents.tryEmit(msg)
        }
        onResult(res)
      }
    }
  }

  fun restorePersonalVaultMediaToGallery(
    item: PersonalVaultMedia,
    onProgress: ((Float) -> Unit)? = null,
    onComplete: (Boolean) -> Unit = {}
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = repository.restorePersonalVaultMediaToGallery(item, onProgress)
      withContext(Dispatchers.Main) {
        if (res.isSuccess) {
          _toastEvents.tryEmit("Restored to Gallery (${res.getOrNull()})")
          onComplete(true)
        } else {
          _toastEvents.tryEmit(
            res.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
              ?: "Could not restore media to Gallery"
          )
          onComplete(false)
        }
      }
    }
  }

  fun restorePersonalVaultMediaBulk(
    items: List<PersonalVaultMedia>,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    onComplete: (restored: Int, total: Int) -> Unit = { _, _ -> }
  ) {
    if (items.isEmpty()) {
      onComplete(0, 0)
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      var restored = 0
      items.forEachIndexed { idx, item ->
        val res = repository.restorePersonalVaultMediaToGallery(item)
        if (res.isSuccess) restored++
        withContext(Dispatchers.Main) {
          onProgress(idx + 1, items.size)
        }
      }
      withContext(Dispatchers.Main) {
        if (restored == items.size) {
          _toastEvents.tryEmit("Restored $restored item(s) to Gallery")
        } else {
          _toastEvents.tryEmit("Restored $restored of ${items.size} item(s) to Gallery")
        }
        onComplete(restored, items.size)
      }
    }
  }

  fun deletePersonalVaultMediaBulk(itemIds: Set<String>) {
    if (itemIds.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
      itemIds.forEach { id ->
        decryptedBitmapCache.remove("pv:$id")
        repository.deletePersonalVaultMedia(id)
      }
      withContext(Dispatchers.Main) {
        _toastEvents.tryEmit("Shredded ${itemIds.size} item(s) from Personal Vault")
      }
    }
  }

  suspend fun decryptPersonalVaultMediaToTempFile(
    item: PersonalVaultMedia,
    onProgress: ((Float) -> Unit)? = null
  ): Result<java.io.File> =
    repository.decryptPersonalVaultMediaToTempFile(item, onProgress)

  fun shredPersonalVaultTempFile(file: java.io.File?) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.shredPersonalVaultTempFile(file)
    }
  }

  fun deletePersonalVaultMedia(itemId: String) {
    viewModelScope.launch {
      decryptedBitmapCache.remove("pv:$itemId")
      repository.deletePersonalVaultMedia(itemId)
      _toastEvents.tryEmit("Item shredded from Personal Vault")
    }
  }

  suspend fun loadPersonalVaultBitmap(item: PersonalVaultMedia, fullRes: Boolean = false): Bitmap? =
    withContext(Dispatchers.IO) {
      val cacheKey = "pv:${item.id}"
      if (!fullRes) {
        decryptedBitmapCache.get(cacheKey)?.let { return@withContext it }
      }
      val maxPx = if (fullRes) {
        if (devicePerf.isLowRamDevice) 1280 else 1920
      } else {
        devicePerf.maxThumbnailPx
      }
      val preferredConfig = if (!fullRes) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
      val bitmap = repository.decodePersonalVaultBitmap(
        item = item,
        maxPx = maxPx,
        preferredConfig = preferredConfig,
        useThumbnailOnly = !fullRes
      )
      if (bitmap != null && !fullRes) {
        decryptedBitmapCache.put(cacheKey, bitmap)
      }
      bitmap
    }

  fun upsertPersonalVaultNote(existingId: String?, title: String, body: String) {
    viewModelScope.launch {
      repository.upsertPersonalVaultNote(existingId, title, body)
      _toastEvents.tryEmit("Encrypted note saved")
    }
  }

  fun deletePersonalVaultNote(noteId: String) {
    viewModelScope.launch {
      repository.deletePersonalVaultNote(noteId)
      _toastEvents.tryEmit("Note deleted")
    }
  }

  fun addPersonalVaultBookmark(title: String, rawUrl: String, onResult: (Boolean) -> Unit) {
    viewModelScope.launch {
      val res = repository.addPersonalVaultBookmark(title, rawUrl)
      if (res.isSuccess) {
        _toastEvents.tryEmit("Private bookmark saved")
        onResult(true)
      } else {
        _toastEvents.tryEmit("Enter a valid http:// or https:// URL")
        onResult(false)
      }
    }
  }

  fun deletePersonalVaultBookmark(bookmarkId: String) {
    viewModelScope.launch {
      repository.deletePersonalVaultBookmark(bookmarkId)
      _toastEvents.tryEmit("Bookmark removed")
    }
  }

  fun executeManualPanicWipe() {
    viewModelScope.launch {
      stopAmplitudePolling()
      stopPlaybackProgressPolling()
      discardVoicePreview()
      voiceNoteManager.release()
      decryptedBitmapCache.evictAll()
      prewarmJob?.cancel()
      prewarmJob = null
      cachedContacts.clear()
      cachedMessages.clear()
      cachedChatThemes.clear()
      _liveIncomingByPeer.value = emptyMap()
      _pendingMediaUploads.value = emptyMap()
      repository.clearEphemeralMediaCaches()
      _isDecoySession.value = false
      transportHub.resetForPanicWipe()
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
  fun normalizeVaultId(id: String): String = repository.normalizeVaultId(id)

  override fun onCleared() {
    super.onCleared()
    updateDownloadJob?.cancel()
    stopBackgroundMaintenanceLoop()
    stopActiveChatPolling()
    stopAmplitudePolling()
    stopPlaybackProgressPolling()
    discardVoicePreview()
    // Transport hub (WebRTC P2P + RTDB relay + NetworkMonitor) stays alive across Activity recreation/switches.
    voiceNoteManager.release()
    soundEmojiEngine.release()
    decryptedBitmapCache.evictAll()
    repository.clearEphemeralMediaCaches()
  }
}
