package com.example.core.runtime

import android.app.Application
import android.content.Context
import com.example.core.backup.VaultBackupManager
import com.example.core.crypto.CryptoEngine
import com.example.core.crypto.EcdhKeyManager
import com.example.core.crypto.EncryptedMediaStore
import com.example.core.network.NetworkMonitor
import com.example.core.security.StealthNotificationHelper
import com.example.data.IncomingNotificationEvent
import com.example.data.VaultRepository
import com.example.data.local.PersonalVaultStore
import com.example.data.local.VaultDatabase
import com.example.data.local.VaultPreferences
import com.example.data.transport.FirebaseRtdbTransport
import com.example.data.transport.LocalHybridRelayRepository
import com.example.data.transport.WebRtcP2pManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Application-scoped singleton owning VaultChat's crypto, Room DB, WebRTC PeerConnection manager,
 * Firebase RTDB relay transport, and incoming message listeners.
 *
 * Decoupled completely from Activity onPause/onStop/onDestroy and Compose DisposableEffect so
 * P2P DataChannels and background message notifications never drop during app switches.
 */
class VaultTransportHub private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val started = AtomicBoolean(false)

  val cryptoEngine = CryptoEngine()
  val database = VaultDatabase.getInstance(appContext)
  val vaultDao = database.vaultDao()
  val mediaStore = EncryptedMediaStore(appContext, cryptoEngine)
  val personalVaultStore = PersonalVaultStore(appContext, cryptoEngine, mediaStore)
  val preferences = VaultPreferences(appContext, cryptoEngine)
  val ecdhKeyManager = EcdhKeyManager(cryptoEngine, preferences)
  val relayRepository = LocalHybridRelayRepository(vaultDao)
  val rtdbTransport = FirebaseRtdbTransport(appContext, relayRepository)
  val webRtcP2pManager = WebRtcP2pManager(appContext, ecdhKeyManager)
  val networkMonitor = NetworkMonitor(appContext)
  val backupManager = VaultBackupManager(appContext, vaultDao, cryptoEngine, preferences)
  val repository = VaultRepository(
    vaultDao = vaultDao,
    cryptoEngine = cryptoEngine,
    ecdhKeyManager = ecdhKeyManager,
    mediaStore = mediaStore,
    personalVaultStore = personalVaultStore,
    preferences = preferences,
    relayRepository = relayRepository,
    rtdbTransport = rtdbTransport,
    webRtcP2pManager = webRtcP2pManager,
    realTimeTransport = rtdbTransport,
    networkMonitor = networkMonitor,
    backupManager = backupManager,
    cacheDir = appContext.cacheDir
  )

  private val _myVaultId = MutableStateFlow(preferences.getCanonicalVaultIdSync())
  val myVaultId: StateFlow<String> = _myVaultId.asStateFlow()

  private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 32)
  val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

  private val _identityReady = MutableStateFlow(false)
  val identityReady: StateFlow<Boolean> = _identityReady.asStateFlow()

  @Volatile
  var isAppInForeground: Boolean = false

  @Volatile
  var isVaultLocked: Boolean = true

  @Volatile
  var isDecoySession: Boolean = false

  @Volatile
  var activeChatPeerId: String? = null

  fun ensureStarted() {
    if (!started.compareAndSet(false, true)) return

    // Collect incoming RTDB envelopes, signals, and WebRTC P2P frames inside Application scope
    scope.launch {
      repository.incomingRtdbEnvelopes.collect { env ->
        maybeNotifyIncoming(repository.processIncomingRtdbEnvelope(env))
      }
    }
    scope.launch {
      repository.incomingRtdbSignals.collect { sig ->
        repository.processIncomingRtdbSignal(sig)
      }
    }
    scope.launch {
      repository.hasAnyDirectP2pOpen.collect { anyOpen ->
        repository.setAnyDirectP2pOpen(anyOpen)
      }
    }
    scope.launch {
      repository.p2pChannelOpenedEvents.collect { peerVcId ->
        val flushed = repository.flushOfflineOutboxForPeer(peerVcId)
        if (flushed > 0) {
          _toastEvents.tryEmit("P2P Direct open · sent $flushed queued item(s)")
        }
      }
    }
    scope.launch {
      repository.incomingP2pTextFrames.collect { frame ->
        maybeNotifyIncoming(repository.processIncomingP2pTextFrame(frame))
      }
    }
    scope.launch {
      repository.incomingP2pFileCompleted.collect { complete ->
        maybeNotifyIncoming(repository.processIncomingP2pFileComplete(complete))
      }
    }
    scope.launch {
      repository.incomingP2pResumeRequests.collect { (peerVcId, msgId, nextChunk) ->
        repository.handleP2pResumeRequest(peerVcId, msgId, nextChunk)
      }
    }
    scope.launch {
      networkMonitor.isOnline
        .drop(1)
        .filter { it }
        .collect {
          if (_identityReady.value) {
            if (!repository.isRtdbConnected()) {
              repository.connectRtdbAndRegister()
            }
            val flushed = repository.flushOfflineOutbox()
            if (flushed > 0) {
              _toastEvents.tryEmit("Back online · $flushed queued message(s) sent")
            }
            repository.dispatchDueScheduledMessages()
          }
        }
    }
    scope.launch {
      networkMonitor.networkChangedEvents.collect {
        if (_identityReady.value && networkMonitor.isCurrentlyOnline()) {
          if (!repository.isRtdbConnected()) {
            repository.connectRtdbAndRegister()
          }
          webRtcP2pManager.onNetworkChanged()
        }
      }
    }

    // Bootstrap identity and initial RTDB connection on IO
    scope.launch {
      repository.initializeIdentity()
      val canonical = preferences.ensureVaultIdentity().trim().uppercase()
      if (canonical.isNotBlank()) _myVaultId.value = canonical
      _identityReady.value = true
      repository.purgeExpiredMessages()
      repository.dispatchDueScheduledMessages()
      if (networkMonitor.isCurrentlyOnline()) {
        val connected = repository.connectRtdbAndRegister()
        if (connected) {
          repository.flushOfflineOutbox()
        }
      }
    }
  }

  fun refreshCanonicalVaultId(vaultId: String) {
    val clean = vaultId.trim().uppercase()
    if (clean.isNotBlank()) {
      _myVaultId.value = clean
    }
  }

  fun onAppResumed() {
    isAppInForeground = true
    ensureStarted()
    VaultRelayService.startSafely(appContext)
    repository.onAppForegrounded()
    webRtcP2pManager.onAppForegrounded()
    scope.launch {
      identityReady.first { it }
      if (networkMonitor.isCurrentlyOnline()) {
        if (!repository.isRtdbConnected()) {
          repository.connectRtdbAndRegister()
        }
        val notifs = repository.pollInboxNow()
        notifs.forEach { maybeNotifyIncoming(it) }
        val flushed = repository.flushOfflineOutbox()
        if (flushed > 0) {
          _toastEvents.tryEmit("$flushed queued message(s) sent")
        }
        repository.dispatchDueScheduledMessages()
      }
    }
  }

  fun onAppBackgrounded() {
    isAppInForeground = false
    // Keep RTDB relay listener & P2P alive with 90s grace period!
    webRtcP2pManager.onAppBackgrounded()
  }

  fun maybeNotifyIncoming(event: IncomingNotificationEvent?) {
    if (event == null || isDecoySession) return
    val senderClean = event.contactId.trim().uppercase()
    val viewingSameChat = isAppInForeground &&
      !isVaultLocked &&
      activeChatPeerId != null &&
      activeChatPeerId.equals(senderClean, ignoreCase = true)
    if (viewingSameChat) return

    scope.launch {
      val cfg = runCatching { preferences.settingsFlow.first().stealthNotification }.getOrNull()
        ?: return@launch
      StealthNotificationHelper.showMessageNotification(
        context = appContext,
        contactId = senderClean,
        messageId = event.messageId,
        config = cfg,
        vibrationPattern = event.vibrationPattern,
        silent = event.silent
      )
    }
  }

  fun resetForPanicWipe() {
    activeChatPeerId = null
    StealthNotificationHelper.clearMessageDedupeCache()
    VaultRelayService.stopSafely(appContext)
  }

  companion object {
    @Volatile
    private var instance: VaultTransportHub? = null

    fun get(context: Context): VaultTransportHub {
      instance?.let { return it }
      return synchronized(this) {
        instance ?: VaultTransportHub(context.applicationContext).also { instance = it }
      }
    }
  }
}
