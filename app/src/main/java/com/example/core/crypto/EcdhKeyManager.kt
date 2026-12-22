package com.example.core.crypto

import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.local.VaultPreferences
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Manages persistent ECDH P-256 (secp256r1) identity keys and per-peer AES-256-GCM wire keys
 * derived via HKDF-SHA256.
 *
 * Security separation:
 * - Local Room DB rows remain encrypted with the AndroidKeyStore master key in [CryptoEngine].
 * - Wire envelopes pushed to Firebase Realtime Database are encrypted strictly with the
 *   per-peer ECDH + HKDF-SHA256 shared key so zero plaintext ever leaves the device.
 */
class EcdhKeyManager(
  private val cryptoEngine: CryptoEngine,
  private val preferences: VaultPreferences
) {

  private val secureRandom = SecureRandom()

  @Volatile
  private var cachedKeyPair: KeyPair? = null

  @Synchronized
  private fun decodeKeyPair(privEncB64: String, pubB64: String): KeyPair? = runCatching {
    val privBytes = Base64.decode(privEncB64, Base64.NO_WRAP)
    val pubBytes = Base64.decode(pubB64, Base64.NO_WRAP)
    try {
      val kf = KeyFactory.getInstance(KEY_ALG_EC)
      val priv: PrivateKey = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
      val pub: PublicKey = kf.generatePublic(X509EncodedKeySpec(pubBytes))
      KeyPair(pub, priv)
    } finally {
      privBytes.fill(0)
    }
  }.getOrNull()

  suspend fun ensureKeyPair(): KeyPair {
    cachedKeyPair?.let { return it }
    val stored = preferences.loadMyEcdhKeyPairEncrypted()
    if (stored != null) {
      val (privEnc, pubB64) = stored
      val privRawB64 = cryptoEngine.decryptText(privEnc, AAD_MY_ECDH_PRIV).getOrNull()
      if (!privRawB64.isNullOrBlank()) {
        val loaded = decodeKeyPair(privRawB64, pubB64)
        if (loaded != null) {
          cachedKeyPair = loaded
          return loaded
        }
      }
    }
    return generateAndPersistKeyPair()
  }

  private suspend fun generateAndPersistKeyPair(): KeyPair {
    val kpg = KeyPairGenerator.getInstance(KEY_ALG_EC)
    kpg.initialize(ECGenParameterSpec(CURVE_NAME), secureRandom)
    val kp = kpg.generateKeyPair()
    val privBytes = kp.private.encoded
    val pubBytes = kp.public.encoded
    try {
      val privB64 = Base64.encodeToString(privBytes, Base64.NO_WRAP)
      val pubB64 = Base64.encodeToString(pubBytes, Base64.NO_WRAP)
      val privEnc = cryptoEngine.encryptText(privB64, AAD_MY_ECDH_PRIV)
      preferences.saveMyEcdhKeyPairEncrypted(privEnc, pubB64)
    } finally {
      privBytes.fill(0)
    }
    cachedKeyPair = kp
    return kp
  }

  suspend fun getMyPublicKeyBase64(): String {
    val stored = preferences.loadMyEcdhKeyPairEncrypted()
    if (stored != null && stored.second.isNotBlank()) return stored.second
    val kp = ensureKeyPair()
    return Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
  }

  suspend fun savePeerPublicKey(peerVaultId: String, publicKeyB64: String) {
    val cleanId = peerVaultId.trim().uppercase()
    val cleanKey = publicKeyB64.trim()
    if (cleanId.isBlank() || cleanKey.isBlank()) return
    // Validate key parses as EC public key before saving
    val parsed = parsePublicKey(cleanKey) ?: return
    val normalizedB64 = Base64.encodeToString(parsed.encoded, Base64.NO_WRAP)
    preferences.savePeerPublicKeyEncrypted(cleanId, normalizedB64)
  }

  suspend fun getPeerPublicKey(peerVaultId: String): String? {
    return preferences.loadPeerPublicKeyEncrypted(peerVaultId.trim().uppercase())
  }

  fun parsePublicKey(publicKeyB64: String): PublicKey? = runCatching {
    val raw = Base64.decode(publicKeyB64.trim(), Base64.NO_WRAP)
    val kf = KeyFactory.getInstance(KEY_ALG_EC)
    kf.generatePublic(X509EncodedKeySpec(raw))
  }.getOrNull()

  /**
   * Derives a symmetric 256-bit AES key shared between [myVaultId] and [peerVaultId]
   * using ECDH (P-256) + HKDF-SHA256.
   */
  suspend fun deriveSharedAesKey(
    myVaultId: String,
    peerVaultId: String,
    peerPublicKeyB64: String
  ): SecretKey? = runCatching {
    val myKp = ensureKeyPair()
    val peerPub = parsePublicKey(peerPublicKeyB64) ?: return@runCatching null
    val agreement = KeyAgreement.getInstance(AGREEMENT_ECDH)
    agreement.init(myKp.private)
    agreement.doPhase(peerPub, true)
    val sharedSecret = agreement.generateSecret()
    try {
      val ordered = listOf(myVaultId.trim().uppercase(), peerVaultId.trim().uppercase()).sorted()
      val salt = "${ordered[0]}|${ordered[1]}".toByteArray(StandardCharsets.UTF_8)
      val info = HKDF_INFO.toByteArray(StandardCharsets.UTF_8)
      val aesBytes = hkdfSha256(sharedSecret, salt, info, 32)
      try {
        SecretKeySpec(aesBytes.copyOf(), KeyProperties.KEY_ALGORITHM_AES)
      } finally {
        aesBytes.fill(0)
      }
    } finally {
      sharedSecret.fill(0)
    }
  }.getOrNull()

  /**
   * Encrypts plaintext into Base64(`iv[12] || ciphertext+gcmTag`).
   */
  fun encryptEnvelope(
    sharedKey: SecretKey,
    plaintext: String,
    aad: String
  ): String {
    val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
    val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
    cipher.init(Cipher.ENCRYPT_MODE, sharedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
    if (aad.isNotEmpty()) {
      cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
    }
    val ct = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
    val combined = ByteArray(iv.size + ct.size)
    System.arraycopy(iv, 0, combined, 0, iv.size)
    System.arraycopy(ct, 0, combined, iv.size, ct.size)
    ct.fill(0)
    return try {
      Base64.encodeToString(combined, Base64.NO_WRAP)
    } finally {
      combined.fill(0)
    }
  }

  /**
   * Decrypts Base64(`iv[12] || ciphertext+gcmTag`) produced by [encryptEnvelope].
   */
  fun decryptEnvelope(
    sharedKey: SecretKey,
    payloadB64: String,
    aad: String
  ): Result<String> = runCatching {
    val combined = Base64.decode(payloadB64, Base64.NO_WRAP)
    try {
      require(combined.size > IV_BYTES + 16) { "Corrupt wire payload" }
      val iv = combined.copyOfRange(0, IV_BYTES)
      val ct = combined.copyOfRange(IV_BYTES, combined.size)
      try {
        val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad.isNotEmpty()) {
          cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val plain = cipher.doFinal(ct)
        try {
          String(plain, StandardCharsets.UTF_8)
        } finally {
          plain.fill(0)
        }
      } finally {
        ct.fill(0)
      }
    } finally {
      combined.fill(0)
    }
  }

  /**
   * Sealed-sender v2 (ECIES over P-256 + HKDF-SHA256 + AES-256-GCM):
   * Generates an ephemeral P-256 keypair per message/signal so ZERO plaintext sender metadata
   * (`from`, `type`, `ts`, `ttlSec`, `silent`) appears in Firebase Realtime Database.
   *
   * Wire format (Base64 NO_WRAP):
   *   [0x02][ephPubLen:1][ephPubX509][iv:12][ciphertext+gcmTag]
   */
  suspend fun sealEnvelope(
    recipientVaultId: String,
    recipientPublicKeyB64: String,
    plaintext: String
  ): Result<String> = runCatching {
    val cleanRecipient = recipientVaultId.trim().uppercase()
    val recipientPub = parsePublicKey(recipientPublicKeyB64)
      ?: error("Invalid recipient public key")
    val kpg = KeyPairGenerator.getInstance(KEY_ALG_EC)
    kpg.initialize(ECGenParameterSpec(CURVE_NAME), secureRandom)
    val ephKp = kpg.generateKeyPair()
    val ephPubBytes = ephKp.public.encoded
    require(ephPubBytes.size in 1..255) { "Unexpected ephemeral key size" }

    val agreement = KeyAgreement.getInstance(AGREEMENT_ECDH)
    agreement.init(ephKp.private)
    agreement.doPhase(recipientPub, true)
    val sharedSecret = agreement.generateSecret()
    try {
      val aesBytes = hkdfSha256(
        ikm = sharedSecret,
        salt = SEALED_SALT.toByteArray(StandardCharsets.UTF_8),
        info = "$SEALED_INFO|$cleanRecipient".toByteArray(StandardCharsets.UTF_8),
        length = 32
      )
      val aesKey = SecretKeySpec(aesBytes, KeyProperties.KEY_ALGORITHM_AES)
      try {
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val aad = buildSealedAad(cleanRecipient, ephPubBytes)
        cipher.updateAAD(aad)
        val ct = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val out = ByteArray(2 + ephPubBytes.size + iv.size + ct.size)
        out[0] = SEALED_VERSION_BYTE
        out[1] = ephPubBytes.size.toByte()
        System.arraycopy(ephPubBytes, 0, out, 2, ephPubBytes.size)
        System.arraycopy(iv, 0, out, 2 + ephPubBytes.size, iv.size)
        System.arraycopy(ct, 0, out, 2 + ephPubBytes.size + iv.size, ct.size)
        ct.fill(0)
        try {
          Base64.encodeToString(out, Base64.NO_WRAP)
        } finally {
          out.fill(0)
        }
      } finally {
        aesBytes.fill(0)
      }
    } finally {
      sharedSecret.fill(0)
    }
  }

  /**
   * Decrypts a sealed-sender v2 payload produced by [sealEnvelope] using this device's static
   * P-256 private key in a single ECDH operation. Works even for unknown senders.
   */
  suspend fun unsealEnvelope(
    myVaultId: String,
    payloadB64: String
  ): Result<String> = runCatching {
    val cleanRecipient = myVaultId.trim().uppercase()
    val raw = Base64.decode(payloadB64.trim(), Base64.NO_WRAP)
    try {
      require(raw.size > 2 + 12 + 16 && raw[0] == SEALED_VERSION_BYTE) {
        "Unsupported sealed envelope"
      }
      val ephLen = raw[1].toInt() and 0xFF
      require(ephLen in 32..200 && raw.size > 2 + ephLen + IV_BYTES + 16) {
        "Corrupt sealed envelope header"
      }
      val ephPubBytes = raw.copyOfRange(2, 2 + ephLen)
      val ivStart = 2 + ephLen
      val iv = raw.copyOfRange(ivStart, ivStart + IV_BYTES)
      val ct = raw.copyOfRange(ivStart + IV_BYTES, raw.size)
      try {
        val kf = KeyFactory.getInstance(KEY_ALG_EC)
        val ephPub = kf.generatePublic(X509EncodedKeySpec(ephPubBytes))
        val myKp = ensureKeyPair()
        val agreement = KeyAgreement.getInstance(AGREEMENT_ECDH)
        agreement.init(myKp.private)
        agreement.doPhase(ephPub, true)
        val sharedSecret = agreement.generateSecret()
        try {
          val aesBytes = hkdfSha256(
            ikm = sharedSecret,
            salt = SEALED_SALT.toByteArray(StandardCharsets.UTF_8),
            info = "$SEALED_INFO|$cleanRecipient".toByteArray(StandardCharsets.UTF_8),
            length = 32
          )
          val aesKey = SecretKeySpec(aesBytes, KeyProperties.KEY_ALGORITHM_AES)
          try {
            val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildSealedAad(cleanRecipient, ephPubBytes))
            val plain = cipher.doFinal(ct)
            try {
              String(plain, StandardCharsets.UTF_8)
            } finally {
              plain.fill(0)
            }
          } finally {
            aesBytes.fill(0)
          }
        } finally {
          sharedSecret.fill(0)
        }
      } finally {
        ct.fill(0)
      }
    } finally {
      raw.fill(0)
    }
  }

  /**
   * Encrypts a raw binary chunk (e.g., 32 KB WebRTC DataChannel file frame) with AES-256-GCM.
   * Returns Pair(iv[12], ciphertext+tag).
   */
  fun encryptRawChunk(
    sharedKey: SecretKey,
    plainChunk: ByteArray,
    length: Int,
    aad: String
  ): Pair<ByteArray, ByteArray> {
    val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
    val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
    cipher.init(Cipher.ENCRYPT_MODE, sharedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
    if (aad.isNotEmpty()) {
      cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
    }
    val ct = cipher.doFinal(plainChunk, 0, length)
    return iv to ct
  }

  /**
   * Decrypts a raw binary chunk produced by [encryptRawChunk].
   */
  fun decryptRawChunk(
    sharedKey: SecretKey,
    iv: ByteArray,
    ct: ByteArray,
    aad: String
  ): ByteArray {
    val cipher = Cipher.getInstance(TRANSFORMATION_AES_GCM)
    cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
    if (aad.isNotEmpty()) {
      cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
    }
    return cipher.doFinal(ct)
  }

  private fun buildSealedAad(recipientVaultId: String, ephPubBytes: ByteArray): ByteArray {
    val prefix = "vc_sealed_v2|$recipientVaultId|".toByteArray(StandardCharsets.UTF_8)
    val out = ByteArray(prefix.size + ephPubBytes.size)
    System.arraycopy(prefix, 0, out, 0, prefix.size)
    System.arraycopy(ephPubBytes, 0, out, prefix.size, ephPubBytes.size)
    return out
  }

  fun clearMemoryCache() {
    cachedKeyPair = null
  }

  private fun hkdfSha256(
    ikm: ByteArray,
    salt: ByteArray,
    info: ByteArray,
    length: Int
  ): ByteArray {
    // Extract
    val prkMac = Mac.getInstance(HMAC_SHA256)
    prkMac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, HMAC_SHA256))
    val prk = prkMac.doFinal(ikm)
    try {
      // Expand (single block suffices for 32 bytes)
      val result = ByteArray(length)
      var prev = ByteArray(0)
      var offset = 0
      var counter = 1
      while (offset < length) {
        val mac = Mac.getInstance(HMAC_SHA256)
        mac.init(SecretKeySpec(prk, HMAC_SHA256))
        mac.update(prev)
        mac.update(info)
        mac.update(counter.toByte())
        prev = mac.doFinal()
        val copyLen = minOf(prev.size, length - offset)
        System.arraycopy(prev, 0, result, offset, copyLen)
        offset += copyLen
        counter++
      }
      prev.fill(0)
      return result
    } finally {
      prk.fill(0)
    }
  }

  companion object {
    private const val KEY_ALG_EC = "EC"
    private const val CURVE_NAME = "secp256r1"
    private const val AGREEMENT_ECDH = "ECDH"
    private const val HMAC_SHA256 = "HmacSHA256"
    private const val HKDF_INFO = "vaultchat-e2ee-v1"
    private const val SEALED_SALT = "vaultchat-sealed-v2"
    private const val SEALED_INFO = "vaultchat-sealed-envelope-v2"
    private const val SEALED_VERSION_BYTE: Byte = 0x02
    private const val TRANSFORMATION_AES_GCM = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val AAD_MY_ECDH_PRIV = "ecdh_priv_key_v1"
  }
}
