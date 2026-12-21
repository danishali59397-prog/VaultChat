package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class AutoDestructTimer(val seconds: Long, val label: String, val shortLabel: String) {
  OFF(0L, "Off", "Off"),
  FIVE_MIN(300L, "5 minutes", "5m"),
  ONE_HOUR(3600L, "1 hour", "1h"),
  TWENTY_FOUR_HOURS(86400L, "24 hours", "24h"),
  SEVEN_DAYS(604800L, "7 days", "7d");

  companion object {
    fun fromSeconds(seconds: Long): AutoDestructTimer =
      entries.firstOrNull { it.seconds == seconds }
        ?: if (seconds == 60L) FIVE_MIN else OFF
  }
}

enum class AutoLockTimeout(val millis: Long, val label: String, val shortLabel: String) {
  IMMEDIATE(0L, "Immediate", "Now"),
  THIRTY_SEC(30_000L, "30 seconds", "30s"),
  ONE_MIN(60_000L, "1 minute", "1m"),
  FIVE_MIN(300_000L, "5 minutes", "5m");

  companion object {
    fun fromMillis(millis: Long): AutoLockTimeout =
      entries.firstOrNull { it.millis == millis } ?: IMMEDIATE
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
  AUDIO,
  FILE,
  VOICE,
  SOUND_EMOJI,
  STICKER,
  MASTI_CARD,
  POLL_CARD,
  SECRET_NOTE,
  THEME_EVENT;

  companion object {
    fun fromName(name: String): MessageType =
      entries.firstOrNull { it.name == name } ?: TEXT
  }
}

enum class DeliveryState(val label: String) {
  SENDING("Sending…"),
  SEALED_LOCAL("Encrypted"),
  RELAYED_PURGED("Delivered"),
  P2P_DELIVERED("Delivered"),
  READ_LOCAL("Read");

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
  CHIME("chime", "🔔", "Chime", "emoji_chime"),
  CLAP("clap", "👏", "Clap", "emoji_clap"),
  HEARTBEAT("heartbeat", "💓", "Heartbeat", "emoji_heartbeat"),
  WHISTLE("whistle", "😗", "Whistle", "emoji_whistle"),
  SPARKLE("sparkle", "✨", "Sparkle", "emoji_sparkle"),
  APPLAUSE("applause", "🎉", "Applause", "emoji_applause");

  companion object {
    fun fromId(id: String?): SoundEmoji? = when (id) {
      "party_horn" -> APPLAUSE
      "sad_trombone" -> WHISTLE
      else -> entries.firstOrNull { it.id == id }
    }
  }
}

object ReactionCatalog {
  val quickReactions: List<String> = listOf("👍", "❤️", "🔥", "😂", "🛡️", "👀")
}

enum class StickerPack(val id: String, val title: String) {
  FUNNY("funny", "Funny"),
  SERIOUS("mood", "Mood"),
  CUTE("cute", "Cute"),
  CUSTOM("custom", "Mine")
}

@Immutable
data class BuiltInSticker(
  val id: String,
  val pack: StickerPack,
  val label: String,
  val glyph: String = "",
  val badgeText: String = ""
)

object VaultStickerCatalog {
  val all: List<BuiltInSticker> = listOf(
    // Funny / Desi Humor
    BuiltInSticker("fun_chai", StickerPack.FUNNY, "Chai First", "☕", "PEHLE CHAI"),
    BuiltInSticker("fun_dramay", StickerPack.FUNNY, "Full Drama", "🎭", "FULL DRAMA"),
    BuiltInSticker("fun_bas_kar", StickerPack.FUNNY, "Bas Kar Yaar", "🤣", "BAS KAR YAAR"),
    BuiltInSticker("fun_jugaad", StickerPack.FUNNY, "Pro Jugaad", "🛠️", "100% JUGAAD"),
    BuiltInSticker("fun_seen", StickerPack.FUNNY, "No Seen", "👀", "SHAKK NA KAR"),
    BuiltInSticker("fun_paisay", StickerPack.FUNNY, "Broke Vibe", "🫠", "AAJ BROKE"),

    // Serious / Mood
    BuiltInSticker("mood_calm", StickerPack.SERIOUS, "Calm Mode", "🧘", "SUKOON"),
    BuiltInSticker("mood_think", StickerPack.SERIOUS, "Thinking", "🤔", "SOCH RAHA"),
    BuiltInSticker("mood_respect", StickerPack.SERIOUS, "Respect", "🫡", "RESPECT"),
    BuiltInSticker("mood_sorry", StickerPack.SERIOUS, "Sorry", "🙏", "MAFF KAR DO"),
    BuiltInSticker("mood_angry", StickerPack.SERIOUS, "Gussa", "😤", "GUSSA HU"),
    BuiltInSticker("mood_dramatic", StickerPack.SERIOUS, "Dramatic", "⚡", "SERIOUS"),

    // Cute / Romance
    BuiltInSticker("cute_miss", StickerPack.CUTE, "Miss You", "🥺", "MISS U"),
    BuiltInSticker("cute_heart", StickerPack.CUTE, "Dil Se", "💖", "DIL SE"),
    BuiltInSticker("cute_hug", StickerPack.CUTE, "Warm Hug", "🫂", "JAADU HUG"),
    BuiltInSticker("cute_blush", StickerPack.CUTE, "Blush", "😊", "SHARMA GAYA"),
    BuiltInSticker("cute_star", StickerPack.CUTE, "Mera Star", "✨", "SPECIAL"),
    BuiltInSticker("cute_goodnight", StickerPack.CUTE, "Sweet Dreams", "🌙", "SHAB BAKHAIR"),

    // Keep legacy built-in IDs discoverable so existing saved threads render seamlessly
    BuiltInSticker("glyph_shield", StickerPack.SERIOUS, "Ghost Shield"),
    BuiltInSticker("glyph_lock", StickerPack.SERIOUS, "Vault Sealed"),
    BuiltInSticker("glyph_eye", StickerPack.SERIOUS, "Zero Trace"),
    BuiltInSticker("glyph_key", StickerPack.SERIOUS, "Key Verified"),
    BuiltInSticker("glyph_burn", StickerPack.FUNNY, "Burn Mode"),
    BuiltInSticker("glyph_node", StickerPack.SERIOUS, "P2P Direct"),
    BuiltInSticker("pulse_radar", StickerPack.SERIOUS, "Clear Channel"),
    BuiltInSticker("pulse_bolt", StickerPack.FUNNY, "Fast Burst"),
    BuiltInSticker("pulse_orb", StickerPack.CUTE, "Stealth Orb"),
    BuiltInSticker("pulse_hex", StickerPack.SERIOUS, "Cipher Hex"),
    BuiltInSticker("pulse_wave", StickerPack.CUTE, "Signal Safe"),
    BuiltInSticker("pulse_star", StickerPack.CUTE, "Vault Prime")
  )

  fun byPack(pack: StickerPack): List<BuiltInSticker> = when (pack) {
    StickerPack.CUSTOM -> emptyList()
    else -> all.filter { it.pack == pack && it.glyph.isNotEmpty() }
  }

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
  val isScheduledPending: Boolean = false,
  val isEdited: Boolean = false,
  val isDeleted: Boolean = false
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
