package com.example.core.crypto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.UUID

/**
 * Encrypts photos, videos, audio, and documents directly into opaque `.vcb` ciphertext blobs
 * inside app-private storage (`filesDir/vault_media/`) using backward-compatible chunked
 * AES-256-GCM streaming ("VCCH" v1, 512 KB chunks) so large files never load into RAM at once.
 * Legacy "VCB1" single-blob containers remain readable seamlessly.
 */
class EncryptedMediaStore(
  private val context: Context,
  private val cryptoEngine: CryptoEngine
) {

  private val mediaDir: File by lazy {
    File(context.filesDir, MEDIA_DIR_NAME).apply {
      if (!exists()) mkdirs()
    }
  }

  private fun resolveSafeFile(blobName: String): File {
    val sanitized = blobName.substringAfterLast('/').substringAfterLast('\\')
    require(sanitized.isNotBlank() && sanitized.endsWith(BLOB_EXT)) { "Invalid media blob name" }
    val baseCanonical = mediaDir.canonicalFile
    val target = File(baseCanonical, sanitized).canonicalFile
    require(target.path.startsWith(baseCanonical.path + File.separator)) {
      "Media path escapes vault boundary"
    }
    return target
  }

  fun availableStorageBytes(): Long = runCatching {
    val stat = StatFs(mediaDir.absolutePath)
    stat.availableBytes
  }.getOrDefault(Long.MAX_VALUE)

  private fun queryUriDisplayName(uri: Uri, fallback: String): String = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) cursor.getString(idx) else null
      } else null
    }
  }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: fallback

  private fun queryUriSizeBytes(uri: Uri): Long = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
      } else -1L
    } ?: -1L
  }.getOrDefault(-1L)

  private fun ensureFreeSpace(estimatedBytes: Long, minFreeBytes: Long) {
    val available = availableStorageBytes()
    if (available == Long.MAX_VALUE) return
    val needed = if (estimatedBytes > 0L) estimatedBytes + minFreeBytes else minFreeBytes
    if (available < needed) {
      val freeMb = available / (1024L * 1024L)
      val keepMb = minFreeBytes / (1024L * 1024L)
      throw IllegalStateException(
        "Insufficient storage ($freeMb MB free; keep at least $keepMb MB free)"
      )
    }
  }

  /**
   * Encrypts an in-memory byte array (e.g., voice notes, stickers, compressed photos) using the
   * chunked "VCCH" v1 format so all new blobs share one streaming format.
   */
  suspend fun saveEncryptedBytes(
    plaintextBytes: ByteArray,
    associatedId: String,
    maxBytes: Long = MAX_IMAGE_BYTES
  ): String = withContext(Dispatchers.IO) {
    require(plaintextBytes.size.toLong() <= maxBytes) {
      "Attachment exceeds ${maxBytes / (1024L * 1024L)} MB limit"
    }
    ensureFreeSpace(plaintextBytes.size.toLong(), CHAT_MIN_FREE_BYTES)
    val fileName = "${UUID.randomUUID()}$BLOB_EXT"
    val targetFile = resolveSafeFile(fileName)
    val tempFile = File(mediaDir, "$fileName.tmp")
    try {
      BufferedOutputStream(FileOutputStream(tempFile), IO_BUFFER_BYTES).use { out ->
        cryptoEngine.encryptChunkedStream(
          input = ByteArrayInputStream(plaintextBytes),
          output = out,
          associatedContext = associatedId,
          maxPlaintextBytes = maxBytes
        )
      }
      if (!tempFile.renameTo(targetFile)) {
        tempFile.copyTo(targetFile, overwrite = true)
        overwriteAndDelete(tempFile)
      }
      fileName
    } catch (e: Exception) {
      overwriteAndDelete(tempFile)
      throw e
    }
  }

  /**
   * Streams any URI (image, video, audio, document, or Personal Vault import) directly to an
   * encrypted "VCCH" v1 `.vcb` file on `Dispatchers.IO` with only a single 512 KB chunk in RAM.
   *
   * @param maxBytes Optional explicit size cap (null = unlimited, guarded by [minFreeBytes] via StatFs).
   * @param minFreeBytes Minimum free device storage to preserve after import.
   */
  suspend fun importAndEncryptUri(
    uri: Uri,
    associatedId: String,
    maxBytes: Long? = DEFAULT_MAX_MEDIA_BYTES,
    minFreeBytes: Long = CHAT_MIN_FREE_BYTES
  ): Result<EncryptedMediaImport> = withContext(Dispatchers.IO) {
    val fileName = "${UUID.randomUUID()}$BLOB_EXT"
    val targetFile = resolveSafeFile(fileName)
    val tempFile = File(mediaDir, "$fileName.tmp")
    runCatching {
      val resolver = context.contentResolver
      val mimeType = runCatching { resolver.getType(uri) }.getOrNull() ?: "application/octet-stream"
      val displayName = queryUriDisplayName(uri, "Encrypted file")
      val estimatedSize = queryUriSizeBytes(uri)

      if (maxBytes != null && estimatedSize > maxBytes) {
        throw IllegalArgumentException("File exceeds ${maxBytes / (1024L * 1024L)} MB limit")
      }
      ensureFreeSpace(estimatedSize, minFreeBytes)

      var lastSpaceCheckBytes = 0L
      val totalPlaintext = resolver.openInputStream(uri)?.use { rawInput ->
        BufferedInputStream(rawInput, IO_BUFFER_BYTES).use { input ->
          BufferedOutputStream(FileOutputStream(tempFile), IO_BUFFER_BYTES).use { out ->
            cryptoEngine.encryptChunkedStream(
              input = input,
              output = out,
              associatedContext = associatedId,
              maxPlaintextBytes = maxBytes,
              onChunkWritten = { written ->
                if (written - lastSpaceCheckBytes >= STORAGE_RECHECK_INTERVAL_BYTES) {
                  lastSpaceCheckBytes = written
                  ensureFreeSpace(0L, minFreeBytes)
                }
              }
            )
          }
        }
      } ?: error("Unable to open selected file")

      if (!tempFile.renameTo(targetFile)) {
        tempFile.copyTo(targetFile, overwrite = true)
        overwriteAndDelete(tempFile)
      }

      EncryptedMediaImport(
        blobName = fileName,
        mimeType = mimeType,
        displayName = displayName,
        sizeBytes = totalPlaintext
      )
    }.onFailure {
      overwriteAndDelete(tempFile)
      if (targetFile.exists()) overwriteAndDelete(targetFile)
    }
  }

  /**
   * Imports an outgoing image either in Original / High Quality mode (streamed up to 50 MB without
   * lossy re-encoding) or in Compressed / Data Saver mode (downsampled WebP/JPEG for low-RAM speed).
   */
  suspend fun importAndCompressImageUri(
    uri: Uri,
    associatedId: String,
    sendOriginal: Boolean = false,
    maxDimensionPx: Int = 1280,
    quality: Int = 78
  ): Result<EncryptedMediaImport> = withContext(Dispatchers.IO) {
    if (sendOriginal) {
      return@withContext importAndEncryptUri(
        uri = uri,
        associatedId = associatedId,
        maxBytes = MAX_IMAGE_BYTES,
        minFreeBytes = CHAT_MIN_FREE_BYTES
      )
    }
    runCatching {
      val resolver = context.contentResolver
      val displayName = queryUriDisplayName(uri, "encrypted_image.webp")
      val estimatedSize = queryUriSizeBytes(uri)
      if (estimatedSize > MAX_IMAGE_BYTES) {
        throw IllegalArgumentException("Image exceeds 50 MB limit")
      }
      ensureFreeSpace(estimatedSize.coerceAtLeast(0L) / 2L, CHAT_MIN_FREE_BYTES)

      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      resolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, bounds)
      }
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return@runCatching importAndEncryptUri(
          uri = uri,
          associatedId = associatedId,
          maxBytes = MAX_IMAGE_BYTES,
          minFreeBytes = CHAT_MIN_FREE_BYTES
        ).getOrThrow()
      }
      var inSample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
      var bitmap: Bitmap? = null
      while (bitmap == null && inSample <= 32) {
        try {
          val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = inSample
            inPreferredConfig = Bitmap.Config.RGB_565
          }
          bitmap = resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
          }
          if (bitmap == null) break
        } catch (_: OutOfMemoryError) {
          inSample *= 2
        }
      }
      val decoded = bitmap ?: return@runCatching importAndEncryptUri(
        uri = uri,
        associatedId = associatedId,
        maxBytes = MAX_IMAGE_BYTES,
        minFreeBytes = CHAT_MIN_FREE_BYTES
      ).getOrThrow()

      val buffer = ByteArrayOutputStream()
      val (format, outMime) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Bitmap.CompressFormat.WEBP_LOSSY to "image/webp"
      } else {
        @Suppress("DEPRECATION")
        Bitmap.CompressFormat.WEBP to "image/webp"
      }
      val compressedOk = decoded.compress(format, quality.coerceIn(50, 92), buffer)
      val finalMime = if (compressedOk) outMime else {
        buffer.reset()
        decoded.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(55, 92), buffer)
        "image/jpeg"
      }
      decoded.recycle()
      val bytes = buffer.toByteArray()
      val sizeBytes = bytes.size.toLong()
      val fileName = saveEncryptedBytes(bytes, associatedId, maxBytes = MAX_IMAGE_BYTES)
      bytes.fill(0)
      EncryptedMediaImport(
        blobName = fileName,
        mimeType = finalMime,
        displayName = displayName,
        sizeBytes = sizeBytes
      )
    }
  }

  /**
   * Streams decryption of a blob (supports both "VCCH" chunked and legacy "VCB1") to [output].
   */
  private fun decryptFileToStream(
    file: File,
    associatedId: String,
    output: OutputStream,
    maxPlaintextBytes: Long? = null,
    onProgress: ((Float) -> Unit)? = null
  ): Long {
    val totalFileBytes = file.length()
    DataInputStream(BufferedInputStream(FileInputStream(file), IO_BUFFER_BYTES)).use { dis ->
      val magic = dis.readInt()
      return when (magic) {
        CryptoEngine.CHUNKED_STREAM_MAGIC -> {
          cryptoEngine.decryptChunkedStreamBody(
            dis = dis,
            output = output,
            associatedContext = associatedId,
            maxPlaintextBytes = maxPlaintextBytes,
            totalFileBytes = totalFileBytes,
            onProgress = onProgress
          )
        }
        LEGACY_BLOB_MAGIC -> {
          val ivLen = dis.readInt()
          require(ivLen in 12..32) { "Invalid IV length" }
          val iv = ByteArray(ivLen)
          dis.readFully(iv)
          val ctLen = dis.readInt()
          require(ctLen in 16..LEGACY_MAX_CIPHERTEXT_BYTES) { "Invalid ciphertext length" }
          val ct = ByteArray(ctLen)
          dis.readFully(ct)
          val plain = cryptoEngine.decryptBytes(
            CryptoEngine.EncryptedBlob(iv, ct),
            associatedId.toByteArray(StandardCharsets.UTF_8)
          )
          try {
            if (maxPlaintextBytes != null && plain.size.toLong() > maxPlaintextBytes) {
              throw IllegalArgumentException("Legacy media exceeds allowed limit")
            }
            output.write(plain)
            output.flush()
            onProgress?.invoke(1f)
            plain.size.toLong()
          } finally {
            plain.fill(0)
            ct.fill(0)
          }
        }
        else -> throw IllegalArgumentException("Corrupted media container")
      }
    }
  }

  /**
   * Decrypts a blob (either "VCCH" v1/v2 chunked or legacy "VCB1") directly to [destFile] on disk,
   * never loading the entire file into RAM.
   */
  suspend fun decryptBlobToFile(
    blobName: String,
    associatedId: String,
    destFile: File,
    maxPlaintextBytes: Long? = null,
    onProgress: ((Float) -> Unit)? = null
  ): Result<Long> = withContext(Dispatchers.IO) {
    runCatching {
      val file = resolveSafeFile(blobName)
      if (!file.exists()) error("Encrypted media blob missing")
      BufferedOutputStream(FileOutputStream(destFile), IO_BUFFER_BYTES).use { out ->
        decryptFileToStream(file, associatedId, out, maxPlaintextBytes, onProgress)
      }
    }.onFailure {
      if (destFile.exists()) overwriteAndDelete(destFile)
    }
  }

  /**
   * Streams decryption of a stored encrypted blob directly into an arbitrary [OutputStream]
   * (e.g., Android MediaStore output stream when restoring a hidden item back to public Gallery).
   */
  suspend fun decryptBlobToOutputStream(
    blobName: String,
    associatedId: String,
    output: OutputStream,
    maxPlaintextBytes: Long? = null,
    onProgress: ((Float) -> Unit)? = null
  ): Result<Long> = withContext(Dispatchers.IO) {
    runCatching {
      val file = resolveSafeFile(blobName)
      if (!file.exists()) error("Encrypted media blob missing")
      decryptFileToStream(file, associatedId, output, maxPlaintextBytes, onProgress)
    }
  }

  /**
   * Streams a stored encrypted blob (VCCH v1/v2 chunked or legacy VCB1) into a temporary file inside
   * `cacheDir` for in-app preview/playback. Caller must call [shredTempFile] on dismiss/dispose.
   */
  suspend fun decryptBlobToTempFile(
    blobName: String,
    associatedId: String,
    extension: String,
    onProgress: ((Float) -> Unit)? = null
  ): Result<File> = withContext(Dispatchers.IO) {
    val safeExt = extension.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "bin" }.take(8)
    val tempFile = File(context.cacheDir, "vc_preview_${UUID.randomUUID()}.$safeExt")
    runCatching {
      val file = resolveSafeFile(blobName)
      if (!file.exists()) error("Encrypted media blob missing")
      ensureFreeSpace(file.length().coerceAtMost(256L * 1024L * 1024L), 64L * 1024L * 1024L)
      BufferedOutputStream(FileOutputStream(tempFile), IO_BUFFER_BYTES).use { out ->
        decryptFileToStream(file, associatedId, out, maxPlaintextBytes = null, onProgress = onProgress)
      }
      tempFile
    }.onFailure {
      overwriteAndDelete(tempFile)
    }
  }

  fun shredTempFile(file: File?) {
    if (file == null) return
    runCatching {
      val cacheCanonical = context.cacheDir.canonicalFile
      val targetCanonical = file.canonicalFile
      if (targetCanonical.path.startsWith(cacheCanonical.path + File.separator)) {
        overwriteAndDelete(targetCanonical)
      }
    }
  }

  private val thumbCacheDir: File by lazy {
    File(context.cacheDir, THUMB_CACHE_DIR_NAME).apply {
      if (!exists()) mkdirs()
    }
  }

  private fun thumbCacheFile(key: String): File {
    val safeName = key.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
    return File(thumbCacheDir, "$safeName.webp")
  }

  /**
   * Reads a lightweight cached thumbnail from app-private `cacheDir/vc_thumbs/` so scrolling
   * chats and opening Personal Vault feels instant (<5ms). Automatically wiped on lock/exit.
   */
  fun getCachedThumbnail(cacheKey: String, maxPx: Int): Bitmap? = runCatching {
    val file = thumbCacheFile(cacheKey)
    if (!file.exists() || file.length() <= 0L) return null
    val opts = BitmapFactory.Options().apply {
      inPreferredConfig = Bitmap.Config.RGB_565
    }
    BitmapFactory.decodeFile(file.absolutePath, opts)
  }.getOrNull()

  fun putCachedThumbnail(cacheKey: String, bitmap: Bitmap) {
    if (bitmap.isRecycled) return
    runCatching {
      if (!thumbCacheDir.exists()) thumbCacheDir.mkdirs()
      val file = thumbCacheFile(cacheKey)
      val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Bitmap.CompressFormat.WEBP_LOSSY
      } else {
        @Suppress("DEPRECATION")
        Bitmap.CompressFormat.WEBP
      }
      BufferedOutputStream(FileOutputStream(file), 16 * 1024).use { out ->
        if (!bitmap.compress(fmt, 76, out)) {
          bitmap.compress(Bitmap.CompressFormat.JPEG, 76, out)
        }
      }
    }
  }

  fun removeCachedThumbnail(cacheKey: String) {
    runCatching {
      val file = thumbCacheFile(cacheKey)
      if (file.exists()) overwriteAndDelete(file)
    }
  }

  /**
   * Securely deletes all ephemeral decrypted preview files and cached thumbnails inside `cacheDir`.
   * Called automatically on App Lock, Panic Wipe, and ViewModel teardown.
   */
  fun clearEphemeralCaches() {
    runCatching {
      thumbCacheDir.listFiles()?.forEach { file ->
        if (file.isFile) overwriteAndDelete(file)
      }
    }
    runCatching {
      context.cacheDir.listFiles()?.forEach { file ->
        val name = file.name
        if (file.isFile && (name.startsWith("vc_preview_") || name.startsWith("vc_img_") || name.startsWith("vc_copy_"))) {
          overwriteAndDelete(file)
        }
      }
    }
  }

  /**
   * Stream-encrypts a local temporary file (e.g., a reassembled WebRTC P2P `.part` file) directly
   * into an opaque `.vcb` "VCCH" v2 blob on `Dispatchers.IO` with only a single chunk buffer in RAM.
   */
  suspend fun importAndEncryptFile(
    sourceFile: File,
    associatedId: String,
    mimeType: String,
    displayName: String,
    minFreeBytes: Long = CHAT_MIN_FREE_BYTES
  ): Result<EncryptedMediaImport> = withContext(Dispatchers.IO) {
    val fileName = "${UUID.randomUUID()}$BLOB_EXT"
    val targetFile = resolveSafeFile(fileName)
    val tempFile = File(mediaDir, "$fileName.tmp")
    runCatching {
      require(sourceFile.exists() && sourceFile.isFile) { "Received P2P file missing" }
      ensureFreeSpace(sourceFile.length(), minFreeBytes)
      val totalPlaintext = BufferedInputStream(FileInputStream(sourceFile), IO_BUFFER_BYTES).use { input ->
        BufferedOutputStream(FileOutputStream(tempFile), IO_BUFFER_BYTES).use { out ->
          cryptoEngine.encryptChunkedStream(
            input = input,
            output = out,
            associatedContext = associatedId
          )
        }
      }
      if (!tempFile.renameTo(targetFile)) {
        tempFile.copyTo(targetFile, overwrite = true)
        overwriteAndDelete(tempFile)
      }
      EncryptedMediaImport(
        blobName = fileName,
        mimeType = mimeType,
        displayName = displayName,
        sizeBytes = totalPlaintext
      )
    }.onFailure {
      overwriteAndDelete(tempFile)
      if (targetFile.exists()) overwriteAndDelete(targetFile)
    }
  }

  /**
   * Stream-copies and re-encrypts a blob under a new AAD context without holding the entire file
   * in a single ByteArray — safe for forwarding 100 MB–1 GB videos/files on 2GB–3GB RAM phones.
   */
  suspend fun copyAndReencryptBlob(
    srcBlobName: String,
    srcAssociatedId: String,
    dstAssociatedId: String,
    minFreeBytes: Long = CHAT_MIN_FREE_BYTES
  ): Result<String> = withContext(Dispatchers.IO) {
    val dstFileName = "${UUID.randomUUID()}$BLOB_EXT"
    val dstTarget = resolveSafeFile(dstFileName)
    val dstTemp = File(mediaDir, "$dstFileName.tmp")
    val plainTemp = File(context.cacheDir, "vc_copy_${UUID.randomUUID()}.tmp")
    runCatching {
      val srcFile = resolveSafeFile(srcBlobName)
      if (!srcFile.exists()) error("Source encrypted media blob missing")
      ensureFreeSpace(srcFile.length(), minFreeBytes)
      BufferedOutputStream(FileOutputStream(plainTemp), IO_BUFFER_BYTES).use { out ->
        decryptFileToStream(srcFile, srcAssociatedId, out, maxPlaintextBytes = null)
      }
      BufferedInputStream(FileInputStream(plainTemp), IO_BUFFER_BYTES).use { input ->
        BufferedOutputStream(FileOutputStream(dstTemp), IO_BUFFER_BYTES).use { out ->
          cryptoEngine.encryptChunkedStream(
            input = input,
            output = out,
            associatedContext = dstAssociatedId
          )
        }
      }
      if (!dstTemp.renameTo(dstTarget)) {
        dstTemp.copyTo(dstTarget, overwrite = true)
        overwriteAndDelete(dstTemp)
      }
      dstFileName
    }.onFailure {
      overwriteAndDelete(dstTemp)
      if (dstTarget.exists()) overwriteAndDelete(dstTarget)
    }.also {
      overwriteAndDelete(plainTemp)
    }
  }

  /**
   * Decodes a safely downsampled Bitmap for thumbnails/viewers on low-RAM (<4GB) devices.
   * - Small images (<= 6 MB blob) decode in memory with 2-pass `inSampleSize` + `RGB_565`.
   * - Large original images (up to 50 MB) stream-decrypt to a short-lived temp file inside
   *   `cacheDir`, decode with `BitmapFactory.decodeFile` + `inSampleSize`, retry on OOM, and
   *   immediately shred the temp file in `finally`.
   */
  suspend fun decodeDownsampledBitmap(
    blobName: String,
    associatedId: String,
    maxPx: Int,
    preferredConfig: Bitmap.Config = Bitmap.Config.RGB_565
  ): Bitmap? = withContext(Dispatchers.IO) {
    val file = runCatching { resolveSafeFile(blobName) }.getOrNull() ?: return@withContext null
    if (!file.exists()) return@withContext null

    if (file.length() <= INLINE_THUMB_DECODE_THRESHOLD_BYTES) {
      val bytes = readDecryptedBytes(blobName, associatedId, INLINE_THUMB_DECODE_THRESHOLD_BYTES + 1024)
        .getOrNull() ?: return@withContext null
      try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        var inSample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxPx)
        while (inSample <= 32) {
          try {
            val opts = BitmapFactory.Options().apply {
              inSampleSize = inSample
              inPreferredConfig = preferredConfig
            }
            return@withContext BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
          } catch (_: OutOfMemoryError) {
            inSample *= 2
          }
        }
        return@withContext null
      } finally {
        bytes.fill(0)
      }
    }

    // Large original image (> 6 MB): stream to temporary cache file and shred immediately
    val tempFile = File(context.cacheDir, "vc_img_${UUID.randomUUID()}.tmp")
    try {
      BufferedOutputStream(FileOutputStream(tempFile), IO_BUFFER_BYTES).use { out ->
        decryptFileToStream(file, associatedId, out, maxPlaintextBytes = MAX_IMAGE_BYTES + 1024L * 1024L)
      }
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
      var inSample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxPx)
      while (inSample <= 64) {
        try {
          val opts = BitmapFactory.Options().apply {
            inSampleSize = inSample
            inPreferredConfig = preferredConfig
          }
          return@withContext BitmapFactory.decodeFile(tempFile.absolutePath, opts)
        } catch (_: OutOfMemoryError) {
          inSample *= 2
        }
      }
      null
    } catch (_: Exception) {
      null
    } finally {
      overwriteAndDelete(tempFile)
    }
  }

  private fun computeInSampleSize(width: Int, height: Int, maxPx: Int): Int {
    var inSample = 1
    while (width / inSample > maxPx || height / inSample > maxPx) {
      inSample *= 2
    }
    return inSample
  }

  fun blobSizeBytes(blobName: String?): Long {
    if (blobName.isNullOrBlank()) return 0L
    return runCatching {
      val file = resolveSafeFile(blobName)
      if (file.exists()) file.length() else 0L
    }.getOrDefault(0L)
  }

  fun totalMediaDirBytes(): Long = runCatching {
    mediaDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
  }.getOrDefault(0L)

  suspend fun saveCompressedBitmap(
    bitmap: Bitmap,
    associatedId: String,
    displayName: String = "camera_photo.jpg",
    quality: Int = 82
  ): Result<EncryptedMediaImport> = withContext(Dispatchers.IO) {
    runCatching {
      val buffer = ByteArrayOutputStream()
      bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 95), buffer)
      val bytes = buffer.toByteArray()
      val sizeBytes = bytes.size.toLong()
      val fileName = saveEncryptedBytes(bytes, associatedId, maxBytes = MAX_IMAGE_BYTES)
      bytes.fill(0)
      EncryptedMediaImport(
        blobName = fileName,
        mimeType = "image/jpeg",
        displayName = displayName,
        sizeBytes = sizeBytes
      )
    }
  }

  /**
   * Bounded in-memory read supporting both "VCCH" v1/v2 chunked and legacy "VCB1" containers.
   * For large videos/files, use [decryptBlobToFile] or [decodeDownsampledBitmap] instead.
   */
  suspend fun readDecryptedBytes(
    blobName: String,
    associatedId: String,
    maxBytes: Long = MAX_IN_MEMORY_READ_BYTES
  ): Result<ByteArray> = withContext(Dispatchers.IO) {
    runCatching {
      val file = resolveSafeFile(blobName)
      if (!file.exists()) error("Encrypted media blob missing")
      val out = ByteArrayOutputStream()
      decryptFileToStream(file, associatedId, out, maxPlaintextBytes = maxBytes)
      out.toByteArray()
    }
  }

  suspend fun shredBlob(blobName: String?) = withContext(Dispatchers.IO) {
    if (blobName.isNullOrBlank()) return@withContext
    runCatching {
      val file = resolveSafeFile(blobName)
      if (file.exists()) {
        overwriteAndDelete(file)
      }
    }
  }

  suspend fun shredAllMedia() = withContext(Dispatchers.IO) {
    clearEphemeralCaches()
    runCatching {
      mediaDir.listFiles()?.forEach { file ->
        if (file.isFile) {
          overwriteAndDelete(file)
        }
      }
    }
  }

  private fun overwriteAndDelete(file: File) {
    if (!file.exists()) return
    runCatching {
      val len = file.length().coerceAtMost(256 * 1024).toInt()
      if (len > 0) {
        val noise = ByteArray(len)
        SecureRandom().nextBytes(noise)
        FileOutputStream(file).use { it.write(noise) }
      }
    }
    file.delete()
  }

  data class EncryptedMediaImport(
    val blobName: String,
    val mimeType: String,
    val displayName: String = "Encrypted file",
    val sizeBytes: Long = 0L
  )

  companion object {
    private const val MEDIA_DIR_NAME = "vault_media"
    private const val THUMB_CACHE_DIR_NAME = "vc_thumbs"
    private const val BLOB_EXT = ".vcb"
    private const val LEGACY_BLOB_MAGIC = 0x56434231 // "VCB1" (read-only legacy format)
    private const val LEGACY_MAX_CIPHERTEXT_BYTES = 64 * 1024 * 1024
    private const val IO_BUFFER_BYTES = 256 * 1024
    private const val INLINE_THUMB_DECODE_THRESHOLD_BYTES = 6L * 1024L * 1024L
    private const val STORAGE_RECHECK_INTERVAL_BYTES = 8L * 1024L * 1024L

    const val MAX_IMAGE_BYTES = 50L * 1024L * 1024L // 50 MB images
    const val DEFAULT_MAX_MEDIA_BYTES = 500L * 1024L * 1024L // 500 MB default videos/audio/files
    const val MAX_IN_MEMORY_READ_BYTES = 64L * 1024L * 1024L // Guard against OOM on RAM reads
    const val CHAT_MIN_FREE_BYTES = 256L * 1024L * 1024L // Keep >= 256 MB free
    const val PERSONAL_VAULT_MIN_FREE_BYTES = 512L * 1024L * 1024L // Keep >= 512 MB free
  }
}
