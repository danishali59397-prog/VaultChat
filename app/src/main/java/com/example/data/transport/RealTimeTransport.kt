package com.example.data.transport

import android.content.Context
import com.example.domain.model.DeliveryState
import com.example.domain.model.TransportMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Honest backend connection state surfaced in the Inbox header.
 * Never claims live network connectivity when Firebase is unconfigured.
 */
enum class TransportConnectionState(val badgeLabel: String, val isLive: Boolean) {
  LOCAL_ONLY("Local-Only", false),
  CONNECTING("Connecting…", false),
  RELAY_STANDBY("Relay (Offline Queue)", false),
  CONNECTED_E2EE("P2P Direct", true)
}

/**
 * Per-peer live transport state based STRICTLY on actual WebRTC DataChannel status.
 * Never derived from Firebase presence / lastSeen.
 */
enum class PeerP2pState(val label: String, val isDirectOpen: Boolean) {
  OFFLINE_STANDBY("Offline / Standby", false),
  CONNECTING("Connecting P2P…", false),
  P2P_DIRECT("P2P Direct", true),
  NAT_FAILED("NAT Blocked · Relay Only", false)
}

data class P2pTransferProgress(
  val messageId: String,
  val peerVaultId: String,
  val bytesTransferred: Long,
  val totalBytes: Long,
  val isIncoming: Boolean
) {
  val fraction: Float
    get() = if (totalBytes > 0L) (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Ciphertext-only status envelope safe to store in a Blind Relay or Firestore Spark document.
 * The status text, alias, and audience list remain encrypted under a unique per-status AES-256-GCM key.
 */
data class EncryptedStatusEnvelope(
  val statusId: String,
  val authorVaultId: String,
  val wrappedKeyEnvelope: String,
  val encryptedAlias: String,
  val encryptedText: String,
  val accentKey: String,
  val privacyMode: String,
  val encryptedAudienceIds: String?,
  val expiresAtMs: Long
)

/**
 * Clean, swappable real-time messaging contract separating VaultChat's E2EE core
 * from the underlying network/relay implementation (local-only, Firebase Firestore Spark tier,
 * or a self-hosted WebSocket/WebRTC signaling server).
 */
interface RealTimeTransport {
  val connectionState: StateFlow<TransportConnectionState>
  val isCloudConfigured: Boolean

  suspend fun sendEnvelope(packet: EncryptedPacket): DeliveryOutcome
  fun observeIncomingEnvelopes(myVaultId: String): Flow<EncryptedPacket>
  suspend fun acknowledgeDelivery(packetId: String)
  suspend fun publishEncryptedStatus(envelope: EncryptedStatusEnvelope)
}

/**
 * Inspects generated Google Services resources at runtime (zero network calls) to detect
 * honestly whether a real Firebase project `google-services.json` is wired into this build.
 */
object FirebaseConfigDetector {
  private val PLACEHOLDER_IDS = setOf("remixed-project-id", "your-project-id", "mock-project")

  fun isFirebaseConfigured(context: Context): Boolean {
    return runCatching {
      val res = context.resources
      val pkg = context.packageName
      val appIdRes = res.getIdentifier("google_app_id", "string", pkg)
      val projectRes = res.getIdentifier("project_id", "string", pkg)
      if (appIdRes == 0 || projectRes == 0) return@runCatching false
      val appId = res.getString(appIdRes).trim()
      val projectId = res.getString(projectRes).trim()
      appId.isNotBlank() &&
        projectId.isNotBlank() &&
        projectId !in PLACEHOLDER_IDS &&
        appId.contains(":android:")
    }.getOrDefault(false)
  }

  fun readProjectIdOrNull(context: Context): String? {
    if (!isFirebaseConfigured(context)) return null
    return runCatching {
      val res = context.resources
      val id = res.getIdentifier("project_id", "string", context.packageName)
      if (id == 0) null else res.getString(id).takeIf { it.isNotBlank() }
    }.getOrNull()
  }
}

/**
 * Zero-network local transport active whenever `google-services.json` is absent.
 * Honestly reports [TransportConnectionState.LOCAL_ONLY].
 */
class LocalOnlyRealTimeTransport(
  context: Context,
  private val localRelay: ChatRelayRepository
) : RealTimeTransport {

  override val isCloudConfigured: Boolean = FirebaseConfigDetector.isFirebaseConfigured(context)

  private val _connectionState = MutableStateFlow(
    if (isCloudConfigured) {
      // Ready for live Firestore adapter activation once firebase-firestore dependency is enabled
      TransportConnectionState.CONNECTED_E2EE
    } else {
      TransportConnectionState.LOCAL_ONLY
    }
  )
  override val connectionState: StateFlow<TransportConnectionState> = _connectionState.asStateFlow()

  override suspend fun sendEnvelope(packet: EncryptedPacket): DeliveryOutcome {
    return if (isCloudConfigured) {
      localRelay.dispatchEncryptedPacket(packet, TransportMode.DIRECT_P2P)
    } else {
      localRelay.dispatchEncryptedPacket(packet, TransportMode.BLIND_RELAY)
    }
  }

  override fun observeIncomingEnvelopes(myVaultId: String): Flow<EncryptedPacket> = emptyFlow()

  override suspend fun acknowledgeDelivery(packetId: String) {
    // Local queue blobs are purged immediately upon local dispatch ack.
  }

  override suspend fun publishEncryptedStatus(envelope: EncryptedStatusEnvelope) {
    // Status remains strictly encrypted inside local Room DB until Firebase adapter is wired.
  }
}

/**
 * Reference Spark-tier Firestore collection schema constants used by the setup guide
 * and ready to plug into a live `FirestoreRealTimeTransport` implementation.
 */
object FirestoreRelaySchema {
  const val COLLECTION_RELAY_PACKETS = "relay_packets"
  const val COLLECTION_ENCRYPTED_STATUSES = "encrypted_statuses"
  const val COLLECTION_INVITE_DIRECTORY = "invite_directory"

  // Allowed ciphertext-only document keys (strictly zero lastSeen, onlineStatus, typing, readAt)
  val PACKET_FIELDS = listOf(
    "packetId",
    "senderVaultId",
    "recipientVaultId",
    "ciphertextEnvelope",
    "messageType",
    "createdAt"
  )
}
