package com.example.data.local

import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import java.text.NumberFormat
import java.util.Base64
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PasswordHasher {

    private const val SALT_BYTES = 16
    private const val ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256

    fun generateSalt(): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        return Base64.getEncoder().encodeToString(salt)
    }

    fun hashPassword(password: String, saltBase64: String): String {
        val salt = Base64.getDecoder().decode(saltBase64)
        val (prefix, algorithm) = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            "v1" to "PBKDF2WithHmacSHA256"
        } catch (_: NoSuchAlgorithmException) {
            "v0" to "PBKDF2WithHmacSHA1"
        }
        val derived = deriveKey(password, salt, algorithm)
        return "$prefix:${Base64.getEncoder().encodeToString(derived)}"
    }

    fun verifyPassword(password: String, saltBase64: String, expectedStoredHash: String): Boolean {
        if (password.isEmpty() || saltBase64.isBlank() || expectedStoredHash.isBlank()) return false
        val parts = expectedStoredHash.split(":", limit = 2)
        if (parts.size != 2) return false
        val algorithm = when (parts[0]) {
            "v1" -> "PBKDF2WithHmacSHA256"
            "v0" -> "PBKDF2WithHmacSHA1"
            else -> return false
        }
        return runCatching {
            val salt = Base64.getDecoder().decode(saltBase64)
            val expectedBytes = Base64.getDecoder().decode(parts[1])
            val actualBytes = deriveKey(password, salt, algorithm)
            MessageDigest.isEqual(actualBytes, expectedBytes)
        }.getOrDefault(false)
    }

    private fun deriveKey(password: String, salt: ByteArray, algorithm: String): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(algorithm)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun normalizeMobileNumber(raw: String): String {
        return raw.trim().replace(Regex("[\\s\\-().]"), "")
    }

    fun isValidMobileNumber(raw: String): Boolean {
        val normalized = normalizeMobileNumber(raw)
        val digitsOnly = normalized.removePrefix("+")
        return digitsOnly.length in 9..15 && digitsOnly.all { it.isDigit() }
    }

    fun formatTsh(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US)
        return "TSh ${formatter.format(amount)}"
    }
}
