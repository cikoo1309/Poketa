package com.poketa.app.core.security

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    val MAGIC = byteArrayOf('P'.code.toByte(), 'O'.code.toByte(), 'K'.code.toByte(), 'B'.code.toByte())
    const val VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val ITERATIONS = 120_000
    private const val TAG_BITS = 128
    private const val HEADER_BYTES = 4 + 1 + SALT_BYTES + IV_BYTES

    class BackupCryptoException(message: String) : Exception(message)

    fun isEncrypted(payload: ByteArray): Boolean =
        payload.size >= 4 && payload[0] == MAGIC[0] && payload[1] == MAGIC[1] &&
            payload[2] == MAGIC[2] && payload[3] == MAGIC[3]

    fun encrypt(plaintext: ByteArray, passphrase: CharArray): ByteArray {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv.size == IV_BYTES)
        val ciphertext = cipher.doFinal(plaintext)
        val out = ByteArray(HEADER_BYTES + ciphertext.size)
        MAGIC.copyInto(out, 0)
        out[4] = VERSION
        salt.copyInto(out, 5)
        iv.copyInto(out, 5 + SALT_BYTES)
        ciphertext.copyInto(out, HEADER_BYTES)
        return out
    }

    fun decrypt(payload: ByteArray, passphrase: CharArray): ByteArray {
        if (!isEncrypted(payload)) throw BackupCryptoException("Berkas cadangan tidak dikenali atau rusak")
        if (payload.size <= HEADER_BYTES + TAG_BITS / 8) throw BackupCryptoException("Berkas cadangan tidak lengkap atau rusak")
        if (payload[4] != VERSION) throw BackupCryptoException("Versi berkas cadangan tidak didukung")
        val salt = payload.copyOfRange(5, 5 + SALT_BYTES)
        val iv = payload.copyOfRange(5 + SALT_BYTES, HEADER_BYTES)
        val ciphertext = payload.copyOfRange(HEADER_BYTES, payload.size)
        return try {
            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (e: AEADBadTagException) {
            throw BackupCryptoException("Frasa sandi salah atau berkas cadangan rusak")
        } catch (e: Exception) {
            throw BackupCryptoException("Gagal membuka berkas cadangan")
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
