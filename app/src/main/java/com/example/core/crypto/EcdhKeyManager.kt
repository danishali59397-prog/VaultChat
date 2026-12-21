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
    private const val TRANSFORMATION_AES_GCM = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val AAD_MY_ECDH_PRIV = "ecdh_priv_key_v1"
  }
}
