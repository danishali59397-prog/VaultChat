package com.example.core.crypto

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.UUID

/**
 * Encrypts photos, videos, and voice notes directly into opaque `.vcb` ciphertext blobs
 * inside app-private storage (`filesDir/vault_media/`). Zero plaintext media is ever stored on disk.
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

  suspend fun saveEncryptedBytes(
    plaintextBytes: ByteArray,
    associatedId: String
  ): String = withContext(Dispatchers.IO) {
    require(plaintextBytes.size <= MAX_MEDIA_BYTES) { "Attachment exceeds 16 MB encrypted cap" }
    val fileName = "${UUID.randomUUID()}$BLOB_EXT"
    val targetFile = resolveSafeFile(fileName)
    val blob = cryptoEngine.encryptBytes(
      plaintextBytes,
      associatedId.toByteArray(StandardCharsets.UTF_8)
    )
    DataOutputStream(FileOutputStream(targetFile)).use { out ->
      out.writeInt(BLOB_MAGIC)
      out.writeInt(blob.iv.size)
      out.write(blob.iv)
      out.writeInt(blob.ciphertext.size)
      out.write(blob.ciphertext)
    }
    fileName
  }

  suspend fun importAndEncryptUri(
    uri: Uri,
    associatedId: String
  ): Result<EncryptedMediaImport> = withContext(Dispatchers.IO) {
    runCatching {
      val resolver = context.contentResolver
      val mimeType = runCatching { resolver.getType(uri) }.getOrNull() ?: "application/octet-stream"
      val displayName = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
          } else null
        }
      }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Encrypted file"

      val bytes = resolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8 * 1024)
        var total = 0
        while (true) {
          val read = input.read(chunk)
          if (read <= 0) break
          total += read
          if (total > MAX_MEDIA_BYTES) {
            throw IllegalArgumentException("Media exceeds 16 MB limit")
          }
          buffer.write(chunk, 0, read)
        }
        buffer.toByteArray()
      } ?: error("Unable to open selected file")

      val sizeBytes = bytes.size.toLong()
      val fileName = saveEncryptedBytes(bytes, associatedId)
      bytes.fill(0)
      EncryptedMediaImport(
        blobName = fileName,
        mimeType = mimeType,
        displayName = displayName,
        sizeBytes = sizeBytes
      )
    }
  }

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
      val fileName = saveEncryptedBytes(bytes, associatedId)
      bytes.fill(0)
      EncryptedMediaImport(
        blobName = fileName,
        mimeType = "image/jpeg",
        displayName = displayName,
        sizeBytes = sizeBytes
      )
    }
  }

  suspend fun readDecryptedBytes(
    blobName: String,
    associatedId: String
  ): Result<ByteArray> = withContext(Dispatchers.IO) {
    runCatching {
      val file = resolveSafeFile(blobName)
      if (!file.exists()) error("Encrypted media blob missing")
      DataInputStream(FileInputStream(file)).use { input ->
        val magic = input.readInt()
        require(magic == BLOB_MAGIC) { "Corrupted media container" }
        val ivLen = input.readInt()
        require(ivLen in 12..32) { "Invalid IV length" }
        val iv = ByteArray(ivLen)
        input.readFully(iv)
        val ctLen = input.readInt()
        require(ctLen in 1..(MAX_MEDIA_BYTES + 1024)) { "Invalid ciphertext length" }
        val ct = ByteArray(ctLen)
        input.readFully(ct)
        cryptoEngine.decryptBytes(
          CryptoEngine.EncryptedBlob(iv, ct),
          associatedId.toByteArray(StandardCharsets.UTF_8)
        )
      }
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
    runCatching {
      mediaDir.listFiles()?.forEach { file ->
        if (file.isFile) {
          overwriteAndDelete(file)
        }
      }
    }
  }

  private fun overwriteAndDelete(file: File) {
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
    private const val BLOB_EXT = ".vcb"
    private const val BLOB_MAGIC = 0x56434231 // "VCB1"
    const val MAX_MEDIA_BYTES = 16 * 1024 * 1024
  }
}
