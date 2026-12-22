package com.example.domain.model

import androidx.compose.runtime.Immutable
import org.json.JSONObject

enum class ChatWallpaperPreset(
  val id: String,
  val label: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val patternType: String
) {
  MOONLIT_NIGHT("moonlit_night", "Moonlit Night Sky", 0xFF060B1E, 0xFF1A2854, "moonlit_night"),
  FLORAL_BOTANICAL("floral_botanical", "Floral Dark Botanical", 0xFF0B1412, 0xFF131D1B, "floral_botanical"),
  RAINY_NEON_CITY("rainy_neon_city", "Rainy Neon City", 0xFF070917, 0xFF1D1536, "rainy_neon_city"),
  CUTE_DOODLE_ART("cute_doodle_art", "Cute Doodle Art", 0xFF141826, 0xFF1C2135, "cute_doodle_art"),
  GALLERY_PHOTO("gallery", "Custom Photo", 0xFF0A0F14, 0xFF0A0F14, "photo");

  companion object {
    fun fromId(id: String?): ChatWallpaperPreset = when (id) {
      "moonlit_night", "aurora_glass", "aurora", "emerald", "obsidian_slate", "default", "carbon", "amoled", "cyber", "sunset_coral", "sunset" -> MOONLIT_NIGHT
      "floral_botanical", "pastel_hearts", "rose" -> FLORAL_BOTANICAL
      "rainy_neon_city", "cyber_neon", "cyber_teal", "teal_dots", "ocean" -> RAINY_NEON_CITY
      "cute_doodle_art", "doodle_emoji", "starlight", "nebula_violet" -> CUTE_DOODLE_ART
      "gallery" -> GALLERY_PHOTO
      else -> MOONLIT_NIGHT
    }
  }
}

enum class ChatBubbleStyle(val id: String, val label: String, val cornerDp: Int) {
  BOLD_CARD("bold_card", "Bold Card", 14),
  FLORAL_ACCENT("floral_accent", "Floral Accent", 18),
  ORGANIC_CLOUD("organic_cloud", "Organic Cloud", 22),
  RIBBON_TAG("ribbon_tag", "Ribbon Tag", 14),
  COMIC_SKETCH("comic_sketch", "Comic Sketch", 10);

  companion object {
    fun fromId(id: String?): ChatBubbleStyle = when (id) {
      "bold_card", "flat" -> BOLD_CARD
      "floral_accent", "gradient_luxe", "classic", "cozy" -> FLORAL_ACCENT
      "organic_cloud", "minimal_pill", "pill" -> ORGANIC_CLOUD
      "ribbon_tag", "glassmorphic", "glass" -> RIBBON_TAG
      "comic_sketch", "neon_edge", "neon" -> COMIC_SKETCH
      else -> BOLD_CARD
    }
  }
}

@Immutable
data class ChatThemeConfig(
  val wallpaper: ChatWallpaperPreset = ChatWallpaperPreset.MOONLIT_NIGHT,
  val bubbleStyle: ChatBubbleStyle = ChatBubbleStyle.BOLD_CARD,
  val bubbleAccentHex: Long = 0xFF22D3EE,
  val galleryBlobName: String? = null,
  val galleryDimAlpha: Float = 0.56f,
  val sharedForBoth: Boolean = false,
  val updatedAt: Long = 0L
) {
  fun toJson(): String = JSONObject().apply {
    put("w", wallpaper.id)
    put("b", bubbleStyle.id)
    put("a", bubbleAccentHex)
    if (!galleryBlobName.isNullOrBlank()) put("g", galleryBlobName)
    put("d", galleryDimAlpha.coerceIn(0.15f, 0.9f).toDouble())
    put("s", sharedForBoth)
    put("t", updatedAt)
  }.toString()

  companion object {
    val accentChoices: List<Long> = listOf(
      0xFF22D3EE, // Cyan
      0xFF10B981, // Emerald
      0xFFA78BFA, // Violet
      0xFFF43F5E, // Rose
      0xFFF59E0B, // Amber
      0xFF60A5FA  // Sky
    )

    fun fromJson(raw: String?): ChatThemeConfig {
      if (raw.isNullOrBlank()) return ChatThemeConfig()
      return runCatching {
        val obj = JSONObject(raw)
        ChatThemeConfig(
          wallpaper = ChatWallpaperPreset.fromId(obj.optString("w")),
          bubbleStyle = ChatBubbleStyle.fromId(obj.optString("b")),
          bubbleAccentHex = obj.optLong("a", 0xFF22D3EE),
          galleryBlobName = obj.optString("g").ifBlank { null },
          galleryDimAlpha = obj.optDouble("d", 0.56).toFloat().coerceIn(0.15f, 0.9f),
          sharedForBoth = obj.optBoolean("s", false),
          updatedAt = obj.optLong("t", 0L)
        )
      }.getOrDefault(ChatThemeConfig())
    }
  }
}

/**
 * Strictly voluntary one-tap mood pill. Never broadcasts automatic presence, online state, or last-seen.
 */
enum class VoluntaryMoodVibe(val id: String, val emoji: String, val label: String) {
  NONE("none", "", "No mood"),
  CHILL("chill", "😎", "Chill"),
  BUSY("busy", "🎧", "Busy"),
  HAPPY("happy", "😄", "Happy"),
  MISSING_U("missing_u", "🥺", "Missing U"),
  NEED_TEA("need_tea", "☕", "Need Tea"),
  SLEEPY("sleepy", "😴", "Sleepy");

  companion object {
    fun fromId(id: String?): VoluntaryMoodVibe =
      entries.firstOrNull { it.id == id } ?: NONE
  }
}

enum class MastiCategory(val id: String, val label: String, val emoji: String) {
  ROMANTIC("romantic", "Romantic", "💖"),
  FUNNY_ROAST("funny", "Funny", "😂"),
  DEEP_SERIOUS("deep", "Deep", "🌙"),
  TRUTH_DARE("tod", "Truth/Dare", "🎲");

  companion object {
    fun fromId(id: String?): MastiCategory =
      entries.firstOrNull { it.id == id } ?: ROMANTIC
  }
}

@Immutable
data class MastiCard(
  val id: String,
  val category: MastiCategory,
  val badge: String,
  val text: String
) {
  fun toJson(): String = JSONObject().apply {
    put("id", id)
    put("cat", category.id)
    put("badge", badge)
    put("text", text)
  }.toString()

  companion object {
    fun fromJson(raw: String): MastiCard? = runCatching {
      val obj = JSONObject(raw)
      MastiCard(
        id = obj.optString("id"),
        category = MastiCategory.fromId(obj.optString("cat")),
        badge = obj.optString("badge"),
        text = obj.optString("text")
      )
    }.getOrNull()
  }
}

object MastiDeckCatalog {
  val all: List<MastiCard> = listOf(
    // Romantic (cute, dil ki baat, love)
    MastiCard("r1", MastiCategory.ROMANTIC, "DIL KI BAAT", "Meri sab se pyaari aadat tumhe kya lagti hai?"),
    MastiCard("r2", MastiCategory.ROMANTIC, "SWEET VIBE", "Agar hum dono abhi kahin door bhaag sakte, kahan chalte?"),
    MastiCard("r3", MastiCategory.ROMANTIC, "FIRST IMPRESSION", "Jab pehli baar mujhse baat hui thi, dil mein pehla khayal kya aaya tha?"),
    MastiCard("r4", MastiCategory.ROMANTIC, "LATE NIGHT", "Raat ke 2 baje tumhe meri yaad kis cheez se aati hai?"),
    MastiCard("r5", MastiCategory.ROMANTIC, "FAV MEMORY", "Hamari kaunsi baat ya pal yaad karke tum hamesha muskura dete ho?"),
    MastiCard("r6", MastiCategory.ROMANTIC, "CUTE CONFESSION", "Koi ek chhoti si baat jo tum kehna chahte ho magar keh nahi paate?"),

    // Funny / Roast
    MastiCard("f1", MastiCategory.FUNNY_ROAST, "ROAST TIME", "Agar meri life par film bane, uska mazahiya title kya hoga?"),
    MastiCard("f2", MastiCategory.FUNNY_ROAST, "DRAMA ALERT", "Ham dono mein se zyada nakhre aur drama kaun karta hai? Sach bolna!"),
    MastiCard("f3", MastiCategory.FUNNY_ROAST, "EXPOSED", "Apna sab se ajeeb ya cringe bachpan ka kissa sunao bina sharmaaye!"),
    MastiCard("f4", MastiCategory.FUNNY_ROAST, "CHAI TEST", "Agar chai aur neend mein se ek chhodni pade, kya qurbaan karoge?"),
    MastiCard("f5", MastiCategory.FUNNY_ROAST, "SPEED REPLY", "Main 10 minute reply na karun toh dimaag mein pehla conspiracy theory kya aata hai?"),
    MastiCard("f6", MastiCategory.FUNNY_ROAST, "FOOD CRIME", "Koi ek ajeeb food combination jo tumhe pasand hai aur sabko weird lagta hai?"),

    // Deep / Serious
    MastiCard("d1", MastiCategory.DEEP_SERIOUS, "TRUST CHECK", "Kisi rishte ya dosti mein tumhare liye sab se zaroori cheez kya hai?"),
    MastiCard("d2", MastiCategory.DEEP_SERIOUS, "FUTURE", "Agle 3 saal mein apni zindagi mein sab se bada badlaav kya dekhna chahte ho?"),
    MastiCard("d3", MastiCategory.DEEP_SERIOUS, "SILENT THOUGHT", "Kaunsi cheez hai jo tumhe andar se pareshan karti hai par tum dikhaate nahi?"),
    MastiCard("d4", MastiCategory.DEEP_SERIOUS, "GRATITUDE", "Zindagi ki woh ek cheez jiska tum roz dil se shukar ada karte ho?"),
    MastiCard("d5", MastiCategory.DEEP_SERIOUS, "HEALING", "Jab dil udaas ho, tumhe kis tarah ka support sab se zyada sukoon deta hai?"),
    MastiCard("d6", MastiCategory.DEEP_SERIOUS, "HONESTY", "Agar ek baat apne past se change kar sako, woh kya hogi aur kyun?"),

    // Truth & Dare
    MastiCard("t1", MastiCategory.TRUTH_DARE, "TRUTH", "Aakhri jhoot jo tumne kisi ko bachane ya bachne ke liye bola tha?"),
    MastiCard("t2", MastiCategory.TRUTH_DARE, "DARE", "Abhi ke abhi apni aawaaz mein 5 second ka funny dialogue ya sher bhejo!"),
    MastiCard("t3", MastiCategory.TRUTH_DARE, "TRUTH", "Mera koi ek message jo tumne baar baar padha ho?"),
    MastiCard("t4", MastiCategory.TRUTH_DARE, "DARE", "Mujhe ek pyara ya hilarious naya nickname do — aaj wahi use hoga!"),
    MastiCard("t5", MastiCategory.TRUTH_DARE, "TRUTH", "Abhi phone ki battery kitni hai aur aakhri search kya kiya tha?"),
    MastiCard("t6", MastiCategory.TRUTH_DARE, "DARE", "Sirf 3 emojis mein hamari vibe describe karo, bina words ke!")
  )

  fun byCategory(category: MastiCategory): List<MastiCard> = all.filter { it.category == category }
  fun randomFrom(category: MastiCategory, excludeId: String? = null): MastiCard {
    val pool = byCategory(category).filter { it.id != excludeId }.ifEmpty { byCategory(category) }
    return pool.random()
  }
}

@Immutable
data class RapidFirePoll(
  val id: String,
  val question: String,
  val optionA: String,
  val optionB: String,
  val myVote: Int = -1,   // -1 none, 0 A, 1 B
  val peerVote: Int = -1
) {
  fun toJson(): String = JSONObject().apply {
    put("id", id)
    put("q", question)
    put("a", optionA)
    put("b", optionB)
    put("mv", myVote)
    put("pv", peerVote)
  }.toString()

  companion object {
    fun fromJson(raw: String): RapidFirePoll? = runCatching {
      val obj = JSONObject(raw)
      RapidFirePoll(
        id = obj.optString("id"),
        question = obj.optString("q"),
        optionA = obj.optString("a"),
        optionB = obj.optString("b"),
        myVote = obj.optInt("mv", -1),
        peerVote = obj.optInt("pv", -1)
      )
    }.getOrNull()
  }
}

object RapidFireCatalog {
  val all: List<RapidFirePoll> = listOf(
    RapidFirePoll("p1", "Sardi ki shaam ka asli king?", "☕ Chai", "🥤 Coffee"),
    RapidFirePoll("p2", "Perfect weekend plan?", "🚗 Night Drive", "🎬 Movie Night"),
    RapidFirePoll("p3", "Hamari best vibe kab hoti hai?", "🌙 Late Night Talk", "☀️ Early Morning"),
    RapidFirePoll("p4", "Dil ki asli kamzori?", "🍛 Biryani", "🍕 Pizza"),
    RapidFirePoll("p5", "Gup-shup ka better style?", "📞 Voice Call", "💬 Text Chat"),
    RapidFirePoll("p6", "Dream getaway kahan?", "⛰️ Pahaad", "🌊 Samandar"),
    RapidFirePoll("p7", "Chai ke saath kya best?", "🌧️ Baarish", "✨ Rooftop Stars"),
    RapidFirePoll("p8", "Date night choice?", "🏠 Home Cozy", "🌮 Street Food")
  )
}

@Immutable
data class SecretNotePayload(
  val secretText: String,
  val hint: String = "Tap to reveal secret!",
  val revealed: Boolean = false
) {
  fun toJson(): String = JSONObject().apply {
    put("t", secretText)
    put("h", hint)
    put("r", revealed)
  }.toString()

  companion object {
    fun fromJson(raw: String): SecretNotePayload? = runCatching {
      val obj = JSONObject(raw)
      SecretNotePayload(
        secretText = obj.optString("t"),
        hint = obj.optString("h", "Tap to reveal secret!"),
        revealed = obj.optBoolean("r", false)
      )
    }.getOrNull()
  }
}

enum class ParticleBurstStyle {
  HEARTS,
  CONFETTI,
  SPARKLES
}

fun detectBurstStyle(text: String): ParticleBurstStyle? {
  return when {
    listOf("❤", "💖", "💕", "💗", "😍", "😘", "🥺", "💞", "💘").any { text.contains(it) } -> ParticleBurstStyle.HEARTS
    listOf("🎉", "🥳", "🎊", "🎂", "👏", "🔥").any { text.contains(it) } -> ParticleBurstStyle.CONFETTI
    listOf("✨", "⭐", "🌟", "💫").any { text.contains(it) } -> ParticleBurstStyle.SPARKLES
    else -> null
  }
}

@Immutable
data class AttachmentFileMeta(
  val name: String,
  val sizeBytes: Long = 0L,
  val mimeType: String = "application/octet-stream"
) {
  fun formattedSize(): String = when {
    sizeBytes <= 0L -> "Encrypted"
    sizeBytes < 1024L -> "$sizeBytes B"
    sizeBytes < 1024L * 1024L -> "${sizeBytes / 1024L} KB"
    else -> "%.1f MB".format(sizeBytes / (1024f * 1024f))
  }

  fun toJson(): String = JSONObject().apply {
    put("n", name.take(120))
    put("s", sizeBytes)
    put("m", mimeType.take(80))
  }.toString()

  companion object {
    fun fromJsonOrFallback(raw: String, fallbackMime: String?): AttachmentFileMeta {
      if (raw.startsWith("{")) {
        runCatching {
          val obj = JSONObject(raw)
          val n = obj.optString("n").ifBlank { "Encrypted file" }
          return AttachmentFileMeta(
            name = n,
            sizeBytes = obj.optLong("s", 0L),
            mimeType = obj.optString("m", fallbackMime ?: "application/octet-stream")
          )
        }
      }
      return AttachmentFileMeta(
        name = raw.ifBlank { "Encrypted file" },
        sizeBytes = 0L,
        mimeType = fallbackMime ?: "application/octet-stream"
      )
    }
  }
}
