package com.trilogy.workspace.cloud

import android.util.Base64
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Enkripsi & Dekripsi Client-Side `TWENC1` (PBKDF2-HMAC-SHA256 + Fernet).
 * 100% kompatibel dengan `shell/cloud/crypto.py` dan `android_mvp/crypto.js`.
 *
 * Format blob (sebelum base64):
 *   "TWENC1\n" (7 byte) + salt (16 byte) + Fernet URL-safe base64 token (ASCII)
 */
object TwEncCrypto {
    private val MAGIC = "TWENC1\n".toByteArray(Charsets.UTF_8)
    private const val SALT_LEN = 16
    private const val ITERATIONS = 150_000
    private const val FERNET_VERSION: Byte = 0x80.toByte()
    private val keyCache = ConcurrentHashMap<String, Pair<ByteArray, ByteArray>>()

    private fun deriveKeys(passphrase: String, salt: ByteArray): Pair<ByteArray, ByteArray> {
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        val cacheKey = "${passphrase.hashCode()}|${passphrase.length}|$saltHex"
        keyCache[cacheKey]?.let { return it }
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val rawKey = factory.generateSecret(spec).encoded
        val signingKey = rawKey.copyOfRange(0, 16)
        val encryptionKey = rawKey.copyOfRange(16, 32)
        val pair = signingKey to encryptionKey
        keyCache[cacheKey] = pair
        return pair
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    fun encryptJsonToBase64(jsonText: String, passphrase: String): String {
        require(passphrase.isNotEmpty()) { "Passphrase enkripsi tidak boleh kosong." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
        val iv = ByteArray(16).also { rng.nextBytes(it) }
        val (signingKey, encryptionKey) = deriveKeys(passphrase, salt)

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(encryptionKey, "AES"), IvParameterSpec(iv))
        val ciphertext = cipher.doFinal(jsonText.toByteArray(Charsets.UTF_8))

        val tsSeconds = System.currentTimeMillis() / 1000L
        val body = ByteBuffer.allocate(1 + 8 + 16 + ciphertext.size)
            .put(FERNET_VERSION)
            .putLong(tsSeconds)
            .put(iv)
            .put(ciphertext)
            .array()

        val sig = hmacSha256(signingKey, body)
        val tokenRaw = ByteArray(body.size + sig.size)
        System.arraycopy(body, 0, tokenRaw, 0, body.size)
        System.arraycopy(sig, 0, tokenRaw, body.size, sig.size)

        val tokenAscii = Base64.encodeToString(tokenRaw, Base64.URL_SAFE or Base64.NO_WRAP)
            .toByteArray(Charsets.US_ASCII)

        val blob = ByteArray(MAGIC.size + SALT_LEN + tokenAscii.size)
        System.arraycopy(MAGIC, 0, blob, 0, MAGIC.size)
        System.arraycopy(salt, 0, blob, MAGIC.size, SALT_LEN)
        System.arraycopy(tokenAscii, 0, blob, MAGIC.size + SALT_LEN, tokenAscii.size)
        return Base64.encodeToString(blob, Base64.NO_WRAP)
    }

    fun decryptJsonFromBase64(b64: String, passphrase: String): String {
        require(passphrase.isNotEmpty()) { "Passphrase enkripsi wajib diisi." }
        val blob = Base64.decode(b64.trim(), Base64.DEFAULT)
        require(blob.size > MAGIC.size + SALT_LEN) { "Blob terenkripsi rusak." }
        for (i in MAGIC.indices) {
            require(blob[i] == MAGIC[i]) { "Format enkripsi bukan TWENC1." }
        }
        val salt = blob.copyOfRange(MAGIC.size, MAGIC.size + SALT_LEN)
        val tokenAscii = String(blob.copyOfRange(MAGIC.size + SALT_LEN, blob.size), Charsets.US_ASCII)
        val tokenRaw = Base64.decode(tokenAscii, Base64.URL_SAFE or Base64.NO_WRAP)
        require(tokenRaw.size >= 1 + 8 + 16 + 16 + 32) { "Token Fernet tidak valid." }
        require(tokenRaw[0] == FERNET_VERSION) { "Versi Fernet tidak didukung." }

        val (signingKey, encryptionKey) = deriveKeys(passphrase, salt)
        val body = tokenRaw.copyOfRange(0, tokenRaw.size - 32)
        val expectedHmac = tokenRaw.copyOfRange(tokenRaw.size - 32, tokenRaw.size)
        val actualHmac = hmacSha256(signingKey, body)
        require(MessageDigest.isEqual(actualHmac, expectedHmac)) { "Passphrase salah atau data korup." }

        val iv = body.copyOfRange(9, 25)
        val ciphertext = body.copyOfRange(25, body.size)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(encryptionKey, "AES"), IvParameterSpec(iv))
        val plain = cipher.doFinal(ciphertext)
        return String(plain, Charsets.UTF_8)
    }
}
