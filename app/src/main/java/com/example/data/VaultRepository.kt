package com.example.data

import android.net.Uri
import android.util.Base64
import android.util.Log
import android.util.LruCache
import com.example.core.backup.VaultBackupManager
import com.example.core.crypto.CryptoEngine
import com.example.core.crypto.EcdhKeyManager
import com.example.core.crypto.EncryptedMediaStore
import com.example.core.network.NetworkMonitor
import com.example.data.local.ContactEntity
import com.example.core.security.LockGatePrefs
import com.example.core.security.ShakeSensitivity
import com.example.data.local.MediaSizeLimit
import com.example.data.local.MessageEntity
import com.example.data.local.PersonalVaultStore
import com.example.data.local.PinCheckResult
import com.example.data.local.StatusUpdateEntity
import com.example.data.local.VaultDao
import com.example.data.local.VaultPreferences
import com.example.data.local.VaultSecuritySettings
import com.example.data.transport.ChatRelayRepository
import com.example.data.transport.EncryptedPacket
import com.example.data.transport.EncryptedStatusEnvelope
import com.example.data.transport.FirebaseRtdbTransport
import com.example.data.transport.IncomingRtdbEnvelope
import com.example.data.transport.IncomingRtdbSignal
import com.example.data.transport.P2pIncomingFileComplete
import com.example.data.transport.P2pIncomingFileMeta
import com.example.data.transport.P2pTextFrame
import com.example.data.transport.P2pTransferProgress
import com.example.data.transport.PeerP2pState
import com.example.data.transport.RealTimeTransport
import com.example.data.transport.TransportConnectionState
import com.example.data.transport.TurnServerConfig
import com.example.data.transport.WebRtcP2pManager
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject
import com.example.domain.model.AppDisguiseMode
import com.example.domain.model.AttachmentFileMeta
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.BucketListItem
import com.example.domain.model.BuiltInSticker
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatStorageSummary
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.ConversationSummary
import com.example.domain.model.DeliveryState
import com.example.domain.model.MastiCard
import com.example.domain.model.MessageType
import com.example.domain.model.PersonalVaultBookmark
import com.example.domain.model.PersonalVaultMedia
import com.example.domain.model.PersonalVaultNote
import com.example.domain.model.PersonalVaultState
import com.example.domain.model.RapidFirePoll
import com.example.domain.model.SecretNotePayload
import com.example.domain.model.SoundEmoji
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.StealthNotificationConfig
import com.example.domain.model.TransportMode
import com.example.domain.model.VaultContact
import com.example.domain.model.VaultStatusUpdate
import com.example.domain.model.VaultStickerCatalog
import com.example.domain.model.VibrationPattern
import com.example.domain.model.VoiceChangerPreset
import com.example.domain.model.VoluntaryMoodVibe
import com.example.ui.theme.BubbleAccentPreset
import com.example.ui.theme.VaultThemePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Single source of truth coordinating hardware AES-256-GCM encryption, Room ciphertext storage,
 * hidden Chat Vault separation, encrypted drafts, scheduled messages, rich interactions,
 * 24-hour encrypted status updates, View-Once shredding, and hybrid P2P/Blind Relay dispatch.
 * All crypto and Room decryption run strictly on [Dispatchers.IO] to keep <4GB RAM phones smooth.
 */
data class IncomingNotificationEvent(
  val contactId: String,
  val vibrationPattern: VibrationPattern,
  val silent: Boolean,
  val messageId: String = ""
)

class VaultRepository(
  private val vaultDao: VaultDao,
  private val cryptoEngine: CryptoEngine,
  private val ecdhKeyManager: EcdhKeyManager,
  private val mediaStore: EncryptedMediaStore,
  private val personalVaultStore: PersonalVaultStore,
  private val preferences: VaultPreferences,
  private val relayRepository: ChatRelayRepository,
  private val rtdbTransport: FirebaseRtdbTransport,
  private val webRtcP2pManager: WebRtcP2pManager,
  private val realTimeTransport: RealTimeTransport,
  private val networkMonitor: NetworkMonitor,
  private val backupManager: VaultBackupManager,
  private val cacheDir: File
) {

  private val peerOwnerUids = ConcurrentHashMap<String, String>()
  private val dispatchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val outboxSemaphore = Semaphore(4)
  private val reAckAttempts = ConcurrentHashMap<String, Int>()
  // Bounded cache of decrypted message bodies keyed by id + ciphertext hash/length (cleared on lock/wipe)
  private val decryptedBodyCache = LruCache<String, String>(400)
  // Bounded cache of already-processed inbox envelope IDs so listeners + foreground polls never re-decrypt
  private val seenEnvelopeIds = LruCache<String, Boolean>(500)

  @Volatile
  private var cachedMyVaultId: String = ""

  val settings: Flow<VaultSecuritySettings> = preferences.settingsFlow
  val relayQueueCount: Flow<Int> = relayRepository.relayQueueCount
  val connectionState: StateFlow<TransportConnectionState> = realTimeTransport.connectionState
  val peerP2pStates: StateFlow<Map<String, PeerP2pState>> = webRtcP2pManager.peerStates
  val p2pTransferProgress: StateFlow<Map<String, P2pTransferProgress>> = webRtcP2pManager.transferProgress
  val hasAnyDirectP2pOpen: StateFlow<Boolean> = webRtcP2pManager.hasAnyOpenChannel
  val p2pChannelOpenedEvents: Flow<String> = webRtcP2pManager.channelOpenedEvents
  val incomingRtdbEnvelopes: Flow<IncomingRtdbEnvelope> = rtdbTransport.incomingEnvelopes
  val incomingRtdbSignals: Flow<IncomingRtdbSignal> = rtdbTransport.incomingSignals
  val incomingP2pTextFrames: Flow<P2pTextFrame> = webRtcP2pManager.incomingTextFrames
  val incomingP2pFileCompleted: Flow<P2pIncomingFileComplete> = webRtcP2pManager.incomingFileCompleted
  val incomingP2pResumeRequests: Flow<Triple<String, String, Long>> = webRtcP2pManager.incomingResumeRequests
  val natEvents: Flow<String> = webRtcP2pManager.natEvents
  val personalVaultState: StateFlow<PersonalVaultState> = personalVaultStore.state

  private val _liveIncomingMessages = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 128)
  val liveIncomingMessages: SharedFlow<ChatMessage> = _liveIncomingMessages.asSharedFlow()

  val contacts: Flow<List<VaultContact>> = vaultDao.observeVisibleContacts()
    .map { entities -> entities.map { decryptContact(it) } }
    .flowOn(Dispatchers.IO)

  // Strictly filtered at SQL level (`WHERE isHidden = 0`): hidden chats NEVER leak to main inbox
  val visibleConversations: Flow<List<ConversationSummary>> = combine(
    vaultDao.observeVisibleContacts(),
    vaultDao.observeAllMessages()
  ) { contactEntities, messageEntities ->
    buildSummaries(contactEntities, messageEntities)
  }.flowOn(Dispatchers.IO)

  // Accessible strictly inside unlocked Chat Vault (`WHERE isHidden = 1`)
  val hiddenConversations: Flow<List<ConversationSummary>> = combine(
    vaultDao.observeHiddenContacts(),
    vaultDao.observeAllMessages()
  ) { contactEntities, messageEntities ->
    buildSummaries(contactEntities, messageEntities)
  }.flowOn(Dispatchers.IO)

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
  }.flowOn(Dispatchers.IO)

  private fun buildSummaries(
    contactEntities: List<ContactEntity>,
    messageEntities: List<MessageEntity>
  ): List<ConversationSummary> {
    val messagesByContact = messageEntities
      .filter { !it.isScheduledPending }
      .groupBy { it.contactId.uppercase() }
    return contactEntities.map { contactEntity ->
      val contact = decryptContact(contactEntity)
      val thread = messagesByContact[contact.vaultId.uppercase()].orEmpty()
      val last = thread.firstOrNull()
      val unread = thread.count { !it.isOutgoing && it.isUnreadLocal }
      val preview = when {
        contact.draftText.isNotBlank() -> "Draft: ${contact.draftText.take(64)}"
        last != null && last.isDeleted -> "This message was deleted"
        last != null -> when (MessageType.fromName(last.messageType)) {
          MessageType.TEXT -> decryptMessageBody(last).take(96)
          MessageType.PHOTO -> if (last.isConsumed) "Opened · shredded" else if (last.isViewOnce) "View-once photo" else "Encrypted photo"
          MessageType.VIDEO -> if (last.isConsumed) "Opened · shredded" else if (last.isViewOnce) "View-once video" else "Encrypted video"
          MessageType.AUDIO -> {
            val meta = AttachmentFileMeta.fromJsonOrFallback(decryptMessageBody(last), last.mediaMimeType)
            "Audio · ${meta.name.take(36)}"
          }
          MessageType.FILE -> {
            val meta = AttachmentFileMeta.fromJsonOrFallback(decryptMessageBody(last), last.mediaMimeType)
            "File · ${meta.name.take(36)}"
          }
          MessageType.VOICE -> if (last.isConsumed) "Listened · shredded" else if (last.isViewOnce) "One-time voice note" else "Encrypted voice note"
          MessageType.SOUND_EMOJI -> {
            val emoji = SoundEmoji.fromId(last.soundEmojiId)
            if (emoji != null) "${emoji.glyph} ${emoji.label} sound" else "Sound emoji"
          }
          MessageType.STICKER -> {
            val builtIn = VaultStickerCatalog.find(last.stickerId)
            if (builtIn != null) "Sticker · ${builtIn.label}" else "Encrypted sticker"
          }
          MessageType.MASTI_CARD -> {
            val card = MastiCard.fromJson(decryptMessageBody(last))
            if (card != null) "${card.category.emoji} ${card.text.take(64)}" else "Masti Vibe Card"
          }
          MessageType.POLL_CARD -> {
            val poll = RapidFirePoll.fromJson(decryptMessageBody(last))
            if (poll != null) "⚡ ${poll.optionA} vs ${poll.optionB}" else "Rapid Fire Poll"
          }
          MessageType.SECRET_NOTE -> {
            val note = SecretNotePayload.fromJson(decryptMessageBody(last))
            if (note?.revealed == true) "Secret: ${note.secretText.take(48)}" else "🎁 Secret scratch note"
          }
          MessageType.THEME_EVENT -> decryptMessageBody(last).take(64)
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
    }.sortedWith(
      compareByDescending<ConversationSummary> { it.contact.isPinned }
        .thenByDescending { it.lastMessageTimestamp ?: it.contact.addedAt }
    )
  }

  fun observeContact(vaultId: String): Flow<VaultContact?> =
    vaultDao.observeContact(vaultId.trim().uppercase())
      .map { it?.let(::decryptContact) }
      .flowOn(Dispatchers.IO)

  fun observeMessages(contactId: String): Flow<List<ChatMessage>> =
    vaultDao.observeMessages(contactId.trim().uppercase())
      .map { list -> list.map(::decryptMessage) }
      .flowOn(Dispatchers.IO)

  fun observeRecentMessages(contactId: String, limit: Int): Flow<List<ChatMessage>> =
    vaultDao.observeRecentMessages(contactId.trim().uppercase(), limit)
      .map { list -> list.asReversed().map(::decryptMessage) }
      .flowOn(Dispatchers.IO)

  suspend fun getRecentMessagesSnapshot(contactId: String, limit: Int): List<ChatMessage> =
    withContext(Dispatchers.IO) {
      vaultDao.getRecentMessagesSnapshot(contactId.trim().uppercase(), limit).asReversed().map(::decryptMessage)
    }

  suspend fun getChatThemeSnapshot(contactId: String): ChatThemeConfig =
    withContext(Dispatchers.IO) {
      preferences.observeChatTheme(contactId.trim().uppercase()).first()
    }

  suspend fun getAllContactsDecrypted(): List<VaultContact> =
    withContext(Dispatchers.IO) {
      vaultDao.getAllContactsSnapshot().map(::decryptContact)
    }

  fun observeMessageCount(contactId: String): Flow<Int> =
    vaultDao.observeMessageCount(contactId.trim().uppercase())

  fun observeCustomStickers(): Flow<List<ChatMessage>> =
    vaultDao.observeCustomStickers()
      .map { list -> list.distinctBy { it.mediaBlobName }.map(::decryptMessage) }
      .flowOn(Dispatchers.IO)

  val globalChatTheme: Flow<ChatThemeConfig> =
    preferences.globalChatThemeFlow.flowOn(Dispatchers.IO)

  fun observeChatTheme(contactId: String): Flow<ChatThemeConfig> =
    preferences.observeChatTheme(contactId.trim().uppercase()).flowOn(Dispatchers.IO)

  val voluntaryMood: Flow<VoluntaryMoodVibe> =
    preferences.voluntaryMoodFlow.flowOn(Dispatchers.IO)

  suspend fun initializeIdentity() = withContext(Dispatchers.IO) {
    cachedMyVaultId = preferences.ensureVaultIdentity().trim().uppercase()
    val prefs = preferences.settingsFlow.first()
    webRtcP2pManager.updateTurnConfig(
      TurnServerConfig(
        url = prefs.turnUrl,
        username = prefs.turnUsername,
        credential = prefs.turnCredential
      )
    )
    runCatching { ecdhKeyManager.ensureKeyPair() }
    webRtcP2pManager.configureCallbacks(
      myVaultId = { cachedMyVaultId },
      peerPublicKeyLookup = { peerId -> resolvePeerPublicKey(peerId) },
      onOutgoingSignal = { peerVcId, signalJson -> pushSealedSignal(peerVcId, signalJson) }
    )
    personalVaultStore.load()
    pruneStaleTempFiles()
  }

  private fun pruneStaleTempFiles() {
    runCatching {
      val cutoff = System.currentTimeMillis() - TEMP_FILE_MAX_AGE_MS
      cacheDir.listFiles()?.forEach { file ->
        if (!file.isFile) return@forEach
        val name = file.name
        val isTemp = name.startsWith("p2p_out_") ||
          name.startsWith("p2p_in_") ||
          name.startsWith("preview_") ||
          name.endsWith(".tmp")
        if (isTemp && file.lastModified() < cutoff) {
          file.delete()
        }
      }
    }
  }

  suspend fun connectRtdbAndRegister(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
    if (!networkMonitor.isCurrentlyOnline()) return@withContext false
    val myId = preferences.ensureVaultIdentity().trim().uppercase()
    cachedMyVaultId = myId
    val pubKey = runCatching { ecdhKeyManager.getMyPublicKeyBase64() }.getOrNull() ?: return@withContext false
    webRtcP2pManager.configureCallbacks(
      myVaultId = { cachedMyVaultId },
      peerPublicKeyLookup = { peerId -> resolvePeerPublicKey(peerId) },
      onOutgoingSignal = { peerVcId, signalJson -> pushSealedSignal(peerVcId, signalJson) }
    )
    val ok = rtdbTransport.connectAndRegister(myId, pubKey, force = force)
    rtdbTransport.setAnyDirectP2pOpen(webRtcP2pManager.hasAnyOpenChannel.value)
    ok
  }

  fun onAppForegrounded() {
    rtdbTransport.onAppForegrounded()
  }

  fun onAppBackgrounded() {
    rtdbTransport.onAppBackgrounded()
  }

  fun setAnyDirectP2pOpen(anyOpen: Boolean) {
    rtdbTransport.setAnyDirectP2pOpen(anyOpen)
  }

  fun connectPeerP2p(peerVcId: String, forceOffer: Boolean = false) {
    if (!networkMonitor.isCurrentlyOnline() || !rtdbTransport.isSignedIn) return
    webRtcP2pManager.connectToPeer(peerVcId, forceOffer = forceOffer)
  }

  fun retryPeerP2p(peerVcId: String) {
    if (!networkMonitor.isCurrentlyOnline() || !rtdbTransport.isSignedIn) return
    webRtcP2pManager.resetBackoffAndRetryPeer(peerVcId)
  }

  fun retryDisconnectedPeers(peerIds: List<String>) {
    if (!networkMonitor.isCurrentlyOnline() || !rtdbTransport.isSignedIn) return
    webRtcP2pManager.retryDisconnectedPeers(peerIds)
  }

  fun isDirectP2pOpen(peerVcId: String): Boolean = webRtcP2pManager.isDirectOpen(peerVcId)

  fun isRtdbConnected(): Boolean =
    rtdbTransport.isSignedIn && rtdbTransport.isRelayReady.value

  private suspend fun resolvePeerPublicKey(peerVcId: String): String? {
    val cleanId = peerVcId.trim().uppercase()
    ecdhKeyManager.getPeerPublicKey(cleanId)?.let { return it }
    if (!rtdbTransport.isSignedIn || !networkMonitor.isCurrentlyOnline()) return null
    return rtdbTransport.fetchPeerDirectory(cleanId).getOrNull()?.let { entry ->
      ecdhKeyManager.savePeerPublicKey(cleanId, entry.publicKeyB64)
      if (entry.ownerUid.isNotBlank()) {
        peerOwnerUids[cleanId] = entry.ownerUid
      }
      entry.publicKeyB64
    }
  }

  private suspend fun verifySenderOwnerUid(senderId: String, fromUid: String): Boolean {
    if (fromUid.isBlank()) return false
    val cleanId = senderId.trim().uppercase()
    val cached = peerOwnerUids[cleanId]
    if (cached != null && cached == fromUid) return true
    if (!rtdbTransport.isSignedIn || !networkMonitor.isCurrentlyOnline()) return true
    // Refresh directory once when missing OR when cached UID mismatches (e.g. peer reinstalled/re-authed)
    val entry = rtdbTransport.fetchPeerDirectory(cleanId).getOrNull() ?: return false
    ecdhKeyManager.savePeerPublicKey(cleanId, entry.publicKeyB64)
    if (entry.ownerUid.isNotBlank()) {
      peerOwnerUids[cleanId] = entry.ownerUid
      return entry.ownerUid == fromUid
    }
    return false
  }

  private suspend fun pushSealedSignal(peerVcId: String, signalJson: String) {
    val cleanPeer = peerVcId.trim().uppercase()
    if (!rtdbTransport.isSignedIn || !networkMonitor.isCurrentlyOnline()) return
    val peerPub = resolvePeerPublicKey(cleanPeer) ?: return
    val sealed = ecdhKeyManager.sealEnvelope(cleanPeer, peerPub, signalJson).getOrNull() ?: return
    if (sealed.length > FirebaseRtdbTransport.MAX_SIGNAL_PAYLOAD_CHARS) return
    rtdbTransport.pushEncryptedSignal(cleanPeer, UUID.randomUUID().toString(), sealed)
  }

  suspend fun processIncomingRtdbSignal(sig: IncomingRtdbSignal) = withContext(Dispatchers.IO) {
    val myId = preferences.ensureVaultIdentity().trim().uppercase()
    cachedMyVaultId = myId
    // Always delete temporary signal immediately after reading so RTDB stays clean
    val unsealed = ecdhKeyManager.unsealEnvelope(myId, sig.payload).getOrNull()
    rtdbTransport.removeSignal(myId, sig.signalId)
    if (unsealed.isNullOrBlank()) {
      Log.w("VaultRepo", "Could not unseal incoming signal ${sig.signalId} for $myId")
      return@withContext
    }
    val json = runCatching { JSONObject(unsealed) }.getOrNull() ?: run {
      Log.w("VaultRepo", "Invalid JSON inside signal ${sig.signalId}")
      return@withContext
    }
    val senderId = json.optString("from", "").trim().uppercase()
    if (senderId.isBlank() || senderId == myId) return@withContext
    if (!verifySenderOwnerUid(senderId, sig.fromUid)) {
      Log.w("VaultRepo", "Rejected signal ${sig.signalId}: ownerUid mismatch for $senderId")
      return@withContext
    }
    webRtcP2pManager.handleIncomingSignal(senderId, json)
  }

  suspend fun addContact(
    rawVaultId: String,
    alias: String,
    verified: Boolean = false,
    isAccepted: Boolean = false,
    isMutual: Boolean = false
  ): Result<VaultContact> = withContext(Dispatchers.IO) {
    runCatching {
      var normalizedId = cryptoEngine.normalizeVaultId(rawVaultId)
      require(cryptoEngine.isValidVaultId(normalizedId)) { "Invalid Vault ID format" }
      val compactRaw = rawVaultId.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
      val existing = vaultDao.getContactById(normalizedId)
      require(existing == null) { "Vault ID already exists" }

      // When live online, ensure RTDB auth & look up peer's ECDH public key in users/{peerVcId}
      if (networkMonitor.isCurrentlyOnline()) {
        if (!isRtdbConnected()) {
          connectRtdbAndRegister(force = true)
        }
        val myId = preferences.ensureVaultIdentity()
        require(normalizedId != myId && compactRaw != myId) { "Cannot add your own Vault ID" }
        if (rtdbTransport.isSignedIn) {
          var lookup = rtdbTransport.fetchPeerDirectory(normalizedId)
          if (lookup.isFailure && compactRaw.isNotBlank() && compactRaw != normalizedId) {
            val altLookup = rtdbTransport.fetchPeerDirectory(compactRaw)
            if (altLookup.isSuccess) {
              lookup = altLookup
              normalizedId = compactRaw
            }
          }
          val peer = lookup.getOrElse { ex ->
            throw IllegalStateException(ex.message ?: "Vault ID not found in directory", ex)
          }
          if (vaultDao.getContactById(normalizedId) != null) {
            throw IllegalStateException("Vault ID already exists")
          }
          ecdhKeyManager.savePeerPublicKey(normalizedId, peer.publicKeyB64)
          if (peer.ownerUid.isNotBlank()) {
            peerOwnerUids[normalizedId] = peer.ownerUid
          }
        }
      }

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

  suspend fun setContactVerified(vaultId: String, verified: Boolean) =
    withContext(Dispatchers.IO) {
      vaultDao.setContactVerified(vaultId, verified)
    }

  suspend fun updateContactAlias(vaultId: String, newAlias: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val clean = newAlias.trim().ifEmpty { vaultId }.take(40)
        val enc = cryptoEngine.encryptText(clean, aadForContact(vaultId))
        vaultDao.updateContactAlias(vaultId, enc)
      }
    }

  suspend fun deleteContactAndThread(vaultId: String) = withContext(Dispatchers.IO) {
    val blobs = vaultDao.getMediaBlobsForContact(vaultId)
    blobs.forEach { mediaStore.shredBlob(it) }
    vaultDao.deleteMessagesForContact(vaultId)
    vaultDao.deleteContact(vaultId)
  }

  suspend fun updateContactTimer(vaultId: String, timer: AutoDestructTimer) =
    withContext(Dispatchers.IO) {
      vaultDao.updateContactTimer(vaultId, timer.seconds)
      if (timer == AutoDestructTimer.OFF) {
        vaultDao.clearMessageExpiryForContact(vaultId)
      }
      val summary = if (timer == AutoDestructTimer.OFF) {
        "Disappearing messages turned off · keeping messages forever"
      } else {
        "Disappearing timer set to ${timer.label}"
      }
      runCatching {
        persistAndDispatch(
          contactId = vaultId,
          messageType = MessageType.THEME_EVENT,
          plainCaption = summary,
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null
        )
      }
      val payload = JSONObject().put("seconds", timer.seconds).toString()
      pushControlEvent(
        peerVcId = vaultId,
        msgId = UUID.randomUUID().toString(),
        type = FirebaseRtdbTransport.TYPE_TIMER_UPDATE,
        jsonPayload = payload
      )
    }

  suspend fun updateContactTransport(vaultId: String, mode: TransportMode) {
    vaultDao.updateContactTransport(vaultId, mode.name)
  }

  suspend fun setContactHidden(vaultId: String, hidden: Boolean) = withContext(Dispatchers.IO) {
    vaultDao.setContactHidden(vaultId, hidden)
  }

  suspend fun setContactPinned(vaultId: String, pinned: Boolean) = withContext(Dispatchers.IO) {
    vaultDao.setContactPinned(vaultId, pinned)
  }

  suspend fun updateContactVibration(vaultId: String, pattern: VibrationPattern) =
    withContext(Dispatchers.IO) {
      vaultDao.updateContactVibration(vaultId, pattern.id)
    }

  suspend fun addBucketListItem(contactId: String, rawText: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanId = contactId.trim().uppercase()
        val clean = rawText.trim().take(120)
        require(clean.isNotEmpty()) { "Enter a bucket list item" }
        val contact = vaultDao.getContactById(cleanId) ?: error("Peer not found")
        val existing = contact.encryptedBucketList?.let {
          cryptoEngine.decryptText(it, aadForBucket(cleanId)).getOrNull()
        }.let(BucketListItem::listFromJson)
        val updated = existing + BucketListItem(
          id = UUID.randomUUID().toString(),
          text = clean,
          isDone = false,
          createdAt = System.currentTimeMillis()
        )
        val enc = cryptoEngine.encryptText(BucketListItem.listToJson(updated), aadForBucket(cleanId))
        vaultDao.saveEncryptedBucketList(cleanId, enc)
        pushBucketUpdate(cleanId, updated)
        persistAndDispatch(
          contactId = cleanId,
          messageType = MessageType.THEME_EVENT,
          plainCaption = "Bucket list + \"$clean\"",
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null
        )
      }
    }

  suspend fun toggleBucketListItem(contactId: String, itemId: String) =
    withContext(Dispatchers.IO) {
      val cleanId = contactId.trim().uppercase()
      val contact = vaultDao.getContactById(cleanId) ?: return@withContext
      val existing = contact.encryptedBucketList?.let {
        cryptoEngine.decryptText(it, aadForBucket(cleanId)).getOrNull()
      }.let(BucketListItem::listFromJson)
      var toggledTitle: String? = null
      var nowDone = false
      val updated = existing.map { item ->
        if (item.id == itemId) {
          toggledTitle = item.text
          nowDone = !item.isDone
          item.copy(isDone = nowDone)
        } else item
      }
      val enc = cryptoEngine.encryptText(BucketListItem.listToJson(updated), aadForBucket(cleanId))
      vaultDao.saveEncryptedBucketList(cleanId, enc)
      pushBucketUpdate(cleanId, updated)
      toggledTitle?.let { label ->
        runCatching {
          persistAndDispatch(
            contactId = cleanId,
            messageType = MessageType.THEME_EVENT,
            plainCaption = if (nowDone) "Bucket list done: \"$label\"" else "Bucket list reopened: \"$label\"",
            mediaBlobName = null,
            mediaMimeType = null,
            mediaDurationMs = 0L,
            isViewOnce = false,
            soundEmojiId = null,
            stickerId = null,
            waveformSamples = null
          )
        }
      }
    }

  suspend fun deleteBucketListItem(contactId: String, itemId: String) =
    withContext(Dispatchers.IO) {
      val cleanId = contactId.trim().uppercase()
      val contact = vaultDao.getContactById(cleanId) ?: return@withContext
      val existing = contact.encryptedBucketList?.let {
        cryptoEngine.decryptText(it, aadForBucket(cleanId)).getOrNull()
      }.let(BucketListItem::listFromJson)
      val removed = existing.firstOrNull { it.id == itemId } ?: return@withContext
      val updated = existing.filterNot { it.id == itemId }
      val enc = if (updated.isEmpty()) null else {
        cryptoEngine.encryptText(BucketListItem.listToJson(updated), aadForBucket(cleanId))
      }
      vaultDao.saveEncryptedBucketList(cleanId, enc)
      pushBucketUpdate(cleanId, updated)
      runCatching {
        persistAndDispatch(
          contactId = cleanId,
          messageType = MessageType.THEME_EVENT,
          plainCaption = "Bucket list removed: \"${removed.text}\"",
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null
        )
      }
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

  suspend fun markThreadReadLocally(contactId: String) = withContext(Dispatchers.IO) {
    val cleanId = contactId.trim().uppercase()
    if (cleanId.isBlank()) return@withContext
    val unread = vaultDao.getUnreadIncomingForContact(cleanId)
    vaultDao.markConversationReadLocally(cleanId)
    if (unread.isNotEmpty()) {
      val readIds = unread.map { it.id }.takeLast(120)
      dispatchScope.launch {
        runCatching { sendEncryptedReadAck(cleanId, readIds) }
      }
    }
  }

  suspend fun sendTextMessage(
    contactId: String,
    plainText: String,
    replyToMessageId: String? = null,
    replyPreview: String? = null,
    isSilent: Boolean = false,
    preAssignedId: String? = null,
    preAssignedCreatedAt: Long? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val trimmed = plainText.trim()
      if (trimmed.isEmpty()) return@runCatching
      val cleanContactId = contactId.trim().uppercase()
      persistAndDispatch(
        contactId = cleanContactId,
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
        replyPreview = replyPreview,
        preAssignedId = preAssignedId,
        preAssignedCreatedAt = preAssignedCreatedAt,
        isSilent = isSilent
      )
      vaultDao.saveEncryptedDraft(cleanContactId, null)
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
      val cleanContactId = contactId.trim().uppercase()
      val contact = vaultDao.getContactById(cleanContactId) ?: error("Peer not found")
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
          contactId = cleanContactId,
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
    if (!networkMonitor.isCurrentlyOnline()) return@withContext 0
    val now = System.currentTimeMillis()
    val due = vaultDao.getDueScheduledMessages(now)
    if (due.isEmpty()) return@withContext 0
    var sentCount = 0
    due.forEach { entity ->
      // Skip if deleted locally ("Delete for Me" / "Delete for Everyone") since snapshot was read
      val fresh = vaultDao.getMessageById(entity.id) ?: return@forEach
      if (!fresh.isScheduledPending || fresh.isDeleted) return@forEach
      val msgType = MessageType.fromName(fresh.messageType)
      val plain = decryptMessageBody(fresh)
      val replyPlain = fresh.replyPreviewEncrypted?.let {
        cryptoEngine.decryptText(it, aadForReply(fresh.id)).getOrNull()
      }
      val contact = vaultDao.getContactById(fresh.contactId)
      val cleanContactId = fresh.contactId.trim().uppercase()
      val sentViaP2p = webRtcP2pManager.isChannelResponsive(cleanContactId)
      val deliveredState = if (sentViaP2p || rtdbTransport.isSignedIn || networkMonitor.isCurrentlyOnline()) {
        val isMedia = isStreamableMediaType(msgType, fresh.mediaBlobName)
        val pushed = if (isMedia && sentViaP2p && !webRtcP2pManager.isRecentlyResumed()) {
          streamMediaMessageOverP2p(fresh, startChunkIndex = 0L)
        } else {
          pushMessageEnvelope(
            entity = fresh,
            plainCaption = plain,
            replyPreview = replyPlain,
            ttlSec = contact?.autoDestructSeconds ?: 0L,
            contactId = cleanContactId
          )
        }
        when {
          // Wait for explicit receiver ACK before showing double-check "Delivered"
          pushed.isSuccess -> DeliveryState.SEALED_LOCAL.name
          else -> DeliveryState.QUEUED_OFFLINE.name
        }
      } else {
        DeliveryState.QUEUED_OFFLINE.name
      }
      if (vaultDao.getMessageById(fresh.id) != null) {
        vaultDao.markScheduledSent(fresh.id, now, deliveredState)
        if (deliveredState == DeliveryState.QUEUED_OFFLINE.name) {
          vaultDao.insertMessage(
            fresh.copy(
              isScheduledPending = false,
              createdAt = now,
              deliveryState = DeliveryState.QUEUED_OFFLINE.name,
              isQueuedOffline = true
            )
          )
        } else {
          sentCount++
        }
      } else {
        vaultDao.deleteRelayBlob(fresh.id)
      }
    }
    sentCount
  }

  suspend fun flushOfflineOutbox(): Int = withContext(Dispatchers.IO) {
    if (!networkMonitor.isCurrentlyOnline()) return@withContext 0
    val queued = vaultDao.getUnsentOrQueuedMessages()
    val nowMs = System.currentTimeMillis()
    val recentSealed = vaultDao.getRecentSealedLocalOutgoing(
      sinceMs = nowMs - 30L * 60L * 1000L,
      limit = 20
    ).filter { nowMs - it.createdAt >= 1_800L && (reAckAttempts[it.id] ?: 0) < 2 }
    if (queued.isEmpty() && recentSealed.isEmpty()) return@withContext 0

    // Prioritize non-media relay writes first so slow P2P media never stalls text messages
    val sortedQueued = queued.sortedBy { entity ->
      isStreamableMediaType(MessageType.fromName(entity.messageType), entity.mediaBlobName)
    }

    val flushedCount = coroutineScope {
      sortedQueued.map { entity ->
        async(Dispatchers.IO) {
          outboxSemaphore.withPermit {
            val fresh = vaultDao.getMessageById(entity.id) ?: return@withPermit 0
            val stillNeedsSend = fresh.isQueuedOffline || fresh.deliveryState == DeliveryState.SENDING.name
            if (!stillNeedsSend || fresh.isDeleted) return@withPermit 0
            if (flushSingleQueuedMessage(fresh)) 1 else 0
          }
        }
      }.awaitAll().sum()
    }

    // Best-effort re-dispatch (max 2 attempts) for recent SEALED_LOCAL messages whose ACK was lost;
    // receiver deduplicates and re-emits TYPE_DELIVERY_ACK without creating duplicate bubbles or alerts.
    if (recentSealed.isNotEmpty() && rtdbTransport.isSignedIn) {
      dispatchScope.launch {
        coroutineScope {
          recentSealed.forEach { entity ->
            launch(Dispatchers.IO) {
              outboxSemaphore.withPermit {
                val fresh = vaultDao.getMessageById(entity.id) ?: return@withPermit
                if (fresh.deliveryState != DeliveryState.SEALED_LOCAL.name || fresh.isDeleted) return@withPermit
                val msgType = MessageType.fromName(fresh.messageType)
                if (isStreamableMediaType(msgType, fresh.mediaBlobName)) return@withPermit
                val attempt = (reAckAttempts[fresh.id] ?: 0) + 1
                if (attempt > 2) return@withPermit
                reAckAttempts[fresh.id] = attempt
                flushSingleQueuedMessage(fresh)
              }
            }
          }
        }
      }
    }
    flushedCount
  }

  suspend fun flushOfflineOutboxForPeer(peerVcId: String): Int = withContext(Dispatchers.IO) {
    val cleanPeer = peerVcId.trim().uppercase()
    val queued = vaultDao.getUnsentOrQueuedMessages()
      .filter { it.contactId.equals(cleanPeer, ignoreCase = true) }
      .sortedBy { entity ->
        isStreamableMediaType(MessageType.fromName(entity.messageType), entity.mediaBlobName)
      }
    if (queued.isEmpty()) return@withContext 0
    coroutineScope {
      queued.map { entity ->
        async(Dispatchers.IO) {
          outboxSemaphore.withPermit {
            val fresh = vaultDao.getMessageById(entity.id) ?: return@withPermit 0
            val stillNeedsSend = fresh.isQueuedOffline || fresh.deliveryState == DeliveryState.SENDING.name
            if (!stillNeedsSend || fresh.isDeleted) return@withPermit 0
            if (flushSingleQueuedMessage(fresh)) 1 else 0
          }
        }
      }.awaitAll().sum()
    }
  }

  private suspend fun flushSingleQueuedMessage(fresh: MessageEntity): Boolean {
    val cleanPeer = fresh.contactId.trim().uppercase()
    val msgType = MessageType.fromName(fresh.messageType)
    val isMedia = isStreamableMediaType(msgType, fresh.mediaBlobName)
    val sentViaP2p = webRtcP2pManager.isChannelResponsive(cleanPeer)
    if (isMedia && sentViaP2p && !webRtcP2pManager.isRecentlyResumed()) {
      val res = streamMediaMessageOverP2p(fresh, startChunkIndex = 0L)
      if (res.isSuccess && vaultDao.getMessageById(fresh.id) != null) {
        // Chunked file stays Encrypted (single tick) until receiver returns TYPE_FILE_ACK
        vaultDao.promoteDeliveryStateIfNotDelivered(fresh.id, DeliveryState.SEALED_LOCAL.name)
        return true
      }
    }

    if (networkMonitor.isCurrentlyOnline() && !rtdbTransport.isSignedIn) {
      connectRtdbAndRegister()
    }
    if (!sentViaP2p && !rtdbTransport.isSignedIn) {
      Log.w("VaultRepo", "flushSingleQueuedMessage(${fresh.id}) deferred: offline/not signed in")
      return false
    }

    val plain = decryptMessageBody(fresh)
    val replyPlain = fresh.replyPreviewEncrypted?.let {
      cryptoEngine.decryptText(it, aadForReply(fresh.id)).getOrNull()
    }
    val contact = vaultDao.getContactById(cleanPeer)
    val pushed = pushMessageEnvelope(
      entity = fresh,
      plainCaption = plain,
      replyPreview = replyPlain,
      ttlSec = contact?.autoDestructSeconds ?: 0L,
      contactId = cleanPeer
    )
    if (pushed.isFailure) {
      Log.w("VaultRepo", "flushSingleQueuedMessage(${fresh.id}) failed: ${pushed.exceptionOrNull()?.message}")
      if (isMedia) {
        webRtcP2pManager.connectToPeer(cleanPeer)
      }
      return false
    }
    if (vaultDao.getMessageById(fresh.id) != null) {
      // Never mark Delivered until explicit encrypted ACK arrives, and never downgrade Delivered/Read
      vaultDao.promoteDeliveryStateIfNotDelivered(fresh.id, DeliveryState.SEALED_LOCAL.name)
      return true
    } else {
      vaultDao.deleteRelayBlob(fresh.id)
    }
    return false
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
    val payload = JSONObject()
      .put("messageId", messageId)
      .put("emoji", emoji)
      .put("reactions", serialized ?: "")
      .toString()
    pushControlEvent(
      peerVcId = entity.contactId,
      msgId = UUID.randomUUID().toString(),
      type = FirebaseRtdbTransport.TYPE_REACTION,
      jsonPayload = payload
    )
  }

  suspend fun togglePin(messageId: String) = withContext(Dispatchers.IO) {
    val entity = vaultDao.getMessageById(messageId) ?: return@withContext
    vaultDao.setMessagePinned(messageId, !entity.isPinned)
  }

  suspend fun toggleStar(messageId: String) = withContext(Dispatchers.IO) {
    val entity = vaultDao.getMessageById(messageId) ?: return@withContext
    vaultDao.setMessageStarred(messageId, !entity.isStarred)
  }

  suspend fun editTextMessage(messageId: String, newText: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val clean = newText.trim()
        require(clean.isNotEmpty()) { "Message cannot be empty" }
        val entity = vaultDao.getMessageById(messageId) ?: error("Message not found")
        require(entity.isOutgoing && !entity.isDeleted) { "Only your active messages can be edited" }
        val enc = cryptoEngine.encryptText(clean, aadForMessage(messageId))
        vaultDao.editMessageEncryptedBody(messageId, enc)
      }
    }

  private suspend fun shredIfUnreferenced(blobName: String?) {
    if (blobName.isNullOrBlank()) return
    if (vaultDao.countMessagesReferencingBlob(blobName) == 0) {
      mediaStore.shredBlob(blobName)
    }
  }

  suspend fun deleteMessageForMe(messageId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val entity = vaultDao.getMessageById(messageId) ?: return@runCatching
        val blobName = entity.mediaBlobName
        webRtcP2pManager.cancelTransfer(messageId)
        // Cancel any pending blind relay blob / offline outbox / scheduled dispatch by deleting row + relay blob
        vaultDao.deleteRelayBlob(messageId)
        vaultDao.deleteMessageById(messageId)
        shredIfUnreferenced(blobName)
      }
    }

  suspend fun batchDeleteMessagesForMe(ids: List<String>): Int = withContext(Dispatchers.IO) {
    var removed = 0
    val candidateBlobs = mutableSetOf<String>()
    ids.distinct().forEach { id ->
      val entity = vaultDao.getMessageById(id) ?: return@forEach
      entity.mediaBlobName?.takeIf { it.isNotBlank() }?.let { candidateBlobs.add(it) }
      webRtcP2pManager.cancelTransfer(id)
      vaultDao.deleteRelayBlob(id)
      vaultDao.deleteMessageById(id)
      removed++
    }
    candidateBlobs.forEach { shredIfUnreferenced(it) }
    removed
  }

  suspend fun deleteMessageForEveryone(messageId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val entity = vaultDao.getMessageById(messageId) ?: error("Message not found")
        require(entity.isOutgoing && !entity.isDeleted) { "Only your active messages can be deleted" }
        val blobName = entity.mediaBlobName
        val peerId = entity.contactId
        vaultDao.deleteRelayBlob(messageId)
        val enc = cryptoEngine.encryptText("This message was deleted", aadForMessage(messageId))
        vaultDao.markMessageDeleted(messageId, enc)
        shredIfUnreferenced(blobName)
        pushControlEvent(
          peerVcId = peerId,
          msgId = UUID.randomUUID().toString(),
          type = FirebaseRtdbTransport.TYPE_DELETE_FOR_EVERYONE,
          jsonPayload = JSONObject().put("messageId", messageId).toString()
        )
        Unit
      }
    }

  suspend fun batchDeleteMessages(ids: List<String>): Int = withContext(Dispatchers.IO) {
    var removed = 0
    val candidateBlobs = mutableSetOf<String>()
    val deletedEvents = mutableListOf<Pair<String, String>>()
    ids.distinct().forEach { id ->
      val entity = vaultDao.getMessageById(id) ?: return@forEach
      if (!entity.isOutgoing || entity.isDeleted) return@forEach
      entity.mediaBlobName?.takeIf { it.isNotBlank() }?.let { candidateBlobs.add(it) }
      vaultDao.deleteRelayBlob(id)
      val enc = cryptoEngine.encryptText("This message was deleted", aadForMessage(id))
      vaultDao.markMessageDeleted(id, enc)
      deletedEvents.add(entity.contactId to id)
      removed++
    }
    candidateBlobs.forEach { shredIfUnreferenced(it) }
    deletedEvents.forEach { (peerId, msgId) ->
      pushControlEvent(
        peerVcId = peerId,
        msgId = UUID.randomUUID().toString(),
        type = FirebaseRtdbTransport.TYPE_DELETE_FOR_EVERYONE,
        jsonPayload = JSONObject().put("messageId", msgId).toString()
      )
    }
    removed
  }

  suspend fun batchStarMessages(ids: List<String>, starred: Boolean) = withContext(Dispatchers.IO) {
    ids.forEach { id -> vaultDao.setMessageStarred(id, starred) }
  }

  suspend fun forwardMessagesToContact(
    targetContactId: String,
    messages: List<ChatMessage>
  ): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      var forwarded = 0
      messages.sortedBy { it.createdAt }.forEach { src ->
        if (src.isDeleted || src.type == MessageType.THEME_EVENT) return@forEach
        when (src.type) {
          MessageType.TEXT -> {
            persistAndDispatch(
              contactId = targetContactId,
              messageType = MessageType.TEXT,
              plainCaption = src.decryptedBody,
              mediaBlobName = null,
              mediaMimeType = null,
              mediaDurationMs = 0L,
              isViewOnce = false,
              soundEmojiId = null,
              stickerId = null,
              waveformSamples = null
            )
            forwarded++
          }
          MessageType.STICKER -> {
            if (src.stickerId != null) {
              persistAndDispatch(
                contactId = targetContactId,
                messageType = MessageType.STICKER,
                plainCaption = src.decryptedBody,
                mediaBlobName = null,
                mediaMimeType = null,
                mediaDurationMs = 0L,
                isViewOnce = false,
                soundEmojiId = null,
                stickerId = src.stickerId,
                waveformSamples = null
              )
              forwarded++
            } else if (src.mediaBlobName != null) {
              resendCustomSticker(targetContactId, src).getOrThrow()
              forwarded++
            }
          }
          MessageType.PHOTO, MessageType.VIDEO, MessageType.AUDIO, MessageType.FILE, MessageType.VOICE -> {
            val srcBlob = src.mediaBlobName
            if (srcBlob != null && !src.isViewOnce && !src.isConsumed) {
              val newId = UUID.randomUUID().toString()
              val newBlob = mediaStore.copyAndReencryptBlob(
                srcBlobName = srcBlob,
                srcAssociatedId = aadForMessage(src.id),
                dstAssociatedId = aadForMessage(newId)
              ).getOrNull() ?: return@forEach
              persistAndDispatch(
                contactId = targetContactId,
                messageType = src.type,
                plainCaption = src.decryptedBody,
                mediaBlobName = newBlob,
                mediaMimeType = src.mediaMimeType,
                mediaDurationMs = src.mediaDurationMs,
                isViewOnce = false,
                soundEmojiId = null,
                stickerId = null,
                waveformSamples = src.waveformSamples.takeIf { it.isNotEmpty() }?.joinToString(","),
                preAssignedId = newId
              )
              forwarded++
            }
          }
          else -> {
            persistAndDispatch(
              contactId = targetContactId,
              messageType = src.type,
              plainCaption = src.decryptedBody,
              mediaBlobName = null,
              mediaMimeType = src.mediaMimeType,
              mediaDurationMs = src.mediaDurationMs,
              isViewOnce = false,
              soundEmojiId = src.soundEmojiId,
              stickerId = src.stickerId,
              waveformSamples = null
            )
            forwarded++
          }
        }
      }
      forwarded
    }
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

  suspend fun resendCustomSticker(contactId: String, source: ChatMessage): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val srcBlob = source.mediaBlobName ?: error("Sticker blob missing")
        val bytes = mediaStore.readDecryptedBytes(srcBlob, aadForMessage(source.id)).getOrThrow()
        val messageId = UUID.randomUUID().toString()
        val newBlob = mediaStore.saveEncryptedBytes(bytes, aadForMessage(messageId))
        bytes.fill(0)
        persistAndDispatch(
          contactId = contactId,
          messageType = MessageType.STICKER,
          plainCaption = "Custom encrypted sticker",
          mediaBlobName = newBlob,
          mediaMimeType = source.mediaMimeType ?: "image/png",
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null,
          preAssignedId = messageId
        )
      }
    }

  suspend fun saveChatTheme(
    contactId: String,
    config: ChatThemeConfig,
    shareForBoth: Boolean,
    galleryPhotoUri: Uri? = null
  ): Result<ChatThemeConfig> = withContext(Dispatchers.IO) {
    runCatching {
      val blobName = if (galleryPhotoUri != null) {
        val imported = mediaStore.importAndEncryptUri(galleryPhotoUri, "wallpaper:$contactId").getOrThrow()
        imported.blobName
      } else {
        config.galleryBlobName
      }
      val finalConfig = config.copy(
        galleryBlobName = blobName,
        sharedForBoth = shareForBoth,
        updatedAt = System.currentTimeMillis()
      )
      preferences.saveChatTheme(contactId, finalConfig)
      if (shareForBoth) {
        val summary = "Updated theme · ${finalConfig.wallpaper.label} + ${finalConfig.bubbleStyle.label} (For Both of Us)"
        persistAndDispatch(
          contactId = contactId,
          messageType = MessageType.THEME_EVENT,
          plainCaption = summary,
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null
        )
      }
      finalConfig
    }
  }

  suspend fun saveGlobalChatTheme(
    config: ChatThemeConfig,
    galleryPhotoUri: Uri? = null
  ): Result<ChatThemeConfig> = withContext(Dispatchers.IO) {
    runCatching {
      val blobName = if (galleryPhotoUri != null) {
        mediaStore.importAndEncryptUri(galleryPhotoUri, "wallpaper:global").getOrThrow().blobName
      } else {
        config.galleryBlobName
      }
      val finalConfig = config.copy(
        galleryBlobName = blobName,
        updatedAt = System.currentTimeMillis()
      )
      preferences.saveGlobalChatTheme(finalConfig)
      finalConfig
    }
  }

  suspend fun loadWallpaperBytes(contactId: String, blobName: String): ByteArray? =
    withContext(Dispatchers.IO) {
      mediaStore.readDecryptedBytes(blobName, "wallpaper:$contactId").getOrNull()
        ?: mediaStore.readDecryptedBytes(blobName, "wallpaper:global").getOrNull()
    }

  suspend fun saveVoluntaryMood(mood: VoluntaryMoodVibe) = withContext(Dispatchers.IO) {
    preferences.saveVoluntaryMood(mood)
  }

  suspend fun sendMastiCard(contactId: String, card: MastiCard): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        persistAndDispatch(
          contactId = contactId,
          messageType = MessageType.MASTI_CARD,
          plainCaption = card.toJson(),
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null
        )
      }
    }

  suspend fun sendRapidFirePoll(contactId: String, poll: RapidFirePoll): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        persistAndDispatch(
          contactId = contactId,
          messageType = MessageType.POLL_CARD,
          plainCaption = poll.copy(myVote = -1, peerVote = -1).toJson(),
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null
        )
      }
    }

  suspend fun voteRapidFirePoll(messageId: String, optionIndex: Int) =
    withContext(Dispatchers.IO) {
      val entity = vaultDao.getMessageById(messageId) ?: return@withContext
      val current = RapidFirePoll.fromJson(decryptMessageBody(entity)) ?: return@withContext
      val vote = optionIndex.coerceIn(0, 1)
      val updated = current.copy(myVote = vote)
      val enc = cryptoEngine.encryptText(updated.toJson(), aadForMessage(messageId))
      vaultDao.updateMessageEncryptedBody(messageId, enc)
      val payload = JSONObject()
        .put("messageId", messageId)
        .put("vote", vote)
        .toString()
      pushControlEvent(
        peerVcId = entity.contactId,
        msgId = UUID.randomUUID().toString(),
        type = FirebaseRtdbTransport.TYPE_POLL_VOTE,
        jsonPayload = payload
      )
    }

  suspend fun sendSecretNote(contactId: String, secretText: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val clean = secretText.trim()
        require(clean.isNotEmpty()) { "Empty secret note" }
        val payload = SecretNotePayload(secretText = clean, hint = "Tap to reveal secret!", revealed = false)
        persistAndDispatch(
          contactId = contactId,
          messageType = MessageType.SECRET_NOTE,
          plainCaption = payload.toJson(),
          mediaBlobName = null,
          mediaMimeType = null,
          mediaDurationMs = 0L,
          isViewOnce = false,
          soundEmojiId = null,
          stickerId = null,
          waveformSamples = null
        )
      }
    }

  suspend fun revealSecretNote(messageId: String) = withContext(Dispatchers.IO) {
    val entity = vaultDao.getMessageById(messageId) ?: return@withContext
    val current = SecretNotePayload.fromJson(decryptMessageBody(entity)) ?: return@withContext
    if (current.revealed) return@withContext
    val updated = current.copy(revealed = true)
    val enc = cryptoEngine.encryptText(updated.toJson(), aadForMessage(messageId))
    vaultDao.updateMessageEncryptedBody(messageId, enc)
    val payload = JSONObject()
      .put("messageId", messageId)
      .toString()
    pushControlEvent(
      peerVcId = entity.contactId,
      msgId = UUID.randomUUID().toString(),
      type = FirebaseRtdbTransport.TYPE_SECRET_REVEAL,
      jsonPayload = payload
    )
  }

  suspend fun sendMediaAttachment(
    contactId: String,
    uri: Uri,
    isVideo: Boolean,
    isViewOnce: Boolean,
    onStageChanged: ((String) -> Unit)? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val messageId = UUID.randomUUID().toString()
      val prefs = preferences.settingsFlow.first()
      onStageChanged?.invoke("Encrypting...")
      val imported = if (isVideo) {
        mediaStore.importAndEncryptUri(
          uri = uri,
          associatedId = aadForMessage(messageId),
          maxBytes = prefs.maxMediaLimit.bytes,
          minFreeBytes = EncryptedMediaStore.CHAT_MIN_FREE_BYTES
        ).getOrThrow()
      } else {
        mediaStore.importAndCompressImageUri(
          uri = uri,
          associatedId = aadForMessage(messageId),
          sendOriginal = prefs.sendOriginalImages
        ).getOrThrow()
      }
      onStageChanged?.invoke(if (isDirectP2pOpen(contactId)) "Sending..." else "Queued")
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

  suspend fun sendCameraPhoto(
    contactId: String,
    bitmap: android.graphics.Bitmap,
    isViewOnce: Boolean
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val messageId = UUID.randomUUID().toString()
      val imported = mediaStore.saveCompressedBitmap(bitmap, aadForMessage(messageId)).getOrThrow()
      persistAndDispatch(
        contactId = contactId,
        messageType = MessageType.PHOTO,
        plainCaption = if (isViewOnce) "View-once camera photo" else "Encrypted camera photo",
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

  suspend fun sendAudioAttachment(
    contactId: String,
    uri: Uri,
    isViewOnce: Boolean
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val messageId = UUID.randomUUID().toString()
      val prefs = preferences.settingsFlow.first()
      val imported = mediaStore.importAndEncryptUri(
        uri = uri,
        associatedId = aadForMessage(messageId),
        maxBytes = prefs.maxMediaLimit.bytes,
        minFreeBytes = EncryptedMediaStore.CHAT_MIN_FREE_BYTES
      ).getOrThrow()
      val meta = AttachmentFileMeta(
        name = imported.displayName,
        sizeBytes = imported.sizeBytes,
        mimeType = imported.mimeType
      )
      persistAndDispatch(
        contactId = contactId,
        messageType = MessageType.AUDIO,
        plainCaption = meta.toJson(),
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

  suspend fun sendFileAttachment(
    contactId: String,
    uri: Uri
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val messageId = UUID.randomUUID().toString()
      val prefs = preferences.settingsFlow.first()
      val imported = mediaStore.importAndEncryptUri(
        uri = uri,
        associatedId = aadForMessage(messageId),
        maxBytes = prefs.maxMediaLimit.bytes,
        minFreeBytes = EncryptedMediaStore.CHAT_MIN_FREE_BYTES
      ).getOrThrow()
      val meta = AttachmentFileMeta(
        name = imported.displayName,
        sizeBytes = imported.sizeBytes,
        mimeType = imported.mimeType
      )
      persistAndDispatch(
        contactId = contactId,
        messageType = MessageType.FILE,
        plainCaption = meta.toJson(),
        mediaBlobName = imported.blobName,
        mediaMimeType = imported.mimeType,
        mediaDurationMs = 0L,
        isViewOnce = false,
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
    isViewOnce: Boolean,
    voicePreset: VoiceChangerPreset = VoiceChangerPreset.NORMAL
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val messageId = UUID.randomUUID().toString()
      val blobName = mediaStore.saveEncryptedBytes(audioBytes, aadForMessage(messageId))
      audioBytes.fill(0)
      val packedWaveform = VoiceChangerPreset.packWaveform(waveform, voicePreset)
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
    preAssignedId: String? = null,
    preAssignedCreatedAt: Long? = null,
    isSilent: Boolean = false
  ) {
    val cleanContactId = contactId.trim().uppercase()
    val contact = vaultDao.getContactById(cleanContactId) ?: error("Peer not found")
    val messageId = preAssignedId ?: UUID.randomUUID().toString()
    val lastMaxTs = vaultDao.getMaxCreatedAtForContact(cleanContactId) ?: 0L
    // Keep preAssignedCreatedAt exact when provided so optimistic -> Room transition never jumps/re-sorts
    val now = preAssignedCreatedAt ?: maxOf(System.currentTimeMillis(), lastMaxTs + 1L)
    val expiresAt = if (contact.autoDestructSeconds > 0L) {
      now + contact.autoDestructSeconds * 1000L
    } else null
    val preferredTransport = TransportMode.fromName(contact.transportPreference)
    val ciphertext = cryptoEngine.encryptText(plainCaption, aadForMessage(messageId))
    val encReply = replyPreview?.take(80)?.let {
      cryptoEngine.encryptText(it, aadForReply(messageId))
    }

    val isMedia = isStreamableMediaType(messageType, mediaBlobName)
    val isP2pResponsive = webRtcP2pManager.isChannelResponsive(cleanContactId)
    val isOnline = networkMonitor.isCurrentlyOnline()
    val effectiveMode = if (isP2pResponsive && !webRtcP2pManager.isRecentlyResumed()) {
      TransportMode.DIRECT_P2P
    } else {
      preferredTransport
    }
    val canTryInlineRtdb = isMedia && isOnline &&
      mediaBlobName != null &&
      mediaStore.blobSizeBytes(mediaBlobName) <= FirebaseRtdbTransport.MAX_INLINE_MEDIA_BYTES + 2048L
    val initialQueued = when {
      isMedia && !isP2pResponsive && !canTryInlineRtdb -> true
      !isOnline && !isP2pResponsive -> true
      else -> false
    }

    // Fast local commit: insert immediately as SENDING (clock icon) so the bubble renders at 0ms,
    // then promote to SEALED_LOCAL (single grey tick) once RTDB upload or P2P dispatch confirms.
    val initialDeliveryState = if (initialQueued) {
      DeliveryState.QUEUED_OFFLINE.name
    } else {
      DeliveryState.SENDING.name
    }

    val entity = MessageEntity(
      id = messageId,
      contactId = cleanContactId,
      isOutgoing = true,
      messageType = messageType.name,
      encryptedBody = ciphertext,
      mediaBlobName = mediaBlobName,
      mediaMimeType = mediaMimeType,
      mediaDurationMs = mediaDurationMs,
      deliveryState = initialDeliveryState,
      transportMode = effectiveMode.name,
      createdAt = now,
      expiresAt = expiresAt,
      isUnreadLocal = false,
      isViewOnce = isViewOnce,
      isConsumed = false,
      soundEmojiId = soundEmojiId,
      stickerId = stickerId,
      waveformSamples = waveformSamples,
      replyToMessageId = replyToMessageId,
      replyPreviewEncrypted = encReply,
      isQueuedOffline = initialQueued,
      isSilent = isSilent
    )
    vaultDao.insertMessage(entity)

    // Launch real encrypted RTDB / P2P dispatch concurrently on Dispatchers.IO without blocking caller
    val ttlSec = contact.autoDestructSeconds
    dispatchScope.launch {
      if (networkMonitor.isCurrentlyOnline() && !rtdbTransport.isSignedIn) {
        connectRtdbAndRegister()
      }
      val onlineNow = networkMonitor.isCurrentlyOnline()
      val p2pNow = webRtcP2pManager.isChannelResponsive(cleanContactId)

      if (isMedia) {
        if (canTryInlineRtdb && onlineNow && rtdbTransport.isSignedIn) {
          val pushed = pushMessageEnvelope(
            entity = entity,
            plainCaption = plainCaption,
            replyPreview = replyPreview,
            ttlSec = ttlSec,
            contactId = cleanContactId
          )
          if (pushed.isSuccess) {
            vaultDao.promoteDeliveryStateIfNotDelivered(messageId, DeliveryState.SEALED_LOCAL.name)
            return@launch
          }
          Log.w("VaultRepo", "Inline RTDB media send failed for $messageId: ${pushed.exceptionOrNull()?.message}")
        }
        if (p2pNow) {
          val streamed = streamMediaMessageOverP2p(entity, startChunkIndex = 0L)
          if (streamed.isSuccess) {
            vaultDao.promoteDeliveryStateIfNotDelivered(messageId, DeliveryState.SEALED_LOCAL.name)
          } else {
            vaultDao.markQueuedIfNotDelivered(messageId)
          }
        } else {
          vaultDao.markQueuedIfNotDelivered(messageId)
          if (onlineNow && rtdbTransport.isSignedIn) {
            webRtcP2pManager.connectToPeer(cleanContactId)
          }
        }
        return@launch
      }

      if (!onlineNow && !p2pNow) {
        vaultDao.markQueuedIfNotDelivered(messageId)
        return@launch
      }

      val canRelayNow = onlineNow && rtdbTransport.isSignedIn
      if (canRelayNow || p2pNow) {
        val pushed = pushMessageEnvelope(
          entity = entity,
          plainCaption = plainCaption,
          replyPreview = replyPreview,
          ttlSec = ttlSec,
          contactId = cleanContactId
        )
        if (pushed.isSuccess) {
          vaultDao.promoteDeliveryStateIfNotDelivered(messageId, DeliveryState.SEALED_LOCAL.name)
        } else {
          Log.w("VaultRepo", "RTDB/P2P dispatch failed for $messageId: ${pushed.exceptionOrNull()?.message}")
          vaultDao.markQueuedIfNotDelivered(messageId)
        }
      } else {
        vaultDao.markQueuedIfNotDelivered(messageId)
      }
    }
  }

  private fun isStreamableMediaType(messageType: MessageType, mediaBlobName: String?): Boolean {
    if (mediaBlobName.isNullOrBlank()) return false
    return messageType in setOf(
      MessageType.PHOTO,
      MessageType.VIDEO,
      MessageType.AUDIO,
      MessageType.FILE,
      MessageType.VOICE,
      MessageType.STICKER
    )
  }

  suspend fun streamMediaMessageOverP2p(
    entity: MessageEntity,
    startChunkIndex: Long = 0L
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val blobName = entity.mediaBlobName
      ?: return@withContext Result.failure(IllegalStateException("Missing media blob"))
    val tempOut = File(
      // Store short-lived plaintext strictly inside app cacheDir and shred in finally
      cacheDir,
      "p2p_out_${entity.id}.tmp"
    )
    try {
      val plainSize = mediaStore.decryptBlobToFile(
        blobName = blobName,
        associatedId = aadForMessage(entity.id),
        destFile = tempOut
      ).getOrThrow()
      val msgType = MessageType.fromName(entity.messageType)
      val body = decryptMessageBody(entity)
      val displayName = when (msgType) {
        MessageType.AUDIO, MessageType.FILE ->
          AttachmentFileMeta.fromJsonOrFallback(body, entity.mediaMimeType).name
        MessageType.PHOTO -> "encrypted_photo.jpg"
        MessageType.VIDEO -> "encrypted_video.mp4"
        MessageType.VOICE -> "voice_note.m4a"
        MessageType.STICKER -> "sticker.png"
        else -> "attachment.bin"
      }
      val totalChunks = ((plainSize + WebRtcP2pManager.CHUNK_BYTES - 1) / WebRtcP2pManager.CHUNK_BYTES)
        .coerceAtLeast(1L)
      val contact = vaultDao.getContactById(entity.contactId)
      val meta = P2pIncomingFileMeta(
        msgId = entity.id,
        fileName = displayName,
        mimeType = entity.mediaMimeType ?: "application/octet-stream",
        messageType = msgType.name,
        totalBytes = plainSize,
        totalChunks = totalChunks,
        isViewOnce = entity.isViewOnce,
        durationMs = entity.mediaDurationMs,
        waveform = entity.waveformSamples,
        ttlSec = contact?.autoDestructSeconds ?: 0L,
        silent = entity.isSilent,
        createdAt = entity.createdAt
      )
      webRtcP2pManager.sendFileStream(
        peerVaultId = entity.contactId,
        meta = meta,
        plainTempFile = tempOut,
        startChunkIndex = startChunkIndex
      )
    } finally {
      if (tempOut.exists()) {
        runCatching {
          val len = tempOut.length().coerceAtMost(128 * 1024).toInt()
          if (len > 0) {
            tempOut.outputStream().use { it.write(ByteArray(len)) }
          }
        }
        tempOut.delete()
      }
    }
  }

  suspend fun handleP2pResumeRequest(peerVcId: String, msgId: String, nextChunkIndex: Long) =
    withContext(Dispatchers.IO) {
      val fresh = vaultDao.getMessageById(msgId) ?: return@withContext
      if (fresh.isDeleted || fresh.contactId != peerVcId.trim().uppercase()) return@withContext
      streamMediaMessageOverP2p(fresh, startChunkIndex = nextChunkIndex)
    }

  /**
   * Packs ANY MessageType (TEXT, STICKER, SOUND_EMOJI, MASTI_CARD, POLL_CARD, SECRET_NOTE,
   * THEME_EVENT, and compact VOICE/PHOTO/AUDIO/FILE/VIDEO/custom STICKER <= MAX_INLINE_MEDIA_BYTES)
   * into one complete AES-256-GCM sealed envelope so nothing is dropped or local-only.
   */
  private suspend fun pushMessageEnvelope(
    entity: MessageEntity,
    plainCaption: String,
    replyPreview: String?,
    ttlSec: Long,
    contactId: String
  ): Result<Unit> {
    val msgType = MessageType.fromName(entity.messageType)
    val myId = preferences.ensureVaultIdentity().trim().uppercase()
    val payload = JSONObject()
      .put("id", entity.id)
      .put("senderId", myId)
      .put("timestamp", entity.createdAt)
      .put("type", msgType.name)
      .put("text", plainCaption)
      .put("replyTo", entity.replyToMessageId ?: "")
      .put("replyPreview", replyPreview?.take(80) ?: "")
      .put("silent", entity.isSilent)
      .put("isViewOnce", entity.isViewOnce)
      .put("expiresAt", entity.expiresAt ?: 0L)
      .put("mediaDurationMs", entity.mediaDurationMs)

    if (!entity.mediaMimeType.isNullOrBlank()) {
      payload.put("mediaMimeType", entity.mediaMimeType)
    }
    if (!entity.waveformSamples.isNullOrBlank()) {
      payload.put("waveform", entity.waveformSamples)
    }
    if (!entity.stickerId.isNullOrBlank()) {
      payload.put("stickerId", entity.stickerId)
      VaultStickerCatalog.find(entity.stickerId)?.let { st ->
        payload.put("emoji", st.glyph)
        payload.put("caption", st.label)
        payload.put("style", st.badgeText)
      }
    }
    if (!entity.soundEmojiId.isNullOrBlank()) {
      payload.put("soundId", entity.soundEmojiId)
      SoundEmoji.fromId(entity.soundEmojiId)?.let { se ->
        payload.put("soundName", se.label)
        payload.put("emoji", se.glyph)
      }
    }
    when (msgType) {
      MessageType.MASTI_CARD -> {
        payload.put("cardType", "MASTI_CARD")
        payload.put("payloadJson", plainCaption)
        MastiCard.fromJson(plainCaption)?.let { card ->
          payload.put("title", card.badge)
          payload.put("result", card.text)
        }
      }
      MessageType.POLL_CARD -> {
        payload.put("cardType", "POLL_CARD")
        payload.put("payloadJson", plainCaption)
        RapidFirePoll.fromJson(plainCaption)?.let { poll ->
          payload.put("title", poll.question)
          payload.put("result", "${poll.optionA} vs ${poll.optionB}")
        }
      }
      MessageType.SECRET_NOTE -> {
        payload.put("cardType", "SECRET_NOTE")
        payload.put("payloadJson", plainCaption)
      }
      MessageType.AUDIO, MessageType.FILE -> {
        val meta = AttachmentFileMeta.fromJsonOrFallback(plainCaption, entity.mediaMimeType)
        payload.put("fileName", meta.name)
      }
      else -> Unit
    }

    val blobName = entity.mediaBlobName
    if (!blobName.isNullOrBlank()) {
      val blobSize = mediaStore.blobSizeBytes(blobName)
      if (blobSize > FirebaseRtdbTransport.MAX_INLINE_MEDIA_BYTES + 2048L) {
        return Result.failure(IllegalStateException("Media exceeds inline relay cap; waiting for P2P"))
      }
      val rawBytes = mediaStore.readDecryptedBytes(
        blobName = blobName,
        associatedId = aadForMessage(entity.id),
        maxBytes = FirebaseRtdbTransport.MAX_INLINE_MEDIA_BYTES.toLong()
      ).getOrElse {
        return Result.failure(it)
      }
      try {
        if (rawBytes.size > FirebaseRtdbTransport.MAX_INLINE_MEDIA_BYTES) {
          return Result.failure(IllegalStateException("Media exceeds inline relay cap; waiting for P2P"))
        }
        val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
        payload.put("mediaB64", b64)
      } finally {
        rawBytes.fill(0)
      }
    }

    val envelopeType = if (msgType == MessageType.TEXT) {
      FirebaseRtdbTransport.TYPE_TEXT
    } else {
      FirebaseRtdbTransport.TYPE_MESSAGE
    }
    return pushControlEvent(
      peerVcId = contactId,
      msgId = entity.id,
      type = envelopeType,
      jsonPayload = payload.toString(),
      ttlSec = ttlSec,
      silent = entity.isSilent
    )
  }

  private suspend fun pushBucketUpdate(contactId: String, items: List<BucketListItem>) {
    val payload = JSONObject().put("items", BucketListItem.listToJson(items)).toString()
    pushControlEvent(
      peerVcId = contactId,
      msgId = UUID.randomUUID().toString(),
      type = FirebaseRtdbTransport.TYPE_BUCKET_UPDATE,
      jsonPayload = payload
    )
  }

  private suspend fun pushControlEvent(
    peerVcId: String,
    msgId: String,
    type: String,
    jsonPayload: String,
    ttlSec: Long = 0L,
    silent: Boolean = false
  ): Result<Unit> = runCatching {
    val cleanPeer = peerVcId.trim().uppercase()
    val myId = preferences.ensureVaultIdentity().trim().uppercase()
    val innerJson = JSONObject()
      .put("from", myId)
      .put("msgId", msgId)
      .put("type", type)
      .put("ts", System.currentTimeMillis())
      .put("ttlSec", ttlSec)
      .put("silent", silent)
      .put("body", jsonPayload)

    // Dispatch P2P (only when DataChannel is genuinely OPEN & responsive) and Firebase RTDB relay
    // in parallel on Dispatchers.IO so a slow/closed P2P link never delays RTDB delivery (and vice versa).
    val tryP2p = webRtcP2pManager.isChannelResponsive(cleanPeer)
    val tryRelay = networkMonitor.isCurrentlyOnline()

    val (p2pSucceeded, relaySucceeded) = coroutineScope {
      val p2pDeferred = if (tryP2p) {
        async(Dispatchers.IO) {
          runCatching { webRtcP2pManager.sendEncryptedJson(cleanPeer, innerJson) }
            .getOrDefault(false)
        }
      } else null

      val relayDeferred = if (tryRelay) {
        async(Dispatchers.IO) {
          runCatching {
            if (!rtdbTransport.isSignedIn) {
              connectRtdbAndRegister()
            }
            if (!rtdbTransport.isSignedIn || !networkMonitor.isCurrentlyOnline()) {
              Log.w("VaultRepo", "pushControlEvent($type/$msgId) relay unavailable: signedIn=${rtdbTransport.isSignedIn} online=${networkMonitor.isCurrentlyOnline()}")
              return@runCatching false
            }
            val peerPub = resolvePeerPublicKey(cleanPeer)
            if (peerPub == null) {
              Log.w("VaultRepo", "pushControlEvent($type/$msgId) to $cleanPeer: peer public key not found")
              return@runCatching false
            }
            val sealed = ecdhKeyManager.sealEnvelope(cleanPeer, peerPub, innerJson.toString()).getOrNull()
            if (sealed == null) {
              Log.w("VaultRepo", "pushControlEvent($type/$msgId) to $cleanPeer: sealEnvelope returned null")
              return@runCatching false
            }
            if (sealed.length > FirebaseRtdbTransport.MAX_INBOX_PAYLOAD_CHARS) {
              Log.w("VaultRepo", "pushControlEvent($type/$msgId) to $cleanPeer: payload oversize (${sealed.length})")
              return@runCatching false
            }
            val pushed = rtdbTransport.pushSealedInboxEnvelope(
              toVcId = cleanPeer,
              msgId = msgId,
              sealedPayloadB64 = sealed
            )
            if (pushed.isSuccess) {
              true
            } else {
              Log.e("VaultRepo", "pushControlEvent($type/$msgId) RTDB write failed: ${pushed.exceptionOrNull()?.message}")
              false
            }
          }.getOrDefault(false)
        }
      } else null

      val p2pOk = p2pDeferred?.await() ?: false
      val relayOk = relayDeferred?.await() ?: false
      p2pOk to relayOk
    }

    if (relaySucceeded || p2pSucceeded) {
      return@runCatching
    }

    error("Offline or relay unavailable")
  }

  private suspend fun sendEncryptedDeliveryAck(
    peerVcId: String,
    ackedMessageId: String,
    preferredTransport: TransportMode
  ) {
    val cleanPeer = peerVcId.trim().uppercase()
    if (cleanPeer.isBlank() || ackedMessageId.isBlank()) return
    val myId = preferences.ensureVaultIdentity().trim().uppercase()
    if (cleanPeer == myId) return
    val isP2pOpen = webRtcP2pManager.isChannelResponsive(cleanPeer)
    val effectiveTransport = if (isP2pOpen) TransportMode.DIRECT_P2P else preferredTransport
    val ackBody = JSONObject()
      .put("messageId", ackedMessageId)
      .put("transport", effectiveTransport.name)
      .toString()
    // Dispatch encrypted delivery ACK over BOTH P2P and Firebase RTDB relay in parallel on Dispatchers.IO
    // so sender sees double-grey tick immediately regardless of which route arrives first.
    dispatchScope.launch {
      val retryDelays = longArrayOf(0L, 450L, 1_400L)
      for (waitMs in retryDelays) {
        if (waitMs > 0L) delay(waitMs)
        val res = pushControlEvent(
          peerVcId = cleanPeer,
          msgId = "ack_$ackedMessageId",
          type = FirebaseRtdbTransport.TYPE_DELIVERY_ACK,
          jsonPayload = ackBody,
          ttlSec = 0L,
          silent = true
        )
        if (res.isSuccess) return@launch
        if (waitMs == retryDelays.last()) {
          Log.w("VaultRepo", "Encrypted delivery ACK failed for $ackedMessageId -> $cleanPeer: ${res.exceptionOrNull()?.message}")
        }
      }
    }
  }

  private suspend fun sendEncryptedReadAck(
    peerVcId: String,
    readMessageIds: List<String>
  ) {
    val cleanPeer = peerVcId.trim().uppercase()
    if (cleanPeer.isBlank() || readMessageIds.isEmpty()) return
    val myId = preferences.ensureVaultIdentity().trim().uppercase()
    if (cleanPeer == myId) return
    val idsJson = JSONArray()
    readMessageIds.forEach { id -> if (id.isNotBlank()) idsJson.put(id) }
    if (idsJson.length() == 0) return
    val lastId = readMessageIds.last()
    val readAckBody = JSONObject()
      .put("messageIds", idsJson)
      .put("readAt", System.currentTimeMillis())
      .toString()
    val ackMsgId = "read_${lastId}"
    val retryDelays = longArrayOf(0L, 500L, 1_600L)
    for (waitMs in retryDelays) {
      if (waitMs > 0L) delay(waitMs)
      val res = pushControlEvent(
        peerVcId = cleanPeer,
        msgId = ackMsgId,
        type = FirebaseRtdbTransport.TYPE_READ_ACK,
        jsonPayload = readAckBody,
        ttlSec = 0L,
        silent = true
      )
      if (res.isSuccess) return
      if (waitMs == retryDelays.last()) {
        Log.w("VaultRepo", "Encrypted READ_ACK failed for $lastId -> $cleanPeer: ${res.exceptionOrNull()?.message}")
      }
    }
  }

  /**
   * Fast foreground inbox pull invoked while a chat screen is open (~850ms) and immediately
   * after sending a message. Reuses [processIncomingRtdbEnvelope] and [seenEnvelopeIds]
   * so already-cached messages are never decrypted twice.
   */
  suspend fun pollInboxNow(): List<IncomingNotificationEvent> = withContext(Dispatchers.IO) {
    if (!rtdbTransport.isSignedIn || !networkMonitor.isCurrentlyOnline()) return@withContext emptyList()
    val myId = cachedMyVaultId.ifBlank { preferences.ensureVaultIdentity() }.trim().uppercase()
    val pending = rtdbTransport.pollInboxOnce(myId)
    if (pending.isEmpty()) return@withContext emptyList()
    buildList {
      pending.forEach { env ->
        val notif = processIncomingRtdbEnvelope(env)
        if (notif != null) add(notif)
      }
    }
  }

  /**
   * Unseals a sealed-sender v2 RTDB inbox envelope strictly on [Dispatchers.IO], verifies
   * `users/{from}.ownerUid == env.fromUid` to prevent spoofing, stores re-encrypted in Room,
   * and immediately deletes the inbox node from Firebase.
   */
  suspend fun processIncomingRtdbEnvelope(
    env: IncomingRtdbEnvelope
  ): IncomingNotificationEvent? = withContext(Dispatchers.IO) {
    val myId = cachedMyVaultId.ifBlank { preferences.ensureVaultIdentity() }.trim().uppercase()
    cachedMyVaultId = myId
    // Fast-path: skip re-decrypting and re-parsing envelopes already processed/cached locally
    if (seenEnvelopeIds.get(env.msgId) == true) {
      rtdbTransport.removeEnvelope(myId, env.msgId)
      return@withContext null
    }
    val unsealedStr = ecdhKeyManager.unsealEnvelope(myId, env.payload).getOrNull()
    if (unsealedStr.isNullOrBlank()) {
      seenEnvelopeIds.put(env.msgId, true)
      rtdbTransport.removeEnvelope(myId, env.msgId)
      Log.w("VaultRepo", "Could not unseal incoming inbox envelope ${env.msgId} for $myId")
      return@withContext null
    }

    val outer = runCatching { JSONObject(unsealedStr) }.getOrNull() ?: run {
      seenEnvelopeIds.put(env.msgId, true)
      rtdbTransport.removeEnvelope(myId, env.msgId)
      Log.w("VaultRepo", "Invalid outer JSON in inbox envelope ${env.msgId}")
      return@withContext null
    }
    val senderId = outer.optString("from", "").trim().uppercase()
    if (senderId.isBlank() || senderId == myId) {
      seenEnvelopeIds.put(env.msgId, true)
      rtdbTransport.removeEnvelope(myId, env.msgId)
      return@withContext null
    }
    if (!verifySenderOwnerUid(senderId, env.fromUid)) {
      // Do NOT mark seen/delete on transient directory timeout so next poll retries cleanly
      Log.w("VaultRepo", "Rejected inbox envelope ${env.msgId}: ownerUid mismatch or lookup failed for $senderId")
      return@withContext null
    }
    // Verified: mark seen and immediately remove envelope from RTDB so the cloud inbox stays empty
    seenEnvelopeIds.put(env.msgId, true)
    rtdbTransport.removeEnvelope(myId, env.msgId)

    val msgId = outer.optString("msgId", env.msgId).ifBlank { env.msgId }
    val type = outer.optString("type", "")
    val ts = outer.optLong("ts", System.currentTimeMillis())
    val ttlSec = outer.optLong("ttlSec", 0L).coerceAtLeast(0L)
    val silent = outer.optBoolean("silent", false)
    val bodyStr = outer.optString("body", "{}")
    val bodyJson = runCatching { JSONObject(bodyStr) }.getOrNull() ?: run {
      Log.w("VaultRepo", "Invalid body JSON in inbox envelope ${env.msgId}")
      return@withContext null
    }

    applyIncomingInnerPacket(
      senderId = senderId,
      msgId = msgId,
      type = type,
      ts = ts,
      ttlSec = ttlSec,
      silent = silent,
      json = bodyJson,
      transportMode = TransportMode.BLIND_RELAY
    )
  }

  suspend fun processIncomingP2pTextFrame(frame: P2pTextFrame): IncomingNotificationEvent? =
    withContext(Dispatchers.IO) {
      val outer = frame.json
      val senderId = frame.peerVaultId.trim().uppercase()
      val type = outer.optString("type", "")
      if (type == WebRtcP2pManager.TYPE_FILE_ACK) {
        val ackMsgId = outer.optString("msgId", "")
        if (ackMsgId.isNotBlank() && vaultDao.getMessageById(ackMsgId) != null) {
          vaultDao.markOfflineQueuedSent(ackMsgId, DeliveryState.P2P_DELIVERED.name)
        }
        return@withContext null
      }
      val msgId = outer.optString("msgId", UUID.randomUUID().toString())
      val ts = outer.optLong("ts", System.currentTimeMillis())
      val ttlSec = outer.optLong("ttlSec", 0L).coerceAtLeast(0L)
      val silent = outer.optBoolean("silent", false)
      val bodyStr = outer.optString("body", "{}")
      val bodyJson = runCatching { JSONObject(bodyStr) }.getOrNull() ?: return@withContext null

      applyIncomingInnerPacket(
        senderId = senderId,
        msgId = msgId,
        type = type,
        ts = ts,
        ttlSec = ttlSec,
        silent = silent,
        json = bodyJson,
        transportMode = TransportMode.DIRECT_P2P
      )
    }

  suspend fun processIncomingP2pFileComplete(
    complete: P2pIncomingFileComplete
  ): IncomingNotificationEvent? = withContext(Dispatchers.IO) {
    val senderId = complete.peerVaultId.trim().uppercase()
    val meta = complete.meta
    try {
      if (vaultDao.getMessageById(meta.msgId) != null) return@withContext null
      val contact = ensureContactExists(senderId)
      val imported = mediaStore.importAndEncryptFile(
        sourceFile = complete.tempFile,
        associatedId = aadForMessage(meta.msgId),
        mimeType = meta.mimeType,
        displayName = meta.fileName
      ).getOrNull() ?: return@withContext null

      val msgType = runCatching { MessageType.valueOf(meta.messageType) }.getOrDefault(MessageType.FILE)
      val plainCaption = when (msgType) {
        MessageType.AUDIO, MessageType.FILE ->
          AttachmentFileMeta(name = meta.fileName, sizeBytes = imported.sizeBytes, mimeType = meta.mimeType).toJson()
        MessageType.PHOTO -> if (meta.isViewOnce) "View-once photo attachment" else "Encrypted photo attachment"
        MessageType.VIDEO -> if (meta.isViewOnce) "View-once video attachment" else "Encrypted video attachment"
        MessageType.VOICE -> if (meta.isViewOnce) "One-time voice note" else "Encrypted voice note"
        MessageType.STICKER -> "Custom encrypted sticker"
        else -> meta.fileName
      }
      val now = System.currentTimeMillis()
      val lastMaxTs = vaultDao.getMaxCreatedAtForContact(senderId) ?: 0L
      val monotonicFileTs = maxOf(now, lastMaxTs + 1L)
      val effectiveTtl = if (meta.ttlSec > 0L) meta.ttlSec else contact.autoDestructSeconds
      val expiresAt = if (effectiveTtl > 0L) now + effectiveTtl * 1000L else null
      val insertedFile = MessageEntity(
          id = meta.msgId,
          contactId = senderId,
          isOutgoing = false,
          messageType = msgType.name,
          encryptedBody = cryptoEngine.encryptText(plainCaption, aadForMessage(meta.msgId)),
          mediaBlobName = imported.blobName,
          mediaMimeType = imported.mimeType,
          mediaDurationMs = meta.durationMs,
          deliveryState = DeliveryState.P2P_DELIVERED.name,
          transportMode = TransportMode.DIRECT_P2P.name,
          createdAt = monotonicFileTs,
          expiresAt = expiresAt,
          isUnreadLocal = true,
          isViewOnce = meta.isViewOnce,
          isConsumed = false,
          waveformSamples = meta.waveform,
          isSilent = meta.silent
        )
      vaultDao.insertMessage(insertedFile)
      _liveIncomingMessages.tryEmit(decryptMessage(insertedFile).copy(senderId = senderId))
      IncomingNotificationEvent(
        contactId = senderId,
        vibrationPattern = VibrationPattern.fromId(contact.vibrationPattern),
        silent = meta.silent,
        messageId = meta.msgId
      )
    } finally {
      if (complete.tempFile.exists()) {
        runCatching {
          val len = complete.tempFile.length().coerceAtMost(128 * 1024).toInt()
          if (len > 0) {
            complete.tempFile.outputStream().use { it.write(ByteArray(len)) }
          }
        }
        complete.tempFile.delete()
      }
    }
  }

  private suspend fun ensureContactExists(senderId: String): ContactEntity {
    val cleanSenderId = senderId.trim().uppercase()
    vaultDao.getContactById(cleanSenderId)?.let { return it }
    val prefs = preferences.settingsFlow.first()
    val created = ContactEntity(
      vaultId = cleanSenderId,
      encryptedAlias = cryptoEngine.encryptText(cleanSenderId, aadForContact(cleanSenderId)),
      fingerprint = cryptoEngine.computeFingerprint(cleanSenderId),
      autoDestructSeconds = prefs.defaultTimer.seconds,
      transportPreference = prefs.transportMode.name,
      addedAt = System.currentTimeMillis(),
      verified = false,
      isAccepted = false,
      isMutual = false
    )
    vaultDao.upsertContact(created)
    return created
  }

  private suspend fun applyIncomingInnerPacket(
    senderId: String,
    msgId: String,
    type: String,
    ts: Long,
    ttlSec: Long,
    silent: Boolean,
    json: JSONObject,
    transportMode: TransportMode
  ): IncomingNotificationEvent? {
    val cleanSenderId = senderId.trim().uppercase()
    if (cleanSenderId.isBlank()) return null
    val normalizedType = type.trim().lowercase()
    if (normalizedType == FirebaseRtdbTransport.TYPE_DELIVERY_ACK) {
      val ackMsgId = json.optString("messageId", "").ifBlank { json.optString("msgId", "") }
      if (ackMsgId.isNotBlank()) {
        var target = vaultDao.getMessageById(ackMsgId)
        if (target == null) {
          delay(120L)
          target = vaultDao.getMessageById(ackMsgId)
        }
        if (target != null && target.isOutgoing && target.contactId.equals(cleanSenderId, ignoreCase = true)) {
          val deliveredState = if (transportMode == TransportMode.DIRECT_P2P ||
            json.optString("transport", "") == TransportMode.DIRECT_P2P.name
          ) {
            DeliveryState.P2P_DELIVERED.name
          } else {
            DeliveryState.RELAYED_PURGED.name
          }
          vaultDao.markDeliveredIfOutgoing(ackMsgId, deliveredState)
          reAckAttempts.remove(ackMsgId)
        }
      }
      return null
    }
    if (normalizedType == FirebaseRtdbTransport.TYPE_READ_ACK) {
      val readIds = mutableListOf<String>()
      val arr = json.optJSONArray("messageIds")
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val id = arr.optString(i, "").trim()
          if (id.isNotBlank()) readIds.add(id)
        }
      }
      val singleId = json.optString("messageId", "").trim()
      if (singleId.isNotBlank()) readIds.add(singleId)
      if (readIds.isNotEmpty()) {
        val distinctIds = readIds.distinct()
        val updatedCount = vaultDao.markOutgoingReadByIds(cleanSenderId, distinctIds)
        val maxAckedTs = vaultDao.getMaxCreatedAtByIds(cleanSenderId, distinctIds)
        if (maxAckedTs != null) {
          vaultDao.markOutgoingReadUpTo(cleanSenderId, maxAckedTs)
        } else if (updatedCount == 0) {
          // Handle rare race where outgoing row is still committing locally
          delay(120L)
          vaultDao.markOutgoingReadByIds(cleanSenderId, distinctIds)
          vaultDao.getMaxCreatedAtByIds(cleanSenderId, distinctIds)?.let {
            vaultDao.markOutgoingReadUpTo(cleanSenderId, it)
          }
        }
        distinctIds.forEach { reAckAttempts.remove(it) }
      }
      return null
    }

    val contact = ensureContactExists(cleanSenderId)
    var notificationEvent: IncomingNotificationEvent? = null
    val now = System.currentTimeMillis()
    when (normalizedType) {
      FirebaseRtdbTransport.TYPE_TEXT,
      FirebaseRtdbTransport.TYPE_MESSAGE,
      "sticker",
      "sound",
      "sound_emoji",
      "game",
      "dice",
      "masti_card",
      "poll_card",
      "secret_note",
      "theme_event",
      "voice",
      "image",
      "photo",
      "video",
      "audio",
      "file",
      "card" -> {
        val effectiveMsgId = json.optString("id", msgId).ifBlank { msgId }
        val existing = vaultDao.getMessageById(effectiveMsgId)
        if (existing == null) {
          val resolvedMsgType = resolveIncomingMessageType(normalizedType, json.optString("type", ""))
          val rawText = json.optString("text", "")
          val payloadJson = json.optString("payloadJson", "").takeIf { it.isNotBlank() }
          val stickerId = json.optString("stickerId", "").takeIf { it.isNotBlank() }
          val soundId = json.optString("soundId", "").takeIf { it.isNotBlank() }
          val waveform = json.optString("waveform", "").takeIf { it.isNotBlank() }
          val durationMs = json.optLong("mediaDurationMs", 0L).coerceAtLeast(0L)
          val isViewOnce = json.optBoolean("isViewOnce", false)
          val mediaMime = json.optString("mediaMimeType", "").takeIf { it.isNotBlank() }
          val fileName = json.optString("fileName", "").takeIf { it.isNotBlank() }
          val replyTo = json.optString("replyTo", "").takeIf { it.isNotBlank() }
          val replyPreview = json.optString("replyPreview", "").takeIf { it.isNotBlank() }
          val effectiveSilent = json.optBoolean("silent", silent)
          // Monotonic local receive timestamp prevents cross-device clock drift from reordering or jumping live replies
          val lastMaxTs = vaultDao.getMaxCreatedAtForContact(cleanSenderId) ?: 0L
          val incomingTs = maxOf(now, lastMaxTs + 1L)
          val incomingExpiry = json.optLong("expiresAt", 0L)
          val effectiveTtl = if (ttlSec > 0L) ttlSec else contact.autoDestructSeconds
          val expiresAt = when {
            incomingExpiry > now -> incomingExpiry
            effectiveTtl > 0L -> now + effectiveTtl * 1000L
            else -> null
          }

          var savedBlobName: String? = null
          var savedMime: String? = mediaMime
          val mediaB64 = json.optString("mediaB64", "")
          if (mediaB64.isNotBlank()) {
            val decodedBytes = runCatching { Base64.decode(mediaB64, Base64.DEFAULT) }.getOrNull()
            if (decodedBytes != null && decodedBytes.isNotEmpty()) {
              try {
                savedBlobName = runCatching {
                  mediaStore.saveEncryptedBytes(
                    plaintextBytes = decodedBytes,
                    associatedId = aadForMessage(effectiveMsgId),
                    maxBytes = FirebaseRtdbTransport.MAX_INLINE_MEDIA_BYTES.toLong()
                  )
                }.getOrNull()
                if (savedMime == null) {
                  savedMime = when (resolvedMsgType) {
                    MessageType.STICKER -> "image/png"
                    MessageType.VOICE -> "audio/mp4"
                    MessageType.PHOTO -> "image/jpeg"
                    MessageType.VIDEO -> "video/mp4"
                    else -> "application/octet-stream"
                  }
                }
              } finally {
                decodedBytes.fill(0)
              }
            }
          }

          val finalBody = when (resolvedMsgType) {
            MessageType.MASTI_CARD, MessageType.POLL_CARD, MessageType.SECRET_NOTE ->
              payloadJson ?: rawText.ifBlank { json.optString("result", "") }
            MessageType.STICKER -> {
              val st = VaultStickerCatalog.find(stickerId)
              when {
                rawText.isNotBlank() -> rawText
                st != null -> "Sticker: ${st.label}"
                savedBlobName != null -> "Custom encrypted sticker"
                else -> json.optString("caption", "Sticker").ifBlank { "Sticker" }
              }
            }
            MessageType.SOUND_EMOJI -> {
              val se = SoundEmoji.fromId(soundId)
              when {
                rawText.isNotBlank() -> rawText
                se != null -> "${se.glyph} ${se.label}"
                else -> "${json.optString("emoji", "🔊")} ${json.optString("soundName", "Sound")}".trim()
              }
            }
            MessageType.AUDIO, MessageType.FILE -> {
              if (rawText.startsWith("{")) rawText else AttachmentFileMeta(
                name = fileName ?: rawText.ifBlank { "attachment.bin" },
                sizeBytes = savedBlobName?.let { mediaStore.blobSizeBytes(it) } ?: 0L,
                mimeType = savedMime ?: "application/octet-stream"
              ).toJson()
            }
            MessageType.VOICE -> rawText.ifBlank { if (isViewOnce) "One-time voice note" else "Encrypted voice note" }
            MessageType.PHOTO -> rawText.ifBlank { if (isViewOnce) "View-once photo attachment" else "Encrypted photo attachment" }
            MessageType.VIDEO -> rawText.ifBlank { if (isViewOnce) "View-once video attachment" else "Encrypted video attachment" }
            else -> rawText
          }

          val encBody = cryptoEngine.encryptText(finalBody, aadForMessage(effectiveMsgId))
          val encReply = replyPreview?.take(80)?.let {
            cryptoEngine.encryptText(it, aadForReply(effectiveMsgId))
          }
          val inserted = MessageEntity(
            id = effectiveMsgId,
            contactId = cleanSenderId,
            isOutgoing = false,
            messageType = resolvedMsgType.name,
            encryptedBody = encBody,
            mediaBlobName = savedBlobName,
            mediaMimeType = savedMime,
            mediaDurationMs = durationMs,
            deliveryState = if (transportMode == TransportMode.DIRECT_P2P) {
              DeliveryState.P2P_DELIVERED.name
            } else {
              DeliveryState.READ_LOCAL.name
            },
            transportMode = transportMode.name,
            createdAt = incomingTs,
            expiresAt = expiresAt,
            isUnreadLocal = resolvedMsgType != MessageType.THEME_EVENT,
            isViewOnce = isViewOnce,
            isConsumed = false,
            soundEmojiId = soundId,
            stickerId = stickerId,
            waveformSamples = waveform,
            replyToMessageId = replyTo,
            replyPreviewEncrypted = encReply,
            isSilent = effectiveSilent
          )
          vaultDao.insertMessage(inserted)
          // Push directly to live in-chat stream so open chat updates instantaneously even before Room Flow ticks
          _liveIncomingMessages.tryEmit(decryptMessage(inserted).copy(senderId = cleanSenderId))
          if (resolvedMsgType != MessageType.THEME_EVENT) {
            notificationEvent = IncomingNotificationEvent(
              contactId = cleanSenderId,
              vibrationPattern = VibrationPattern.fromId(contact.vibrationPattern),
              silent = effectiveSilent,
              messageId = effectiveMsgId
            )
            // Confirm receipt back to sender with an encrypted delivery ACK
            runCatching { sendEncryptedDeliveryAck(cleanSenderId, effectiveMsgId, transportMode) }
          }
        } else if (!existing.isOutgoing && MessageType.fromName(existing.messageType) != MessageType.THEME_EVENT) {
          // Dual-routed duplicate: re-send ACK defensively without inserting a duplicate bubble
          runCatching { sendEncryptedDeliveryAck(cleanSenderId, effectiveMsgId, transportMode) }
        }
      }

      FirebaseRtdbTransport.TYPE_DELETE_FOR_EVERYONE -> {
        val targetId = json.optString("messageId", "")
        val target = if (targetId.isNotBlank()) vaultDao.getMessageById(targetId) else null
        if (target != null && target.contactId.equals(cleanSenderId, ignoreCase = true)) {
          val blob = target.mediaBlobName
          val enc = cryptoEngine.encryptText("This message was deleted", aadForMessage(targetId))
          vaultDao.markMessageDeleted(targetId, enc)
          shredIfUnreferenced(blob)
        }
      }

      FirebaseRtdbTransport.TYPE_TIMER_UPDATE -> {
        val seconds = json.optLong("seconds", 0L).coerceAtLeast(0L)
        vaultDao.updateContactTimer(cleanSenderId, seconds)
        if (seconds == 0L) {
          vaultDao.clearMessageExpiryForContact(cleanSenderId)
        }
        val timer = AutoDestructTimer.fromSeconds(seconds)
        val summary = if (timer == AutoDestructTimer.OFF) {
          "Peer turned off disappearing messages · keeping messages forever"
        } else {
          "Peer set disappearing timer to ${timer.label}"
        }
        val eventId = "evt_$msgId"
        if (vaultDao.getMessageById(eventId) == null) {
          vaultDao.insertMessage(
            MessageEntity(
              id = eventId,
              contactId = cleanSenderId,
              isOutgoing = false,
              messageType = MessageType.THEME_EVENT.name,
              encryptedBody = cryptoEngine.encryptText(summary, aadForMessage(eventId)),
              mediaBlobName = null,
              mediaMimeType = null,
              mediaDurationMs = 0L,
              deliveryState = DeliveryState.READ_LOCAL.name,
              transportMode = transportMode.name,
              createdAt = now,
              expiresAt = null,
              isUnreadLocal = false
            )
          )
        }
      }

      FirebaseRtdbTransport.TYPE_REACTION -> {
        val targetId = json.optString("messageId", "")
        val serialized = json.optString("reactions", "").takeIf { it.isNotBlank() }
        if (targetId.isNotBlank() && vaultDao.getMessageById(targetId) != null) {
          vaultDao.updateMessageReactions(targetId, serialized)
        }
      }

      FirebaseRtdbTransport.TYPE_POLL_VOTE -> {
        val targetId = json.optString("messageId", "")
        val vote = json.optInt("vote", -1)
        val target = if (targetId.isNotBlank()) vaultDao.getMessageById(targetId) else null
        if (target != null && vote in 0..1) {
          val current = RapidFirePoll.fromJson(decryptMessageBody(target))
          if (current != null) {
            val updated = current.copy(peerVote = vote)
            val enc = cryptoEngine.encryptText(updated.toJson(), aadForMessage(targetId))
            vaultDao.updateMessageEncryptedBody(targetId, enc)
          }
        }
      }

      FirebaseRtdbTransport.TYPE_SECRET_REVEAL -> {
        val targetId = json.optString("messageId", "")
        val target = if (targetId.isNotBlank()) vaultDao.getMessageById(targetId) else null
        if (target != null) {
          val current = SecretNotePayload.fromJson(decryptMessageBody(target))
          if (current != null && !current.revealed) {
            val updated = current.copy(revealed = true)
            val enc = cryptoEngine.encryptText(updated.toJson(), aadForMessage(targetId))
            vaultDao.updateMessageEncryptedBody(targetId, enc)
          }
        }
      }

      FirebaseRtdbTransport.TYPE_BUCKET_UPDATE -> {
        val itemsJson = json.optString("items", "[]")
        val items = BucketListItem.listFromJson(itemsJson)
        val enc = if (items.isEmpty()) null else {
          cryptoEngine.encryptText(BucketListItem.listToJson(items), aadForBucket(cleanSenderId))
        }
        vaultDao.saveEncryptedBucketList(cleanSenderId, enc)
      }
    }
    return notificationEvent
  }

  private fun resolveIncomingMessageType(envelopeType: String, bodyType: String): MessageType {
    val candidate = bodyType.trim().uppercase().ifBlank { envelopeType.trim().uppercase() }
    runCatching { return MessageType.valueOf(candidate) }
    return when (candidate.lowercase()) {
      "sticker" -> MessageType.STICKER
      "sound", "sound_emoji" -> MessageType.SOUND_EMOJI
      "game", "dice", "card", "masti_card" -> MessageType.MASTI_CARD
      "poll", "poll_card" -> MessageType.POLL_CARD
      "secret", "secret_note" -> MessageType.SECRET_NOTE
      "theme_event" -> MessageType.THEME_EVENT
      "voice" -> MessageType.VOICE
      "image", "photo" -> MessageType.PHOTO
      "video" -> MessageType.VIDEO
      "audio" -> MessageType.AUDIO
      "file" -> MessageType.FILE
      else -> MessageType.TEXT
    }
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
    realTimeTransport.publishEncryptedStatus(
      EncryptedStatusEnvelope(
        statusId = statusId,
        authorVaultId = myId,
        wrappedKeyEnvelope = wrappedKey,
        encryptedAlias = encryptedAlias,
        encryptedText = encryptedText,
        accentKey = accentKey,
        privacyMode = privacyMode.id,
        encryptedAudienceIds = encryptedAudience,
        expiresAtMs = expiresAt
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
  suspend fun setDefaultTimer(
    timer: AutoDestructTimer,
    resetExistingChats: Boolean = false
  ): Int = withContext(Dispatchers.IO) {
    preferences.setDefaultTimer(timer)
    if (timer == AutoDestructTimer.OFF && resetExistingChats) {
      val updatedContacts = vaultDao.resetAllContactTimersToOff()
      vaultDao.clearAllMessageExpiries()
      updatedContacts
    } else {
      0
    }
  }
  suspend fun setTransportMode(mode: TransportMode) = preferences.setTransportMode(mode)
  suspend fun setAutoLockOnBackground(enabled: Boolean) = preferences.setAutoLockOnBackground(enabled)
  suspend fun setAutoLockTimeout(timeout: AutoLockTimeout) = preferences.setAutoLockTimeout(timeout)
  suspend fun setBiometricEnabled(enabled: Boolean) = preferences.setBiometricEnabled(enabled)
  suspend fun setSilentSoundEmojis(silent: Boolean) = preferences.setSilentSoundEmojis(silent)
  suspend fun setDataSaverEnabled(enabled: Boolean) = preferences.setDataSaverEnabled(enabled)
  suspend fun setSendOriginalImages(enabled: Boolean) = preferences.setSendOriginalImages(enabled)
  suspend fun setMaxMediaLimit(limit: MediaSizeLimit) = preferences.setMaxMediaLimit(limit)
  suspend fun setAppLockEnabled(enabled: Boolean) = preferences.setAppLockEnabled(enabled)
  suspend fun setShakeToPanicEnabled(enabled: Boolean) = preferences.setShakeToPanicEnabled(enabled)
  suspend fun setShakeSensitivity(sensitivity: ShakeSensitivity) = preferences.setShakeSensitivity(sensitivity)
  suspend fun saveTurnConfig(url: String, username: String, credential: String) {
    preferences.setTurnConfig(url, username, credential)
    webRtcP2pManager.updateTurnConfig(TurnServerConfig(url, username, credential))
  }
  fun availableFreeStorageBytes(): Long = mediaStore.availableStorageBytes()
  suspend fun setThemePreset(preset: VaultThemePreset) = preferences.setThemePreset(preset)
  suspend fun setBubbleAccent(accent: BubbleAccentPreset) = preferences.setBubbleAccent(accent)
  suspend fun setDisguiseMode(mode: AppDisguiseMode) = preferences.setDisguiseMode(mode)
  suspend fun setCalculatorLockEnabled(enabled: Boolean) = preferences.setCalculatorLockEnabled(enabled)
  suspend fun setDecoyPin(pin: String): Boolean = preferences.setDecoyPin(pin)
  suspend fun clearDecoyPin() = preferences.clearDecoyPin()
  suspend fun setPanicWipeEnabled(enabled: Boolean) = preferences.setPanicWipeEnabled(enabled)
  suspend fun setPanicCode(code: String): Boolean = preferences.setPanicCode(code)
  suspend fun clearPanicCode() = preferences.clearPanicCode()
  suspend fun saveStealthNotificationConfig(config: StealthNotificationConfig) =
    preferences.saveStealthNotificationConfig(config)

  suspend fun computeStorageBreakdown(): List<ChatStorageSummary> = withContext(Dispatchers.IO) {
    val allContacts = vaultDao.getAllContactsSnapshot()
    val allMessages = vaultDao.getAllMessagesSnapshot()
    val grouped = allMessages.groupBy { it.contactId }
    allContacts.map { contact ->
      val alias = cryptoEngine.decryptText(contact.encryptedAlias, aadForContact(contact.vaultId))
        .getOrElse { contact.vaultId }
      val msgs = grouped[contact.vaultId].orEmpty()
      var mediaCount = 0
      var mediaBytes = 0L
      var textBytes = 0L
      msgs.forEach { m ->
        textBytes += m.encryptedBody.length.toLong() + (m.replyPreviewEncrypted?.length?.toLong() ?: 0L) + 128L
        val blob = m.mediaBlobName
        if (!blob.isNullOrBlank()) {
          mediaCount++
          mediaBytes += mediaStore.blobSizeBytes(blob)
        }
      }
      ChatStorageSummary(
        contactId = contact.vaultId,
        alias = alias,
        messageCount = msgs.size,
        mediaCount = mediaCount,
        mediaBytes = mediaBytes,
        estimatedTextBytes = textBytes
      )
    }.sortedByDescending { it.totalBytes }
  }

  suspend fun clearChatMediaOnly(contactId: String): Int = withContext(Dispatchers.IO) {
    val mediaMsgs = vaultDao.getMediaMessagesForContact(contactId)
    mediaMsgs.forEach { msg ->
      mediaStore.shredBlob(msg.mediaBlobName)
      val placeholder = cryptoEngine.encryptText("[Media cleared to free space]", aadForMessage(msg.id))
      vaultDao.clearMessageMediaOnly(msg.id, placeholder)
    }
    mediaMsgs.size
  }

  suspend fun exportBackup(targetUri: Uri, password: String): Result<Int> =
    backupManager.exportBackupToUri(targetUri, password)

  suspend fun restoreBackup(sourceUri: Uri, password: String): Result<VaultBackupManager.RestoreStats> =
    backupManager.restoreBackupFromUri(sourceUri, password)

  suspend fun decodeMessageBitmap(
    message: ChatMessage,
    maxPx: Int,
    preferredConfig: android.graphics.Bitmap.Config,
    useDiskCache: Boolean = true
  ): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
    if (message.isConsumed || message.type == MessageType.VIDEO) return@withContext null
    val blob = message.mediaBlobName ?: return@withContext null
    val cacheKey = "msg_${message.id}_$maxPx"
    if (useDiskCache && !message.isViewOnce) {
      mediaStore.getCachedThumbnail(cacheKey, maxPx)?.let { return@withContext it }
    }
    val bmp = mediaStore.decodeDownsampledBitmap(blob, aadForMessage(message.id), maxPx, preferredConfig)
    if (bmp != null && useDiskCache && !message.isViewOnce) {
      mediaStore.putCachedThumbnail(cacheKey, bmp)
    }
    bmp
  }

  suspend fun decryptMessageMediaToTempFile(
    message: ChatMessage,
    onProgress: ((Float) -> Unit)? = null
  ): Result<java.io.File> =
    withContext(Dispatchers.IO) {
      if (message.isConsumed) {
        return@withContext Result.failure(IllegalStateException("Media already shredded"))
      }
      val blob = message.mediaBlobName
        ?: return@withContext Result.failure(IllegalStateException("Encrypted media file missing"))
      val ext = when {
        message.mediaMimeType?.contains("webm", ignoreCase = true) == true -> "webm"
        message.mediaMimeType?.contains("3gp", ignoreCase = true) == true -> "3gp"
        message.mediaMimeType?.contains("mkv", ignoreCase = true) == true -> "mkv"
        message.mediaMimeType?.contains("png", ignoreCase = true) == true -> "png"
        message.mediaMimeType?.contains("webp", ignoreCase = true) == true -> "webp"
        message.type == MessageType.VIDEO -> "mp4"
        message.type == MessageType.PHOTO -> "jpg"
        else -> "bin"
      }
      mediaStore.decryptBlobToTempFile(blob, aadForMessage(message.id), ext, onProgress)
    }

  fun shredTempPreviewFile(file: java.io.File?) {
    mediaStore.shredTempFile(file)
  }

  fun clearEphemeralMediaCaches() {
    decryptedBodyCache.evictAll()
    mediaStore.clearEphemeralCaches()
  }

  suspend fun importPersonalVaultMedia(uri: Uri, isVideo: Boolean): Result<PersonalVaultMedia> =
    personalVaultStore.importMedia(uri, isVideo)
  suspend fun readPersonalVaultMediaBytes(item: PersonalVaultMedia): Result<ByteArray> =
    personalVaultStore.readMediaBytes(item)
  suspend fun decodePersonalVaultBitmap(
    item: PersonalVaultMedia,
    maxPx: Int,
    preferredConfig: android.graphics.Bitmap.Config,
    useThumbnailOnly: Boolean = false
  ): android.graphics.Bitmap? = personalVaultStore.decodeBitmap(item, maxPx, preferredConfig, useThumbnailOnly)
  suspend fun decryptPersonalVaultMediaToTempFile(
    item: PersonalVaultMedia,
    onProgress: ((Float) -> Unit)? = null
  ): Result<java.io.File> =
    personalVaultStore.decryptMediaToTempFile(item, onProgress)
  fun shredPersonalVaultTempFile(file: java.io.File?) = personalVaultStore.shredTempPreviewFile(file)
  suspend fun restorePersonalVaultMediaToGallery(
    item: PersonalVaultMedia,
    onProgress: ((Float) -> Unit)? = null
  ): Result<String> =
    personalVaultStore.restoreMediaToGallery(item, onProgress)
  suspend fun deletePersonalVaultMedia(itemId: String) = personalVaultStore.deleteMedia(itemId)
  suspend fun upsertPersonalVaultNote(existingId: String?, title: String, body: String): PersonalVaultNote =
    personalVaultStore.upsertNote(existingId, title, body)
  suspend fun deletePersonalVaultNote(noteId: String) = personalVaultStore.deleteNote(noteId)
  suspend fun addPersonalVaultBookmark(title: String, rawUrl: String): Result<PersonalVaultBookmark> =
    personalVaultStore.addBookmark(title, rawUrl)
  suspend fun deletePersonalVaultBookmark(bookmarkId: String) = personalVaultStore.deleteBookmark(bookmarkId)

  suspend fun flushRelayQueue() = relayRepository.purgeRelayQueue()

  suspend fun executePanicWipe(isDuressTrigger: Boolean) = withContext(Dispatchers.IO) {
    webRtcP2pManager.resetForWipe()
    peerOwnerUids.clear()
    reAckAttempts.clear()
    decryptedBodyCache.evictAll()
    seenEnvelopeIds.evictAll()
    rtdbTransport.resetForWipe()
    ecdhKeyManager.clearMemoryCache()
    personalVaultStore.shredAll()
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
  fun generateInviteCode(vaultId: String): String = cryptoEngine.generateInviteCode(vaultId)
  fun computeSafetyNumber(localVaultId: String, remoteVaultId: String): String =
    cryptoEngine.computeSafetyNumber(localVaultId, remoteVaultId)
  fun isKeystoreActive(): Boolean = cryptoEngine.isKeyActive()
  fun isValidVaultId(id: String): Boolean = cryptoEngine.isValidVaultId(id)
  fun normalizeVaultId(id: String): String = cryptoEngine.normalizeVaultId(id)

  private fun decryptContact(entity: ContactEntity): VaultContact {
    val alias = cryptoEngine.decryptText(entity.encryptedAlias, aadForContact(entity.vaultId))
      .getOrElse { entity.vaultId }
    val draft = entity.encryptedDraft?.let {
      cryptoEngine.decryptText(it, aadForDraft(entity.vaultId)).getOrDefault("")
    }.orEmpty()
    val bucket = entity.encryptedBucketList?.let {
      cryptoEngine.decryptText(it, aadForBucket(entity.vaultId)).getOrNull()
    }.let(BucketListItem::listFromJson)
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
      isMutual = entity.isMutual,
      vibrationPattern = VibrationPattern.fromId(entity.vibrationPattern),
      bucketList = bucket,
      isPinned = entity.isPinned
    )
  }

  private fun decryptMessageBody(entity: MessageEntity): String {
    val cacheKey = "${entity.id}:${entity.encryptedBody.length}:${entity.encryptedBody.hashCode()}"
    decryptedBodyCache.get(cacheKey)?.let { return it }
    val decrypted = cryptoEngine.decryptText(entity.encryptedBody, aadForMessage(entity.id))
      .getOrElse { "[Decryption key rotated]" }
    decryptedBodyCache.put(cacheKey, decrypted)
    return decrypted
  }

  private fun decryptMessage(entity: MessageEntity): ChatMessage {
    val waveform = VoiceChangerPreset.unpackWaveform(entity.waveformSamples)
    val voicePreset = VoiceChangerPreset.unpackPreset(entity.waveformSamples)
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
      voiceChangerPreset = voicePreset,
      replyToMessageId = entity.replyToMessageId,
      replyPreviewText = replyPreview,
      reactions = reactionList,
      isPinned = entity.isPinned,
      isStarred = entity.isStarred,
      scheduledFor = entity.scheduledFor,
      isScheduledPending = entity.isScheduledPending,
      isEdited = entity.isEdited,
      isDeleted = entity.isDeleted,
      isQueuedOffline = entity.isQueuedOffline,
      isSilent = entity.isSilent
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
  private fun aadForBucket(vaultId: String) = "bucket:$vaultId"
  private fun aadForMessage(messageId: String) = "msg:$messageId"
  private fun aadForReply(messageId: String) = "reply:$messageId"
  private fun aadForStatus(statusId: String) = "status:$statusId"
  private fun aadForStatusAlias(statusId: String) = "status_alias:$statusId"
  private fun aadForStatusKey(statusId: String) = "status_key:$statusId"
  private fun aadForStatusAudience(statusId: String) = "status_audience:$statusId"

  companion object {
    private const val STATUS_TTL_MS = 24L * 3_600_000L
    private const val TEMP_FILE_MAX_AGE_MS = 3_600_000L
  }
}
