package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class AutoDestructTimer(val seconds: Long, val label: String, val shortLabel: String) {
  OFF(0L, "Off · Keep Forever", "Off"),
  THIRTY_SEC(30L, "30 seconds", "30s"),
  FIVE_MIN(300L, "5 minutes", "5m"),
  ONE_HOUR(3600L, "1 hour", "1h"),
  TWENTY_FOUR_HOURS(86400L, "24 hours", "24h"),
  SEVEN_DAYS(604800L, "7 days", "7d");

  companion object {
    val quickChoices: List<AutoDestructTimer> = listOf(OFF, THIRTY_SEC, ONE_HOUR, TWENTY_FOUR_HOURS)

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
  QUEUED_OFFLINE("Queued"),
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
  LAUGH("laugh", "🤣", "Laugh", "emoji_laugh"),
  CLAP("clap", "👏", "Clap", "emoji_clap"),
  DRUMROLL("drumroll", "🥁", "Drumroll", "emoji_drumroll"),
  BOING("boing", "🤪", "Boing", "emoji_boing"),
  SAD_TROMBONE("sad_trombone", "😢", "Sad Trombone", "emoji_sad_trombone"),
  WOW("wow", "😲", "WOW", "emoji_wow");

  companion object {
    fun fromId(id: String?): SoundEmoji? = when (id) {
      "laugh" -> LAUGH
      "clap", "applause", "party_horn" -> CLAP
      "drumroll", "heartbeat" -> DRUMROLL
      "boing", "pop" -> BOING
      "sad_trombone", "whistle" -> SAD_TROMBONE
      "wow", "sparkle", "chime" -> WOW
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

enum class VibrationPattern(
  val id: String,
  val label: String,
  val description: String,
  val timings: LongArray
) {
  DEFAULT("DEFAULT", "Default", "Standard single alert pulse", longArrayOf(0L, 110L)),
  DOUBLE_PULSE("DOUBLE_PULSE", "Double Pulse", "Two crisp quick taps", longArrayOf(0L, 70L, 70L, 70L)),
  HEARTBEAT("HEARTBEAT", "Heartbeat", "Soft lub-dub double beat", longArrayOf(0L, 90L, 80L, 140L, 260L, 90L, 80L, 140L)),
  SOFT_TAP("SOFT_TAP", "Soft Tap", "Ultra-subtle whisper tap", longArrayOf(0L, 38L)),
  SILENT("SILENT", "Silent", "No vibration for this chat", longArrayOf());

  companion object {
    fun fromId(id: String?): VibrationPattern =
      entries.firstOrNull { it.id == id } ?: DEFAULT
  }
}

@Immutable
data class BucketListItem(
  val id: String,
  val text: String,
  val isDone: Boolean = false,
  val createdAt: Long = System.currentTimeMillis()
) {
  companion object {
    fun listToJson(items: List<BucketListItem>): String {
      val arr = org.json.JSONArray()
      items.forEach { item ->
        val obj = org.json.JSONObject()
        obj.put("id", item.id)
        obj.put("text", item.text)
        obj.put("done", item.isDone)
        obj.put("at", item.createdAt)
        arr.put(obj)
      }
      return arr.toString()
    }

    fun listFromJson(raw: String?): List<BucketListItem> {
      if (raw.isNullOrBlank()) return emptyList()
      return runCatching {
        val arr = org.json.JSONArray(raw)
        buildList(arr.length()) {
          for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            add(
              BucketListItem(
                id = obj.optString("id"),
                text = obj.optString("text"),
                isDone = obj.optBoolean("done", false),
                createdAt = obj.optLong("at", 0L)
              )
            )
          }
        }.filter { it.id.isNotBlank() && it.text.isNotBlank() }
      }.getOrDefault(emptyList())
    }
  }
}

@Immutable
data class ChatStorageSummary(
  val contactId: String,
  val alias: String,
  val messageCount: Int,
  val mediaCount: Int,
  val mediaBytes: Long,
  val estimatedTextBytes: Long
) {
  val totalBytes: Long get() = mediaBytes + estimatedTextBytes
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
  val isMutual: Boolean = false,
  val vibrationPattern: VibrationPattern = VibrationPattern.DEFAULT,
  val bucketList: List<BucketListItem> = emptyList(),
  val isPinned: Boolean = false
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

enum class VoiceChangerPreset(
  val id: String,
  val label: String,
  val shortLabel: String,
  val pitch: Float,
  val speed: Float,
  val hasTremor: Boolean,
  val eqBandsDb: IntArray
) {
  NORMAL("normal", "Normal", "Normal", 1.0f, 1.0f, false, intArrayOf(0, 0, 0, 0, 0)),
  GIRL("girl", "Girl (Larki)", "Girl", 1.32f, 1.0f, false, intArrayOf(-6, -2, 2, 5, 4)),
  WOMAN("woman", "Woman", "Woman", 1.18f, 1.0f, false, intArrayOf(-4, -1, 2, 4, 3)),
  OLD_MAN("old_man", "Old Man", "Old Man", 0.82f, 0.94f, true, intArrayOf(4, 3, 1, -3, -5)),
  OLD_WOMAN("old_woman", "Old Woman", "Old Woman", 1.12f, 0.94f, true, intArrayOf(-3, 4, 3, -2, -4)),
  CHIPMUNK("chipmunk", "Funny Chipmunk", "Chipmunk", 1.6f, 1.05f, false, intArrayOf(-8, -3, 2, 6, 5)),
  DEEP_BASS("deep_bass", "Deep Bass", "Bass", 0.7f, 0.96f, false, intArrayOf(8, 5, 0, -2, -3));

  fun next(): VoiceChangerPreset {
    val all = entries
    return all[(ordinal + 1) % all.size]
  }

  companion object {
    private const val PREFIX = "vp:"

    fun fromId(id: String?): VoiceChangerPreset =
      entries.firstOrNull { it.id == id } ?: NORMAL

    fun packWaveform(waveform: List<Float>, preset: VoiceChangerPreset): String {
      val floats = waveform
        .takeLast(28)
        .joinToString(",") { "%.2f".format(it.coerceIn(0.08f, 1.0f)) }
      return if (preset == NORMAL) floats else "$PREFIX${preset.id}|$floats"
    }

    fun unpackPreset(raw: String?): VoiceChangerPreset {
      if (raw.isNullOrBlank() || !raw.startsWith(PREFIX)) return NORMAL
      val barIdx = raw.indexOf('|')
      if (barIdx <= PREFIX.length) return NORMAL
      return fromId(raw.substring(PREFIX.length, barIdx))
    }

    fun unpackWaveform(raw: String?): List<Float> {
      if (raw.isNullOrBlank()) return emptyList()
      val numericPart = if (raw.startsWith(PREFIX)) {
        raw.substringAfter('|', missingDelimiterValue = "")
      } else raw
      return numericPart
        .split(",")
        .mapNotNull { it.trim().toFloatOrNull() }
    }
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
  val voiceChangerPreset: VoiceChangerPreset = VoiceChangerPreset.NORMAL,
  val replyToMessageId: String? = null,
  val replyPreviewText: String? = null,
  val reactions: List<String> = emptyList(),
  val isPinned: Boolean = false,
  val isStarred: Boolean = false,
  val scheduledFor: Long? = null,
  val isScheduledPending: Boolean = false,
  val isEdited: Boolean = false,
  val isDeleted: Boolean = false,
  val isQueuedOffline: Boolean = false,
  val isSilent: Boolean = false,
  val senderId: String = "",
  val sequence: Long = 0L
)

@Immutable
data class PendingMediaUpload(
  val id: String,
  val contactId: String,
  val isVideo: Boolean,
  val isViewOnce: Boolean,
  val previewBitmap: android.graphics.Bitmap? = null,
  val statusLabel: String = "Encrypting...",
  val createdAt: Long = System.currentTimeMillis()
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
