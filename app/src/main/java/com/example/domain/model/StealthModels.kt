package com.example.domain.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class AppDisguiseMode(
  val id: String,
  val launcherLabel: String,
  val description: String,
  val aliasClassName: String,
  val unlockHint: String
) {
  VAULTCHAT(
    id = "vaultchat",
    launcherLabel = "VaultChat",
    description = "Default VaultChat icon & title",
    aliasClassName = "com.example.AliasVaultChat",
    unlockHint = "Standard VaultChat PIN keypad & optional biometric unlock."
  ),
  CALCULATOR(
    id = "calculator",
    launcherLabel = "Calculator",
    description = "Working calculator disguise",
    aliasClassName = "com.example.AliasCalculator",
    unlockHint = "Type your PIN (or Decoy / Panic code) and tap '=' to unlock."
  ),
  NOTES(
    id = "notes",
    launcherLabel = "Notes",
    description = "Working dark Notepad disguise",
    aliasClassName = "com.example.AliasNotes",
    unlockHint = "Type your PIN into 'Search notes…' or enter it inside any note & tap Save."
  ),
  CLOCK(
    id = "clock",
    launcherLabel = "Clock",
    description = "Live analog Clock, World, Stopwatch & Timer",
    aliasClassName = "com.example.AliasClock",
    unlockHint = "Tap clock markers 1–9 (center dot = 0, 12 = clear). Backup: type PIN in World Clock search. Biometric: hold Stopwatch Reset ~2s."
  );

  companion object {
    fun fromId(id: String?): AppDisguiseMode =
      entries.firstOrNull { it.id == id } ?: VAULTCHAT
  }
}

enum class StealthNotificationPreset(val id: String, val text: String) {
  SYSTEM_SYNC("system_sync", "System Sync Complete"),
  BATTERY_OK("battery_ok", "Battery Optimized"),
  STORAGE_CHECKED("storage_checked", "Storage Checked"),
  CUSTOM("custom", "Custom…");

  companion object {
    fun fromId(id: String?): StealthNotificationPreset =
      entries.firstOrNull { it.id == id } ?: SYSTEM_SYNC
  }
}

@Immutable
data class StealthNotificationConfig(
  val enabled: Boolean = false,
  val preset: StealthNotificationPreset = StealthNotificationPreset.SYSTEM_SYNC,
  val customText: String = ""
) {
  val displayText: String
    get() = when {
      preset == StealthNotificationPreset.CUSTOM && customText.isNotBlank() -> customText.trim()
      preset == StealthNotificationPreset.CUSTOM -> StealthNotificationPreset.SYSTEM_SYNC.text
      else -> preset.text
    }

  fun toJson(): String = JSONObject().apply {
    put("enabled", enabled)
    put("preset", preset.id)
    put("customText", customText.take(64))
  }.toString()

  companion object {
    fun fromJson(raw: String?): StealthNotificationConfig {
      if (raw.isNullOrBlank()) return StealthNotificationConfig()
      return runCatching {
        val obj = JSONObject(raw)
        StealthNotificationConfig(
          enabled = obj.optBoolean("enabled", false),
          preset = StealthNotificationPreset.fromId(obj.optString("preset")),
          customText = obj.optString("customText", "")
        )
      }.getOrDefault(StealthNotificationConfig())
    }
  }
}

@Immutable
data class PersonalVaultMedia(
  val id: String,
  val blobName: String,
  val mimeType: String,
  val displayName: String,
  val isVideo: Boolean,
  val sizeBytes: Long,
  val addedAt: Long,
  val thumbBlobName: String? = null
)

@Immutable
data class PersonalVaultNote(
  val id: String,
  val title: String,
  val body: String,
  val updatedAt: Long
)

@Immutable
data class PersonalVaultBookmark(
  val id: String,
  val title: String,
  val url: String,
  val addedAt: Long
)

@Immutable
data class PersonalVaultState(
  val media: List<PersonalVaultMedia> = emptyList(),
  val notes: List<PersonalVaultNote> = emptyList(),
  val bookmarks: List<PersonalVaultBookmark> = emptyList()
) {
  fun toJson(): String {
    val root = JSONObject()
    root.put("media", JSONArray().apply {
      media.forEach { item ->
        put(JSONObject().apply {
          put("id", item.id)
          put("blobName", item.blobName)
          put("mimeType", item.mimeType)
          put("displayName", item.displayName)
          put("isVideo", item.isVideo)
          put("sizeBytes", item.sizeBytes)
          put("addedAt", item.addedAt)
          if (!item.thumbBlobName.isNullOrBlank()) put("thumbBlobName", item.thumbBlobName)
        })
      }
    })
    root.put("notes", JSONArray().apply {
      notes.forEach { item ->
        put(JSONObject().apply {
          put("id", item.id)
          put("title", item.title)
          put("body", item.body)
          put("updatedAt", item.updatedAt)
        })
      }
    })
    root.put("bookmarks", JSONArray().apply {
      bookmarks.forEach { item ->
        put(JSONObject().apply {
          put("id", item.id)
          put("title", item.title)
          put("url", item.url)
          put("addedAt", item.addedAt)
        })
      }
    })
    return root.toString()
  }

  companion object {
    fun fromJson(raw: String?): PersonalVaultState {
      if (raw.isNullOrBlank()) return PersonalVaultState()
      return runCatching {
        val root = JSONObject(raw)
        val mediaArr = root.optJSONArray("media") ?: JSONArray()
        val media = buildList {
          for (i in 0 until mediaArr.length()) {
            val o = mediaArr.optJSONObject(i) ?: continue
            add(
              PersonalVaultMedia(
                id = o.optString("id"),
                blobName = o.optString("blobName"),
                mimeType = o.optString("mimeType", "image/jpeg"),
                displayName = o.optString("displayName", "Encrypted item"),
                isVideo = o.optBoolean("isVideo", false),
                sizeBytes = o.optLong("sizeBytes", 0L),
                addedAt = o.optLong("addedAt", 0L),
                thumbBlobName = o.optString("thumbBlobName").ifBlank { null }
              )
            )
          }
        }.sortedByDescending { it.addedAt }

        val notesArr = root.optJSONArray("notes") ?: JSONArray()
        val notes = buildList {
          for (i in 0 until notesArr.length()) {
            val o = notesArr.optJSONObject(i) ?: continue
            add(
              PersonalVaultNote(
                id = o.optString("id"),
                title = o.optString("title", "Untitled"),
                body = o.optString("body", ""),
                updatedAt = o.optLong("updatedAt", 0L)
              )
            )
          }
        }.sortedByDescending { it.updatedAt }

        val bmArr = root.optJSONArray("bookmarks") ?: JSONArray()
        val bookmarks = buildList {
          for (i in 0 until bmArr.length()) {
            val o = bmArr.optJSONObject(i) ?: continue
            val url = o.optString("url")
            if (isSafeWebUrl(url)) {
              add(
                PersonalVaultBookmark(
                  id = o.optString("id"),
                  title = o.optString("title", url),
                  url = url,
                  addedAt = o.optLong("addedAt", 0L)
                )
              )
            }
          }
        }.sortedByDescending { it.addedAt }

        PersonalVaultState(media = media, notes = notes, bookmarks = bookmarks)
      }.getOrDefault(PersonalVaultState())
    }

    fun isSafeWebUrl(raw: String): Boolean {
      val trimmed = raw.trim().lowercase()
      return trimmed.startsWith("https://") || trimmed.startsWith("http://")
    }

    fun normalizeWebUrl(raw: String): String? {
      val trimmed = raw.trim()
      if (trimmed.isEmpty()) return null
      val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
      return if (isSafeWebUrl(candidate)) candidate else null
    }
  }
}
