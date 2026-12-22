package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Zero-metadata peer record.
 * Strictly NO lastSeen, onlineStatus, typingStatus, phone, or email fields exist.
 */
@Entity(tableName = "contacts")
data class ContactEntity(
  @PrimaryKey val vaultId: String,
  val encryptedAlias: String,
  val fingerprint: String,
  val autoDestructSeconds: Long,
  val transportPreference: String,
  val addedAt: Long,
  val verified: Boolean,
  val isHidden: Boolean = false,
  val encryptedDraft: String? = null,
  val isAccepted: Boolean = false,
  val isMutual: Boolean = false,
  val vibrationPattern: String = "DEFAULT",
  val encryptedBucketList: String? = null,
  val isPinned: Boolean = false
)

/**
 * All message bodies, reply quotes, and drafts are stored strictly as AES-256-GCM ciphertext envelopes.
 */
@Entity(
  tableName = "messages",
  indices = [Index(value = ["contactId", "createdAt"]), Index(value = ["expiresAt"])]
)
data class MessageEntity(
  @PrimaryKey val id: String,
  val contactId: String,
  val isOutgoing: Boolean,
  val messageType: String,
  val encryptedBody: String,
  val mediaBlobName: String?,
  val mediaMimeType: String?,
  val mediaDurationMs: Long,
  val deliveryState: String,
  val transportMode: String,
  val createdAt: Long,
  val expiresAt: Long?,
  val isUnreadLocal: Boolean,
  val isViewOnce: Boolean = false,
  val isConsumed: Boolean = false,
  val soundEmojiId: String? = null,
  val stickerId: String? = null,
  val waveformSamples: String? = null,
  val replyToMessageId: String? = null,
  val replyPreviewEncrypted: String? = null,
  val reactions: String? = null,
  val isPinned: Boolean = false,
  val isStarred: Boolean = false,
  val scheduledFor: Long? = null,
  val isScheduledPending: Boolean = false,
  val isEdited: Boolean = false,
  val isDeleted: Boolean = false,
  val isQueuedOffline: Boolean = false,
  val isSilent: Boolean = false
)

/**
 * Encrypted 24-hour Status updates visible strictly to mutual saved & accepted Vault IDs.
 * Each status is encrypted with its own unique AES-256-GCM key wrapped by the Keystore master key.
 */
@Entity(tableName = "status_updates")
data class StatusUpdateEntity(
  @PrimaryKey val id: String,
  val authorVaultId: String,
  val encryptedAlias: String,
  val encryptedText: String,
  val accentKey: String,
  val createdAt: Long,
  val expiresAt: Long,
  val isMine: Boolean,
  val wrappedKeyEnvelope: String? = null,
  val privacyMode: String = "only_contacts",
  val encryptedAudienceIds: String? = null
)

/**
 * Local representation of Blind Ephemeral Relay queue.
 * Stores ciphertext payloads ONLY; deleted immediately upon delivery ack.
 */
@Entity(tableName = "relay_blobs")
data class RelayBlobEntity(
  @PrimaryKey val blobId: String,
  val senderVaultId: String,
  val recipientVaultId: String,
  val ciphertextEnvelope: String,
  val messageType: String,
  val queuedAt: Long
)
