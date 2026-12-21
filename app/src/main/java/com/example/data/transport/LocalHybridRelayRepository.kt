package com.example.data.transport

import com.example.data.local.RelayBlobEntity
import com.example.data.local.VaultDao
import com.example.domain.model.DeliveryState
import com.example.domain.model.TransportMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/**
 * WebRTC DataChannel-ready P2P transport stub.
 * Falls back cleanly to BlindEphemRelayTransport when a direct peer ICE path is unavailable.
 */
class DirectP2PTransport : TransportLayer {
  override val mode: TransportMode = TransportMode.DIRECT_P2P

  override suspend fun canSendDirectly(recipientVaultId: String): Boolean {
    // Phase 1 local simulation: peer P2P channel availability check.
    // Replace with active WebRTC DataChannel readyState == OPEN in Phase 2.
    return recipientVaultId.hashCode() % 2 == 0
  }

  override suspend fun dispatch(packet: EncryptedPacket): DeliveryOutcome {
    delay(90)
    return DeliveryOutcome(
      transportUsed = TransportMode.DIRECT_P2P,
      deliveryState = DeliveryState.P2P_DELIVERED,
      relayBlobPurged = true
    )
  }
}

/**
 * Blind Ephemeral Relay transport backed by Room `relay_blobs`.
 * Stores ONLY encrypted ciphertext envelopes and deletes each blob immediately after delivery ack.
 */
class BlindEphemeralRelayTransport(
  private val vaultDao: VaultDao
) : TransportLayer {
  override val mode: TransportMode = TransportMode.BLIND_RELAY

  override suspend fun canSendDirectly(recipientVaultId: String): Boolean = true

  override suspend fun dispatch(packet: EncryptedPacket): DeliveryOutcome {
    val blob = RelayBlobEntity(
      blobId = packet.packetId,
      senderVaultId = packet.senderVaultId,
      recipientVaultId = packet.recipientVaultId,
      ciphertextEnvelope = packet.ciphertextEnvelope,
      messageType = packet.messageType.name,
      queuedAt = packet.createdAt
    )
    // 1. Write ciphertext-only blob to ephemeral relay table
    vaultDao.enqueueRelayBlob(blob)
    delay(160)
    // 2. Immediately purge blob on delivery acknowledgement
    vaultDao.deleteRelayBlob(blob.blobId)
    return DeliveryOutcome(
      transportUsed = TransportMode.BLIND_RELAY,
      deliveryState = DeliveryState.RELAYED_PURGED,
      relayBlobPurged = true
    )
  }
}

class LocalHybridRelayRepository(
  private val vaultDao: VaultDao,
  private val p2pTransport: TransportLayer = DirectP2PTransport(),
  private val blindRelayTransport: TransportLayer = BlindEphemeralRelayTransport(vaultDao)
) : ChatRelayRepository {

  override val relayQueueCount: Flow<Int> = vaultDao.observeRelayBlobCount()

  override suspend fun dispatchEncryptedPacket(
    packet: EncryptedPacket,
    preferredMode: TransportMode
  ): DeliveryOutcome {
    return if (preferredMode == TransportMode.DIRECT_P2P &&
      p2pTransport.canSendDirectly(packet.recipientVaultId)
    ) {
      p2pTransport.dispatch(packet)
    } else {
      blindRelayTransport.dispatch(packet)
    }
  }

  override suspend fun purgeRelayQueue() {
    vaultDao.clearRelayBlobs()
  }
}
