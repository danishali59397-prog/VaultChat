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
  MOONLIT_NIGHT("moonlit_night", "Moonlit Mountain Sky", 0xFF060B1E, 0xFF1A2854, "moonlit_night"),
  FLORAL_BOTANICAL("floral_botanical", "Floral Dark Botanical", 0xFF0B1412, 0xFF131D1B, "floral_botanical"),
  RAINY_NEON_CITY("rainy_neon_city", "Rainy Neon Skyline", 0xFF070917, 0xFF1D1536, "rainy_neon_city"),
  CUTE_DOODLE_ART("cute_doodle_art", "Cute Cozy Doodles", 0xFF141826, 0xFF1C2135, "cute_doodle_art"),
  GOLDEN_DESERT_DUSK("golden_desert_dusk", "Golden Desert Dusk", 0xFF281226, 0xFFD97706, "golden_desert_dusk"),
  AURORA_GLASS("aurora_glass", "Aurora Glass", 0xFF05131E, 0xFF0D3B46, "aurora_glass"),
  OBSIDIAN_SLATE("obsidian_slate", "Obsidian Slate", 0xFF0B0E14, 0xFF1A2230, "obsidian_slate"),
  CUTE_PASTEL_HEARTS("pastel_hearts", "Pastel Hearts", 0xFF1E1020, 0xFF3A1A32, "pastel_hearts"),
  CYBER_NEON("cyber_neon", "Cyber Neon Grid", 0xFF050A18, 0xFF16133B, "cyber_neon"),
  SUNSET_CORAL("sunset_coral", "Sunset Coral", 0xFF1B0F1A, 0xFF5A2538, "sunset_coral"),
  GALLERY_PHOTO("gallery", "Custom Photo", 0xFF0A0F14, 0xFF0A0F14, "photo");

  companion object {
    fun fromId(id: String?): ChatWallpaperPreset = when (id) {
      "moonlit_night", "starlight" -> MOONLIT_NIGHT
      "floral_botanical", "rose" -> FLORAL_BOTANICAL
      "rainy_neon_city", "cyber_teal", "teal_dots", "ocean" -> RAINY_NEON_CITY
      "cute_doodle_art", "doodle_emoji", "nebula_violet" -> CUTE_DOODLE_ART
      "golden_desert_dusk", "desert" -> GOLDEN_DESERT_DUSK
      "aurora_glass", "aurora", "emerald" -> AURORA_GLASS
      "obsidian_slate", "default", "carbon", "amoled" -> OBSIDIAN_SLATE
      "pastel_hearts" -> CUTE_PASTEL_HEARTS
      "cyber_neon", "cyber" -> CYBER_NEON
      "sunset_coral", "sunset" -> SUNSET_CORAL
      "gallery" -> GALLERY_PHOTO
      else -> MOONLIT_NIGHT
    }
  }
}

enum class ChatBubbleStyle(val id: String, val label: String, val cornerDp: Int) {
  BOLD_CARD("bold_card", "Bold Card", 14),
  FLORAL_ACCENT("floral_accent", "Floral Corner", 18),
  ORGANIC_CLOUD("organic_cloud", "Organic Cloud", 22),
  RIBBON_TAG("ribbon_tag", "Stitched Ribbon", 14),
  COMIC_SKETCH("comic_sketch", "Comic Pop", 10),
  GLASSMORPHIC("glassmorphic", "Glassmorphic", 16),
  GRADIENT_LUXE("gradient_luxe", "Gradient Luxe", 18),
  MINIMAL_PILL("minimal_pill", "Minimal Pill", 24),
  NEON_EDGE("neon_edge", "Neon Edge", 14);

  companion object {
    fun fromId(id: String?): ChatBubbleStyle = when (id) {
      "bold_card", "flat" -> BOLD_CARD
      "floral_accent", "classic", "cozy" -> FLORAL_ACCENT
      "organic_cloud" -> ORGANIC_CLOUD
      "ribbon_tag" -> RIBBON_TAG
      "comic_sketch" -> COMIC_SKETCH
      "glassmorphic", "glass" -> GLASSMORPHIC
      "gradient_luxe" -> GRADIENT_LUXE
      "minimal_pill", "pill" -> MINIMAL_PILL
      "neon_edge", "neon" -> NEON_EDGE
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

object FunGamesCatalog {
  private val diceFaces = listOf("⚀", "⚁", "⚂", "⚃", "⚄", "⚅")

  fun rollDice(): MastiCard {
    val value = (1..6).random()
    val face = diceFaces[value - 1]
    return MastiCard(
      id = "dice_${System.nanoTime()}",
      category = MastiCategory.TRUTH_DARE,
      badge = "DICE ROLL",
      text = "$face  Rolled a $value!"
    )
  }

  fun flipCoin(): MastiCard {
    val isHeads = kotlin.random.Random.nextBoolean()
    val label = if (isHeads) "HEADS" else "TAILS"
    val glyph = if (isHeads) "🪙" else "✨"
    return MastiCard(
      id = "coin_${System.nanoTime()}",
      category = MastiCategory.TRUTH_DARE,
      badge = "COIN FLIP",
      text = "$glyph  It landed on $label!"
    )
  }

  val truthPrompts: List<MastiCard> = listOf(
    MastiCard("gt1", MastiCategory.TRUTH_DARE, "TRUTH", "What is the funniest dream you still remember?"),
    MastiCard("gt2", MastiCategory.TRUTH_DARE, "TRUTH", "What song do you secretly sing out loud when nobody is around?"),
    MastiCard("gt3", MastiCategory.TRUTH_DARE, "TRUTH", "What is the most harmless white lie you told this week?"),
    MastiCard("gt4", MastiCategory.TRUTH_DARE, "TRUTH", "Which movie or show can you rewatch forever without getting bored?"),
    MastiCard("gt5", MastiCategory.TRUTH_DARE, "TRUTH", "What is your weirdest comfort food combination?"),
    MastiCard("gt6", MastiCategory.TRUTH_DARE, "TRUTH", "What is one small habit you wish you could quit instantly?"),
    MastiCard("gt7", MastiCategory.TRUTH_DARE, "TRUTH", "What was the last thing that made you laugh until your stomach hurt?"),
    MastiCard("gt8", MastiCategory.TRUTH_DARE, "TRUTH", "Who in our circle takes the longest to reply to messages?"),
    MastiCard("gt9", MastiCategory.TRUTH_DARE, "TRUTH", "What is the most random fact sitting in your head right now?"),
    MastiCard("gt10", MastiCategory.TRUTH_DARE, "TRUTH", "If you could relive one single day from last year, which would it be?"),
    MastiCard("gt11", MastiCategory.TRUTH_DARE, "TRUTH", "What is the first app you open every morning?"),
    MastiCard("gt12", MastiCategory.TRUTH_DARE, "TRUTH", "What was your funniest childhood misunderstanding?"),
    MastiCard("gt13", MastiCategory.TRUTH_DARE, "TRUTH", "Do you talk to yourself when solving tricky problems?"),
    MastiCard("gt14", MastiCategory.TRUTH_DARE, "TRUTH", "What is one talent you secretly wish you had?"),
    MastiCard("gt15", MastiCategory.TRUTH_DARE, "TRUTH", "What is the longest you have gone without checking your phone?"),
    MastiCard("gt16", MastiCategory.TRUTH_DARE, "TRUTH", "Which emoji do you overuse way too much?"),
    MastiCard("gt17", MastiCategory.TRUTH_DARE, "TRUTH", "What is your most unpopular snack opinion?"),
    MastiCard("gt18", MastiCategory.TRUTH_DARE, "TRUTH", "If you won a free weekend flight right now, where are you going?"),
    MastiCard("gt19", MastiCategory.TRUTH_DARE, "TRUTH", "What was the last compliment that made your whole day?"),
    MastiCard("gt20", MastiCategory.TRUTH_DARE, "TRUTH", "What is the silliest thing that ever scared you?"),
    MastiCard("gt21", MastiCategory.TRUTH_DARE, "TRUTH", "Have you ever laughed at a joke you completely didn't understand?"),
    MastiCard("gt22", MastiCategory.TRUTH_DARE, "TRUTH", "What is your guilty-pleasure late-night snack?")
  )

  val darePrompts: List<MastiCard> = listOf(
    MastiCard("gd1", MastiCategory.TRUTH_DARE, "DARE", "Send a 5-second voice note using the Funny Chipmunk voice!"),
    MastiCard("gd2", MastiCategory.TRUTH_DARE, "DARE", "Describe your current mood using ONLY 4 emojis!"),
    MastiCard("gd3", MastiCategory.TRUTH_DARE, "DARE", "Send the funniest nickname you can invent for me right now!"),
    MastiCard("gd4", MastiCategory.TRUTH_DARE, "DARE", "Record a dramatic movie-trailer line in Deep Bass voice!"),
    MastiCard("gd5", MastiCategory.TRUTH_DARE, "DARE", "Type a 1-sentence poem about chai or coffee without pausing!"),
    MastiCard("gd6", MastiCategory.TRUTH_DARE, "DARE", "Send a voice note pretending to be an excited sports commentator!"),
    MastiCard("gd7", MastiCategory.TRUTH_DARE, "DARE", "Text your next 3 messages in all rhyming words!"),
    MastiCard("gd8", MastiCategory.TRUTH_DARE, "DARE", "Tell me your current battery % and the last photo you saved!"),
    MastiCard("gd9", MastiCategory.TRUTH_DARE, "DARE", "Send a voice note greeting me like a wise old storyteller!"),
    MastiCard("gd10", MastiCategory.TRUTH_DARE, "DARE", "Send the most chaotic sticker or sound emoji you have!"),
    MastiCard("gd11", MastiCategory.TRUTH_DARE, "DARE", "Compliment yourself in 3 completely over-the-top words!"),
    MastiCard("gd12", MastiCategory.TRUTH_DARE, "DARE", "Write a fake breaking-news headline about your day today!"),
    MastiCard("gd13", MastiCategory.TRUTH_DARE, "DARE", "Send a voice note humming your favorite catchy tune for 4 seconds!"),
    MastiCard("gd14", MastiCategory.TRUTH_DARE, "DARE", "Switch your chat message style to a surprise new theme for 5 minutes!"),
    MastiCard("gd15", MastiCategory.TRUTH_DARE, "DARE", "Share a secret scratch note containing a funny dare for me!"),
    MastiCard("gd16", MastiCategory.TRUTH_DARE, "DARE", "Rate your day from 1 to 10 using a totally random object!"),
    MastiCard("gd17", MastiCategory.TRUTH_DARE, "DARE", "Send a 3-word pep talk like a coach at halftime!"),
    MastiCard("gd18", MastiCategory.TRUTH_DARE, "DARE", "Type your next message using only your non-dominant thumb!"),
    MastiCard("gd19", MastiCategory.TRUTH_DARE, "DARE", "Pitch a hilarious imaginary invention in one sentence!"),
    MastiCard("gd20", MastiCategory.TRUTH_DARE, "DARE", "Send a voice note announcing the weather from your room right now!"),
    MastiCard("gd21", MastiCategory.TRUTH_DARE, "DARE", "Invent a superhero name based on the last thing you ate!"),
    MastiCard("gd22", MastiCategory.TRUTH_DARE, "DARE", "Drop a rapid-fire 'This or That' poll for us to vote on!")
  )

  val truthOrDarePrompts: List<MastiCard> = truthPrompts + darePrompts

  fun randomTruth(): MastiCard = truthPrompts.random()
  fun randomDare(): MastiCard = darePrompts.random()
  fun randomTruthOrDare(): MastiCard = truthOrDarePrompts.random()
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
