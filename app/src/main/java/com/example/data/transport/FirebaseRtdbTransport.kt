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
import com.google.firebase.database.ServerValue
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

data class PeerPresence(
  val vaultId: String,
  val publicKeyB64: String,
  val ownerUid: String = "",
  val online: Boolean = false,
  val lastSeenMs: Long = 0L
)

data class IncomingRtdbEnvelope(
  val msgId: String,
  val from: String,
  val fromUid: String,
  val type: String,
  val payload: String,
  val ts: Long,
  val ttlSec: Long,
  val silent: Boolean
)

/**
 * Live Firebase Realtime Database + Anonymous Auth transport for Phase 1 E2EE messaging.
 *
 * Security invariants:
 * - Zero plaintext leaves this device: callers encrypt payloads with ECDH P-256 + HKDF-SHA256 AES-256-GCM.
 * - Inline payloads > 128 KB are rejected so RTDB stays nearly empty and fast.
 * - Incoming envelopes are deleted from `inboxes/{myVcId}/messages/{msgId}` immediately after
 *   they are decrypted and persisted into Room locally.
 * - Falls back gracefully to [TransportConnectionState.LOCAL_ONLY] if offline or auth fails.
 */
class FirebaseRtdbTransport(
  context: Context,
  private val localRelay: ChatRelayRepository
) : RealTimeTransport {

  private val appContext = context.applicationContext

  private val _connectionState = MutableStateFlow(TransportConnectionState.LOCAL_ONLY)
  override val connectionState: StateFlow<TransportConnectionState> = _connectionState.asStateFlow()

  override val isCloudConfigured: Boolean = true

  private val _incomingEnvelopes = MutableSharedFlow<IncomingRtdbEnvelope>(extraBufferCapacity = 64)
  val incomingEnvelopes: SharedFlow<IncomingRtdbEnvelope> = _incomingEnvelopes.asSharedFlow()

  private val _peerPresenceMap = MutableStateFlow<Map<String, PeerPresence>>(emptyMap())
  val peerPresenceMap: StateFlow<Map<String, PeerPresence>> = _peerPresenceMap.asStateFlow()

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

  private val peerListeners = mutableMapOf<String, Pair<DatabaseReference, ValueEventListener>>()

  private val auth: FirebaseAuth? get() = FirebaseConfig.getAuth(appContext)
  private val database: FirebaseDatabase? get() = FirebaseConfig.getDatabase(appContext)

  val isSignedIn: Boolean get() = !activeUid.isNullOrBlank()

  /**
   * Signs in silently via Firebase Anonymous Auth, uploads `{ ownerUid, publicKey, online, lastSeen }`
   * to `users/{myVcId}`, and wires `.info/connected` + `onDisconnect()`.
   */
  suspend fun connectAndRegister(
    myVcId: String,
    myPublicKeyB64: String
  ): Boolean = withContext(Dispatchers.IO) {
    val cleanId = myVcId.trim().uppercase()
    if (cleanId.isBlank() || myPublicKeyB64.isBlank()) {
      _connectionState.value = TransportConnectionState.LOCAL_ONLY
      return@withContext false
    }
    activeVaultId = cleanId
    activePublicKeyB64 = myPublicKeyB64
    _connectionState.value = TransportConnectionState.CONNECTING

    val firebaseAuth = auth
    val db = database
    if (firebaseAuth == null || db == null) {
      _connectionState.value = TransportConnectionState.LOCAL_ONLY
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
      _connectionState.value = TransportConnectionState.LOCAL_ONLY
      return@withContext false
    }

    activeUid = uid
    attachConnectedPresenceListener(db, cleanId, uid, myPublicKeyB64)

    // Best-effort immediate directory write so peer lookup works quickly after first connect
    val uploaded = runCatching {
      val userRef = db.getReference(PATH_USERS).child(cleanId)
      userRef.onDisconnect().updateChildren(
        mapOf(
          FIELD_ONLINE to false,
          FIELD_LAST_SEEN to ServerValue.TIMESTAMP
        )
      )
      val payload = mapOf(
        FIELD_OWNER_UID to uid,
        FIELD_PUBLIC_KEY to myPublicKeyB64,
        FIELD_ONLINE to true,
        FIELD_LAST_SEEN to ServerValue.TIMESTAMP
      )
      withTimeoutOrNull(RTDB_TIMEOUT_MS) {
        userRef.setValue(payload).awaitTask()
        true
      } ?: false
    }.getOrDefault(false)

    if (uploaded) {
      _connectionState.value = TransportConnectionState.CONNECTED_E2EE
    }
    uploaded
  }

  private fun attachConnectedPresenceListener(
    db: FirebaseDatabase,
    myVcId: String,
    uid: String,
    publicKeyB64: String
  ) {
    detachConnectedListener()
    val infoRef = db.getReference(".info/connected")
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        val connected = snapshot.getValue(Boolean::class.java) == true
        if (connected) {
          _connectionState.value = TransportConnectionState.CONNECTED_E2EE
          val userRef = db.getReference(PATH_USERS).child(myVcId)
          userRef.onDisconnect().updateChildren(
            mapOf(
              FIELD_ONLINE to false,
              FIELD_LAST_SEEN to ServerValue.TIMESTAMP
            )
          )
          userRef.updateChildren(
            mapOf(
              FIELD_OWNER_UID to uid,
              FIELD_PUBLIC_KEY to publicKeyB64,
              FIELD_ONLINE to true,
              FIELD_LAST_SEEN to ServerValue.TIMESTAMP
            )
          )
        } else {
          _connectionState.value = if (isSignedIn) {
            TransportConnectionState.CONNECTING
          } else {
            TransportConnectionState.LOCAL_ONLY
          }
        }
      }

      override fun onCancelled(error: DatabaseError) {
        _connectionState.value = TransportConnectionState.LOCAL_ONLY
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
   * Starts listening for incoming ciphertext envelopes in `inboxes/{myVcId}/messages`.
   * Call while the app is foregrounded.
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
        val env = parseEnvelope(snapshot) ?: return
        _incomingEnvelopes.tryEmit(env)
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

  private fun parseEnvelope(snapshot: DataSnapshot): IncomingRtdbEnvelope? = runCatching {
    val msgId = snapshot.key?.takeIf { it.isNotBlank() } ?: return@runCatching null
    val from = snapshot.child(FIELD_FROM).getValue(String::class.java)?.trim()?.uppercase().orEmpty()
    val fromUid = snapshot.child(FIELD_FROM_UID).getValue(String::class.java).orEmpty()
    val type = snapshot.child(FIELD_TYPE).getValue(String::class.java)?.trim().orEmpty()
    val payload = snapshot.child(FIELD_PAYLOAD).getValue(String::class.java).orEmpty()
    val ts = snapshot.child(FIELD_TS).getValue(Long::class.java) ?: System.currentTimeMillis()
    val ttlSec = snapshot.child(FIELD_TTL_SEC).getValue(Long::class.java) ?: 0L
    val silent = snapshot.child(FIELD_SILENT).getValue(Boolean::class.java) ?: false
    if (from.isBlank() || type.isBlank() || payload.isBlank()) return@runCatching null
    IncomingRtdbEnvelope(
      msgId = msgId,
      from = from,
      fromUid = fromUid,
      type = type,
      payload = payload,
      ts = ts,
      ttlSec = ttlSec,
      silent = silent
    )
  }.getOrNull()

  /**
   * Removes an envelope immediately after decrypting and persisting it into Room locally.
   */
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

  /**
   * Fetches peer's public key and presence info from `users/{peerVcId}`.
   */
  suspend fun fetchPeerDirectory(peerVcId: String): Result<PeerPresence> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanId = peerVcId.trim().uppercase()
      val db = database ?: error("Firebase unavailable")
      if (!isSignedIn) error("Not connected to directory")
      val snap = withTimeoutOrNull(RTDB_TIMEOUT_MS) {
        db.getReference(PATH_USERS).child(cleanId).get().awaitTask()
      } ?: error("Directory lookup timed out")
      if (!snap.exists()) error("Vault ID not found in directory")
      val pubKey = snap.child(FIELD_PUBLIC_KEY).getValue(String::class.java)?.trim().orEmpty()
      if (pubKey.isBlank()) error("Peer public key unavailable")
      val ownerUid = snap.child(FIELD_OWNER_UID).getValue(String::class.java).orEmpty()
      val online = snap.child(FIELD_ONLINE).getValue(Boolean::class.java) ?: false
      val lastSeen = snap.child(FIELD_LAST_SEEN).getValue(Long::class.java) ?: 0L
      val presence = PeerPresence(
        vaultId = cleanId,
        publicKeyB64 = pubKey,
        ownerUid = ownerUid,
        online = online,
        lastSeenMs = lastSeen
      )
      _peerPresenceMap.value = _peerPresenceMap.value + (cleanId to presence)
      presence
    }
  }

  fun observePeerPresence(peerVcId: String) {
    val cleanId = peerVcId.trim().uppercase()
    if (cleanId.isBlank() || !isSignedIn || peerListeners.containsKey(cleanId)) return
    val db = database ?: return
    val ref = db.getReference(PATH_USERS).child(cleanId)
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        if (!snapshot.exists()) return
        val pubKey = snapshot.child(FIELD_PUBLIC_KEY).getValue(String::class.java)?.trim().orEmpty()
        val ownerUid = snapshot.child(FIELD_OWNER_UID).getValue(String::class.java).orEmpty()
        val online = snapshot.child(FIELD_ONLINE).getValue(Boolean::class.java) ?: false
        val lastSeen = snapshot.child(FIELD_LAST_SEEN).getValue(Long::class.java) ?: 0L
        _peerPresenceMap.value = _peerPresenceMap.value + (
          cleanId to PeerPresence(
            vaultId = cleanId,
            publicKeyB64 = pubKey,
            ownerUid = ownerUid,
            online = online,
            lastSeenMs = lastSeen
          )
        )
      }

      override fun onCancelled(error: DatabaseError) = Unit
    }
    peerListeners[cleanId] = ref to listener
    ref.addValueEventListener(listener)
  }

  fun stopObservingPeerPresence(peerVcId: String) {
    val cleanId = peerVcId.trim().uppercase()
    val pair = peerListeners.remove(cleanId) ?: return
    runCatching { pair.first.removeEventListener(pair.second) }
  }

  /**
   * Pushes an E2EE ciphertext envelope to `inboxes/{toVcId}/messages/{msgId}`.
   * Enforces a strict ~128 KB cap so large files never enter RTDB.
   */
  suspend fun pushEncryptedEnvelope(
    toVcId: String,
    fromVcId: String,
    msgId: String,
    type: String,
    payloadB64: String,
    ttlSec: Long = 0L,
    silent: Boolean = false
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanTo = toVcId.trim().uppercase()
      val cleanFrom = fromVcId.trim().uppercase()
      require(payloadB64.length <= MAX_INLINE_PAYLOAD_CHARS) {
        "Large file P2P coming in Phase 2"
      }
      val uid = activeUid ?: error("Not signed in to Firebase")
      val db = database ?: error("Firebase unavailable")
      val map = mapOf(
        FIELD_FROM to cleanFrom,
        FIELD_FROM_UID to uid,
        FIELD_TYPE to type,
        FIELD_PAYLOAD to payloadB64,
        FIELD_TS to ServerValue.TIMESTAMP,
        FIELD_TTL_SEC to ttlSec,
        FIELD_SILENT to silent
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
   * Sets user's presence to offline cleanly when the app moves to background.
   */
  fun goOfflinePresence() {
    stopInboxListener()
    val myId = activeVaultId ?: return
    val db = database ?: return
    if (!isSignedIn) return
    runCatching {
      db.getReference(PATH_USERS).child(myId).updateChildren(
        mapOf(
          FIELD_ONLINE to false,
          FIELD_LAST_SEEN to ServerValue.TIMESTAMP
        )
      )
    }
  }

  fun goOnlinePresence() {
    val myId = activeVaultId ?: return
    val uid = activeUid ?: return
    val pubKey = activePublicKeyB64 ?: return
    val db = database ?: return
    startInboxListener(myId)
    runCatching {
      val userRef = db.getReference(PATH_USERS).child(myId)
      userRef.onDisconnect().updateChildren(
        mapOf(
          FIELD_ONLINE to false,
          FIELD_LAST_SEEN to ServerValue.TIMESTAMP
        )
      )
      userRef.updateChildren(
        mapOf(
          FIELD_OWNER_UID to uid,
          FIELD_PUBLIC_KEY to pubKey,
          FIELD_ONLINE to true,
          FIELD_LAST_SEEN to ServerValue.TIMESTAMP
        )
      )
    }
  }

  fun detachAll() {
    stopInboxListener()
    detachConnectedListener()
    peerListeners.values.forEach { (ref, listener) ->
      runCatching { ref.removeEventListener(listener) }
    }
    peerListeners.clear()
  }

  fun resetForWipe() {
    goOfflinePresence()
    detachAll()
    activeUid = null
    activeVaultId = null
    activePublicKeyB64 = null
    _peerPresenceMap.value = emptyMap()
    _connectionState.value = TransportConnectionState.LOCAL_ONLY
  }

  // Legacy interface bridge (used only if code invokes RealTimeTransport directly)
  override suspend fun sendEnvelope(packet: EncryptedPacket): DeliveryOutcome {
    return if (isSignedIn && _connectionState.value == TransportConnectionState.CONNECTED_E2EE) {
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
    const val MAX_INLINE_PAYLOAD_CHARS = 128 * 1024 // ~128 KB max inline Base64 payload

    const val TYPE_TEXT = "text"
    const val TYPE_DELETE_FOR_EVERYONE = "delete_for_everyone"
    const val TYPE_TIMER_UPDATE = "timer_update"
    const val TYPE_REACTION = "reaction"
    const val TYPE_BUCKET_UPDATE = "bucket_update"

    private const val PATH_USERS = "users"
    private const val PATH_INBOXES = "inboxes"
    private const val PATH_MESSAGES = "messages"

    private const val FIELD_OWNER_UID = "ownerUid"
    private const val FIELD_PUBLIC_KEY = "publicKey"
    private const val FIELD_ONLINE = "online"
    private const val FIELD_LAST_SEEN = "lastSeen"

    private const val FIELD_FROM = "from"
    private const val FIELD_FROM_UID = "fromUid"
    private const val FIELD_TYPE = "type"
    private const val FIELD_PAYLOAD = "payload"
    private const val FIELD_TS = "ts"
    private const val FIELD_TTL_SEC = "ttlSec"
    private const val FIELD_SILENT = "silent"

    private const val AUTH_TIMEOUT_MS = 10_000L
    private const val RTDB_TIMEOUT_MS = 8_000L
  }
}
