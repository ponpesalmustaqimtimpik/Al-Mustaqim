package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Utilitas hashing & verifikasi kata sandi yang aman (fail-closed) dan pembuatan sandi acak.
 * - [hashPbkdf2]: PBKDF2WithHmacSHA256 dengan salt acak 16-byte per sandi (format default baru).
 * - [hashSha256Hex]: Kompatibilitas hash 64-hex legacy; tidak lagi dipakai untuk kredensial baru.
 * - [verifyPassword]: Perbandingan waktu-konstan (`MessageDigest.isEqual`) untuk PBKDF2 dan
 *   SHA-256 legacy. Nilai tersimpan non-hash diperlakukan gagal (fail-closed), bukan plaintext.
 */
object PasswordHasher {
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_PREFIX = "pbkdf2_sha256"
    private const val DEFAULT_ITERATIONS = 120_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val PASSWORD_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%"

    private val secureRandom = SecureRandom()

    fun isSha256Hex(value: String): Boolean =
        value.length == 64 && value.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }

    fun isPbkdf2Hash(value: String): Boolean {
        val parts = value.trim().split("$")
        if (parts.size != 4 || parts[0] != PBKDF2_PREFIX) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations !in 1..MAX_ITERATIONS) return false
        val salt = parts[2].hexToBytesOrNull() ?: return false
        val expected = parts[3].hexToBytesOrNull() ?: return false
        return salt.size >= 8 && expected.size >= 16
    }

    fun isStoredPasswordHash(value: String): Boolean {
        val stored = value.trim()
        return stored.isNotEmpty() && (isSha256Hex(stored) || isPbkdf2Hash(stored))
    }

    fun hashSha256Hex(plainText: String): String {
        if (plainText.isBlank()) return ""
        if (isSha256Hex(plainText)) return plainText.lowercase()
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest(plainText.toByteArray(Charsets.UTF_8))
            hashBytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            throw IllegalStateException("Gagal melakukan hashing kata sandi (SHA-256 tidak tersedia).", e)
        }
    }

    fun hashPbkdf2(
        plainText: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): String {
        if (plainText.isBlank()) return ""
        if (isPbkdf2Hash(plainText)) return plainText
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val derived = derivePbkdf2(plainText.toCharArray(), salt, iterations, KEY_BITS)
        return "$PBKDF2_PREFIX$$iterations$${salt.toHex()}$${derived.toHex()}"
    }

    fun verifyPassword(candidatePlain: String, storedHashOrLegacy: String): Boolean {
        val candidate = candidatePlain.trim()
        val stored = storedHashOrLegacy.trim()
        if (candidate.isEmpty() || stored.isEmpty()) return false

        return when {
            isPbkdf2Hash(stored) -> {
                val parts = stored.split("$")
                if (parts.size != 4) return false
                val iterations = parts[1].toIntOrNull() ?: return false
                val salt = parts[2].hexToBytesOrNull() ?: return false
                val expected = parts[3].hexToBytesOrNull() ?: return false
                val actual = runCatching {
                    derivePbkdf2(candidate.toCharArray(), salt, iterations, expected.size * 8)
                }.getOrNull() ?: return false
                MessageDigest.isEqual(actual, expected)
            }
            isSha256Hex(stored) -> {
                val candidateHash = runCatching { hashSha256Hex(candidate) }.getOrNull() ?: return false
                val actualBytes = candidateHash.lowercase().toByteArray(Charsets.UTF_8)
                val expectedBytes = stored.lowercase().toByteArray(Charsets.UTF_8)
                MessageDigest.isEqual(actualBytes, expectedBytes)
            }
            else -> false // Fail-closed: plaintext/non-hash stored values never authenticate.
        }
    }

    fun generateSecurePassword(length: Int = 10): String {
        val safeLen = length.coerceAtLeast(8)
        return buildString(safeLen) {
            repeat(safeLen) {
                append(PASSWORD_ALPHABET[secureRandom.nextInt(PASSWORD_ALPHABET.length)])
            }
        }
    }

    private fun derivePbkdf2(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyBits: Int
    ): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, keyBits)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length % 2 != 0 || isEmpty()) return null
        return runCatching {
            ByteArray(length / 2) { idx ->
                substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
