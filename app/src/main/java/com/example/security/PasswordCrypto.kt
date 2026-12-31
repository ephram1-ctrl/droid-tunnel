package com.example.security

import android.util.Base64
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardened password-based dual-layer authenticated encryption:
 * - drcfg-encrypted-v2: PBKDF2-HMAC-SHA256 (600,000 iterations, 64-byte salt -> 512-bit key material)
 *   split into two independent 256-bit keys (K1, K2) driving cascaded AES-256-GCM layers with
 *   header-bound AAD and independent random 96-bit IVs.
 * - Backward compatible decryption for drcfg-encrypted-v1 envelopes.
 */
object PasswordCrypto {
    private const val ITERATIONS = 600_000
    private const val DERIVED_BITS_V2 = 512
    private const val KEY_LENGTH_BITS_V1 = 256
    private const val SALT_BYTES_V2 = 64
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val ENVELOPE_FORMAT_V2 = "drcfg-encrypted-v2"
    private const val ENVELOPE_FORMAT_V1 = "drcfg-encrypted-v1"

    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#\$%^&*()-_=+[]{}|;:,.<>?/~"
    private const val ULTRA_ALPHABET = UPPER + LOWER + DIGITS + SYMBOLS

    const val DEFAULT_ULTRA_KEY_LENGTH = 2048

    /**
     * Generates a cryptographically random passphrase mixing uppercase letters,
     * lowercase letters, numbers, and symbols using SecureRandom.
     * Defaults to 2,048 characters (~13,000+ bits of input entropy).
     */
    fun generateStrongPassphrase(length: Int = DEFAULT_ULTRA_KEY_LENGTH): String {
        val safeLen = length.coerceAtLeast(16)
        val rng = SecureRandom()
        val chars = CharArray(safeLen)
        chars[0] = UPPER[rng.nextInt(UPPER.length)]
        chars[1] = LOWER[rng.nextInt(LOWER.length)]
        chars[2] = DIGITS[rng.nextInt(DIGITS.length)]
        chars[3] = SYMBOLS[rng.nextInt(SYMBOLS.length)]
        for (i in 4 until safeLen) {
            chars[i] = ULTRA_ALPHABET[rng.nextInt(ULTRA_ALPHABET.length)]
        }
        for (i in safeLen - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    fun estimateEntropyBits(passphrase: String): Int {
        if (passphrase.isEmpty()) return 0
        var pool = 0
        if (passphrase.any { it in 'a'..'z' }) pool += 26
        if (passphrase.any { it in 'A'..'Z' }) pool += 26
        if (passphrase.any { it in '0'..'9' }) pool += 10
        if (passphrase.any { !it.isLetterOrDigit() }) pool += 32
        if (pool == 0) pool = 1
        return (passphrase.length * (kotlin.math.ln(pool.toDouble()) / kotlin.math.ln(2.0))).toInt()
    }

    private fun deriveBytes(password: CharArray, salt: ByteArray, iterations: Int, bits: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, bits)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return derived
    }

    private fun aadBytes(format: String, iterations: Int): ByteArray =
        "$format:$iterations".toByteArray(StandardCharsets.UTF_8)

    fun encryptToEnvelope(plaintext: String, password: String): String {
        require(password.length >= 6) { "Export passphrase must be at least 6 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES_V2).also { rng.nextBytes(it) }
        val iv1 = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val iv2 = ByteArray(IV_BYTES).also { rng.nextBytes(it) }

        val pwChars = password.toCharArray()
        val material = deriveBytes(pwChars, salt, ITERATIONS, DERIVED_BITS_V2)
        pwChars.fill('\u0000')

        val key1 = SecretKeySpec(material.copyOfRange(0, 32), "AES")
        val key2 = SecretKeySpec(material.copyOfRange(32, 64), "AES")
        material.fill(0)

        val aad = aadBytes(ENVELOPE_FORMAT_V2, ITERATIONS)

        // Layer 1: Inner AES-256-GCM
        val c1 = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key1, GCMParameterSpec(GCM_TAG_BITS, iv1))
            updateAAD(aad)
        }.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))

        // Layer 2: Outer AES-256-GCM with independent key & IV
        val c2 = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key2, GCMParameterSpec(GCM_TAG_BITS, iv2))
            updateAAD(aad)
        }.doFinal(c1)

        return JSONObject().apply {
            put("format", ENVELOPE_FORMAT_V2)
            put("kdf", "PBKDF2WithHmacSHA256")
            put("iterations", ITERATIONS)
            put("cipher", "DUAL-AES-256-GCM")
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv1", Base64.encodeToString(iv1, Base64.NO_WRAP))
            put("iv2", Base64.encodeToString(iv2, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(c2, Base64.NO_WRAP))
        }.toString(2)
    }

    fun isEncryptedEnvelope(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            val fmt = JSONObject(trimmed).optString("format")
            fmt == ENVELOPE_FORMAT_V2 || fmt == ENVELOPE_FORMAT_V1
        }.getOrDefault(false)
    }

    fun decryptEnvelope(envelopeJson: String, password: String): Result<String> = runCatching {
        val obj = JSONObject(envelopeJson)
        val format = obj.optString("format")
        val iterations = obj.getInt("iterations")
        require(iterations in 10_000..2_000_000) { "Invalid KDF iteration count" }

        val salt = Base64.decode(obj.getString("salt"), Base64.NO_WRAP)
        val pwChars = password.toCharArray()

        when (format) {
            ENVELOPE_FORMAT_V2 -> {
                val iv1 = Base64.decode(obj.getString("iv1"), Base64.NO_WRAP)
                val iv2 = Base64.decode(obj.getString("iv2"), Base64.NO_WRAP)
                val c2 = Base64.decode(obj.getString("ciphertext"), Base64.NO_WRAP)

                val material = deriveBytes(pwChars, salt, iterations, DERIVED_BITS_V2)
                pwChars.fill('\u0000')
                val key1 = SecretKeySpec(material.copyOfRange(0, 32), "AES")
                val key2 = SecretKeySpec(material.copyOfRange(32, 64), "AES")
                material.fill(0)

                val aad = aadBytes(ENVELOPE_FORMAT_V2, iterations)

                val c1 = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, key2, GCMParameterSpec(GCM_TAG_BITS, iv2))
                    updateAAD(aad)
                }.doFinal(c2)

                val plainBytes = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, key1, GCMParameterSpec(GCM_TAG_BITS, iv1))
                    updateAAD(aad)
                }.doFinal(c1)

                String(plainBytes, StandardCharsets.UTF_8)
            }
            ENVELOPE_FORMAT_V1 -> {
                val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
                val ciphertext = Base64.decode(obj.getString("ciphertext"), Base64.NO_WRAP)
                val keyBytes = deriveBytes(pwChars, salt, iterations, KEY_LENGTH_BITS_V1)
                pwChars.fill('\u0000')
                val key = SecretKeySpec(keyBytes, "AES")
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            }
            else -> throw IllegalArgumentException("Unsupported encrypted format: $format")
        }
    }
}
