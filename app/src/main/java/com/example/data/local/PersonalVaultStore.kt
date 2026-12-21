package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.core.crypto.CryptoEngine
import com.example.core.crypto.EncryptedMediaStore
import com.example.domain.model.PersonalVaultBookmark
import com.example.domain.model.PersonalVaultMedia
import com.example.domain.model.PersonalVaultNote
import com.example.domain.model.PersonalVaultState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import java.util.UUID

/**
 * Hardware-backed encrypted store for the hidden Personal Vault (private photos/videos,
 * encrypted notes, and private web bookmarks). All metadata is stored as AES-256-GCM
 * ciphertext inside `filesDir/personal_vault_index.enc`, while media blobs live inside
 * [EncryptedMediaStore]. Zero plaintext ever touches disk.
 */
class PersonalVaultStore(
  private val context: Context,
  private val cryptoEngine: CryptoEngine,
  private val mediaStore: EncryptedMediaStore
) {

  private val mutex = Mutex()
  private val indexFile: File by lazy { File(context.filesDir, INDEX_FILE_NAME) }
  private val _state = MutableStateFlow(PersonalVaultState())
  val state: StateFlow<PersonalVaultState> = _state.asStateFlow()

  suspend fun load() = withContext(Dispatchers.IO) {
    mutex.withLock {
      _state.value = readStateLocked()
    }
  }

  private fun readStateLocked(): PersonalVaultState {
    if (!indexFile.exists()) return PersonalVaultState()
    return runCatching {
      val envelope = indexFile.readText(Charsets.UTF_8)
      val json = cryptoEngine.decryptText(envelope, INDEX_AAD).getOrNull()
      PersonalVaultState.fromJson(json)
    }.getOrDefault(PersonalVaultState())
  }

  private fun writeStateLocked(updated: PersonalVaultState) {
    val envelope = cryptoEngine.encryptText(updated.toJson(), INDEX_AAD)
    val tmp = File(context.filesDir, "$INDEX_FILE_NAME.tmp")
    FileOutputStream(tmp).use { it.write(envelope.toByteArray(Charsets.UTF_8)) }
    if (!tmp.renameTo(indexFile)) {
      FileOutputStream(indexFile).use { it.write(envelope.toByteArray(Charsets.UTF_8)) }
      tmp.delete()
    }
    _state.value = updated
  }

  suspend fun importMedia(uri: Uri, isVideo: Boolean): Result<PersonalVaultMedia> =
    withContext(Dispatchers.IO) {
      runCatching {
        val itemId = UUID.randomUUID().toString()
        // No arbitrary file cap in Personal Vault; guard only via StatFs so >= 512 MB stays free
        val imported = mediaStore.importAndEncryptUri(
          uri = uri,
          associatedId = aadForMedia(itemId),
          maxBytes = null,
          minFreeBytes = EncryptedMediaStore.PERSONAL_VAULT_MIN_FREE_BYTES
        ).getOrThrow()
        val item = PersonalVaultMedia(
          id = itemId,
          blobName = imported.blobName,
          mimeType = imported.mimeType,
          displayName = imported.displayName,
          isVideo = isVideo || imported.mimeType.startsWith("video/"),
          sizeBytes = imported.sizeBytes,
          addedAt = System.currentTimeMillis()
        )
        mutex.withLock {
          val current = readStateLocked()
          writeStateLocked(current.copy(media = listOf(item) + current.media))
        }
        item
      }
    }

  suspend fun readMediaBytes(item: PersonalVaultMedia): Result<ByteArray> =
    withContext(Dispatchers.IO) {
      mediaStore.readDecryptedBytes(item.blobName, aadForMedia(item.id))
    }

  suspend fun decodeBitmap(
    item: PersonalVaultMedia,
    maxPx: Int,
    preferredConfig: android.graphics.Bitmap.Config
  ): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
    if (item.isVideo) return@withContext null
    mediaStore.decodeDownsampledBitmap(
      blobName = item.blobName,
      associatedId = aadForMedia(item.id),
      maxPx = maxPx,
      preferredConfig = preferredConfig
    )
  }

  suspend fun deleteMedia(itemId: String) = withContext(Dispatchers.IO) {
    val targetBlob: String?
    mutex.withLock {
      val current = readStateLocked()
      targetBlob = current.media.firstOrNull { it.id == itemId }?.blobName
      writeStateLocked(current.copy(media = current.media.filterNot { it.id == itemId }))
    }
    mediaStore.shredBlob(targetBlob)
  }

  suspend fun upsertNote(existingId: String?, title: String, body: String): PersonalVaultNote =
    withContext(Dispatchers.IO) {
      val cleanTitle = title.trim().ifEmpty { "Untitled Note" }.take(80)
      val cleanBody = body.trim().take(8_000)
      val note = PersonalVaultNote(
        id = existingId ?: UUID.randomUUID().toString(),
        title = cleanTitle,
        body = cleanBody,
        updatedAt = System.currentTimeMillis()
      )
      mutex.withLock {
        val current = readStateLocked()
        val updatedNotes = listOf(note) + current.notes.filterNot { it.id == note.id }
        writeStateLocked(current.copy(notes = updatedNotes))
      }
      note
    }

  suspend fun deleteNote(noteId: String) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val current = readStateLocked()
      writeStateLocked(current.copy(notes = current.notes.filterNot { it.id == noteId }))
    }
  }

  suspend fun addBookmark(title: String, rawUrl: String): Result<PersonalVaultBookmark> =
    withContext(Dispatchers.IO) {
      runCatching {
        val safeUrl = PersonalVaultState.normalizeWebUrl(rawUrl)
          ?: error("Only http:// and https:// URLs are allowed")
        val cleanTitle = title.trim().ifEmpty { safeUrl.removePrefix("https://").removePrefix("http://").take(40) }
        val bm = PersonalVaultBookmark(
          id = UUID.randomUUID().toString(),
          title = cleanTitle.take(80),
          url = safeUrl,
          addedAt = System.currentTimeMillis()
        )
        mutex.withLock {
          val current = readStateLocked()
          writeStateLocked(current.copy(bookmarks = listOf(bm) + current.bookmarks))
        }
        bm
      }
    }

  suspend fun deleteBookmark(bookmarkId: String) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val current = readStateLocked()
      writeStateLocked(current.copy(bookmarks = current.bookmarks.filterNot { it.id == bookmarkId }))
    }
  }

  suspend fun shredAll() = withContext(Dispatchers.IO) {
    mutex.withLock {
      val current = readStateLocked()
      current.media.forEach { mediaStore.shredBlob(it.blobName) }
      if (indexFile.exists()) {
        runCatching {
          val len = indexFile.length().coerceAtMost(64 * 1024).toInt()
          if (len > 0) {
            val noise = ByteArray(len)
            SecureRandom().nextBytes(noise)
            FileOutputStream(indexFile).use { it.write(noise) }
          }
        }
        indexFile.delete()
      }
      _state.value = PersonalVaultState()
    }
  }

  private fun aadForMedia(itemId: String) = "personal_vault_media:$itemId"

  companion object {
    private const val INDEX_FILE_NAME = "personal_vault_index.enc"
    private const val INDEX_AAD = "personal_vault_index_v1"
  }
}
