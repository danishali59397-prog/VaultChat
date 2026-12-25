package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {

  // Contacts (strict SQL separation between main inbox and hidden Chat Vault)
  @Query("SELECT * FROM contacts WHERE isHidden = 0 ORDER BY addedAt DESC")
  fun observeVisibleContacts(): Flow<List<ContactEntity>>

  @Query("SELECT * FROM contacts WHERE isHidden = 1 ORDER BY addedAt DESC")
  fun observeHiddenContacts(): Flow<List<ContactEntity>>

  @Query("SELECT * FROM contacts ORDER BY addedAt DESC")
  fun observeContacts(): Flow<List<ContactEntity>>

  @Query("SELECT * FROM contacts WHERE vaultId = :vaultId COLLATE NOCASE LIMIT 1")
  fun observeContact(vaultId: String): Flow<ContactEntity?>

  @Query("SELECT * FROM contacts WHERE vaultId = :vaultId COLLATE NOCASE LIMIT 1")
  suspend fun getContactById(vaultId: String): ContactEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertContact(contact: ContactEntity)

  @Query("UPDATE contacts SET encryptedAlias = :encryptedAlias WHERE vaultId = :vaultId")
  suspend fun updateContactAlias(vaultId: String, encryptedAlias: String)

  @Query("UPDATE contacts SET autoDestructSeconds = :seconds WHERE vaultId = :vaultId")
  suspend fun updateContactTimer(vaultId: String, seconds: Long)

  @Query("UPDATE contacts SET transportPreference = :mode WHERE vaultId = :vaultId")
  suspend fun updateContactTransport(vaultId: String, mode: String)

  @Query("UPDATE contacts SET isHidden = :hidden WHERE vaultId = :vaultId")
  suspend fun setContactHidden(vaultId: String, hidden: Boolean)

  @Query("UPDATE contacts SET isPinned = :pinned WHERE vaultId = :vaultId")
  suspend fun setContactPinned(vaultId: String, pinned: Boolean)

  @Query("UPDATE contacts SET encryptedDraft = :encryptedDraft WHERE vaultId = :vaultId")
  suspend fun saveEncryptedDraft(vaultId: String, encryptedDraft: String?)

  @Query("UPDATE contacts SET isAccepted = :accepted WHERE vaultId = :vaultId")
  suspend fun setContactAccepted(vaultId: String, accepted: Boolean)

  @Query("UPDATE contacts SET isMutual = :mutual WHERE vaultId = :vaultId")
  suspend fun setContactMutual(vaultId: String, mutual: Boolean)

  @Query("UPDATE contacts SET verified = :verified WHERE vaultId = :vaultId")
  suspend fun setContactVerified(vaultId: String, verified: Boolean)

  @Query("UPDATE contacts SET vibrationPattern = :pattern WHERE vaultId = :vaultId")
  suspend fun updateContactVibration(vaultId: String, pattern: String)

  @Query("UPDATE contacts SET encryptedBucketList = :encryptedBucket WHERE vaultId = :vaultId")
  suspend fun saveEncryptedBucketList(vaultId: String, encryptedBucket: String?)

  @Query("SELECT * FROM contacts ORDER BY addedAt DESC")
  suspend fun getAllContactsSnapshot(): List<ContactEntity>

  @Query("DELETE FROM contacts WHERE vaultId = :vaultId")
  suspend fun deleteContact(vaultId: String)

  // Messages (windowed pagination keeps memory tiny on <4GB RAM phones)
  @Query("SELECT * FROM messages WHERE contactId = :contactId COLLATE NOCASE ORDER BY createdAt DESC, id DESC LIMIT :limit")
  fun observeRecentMessages(contactId: String, limit: Int): Flow<List<MessageEntity>>

  @Query("SELECT * FROM messages WHERE contactId = :contactId COLLATE NOCASE ORDER BY createdAt DESC, id DESC LIMIT :limit")
  suspend fun getRecentMessagesSnapshot(contactId: String, limit: Int): List<MessageEntity>

  @Query("SELECT COUNT(*) FROM messages WHERE contactId = :contactId COLLATE NOCASE")
  fun observeMessageCount(contactId: String): Flow<Int>

  @Query("SELECT * FROM messages WHERE contactId = :contactId COLLATE NOCASE ORDER BY createdAt ASC, id ASC")
  fun observeMessages(contactId: String): Flow<List<MessageEntity>>

  @Query("SELECT * FROM messages ORDER BY createdAt DESC")
  fun observeAllMessages(): Flow<List<MessageEntity>>

  @Query("SELECT * FROM messages WHERE isScheduledPending = 1 AND scheduledFor IS NOT NULL AND scheduledFor <= :nowMs")
  suspend fun getDueScheduledMessages(nowMs: Long): List<MessageEntity>

  @Query("SELECT * FROM messages WHERE isQueuedOffline = 1 ORDER BY createdAt ASC")
  suspend fun getOfflineQueuedMessages(): List<MessageEntity>

  @Query("SELECT * FROM messages WHERE (isQueuedOffline = 1 OR deliveryState = 'SENDING') AND isDeleted = 0 AND isScheduledPending = 0 ORDER BY createdAt ASC")
  suspend fun getUnsentOrQueuedMessages(): List<MessageEntity>

  @Query("SELECT MAX(createdAt) FROM messages WHERE contactId = :contactId")
  suspend fun getMaxCreatedAtForContact(contactId: String): Long?

  @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
  suspend fun getMessageById(id: String): MessageEntity?

  @Query("SELECT * FROM messages ORDER BY createdAt ASC")
  suspend fun getAllMessagesSnapshot(): List<MessageEntity>

  @Query("SELECT * FROM messages WHERE contactId = :contactId AND mediaBlobName IS NOT NULL")
  suspend fun getMediaMessagesForContact(contactId: String): List<MessageEntity>

  @Query("UPDATE messages SET mediaBlobName = NULL, mediaMimeType = NULL, encryptedBody = :clearedEnvelope WHERE id = :id")
  suspend fun clearMessageMediaOnly(id: String, clearedEnvelope: String)

  @Query("DELETE FROM messages WHERE id = :id")
  suspend fun deleteMessageById(id: String)

  @Query("SELECT mediaBlobName FROM messages WHERE contactId = :contactId AND mediaBlobName IS NOT NULL")
  suspend fun getMediaBlobsForContact(contactId: String): List<String>

  @Query("SELECT COUNT(*) FROM messages WHERE mediaBlobName = :blobName")
  suspend fun countMessagesReferencingBlob(blobName: String): Int

  @Query("SELECT mediaBlobName FROM messages WHERE expiresAt IS NOT NULL AND expiresAt <= :nowMs AND mediaBlobName IS NOT NULL")
  suspend fun getExpiredMediaBlobs(nowMs: Long): List<String>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMessage(message: MessageEntity)

  @Query("UPDATE messages SET deliveryState = :state WHERE id = :id")
  suspend fun updateDeliveryState(id: String, state: String)

  @Query("UPDATE messages SET isQueuedOffline = 0, deliveryState = :deliveryState WHERE id = :id")
  suspend fun markOfflineQueuedSent(id: String, deliveryState: String)

  @Query("UPDATE messages SET isQueuedOffline = 0, deliveryState = :deliveryState WHERE id = :id AND deliveryState NOT IN ('P2P_DELIVERED', 'RELAYED_PURGED', 'READ_LOCAL')")
  suspend fun promoteDeliveryStateIfNotDelivered(id: String, deliveryState: String)

  @Query("UPDATE messages SET isQueuedOffline = 1, deliveryState = 'QUEUED_OFFLINE' WHERE id = :id AND deliveryState NOT IN ('P2P_DELIVERED', 'RELAYED_PURGED', 'READ_LOCAL')")
  suspend fun markQueuedIfNotDelivered(id: String)

  @Query("SELECT * FROM messages WHERE isOutgoing = 1 AND isDeleted = 0 AND isScheduledPending = 0 AND isQueuedOffline = 0 AND deliveryState = 'SEALED_LOCAL' AND createdAt >= :sinceMs ORDER BY createdAt ASC LIMIT :limit")
  suspend fun getRecentSealedLocalOutgoing(sinceMs: Long, limit: Int = 20): List<MessageEntity>

  @Query("UPDATE messages SET isQueuedOffline = 0, deliveryState = :deliveryState WHERE id = :id AND isOutgoing = 1 AND deliveryState != 'READ_LOCAL'")
  suspend fun markDeliveredIfOutgoing(id: String, deliveryState: String)

  @Query("UPDATE messages SET isScheduledPending = 0, createdAt = :sentAt, deliveryState = :deliveryState WHERE id = :id")
  suspend fun markScheduledSent(id: String, sentAt: Long, deliveryState: String)

  @Query("UPDATE messages SET reactions = :reactions WHERE id = :id")
  suspend fun updateMessageReactions(id: String, reactions: String?)

  @Query("UPDATE messages SET isPinned = :pinned WHERE id = :id")
  suspend fun setMessagePinned(id: String, pinned: Boolean)

  @Query("UPDATE messages SET isStarred = :starred WHERE id = :id")
  suspend fun setMessageStarred(id: String, starred: Boolean)

  @Query("UPDATE messages SET isConsumed = 1, mediaBlobName = NULL, encryptedBody = :consumedEnvelope WHERE id = :id")
  suspend fun markViewOnceConsumed(id: String, consumedEnvelope: String)

  @Query("UPDATE messages SET encryptedBody = :encryptedBody WHERE id = :id")
  suspend fun updateMessageEncryptedBody(id: String, encryptedBody: String)

  @Query("UPDATE messages SET encryptedBody = :encryptedBody, isEdited = 1 WHERE id = :id")
  suspend fun editMessageEncryptedBody(id: String, encryptedBody: String)

  @Query("UPDATE messages SET encryptedBody = :deletedEnvelope, isDeleted = 1, isEdited = 0, mediaBlobName = NULL, mediaMimeType = NULL, reactions = NULL, isPinned = 0, isStarred = 0 WHERE id = :id")
  suspend fun markMessageDeleted(id: String, deletedEnvelope: String)

  @Query("SELECT * FROM messages WHERE messageType = 'STICKER' AND mediaBlobName IS NOT NULL ORDER BY createdAt DESC LIMIT 24")
  fun observeCustomStickers(): Flow<List<MessageEntity>>

  @Query("SELECT * FROM messages WHERE contactId = :contactId COLLATE NOCASE AND isOutgoing = 0 AND isUnreadLocal = 1 AND isDeleted = 0 AND messageType != 'THEME_EVENT' ORDER BY createdAt ASC")
  suspend fun getUnreadIncomingForContact(contactId: String): List<MessageEntity>

  @Query("UPDATE messages SET isQueuedOffline = 0, deliveryState = 'READ_LOCAL' WHERE contactId = :contactId COLLATE NOCASE AND isOutgoing = 1 AND isDeleted = 0 AND id IN (:ids) AND deliveryState != 'READ_LOCAL'")
  suspend fun markOutgoingReadByIds(contactId: String, ids: List<String>): Int

  @Query("SELECT MAX(createdAt) FROM messages WHERE contactId = :contactId COLLATE NOCASE AND isOutgoing = 1 AND id IN (:ids)")
  suspend fun getMaxCreatedAtByIds(contactId: String, ids: List<String>): Long?

  @Query("UPDATE messages SET isQueuedOffline = 0, deliveryState = 'READ_LOCAL' WHERE contactId = :contactId COLLATE NOCASE AND isOutgoing = 1 AND isDeleted = 0 AND createdAt <= :upToCreatedAt AND deliveryState != 'READ_LOCAL'")
  suspend fun markOutgoingReadUpTo(contactId: String, upToCreatedAt: Long): Int

  @Query("UPDATE messages SET isUnreadLocal = 0 WHERE contactId = :contactId COLLATE NOCASE AND isUnreadLocal = 1")
  suspend fun markConversationReadLocally(contactId: String)

  @Query("DELETE FROM messages WHERE contactId = :contactId COLLATE NOCASE")
  suspend fun deleteMessagesForContact(contactId: String)

  @Query("DELETE FROM messages WHERE expiresAt IS NOT NULL AND expiresAt <= :nowMs")
  suspend fun deleteExpiredMessages(nowMs: Long): Int

  @Query("UPDATE messages SET expiresAt = NULL WHERE contactId = :contactId AND expiresAt IS NOT NULL")
  suspend fun clearMessageExpiryForContact(contactId: String): Int

  @Query("UPDATE contacts SET autoDestructSeconds = 0 WHERE autoDestructSeconds != 0")
  suspend fun resetAllContactTimersToOff(): Int

  @Query("UPDATE messages SET expiresAt = NULL WHERE expiresAt IS NOT NULL")
  suspend fun clearAllMessageExpiries(): Int

  // 24-Hour Encrypted Status Updates (filtered live against current time & mutual contact rules)
  @Query("SELECT * FROM status_updates ORDER BY createdAt DESC")
  fun observeAllStatuses(): Flow<List<StatusUpdateEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertStatus(status: StatusUpdateEntity)

  @Query("DELETE FROM status_updates WHERE id = :id")
  suspend fun deleteStatus(id: String)

  @Query("DELETE FROM status_updates WHERE expiresAt <= :nowMs")
  suspend fun deleteExpiredStatuses(nowMs: Long)

  @Query("DELETE FROM status_updates")
  suspend fun wipeStatuses()

  // Blind Ephemeral Relay queue
  @Query("SELECT COUNT(*) FROM relay_blobs")
  fun observeRelayBlobCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun enqueueRelayBlob(blob: RelayBlobEntity)

  @Query("DELETE FROM relay_blobs WHERE blobId = :blobId")
  suspend fun deleteRelayBlob(blobId: String)

  @Query("DELETE FROM relay_blobs")
  suspend fun clearRelayBlobs()

  // Panic Wipe
  @Query("DELETE FROM messages")
  suspend fun wipeMessages()

  @Query("DELETE FROM contacts")
  suspend fun wipeContacts()

  @Transaction
  suspend fun panicWipeAll() {
    wipeMessages()
    wipeContacts()
    wipeStatuses()
    clearRelayBlobs()
  }
}
