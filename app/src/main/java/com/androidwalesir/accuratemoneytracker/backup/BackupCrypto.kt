package com.androidwalesir.accuratemoneytracker.backup

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based encryption for backup files: PBKDF2-HMAC-SHA256 → AES-256-GCM.
 *
 * File layout (all integers big-endian):
 * ```
 * "AMTB" | version:1 byte | iterations:int | salt:16 | iv:12 | ciphertext+tag
 * ```
 * The header is authenticated as GCM associated data, so it can't be altered without detection.
 */
object BackupCrypto {
    private val MAGIC = byteArrayOf('A'.code.toByte(), 'M'.code.toByte(), 'T'.code.toByte(), 'B'.code.toByte())
    const val VERSION: Byte = 1
    /** OWASP's 2023 recommendation for PBKDF2-HMAC-SHA256. */
    const val ITERATIONS = 600_000
    private const val SALT = 16
    private const val IV = 12
    private const val HEADER = 4 + 1 + 4 + SALT + IV

    class WrongPasswordException : Exception()
    class NotABackupException : Exception()

    fun encrypt(plain: ByteArray, password: CharArray, iterations: Int = ITERATIONS, random: SecureRandom = SecureRandom()): ByteArray {
        val salt = ByteArray(SALT).also(random::nextBytes)
        val iv = ByteArray(IV).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(iv).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    fun isBackup(data: ByteArray) = data.size > HEADER && data.copyOfRange(0, 4).contentEquals(MAGIC)

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (!isBackup(data)) throw NotABackupException()
        val buf = ByteBuffer.wrap(data)
        buf.position(4)
        if (buf.get() != VERSION) throw NotABackupException()
        val iterations = buf.getInt()
        if (iterations !in 10_000..10_000_000) throw NotABackupException()
        val salt = ByteArray(SALT).also { buf.get(it) }
        val iv = ByteArray(IV).also { buf.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        cipher.updateAAD(data, 0, HEADER)
        return try {
            cipher.doFinal(data, HEADER, data.size - HEADER)
        } catch (_: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
