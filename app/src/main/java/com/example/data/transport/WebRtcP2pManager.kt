package com.example.data.transport

import android.content.Context
import android.util.Log
import com.example.core.crypto.EcdhKeyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.SecretKey

data class P2pTextFrame(
  val peerVaultId: String,
  val json: JSONObject
)

data class P2pIncomingFileMeta(
  val msgId: String,
  val fileName: String,
  val mimeType: String,
  val messageType: String,
  val totalBytes: Long,
  val totalChunks: Long,
  val isViewOnce: Boolean,
  val durationMs: Long,
  val waveform: String?,
  val ttlSec: Long,
  val silent: Boolean,
  val createdAt: Long
) {
  fun toJson(): JSONObject = JSONObject()
    .put("msgId", msgId)
    .put("fileName", fileName)
    .put("mimeType", mimeType)
    .put("messageType", messageType)
    .put("totalBytes", totalBytes)
    .put("totalChunks", totalChunks)
    .put("isViewOnce", isViewOnce)
    .put("durationMs", durationMs)
    .put("waveform", waveform ?: "")
    .put("ttlSec", ttlSec)
    .put("silent", silent)
    .put("createdAt", createdAt)

  companion object {
    fun fromJson(obj: JSONObject): P2pIncomingFileMeta? = runCatching {
      val msgId = obj.getString("msgId")
      if (msgId.isBlank()) return@runCatching null
      P2pIncomingFileMeta(
        msgId = msgId,
        fileName = obj.optString("fileName", "Encrypted file"),
        mimeType = obj.optString("mimeType", "application/octet-stream"),
        messageType = obj.optString("messageType", "FILE"),
        totalBytes = obj.optLong("totalBytes", 0L).coerceAtLeast(0L),
        totalChunks = obj.optLong("totalChunks", 0L).coerceAtLeast(0L),
        isViewOnce = obj.optBoolean("isViewOnce", false),
        durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
        waveform = obj.optString("waveform", "").takeIf { it.isNotBlank() },
        ttlSec = obj.optLong("ttlSec", 0L).coerceAtLeast(0L),
        silent = obj.optBoolean("silent", false),
        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
      )
    }.getOrNull()
  }
}

data class P2pIncomingFileComplete(
  val peerVaultId: String,
  val meta: P2pIncomingFileMeta,
  val tempFile: File
)

data class TurnServerConfig(
  val url: String = "",
  val username: String = "",
  val credential: String = ""
) {
  val isConfigured: Boolean get() = url.isNotBlank()
}

/**
 * Lightweight, true phone-to-phone WebRTC DataChannel manager using Google STUN servers
 * plus optional user-configured TURN relay fallback for cross-carrier NAT traversal (e.g. Jazz/Zong).
 *
 * Security & Low-RAM Design:
 * - All text, control, and file frames are encrypted with the per-peer ECDH P-256 + HKDF-SHA256
 *   AES-256-GCM key BEFORE entering the DataChannel (defense-in-depth on top of DTLS).
 * - Large videos/files stream in 32 KB chunks via [RandomAccessFile] with backpressure
 *   (`bufferedAmount > 1 MB` pauses until `< 256 KB`) so 2GB–3GB RAM phones never OOM.
 * - Incoming chunks append to `cacheDir/p2p_in_<msgId>.part` with a `.meta` sidecar so interrupted
 *   transfers cleanly send `file_resume_req` upon reconnect.
 * - Zero TURN servers and zero Firebase media uploads. Strict mobile NAT fails gracefully to
 *   [PeerP2pState.NAT_FAILED] without crashing.
 */
class WebRtcP2pManager(
  context: Context,
  private val ecdhKeyManager: EcdhKeyManager
) {
  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val factoryLock = Any()
  private val factoryInitFailed = AtomicBoolean(false)

  @Volatile
  private var factory: PeerConnectionFactory? = null

  @Volatile
  private var myVaultIdProvider: () -> String = { "" }

  @Volatile
  private var peerPubKeyProvider: suspend (String) -> String? = { null }

  @Volatile
  private var outgoingSignalSender: suspend (peerVcId: String, signalJson: String) -> Unit = { _, _ -> }

  private val sessions = ConcurrentHashMap<String, PeerSession>()
  private val pendingRemoteCandidates = ConcurrentHashMap<String, MutableList<TimestampedCandidate>>()
  private val connectTimeoutJobs = ConcurrentHashMap<String, Job>()
  private val iceRestartJobs = ConcurrentHashMap<String, Job>()
  private val uiDropDebounceJobs = ConcurrentHashMap<String, Job>()
  private val iceRestartAttempts = ConcurrentHashMap<String, Int>()
  private val failedConnectAttempts = ConcurrentHashMap<String, Int>()
  private val lastFailedConnectAtMs = ConcurrentHashMap<String, Long>()
  private val sessionEpochCounter = java.util.concurrent.atomic.AtomicLong(1L)
  private val incomingTransfers = ConcurrentHashMap<String, IncomingTransferState>()
  private val cancelledMessageIds = ConcurrentHashMap.newKeySet<String>()
  private val activeSendJobs = ConcurrentHashMap<String, Job>()
  private var keepAliveJob: Job? = null

  @Volatile
  private var isInBackground: Boolean = false

  @Volatile
  private var backgroundedAtMs: Long = 0L

  @Volatile
  private var turnConfig: TurnServerConfig = TurnServerConfig()

  private val _peerStates = MutableStateFlow<Map<String, PeerP2pState>>(emptyMap())
  val peerStates: StateFlow<Map<String, PeerP2pState>> = _peerStates.asStateFlow()

  private val _hasAnyOpenChannel = MutableStateFlow(false)
  val hasAnyOpenChannel: StateFlow<Boolean> = _hasAnyOpenChannel.asStateFlow()

  private val _channelOpenedEvents = MutableSharedFlow<String>(extraBufferCapacity = 32)
  val channelOpenedEvents: SharedFlow<String> = _channelOpenedEvents.asSharedFlow()

  private val _incomingTextFrames = MutableSharedFlow<P2pTextFrame>(extraBufferCapacity = 64)
  val incomingTextFrames: SharedFlow<P2pTextFrame> = _incomingTextFrames.asSharedFlow()

  private val _incomingFileCompleted = MutableSharedFlow<P2pIncomingFileComplete>(extraBufferCapacity = 16)
  val incomingFileCompleted: SharedFlow<P2pIncomingFileComplete> = _incomingFileCompleted.asSharedFlow()

  private val _incomingResumeRequests = MutableSharedFlow<Triple<String, String, Long>>(extraBufferCapacity = 32)
  val incomingResumeRequests: SharedFlow<Triple<String, String, Long>> = _incomingResumeRequests.asSharedFlow()

  private val _transferProgress = MutableStateFlow<Map<String, P2pTransferProgress>>(emptyMap())
  val transferProgress: StateFlow<Map<String, P2pTransferProgress>> = _transferProgress.asStateFlow()

  private val _natEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
  val natEvents: SharedFlow<String> = _natEvents.asSharedFlow()

  private class TimestampedCandidate(
    val candidate: IceCandidate,
    val createdAtMs: Long
  )

  private class PeerSession(
    val peerVaultId: String,
    val epoch: Long,
    @Volatile var peerConnection: PeerConnection? = null,
    @Volatile var dataChannel: DataChannel? = null,
    @Volatile var remoteDescriptionSet: Boolean = false,
    @Volatile var isChannelOpen: Boolean = false,
    @Volatile var makingOffer: Boolean = false,
    @Volatile var ignoreOffer: Boolean = false,
    @Volatile var isSettingRemoteAnswerPending: Boolean = false,
    @Volatile var lastHeartbeatAtMs: Long = System.currentTimeMillis()
  )

  private class IncomingTransferState(
    val peerVaultId: String,
    val meta: P2pIncomingFileMeta,
    val partFile: File,
    val metaFile: File,
    @Volatile var nextChunkIndex: Long = 0L,
    @Volatile var bytesReceived: Long = 0L
  )

  fun configureCallbacks(
    myVaultId: () -> String,
    peerPublicKeyLookup: suspend (String) -> String?,
    onOutgoingSignal: suspend (peerVcId: String, signalJson: String) -> Unit
  ) {
    myVaultIdProvider = myVaultId
    peerPubKeyProvider = peerPublicKeyLookup
    outgoingSignalSender = onOutgoingSignal
  }

  /**
   * Updates optional TURN relay configuration (supports single or comma-separated turn:/turns: URLs).
   * Credentials are never logged; all DataChannel traffic remains ECDH + AES-256-GCM encrypted.
   */
  fun updateTurnConfig(config: TurnServerConfig) {
    turnConfig = TurnServerConfig(
      url = config.url.trim(),
      username = config.username.trim(),
      credential = config.credential.trim()
    )
  }

  private fun buildIceServers(): List<PeerConnection.IceServer> {
    val servers = ArrayList<PeerConnection.IceServer>(STUN_SERVERS.size + 2)
    servers.addAll(STUN_SERVERS)
    val cfg = turnConfig
    if (cfg.url.isNotBlank()) {
      cfg.url.split(',', ';', '\n')
        .map { it.trim() }
        .filter { it.startsWith("turn:", ignoreCase = true) || it.startsWith("turns:", ignoreCase = true) }
        .forEach { uri ->
          runCatching {
            val builder = PeerConnection.IceServer.builder(uri)
            if (cfg.username.isNotBlank()) builder.setUsername(cfg.username)
            if (cfg.credential.isNotBlank()) builder.setPassword(cfg.credential)
            servers.add(builder.createIceServer())
          }.onFailure {
            Log.w(TAG, "Ignored invalid TURN server URI format")
          }
        }
    }
    return servers
  }

  private fun ensureFactory(): PeerConnectionFactory? {
    factory?.let { return it }
    if (factoryInitFailed.get()) return null
    return synchronized(factoryLock) {
      factory?.let { return it }
      try {
        PeerConnectionFactory.initialize(
          PeerConnectionFactory.InitializationOptions.builder(appContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        )
        val built = PeerConnectionFactory.builder()
          .createPeerConnectionFactory()
        factory = built
        built
      } catch (_: Throwable) {
        factoryInitFailed.set(true)
        null
      }
    }
  }

  @Volatile
  private var justResumedUntilMs: Long = 0L

  fun isRecentlyResumed(): Boolean = System.currentTimeMillis() < justResumedUntilMs

  fun isDirectOpen(peerVaultId: String): Boolean {
    val cleanId = peerVaultId.trim().uppercase()
    val session = sessions[cleanId] ?: return false
    val dc = session.dataChannel ?: return false
    return runCatching { dc.state() == DataChannel.State.OPEN }.getOrDefault(false) &&
      session.isChannelOpen
  }

  /**
   * Stronger send-time guard: ensures the DataChannel is OPEN, not congested, and has a
   * recent heartbeat so sends never disappear into a dead/stale buffer after app switching.
   */
  fun isChannelResponsive(peerVaultId: String): Boolean {
    val cleanId = peerVaultId.trim().uppercase()
    val session = sessions[cleanId] ?: return false
    val dc = session.dataChannel ?: return false
    if (!session.isChannelOpen) return false
    val stateOpen = runCatching { dc.state() == DataChannel.State.OPEN }.getOrDefault(false)
    if (!stateOpen) return false
    val bufferedOk = runCatching { dc.bufferedAmount() <= MAX_JSON_BUFFERED_BYTES }.getOrDefault(false)
    if (!bufferedOk) return false
    val heartbeatAge = System.currentTimeMillis() - session.lastHeartbeatAtMs
    return heartbeatAge <= HEARTBEAT_TIMEOUT_MS
  }

  fun peerStateOf(peerVaultId: String): PeerP2pState {
    return _peerStates.value[peerVaultId.trim().uppercase()] ?: PeerP2pState.OFFLINE_STANDBY
  }

  /**
   * Deterministic Perfect Negotiation politeness rule using normalized Vault IDs.
   * Larger Vault ID is polite (rolls back on offer collision); smaller is impolite.
   */
  private fun isPolitePeer(myId: String, peerId: String): Boolean = myId > peerId

  fun onAppBackgrounded() {
    isInBackground = true
    if (backgroundedAtMs == 0L) {
      backgroundedAtMs = System.currentTimeMillis()
    }
    ensureKeepAliveLoop()
  }

  fun onAppForegrounded() {
    isInBackground = false
    backgroundedAtMs = 0L
    justResumedUntilMs = System.currentTimeMillis() + RESUME_DUAL_ROUTE_WINDOW_MS
    // Ping open DataChannels immediately; silently renegotiate any that genuinely closed.
    sessions.entries.toList().forEach { (peerId, session) ->
      if (isDirectOpen(peerId)) {
        session.lastHeartbeatAtMs = System.currentTimeMillis()
        scope.launch {
          sendEncryptedJson(
            peerId,
            JSONObject()
              .put("type", TYPE_KEEPALIVE_PING)
              .put("ts", System.currentTimeMillis())
          )
        }
      } else {
        failedConnectAttempts.remove(peerId)
        lastFailedConnectAtMs.remove(peerId)
        connectToPeer(peerId, forceOffer = false)
      }
    }
    ensureKeepAliveLoop()
  }

  fun onNetworkChanged() {
    // Clear backoff on Wi-Fi <-> cellular switch and retry non-open peers silently.
    failedConnectAttempts.clear()
    lastFailedConnectAtMs.clear()
    sessions.keys.toList().forEach { peerId ->
      if (!isDirectOpen(peerId)) {
        connectToPeer(peerId, forceOffer = false)
      } else {
        scope.launch {
          sendEncryptedJson(
            peerId,
            JSONObject()
              .put("type", TYPE_KEEPALIVE_PING)
              .put("ts", System.currentTimeMillis())
          )
        }
      }
    }
  }

  fun resetBackoffAndRetryPeer(peerVaultId: String) {
    val cleanPeer = peerVaultId.trim().uppercase()
    if (cleanPeer.isBlank() || isDirectOpen(cleanPeer)) return
    failedConnectAttempts.remove(cleanPeer)
    lastFailedConnectAtMs.remove(cleanPeer)
    connectToPeer(cleanPeer, forceOffer = true)
  }

  fun retryDisconnectedPeers(knownPeerIds: List<String>) {
    knownPeerIds.forEach { raw ->
      val clean = raw.trim().uppercase()
      if (clean.isNotBlank() && !isDirectOpen(clean)) {
        failedConnectAttempts.remove(clean)
        lastFailedConnectAtMs.remove(clean)
        connectToPeer(clean, forceOffer = false)
      }
    }
  }

  /**
   * Starts or retries a direct WebRTC DataChannel connection with [peerVaultId].
   * Uses deterministic glare prevention (`myVcId < peerVcId` creates the offer).
   */
  fun connectToPeer(peerVaultId: String, forceOffer: Boolean = false) {
    val cleanPeer = peerVaultId.trim().uppercase()
    val myId = myVaultIdProvider().trim().uppercase()
    if (cleanPeer.isBlank() || myId.isBlank() || cleanPeer == myId) return
    if (isDirectOpen(cleanPeer)) return

    val existing = sessions[cleanPeer]
    if (existing != null && _peerStates.value[cleanPeer] == PeerP2pState.CONNECTING && !forceOffer) {
      return
    }
    // Silent exponential backoff for opportunistic background retries (15s -> 30s -> 60s)
    if (!forceOffer) {
      val lastFailAt = lastFailedConnectAtMs[cleanPeer] ?: 0L
      val fails = failedConnectAttempts[cleanPeer] ?: 0
      if (fails > 0 && lastFailAt > 0L) {
        val cooldownMs = when (fails) {
          1 -> 15_000L
          2 -> 30_000L
          else -> 60_000L
        }
        if (System.currentTimeMillis() - lastFailAt < cooldownMs) {
          return
        }
      }
    }

    val webrtcFactory = ensureFactory()
    if (webrtcFactory == null) {
      recordSilentBackoff(cleanPeer)
      setPeerState(cleanPeer, PeerP2pState.NAT_FAILED)
      return
    }

    val shouldOffer = forceOffer || !isPolitePeer(myId, cleanPeer)
    val session = createOrResetSession(cleanPeer, webrtcFactory) ?: run {
      recordSilentBackoff(cleanPeer)
      setPeerState(cleanPeer, PeerP2pState.NAT_FAILED)
      return
    }

    cancelUiDropDebounce(cleanPeer)
    setPeerState(cleanPeer, PeerP2pState.CONNECTING)
    scheduleConnectTimeout(cleanPeer, session.epoch)

    if (shouldOffer) {
      val dcInit = DataChannel.Init().apply {
        ordered = true
      }
      val dc = session.peerConnection?.createDataChannel(DATA_CHANNEL_LABEL, dcInit)
      if (dc != null) {
        attachDataChannel(cleanPeer, session, dc)
      }
      createAndSendOffer(cleanPeer, session, myId)
    } else {
      // Polite peer signals readiness so the impolite offerer starts cleanly
      scope.launch {
        val ping = JSONObject()
          .put("kind", SIGNAL_PING)
          .put("from", myId)
          .put("epoch", session.epoch)
          .put("ts", System.currentTimeMillis())
          .toString()
        runCatching { outgoingSignalSender(cleanPeer, ping) }
      }
    }
  }

  /**
   * Handles an already-decrypted WebRTC signal (`offer`, `answer`, `ice`, or `ping`) received
   * via Firebase `signals/{myVcId}/{signalId}` using standard WebRTC Perfect Negotiation.
   */
  fun handleIncomingSignal(fromVaultId: String, signalJson: JSONObject) {
    val cleanPeer = fromVaultId.trim().uppercase()
    val myId = myVaultIdProvider().trim().uppercase()
    if (cleanPeer.isBlank() || myId.isBlank() || cleanPeer == myId) return

    // Discard stale signals from older abandoned handshakes
    val ts = signalJson.optLong("ts", 0L)
    if (ts > 0L && System.currentTimeMillis() - ts > SIGNAL_MAX_AGE_MS) {
      return
    }

    val kind = signalJson.optString("kind", "")
    val webrtcFactory = ensureFactory() ?: run {
      setPeerState(cleanPeer, PeerP2pState.NAT_FAILED)
      return
    }
    val polite = isPolitePeer(myId, cleanPeer)

    when (kind) {
      SIGNAL_PING -> {
        if (!isDirectOpen(cleanPeer)) {
          val existing = sessions[cleanPeer]
          if (existing == null || !existing.makingOffer) {
            connectToPeer(cleanPeer, forceOffer = !polite)
          }
        }
      }

      SIGNAL_OFFER -> {
        val sdp = signalJson.optString("sdp", "")
        if (sdp.isBlank()) return
        val existing = sessions[cleanPeer]
        if (existing?.isChannelOpen == true) return

        val session = existing ?: createOrResetSession(cleanPeer, webrtcFactory) ?: return
        val pc = session.peerConnection ?: return
        val sigState = runCatching { pc.signalingState() }.getOrNull()
        val readyForOffer = !session.makingOffer &&
          (sigState == PeerConnection.SignalingState.STABLE || session.isSettingRemoteAnswerPending)
        val offerCollision = !readyForOffer

        session.ignoreOffer = !polite && offerCollision
        if (session.ignoreOffer) {
          // Impolite peer ignores colliding offer and waits for peer to accept ours
          return
        }

        cancelUiDropDebounce(cleanPeer)
        setPeerState(cleanPeer, PeerP2pState.CONNECTING)
        scheduleConnectTimeout(cleanPeer, session.epoch)

        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdp)
        val applyOffer = {
          pendingRemoteCandidates.remove(cleanPeer)?.let { stale ->
            val cutoff = System.currentTimeMillis() - SIGNAL_MAX_AGE_MS
            val fresh = stale.filter { it.createdAtMs >= cutoff }.toMutableList()
            if (fresh.isNotEmpty()) pendingRemoteCandidates[cleanPeer] = fresh
          }
          pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
              if (sessions[cleanPeer]?.epoch != session.epoch) return
              session.remoteDescriptionSet = true
              drainPendingCandidates(cleanPeer, session)
              pc.createAnswer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(answerDesc: SessionDescription?) {
                  if (answerDesc == null || sessions[cleanPeer]?.epoch != session.epoch) return
                  pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                      scope.launch {
                        val payload = JSONObject()
                          .put("kind", SIGNAL_ANSWER)
                          .put("from", myId)
                          .put("sdp", answerDesc.description)
                          .put("epoch", session.epoch)
                          .put("ts", System.currentTimeMillis())
                          .toString()
                        runCatching { outgoingSignalSender(cleanPeer, payload) }
                      }
                    }
                  }, answerDesc)
                }
              }, MediaConstraints())
            }

            override fun onSetFailure(error: String?) {
              if (offerCollision && sessions[cleanPeer]?.epoch == session.epoch) {
                val fresh = createOrResetSession(cleanPeer, webrtcFactory) ?: return
                fresh.peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
                  override fun onSetSuccess() {
                    fresh.remoteDescriptionSet = true
                    drainPendingCandidates(cleanPeer, fresh)
                    fresh.peerConnection?.createAnswer(object : SimpleSdpObserver() {
                      override fun onCreateSuccess(answerDesc: SessionDescription?) {
                        if (answerDesc == null) return
                        fresh.peerConnection?.setLocalDescription(object : SimpleSdpObserver() {
                          override fun onSetSuccess() {
                            scope.launch {
                              val payload = JSONObject()
                                .put("kind", SIGNAL_ANSWER)
                                .put("from", myId)
                                .put("sdp", answerDesc.description)
                                .put("epoch", fresh.epoch)
                                .put("ts", System.currentTimeMillis())
                                .toString()
                              runCatching { outgoingSignalSender(cleanPeer, payload) }
                            }
                          }
                        }, answerDesc)
                      }
                    }, MediaConstraints())
                  }
                }, remoteDesc)
              }
            }
          }, remoteDesc)
        }

        if (offerCollision && polite && sigState != PeerConnection.SignalingState.STABLE) {
          pc.setLocalDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
              applyOffer()
            }

            override fun onSetFailure(error: String?) {
              // Fallback: cleanly reset session and accept colliding offer
              val fresh = createOrResetSession(cleanPeer, webrtcFactory) ?: return
              fresh.peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                  fresh.remoteDescriptionSet = true
                  drainPendingCandidates(cleanPeer, fresh)
                  fresh.peerConnection?.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answerDesc: SessionDescription?) {
                      if (answerDesc == null) return
                      fresh.peerConnection?.setLocalDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                          scope.launch {
                            val payload = JSONObject()
                              .put("kind", SIGNAL_ANSWER)
                              .put("from", myId)
                              .put("sdp", answerDesc.description)
                              .put("epoch", fresh.epoch)
                              .put("ts", System.currentTimeMillis())
                              .toString()
                            runCatching { outgoingSignalSender(cleanPeer, payload) }
                          }
                        }
                      }, answerDesc)
                    }
                  }, MediaConstraints())
                }
              }, remoteDesc)
            }
          }, SessionDescription(SessionDescription.Type.ROLLBACK, ""))
        } else {
          applyOffer()
        }
      }

      SIGNAL_ANSWER -> {
        val sdp = signalJson.optString("sdp", "")
        if (sdp.isBlank()) return
        val session = sessions[cleanPeer] ?: return
        val pc = session.peerConnection ?: return
        val sigState = runCatching { pc.signalingState() }.getOrNull()
        if (sigState != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
          // Ignore stale/duplicate answer from an older negotiation round
          return
        }
        session.isSettingRemoteAnswerPending = true
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
          override fun onSetSuccess() {
            session.isSettingRemoteAnswerPending = false
            if (sessions[cleanPeer]?.epoch != session.epoch) return
            session.remoteDescriptionSet = true
            drainPendingCandidates(cleanPeer, session)
          }

          override fun onSetFailure(error: String?) {
            session.isSettingRemoteAnswerPending = false
          }
        }, remoteDesc)
      }

      SIGNAL_ICE -> {
        val sdpMid = signalJson.optString("sdpMid", "")
        val sdpMLineIndex = signalJson.optInt("sdpMLineIndex", 0)
        val candidateStr = signalJson.optString("candidate", "")
        if (candidateStr.isBlank()) return
        val session = sessions[cleanPeer]
        if (session?.ignoreOffer == true) return
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
        if (session != null && session.remoteDescriptionSet) {
          runCatching { session.peerConnection?.addIceCandidate(candidate) }
        } else {
          val list = pendingRemoteCandidates.computeIfAbsent(cleanPeer) {
            java.util.Collections.synchronizedList(mutableListOf())
          }
          synchronized(list) {
            if (list.size >= 48) list.removeAt(0)
            list.add(TimestampedCandidate(candidate, System.currentTimeMillis()))
          }
        }
      }
    }
  }

  private fun createOrResetSession(
    peerVaultId: String,
    webrtcFactory: PeerConnectionFactory
  ): PeerSession? {
    closeSession(peerVaultId, keepPendingIce = true)
    val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers()).apply {
      sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
      iceTransportsType = PeerConnection.IceTransportsType.ALL
      continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
    }
    val epoch = sessionEpochCounter.getAndIncrement()
    val session = PeerSession(peerVaultId, epoch = epoch)
    val observer = object : PeerConnection.Observer {
      override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit

      override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
        if (sessions[peerVaultId]?.epoch != session.epoch) return
        when (newState) {
          PeerConnection.IceConnectionState.CONNECTED,
          PeerConnection.IceConnectionState.COMPLETED -> {
            cancelUiDropDebounce(peerVaultId)
            iceRestartAttempts.remove(peerVaultId)
            iceRestartJobs.remove(peerVaultId)?.cancel()
            session.lastHeartbeatAtMs = System.currentTimeMillis()
          }
          PeerConnection.IceConnectionState.FAILED -> {
            session.isChannelOpen = false
            updateGlobalChannelFlag()
            if (!scheduleIceRestart(peerVaultId, session)) {
              cancelConnectTimeout(peerVaultId)
              recordSilentBackoff(peerVaultId)
              scheduleUiDropDebounce(peerVaultId, session.epoch, PeerP2pState.NAT_FAILED)
            }
          }
          PeerConnection.IceConnectionState.DISCONNECTED -> {
            // Brief app-switch or Wi-Fi flicker: keep UI badge steady via 11s hysteresis while restarting ICE
            scheduleIceRestart(peerVaultId, session)
            scheduleUiDropDebounce(peerVaultId, session.epoch, PeerP2pState.OFFLINE_STANDBY)
          }
          PeerConnection.IceConnectionState.CLOSED -> {
            iceRestartJobs.remove(peerVaultId)?.cancel()
            session.isChannelOpen = false
            updateGlobalChannelFlag()
            scheduleUiDropDebounce(peerVaultId, session.epoch, PeerP2pState.OFFLINE_STANDBY)
          }
          else -> Unit
        }
      }

      override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
      override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit

      override fun onIceCandidate(candidate: IceCandidate?) {
        if (candidate == null) return
        val myId = myVaultIdProvider().trim().uppercase()
        if (myId.isBlank()) return
        scope.launch {
          val iceJson = JSONObject()
            .put("kind", SIGNAL_ICE)
            .put("from", myId)
            .put("sdpMid", candidate.sdpMid ?: "")
            .put("sdpMLineIndex", candidate.sdpMLineIndex)
            .put("candidate", candidate.sdp)
            .put("ts", System.currentTimeMillis())
            .toString()
          runCatching { outgoingSignalSender(peerVaultId, iceJson) }
        }
      }

      override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
      override fun onAddStream(stream: MediaStream?) = Unit
      override fun onRemoveStream(stream: MediaStream?) = Unit

      override fun onDataChannel(dc: DataChannel?) {
        if (dc != null) {
          attachDataChannel(peerVaultId, session, dc)
        }
      }

      override fun onRenegotiationNeeded() = Unit
      override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) = Unit
    }

    val pc = runCatching { webrtcFactory.createPeerConnection(rtcConfig, observer) }.getOrNull()
      ?: return null
    session.peerConnection = pc
    sessions[peerVaultId] = session
    return session
  }

  private fun attachDataChannel(peerVaultId: String, session: PeerSession, dc: DataChannel) {
    session.dataChannel = dc
    dc.registerObserver(object : DataChannel.Observer {
      override fun onBufferedAmountChange(previousAmount: Long) = Unit

      override fun onStateChange() {
        if (sessions[peerVaultId]?.epoch != session.epoch) return
        when (dc.state()) {
          DataChannel.State.OPEN -> {
            cancelConnectTimeout(peerVaultId)
            cancelUiDropDebounce(peerVaultId)
            iceRestartAttempts.remove(peerVaultId)
            iceRestartJobs.remove(peerVaultId)?.cancel()
            failedConnectAttempts.remove(peerVaultId)
            lastFailedConnectAtMs.remove(peerVaultId)
            session.isChannelOpen = true
            session.lastHeartbeatAtMs = System.currentTimeMillis()
            updateGlobalChannelFlag()
            setPeerState(peerVaultId, PeerP2pState.P2P_DIRECT)
            ensureKeepAliveLoop()
            _channelOpenedEvents.tryEmit(peerVaultId)
            scope.launch { requestPendingResumesForPeer(peerVaultId) }
          }
          DataChannel.State.CLOSED, DataChannel.State.CLOSING -> {
            session.isChannelOpen = false
            updateGlobalChannelFlag()
            val target = if (_peerStates.value[peerVaultId] == PeerP2pState.NAT_FAILED) {
              PeerP2pState.NAT_FAILED
            } else {
              PeerP2pState.OFFLINE_STANDBY
            }
            scheduleUiDropDebounce(peerVaultId, session.epoch, target)
          }
          else -> Unit
        }
      }

      override fun onMessage(buffer: DataChannel.Buffer?) {
        if (buffer == null) return
        session.lastHeartbeatAtMs = System.currentTimeMillis()
        val data = ByteArray(buffer.data.remaining())
        buffer.data.get(data)
        scope.launch {
          if (buffer.binary) {
            handleIncomingBinaryFrame(peerVaultId, data)
          } else {
            handleIncomingTextFrame(peerVaultId, String(data, StandardCharsets.UTF_8))
          }
        }
      }
    })
  }

  private fun drainPendingCandidates(peerVaultId: String, session: PeerSession) {
    val queued = pendingRemoteCandidates.remove(peerVaultId) ?: return
    val cutoff = System.currentTimeMillis() - SIGNAL_MAX_AGE_MS
    val snapshot = synchronized(queued) { queued.toList() }
    snapshot.forEach { entry ->
      if (entry.createdAtMs >= cutoff) {
        runCatching { session.peerConnection?.addIceCandidate(entry.candidate) }
      }
    }
  }

  private fun scheduleIceRestart(peerVaultId: String, session: PeerSession): Boolean {
    val attempt = (iceRestartAttempts[peerVaultId] ?: 0) + 1
    if (attempt > MAX_ICE_RESTARTS) return false
    iceRestartAttempts[peerVaultId] = attempt
    iceRestartJobs.remove(peerVaultId)?.cancel()
    val backoffMs = if (attempt == 1) 1_000L else 2_500L
    iceRestartJobs[peerVaultId] = scope.launch {
      delay(backoffMs)
      if (sessions[peerVaultId]?.epoch != session.epoch || isDirectOpen(peerVaultId)) return@launch
      val myId = myVaultIdProvider().trim().uppercase()
      if (myId.isBlank()) return@launch
      runCatching { session.peerConnection?.restartIce() }
      if (!isPolitePeer(myId, peerVaultId)) {
        createAndSendOffer(peerVaultId, session, myId, iceRestart = true)
      } else {
        val ping = JSONObject()
          .put("kind", SIGNAL_PING)
          .put("from", myId)
          .put("epoch", session.epoch)
          .put("ts", System.currentTimeMillis())
          .toString()
        runCatching { outgoingSignalSender(peerVaultId, ping) }
      }
    }
    return true
  }

  private fun createAndSendOffer(
    peerVaultId: String,
    session: PeerSession,
    myId: String,
    iceRestart: Boolean = false
  ) {
    val constraints = MediaConstraints().apply {
      if (iceRestart) {
        mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
      }
    }
    session.makingOffer = true
    session.peerConnection?.createOffer(object : SimpleSdpObserver() {
      override fun onCreateSuccess(offerDesc: SessionDescription?) {
        if (offerDesc == null || sessions[peerVaultId]?.epoch != session.epoch) {
          session.makingOffer = false
          return
        }
        session.peerConnection?.setLocalDescription(object : SimpleSdpObserver() {
          override fun onSetSuccess() {
            session.makingOffer = false
            scope.launch {
              val payload = JSONObject()
                .put("kind", SIGNAL_OFFER)
                .put("from", myId)
                .put("sdp", offerDesc.description)
                .put("epoch", session.epoch)
                .put("ts", System.currentTimeMillis())
                .toString()
              runCatching { outgoingSignalSender(peerVaultId, payload) }
            }
          }

          override fun onSetFailure(error: String?) {
            session.makingOffer = false
          }
        }, offerDesc)
      }

      override fun onCreateFailure(error: String?) {
        session.makingOffer = false
      }
    }, constraints)
  }

  private fun scheduleConnectTimeout(peerVaultId: String, epoch: Long) {
    cancelConnectTimeout(peerVaultId)
    connectTimeoutJobs[peerVaultId] = scope.launch {
      delay(CONNECT_TIMEOUT_MS)
      if (sessions[peerVaultId]?.epoch == epoch &&
        !isDirectOpen(peerVaultId) &&
        _peerStates.value[peerVaultId] == PeerP2pState.CONNECTING
      ) {
        recordSilentBackoff(peerVaultId)
        setPeerState(peerVaultId, PeerP2pState.NAT_FAILED)
      }
    }
  }

  private fun scheduleUiDropDebounce(peerVaultId: String, epoch: Long, fallbackState: PeerP2pState) {
    if (uiDropDebounceJobs[peerVaultId]?.isActive == true) return
    val currentUi = _peerStates.value[peerVaultId]
    if (currentUi != PeerP2pState.P2P_DIRECT) {
      setPeerState(peerVaultId, fallbackState)
      return
    }
    uiDropDebounceJobs[peerVaultId] = scope.launch {
      delay(UI_HYSTERESIS_MS)
      val currentSession = sessions[peerVaultId]
      if (currentSession?.epoch == epoch && !isDirectOpen(peerVaultId)) {
        currentSession.isChannelOpen = false
        updateGlobalChannelFlag()
        setPeerState(peerVaultId, fallbackState)
      }
      uiDropDebounceJobs.remove(peerVaultId)
    }
  }

  private fun cancelUiDropDebounce(peerVaultId: String) {
    uiDropDebounceJobs.remove(peerVaultId)?.cancel()
  }

  private fun ensureKeepAliveLoop() {
    if (keepAliveJob?.isActive == true) return
    keepAliveJob = scope.launch {
      while (sessions.values.any { it.isChannelOpen }) {
        val now = System.currentTimeMillis()
        // Allow 90s background grace period before relaxing keep-alive pings
        val graceExpired = isInBackground && backgroundedAtMs > 0L && (now - backgroundedAtMs) > BG_GRACE_PERIOD_MS
        if (graceExpired) {
          delay(KEEPALIVE_INTERVAL_MS * 2)
          continue
        }
        sessions.entries.toList().forEach { (peerId, session) ->
          if (!session.isChannelOpen) return@forEach
          val ageMs = now - session.lastHeartbeatAtMs
          if (ageMs > HEARTBEAT_TIMEOUT_MS || !isDirectOpen(peerId)) {
            session.isChannelOpen = false
            updateGlobalChannelFlag()
            scheduleUiDropDebounce(peerId, session.epoch, PeerP2pState.OFFLINE_STANDBY)
            return@forEach
          }
          if (isDirectOpen(peerId)) {
            sendEncryptedJson(
              peerId,
              JSONObject()
                .put("type", TYPE_KEEPALIVE_PING)
                .put("ts", now)
            )
          }
        }
        delay(KEEPALIVE_INTERVAL_MS)
      }
      keepAliveJob = null
    }
  }

  private fun recordSilentBackoff(peerVaultId: String) {
    failedConnectAttempts[peerVaultId] = (failedConnectAttempts[peerVaultId] ?: 0) + 1
    lastFailedConnectAtMs[peerVaultId] = System.currentTimeMillis()
  }

  private fun cancelConnectTimeout(peerVaultId: String) {
    connectTimeoutJobs.remove(peerVaultId)?.cancel()
  }

  private fun setPeerState(peerVaultId: String, state: PeerP2pState) {
    _peerStates.update { current ->
      if (current[peerVaultId] == state) current else current + (peerVaultId to state)
    }
  }

  private fun updateGlobalChannelFlag() {
    val now = System.currentTimeMillis()
    _hasAnyOpenChannel.value = sessions.entries.any { (_, session) ->
      val dc = session.dataChannel ?: return@any false
      session.isChannelOpen &&
        runCatching { dc.state() == DataChannel.State.OPEN }.getOrDefault(false) &&
        (now - session.lastHeartbeatAtMs) <= HEARTBEAT_TIMEOUT_MS
    }
  }

  private suspend fun derivePeerKey(peerVaultId: String): SecretKey? {
    val myId = myVaultIdProvider().trim().uppercase()
    if (myId.isBlank()) return null
    val peerPub = peerPubKeyProvider(peerVaultId) ?: return null
    return ecdhKeyManager.deriveSharedAesKey(myId, peerVaultId, peerPub)
  }

  /**
   * Sends an AES-256-GCM encrypted JSON frame (text, control event, file_meta, file_ack, resume)
   * directly over the open WebRTC DataChannel. Returns false if the channel is not open.
   */
  suspend fun sendEncryptedJson(peerVaultId: String, payloadJson: JSONObject): Boolean =
    withContext(Dispatchers.IO) {
      val cleanPeer = peerVaultId.trim().uppercase()
      val session = sessions[cleanPeer] ?: return@withContext false
      val dc = session.dataChannel ?: return@withContext false
      val isKeepAlive = payloadJson.optString("type", "").let {
        it == TYPE_KEEPALIVE_PING || it == TYPE_KEEPALIVE_PONG
      }
      val ready = if (isKeepAlive) isDirectOpen(cleanPeer) else isChannelResponsive(cleanPeer)
      if (!ready) return@withContext false
      val key = derivePeerKey(cleanPeer) ?: return@withContext false
      val myId = myVaultIdProvider().trim().uppercase()
      val aad = "p2p_json|$myId->$cleanPeer"
      val ciphertextB64 = ecdhKeyManager.encryptEnvelope(key, payloadJson.toString(), aad)
      val bytes = ciphertextB64.toByteArray(StandardCharsets.UTF_8)
      val sent = runCatching {
        dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
      }.getOrDefault(false)
      if (!sent && !isKeepAlive) {
        session.isChannelOpen = false
        updateGlobalChannelFlag()
        scheduleUiDropDebounce(cleanPeer, session.epoch, PeerP2pState.OFFLINE_STANDBY)
      }
      sent
    }

  private suspend fun handleIncomingTextFrame(peerVaultId: String, payloadB64: String) {
    val cleanPeer = peerVaultId.trim().uppercase()
    val key = derivePeerKey(cleanPeer) ?: return
    val myId = myVaultIdProvider().trim().uppercase()
    val aad = "p2p_json|$cleanPeer->$myId"
    val jsonStr = ecdhKeyManager.decryptEnvelope(key, payloadB64, aad).getOrNull() ?: return
    val json = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return

    when (json.optString("type", "")) {
      TYPE_KEEPALIVE_PING -> {
        sessions[cleanPeer]?.lastHeartbeatAtMs = System.currentTimeMillis()
        sendEncryptedJson(
          cleanPeer,
          JSONObject()
            .put("type", TYPE_KEEPALIVE_PONG)
            .put("ts", json.optLong("ts", System.currentTimeMillis()))
        )
      }
      TYPE_KEEPALIVE_PONG -> {
        sessions[cleanPeer]?.lastHeartbeatAtMs = System.currentTimeMillis()
      }
      TYPE_FILE_META -> {
        val meta = P2pIncomingFileMeta.fromJson(json) ?: return
        if (cancelledMessageIds.contains(meta.msgId)) return
        initOrResumeIncomingTransfer(cleanPeer, meta)
      }
      TYPE_FILE_RESUME_REQ -> {
        val msgId = json.optString("msgId", "")
        val nextChunk = json.optLong("nextChunkIndex", 0L).coerceAtLeast(0L)
        if (msgId.isNotBlank()) {
          _incomingResumeRequests.tryEmit(Triple(cleanPeer, msgId, nextChunk))
        }
      }
      else -> {
        _incomingTextFrames.tryEmit(P2pTextFrame(cleanPeer, json))
      }
    }
  }

  /**
   * Streams a decrypted temporary file directly over the peer's DataChannel in 32 KB AES-256-GCM
   * encrypted binary frames with backpressure (`bufferedAmount() > 1 MB` waits until `< 256 KB`).
   * Supports instant resume from [startChunkIndex] via [RandomAccessFile].
   */
  suspend fun sendFileStream(
    peerVaultId: String,
    meta: P2pIncomingFileMeta,
    plainTempFile: File,
    startChunkIndex: Long = 0L
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val cleanPeer = peerVaultId.trim().uppercase()
    val dc = sessions[cleanPeer]?.dataChannel
      ?: return@withContext Result.failure(IllegalStateException("Peer DataChannel not open"))
    if (!isDirectOpen(cleanPeer)) {
      return@withContext Result.failure(IllegalStateException("Peer DataChannel not open"))
    }
    if (cancelledMessageIds.remove(meta.msgId)) {
      return@withContext Result.failure(IllegalStateException("Transfer cancelled"))
    }
    val key = derivePeerKey(cleanPeer)
      ?: return@withContext Result.failure(IllegalStateException("Missing peer ECDH key"))
    val myId = myVaultIdProvider().trim().uppercase()

    // Send file metadata first only when starting from chunk 0
    if (startChunkIndex <= 0L) {
      val metaJson = meta.toJson().put("type", TYPE_FILE_META)
      if (!sendEncryptedJson(cleanPeer, metaJson)) {
        return@withContext Result.failure(IllegalStateException("Could not send file metadata"))
      }
    }

    val currentJob = coroutineContext[Job]
    if (currentJob != null) {
      activeSendJobs[meta.msgId] = currentJob
    }

    try {
      val totalBytes = plainTempFile.length()
      RandomAccessFile(plainTempFile, "r").use { raf ->
        val startOffset = startChunkIndex * CHUNK_BYTES
        if (startOffset > totalBytes) return@withContext Result.success(Unit)
        raf.seek(startOffset)

        val buf = ByteArray(CHUNK_BYTES)
        var chunkIndex = startChunkIndex
        var sentBytes = startOffset

        while (true) {
          if (cancelledMessageIds.contains(meta.msgId)) {
            error("Transfer cancelled")
          }
          if (!isDirectOpen(cleanPeer)) {
            error("P2P link dropped mid-transfer — will resume automatically on reconnect")
          }
          // Backpressure guard keeps memory flat on 2GB–3GB RAM phones
          var waitMs = 0L
          while (dc.bufferedAmount() > MAX_BUFFERED_BYTES && isDirectOpen(cleanPeer)) {
            delay(25L)
            waitMs += 25L
            if (waitMs > 20_000L) error("P2P send buffer stalled")
          }
          val read = raf.read(buf)
          if (read <= 0) break

          val aad = "p2p_chunk|${meta.msgId}|$chunkIndex|$myId->$cleanPeer"
          val (iv, ct) = ecdhKeyManager.encryptRawChunk(key, buf, read, aad)
          val frame = encodeBinaryFrame(meta.msgId, chunkIndex, iv, ct)
          val ok = runCatching {
            dc.send(DataChannel.Buffer(ByteBuffer.wrap(frame), true))
          }.getOrDefault(false)
          if (!ok) {
            error("P2P frame write failed — will resume on reconnect")
          }

          sentBytes += read
          chunkIndex++
          updateProgress(meta.msgId, cleanPeer, sentBytes, totalBytes, isIncoming = false)
        }
        buf.fill(0)
      }
      clearProgress(meta.msgId)
      Result.success(Unit)
    } catch (e: Exception) {
      clearProgress(meta.msgId)
      Result.failure(e)
    } finally {
      activeSendJobs.remove(meta.msgId)
    }
  }

  private fun encodeBinaryFrame(
    msgId: String,
    chunkIndex: Long,
    iv: ByteArray,
    ct: ByteArray
  ): ByteArray {
    val idBytes = msgId.toByteArray(StandardCharsets.UTF_8)
    val fixedId = ByteArray(MSG_ID_FIELD_BYTES)
    System.arraycopy(idBytes, 0, fixedId, 0, minOf(idBytes.size, MSG_ID_FIELD_BYTES))

    val totalLen = 1 + MSG_ID_FIELD_BYTES + 8 + 4 + iv.size + 4 + ct.size
    val bb = ByteBuffer.allocate(totalLen)
    bb.put(BINARY_FRAME_MAGIC)
    bb.put(fixedId)
    bb.putLong(chunkIndex)
    bb.putInt(iv.size)
    bb.put(iv)
    bb.putInt(ct.size)
    bb.put(ct)
    return bb.array()
  }

  private fun initOrResumeIncomingTransfer(peerVaultId: String, meta: P2pIncomingFileMeta) {
    val partFile = File(appContext.cacheDir, "p2p_in_${sanitizeId(meta.msgId)}.part")
    val metaFile = File(appContext.cacheDir, "p2p_in_${sanitizeId(meta.msgId)}.meta")
    val existing = incomingTransfers[meta.msgId]
    if (existing != null && existing.partFile.exists()) {
      scope.launch {
        sendResumeRequest(peerVaultId, meta.msgId, existing.nextChunkIndex)
      }
      return
    }

    val state = if (partFile.exists() && metaFile.exists()) {
      val saved = runCatching { JSONObject(metaFile.readText()) }.getOrNull()
      val nextIdx = saved?.optLong("nextChunkIndex", 0L)?.coerceAtLeast(0L) ?: 0L
      val bytes = partFile.length()
      IncomingTransferState(peerVaultId, meta, partFile, metaFile, nextIdx, bytes)
    } else {
      runCatching {
        metaFile.writeText(
          meta.toJson()
            .put("peerVaultId", peerVaultId)
            .put("nextChunkIndex", 0L)
            .toString()
        )
      }
      IncomingTransferState(peerVaultId, meta, partFile, metaFile, 0L, 0L)
    }
    incomingTransfers[meta.msgId] = state
    if (state.nextChunkIndex > 0L) {
      scope.launch {
        sendResumeRequest(peerVaultId, meta.msgId, state.nextChunkIndex)
      }
    }
  }

  private suspend fun handleIncomingBinaryFrame(peerVaultId: String, frame: ByteArray) {
    if (frame.size < 1 + MSG_ID_FIELD_BYTES + 8 + 8) return
    val bb = ByteBuffer.wrap(frame)
    val magic = bb.get()
    if (magic != BINARY_FRAME_MAGIC) return
    val idBytes = ByteArray(MSG_ID_FIELD_BYTES)
    bb.get(idBytes)
    val msgId = String(idBytes, StandardCharsets.UTF_8).trimEnd('\u0000')
    if (cancelledMessageIds.contains(msgId)) return

    val chunkIndex = bb.long
    val ivLen = bb.int
    if (ivLen !in 12..32 || bb.remaining() < ivLen + 4) return
    val iv = ByteArray(ivLen)
    bb.get(iv)
    val ctLen = bb.int
    if (ctLen < 16 || bb.remaining() < ctLen) return
    val ct = ByteArray(ctLen)
    bb.get(ct)

    val state = incomingTransfers[msgId] ?: loadTransferStateFromDisk(peerVaultId, msgId) ?: return
    if (chunkIndex < state.nextChunkIndex) return // Duplicate chunk already written
    if (chunkIndex > state.nextChunkIndex) {
      // Gap detected — request resume from exact next expected chunk
      sendResumeRequest(peerVaultId, msgId, state.nextChunkIndex)
      return
    }

    val key = derivePeerKey(peerVaultId) ?: return
    val myId = myVaultIdProvider().trim().uppercase()
    val aad = "p2p_chunk|$msgId|$chunkIndex|$peerVaultId->$myId"
    val plain = runCatching { ecdhKeyManager.decryptRawChunk(key, iv, ct, aad) }.getOrNull() ?: return
    try {
      FileOutputStream(state.partFile, true).use { fos ->
        fos.write(plain)
      }
      state.nextChunkIndex = chunkIndex + 1L
      state.bytesReceived += plain.size.toLong()
      runCatching {
        val metaObj = state.meta.toJson()
          .put("peerVaultId", peerVaultId)
          .put("nextChunkIndex", state.nextChunkIndex)
        state.metaFile.writeText(metaObj.toString())
      }
      updateProgress(msgId, peerVaultId, state.bytesReceived, state.meta.totalBytes, isIncoming = true)

      if (state.nextChunkIndex >= state.meta.totalChunks ||
        (state.meta.totalBytes > 0L && state.bytesReceived >= state.meta.totalBytes)
      ) {
        incomingTransfers.remove(msgId)
        clearProgress(msgId)
        runCatching { state.metaFile.delete() }
        // Ack immediately so sender clears queue
        sendEncryptedJson(
          peerVaultId,
          JSONObject()
            .put("type", TYPE_FILE_ACK)
            .put("msgId", msgId)
        )
        _incomingFileCompleted.tryEmit(
          P2pIncomingFileComplete(peerVaultId, state.meta, state.partFile)
        )
      }
    } finally {
      plain.fill(0)
    }
  }

  private fun loadTransferStateFromDisk(peerVaultId: String, msgId: String): IncomingTransferState? {
    val safeId = sanitizeId(msgId)
    val partFile = File(appContext.cacheDir, "p2p_in_$safeId.part")
    val metaFile = File(appContext.cacheDir, "p2p_in_$safeId.meta")
    if (!metaFile.exists()) return null
    val json = runCatching { JSONObject(metaFile.readText()) }.getOrNull() ?: return null
    val meta = P2pIncomingFileMeta.fromJson(json) ?: return null
    val nextIdx = json.optLong("nextChunkIndex", 0L).coerceAtLeast(0L)
    val state = IncomingTransferState(peerVaultId, meta, partFile, metaFile, nextIdx, partFile.length())
    incomingTransfers[msgId] = state
    return state
  }

  private suspend fun requestPendingResumesForPeer(peerVaultId: String) {
    val cleanPeer = peerVaultId.trim().uppercase()
    val files = appContext.cacheDir.listFiles { _, name ->
      name.startsWith("p2p_in_") && name.endsWith(".meta")
    } ?: return
    files.forEach { metaFile ->
      val json = runCatching { JSONObject(metaFile.readText()) }.getOrNull() ?: return@forEach
      if (json.optString("peerVaultId", "").uppercase() != cleanPeer) return@forEach
      val msgId = json.optString("msgId", "")
      val nextIdx = json.optLong("nextChunkIndex", 0L).coerceAtLeast(0L)
      if (msgId.isNotBlank() && nextIdx > 0L) {
        sendResumeRequest(cleanPeer, msgId, nextIdx)
      }
    }
  }

  private suspend fun sendResumeRequest(peerVaultId: String, msgId: String, nextChunkIndex: Long) {
    sendEncryptedJson(
      peerVaultId,
      JSONObject()
        .put("type", TYPE_FILE_RESUME_REQ)
        .put("msgId", msgId)
        .put("nextChunkIndex", nextChunkIndex)
    )
  }

  fun cancelTransfer(messageId: String) {
    cancelledMessageIds.add(messageId)
    activeSendJobs.remove(messageId)?.cancel()
    incomingTransfers.remove(messageId)?.let { state ->
      shredFile(state.partFile)
      shredFile(state.metaFile)
    }
    clearProgress(messageId)
  }

  private fun updateProgress(
    msgId: String,
    peerVaultId: String,
    transferred: Long,
    total: Long,
    isIncoming: Boolean
  ) {
    _transferProgress.update { current ->
      current + (msgId to P2pTransferProgress(msgId, peerVaultId, transferred, total, isIncoming))
    }
  }

  private fun clearProgress(msgId: String) {
    _transferProgress.update { current ->
      if (msgId in current) current - msgId else current
    }
  }

  fun closeSession(peerVaultId: String, keepPendingIce: Boolean = false) {
    val cleanPeer = peerVaultId.trim().uppercase()
    cancelConnectTimeout(cleanPeer)
    cancelUiDropDebounce(cleanPeer)
    iceRestartJobs.remove(cleanPeer)?.cancel()
    if (!keepPendingIce) {
      iceRestartAttempts.remove(cleanPeer)
      pendingRemoteCandidates.remove(cleanPeer)
    }
    sessions.remove(cleanPeer)?.let { session ->
      session.isChannelOpen = false
      runCatching { session.dataChannel?.close() }
      runCatching { session.dataChannel?.dispose() }
      runCatching { session.peerConnection?.close() }
      runCatching { session.peerConnection?.dispose() }
    }
    updateGlobalChannelFlag()
    if (!keepPendingIce) {
      setPeerState(cleanPeer, PeerP2pState.OFFLINE_STANDBY)
    }
  }

  fun disconnectAll() {
    keepAliveJob?.cancel()
    keepAliveJob = null
    sessions.keys.toList().forEach { closeSession(it) }
    activeSendJobs.values.forEach { it.cancel() }
    activeSendJobs.clear()
    _transferProgress.value = emptyMap()
    _hasAnyOpenChannel.value = false
  }

  fun resetForWipe() {
    disconnectAll()
    incomingTransfers.clear()
    cancelledMessageIds.clear()
    pendingRemoteCandidates.clear()
    failedConnectAttempts.clear()
    lastFailedConnectAtMs.clear()
    _peerStates.value = emptyMap()
    runCatching {
      appContext.cacheDir.listFiles { _, name ->
        name.startsWith("p2p_in_") || name.startsWith("p2p_out_")
      }?.forEach { shredFile(it) }
    }
  }

  fun release() {
    disconnectAll()
    runCatching { factory?.dispose() }
    factory = null
    scope.cancel()
  }

  private fun sanitizeId(raw: String): String =
    raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48)

  private fun shredFile(file: File) {
    if (!file.exists()) return
    runCatching {
      val len = file.length().coerceAtMost(128 * 1024).toInt()
      if (len > 0) {
        val noise = ByteArray(len)
        SecureRandom().nextBytes(noise)
        FileOutputStream(file).use { it.write(noise) }
      }
    }
    file.delete()
  }

  private open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(desc: SessionDescription?) = Unit
    override fun onSetSuccess() = Unit
    override fun onCreateFailure(error: String?) = Unit
    override fun onSetFailure(error: String?) = Unit
  }

  companion object {
    private const val TAG = "VaultP2P"
    const val CHUNK_BYTES = 32 * 1024 // 32 KB DataChannel frames
    private const val MAX_BUFFERED_BYTES = 1024L * 1024L // 1 MB backpressure cap
    private const val CONNECT_TIMEOUT_MS = 14_000L
    private const val UI_HYSTERESIS_MS = 3_000L
    private const val KEEPALIVE_INTERVAL_MS = 5_000L
    private const val HEARTBEAT_TIMEOUT_MS = 15_000L
    private const val RESUME_DUAL_ROUTE_WINDOW_MS = 4_000L
    private const val MAX_JSON_BUFFERED_BYTES = 512L * 1024L
    private const val BG_GRACE_PERIOD_MS = 90_000L
    private const val SIGNAL_MAX_AGE_MS = 30_000L
    private const val MAX_ICE_RESTARTS = 2
    private const val DATA_CHANNEL_LABEL = "vc_e2ee_v2"
    private const val BINARY_FRAME_MAGIC: Byte = 0x56
    private const val MSG_ID_FIELD_BYTES = 36

    private const val SIGNAL_PING = "ping"
    private const val SIGNAL_OFFER = "offer"
    private const val SIGNAL_ANSWER = "answer"
    private const val SIGNAL_ICE = "ice"

    const val TYPE_KEEPALIVE_PING = "keepalive_ping"
    const val TYPE_KEEPALIVE_PONG = "keepalive_pong"
    const val TYPE_FILE_META = "file_meta"
    const val TYPE_FILE_ACK = "file_ack"
    const val TYPE_FILE_RESUME_REQ = "file_resume_req"

    private val STUN_SERVERS = listOf(
      PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
      PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
      PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
      PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
      PeerConnection.IceServer.builder("stun:stun.stunprotocol.org:3478").createIceServer()
    )
  }
}
