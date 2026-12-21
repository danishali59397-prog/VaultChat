package com.example.data

import android.net.Uri
import com.example.core.crypto.CryptoEngine
import com.example.core.crypto.EncryptedMediaStore
import com.example.data.local.ContactEntity
import com.example.data.local.MessageEntity
import com.example.data.local.PinCheckResult
import com.example.data.local.StatusUpdateEntity
import com.example.data.local.VaultDao
import com.example.data.local.VaultPreferences
import com.example.data.local.VaultSecuritySettings
import com.example.data.transport.ChatRelayRepository
import com.example.data.transport.EncryptedPacket
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.BuiltInSticker
import com.example.domain.model.ChatMessage
import com.example.domain.model.ConversationSummary
import com.example.domain.model.DeliveryState
import com.example.domain.model.MessageType
import com.example.domain.model.SoundEmoji
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.TransportMode
import com.example.domain.model.VaultContact
import com.example.domain.model.VaultStatusUpdate
import com.example.domain.model.VaultStickerCatalog
import com.example.ui.theme.BubbleAccentPreset
import com.example.ui.theme.VaultThemePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Single source of truth coordinating hardware AES-256-GCM encryption, Room ciphertext storage,
 * hidden Chat Vault separation, encrypted drafts, scheduled messages, rich interactions,
 * 24-hour encrypted status updates, View-Once shredding, and hybrid P2P/Blind Relay dispatch.
 */
class VaultRepository(
  private val vaultDao: VaultDao,
  private val cryptoEngine: CryptoEngine,
  private val mediaStore: EncryptedMediaStore,
  private val preferences: VaultPreferences,
  private val relayRepository: ChatRelayRepository
) {

  val settings: Flow<VaultSecuritySettings> = preferences.settingsFlow
  val relayQueueCount: Flow<Int> = relayRepository.relayQueueCount

  val contacts: Flow<List<VaultContact>> = vaultDao.observeVisibleContacts().map { entities ->
    entities.map { decryptContact(it) }
  }

  // Strictly filtered at SQL level (`WHERE isHidden = 0`): hidden chats NEVER leak to main inbox
  val visibleConversations: Flow<List<ConversationSummary>> = combine(
    vaultDao.observeVisibleContacts(),
    vaultDao.observeAllMessages()
  ) { contactEntities, messageEntities ->
    buildSummaries(contactEntities, messageEntities)
  }

  // Accessible strictly inside unlocked Chat Vault (`WHERE isHidden = 1`)
  val hiddenConversations: Flow<List<ConversationSummary>> = combine(
    vaultDao.observeHiddenContacts(),
    vaultDao.observeAllMessages()
  ) { contactEntities, messageEntities ->
    buildSummaries(contactEntities, messageEntities)
  }

  // Strictly filtered live: 24h auto-expiry + mutual saved & accepted contacts + audience policy
  val activeStatuses: Flow<List<VaultStatusUpdate>> = combine(
    vaultDao.observeAllStatuses(),
    vaultDao.observeContacts(),
    preferences.settingsFlow
  ) { statusEntities, contactEntities, prefs ->
    val now = System.currentTimeMillis()
    val contactsById = contactEntities.associateBy { it.vaultId }
    val mutualContacts = contactEntities.filter { it.isAccepted && it.isMutual }.map { it.vaultId }.toSet()
    val myId = prefs.vaultId

    statusEntities.mapNotNull { entity ->
      if (entity.expiresAt <= now) return@mapNotNull null
      val decoded = decryptStatus(entity, mutualContacts) ?: return@mapNotNull null

      if (entity.isMine) {
        decoded
      } else {
        // Peer status strictly requires author to be mutual, saved, AND accepted
        val author = contactsById[entity.authorVaultId] ?: return@mapNotNull null
        if (!author.isAccepted || !author.isMutual) return@mapNotNull null
        val allowed = when (decoded.privacyMode) {
          StatusPrivacyMode.ONLY_MY_CONTACTS -> true
          StatusPrivacyMode.MY_CONTACTS_EXCEPT -> myId !in decoded.audienceVaultIds
          StatusPrivacyMode.ONLY_SHARE_WITH -> myId in decoded.audienceVaultIds
        }
        if (allowed) decoded else null
      }
    }
  }

  private fun buildSummaries(
    contactEntities: List<ContactEntity>,
    messageEntities: List<MessageEntity>
  ): List<ConversationSummary> {
    val messagesByContact = messageEntities
      .filter { !it.isScheduledPending }
      .groupBy { it.contactId }
    return contactEntities.map { contactEntity ->
      val contact = decryptContact(contactEntity)
      val thread = messagesByContact[contact.vaultId].orEmpty()
      val last = thread.firstOrNull()
      val unread = thread.count { !it.isOutgoing && it.isUnreadLocal }
      val preview = when {
        contact.draftText.isNotBlank() -> "Draft: ${contact.draftText.take(64)}"
        last != null -> when (MessageType.fromName(last.messageType)) {
          MessageType.TEXT -> decryptMessageBody(last).take(96)
          MessageType.PHOTO -> if (last.isConsumed) "Opened · shredded" else if (last.isViewOnce) "View-once photo" else "Encrypted photo"
          MessageType.VIDEO -> if (last.isConsumed) "Opened · shredded" else if (last.isViewOnce) "View-once video" else "Encrypted video"
          MessageType.VOICE -> if (last.isConsumed) "Listened · shredded" else if (last.isViewOnce) "One-time voice note" else "Encrypted voice note"
          MessageType.SOUND_EMOJI -> {
            val emoji = SoundEmoji.fromId(last.soundEmojiId)
            if (emoji != null) "${emoji.glyph} ${emoji.label} sound" else "Sound emoji"
          }
          MessageType.STICKER -> {
            val builtIn = VaultStickerCatalog.find(last.stickerId)
            if (builtIn != null) "Sticker · ${builtIn.label}" else "Encrypted sticker"
          }
        }
        else -> null
      }
      ConversationSummary(
        contact = contact,
        lastMessageType = last?.let { MessageType.fromName(it.messageType) },
        lastMessagePreview = preview,
        lastMessageCipherPreview = last?.encryptedBody?.let { shortenCiphertext(it) },
        lastMessageTimestamp = last?.createdAt,
        unreadCount = unread
      )
    }.sortedByDescending { it.lastMessageTimestamp ?: it.contact.addedAt }
  }

  fun observeContact(vaultId: String): Flow<VaultContact?> =
    vaultDao.observeContact(vaultId).map { it?.let(::decryptContact) }

  fun observeMessages(contactId: String): Flow<List<ChatMessage>> =
    vaultDao.observeMessages(contactId).map { list ->
      list.map(::decryptMessage)
    }

  suspend fun initializeIdentity() = withContext(Dispatchers.IO) {
    preferences.ensureVaultIdentity()
  }

  suspend fun addContact(
    rawVaultId: String,
    alias: String,
    verified: Boolean = false,
    isAccepted: Boolean = false,
    isMutual: Boolean = false
  ): Result<VaultContact> = withContext(Dispatchers.IO) {
    runCatching {
      val normalizedId = rawVaultId.trim().uppercase()
      require(cryptoEngine.isValidVaultId(normalizedId)) { "Invalid Vault ID format" }
      val existing = vaultDao.getContactById(normalizedId)
      require(existing == null) { "Vault ID already exists" }
      val cleanAlias = alias.trim().ifEmpty { normalizedId }
      val prefs = preferences.settingsFlow.first()
      val entity = ContactEntity(
        vaultId = normalizedId,
        encryptedAlias = cryptoEngine.encryptText(cleanAlias, aadForContact(normalizedId)),
        fingerprint = cryptoEngine.computeFingerprint(normalizedId),
        autoDestructSeconds = prefs.defaultTimer.seconds,
        transportPreference = prefs.transportMode.name,
        addedAt = System.currentTimeMillis(),
        verified = verified,
        isAccepted = isAccepted,
        isMutual = isMutual
      )
      vaultDao.upsertContact(entity)
      decryptContact(entity)
    }
  }

  suspend fun setContactMutualAccepted(vaultId: String, mutualAccepted: Boolean) =
    withContext(Dispatchers.IO) {
      vaultDao.setContactAccepted(vaultId, mutualAccepted)
      vaultDao.setContactMutual(vaultId, mutualAccepted)
    }

  suspend fun deleteContactAndThread(vaultId: String) = withContext(Dispatchers.IO) {
    val blobs = vaultDao.getMediaBlobsForContact(vaultId)
    blobs.forEach { mediaStore.shredBlob(it) }
    vaultDao.deleteMessagesForContact(vaultId)
    vaultDao.deleteContact(vaultId)
  }

  suspend fun updateContactTimer(vaultId: String, timer: AutoDestructTimer) {
    vaultDao.updateContactTimer(vaultId, timer.seconds)
  }

  suspend fun updateContactTransport(vaultId: String, mode: TransportMode) {
    vaultDao.updateContactTransport(vaultId, mode.name)
  }

  suspend fun setContactHidden(vaultId: String, hidden: Boolean) = withContext(Dispatchers.IO) {
    vaultDao.setContactHidden(vaultId, hidden)
  }

  suspend fun saveEncryptedDraft(vaultId: String, draft: String) = withContext(Dispatchers.IO) {
    val trimmed = draft
    val encrypted = if (trimmed.isBlank()) {
      null
    } else {
      cryptoEngine.encryptText(trimmed, aadForDraft(vaultId))
    }
    vaultDao.saveEncryptedDraft(vaultId, encrypted)
  }

  suspend fun markThreadReadLocally(contactId: String) {
    vaultDao.markConversationReadLocally(contactId)
  }

  suspend fun sendTextMessage(
    contactId: String,
    plainText: String,
    replyToMessageId: String? = null,
    replyPreview: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val trimmed = plainText.trim()
      if (trimmed.isEmpty()) return@runCatching
      persistAndDispatch(
        contactId = contactId,
        messageType = MessageType.TEXT,
        plainCaption = trimmed,
        mediaBlobName = null,
        mediaMimeType = null,
        mediaDurationMs = 0L,
        isViewOnce = false,
        soundEmojiId = null,
        stickerId = null,
        waveformSamples = null,
        replyToMessageId = replyToMessageId,
        replyPreview = replyPreview
      )
      vaultDao.saveEncryptedDraft(contactId, null)
    }
  }

  suspend fun scheduleTextMessage(
    contactId: String,
    plainText: String,
    scheduledAtMs: Long,
    replyToMessageId: String? = null,
    replyPreview: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val trimmed = plainText.trim()
      if (trimmed.isEmpty()) return@runCatching
      val contact = vaultDao.getContactById(contactId) ?: error("Peer not found")
      val messageId = UUID.randomUUID().toString()
      val now = System.currentTimeMillis()
      val mode = TransportMode.fromName(contact.transportPreference)
      val ciphertext = cryptoEngine.encryptText(trimmed, aadForMessage(messageId))
      val encReply = replyPreview?.take(80)?.let {
        cryptoEngine.encryptText(it, aadForReply(messageId))
      }

      vaultDao.insertMessage(
        MessageEntity(
          id = messageId,
          contactId = contactId,
          isOutgoing = true,
          messageType = MessageType.TEXT.name,
          encryptedBody = ciphertext,
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          deliveryState = DeliveryState.SEALED_LOCAL.name,
          transportMode = mode.name,
          createdAt = scheduledAtMs.coerceAtLeast(now + 10_000L),
          expiresAt = null,
          isUnreadLocal = false,
          replyToMessageId = replyToMessageId,
          replyPreviewEncrypted = encReply,
          scheduledFor = scheduledAtMs.coerceAtLeast(now + 10_000L),
          isScheduledPending = true
        )
      )
      vaultDao.saveEncryptedDraft(contactId, null)
    }
  }

  suspend fun dispatchDueScheduledMessages(): Int = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val due = vaultDao.getDueScheduledMessages(now)
    if (due.isEmpty()) return@withContext 0
    val myVaultId = preferences.ensureVaultIdentity()
    due.forEach { entity ->
      val mode = TransportMode.fromName(entity.transportMode)
      val outcome = relayRepository.dispatchEncryptedPacket(
        packet = EncryptedPacket(
          packetId = entity.id,
          senderVaultId = myVaultId,
          recipientVaultId = entity.contactId,
          ciphertextEnvelope = entity.encryptedBody,
          messageType = MessageType.fromName(entity.messageType),
          createdAt = now
        ),
        preferredMode = mode
      )
      vaultDao.markScheduledSent(entity.id, now, outcome.deliveryState.name)
    }
    due.size
  }

  suspend fun toggleReaction(messageId: String, emoji: String) = withContext(Dispatchers.IO) {
    val entity = vaultDao.getMessageById(messageId) ?: return@withContext
    val current = entity.reactions?.split(",")?.filter { it.isNotBlank() }?.toMutableList()
      ?: mutableListOf()
    if (current.contains(emoji)) {
      current.remove(emoji)
    } else {
      current.add(emoji)
    }
    val serialized = current.distinct().take(6).joinToString(",").ifEmpty { null }
    vaultDao.updateMessageReactions(messageId, serialized)
  }

  suspend fun togglePin(messageId: String) = withContext(Dispatchers.IO) {
    val entity = vaultDao.getMessageById(messageId) ?: return@withContext
    vaultDao.setMessagePinned(messageId, !entity.isPinned)
  }

  suspend fun toggleStar(messageId: String) = withContext(Dispatchers.IO) {
    val entity = vaultDao.getMessageById(messageId) ?: return@withContext
    vaultDao.setMessageStarred(messageId, !entity.isStarred)
  }

  suspend fun sendSoundEmoji(contactId: String, emoji: SoundEmoji): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        persistAndDispatch(
          contactId = contactId,
          messageType = MessageType.SOUND_EMOJI,
          plainCaption = "${emoji.glyph} ${emoji.label}",
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = emoji.id,
          stickerId = null,
          waveformSamples = null
        )
      }
    }

  suspend fun sendBuiltInSticker(contactId: String, sticker: BuiltInSticker): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        persistAndDispatch(
          contactId = contactId,
          messageType = MessageType.STICKER,
          plainCaption = "Sticker: ${sticker.label}",
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = sticker.id,
          waveformSamples = null
        )
      }
    }

  suspend fun sendCustomStickerBytes(contactId: String, pngBytes: ByteArray): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val messageId = UUID.randomUUID().toString()
        val blobName = mediaStore.saveEncryptedBytes(pngBytes, aadForMessage(messageId))
        pngBytes.fill(0)
        persistAndDispatch(
          contactId = contactId,
          messageType = MessageType.STICKER,
          plainCaption = "Custom encrypted sticker",
          mediaBlobName = blobName,
          mediaMimeType = "image/png",
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null,
          preAssignedId = messageId
        )
      }
    }

  suspend fun sendMediaAttachment(
    contactId: String,
    uri: Uri,
    isVideo: Boolean,
    isViewOnce: Boolean
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val messageId = UUID.randomUUID().toString()
      val imported = mediaStore.importAndEncryptUri(uri, aadForMessage(messageId)).getOrThrow()
      val msgType = if (isVideo) MessageType.VIDEO else MessageType.PHOTO
      val caption = when {
        isVideo && isViewOnce -> "View-once video attachment"
        isVideo -> "Encrypted video attachment"
        isViewOnce -> "View-once photo attachment"
        else -> "Encrypted photo attachment"
      }
      persistAndDispatch(
        contactId = contactId,
        messageType = msgType,
        plainCaption = caption,
        mediaBlobName = imported.blobName,
        mediaMimeType = imported.mimeType,
        mediaDurationMs = 0L,
        isViewOnce = isViewOnce,
        soundEmojiId = null,
        stickerId = null,
        waveformSamples = null,
        preAssignedId = messageId
      )
    }
  }

  suspend fun sendVoiceNote(
    contactId: String,
    audioBytes: ByteArray,
    durationMs: Long,
    waveform: List<Float>,
    isViewOnce: Boolean
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val messageId = UUID.randomUUID().toString()
      val blobName = mediaStore.saveEncryptedBytes(audioBytes, aadForMessage(messageId))
      audioBytes.fill(0)
      val packedWaveform = waveform
        .takeLast(28)
        .joinToString(",") { "%.2f".format(it.coerceIn(0.08f, 1.0f)) }
      val caption = if (isViewOnce) "One-time voice note" else "Encrypted voice note"
      persistAndDispatch(
        contactId = contactId,
        messageType = MessageType.VOICE,
        plainCaption = caption,
        mediaBlobName = blobName,
        mediaMimeType = "audio/mp4",
        mediaDurationMs = durationMs,
        isViewOnce = isViewOnce,
        soundEmojiId = null,
        stickerId = null,
        waveformSamples = packedWaveform,
        preAssignedId = messageId
      )
    }
  }

  private suspend fun persistAndDispatch(
    contactId: String,
    messageType: MessageType,
    plainCaption: String,
    mediaBlobName: String?,
    mediaMimeType: String?,
    mediaDurationMs: Long,
    isViewOnce: Boolean,
    soundEmojiId: String?,
    stickerId: String?,
    waveformSamples: String?,
    replyToMessageId: String? = null,
    replyPreview: String? = null,
    preAssignedId: String? = null
  ) {
    val contact = vaultDao.getContactById(contactId) ?: error("Peer not found")
    val myVaultId = preferences.ensureVaultIdentity()
    val messageId = preAssignedId ?: UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    val expiresAt = if (contact.autoDestructSeconds > 0L) {
      now + contact.autoDestructSeconds * 1000L
    } else null
    val preferredTransport = TransportMode.fromName(contact.transportPreference)
    val ciphertext = cryptoEngine.encryptText(plainCaption, aadForMessage(messageId))
    val encReply = replyPreview?.take(80)?.let {
      cryptoEngine.encryptText(it, aadForReply(messageId))
    }

    vaultDao.insertMessage(
      MessageEntity(
        id = messageId,
        contactId = contactId,
        isOutgoing = true,
        messageType = messageType.name,
        encryptedBody = ciphertext,
        mediaBlobName = mediaBlobName,
        mediaMimeType = mediaMimeType,
        mediaDurationMs = mediaDurationMs,
        deliveryState = DeliveryState.SEALED_LOCAL.name,
        transportMode = preferredTransport.name,
        createdAt = now,
        expiresAt = expiresAt,
        isUnreadLocal = false,
        isViewOnce = isViewOnce,
        isConsumed = false,
        soundEmojiId = soundEmojiId,
        stickerId = stickerId,
        waveformSamples = waveformSamples,
        replyToMessageId = replyToMessageId,
        replyPreviewEncrypted = encReply
      )
    )

    val outcome = relayRepository.dispatchEncryptedPacket(
      packet = EncryptedPacket(
        packetId = messageId,
        senderVaultId = myVaultId,
        recipientVaultId = contactId,
        ciphertextEnvelope = ciphertext,
        messageType = messageType,
        createdAt = now
      ),
      preferredMode = preferredTransport
    )
    vaultDao.updateDeliveryState(messageId, outcome.deliveryState.name)
  }

  suspend fun postStatusUpdate(
    text: String,
    accentKey: String,
    privacyMode: StatusPrivacyMode,
    selectedAudienceIds: Set<String>
  ) = withContext(Dispatchers.IO) {
    val clean = text.trim()
    if (clean.isEmpty()) return@withContext
    val myId = preferences.ensureVaultIdentity()
    val statusId = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    val expiresAt = now + STATUS_TTL_MS

    // Strictly constrain audience selections to mutual saved & accepted contacts
    val mutualIds = vaultDao.observeContacts().first()
      .filter { it.isAccepted && it.isMutual }
      .map { it.vaultId }
      .toSet()
    val cleanAudience = selectedAudienceIds.intersect(mutualIds)

    // Generate a unique AES-256-GCM key exclusively for this status update
    val statusKey = cryptoEngine.generatePerItemAesKey()
    val wrappedKey = cryptoEngine.wrapDataKey(statusKey, aadForStatusKey(statusId))
    val encryptedAlias = cryptoEngine.encryptTextWithKey(statusKey, "You", aadForStatusAlias(statusId))
    val encryptedText = cryptoEngine.encryptTextWithKey(statusKey, clean, aadForStatus(statusId))
    val encryptedAudience = if (privacyMode == StatusPrivacyMode.ONLY_MY_CONTACTS || cleanAudience.isEmpty()) {
      null
    } else {
      cryptoEngine.encryptTextWithKey(
        statusKey,
        cleanAudience.sorted().joinToString(","),
        aadForStatusAudience(statusId)
      )
    }

    vaultDao.insertStatus(
      StatusUpdateEntity(
        id = statusId,
        authorVaultId = myId,
        encryptedAlias = encryptedAlias,
        encryptedText = encryptedText,
        accentKey = accentKey,
        createdAt = now,
        expiresAt = expiresAt,
        isMine = true,
        wrappedKeyEnvelope = wrappedKey,
        privacyMode = privacyMode.id,
        encryptedAudienceIds = encryptedAudience
      )
    )
  }

  suspend fun setStatusPrivacyConfig(
    mode: StatusPrivacyMode,
    excludedIds: Set<String>,
    includedIds: Set<String>
  ) = preferences.setStatusPrivacyConfig(mode, excludedIds, includedIds)

  suspend fun deleteStatusUpdate(id: String) = withContext(Dispatchers.IO) {
    vaultDao.deleteStatus(id)
  }

  suspend fun decryptMediaBytes(message: ChatMessage): Result<ByteArray> = withContext(Dispatchers.IO) {
    if (message.isConsumed) {
      return@withContext Result.failure(IllegalStateException("View-once media already shredded"))
    }
    val blob = message.mediaBlobName
      ?: return@withContext Result.failure(IllegalStateException("No media blob"))
    mediaStore.readDecryptedBytes(blob, aadForMessage(message.id))
  }

  suspend fun consumeAndShredViewOnce(messageId: String) = withContext(Dispatchers.IO) {
    val entity = vaultDao.getMessageById(messageId) ?: return@withContext
    if (!entity.isViewOnce || entity.isConsumed) return@withContext
    mediaStore.shredBlob(entity.mediaBlobName)
    val label = when (MessageType.fromName(entity.messageType)) {
      MessageType.VOICE -> "Listened · shredded"
      else -> "Opened · shredded"
    }
    val sealedMarker = cryptoEngine.encryptText(label, aadForMessage(messageId))
    vaultDao.markViewOnceConsumed(messageId, sealedMarker)
  }

  suspend fun simulateIncomingPeerMessage(contactId: String) = withContext(Dispatchers.IO) {
    val contact = vaultDao.getContactById(contactId) ?: return@withContext
    val samples = listOf(
      "Ciphertext verified locally. Zero metadata observed on relay path.",
      "Direct channel check complete. Keys match SHA-256 fingerprint.",
      "Confirmed — ephemeral relay blob purged immediately after ack. Disappearing timer is active on this session.",
      "Acknowledged. No presence packets, typing pulses, or read timestamps were emitted."
    )
    val text = samples[(System.currentTimeMillis() % samples.size).toInt()]
    val messageId = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    val expiresAt = if (contact.autoDestructSeconds > 0L) {
      now + contact.autoDestructSeconds * 1000L
    } else null
    val mode = TransportMode.fromName(contact.transportPreference)
    val delivery = if (mode == TransportMode.DIRECT_P2P) {
      DeliveryState.P2P_DELIVERED
    } else {
      DeliveryState.RELAYED_PURGED
    }

    vaultDao.insertMessage(
      MessageEntity(
        id = messageId,
        contactId = contactId,
        isOutgoing = false,
        messageType = MessageType.TEXT.name,
        encryptedBody = cryptoEngine.encryptText(text, aadForMessage(messageId)),
        mediaBlobName = null,
        mediaMimeType = null,
        mediaDurationMs = 0L,
        deliveryState = delivery.name,
        transportMode = mode.name,
        createdAt = now,
        expiresAt = expiresAt,
        isUnreadLocal = false
      )
    )
  }

  suspend fun purgeExpiredMessages(): Int = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val expiredBlobs = vaultDao.getExpiredMediaBlobs(now)
    expiredBlobs.forEach { mediaStore.shredBlob(it) }
    vaultDao.deleteExpiredStatuses(now)
    vaultDao.deleteExpiredMessages(now)
  }

  suspend fun checkPin(pin: String): PinCheckResult = preferences.checkPin(pin)
  suspend fun setVaultPin(pin: String): Boolean = preferences.setVaultPin(pin)
  suspend fun setDuressPin(pin: String): Boolean = preferences.setDuressPin(pin)
  suspend fun clearDuressPin() = preferences.clearDuressPin()
  suspend fun setChatVaultPin(pin: String): Boolean = preferences.setChatVaultPin(pin)
  suspend fun verifyChatVaultPin(pin: String): Boolean = preferences.verifyChatVaultPin(pin)
  suspend fun setDefaultTimer(timer: AutoDestructTimer) = preferences.setDefaultTimer(timer)
  suspend fun setTransportMode(mode: TransportMode) = preferences.setTransportMode(mode)
  suspend fun setAutoLockOnBackground(enabled: Boolean) = preferences.setAutoLockOnBackground(enabled)
  suspend fun setSilentSoundEmojis(silent: Boolean) = preferences.setSilentSoundEmojis(silent)
  suspend fun setThemePreset(preset: VaultThemePreset) = preferences.setThemePreset(preset)
  suspend fun setBubbleAccent(accent: BubbleAccentPreset) = preferences.setBubbleAccent(accent)
  suspend fun flushRelayQueue() = relayRepository.purgeRelayQueue()

  suspend fun executePanicWipe(isDuressTrigger: Boolean) = withContext(Dispatchers.IO) {
    mediaStore.shredAllMedia()
    vaultDao.panicWipeAll()
    cryptoEngine.shredAndRotateMasterKey()
    if (isDuressTrigger) {
      preferences.enterDuressDummyMode()
    } else {
      preferences.resetAfterManualWipe()
    }
  }

  fun computeFingerprint(material: String): String = cryptoEngine.computeFingerprint(material)
  fun isKeystoreActive(): Boolean = cryptoEngine.isKeyActive()
  fun isValidVaultId(id: String): Boolean = cryptoEngine.isValidVaultId(id)

  private fun decryptContact(entity: ContactEntity): VaultContact {
    val alias = cryptoEngine.decryptText(entity.encryptedAlias, aadForContact(entity.vaultId))
      .getOrElse { entity.vaultId }
    val draft = entity.encryptedDraft?.let {
      cryptoEngine.decryptText(it, aadForDraft(entity.vaultId)).getOrDefault("")
    }.orEmpty()
    return VaultContact(
      vaultId = entity.vaultId,
      alias = alias,
      fingerprint = entity.fingerprint,
      autoDestruct = AutoDestructTimer.fromSeconds(entity.autoDestructSeconds),
      transportPreference = TransportMode.fromName(entity.transportPreference),
      addedAt = entity.addedAt,
      verified = entity.verified,
      isHidden = entity.isHidden,
      draftText = draft,
      isAccepted = entity.isAccepted,
      isMutual = entity.isMutual
    )
  }

  private fun decryptMessageBody(entity: MessageEntity): String {
    return cryptoEngine.decryptText(entity.encryptedBody, aadForMessage(entity.id))
      .getOrElse { "[Decryption key rotated]" }
  }

  private fun decryptMessage(entity: MessageEntity): ChatMessage {
    val waveform = entity.waveformSamples
      ?.split(",")
      ?.mapNotNull { it.toFloatOrNull() }
      .orEmpty()
    val replyPreview = entity.replyPreviewEncrypted?.let {
      cryptoEngine.decryptText(it, aadForReply(entity.id)).getOrNull()
    }
    val reactionList = entity.reactions
      ?.split(",")
      ?.filter { it.isNotBlank() }
      .orEmpty()
    return ChatMessage(
      id = entity.id,
      contactId = entity.contactId,
      isOutgoing = entity.isOutgoing,
      type = MessageType.fromName(entity.messageType),
      decryptedBody = decryptMessageBody(entity),
      ciphertextPreview = shortenCiphertext(entity.encryptedBody),
      mediaBlobName = entity.mediaBlobName,
      mediaMimeType = entity.mediaMimeType,
      mediaDurationMs = entity.mediaDurationMs,
      deliveryState = DeliveryState.fromName(entity.deliveryState),
      transportMode = TransportMode.fromName(entity.transportMode),
      createdAt = entity.createdAt,
      expiresAt = entity.expiresAt,
      isViewOnce = entity.isViewOnce,
      isConsumed = entity.isConsumed,
      soundEmojiId = entity.soundEmojiId,
      stickerId = entity.stickerId,
      waveformSamples = waveform,
      replyToMessageId = entity.replyToMessageId,
      replyPreviewText = replyPreview,
      reactions = reactionList,
      isPinned = entity.isPinned,
      isStarred = entity.isStarred,
      scheduledFor = entity.scheduledFor,
      isScheduledPending = entity.isScheduledPending
    )
  }

  private fun decryptStatus(
    entity: StatusUpdateEntity,
    mutualContactIds: Set<String>
  ): VaultStatusUpdate? {
    val mode = StatusPrivacyMode.fromId(entity.privacyMode)
    val perStatusKey = entity.wrappedKeyEnvelope?.let { wrapped ->
      cryptoEngine.unwrapDataKey(wrapped, aadForStatusKey(entity.id)).getOrNull()
    }

    val alias: String
    val text: String
    val audienceIds: Set<String>

    if (perStatusKey != null) {
      alias = cryptoEngine.decryptTextWithKey(perStatusKey, entity.encryptedAlias, aadForStatusAlias(entity.id))
        .getOrElse { return null }
      text = cryptoEngine.decryptTextWithKey(perStatusKey, entity.encryptedText, aadForStatus(entity.id))
        .getOrElse { return null }
      audienceIds = entity.encryptedAudienceIds?.let { enc ->
        cryptoEngine.decryptTextWithKey(perStatusKey, enc, aadForStatusAudience(entity.id))
          .getOrNull()
          ?.split(",")
          ?.map { it.trim() }
          ?.filter { it.isNotEmpty() }
          ?.toSet()
      } ?: emptySet()
    } else {
      alias = cryptoEngine.decryptText(entity.encryptedAlias, aadForStatusAlias(entity.id))
        .getOrElse { return null }
      text = cryptoEngine.decryptText(entity.encryptedText, aadForStatus(entity.id))
        .getOrElse { return null }
      audienceIds = entity.encryptedAudienceIds?.let { enc ->
        cryptoEngine.decryptText(enc, aadForStatusAudience(entity.id))
          .getOrNull()
          ?.split(",")
          ?.map { it.trim() }
          ?.filter { it.isNotEmpty() }
          ?.toSet()
      } ?: emptySet()
    }

    val recipientCount = when (mode) {
      StatusPrivacyMode.ONLY_MY_CONTACTS -> mutualContactIds.size
      StatusPrivacyMode.MY_CONTACTS_EXCEPT -> (mutualContactIds - audienceIds).size
      StatusPrivacyMode.ONLY_SHARE_WITH -> mutualContactIds.intersect(audienceIds).size
    }

    return VaultStatusUpdate(
      id = entity.id,
      authorVaultId = entity.authorVaultId,
      authorAlias = alias,
      text = text,
      accentKey = entity.accentKey,
      createdAt = entity.createdAt,
      expiresAt = entity.expiresAt,
      isMine = entity.isMine,
      privacyMode = mode,
      audienceVaultIds = audienceIds,
      sharedRecipientCount = recipientCount,
      usesPerStatusKey = perStatusKey != null
    )
  }

  private fun shortenCiphertext(envelope: String): String {
    val payload = envelope.substringAfterLast(':')
    if (payload.length <= 28) return payload
    return "${payload.take(14)}…${payload.takeLast(10)}"
  }

  private fun aadForContact(vaultId: String) = "contact:$vaultId"
  private fun aadForDraft(vaultId: String) = "draft:$vaultId"
  private fun aadForMessage(messageId: String) = "msg:$messageId"
  private fun aadForReply(messageId: String) = "reply:$messageId"
  private fun aadForStatus(statusId: String) = "status:$statusId"
  private fun aadForStatusAlias(statusId: String) = "status_alias:$statusId"
  private fun aadForStatusKey(statusId: String) = "status_key:$statusId"
  private fun aadForStatusAudience(statusId: String) = "status_audience:$statusId"

  companion object {
    private const val STATUS_TTL_MS = 24L * 3_600_000L
  }
}
