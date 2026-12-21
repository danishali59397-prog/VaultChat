package com.example.data.transport

import com.example.domain.model.DeliveryState
import com.example.domain.model.MessageType
import com.example.domain.model.TransportMode
import kotlinx.coroutines.flow.Flow

/**
 * Zero-metadata ciphertext packet exchanged across P2P or Blind Ephemeral Relay.
 * Contains NO presence state, NO last-seen, NO typing flags, and NO read-receipt timestamps.
 */
data class EncryptedPacket(
  val packetId: String,
  val senderVaultId: String,
  val recipientVaultId: String,
  val ciphertextEnvelope: String,
  val messageType: MessageType,
  val createdAt: Long
)

data class DeliveryOutcome(
  val transportUsed: TransportMode,
  val deliveryState: DeliveryState,
  val relayBlobPurged: Boolean
)

/**
 * Plug-in transport contract supporting:
 * 1) Direct P2P Mode (WebRTC DataChannel when both peers are reachable)
 * 2) Blind Ephemeral Relay Mode (ciphertext-only store-and-forward, purged immediately on ack)
 */
interface TransportLayer {
  val mode: TransportMode
  suspend fun canSendDirectly(recipientVaultId: String): Boolean
  suspend fun dispatch(packet: EncryptedPacket): DeliveryOutcome
}

/**
 * Repository contract abstracting hybrid messaging delivery and local encrypted persistence.
 * Ready to swap the relay backend for Firebase / custom WebSocket relay without touching UI.
 */
interface ChatRelayRepository {
  val relayQueueCount: Flow<Int>

  suspend fun dispatchEncryptedPacket(
    packet: EncryptedPacket,
    preferredMode: TransportMode
  ): DeliveryOutcome

  suspend fun purgeRelayQueue()
}
