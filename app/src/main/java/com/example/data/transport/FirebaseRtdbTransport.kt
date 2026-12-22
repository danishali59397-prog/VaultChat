package com.example.data.transport

import android.content.Context
import com.example.core.firebase.FirebaseConfig
import com.example.core.firebase.awaitTask
import com.example.domain.model.DeliveryState
import com.example.domain.model.TransportMode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Minimal public directory entry matching strict Firebase rules:
 * `users/{vcId}` -> `{ ownerUid, publicKey }` ONLY.
 * Zero `online`, `lastSeen`, or `onDisconnect()` metadata is stored or queried.
 */
data class PeerDirectoryEntry(
  val vaultId: String,
  val publicKeyB64: String,
  val ownerUid: String
)

/**
 * Sealed-sender inbox envelope matching strict Firebase rules:
 * `inboxes/{peerVcId}/messages/{msgId}` -> `{ fromUid, payload }` ONLY.
 * `from`, `type`, `ts`, `ttlSec`, and `silent` live strictly inside the AES-256-GCM payload.
 */
data class IncomingRtdbEnvelope(
  val msgId: String,
  val fromUid: String,
  val payload: String
)

/**
 * Temporary encrypted WebRTC SDP/ICE signal matching strict Firebase rules:
 * `signals/{peerVcId}/{signalId}` -> `{ fromUid, payload }` ONLY.
 */
data class IncomingRtdbSignal(
  val signalId: String,
  val fromUid: String,
  val payload: String
)

/**
 * Firebase Realtime Database + Anonymous Auth adapter strictly scoped to:
 * 1. Public-key directory (`users/{vcId}`: `{ ownerUid, publicKey }` only — zero presence/lastSeen).
 * 2. Offline fallback queue for small sealed-sender text/control packets (`inboxes/{peerVcId}/messages/{msgId}`).
 * 3. Temporary encrypted WebRTC SDP/ICE signaling (`signals/{peerVcId}/{signalId}`).
 *
 * Security invariants:
 * - Zero `online`, `lastSeen`, or `onDisconnect()` writes anywhere.
 * - Zero large media/video uploads ever touch Firebase.
 * - Every consumed inbox message and signal node is deleted immediately.
 */
class FirebaseRtdbTransport(
  context: Context,
  private val localRelay: ChatRelayRepository
) : RealTimeTransport {

  private val appContext = context.applicationContext

  private val _connectionState = MutableStateFlow(TransportConnectionState.LOCAL_ONLY)
  override val connectionState: StateFlow<TransportConnectionState> = _connectionState.asStateFlow()

  private val _isRelayReady = MutableStateFlow(false)
  val isRelayReady: StateFlow<Boolean> = _isRelayReady.asStateFlow()

  private val _hasAnyDirectP2p = MutableStateFlow(false)

  override val isCloudConfigured: Boolean = true

  private val _incomingEnvelopes = MutableSharedFlow<IncomingRtdbEnvelope>(extraBufferCapacity = 64)
  val incomingEnvelopes: SharedFlow<IncomingRtdbEnvelope> = _incomingEnvelopes.asSharedFlow()

  private val _incomingSignals = MutableSharedFlow<IncomingRtdbSignal>(extraBufferCapacity = 128)
  val incomingSignals: SharedFlow<IncomingRtdbSignal> = _incomingSignals.asSharedFlow()

  @Volatile
  private var activeUid: String? = null

  @Volatile
  private var activeVaultId: String? = null

  @Volatile
  private var activePublicKeyB64: String? = null

  private var connectedListenerRef: DatabaseReference? = null
  private var connectedListener: ValueEventListener? = null

  private var inboxRef: DatabaseReference? = null
  private var inboxVaultId: String? = null
  private var inboxChildListener: ChildEventListener? = null

  private var signalsRef: DatabaseReference? = null
  private var signalsVaultId: String? = null
  private var signalsChildListener: ChildEventListener? = null

  private val auth: FirebaseAuth? get() = FirebaseConfig.getAuth(appContext)
  private val database: FirebaseDatabase? get() = FirebaseConfig.getDatabase(appContext)

  val isSignedIn: Boolean get() = !activeUid.isNullOrBlank()
  val currentUid: String? get() = activeUid

  /**
   * Reflects whether at least one real WebRTC DataChannel is currently open.
   * Only when true does the global header badge display "P2P Direct".
   */
  fun setAnyDirectP2pOpen(anyOpen: Boolean) {
    _hasAnyDirectP2p.value = anyOpen
    refreshConnectionState()
  }

  private fun refreshConnectionState() {
    _connectionState.value = when {
      _hasAnyDirectP2p.value -> TransportConnectionState.CONNECTED_E2EE
      _isRelayReady.value -> TransportConnectionState.RELAY_STANDBY
      isSignedIn -> TransportConnectionState.CONNECTING
      else -> TransportConnectionState.LOCAL_ONLY
    }
  }

  /**
   * Signs in silently via Firebase Anonymous Auth and uploads ONLY `{ ownerUid, publicKey }`
   * to `users/{myVcId}`. Never writes `online`, `lastSeen`, or `onDisconnect()`.
   */
  suspend fun connectAndRegister(
    myVcId: String,
    myPublicKeyB64: String
  ): Boolean = withContext(Dispatchers.IO) {
    val cleanId = myVcId.trim().uppercase()
    if (cleanId.isBlank() || myPublicKeyB64.isBlank()) {
      _isRelayReady.value = false
      refreshConnectionState()
      return@withContext false
    }
    if (myPublicKeyB64.length > MAX_PUBLIC_KEY_CHARS) {
      _isRelayReady.value = false
      refreshConnectionState()
      return@withContext false
    }

    activeVaultId = cleanId
    activePublicKeyB64 = myPublicKeyB64
    _connectionState.value = if (_hasAnyDirectP2p.value) {
      TransportConnectionState.CONNECTED_E2EE
    } else {
      TransportConnectionState.CONNECTING
    }

    val firebaseAuth = auth
    val db = database
    if (firebaseAuth == null || db == null) {
      _isRelayReady.value = false
      refreshConnectionState()
      return@withContext false
    }

    val uid = runCatching {
      val current = firebaseAuth.currentUser
      if (current != null && current.uid.isNotBlank()) {
        current.uid
      } else {
        val result = withTimeoutOrNull(AUTH_TIMEOUT_MS) {
          firebaseAuth.signInAnonymously().awaitTask()
        } ?: return@runCatching null
        result.user?.uid
      }
    }.getOrNull()

    if (uid.isNullOrBlank()) {
      _isRelayReady.value = false
      refreshConnectionState()
      return@withContext false
    }

    activeUid = uid
    attachConnectedMonitor(db)

    // Strictly write ONLY { ownerUid, publicKey } matching RTDB rules
    val uploaded = runCatching {
      val userRef = db.getReference(PATH_USERS).child(cleanId)
      val payload = mapOf(
        FIELD_OWNER_UID to uid,
        FIELD_PUBLIC_KEY to myPublicKeyB64
      )
      withTimeoutOrNull(RTDB_TIMEOUT_MS) {
        userRef.setValue(payload).awaitTask()
        true
      } ?: false
    }.getOrDefault(false)

    if (uploaded) {
      _isRelayReady.value = true
      startInboxListener(cleanId)
      startSignalsListener(cleanId)
    }
    refreshConnectionState()
    uploaded
  }

  private fun attachConnectedMonitor(db: FirebaseDatabase) {
    detachConnectedListener()
    val infoRef = db.getReference(".info/connected")
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        val connected = snapshot.getValue(Boolean::class.java) == true
        _isRelayReady.value = connected && isSignedIn
        refreshConnectionState()
      }

      override fun onCancelled(error: DatabaseError) {
        _isRelayReady.value = false
        refreshConnectionState()
      }
    }
    connectedListenerRef = infoRef
    connectedListener = listener
    infoRef.addValueEventListener(listener)
  }

  private fun detachConnectedListener() {
    val ref = connectedListenerRef
    val listener = connectedListener
    if (ref != null && listener != null) {
      runCatching { ref.removeEventListener(listener) }
    }
    connectedListenerRef = null
    connectedListener = null
  }

  /**
   * Listens for sealed-sender offline fallback envelopes in `inboxes/{myVcId}/messages`.
   */
  fun startInboxListener(myVcId: String) {
    val cleanId = myVcId.trim().uppercase()
    if (cleanId.isBlank() || !isSignedIn) return
    val db = database ?: return
    val targetRef = db.getReference(PATH_INBOXES).child(cleanId).child(PATH_MESSAGES)
    if (inboxChildListener != null && inboxVaultId == cleanId) return

    stopInboxListener()
    val listener = object : ChildEventListener {
      override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
        val msgId = snapshot.key?.takeIf { it.isNotBlank() } ?: return
        val fromUid = snapshot.child(FIELD_FROM_UID).getValue(String::class.java).orEmpty()
        val payload = snapshot.child(FIELD_PAYLOAD).getValue(String::class.java).orEmpty()
        if (fromUid.isBlank() || payload.isBlank()) {
          // Clean up malformed entry defensively
          runCatching { snapshot.ref.removeValue() }
          return
        }
        _incomingEnvelopes.tryEmit(IncomingRtdbEnvelope(msgId, fromUid, payload))
      }

      override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
      override fun onChildRemoved(snapshot: DataSnapshot) = Unit
      override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
      override fun onCancelled(error: DatabaseError) = Unit
    }
    inboxRef = targetRef
    inboxVaultId = cleanId
    inboxChildListener = listener
    targetRef.addChildEventListener(listener)
  }

  fun stopInboxListener() {
    val ref = inboxRef
    val listener = inboxChildListener
    if (ref != null && listener != null) {
      runCatching { ref.removeEventListener(listener) }
    }
    inboxRef = null
    inboxVaultId = null
    inboxChildListener = null
  }

  /**
   * Listens for temporary encrypted WebRTC SDP/ICE signals at `signals/{myVcId}`.
   */
  fun startSignalsListener(myVcId: String) {
    val cleanId = myVcId.trim().uppercase()
    if (cleanId.isBlank() || !isSignedIn) return
    val db = database ?: return
    val targetRef = db.getReference(PATH_SIGNALS).child(cleanId)
    if (signalsChildListener != null && signalsVaultId == cleanId) return

    stopSignalsListener()
    val listener = object : ChildEventListener {
      override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
        val signalId = snapshot.key?.takeIf { it.isNotBlank() } ?: return
        val fromUid = snapshot.child(FIELD_FROM_UID).getValue(String::class.java).orEmpty()
        val payload = snapshot.child(FIELD_PAYLOAD).getValue(String::class.java).orEmpty()
        if (fromUid.isBlank() || payload.isBlank()) {
          runCatching { snapshot.ref.removeValue() }
          return
        }
        _incomingSignals.tryEmit(IncomingRtdbSignal(signalId, fromUid, payload))
      }

      override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
      override fun onChildRemoved(snapshot: DataSnapshot) = Unit
      override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
      override fun onCancelled(error: DatabaseError) = Unit
    }
    signalsRef = targetRef
    signalsVaultId = cleanId
    signalsChildListener = listener
    targetRef.addChildEventListener(listener)
  }

  fun stopSignalsListener() {
    val ref = signalsRef
    val listener = signalsChildListener
    if (ref != null && listener != null) {
      runCatching { ref.removeEventListener(listener) }
    }
    signalsRef = null
    signalsVaultId = null
    signalsChildListener = null
  }

  suspend fun removeEnvelope(myVcId: String, msgId: String) = withContext(Dispatchers.IO) {
    val db = database ?: return@withContext
    val cleanId = myVcId.trim().uppercase()
    if (cleanId.isBlank() || msgId.isBlank()) return@withContext
    runCatching {
      withTimeoutOrNull(RTDB_TIMEOUT_MS) {
        db.getReference(PATH_INBOXES)
          .child(cleanId)
          .child(PATH_MESSAGES)
          .child(msgId)
          .removeValue()
          .awaitTask()
      }
    }
  }

  suspend fun removeSignal(myVcId: String, signalId: String) = withContext(Dispatchers.IO) {
    val db = database ?: return@withContext
    val cleanId = myVcId.trim().uppercase()
    if (cleanId.isBlank() || signalId.isBlank()) return@withContext
    runCatching {
      withTimeoutOrNull(RTDB_TIMEOUT_MS) {
        db.getReference(PATH_SIGNALS)
          .child(cleanId)
          .child(signalId)
          .removeValue()
          .awaitTask()
      }
    }
  }

  /**
   * Fetches peer's public key and auth ownerUid from `users/{peerVcId}` ONLY.
   * Zero presence / online / lastSeen lookup.
   */
  suspend fun fetchPeerDirectory(peerVcId: String): Result<PeerDirectoryEntry> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanId = peerVcId.trim().uppercase()
        val db = database ?: error("Firebase unavailable")
        if (!isSignedIn) error("Not connected to directory")
        val snap = withTimeoutOrNull(RTDB_TIMEOUT_MS) {
          db.getReference(PATH_USERS).child(cleanId).get().awaitTask()
        } ?: error("Directory lookup timed out")
        if (!snap.exists()) error("Vault ID not found in directory")
        val pubKey = snap.child(FIELD_PUBLIC_KEY).getValue(String::class.java)?.trim().orEmpty()
        if (pubKey.isBlank() || pubKey.length > MAX_PUBLIC_KEY_CHARS) {
          error("Peer public key unavailable")
        }
        val ownerUid = snap.child(FIELD_OWNER_UID).getValue(String::class.java).orEmpty()
        PeerDirectoryEntry(
          vaultId = cleanId,
          publicKeyB64 = pubKey,
          ownerUid = ownerUid
        )
      }
    }

  /**
   * Pushes a sealed-sender offline fallback envelope strictly matching rules:
   * `inboxes/{peerVcId}/messages/{msgId}` -> `{ fromUid, payload }` ONLY (`payload` <= 180,000 chars).
   */
  suspend fun pushSealedInboxEnvelope(
    toVcId: String,
    msgId: String,
    sealedPayloadB64: String
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanTo = toVcId.trim().uppercase()
      require(sealedPayloadB64.length <= MAX_INBOX_PAYLOAD_CHARS) {
        "Media/files stream directly over P2P when peer connects"
      }
      val uid = activeUid ?: error("Not signed in to Firebase")
      val db = database ?: error("Firebase unavailable")
      val map = mapOf(
        FIELD_FROM_UID to uid,
        FIELD_PAYLOAD to sealedPayloadB64
      )
      val done = withTimeoutOrNull(RTDB_TIMEOUT_MS) {
        db.getReference(PATH_INBOXES)
          .child(cleanTo)
          .child(PATH_MESSAGES)
          .child(msgId)
          .setValue(map)
          .awaitTask()
        true
      } ?: error("Relay push timed out")
      check(done) { "Relay push failed" }
    }
  }

  /**
   * Pushes a temporary encrypted WebRTC SDP/ICE signal strictly matching rules:
   * `signals/{peerVcId}/{signalId}` -> `{ fromUid, payload }` ONLY (`payload` <= 32,000 chars).
   * Never writes directly to `signals/{peerVcId}`.
   */
  suspend fun pushEncryptedSignal(
    toVcId: String,
    signalId: String,
    sealedPayloadB64: String
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanTo = toVcId.trim().uppercase()
      require(signalId.isNotBlank()) { "Signal ID required" }
      require(sealedPayloadB64.length <= MAX_SIGNAL_PAYLOAD_CHARS) {
        "Encrypted signal exceeds 32 KB rule limit"
      }
      val uid = activeUid ?: error("Not signed in to Firebase")
      val db = database ?: error("Firebase unavailable")
      val map = mapOf(
        FIELD_FROM_UID to uid,
        FIELD_PAYLOAD to sealedPayloadB64
      )
      val done = withTimeoutOrNull(RTDB_TIMEOUT_MS) {
        db.getReference(PATH_SIGNALS)
          .child(cleanTo)
          .child(signalId)
          .setValue(map)
          .awaitTask()
        true
      } ?: error("Signal push timed out")
      check(done) { "Signal push failed" }
    }
  }

  fun onAppBackgrounded() {
    stopInboxListener()
    stopSignalsListener()
  }

  fun onAppForegrounded() {
    val myId = activeVaultId ?: return
    if (!isSignedIn) return
    startInboxListener(myId)
    startSignalsListener(myId)
  }

  fun detachAll() {
    stopInboxListener()
    stopSignalsListener()
    detachConnectedListener()
  }

  fun resetForWipe() {
    detachAll()
    activeUid = null
    activeVaultId = null
    activePublicKeyB64 = null
    _isRelayReady.value = false
    _hasAnyDirectP2p.value = false
    _connectionState.value = TransportConnectionState.LOCAL_ONLY
  }

  // Legacy interface bridge
  override suspend fun sendEnvelope(packet: EncryptedPacket): DeliveryOutcome {
    return if (_hasAnyDirectP2p.value) {
      DeliveryOutcome(
        transportUsed = TransportMode.DIRECT_P2P,
        deliveryState = DeliveryState.P2P_DELIVERED,
        relayBlobPurged = true
      )
    } else if (_isRelayReady.value) {
      DeliveryOutcome(
        transportUsed = TransportMode.BLIND_RELAY,
        deliveryState = DeliveryState.RELAYED_PURGED,
        relayBlobPurged = true
      )
    } else {
      localRelay.dispatchEncryptedPacket(packet, TransportMode.BLIND_RELAY)
    }
  }

  override fun observeIncomingEnvelopes(myVaultId: String): Flow<EncryptedPacket> = emptyFlow()

  override suspend fun acknowledgeDelivery(packetId: String) = Unit

  override suspend fun publishEncryptedStatus(envelope: EncryptedStatusEnvelope) = Unit

  companion object {
    // Strictly below RTDB rule ceilings: publicKey <= 1024, inbox payload <= 180000, signal payload <= 32000
    const val MAX_PUBLIC_KEY_CHARS = 1024
    const val MAX_INBOX_PAYLOAD_CHARS = 160_000
    const val MAX_SIGNAL_PAYLOAD_CHARS = 30_000

    const val TYPE_TEXT = "text"
    const val TYPE_DELETE_FOR_EVERYONE = "delete_for_everyone"
    const val TYPE_TIMER_UPDATE = "timer_update"
    const val TYPE_REACTION = "reaction"
    const val TYPE_BUCKET_UPDATE = "bucket_update"

    private const val PATH_USERS = "users"
    private const val PATH_INBOXES = "inboxes"
    private const val PATH_MESSAGES = "messages"
    private const val PATH_SIGNALS = "signals"

    private const val FIELD_OWNER_UID = "ownerUid"
    private const val FIELD_PUBLIC_KEY = "publicKey"
    private const val FIELD_FROM_UID = "fromUid"
    private const val FIELD_PAYLOAD = "payload"

    private const val AUTH_TIMEOUT_MS = 10_000L
    private const val RTDB_TIMEOUT_MS = 8_000L
  }
}
