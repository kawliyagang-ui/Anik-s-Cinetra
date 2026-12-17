package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic PIN hashing & verification utilities using PBKDF2-HMAC-SHA256.
 * Plaintext PINs are never persisted locally or remotely.
 */
object PinSecurityHelper {
    private const val SALT_BYTES = 16
    private const val PBKDF2_ITERATIONS = 10_000
    private const val KEY_LENGTH_BITS = 256
    private val secureRandom = SecureRandom()

    fun isValidFourDigitPin(pin: String): Boolean =
        pin.length == 4 && pin.all { it.isDigit() }

    fun isValidSixDigitPin(pin: String): Boolean =
        pin.length == 6 && pin.all { it.isDigit() }

    fun generateSaltHex(): String {
        val bytes = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(bytes)
        return bytes.toHexString()
    }

    fun generateSixDigitPin(): String {
        val code = secureRandom.nextInt(900_000) + 100_000
        return code.toString()
    }

    fun generateRecoveryCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(8) {
            repeat(8) {
                append(alphabet[secureRandom.nextInt(alphabet.length)])
            }
        }
    }

    fun hashPin(pin: String, saltHex: String): String {
        val spec = PBEKeySpec(
            pin.toCharArray(),
            saltHex.toByteArray(Charsets.UTF_8),
            PBKDF2_ITERATIONS,
            KEY_LENGTH_BITS,
        )
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded.toHexString()
        } catch (_: Throwable) {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(saltHex.toByteArray(Charsets.UTF_8))
            digest.update(pin.toByteArray(Charsets.UTF_8))
            digest.digest().toHexString()
        } finally {
            spec.clearPassword()
        }
    }

    fun verifyPin(candidatePin: String, expectedHashHex: String, saltHex: String): Boolean {
        if (candidatePin.isBlank() || expectedHashHex.isBlank() || saltHex.isBlank()) return false
        val actualHash = hashPin(candidatePin, saltHex)
        return MessageDigest.isEqual(
            actualHash.toByteArray(Charsets.UTF_8),
            expectedHashHex.toByteArray(Charsets.UTF_8),
        )
    }

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { b -> "%02x".format(b) }
}
