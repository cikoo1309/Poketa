package com.poketa.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class CryptoManager(context: Context) {
    private val appContext = context.applicationContext

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun getOrCreateKey(): SecretKey {
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        require(iv.size == GCM_IV_BYTES)
        val ciphertext = cipher.doFinal(plaintext)
        return ByteArray(1 + GCM_IV_BYTES + ciphertext.size).also { out ->
            out[0] = FORMAT_VERSION
            iv.copyInto(out, 1)
            ciphertext.copyInto(out, 1 + GCM_IV_BYTES)
        }
    }

    fun decrypt(payload: ByteArray): ByteArray {
        require(payload.size > 1 + GCM_IV_BYTES)
        require(payload[0] == FORMAT_VERSION)
        val iv = payload.copyOfRange(1, 1 + GCM_IV_BYTES)
        val ciphertext = payload.copyOfRange(1 + GCM_IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun encryptToBase64(plaintext: ByteArray): String =
        Base64.encodeToString(encrypt(plaintext), Base64.NO_WRAP)

    fun decryptFromBase64(encoded: String): ByteArray =
        decrypt(Base64.decode(encoded, Base64.NO_WRAP))

    fun getOrCreateDatabasePassphrase(): ByteArray {
        val prefs = appContext.getSharedPreferences(SECURE_PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(DB_PASSPHRASE_KEY, null)
        if (stored != null) {
            return decryptFromBase64(stored)
        }
        val passphrase = ByteArray(32)
        SecureRandom().nextBytes(passphrase)
        val committed = prefs.edit()
            .putString(DB_PASSPHRASE_KEY, encryptToBase64(passphrase))
            .commit()
        check(committed) { "Gagal menyimpan kunci basis data terenkripsi" }
        return passphrase
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "poketa_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val FORMAT_VERSION: Byte = 1
        private const val SECURE_PREFS = "poketa_secure_store"
        private const val DB_PASSPHRASE_KEY = "db_passphrase_v1"
    }
}
