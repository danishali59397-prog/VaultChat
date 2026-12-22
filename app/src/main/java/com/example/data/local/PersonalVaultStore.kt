package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import java.util.UUID

/**
 * Hardware-backed encrypted store for the hidden Personal Vault (private photos/videos,
 * encrypted notes, and private web bookmarks). All metadata is stored as AES-256-GCM
 * ciphertext inside `filesDir/personal_vault_index.enc`, while media blobs and lightweight
 * encrypted thumbnails live inside [EncryptedMediaStore]. Zero plaintext ever touches disk.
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
        val detectedVideo = isVideo || imported.mimeType.startsWith("video/")
        // Build & encrypt a tiny lightweight thumbnail so Vault opens instantaneously with zero lag
        val thumbBlob = createAndEncryptThumbnail(
          uri = uri,
          itemId = itemId,
          isVideo = detectedVideo
        )
        val item = PersonalVaultMedia(
          id = itemId,
          blobName = imported.blobName,
          mimeType = imported.mimeType,
          displayName = imported.displayName,
          isVideo = detectedVideo,
          sizeBytes = imported.sizeBytes,
          addedAt = System.currentTimeMillis(),
          thumbBlobName = thumbBlob
        )
        mutex.withLock {
          val current = readStateLocked()
          writeStateLocked(current.copy(media = listOf(item) + current.media))
        }
        item
      }
    }

  private suspend fun createAndEncryptThumbnail(
    uri: Uri,
    itemId: String,
    isVideo: Boolean
  ): String? {
    val rawBitmap = runCatching {
      if (isVideo) {
        extractVideoThumbnail(uri)
      } else {
        decodeImageThumbnail(uri)
      }
    }.getOrNull() ?: return null

    val scaled = try {
      val maxDim = THUMB_MAX_PX
      val w = rawBitmap.width
      val h = rawBitmap.height
      if (w > maxDim || h > maxDim) {
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val tw = (w * ratio).toInt().coerceAtLeast(1)
        val th = (h * ratio).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(rawBitmap, tw, th, true).also {
          if (it !== rawBitmap) rawBitmap.recycle()
        }
      } else {
        rawBitmap
      }
    } catch (_: Throwable) {
      rawBitmap
    }

    return try {
      val out = ByteArrayOutputStream()
      val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Bitmap.CompressFormat.WEBP_LOSSY
      } else {
        @Suppress("DEPRECATION")
        Bitmap.CompressFormat.WEBP
      }
      val ok = scaled.compress(fmt, THUMB_QUALITY, out)
      if (!ok) {
        out.reset()
        scaled.compress(Bitmap.CompressFormat.JPEG, THUMB_QUALITY, out)
      }
      val bytes = out.toByteArray()
      try {
        mediaStore.saveEncryptedBytes(
          plaintextBytes = bytes,
          associatedId = aadForThumb(itemId),
          maxBytes = THUMB_MAX_BYTES
        )
      } finally {
        bytes.fill(0)
      }
    } catch (_: Exception) {
      null
    } finally {
      if (!scaled.isRecycled) scaled.recycle()
    }
  }

  private fun decodeImageThumbnail(uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { input ->
      BitmapFactory.decodeStream(input, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var inSample = 1
    while (bounds.outWidth / inSample > THUMB_MAX_PX || bounds.outHeight / inSample > THUMB_MAX_PX) {
      inSample *= 2
    }
    while (inSample <= 32) {
      try {
        val opts = BitmapFactory.Options().apply {
          inSampleSize = inSample
          inPreferredConfig = Bitmap.Config.RGB_565
        }
        return resolver.openInputStream(uri)?.use { input ->
          BitmapFactory.decodeStream(input, null, opts)
        }
      } catch (_: OutOfMemoryError) {
        inSample *= 2
      }
    }
    return null
  }

  private fun extractVideoThumbnail(uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        retriever.getScaledFrameAtTime(
          0L,
          MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
          THUMB_MAX_PX,
          THUMB_MAX_PX
        ) ?: retriever.frameAtTime
      } else {
        retriever.frameAtTime
      }
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  suspend fun readMediaBytes(item: PersonalVaultMedia): Result<ByteArray> =
    withContext(Dispatchers.IO) {
      mediaStore.readDecryptedBytes(item.blobName, aadForMedia(item.id))
    }

  suspend fun decodeBitmap(
    item: PersonalVaultMedia,
    maxPx: Int,
    preferredConfig: Bitmap.Config,
    useThumbnailOnly: Boolean = false
  ): Bitmap? = withContext(Dispatchers.IO) {
    val thumbKey = "pv_${item.id}"
    if (useThumbnailOnly) {
      mediaStore.getCachedThumbnail(thumbKey, maxPx)?.let { return@withContext it }
      if (!item.thumbBlobName.isNullOrBlank()) {
        val cached = mediaStore.decodeDownsampledBitmap(
          blobName = item.thumbBlobName,
          associatedId = aadForThumb(item.id),
          maxPx = maxPx,
          preferredConfig = Bitmap.Config.RGB_565
        )
        if (cached != null) {
          mediaStore.putCachedThumbnail(thumbKey, cached)
          return@withContext cached
        }
      }
    }
    if (item.isVideo) return@withContext null
    val bmp = mediaStore.decodeDownsampledBitmap(
      blobName = item.blobName,
      associatedId = aadForMedia(item.id),
      maxPx = maxPx,
      preferredConfig = preferredConfig
    )
    if (bmp != null && useThumbnailOnly) {
      mediaStore.putCachedThumbnail(thumbKey, bmp)
    }
    bmp
  }

  suspend fun decryptMediaToTempFile(
    item: PersonalVaultMedia,
    onProgress: ((Float) -> Unit)? = null
  ): Result<File> =
    withContext(Dispatchers.IO) {
      val ext = extensionForItem(item)
      mediaStore.decryptBlobToTempFile(item.blobName, aadForMedia(item.id), ext, onProgress)
    }

  fun shredTempPreviewFile(file: File?) {
    mediaStore.shredTempFile(file)
  }

  /**
   * Decrypts a Vault photo or video and exports it cleanly back into the public Gallery
   * (`Pictures/VaultChat` or `Movies/VaultChat`) via Android MediaStore with zero broad permissions.
   */
  suspend fun restoreMediaToGallery(
    item: PersonalVaultMedia,
    onProgress: ((Float) -> Unit)? = null
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val ext = extensionForItem(item)
        val cleanBase = item.displayName
          .substringBeforeLast('.')
          .replace(Regex("[^A-Za-z0-9._-]"), "_")
          .take(48)
          .ifBlank { if (item.isVideo) "VaultVideo" else "VaultPhoto" }
        val fileName = "${cleanBase}_${System.currentTimeMillis() % 10000}.$ext"
        val mime = item.mimeType.ifBlank {
          if (item.isVideo) "video/mp4" else "image/jpeg"
        }

        val (collection, relativeFolder) = if (item.isVideo) {
          val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
          } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
          }
          uri to "${Environment.DIRECTORY_MOVIES}/VaultChat"
        } else {
          val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
          } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
          }
          uri to "${Environment.DIRECTORY_PICTURES}/VaultChat"
        }

        val values = ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
          put(MediaStore.MediaColumns.MIME_TYPE, mime)
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeFolder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
          }
        }

        val targetUri = resolver.insert(collection, values)
          ?: error("Could not create Gallery entry")

        try {
          resolver.openOutputStream(targetUri)?.use { rawOut ->
            BufferedOutputStream(rawOut, 256 * 1024).use { out ->
              mediaStore.decryptBlobToOutputStream(
                blobName = item.blobName,
                associatedId = aadForMedia(item.id),
                output = out,
                onProgress = onProgress
              ).getOrThrow()
            }
          } ?: error("Could not write to Gallery")

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val doneValues = ContentValues().apply {
              put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(targetUri, doneValues, null, null)
          }
          relativeFolder
        } catch (e: Exception) {
          runCatching { resolver.delete(targetUri, null, null) }
          throw e
        }
      }
    }

  private fun extensionForItem(item: PersonalVaultMedia): String = when {
    item.mimeType.contains("webm", ignoreCase = true) -> "webm"
    item.mimeType.contains("3gp", ignoreCase = true) -> "3gp"
    item.mimeType.contains("mkv", ignoreCase = true) -> "mkv"
    item.mimeType.contains("png", ignoreCase = true) -> "png"
    item.mimeType.contains("webp", ignoreCase = true) -> "webp"
    item.isVideo -> "mp4"
    else -> "jpg"
  }

  suspend fun deleteMedia(itemId: String) = withContext(Dispatchers.IO) {
    val target: PersonalVaultMedia?
    mutex.withLock {
      val current = readStateLocked()
      target = current.media.firstOrNull { it.id == itemId }
      writeStateLocked(current.copy(media = current.media.filterNot { it.id == itemId }))
    }
    mediaStore.shredBlob(target?.blobName)
    mediaStore.shredBlob(target?.thumbBlobName)
    mediaStore.removeCachedThumbnail("pv_$itemId")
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
      current.media.forEach {
        mediaStore.shredBlob(it.blobName)
        mediaStore.shredBlob(it.thumbBlobName)
      }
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
  private fun aadForThumb(itemId: String) = "personal_vault_thumb:$itemId"

  companion object {
    private const val INDEX_FILE_NAME = "personal_vault_index.enc"
    private const val INDEX_AAD = "personal_vault_index_v1"
    private const val THUMB_MAX_PX = 320
    private const val THUMB_QUALITY = 72
    private const val THUMB_MAX_BYTES = 2L * 1024L * 1024L
  }
}
