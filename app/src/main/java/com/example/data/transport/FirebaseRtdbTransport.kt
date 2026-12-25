package com.example.data.transport

import android.content.Context
import android.util.Log
import com.example.core.firebase.FirebaseConfig
import com.example.core.firebase.awaitTask
import com.example.domain.model.DeliveryState
import com.example.domain.model.TransportMode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseException
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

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

  private val registerMutex = Mutex()
  private val isPollingInbox = AtomicBoolean(false)

  @Volatile
  private var activeUid: String? = null

  @Volatile
  private var activeVaultId: String? = null

  @Volatile
  private var registeredVaultId: String? = null

  @Volatile
  private var activePublicKeyB64: String? = null

  @Volatile
  private var lastPermissionDeniedAtMs: Long = 0L

  @Volatile
  private var lastPermissionDeniedVaultId: String? = null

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
      _isRelayReady.value && registeredVaultId != null -> TransportConnectionState.RELAY_STANDBY
      isSignedIn && registeredVaultId == null && lastPermissionDeniedAtMs > 0L -> TransportConnectionState.LOCAL_ONLY
      isSignedIn -> TransportConnectionState.CONNECTING
      else -> TransportConnectionState.LOCAL_ONLY
    }
  }

  /**
   * Signs in silently via Firebase Anonymous Auth, ensures the ID token is minted,
   * uploads ONLY `{ ownerUid, publicKey }` to `users/{myVcId}`, and ONLY AFTER that
   * write succeeds attaches the `inboxes/{myVcId}/messages` and `signals/{myVcId}` listeners.
   * Serialized with [registerMutex] so concurrent startup/resume calls never race.
   * Never writes `online`, `lastSeen`, or `onDisconnect()`.
   */
  suspend fun connectAndRegister(
    myVcId: String,
    myPublicKeyB64: String,
    force: Boolean = false
  ): Boolean = withContext(Dispatchers.IO) {
    registerMutex.withLock {
      val cleanId = myVcId.trim().uppercase()
      if (cleanId.isBlank() || myPublicKeyB64.isBlank()) {
        _isRelayReady.value = false
        refreshConnectionState()
        return@withLock false
      }
      if (myPublicKeyB64.length > MAX_PUBLIC_KEY_CHARS) {
        _isRelayReady.value = false
        refreshConnectionState()
        return@withLock false
      }

      // Already registered with this exact ID & key and listeners attached
      if (!force &&
        isSignedIn &&
        registeredVaultId == cleanId &&
        activePublicKeyB64 == myPublicKeyB64 &&
        _isRelayReady.value
      ) {
        startInboxListener(cleanId)
        startSignalsListener(cleanId)
        return@withLock true
      }

      // Avoid hammering RTDB after explicit Permission Denied unless user forces retry
      val now = System.currentTimeMillis()
      if (!force &&
        lastPermissionDeniedVaultId == cleanId &&
        (now - lastPermissionDeniedAtMs) < PERMISSION_DENIED_COOLDOWN_MS
      ) {
        refreshConnectionState()
        return@withLock false
      }

      val firebaseAuth = auth
      val db = database
      if (firebaseAuth == null || db == null) {
        Log.e(TAG, "FirebaseAuth or FirebaseDatabase instance is null; check FirebaseConfig")
        _isRelayReady.value = false
        refreshConnectionState()
        return@withLock false
      }

      _connectionState.value = if (_hasAnyDirectP2p.value) {
        TransportConnectionState.CONNECTED_E2EE
      } else {
        TransportConnectionState.CONNECTING
      }

      val uid = try {
        val current = firebaseAuth.currentUser
        val user = if (current != null && current.uid.isNotBlank()) {
          current
        } else {
          val result = withTimeoutOrNull(AUTH_TIMEOUT_MS) {
            firebaseAuth.signInAnonymously().awaitTask()
          }
          if (result == null) {
            Log.e(TAG, "Anonymous auth timed out after ${AUTH_TIMEOUT_MS}ms")
            null
          } else {
            result.user
          }
        }
        // Guarantee the Auth ID token is ready before RTDB evaluates security rules
        if (user != null) {
          withTimeoutOrNull(AUTH_TIMEOUT_MS) {
            user.getIdToken(false).awaitTask()
          }
        }
        user?.uid
      } catch (e: Exception) {
        Log.e(TAG, "Anonymous auth failed: ${e.javaClass.simpleName}: ${e.message}", e)
        null
      }

      if (uid.isNullOrBlank()) {
        _isRelayReady.value = false
        refreshConnectionState()
        return@withLock false
      }

      activeUid = uid
      activeVaultId = cleanId
      activePublicKeyB64 = myPublicKeyB64
      attachConnectedMonitor(db)

      // Strictly write ONLY { ownerUid, publicKey } BEFORE attaching inbox/signals listeners
      // so RTDB rules checking root.child('users/' + $vcId + '/ownerUid').val() === auth.uid pass.
      val uploaded = try {
        val userRef = db.getReference(PATH_USERS).child(cleanId)
        val payload = mapOf(
          FIELD_OWNER_UID to uid,
          FIELD_PUBLIC_KEY to myPublicKeyB64
        )
        val ok = withTimeoutOrNull(RTDB_TIMEOUT_MS) {
          userRef.setValue(payload).awaitTask()
          true
        }
        if (ok != true) {
          Log.e(TAG, "Timed out publishing users/$cleanId public key")
          false
        } else {
          true
        }
      } catch (e: Exception) {
        val isPermDenied = e is DatabaseException &&
          e.message?.contains("Permission denied", ignoreCase = true) == true
        if (isPermDenied) {
          lastPermissionDeniedAtMs = System.currentTimeMillis()
          lastPermissionDeniedVaultId = cleanId
          Log.e(
            TAG,
            "Permission denied publishing users/$cleanId (uid=${uid.take(8)}…, pubKeyLen=${myPublicKeyB64.length}). " +
              "Ensure RTDB rules allow auth!=null write to users/\$vcId ({ownerUid, publicKey}) and " +
              "anonymous sign-in is enabled in Firebase Console."
          )
        } else {
          Log.e(TAG, "Rule/write error publishing users/$cleanId: ${e.javaClass.simpleName}: ${e.message}", e)
        }
        false
      }

      if (uploaded) {
        lastPermissionDeniedAtMs = 0L
        lastPermissionDeniedVaultId = null
        registeredVaultId = cleanId
        _isRelayReady.value = true
        // Only attach listeners AFTER users/{cleanId} is confirmed written
        startInboxListener(cleanId)
        startSignalsListener(cleanId)
      } else {
        registeredVaultId = null
        _isRelayReady.value = false
        stopInboxListener()
        stopSignalsListener()
      }
      refreshConnectionState()
      uploaded
    }
  }

  private fun attachConnectedMonitor(db: FirebaseDatabase) {
    if (connectedListener != null) return
    val infoRef = db.getReference(".info/connected")
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        val connected = snapshot.getValue(Boolean::class.java) == true
        _isRelayReady.value = connected && isSignedIn && registeredVaultId != null
        refreshConnectionState()
      }

      override fun onCancelled(error: DatabaseError) {
        Log.w(TAG, ".info/connected cancelled: code=${error.code} msg=${error.message}")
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
    if (cleanId.isBlank() || !isSignedIn || registeredVaultId != cleanId) return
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
      override fun onCancelled(error: DatabaseError) {
        Log.e(TAG, "Inbox listener cancelled for inboxes/$cleanId/messages: code=${error.code} msg=${error.message}")
        stopInboxListener()
        if (error.code == DatabaseError.PERMISSION_DENIED) {
          lastPermissionDeniedAtMs = System.currentTimeMillis()
          lastPermissionDeniedVaultId = cleanId
          _isRelayReady.value = false
          refreshConnectionState()
        }
      }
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
   * Lightweight single-shot foreground inbox pull used by the active chat poller (~850ms)
   * and immediate post-send sync so new messages arrive instantly even if a push callback lags.
   * Guarded by [isPollingInbox] so slow connections never pile up concurrent requests.
   */
  suspend fun pollInboxOnce(myVcId: String): List<IncomingRtdbEnvelope> = withContext(Dispatchers.IO) {
    val cleanId = myVcId.trim().uppercase()
    if (cleanId.isBlank() || !isSignedIn || registeredVaultId != cleanId) return@withContext emptyList()
    val db = database ?: return@withContext emptyList()
    if (!isPollingInbox.compareAndSet(false, true)) return@withContext emptyList()
    try {
      val snap = withTimeoutOrNull(INBOX_POLL_TIMEOUT_MS) {
        db.getReference(PATH_INBOXES).child(cleanId).child(PATH_MESSAGES).get().awaitTask()
      } ?: return@withContext emptyList()
      if (!snap.exists()) return@withContext emptyList()
      buildList {
        for (child in snap.children) {
          val msgId = child.key?.takeIf { it.isNotBlank() } ?: continue
          val fromUid = child.child(FIELD_FROM_UID).getValue(String::class.java).orEmpty()
          val payload = child.child(FIELD_PAYLOAD).getValue(String::class.java).orEmpty()
          if (fromUid.isBlank() || payload.isBlank()) {
            runCatching { child.ref.removeValue() }
            continue
          }
          add(IncomingRtdbEnvelope(msgId, fromUid, payload))
        }
      }
    } catch (_: Exception) {
      emptyList()
    } finally {
      isPollingInbox.set(false)
    }
  }

  /**
   * Listens for temporary encrypted WebRTC SDP/ICE signals at `signals/{myVcId}`.
   */
  fun startSignalsListener(myVcId: String) {
    val cleanId = myVcId.trim().uppercase()
    if (cleanId.isBlank() || !isSignedIn || registeredVaultId != cleanId) return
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
      override fun onCancelled(error: DatabaseError) {
        Log.e(TAG, "Signals listener cancelled for signals/$cleanId: code=${error.code} msg=${error.message}")
        stopSignalsListener()
        if (error.code == DatabaseError.PERMISSION_DENIED) {
          lastPermissionDeniedAtMs = System.currentTimeMillis()
          lastPermissionDeniedVaultId = cleanId
          _isRelayReady.value = false
          refreshConnectionState()
        }
      }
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
      val cleanId = peerVcId.trim().uppercase()
      val db = database ?: return@withContext Result.failure(IllegalStateException("Firebase unavailable"))
      if (!isSignedIn) {
        return@withContext Result.failure(IllegalStateException("Not connected to directory"))
      }

      var lastError: Throwable? = null
      for (attempt in 1..2) {
        try {
          val snap = withTimeoutOrNull(RTDB_TIMEOUT_MS) {
            db.getReference(PATH_USERS).child(cleanId).get().awaitTask()
          }
          if (snap == null) {
            lastError = IllegalStateException("Directory lookup timed out")
            Log.w(TAG, "fetchPeerDirectory($cleanId) attempt $attempt timed out")
          } else if (!snap.exists()) {
            lastError = IllegalStateException("Vault ID not found in directory")
            Log.w(TAG, "fetchPeerDirectory($cleanId) attempt $attempt returned missing node")
          } else {
            val pubKey = snap.child(FIELD_PUBLIC_KEY).getValue(String::class.java)?.trim().orEmpty()
            if (pubKey.isBlank() || pubKey.length > MAX_PUBLIC_KEY_CHARS) {
              return@withContext Result.failure(IllegalStateException("Peer public key unavailable"))
            }
            val ownerUid = snap.child(FIELD_OWNER_UID).getValue(String::class.java).orEmpty()
            return@withContext Result.success(
              PeerDirectoryEntry(
                vaultId = cleanId,
                publicKeyB64 = pubKey,
                ownerUid = ownerUid
              )
            )
          }
        } catch (e: Exception) {
          lastError = e
          Log.e(TAG, "fetchPeerDirectory($cleanId) attempt $attempt error: ${e.javaClass.simpleName}: ${e.message}")
        }
        if (attempt < 2) delay(350L)
      }
      Result.failure(lastError ?: IllegalStateException("Vault ID not found in directory"))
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
    }.onFailure { e ->
      Log.e(TAG, "pushSealedInboxEnvelope($toVcId/$msgId) failed: ${e.javaClass.simpleName}: ${e.message}")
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
    }.onFailure { e ->
      Log.e(TAG, "pushEncryptedSignal($toVcId/$signalId) failed: ${e.javaClass.simpleName}: ${e.message}")
    }
  }

  fun onAppBackgrounded() {
    // Keep inbox and signaling listeners alive inside the Application-scoped hub / Foreground Service
    // so incoming messages still trigger notifications and P2P stays connected during app switches.
  }

  fun onAppForegrounded() {
    val myId = registeredVaultId ?: return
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
    registeredVaultId = null
    activePublicKeyB64 = null
    lastPermissionDeniedAtMs = 0L
    lastPermissionDeniedVaultId = null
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
    private const val TAG = "VaultRTDB"
    // Strictly below RTDB rule ceilings: publicKey <= 1024, inbox payload <= 180000, signal payload <= 32000
    const val MAX_PUBLIC_KEY_CHARS = 1024
    const val MAX_INBOX_PAYLOAD_CHARS = 160_000
    const val MAX_SIGNAL_PAYLOAD_CHARS = 30_000
    // Max raw media bytes that safely fit inside MAX_INBOX_PAYLOAD_CHARS after Base64 + JSON + sealing
    const val MAX_INLINE_MEDIA_BYTES = 105_000

    const val TYPE_TEXT = "text"
    const val TYPE_MESSAGE = "message"
    const val TYPE_DELETE_FOR_EVERYONE = "delete_for_everyone"
    const val TYPE_TIMER_UPDATE = "timer_update"
    const val TYPE_REACTION = "reaction"
    const val TYPE_BUCKET_UPDATE = "bucket_update"
    const val TYPE_POLL_VOTE = "poll_vote"
    const val TYPE_SECRET_REVEAL = "secret_reveal"
    const val TYPE_DELIVERY_ACK = "delivery_ack"
    const val TYPE_READ_ACK = "read_ack"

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
    private const val INBOX_POLL_TIMEOUT_MS = 3_500L
    private const val PERMISSION_DENIED_COOLDOWN_MS = 60_000L
  }
}
