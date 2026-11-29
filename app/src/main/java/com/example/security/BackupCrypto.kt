package com.example.security

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    private val MAGIC_HEADER = byteArrayOf('E'.code.toByte(), 'T'.code.toByte(), 'P'.code.toByte(), '1'.code.toByte())
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun isEncryptedBackup(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC_HEADER.size + SALT_LEN + IV_LEN + 16) return false
        return MAGIC_HEADER.indices.all { bytes[it] == MAGIC_HEADER[it] }
    }

    fun encrypt(plainBytes: ByteArray, password: String): ByteArray {
        require(password.isNotEmpty()) { "Encryption password cannot be empty." }
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val key = deriveAesKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainBytes)

        return ByteBuffer.allocate(MAGIC_HEADER.size + SALT_LEN + IV_LEN + ciphertext.size)
            .put(MAGIC_HEADER)
            .put(salt)
            .put(iv)
            .put(ciphertext)
            .array()
    }

    fun decrypt(encryptedBytes: ByteArray, password: String): ByteArray {
        require(isEncryptedBackup(encryptedBytes)) { "Invalid encrypted backup format." }
        require(password.isNotEmpty()) { "Password is required to decrypt this backup." }

        val buffer = ByteBuffer.wrap(encryptedBytes)
        val header = ByteArray(MAGIC_HEADER.size)
        buffer.get(header)
        val salt = ByteArray(SALT_LEN)
        buffer.get(salt)
        val iv = ByteArray(IV_LEN)
        buffer.get(iv)
        val ciphertext = ByteArray(buffer.remaining())
        buffer.get(ciphertext)

        val key = deriveAesKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun deriveAesKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val keyBytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return SecretKeySpec(keyBytes, "AES")
    }
}
