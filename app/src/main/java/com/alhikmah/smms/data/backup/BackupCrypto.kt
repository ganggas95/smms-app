package com.alhikmah.smms.data.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Passphrase encryption for `.smmsbackup` files. The unencrypted payload is a normal ZIP; the
 * encrypted container is magic + salt + IV + AES-GCM ciphertext. No passphrase is stored.
 */
object BackupCrypto {
    private val MAGIC = "SMMSBK1".toByteArray(Charsets.US_ASCII)
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size + SALT_BYTES + IV_BYTES && startsWith(bytes, MAGIC)

    fun encrypt(payload: ByteArray, passphrase: String): ByteArray {
        if (passphrase.isBlank()) throw BackupCryptoException("Passphrase tidak boleh kosong.")
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(payload)
        return MAGIC + salt + iv + ciphertext
    }

    fun decrypt(bytes: ByteArray, passphrase: String): ByteArray {
        if (!isEncrypted(bytes)) throw BackupCryptoException("File tidak terenkripsi.")
        if (passphrase.isBlank()) throw BackupCryptoException("Backup terenkripsi memerlukan passphrase.")
        val offset = MAGIC.size
        val salt = bytes.copyOfRange(offset, offset + SALT_BYTES)
        val iv = bytes.copyOfRange(offset + SALT_BYTES, offset + SALT_BYTES + IV_BYTES)
        val ciphertext = bytes.copyOfRange(offset + SALT_BYTES + IV_BYTES, bytes.size)
        return try {
            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (error: Throwable) {
            throw BackupCryptoException("Passphrase salah atau file rusak.", error)
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun startsWith(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        return prefix.indices.all { bytes[it] == prefix[it] }
    }
}
