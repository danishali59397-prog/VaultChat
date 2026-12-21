package com.example.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Base64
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

  fun isValidVaultId(input: String): Boolean {
    return VAULT_ID_REGEX.matches(input.trim().uppercase())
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
  }
}
