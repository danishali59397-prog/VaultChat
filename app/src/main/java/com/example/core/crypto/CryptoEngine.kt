package com.example.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Base64
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore encryption engine using AES-256-GCM.
 *
 * Security invariants:
 * - Master key is non-exportable inside AndroidKeyStore (StrongBox when available, TEE fallback).
 * - Every encryption call generates a fresh 12-byte random IV and 128-bit GCM auth tag.
 * - Associated Data (AAD) cryptographically binds ciphertext to its logical context (message/contact ID).
 * - PINs and Duress PINs are hashed using salted PBKDF2-HMAC-SHA256 with constant-time verification.
 */
class CryptoEngine(
  private val keyAlias: String = DEFAULT_KEY_ALIAS
) {

  private val keyStore: KeyStore by lazy {
    KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
  }

  private val secureRandom = SecureRandom()

  @Synchronized
  private fun getOrCreateMasterKey(): SecretKey {
    if (keyStore.containsAlias(keyAlias)) {
      val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
      if (entry != null) return entry.secretKey
    }
    return generateMasterKey()
  }

  private fun generateMasterKey(): SecretKey {
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      try {
        generator.init(buildKeySpec(useStrongBox = true))
        return generator.generateKey()
      } catch (_: StrongBoxUnavailableException) {
        // Device lacks dedicated StrongBox SE; fall back to TEE-backed Keystore.
      } catch (_: Exception) {
        // Fallback for emulators or devices with partial StrongBox implementations.
      }
    }
    generator.init(buildKeySpec(useStrongBox = false))
    return generator.generateKey()
  }

  private fun buildKeySpec(useStrongBox: Boolean): KeyGenParameterSpec {
    val builder = KeyGenParameterSpec.Builder(
      keyAlias,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(AES_KEY_BITS)
      .setRandomizedEncryptionRequired(true)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && useStrongBox) {
      builder.setIsStrongBoxBacked(true)
    }
    return builder.build()
  }

  fun isKeyActive(): Boolean = runCatching {
    keyStore.containsAlias(keyAlias)
  }.getOrDefault(false)

  fun encryptBytes(plaintext: ByteArray, associatedData: ByteArray? = null): EncryptedBlob {
    val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
    if (associatedData != null && associatedData.isNotEmpty()) {
      cipher.updateAAD(associatedData)
    }
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext)
    return EncryptedBlob(iv = iv, ciphertext = ciphertext)
  }

  fun decryptBytes(blob: EncryptedBlob, associatedData: ByteArray? = null): ByteArray {
    val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
    val spec = GCMParameterSpec(GCM_TAG_BITS, blob.iv)
    cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), spec)
    if (associatedData != null && associatedData.isNotEmpty()) {
      cipher.updateAAD(associatedData)
    }
    return cipher.doFinal(blob.ciphertext)
  }

  /**
   * Streams arbitrary-size plaintext through chunked AES-256-GCM encryption ("VCCH" v1).
   * Only one chunk buffer (~512 KB) is allocated in RAM regardless of total file size.
   * Each chunk uses a fresh AndroidKeyStore random IV and an AAD binding context, version,
   * chunk index (prevents reordering/drops), and final-chunk flag (prevents truncation).
   */
  fun encryptChunkedStream(
    input: InputStream,
    output: OutputStream,
    associatedContext: String,
    chunkSize: Int = STREAM_CHUNK_SIZE,
    maxPlaintextBytes: Long? = null,
    onChunkWritten: ((totalPlaintextBytes: Long) -> Unit)? = null
  ): Long {
    require(chunkSize in MIN_STREAM_CHUNK_SIZE..MAX_STREAM_CHUNK_SIZE) { "Invalid chunk size" }
    val out = DataOutputStream(output)
    out.writeInt(CHUNKED_STREAM_MAGIC)
    out.writeInt(CHUNKED_STREAM_VERSION)
    out.writeInt(chunkSize)

    val masterKey = getOrCreateMasterKey()
    val readBuf = ByteArray(chunkSize)
    var nextBuf = ByteArray(chunkSize)
    var pendingLen = readUpTo(input, readBuf)
    var chunkIndex = 0L
    var totalBytes = 0L

    try {
      if (pendingLen <= 0) {
        // Empty 0-byte file still writes a single authenticated final chunk
        writeEncryptedChunk(out, masterKey, readBuf, 0, associatedContext, chunkIndex, isLast = true)
        out.flush()
        return 0L
      }

      while (pendingLen > 0) {
        totalBytes += pendingLen.toLong()
        if (maxPlaintextBytes != null && totalBytes > maxPlaintextBytes) {
          throw IllegalArgumentException("File exceeds ${maxPlaintextBytes / (1024L * 1024L)} MB limit")
        }
        val lookaheadLen = readUpTo(input, nextBuf)
        val isLast = lookaheadLen <= 0
        writeEncryptedChunk(out, masterKey, readBuf, pendingLen, associatedContext, chunkIndex, isLast)
        chunkIndex++
        onChunkWritten?.invoke(totalBytes)
        if (isLast) break
        System.arraycopy(nextBuf, 0, readBuf, 0, lookaheadLen)
        pendingLen = lookaheadLen
      }
      out.flush()
      return totalBytes
    } finally {
      readBuf.fill(0)
      nextBuf.fill(0)
    }
  }

  /**
   * Decrypts a full "VCCH" chunked AES-256-GCM stream (starting at magic header) to [output].
   */
  fun decryptChunkedStream(
    input: InputStream,
    output: OutputStream,
    associatedContext: String,
    maxPlaintextBytes: Long? = null
  ): Long {
    val dis = DataInputStream(input)
    val magic = dis.readInt()
    require(magic == CHUNKED_STREAM_MAGIC) { "Not a VCCH chunked stream" }
    return decryptChunkedStreamBody(dis, output, associatedContext, maxPlaintextBytes)
  }

  /**
   * Decrypts a "VCCH" chunked AES-256-GCM stream whose 4-byte magic header has already been read.
   */
  fun decryptChunkedStreamBody(
    dis: DataInputStream,
    output: OutputStream,
    associatedContext: String,
    maxPlaintextBytes: Long? = null
  ): Long {
    val version = dis.readInt()
    require(version == CHUNKED_STREAM_VERSION) { "Unsupported stream version: $version" }
    val chunkSize = dis.readInt()
    require(chunkSize in MIN_STREAM_CHUNK_SIZE..MAX_STREAM_CHUNK_SIZE) { "Invalid stream chunk size" }

    val masterKey = getOrCreateMasterKey()
    var chunkIndex = 0L
    var totalPlaintext = 0L

    while (true) {
      val flag = dis.readUnsignedByte()
      require(flag == 0 || flag == 1) { "Invalid chunk flag" }
      val isLast = flag == 1

      val ivLen = dis.readInt()
      require(ivLen in 12..32) { "Invalid chunk IV length" }
      val iv = ByteArray(ivLen)
      dis.readFully(iv)

      val ctLen = dis.readInt()
      val maxCtLen = chunkSize + 1024
      require(ctLen in 16..maxCtLen) { "Invalid chunk ciphertext length" }
      val ct = ByteArray(ctLen)
      dis.readFully(ct)

      val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
      cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
      val aad = buildChunkAad(associatedContext, chunkIndex, isLast)
      cipher.updateAAD(aad)
      val plain = cipher.doFinal(ct)
      try {
        totalPlaintext += plain.size.toLong()
        if (maxPlaintextBytes != null && totalPlaintext > maxPlaintextBytes) {
          throw IllegalArgumentException("Decrypted stream exceeds allowed limit")
        }
        if (plain.isNotEmpty()) output.write(plain)
      } finally {
        plain.fill(0)
        ct.fill(0)
      }
      chunkIndex++
      if (isLast) break
    }
    output.flush()
    return totalPlaintext
  }

  private fun writeEncryptedChunk(
    out: DataOutputStream,
    masterKey: SecretKey,
    buffer: ByteArray,
    length: Int,
    associatedContext: String,
    chunkIndex: Long,
    isLast: Boolean
  ) {
    val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
    cipher.init(Cipher.ENCRYPT_MODE, masterKey)
    cipher.updateAAD(buildChunkAad(associatedContext, chunkIndex, isLast))
    val iv = cipher.iv
    val ct = cipher.doFinal(buffer, 0, length)
    out.writeByte(if (isLast) 1 else 0)
    out.writeInt(iv.size)
    out.write(iv)
    out.writeInt(ct.size)
    out.write(ct)
    ct.fill(0)
  }

  private fun readUpTo(input: InputStream, dest: ByteArray): Int {
    var offset = 0
    while (offset < dest.size) {
      val read = input.read(dest, offset, dest.size - offset)
      if (read <= 0) break
      offset += read
    }
    return offset
  }

  private fun buildChunkAad(
    associatedContext: String,
    chunkIndex: Long,
    isLast: Boolean
  ): ByteArray =
    "$associatedContext|vcch:v1|idx:$chunkIndex|last:${if (isLast) 1 else 0}"
      .toByteArray(StandardCharsets.UTF_8)

  /**
   * Produces a versioned, transport-safe ciphertext envelope: "v1:<ivB64>:<ciphertextB64>"
   */
  fun encryptText(plaintext: String, associatedContext: String): String {
    val aad = associatedContext.toByteArray(StandardCharsets.UTF_8)
    val blob = encryptBytes(plaintext.toByteArray(StandardCharsets.UTF_8), aad)
    val ivB64 = Base64.encodeToString(blob.iv, Base64.NO_WRAP)
    val ctB64 = Base64.encodeToString(blob.ciphertext, Base64.NO_WRAP)
    return "$ENVELOPE_VERSION:$ivB64:$ctB64"
  }

  fun decryptText(envelope: String, associatedContext: String): Result<String> = runCatching {
    val parts = envelope.split(":")
    require(parts.size == 3 && parts[0] == ENVELOPE_VERSION) { "Invalid ciphertext envelope" }
    val iv = Base64.decode(parts[1], Base64.NO_WRAP)
    val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
    val aad = associatedContext.toByteArray(StandardCharsets.UTF_8)
    String(decryptBytes(EncryptedBlob(iv, ciphertext), aad), StandardCharsets.UTF_8)
  }

  /**
   * Generates a unique, random 256-bit AES key for per-item encryption (e.g., per-status E2EE).
   */
  fun generatePerItemAesKey(): SecretKey {
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES)
    generator.init(AES_KEY_BITS, secureRandom)
    return generator.generateKey()
  }

  /**
   * Encrypts plaintext using a dedicated per-item AES-256-GCM key ("v2:<ivB64>:<ciphertextB64>").
   */
  fun encryptTextWithKey(key: SecretKey, plaintext: String, associatedContext: String): String {
    val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val aad = associatedContext.toByteArray(StandardCharsets.UTF_8)
    if (aad.isNotEmpty()) cipher.updateAAD(aad)
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
    return "$PER_ITEM_ENVELOPE_VERSION:${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(ciphertext, Base64.NO_WRAP)}"
  }

  fun decryptTextWithKey(
    key: SecretKey,
    envelope: String,
    associatedContext: String
  ): Result<String> = runCatching {
    val parts = envelope.split(":")
    require(parts.size == 3 && parts[0] == PER_ITEM_ENVELOPE_VERSION) { "Invalid per-item envelope" }
    val iv = Base64.decode(parts[1], Base64.NO_WRAP)
    val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
    val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    val aad = associatedContext.toByteArray(StandardCharsets.UTF_8)
    if (aad.isNotEmpty()) cipher.updateAAD(aad)
    String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
  }

  /**
   * Wraps a per-item 256-bit AES key using the hardware-backed Android Keystore master key.
   */
  fun wrapDataKey(dataKey: SecretKey, associatedContext: String): String {
    val rawKey = dataKey.encoded ?: error("Key material unavailable")
    return try {
      val aad = associatedContext.toByteArray(StandardCharsets.UTF_8)
      val blob = encryptBytes(rawKey, aad)
      "$ENVELOPE_VERSION:${Base64.encodeToString(blob.iv, Base64.NO_WRAP)}:${Base64.encodeToString(blob.ciphertext, Base64.NO_WRAP)}"
    } finally {
      rawKey.fill(0)
    }
  }

  fun unwrapDataKey(wrappedEnvelope: String, associatedContext: String): Result<SecretKey> = runCatching {
    val parts = wrappedEnvelope.split(":")
    require(parts.size == 3 && parts[0] == ENVELOPE_VERSION) { "Invalid wrapped key envelope" }
    val iv = Base64.decode(parts[1], Base64.NO_WRAP)
    val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
    val aad = associatedContext.toByteArray(StandardCharsets.UTF_8)
    val rawKey = decryptBytes(EncryptedBlob(iv, ciphertext), aad)
    try {
      require(rawKey.size == 32) { "Unexpected key size" }
      SecretKeySpec(rawKey.copyOf(), KeyProperties.KEY_ALGORITHM_AES)
    } finally {
      rawKey.fill(0)
    }
  }

  /**
   * Destroys the current hardware Keystore key and generates a new key immediately,
   * rendering any residual ciphertext blobs cryptographically unrecoverable.
   */
  @Synchronized
  fun shredAndRotateMasterKey() {
    runCatching {
      if (keyStore.containsAlias(keyAlias)) {
        keyStore.deleteEntry(keyAlias)
      }
    }
    generateMasterKey()
  }

  fun generateSalt(length: Int = 16): ByteArray = ByteArray(length).also {
    secureRandom.nextBytes(it)
  }

  fun hashPin(pin: String, salt: ByteArray): ByteArray {
    val chars = pin.toCharArray()
    val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
    return try {
      SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
      chars.fill('\u0000')
    }
  }

  fun verifyPin(inputPin: String, saltB64: String, expectedHashB64: String): Boolean {
    if (saltB64.isBlank() || expectedHashB64.isBlank()) return false
    return runCatching {
      val salt = Base64.decode(saltB64, Base64.NO_WRAP)
      val expected = Base64.decode(expectedHashB64, Base64.NO_WRAP)
      val computed = hashPin(inputPin, salt)
      MessageDigest.isEqual(computed, expected)
    }.getOrDefault(false)
  }

  fun encodeB64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

  /**
   * Generates an anonymous Cryptographic Vault ID formatted as VC-XXXX-XXXX.
   */
  fun generateVaultId(): String {
    val chars = VAULT_ID_ALPHABET
    val seg1 = buildString(4) { repeat(4) { append(chars[secureRandom.nextInt(chars.length)]) } }
    val seg2 = buildString(4) { repeat(4) { append(chars[secureRandom.nextInt(chars.length)]) } }
    return "VC-$seg1-$seg2"
  }

  /**
   * Generates a deterministic human-verifiable fingerprint from a Vault ID or public key material.
   */
  fun computeFingerprint(material: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
      .digest(material.toByteArray(StandardCharsets.UTF_8))
    return digest.take(10).joinToString("") { "%02X".format(it) }
      .chunked(4)
      .joinToString(" ")
  }

  /**
   * Generates a shareable invite code (format: VCI-XXXX-XXXX) derived deterministically
   * from the user's anonymous Vault ID + fingerprint so friends can connect with zero phone/email.
   */
  fun generateInviteCode(vaultId: String): String {
    val raw = MessageDigest.getInstance("SHA-256")
      .digest("invite:$vaultId".toByteArray(StandardCharsets.UTF_8))
    val chars = VAULT_ID_ALPHABET
    val seg1 = buildString(4) { for (i in 0 until 4) append(chars[(raw[i].toInt() and 0xFF) % chars.length]) }
    val seg2 = buildString(4) { for (i in 4 until 8) append(chars[(raw[i].toInt() and 0xFF) % chars.length]) }
    return "VCI-$seg1-$seg2"
  }

  /**
   * Derives a symmetric 60-digit numeric Safety Number (12 groups of 5 digits) identical on both
   * peers' devices regardless of sort order so users can visually verify E2EE keys match.
   */
  fun computeSafetyNumber(localVaultId: String, remoteVaultId: String): String {
    val ordered = listOf(localVaultId.trim().uppercase(), remoteVaultId.trim().uppercase()).sorted()
    val localFp = computeFingerprint(ordered[0])
    val remoteFp = computeFingerprint(ordered[1])
    val digest = MessageDigest.getInstance("SHA-256")
      .digest("safety:${ordered[0]}|$localFp|${ordered[1]}|$remoteFp".toByteArray(StandardCharsets.UTF_8))
    val digits = buildString(60) {
      var seed = digest
      while (length < 60) {
        for (i in seed.indices step 2) {
          if (length >= 60) break
          val hi = seed[i].toInt() and 0xFF
          val lo = seed.getOrElse(i + 1) { 0 }.toInt() and 0xFF
          val chunk = ((hi shl 8) or lo) % 100_000
          append(chunk.toString().padStart(5, '0'))
        }
        seed = MessageDigest.getInstance("SHA-256").digest(seed)
      }
    }
    return digits.chunked(5).joinToString(" ")
  }

  fun normalizeVaultId(input: String): String {
    val trimmed = input.trim().uppercase()
    if (trimmed.isEmpty()) return ""
    val compact = trimmed.replace(Regex("[\\s_-]+"), "")
    return when {
      VAULT_ID_REGEX.matches(trimmed) -> trimmed
      compact.length == 10 && compact.startsWith("VC") && compact.all(Char::isLetterOrDigit) ->
        "VC-${compact.substring(2, 6)}-${compact.substring(6, 10)}"
      compact.length == 8 && compact.all(Char::isLetterOrDigit) ->
        "VC-${compact.substring(0, 4)}-${compact.substring(4, 8)}"
      else -> compact
    }
  }

  fun isValidVaultId(input: String): Boolean {
    val normalized = normalizeVaultId(input)
    if (normalized.isBlank()) return false
    return VAULT_ID_REGEX.matches(normalized) || RAW_VAULT_ID_REGEX.matches(normalized)
  }

  data class EncryptedBlob(
    val iv: ByteArray,
    val ciphertext: ByteArray
  ) {
    override fun equals(other: Any?): Boolean {
      if (this === other) return true
      if (other !is EncryptedBlob) return false
      return iv.contentEquals(other.iv) && ciphertext.contentEquals(other.ciphertext)
    }

    override fun hashCode(): Int {
      var result = iv.contentHashCode()
      result = 31 * result + ciphertext.contentHashCode()
      return result
    }
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val DEFAULT_KEY_ALIAS = "vaultchat_master_aes256_v1"
    private const val TRANSFORMATION_AES_GCM = "AES/GCM/NoPadding"
    private const val AES_KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val ENVELOPE_VERSION = "v1"
    private const val PER_ITEM_ENVELOPE_VERSION = "v2"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val PBKDF2_KEY_BITS = 256
    private const val VAULT_ID_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val VAULT_ID_REGEX = Regex("^VC-[A-Z0-9]{4}-[A-Z0-9]{4}$")
    private val RAW_VAULT_ID_REGEX = Regex("^[A-Z0-9][A-Z0-9-]{2,22}[A-Z0-9]$")
    const val CHUNKED_STREAM_MAGIC = 0x56434348 // "VCCH"
    const val CHUNKED_STREAM_VERSION = 1
    const val STREAM_CHUNK_SIZE = 512 * 1024 // 512 KB chunk buffer
    private const val MIN_STREAM_CHUNK_SIZE = 16 * 1024
    private const val MAX_STREAM_CHUNK_SIZE = 2 * 1024 * 1024
  }
}
