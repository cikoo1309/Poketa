package com.poketa.app.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    private val passphrase = "kata-sandi-kuat-123".toCharArray()

    @Test
    fun encryptThenDecrypt_roundTripsPayload() {
        val plaintext = """{"schemaVersion":1,"transactions":[{"amount":1500000}]}""".toByteArray()
        val encrypted = BackupCrypto.encrypt(plaintext, passphrase)
        assertTrue(BackupCrypto.isEncrypted(encrypted))
        assertEqualsByte(BackupCrypto.VERSION, encrypted[4])
        assertArrayEquals(plaintext, BackupCrypto.decrypt(encrypted, passphrase))
    }

    @Test
    fun encrypt_usesRandomSaltAndIvSoCiphertextsDiffer() {
        val plaintext = "data yang sama".toByteArray()
        val first = BackupCrypto.encrypt(plaintext, passphrase)
        val second = BackupCrypto.encrypt(plaintext, passphrase)
        assertNotEquals(first.toList(), second.toList())
        assertArrayEquals(plaintext, BackupCrypto.decrypt(first, passphrase))
        assertArrayEquals(plaintext, BackupCrypto.decrypt(second, passphrase))
    }

    @Test
    fun decrypt_wrongPassphraseFailsWithFriendlyException() {
        val encrypted = BackupCrypto.encrypt("rahasia".toByteArray(), passphrase)
        val error = assertThrows(BackupCrypto.BackupCryptoException::class.java) {
            BackupCrypto.decrypt(encrypted, "salah-sandi".toCharArray())
        }
        assertTrue(error.message!!.contains("Frasa sandi salah"))
    }

    @Test
    fun decrypt_tamperedCiphertextOrHeaderFails() {
        val encrypted = BackupCrypto.encrypt("rahasia".toByteArray(), passphrase)
        val tamperedCiphertext = encrypted.copyOf()
        tamperedCiphertext[tamperedCiphertext.lastIndex] = (tamperedCiphertext.last().toInt() xor 0x01).toByte()
        assertThrows(BackupCrypto.BackupCryptoException::class.java) {
            BackupCrypto.decrypt(tamperedCiphertext, passphrase)
        }

        val tamperedSalt = encrypted.copyOf()
        tamperedSalt[6] = (tamperedSalt[6].toInt() xor 0x01).toByte()
        assertThrows(BackupCrypto.BackupCryptoException::class.java) {
            BackupCrypto.decrypt(tamperedSalt, passphrase)
        }
    }

    @Test
    fun decrypt_rejectsTruncatedAndNonBackupPayloads() {
        val encrypted = BackupCrypto.encrypt("rahasia".toByteArray(), passphrase)
        assertThrows(BackupCrypto.BackupCryptoException::class.java) {
            BackupCrypto.decrypt(encrypted.copyOf(10), passphrase)
        }
        assertThrows(BackupCrypto.BackupCryptoException::class.java) {
            BackupCrypto.decrypt("bukan berkas cadangan".toByteArray(), passphrase)
        }
        assertThrows(BackupCrypto.BackupCryptoException::class.java) {
            BackupCrypto.decrypt(ByteArray(0), passphrase)
        }
        assertFalse(BackupCrypto.isEncrypted("POK".toByteArray()))
        assertFalse(BackupCrypto.isEncrypted(ByteArray(0)))
    }

    @Test
    fun decrypt_rejectsUnsupportedVersion() {
        val encrypted = BackupCrypto.encrypt("rahasia".toByteArray(), passphrase)
        val futureVersion = encrypted.copyOf()
        futureVersion[4] = 2
        val error = assertThrows(BackupCrypto.BackupCryptoException::class.java) {
            BackupCrypto.decrypt(futureVersion, passphrase)
        }
        assertTrue(error.message!!.contains("Versi"))
    }

    private fun assertEqualsByte(expected: Byte, actual: Byte) {
        assertTrue("expected $expected but was $actual", expected == actual)
    }
}
