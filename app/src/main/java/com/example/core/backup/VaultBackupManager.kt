package com.example.core.backup

import android.content.Context
import android.net.Uri
import com.example.core.crypto.CryptoEngine
import com.example.data.local.ContactEntity
import com.example.data.local.MessageEntity
import com.example.data.local.VaultDao
import com.example.data.local.VaultPreferences
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.TransportMode
import com.example.ui.theme.BubbleAccentPreset
import com.example.ui.theme.VaultThemePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Exports and restores password-protected `.vault` local backups strictly on-device via SAF.
 * Format: [MAGIC "VCBK" (4B)] [VERSION (1B)] [SALT (16B)] [IV (12B)] [AES-256-GCM CT+TAG]
 * Key derivation: PBKDF2-HMAC-SHA256 (100,000 iterations, 256-bit key).
 * Restored records are immediately re-encrypted under this device's hardware Keystore master key.
 */
class VaultBackupManager(
  private val context: Context,
  private val vaultDao: VaultDao,
  private val cryptoEngine: CryptoEngine,
  private val preferences: VaultPreferences
) {

  data class RestoreStats(
    val contactsRestored: Int,
    val messagesRestored: Int
  )

  suspend fun exportBackupToUri(targetUri: Uri, password: String): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(password.length >= 6) { "Backup password must be at least 6 characters" }
        val payloadJson = buildPlaintextBackupJson()
        val plaintextBytes = payloadJson.toByteArray(StandardCharsets.UTF_8)
        val encryptedContainer = encryptWithPassword(plaintextBytes, password)
        plaintextBytes.fill(0)

        context.contentResolver.openOutputStream(targetUri)?.use { out ->
          out.write(encryptedContainer)
          out.flush()
        } ?: error("Could not open destination file")

        val statsCount = JSONObject(payloadJson).optJSONArray("messages")?.length() ?: 0
        encryptedContainer.fill(0)
        statsCount
      }
    }

  suspend fun restoreBackupFromUri(sourceUri: Uri, password: String): Result<RestoreStats> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(password.isNotEmpty()) { "Enter your backup password" }
        val container = context.contentResolver.openInputStream(sourceUri)?.use { input ->
          val buffer = ByteArrayOutputStream()
          val chunk = ByteArray(8 * 1024)
          var total = 0
          while (true) {
            val read = input.read(chunk)
            if (read <= 0) break
            total += read
            if (total > MAX_BACKUP_BYTES) {
              throw IllegalArgumentException("Backup file exceeds 32 MB safety cap")
            }
            buffer.write(chunk, 0, read)
          }
          buffer.toByteArray()
        } ?: error("Could not read selected .vault backup file")

        val plaintextBytes = decryptWithPassword(container, password)
        container.fill(0)
        val json = try {
          JSONObject(String(plaintextBytes, StandardCharsets.UTF_8))
        } finally {
          plaintextBytes.fill(0)
        }

        require(json.optInt("formatVersion", 0) == 1) { "Unsupported .vault backup version" }

        var contactsRestored = 0
        val contactsArr = json.optJSONArray("contacts") ?: JSONArray()
        for (i in 0 until contactsArr.length()) {
          val obj = contactsArr.getJSONObject(i)
          val vaultId = obj.optString("vaultId").trim().uppercase()
          if (!cryptoEngine.isValidVaultId(vaultId)) continue
          val alias = obj.optString("alias", vaultId).ifBlank { vaultId }
          val bucketJson = obj.optString("bucketListJson", "")
          val encBucket = if (bucketJson.isNotBlank() && bucketJson != "[]") {
            cryptoEngine.encryptText(bucketJson, "bucket:$vaultId")
          } else null
          val entity = ContactEntity(
            vaultId = vaultId,
            encryptedAlias = cryptoEngine.encryptText(alias, "contact:$vaultId"),
            fingerprint = cryptoEngine.computeFingerprint(vaultId),
            autoDestructSeconds = obj.optLong("autoDestructSeconds", AutoDestructTimer.OFF.seconds),
            transportPreference = obj.optString("transportPreference", TransportMode.DIRECT_P2P.name),
            addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
            verified = obj.optBoolean("verified", false),
            isHidden = obj.optBoolean("isHidden", false),
            encryptedDraft = null,
            isAccepted = obj.optBoolean("isAccepted", false),
            isMutual = obj.optBoolean("isMutual", false),
            vibrationPattern = obj.optString("vibrationPattern", "DEFAULT"),
            encryptedBucketList = encBucket,
            isPinned = obj.optBoolean("isPinned", false)
          )
          vaultDao.upsertContact(entity)
          contactsRestored++
        }

        var messagesRestored = 0
        val messagesArr = json.optJSONArray("messages") ?: JSONArray()
        for (i in 0 until messagesArr.length()) {
          val obj = messagesArr.getJSONObject(i)
          val id = obj.optString("id")
          val contactId = obj.optString("contactId").trim().uppercase()
          if (id.isBlank() || contactId.isBlank()) continue
          val body = obj.optString("body", "")
          val replyText = obj.optString("replyPreview", "").takeIf { it.isNotBlank() }
          val encReply = replyText?.let { cryptoEngine.encryptText(it.take(80), "reply:$id") }
          val entity = MessageEntity(
            id = id,
            contactId = contactId,
            isOutgoing = obj.optBoolean("isOutgoing", true),
            messageType = obj.optString("messageType", "TEXT"),
            encryptedBody = cryptoEngine.encryptText(body, "msg:$id"),
            mediaBlobName = null,
            mediaMimeType = obj.optString("mediaMimeType", "").ifBlank { null },
            mediaDurationMs = obj.optLong("mediaDurationMs", 0L),
            deliveryState = obj.optString("deliveryState", "SEALED_LOCAL"),
            transportMode = obj.optString("transportMode", TransportMode.DIRECT_P2P.name),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            expiresAt = if (obj.has("expiresAt") && !obj.isNull("expiresAt")) obj.optLong("expiresAt") else null,
            isUnreadLocal = false,
            isViewOnce = obj.optBoolean("isViewOnce", false),
            isConsumed = obj.optBoolean("isConsumed", false),
            soundEmojiId = obj.optString("soundEmojiId", "").ifBlank { null },
            stickerId = obj.optString("stickerId", "").ifBlank { null },
            waveformSamples = obj.optString("waveformSamples", "").ifBlank { null },
            replyToMessageId = obj.optString("replyToMessageId", "").ifBlank { null },
            replyPreviewEncrypted = encReply,
            reactions = obj.optString("reactions", "").ifBlank { null },
            isPinned = obj.optBoolean("isPinned", false),
            isStarred = obj.optBoolean("isStarred", false),
            scheduledFor = if (obj.has("scheduledFor") && !obj.isNull("scheduledFor")) obj.optLong("scheduledFor") else null,
            isScheduledPending = obj.optBoolean("isScheduledPending", false),
            isEdited = obj.optBoolean("isEdited", false),
            isDeleted = obj.optBoolean("isDeleted", false),
            isQueuedOffline = obj.optBoolean("isQueuedOffline", false),
            isSilent = obj.optBoolean("isSilent", false)
          )
          vaultDao.insertMessage(entity)
          messagesRestored++
        }

        json.optJSONObject("settings")?.let { s ->
          preferences.setDefaultTimer(AutoDestructTimer.fromSeconds(s.optLong("defaultTimerSec", 0L)))
          preferences.setTransportMode(TransportMode.fromName(s.optString("transportMode", TransportMode.DIRECT_P2P.name)))
          preferences.setSilentSoundEmojis(s.optBoolean("silentSoundEmojis", false))
          preferences.setDataSaverEnabled(s.optBoolean("dataSaverEnabled", false))
          preferences.setThemePreset(VaultThemePreset.fromId(s.optString("themePreset")))
          preferences.setBubbleAccent(BubbleAccentPreset.fromId(s.optString("bubbleAccent")))
        }

        RestoreStats(contactsRestored = contactsRestored, messagesRestored = messagesRestored)
      }
    }

  private suspend fun buildPlaintextBackupJson(): String {
    val root = JSONObject()
    root.put("formatVersion", 1)
    root.put("exportedAt", System.currentTimeMillis())

    val contacts = vaultDao.getAllContactsSnapshot()
    val contactsArr = JSONArray()
    contacts.forEach { c ->
      val alias = cryptoEngine.decryptText(c.encryptedAlias, "contact:${c.vaultId}").getOrElse { c.vaultId }
      val bucketJson = c.encryptedBucketList?.let {
        cryptoEngine.decryptText(it, "bucket:${c.vaultId}").getOrNull()
      }.orEmpty()
      contactsArr.put(
        JSONObject().apply {
          put("vaultId", c.vaultId)
          put("alias", alias)
          put("autoDestructSeconds", c.autoDestructSeconds)
          put("transportPreference", c.transportPreference)
          put("addedAt", c.addedAt)
          put("verified", c.verified)
          put("isHidden", c.isHidden)
          put("isAccepted", c.isAccepted)
          put("isMutual", c.isMutual)
          put("vibrationPattern", c.vibrationPattern)
          put("bucketListJson", bucketJson)
          put("isPinned", c.isPinned)
        }
      )
    }
    root.put("contacts", contactsArr)

    val messages = vaultDao.getAllMessagesSnapshot()
    val messagesArr = JSONArray()
    messages.forEach { m ->
      val body = cryptoEngine.decryptText(m.encryptedBody, "msg:${m.id}").getOrDefault("")
      val reply = m.replyPreviewEncrypted?.let {
        cryptoEngine.decryptText(it, "reply:${m.id}").getOrNull()
      }.orEmpty()
      messagesArr.put(
        JSONObject().apply {
          put("id", m.id)
          put("contactId", m.contactId)
          put("isOutgoing", m.isOutgoing)
          put("messageType", m.messageType)
          put("body", body)
          put("mediaMimeType", m.mediaMimeType.orEmpty())
          put("mediaDurationMs", m.mediaDurationMs)
          put("deliveryState", m.deliveryState)
          put("transportMode", m.transportMode)
          put("createdAt", m.createdAt)
          if (m.expiresAt != null) put("expiresAt", m.expiresAt)
          put("isViewOnce", m.isViewOnce)
          put("isConsumed", m.isConsumed)
          put("soundEmojiId", m.soundEmojiId.orEmpty())
          put("stickerId", m.stickerId.orEmpty())
          put("waveformSamples", m.waveformSamples.orEmpty())
          put("replyToMessageId", m.replyToMessageId.orEmpty())
          put("replyPreview", reply)
          put("reactions", m.reactions.orEmpty())
          put("isPinned", m.isPinned)
          put("isStarred", m.isStarred)
          if (m.scheduledFor != null) put("scheduledFor", m.scheduledFor)
          put("isScheduledPending", m.isScheduledPending)
          put("isEdited", m.isEdited)
          put("isDeleted", m.isDeleted)
          put("isQueuedOffline", m.isQueuedOffline)
          put("isSilent", m.isSilent)
        }
      )
    }
    root.put("messages", messagesArr)

    val prefs = preferences.settingsFlow.first()
    root.put(
      "settings",
      JSONObject().apply {
        put("defaultTimerSec", prefs.defaultTimer.seconds)
        put("transportMode", prefs.transportMode.name)
        put("silentSoundEmojis", prefs.silentSoundEmojis)
        put("dataSaverEnabled", prefs.dataSaverEnabled)
        put("themePreset", prefs.themePreset.name)
        put("bubbleAccent", prefs.bubbleAccent.name)
      }
    )
    return root.toString()
  }

  private fun encryptWithPassword(plaintext: ByteArray, password: String): ByteArray {
    val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
    val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
    val keyBytes = deriveKeyBytes(password, salt)
    return try {
      val cipher = Cipher.getInstance(CIPHER_TRANSFORM)
      cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
      val ciphertext = cipher.doFinal(plaintext)
      val out = ByteArrayOutputStream(5 + SALT_BYTES + IV_BYTES + ciphertext.size)
      DataOutputStream(out).use { dos ->
        dos.writeInt(BACKUP_MAGIC)
        dos.writeByte(BACKUP_VERSION)
        dos.write(salt)
        dos.write(iv)
        dos.writeInt(ciphertext.size)
        dos.write(ciphertext)
      }
      out.toByteArray()
    } finally {
      keyBytes.fill(0)
    }
  }

  private fun decryptWithPassword(container: ByteArray, password: String): ByteArray {
    DataInputStream(ByteArrayInputStream(container)).use { dis ->
      val magic = dis.readInt()
      require(magic == BACKUP_MAGIC) { "Not a valid VaultChat .vault backup file" }
      val version = dis.readByte().toInt()
      require(version == BACKUP_VERSION) { "Unsupported backup format version" }
      val salt = ByteArray(SALT_BYTES).also { dis.readFully(it) }
      val iv = ByteArray(IV_BYTES).also { dis.readFully(it) }
      val ctLen = dis.readInt()
      require(ctLen in 16..MAX_BACKUP_BYTES) { "Corrupted backup payload" }
      val ct = ByteArray(ctLen).also { dis.readFully(it) }
      val keyBytes = deriveKeyBytes(password, salt)
      return try {
        val cipher = Cipher.getInstance(CIPHER_TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.doFinal(ct)
      } catch (_: Exception) {
        throw IllegalArgumentException("Incorrect backup password or corrupted file")
      } finally {
        keyBytes.fill(0)
      }
    }
  }

  private fun deriveKeyBytes(password: String, salt: ByteArray): ByteArray {
    val chars = password.toCharArray()
    val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, 256)
    return try {
      SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
      chars.fill('\u0000')
    }
  }

  companion object {
    private const val BACKUP_MAGIC = 0x5643424B // "VCBK"
    private const val BACKUP_VERSION = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 100_000
    private const val CIPHER_TRANSFORM = "AES/GCM/NoPadding"
    private const val MAX_BACKUP_BYTES = 32 * 1024 * 1024
  }
}
