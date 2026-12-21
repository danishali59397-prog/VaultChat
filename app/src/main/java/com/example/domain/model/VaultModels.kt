package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class AutoDestructTimer(val seconds: Long, val label: String, val shortLabel: String) {
  OFF(0L, "Off", "Off"),
  ONE_MIN(60L, "1 minute", "1m"),
  ONE_HOUR(3600L, "1 hour", "1h"),
  TWENTY_FOUR_HOURS(86400L, "24 hours", "24h");

  companion object {
    fun fromSeconds(seconds: Long): AutoDestructTimer =
      entries.firstOrNull { it.seconds == seconds } ?: OFF
  }
}

enum class TransportMode(val label: String, val badge: String) {
  DIRECT_P2P("Direct P2P", "P2P"),
  BLIND_RELAY("Blind Relay", "RELAY");

  companion object {
    fun fromName(name: String): TransportMode =
      entries.firstOrNull { it.name == name } ?: DIRECT_P2P
  }
}

enum class MessageType {
  TEXT,
  PHOTO,
  VIDEO,
  VOICE,
  SOUND_EMOJI,
  STICKER;

  companion object {
    fun fromName(name: String): MessageType =
      entries.firstOrNull { it.name == name } ?: TEXT
  }
}

enum class DeliveryState(val label: String) {
  SEALED_LOCAL("Sealed locally"),
  RELAYED_PURGED("Relayed · blob purged"),
  P2P_DELIVERED("P2P delivered");

  companion object {
    fun fromName(name: String): DeliveryState =
      entries.firstOrNull { it.name == name } ?: SEALED_LOCAL
  }
}

enum class VoiceSpeed(val factor: Float, val label: String) {
  X1(1.0f, "1x"),
  X1_5(1.5f, "1.5x"),
  X2(2.0f, "2x");

  fun next(): VoiceSpeed = when (this) {
    X1 -> X1_5
    X1_5 -> X2
    X2 -> X1
  }
}

enum class SoundEmoji(
  val id: String,
  val glyph: String,
  val label: String,
  val rawResName: String
) {
  POP("pop", "🫧", "Pop", "emoji_pop"),
  LAUGH("laugh", "😂", "Laugh", "emoji_laugh"),
  APPLAUSE("applause", "👏", "Applause", "emoji_applause"),
  HEARTBEAT("heartbeat", "💓", "Heartbeat", "emoji_heartbeat"),
  SAD_TROMBONE("sad_trombone", "🎺", "Trombone", "emoji_sad_trombone"),
  PARTY_HORN("party_horn", "🎉", "Party", "emoji_party_horn");

  companion object {
    fun fromId(id: String?): SoundEmoji? = entries.firstOrNull { it.id == id }
  }
}

object ReactionCatalog {
  val quickReactions: List<String> = listOf("👍", "❤️", "🔥", "😂", "🛡️", "👀")
}

enum class StickerPack(val id: String, val title: String) {
  CIPHER_GLYPHS("cipher", "Cipher Glyphs"),
  NEON_PULSE("pulse", "Neon Pulse")
}

@Immutable
data class BuiltInSticker(
  val id: String,
  val pack: StickerPack,
  val label: String
)

object VaultStickerCatalog {
  val all: List<BuiltInSticker> = listOf(
    BuiltInSticker("glyph_shield", StickerPack.CIPHER_GLYPHS, "Ghost Shield"),
    BuiltInSticker("glyph_lock", StickerPack.CIPHER_GLYPHS, "Vault Sealed"),
    BuiltInSticker("glyph_eye", StickerPack.CIPHER_GLYPHS, "Zero Trace"),
    BuiltInSticker("glyph_key", StickerPack.CIPHER_GLYPHS, "Key Verified"),
    BuiltInSticker("glyph_burn", StickerPack.CIPHER_GLYPHS, "Burn Mode"),
    BuiltInSticker("glyph_node", StickerPack.CIPHER_GLYPHS, "P2P Direct"),
    BuiltInSticker("pulse_radar", StickerPack.NEON_PULSE, "Clear Channel"),
    BuiltInSticker("pulse_bolt", StickerPack.NEON_PULSE, "Fast Burst"),
    BuiltInSticker("pulse_orb", StickerPack.NEON_PULSE, "Stealth Orb"),
    BuiltInSticker("pulse_hex", StickerPack.NEON_PULSE, "Cipher Hex"),
    BuiltInSticker("pulse_wave", StickerPack.NEON_PULSE, "Signal Safe"),
    BuiltInSticker("pulse_star", StickerPack.NEON_PULSE, "Vault Prime")
  )

  fun byPack(pack: StickerPack): List<BuiltInSticker> = all.filter { it.pack == pack }
  fun find(id: String?): BuiltInSticker? = all.firstOrNull { it.id == id }
}

enum class StickerBorderStyle(val label: String) {
  CYAN_GLOW("Cyan Glow"),
  EMERALD_RING("Emerald"),
  OBSIDIAN_EDGE("Obsidian"),
  AMBER_GOLD("Gold Foil")
}

@Immutable
data class VaultContact(
  val vaultId: String,
  val alias: String,
  val fingerprint: String,
  val autoDestruct: AutoDestructTimer,
  val transportPreference: TransportMode,
  val addedAt: Long,
  val verified: Boolean,
  val isHidden: Boolean = false,
  val draftText: String = "",
  val isAccepted: Boolean = false,
  val isMutual: Boolean = false
) {
  val isMutualSavedAndAccepted: Boolean
    get() = isAccepted && isMutual
}

enum class StatusPrivacyMode(
  val id: String,
  val label: String,
  val description: String
) {
  ONLY_MY_CONTACTS("only_contacts", "Only My Contacts", "All mutual saved & accepted contacts"),
  MY_CONTACTS_EXCEPT("except", "My Contacts Except…", "Mutual contacts excluding selected IDs"),
  ONLY_SHARE_WITH("only_share", "Only Share With…", "Strictly selected mutual contacts only");

  companion object {
    fun fromId(id: String?): StatusPrivacyMode =
      entries.firstOrNull { it.id == id } ?: ONLY_MY_CONTACTS
  }
}

@Immutable
data class ChatMessage(
  val id: String,
  val contactId: String,
  val isOutgoing: Boolean,
  val type: MessageType,
  val decryptedBody: String,
  val ciphertextPreview: String,
  val mediaBlobName: String?,
  val mediaMimeType: String?,
  val mediaDurationMs: Long,
  val deliveryState: DeliveryState,
  val transportMode: TransportMode,
  val createdAt: Long,
  val expiresAt: Long?,
  val isViewOnce: Boolean = false,
  val isConsumed: Boolean = false,
  val soundEmojiId: String? = null,
  val stickerId: String? = null,
  val waveformSamples: List<Float> = emptyList(),
  val replyToMessageId: String? = null,
  val replyPreviewText: String? = null,
  val reactions: List<String> = emptyList(),
  val isPinned: Boolean = false,
  val isStarred: Boolean = false,
  val scheduledFor: Long? = null,
  val isScheduledPending: Boolean = false
)

@Immutable
data class ConversationSummary(
  val contact: VaultContact,
  val lastMessageType: MessageType?,
  val lastMessagePreview: String?,
  val lastMessageCipherPreview: String?,
  val lastMessageTimestamp: Long?,
  val unreadCount: Int
)

@Immutable
data class VaultStatusUpdate(
  val id: String,
  val authorVaultId: String,
  val authorAlias: String,
  val text: String,
  val accentKey: String,
  val createdAt: Long,
  val expiresAt: Long,
  val isMine: Boolean,
  val privacyMode: StatusPrivacyMode = StatusPrivacyMode.ONLY_MY_CONTACTS,
  val audienceVaultIds: Set<String> = emptySet(),
  val sharedRecipientCount: Int = 0,
  val usesPerStatusKey: Boolean = false
)
