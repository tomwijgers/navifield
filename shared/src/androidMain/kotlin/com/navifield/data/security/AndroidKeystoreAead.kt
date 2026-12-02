package com.navifield.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ANDROID_KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "navifield_secret_master_key"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val GCM_IV_LENGTH = 12
private const val GCM_TAG_BITS = 128

/**
 * AEAD cipher contract for encrypting and decrypting secret payloads.
 */
interface AeadCipher {
    fun encrypt(plaintext: ByteArray): ByteArray

    fun decrypt(payload: ByteArray): ByteArray
}

/**
 * Android Keystore AES-256-GCM implementation storing `[12-byte IV || ciphertext+tag]`.
 */
class AndroidKeystoreAead(
    private val keyAlias: String = KEY_ALIAS,
) : AeadCipher {
    private val keyLock = Any()

    override fun encrypt(plaintext: ByteArray): ByteArray =
        try {
            encryptWithCurrentKey(plaintext)
        } catch (_: GeneralSecurityException) {
            deleteKeyAlias()
            encryptWithCurrentKey(plaintext)
        } catch (_: ProviderException) {
            deleteKeyAlias()
            encryptWithCurrentKey(plaintext)
        }

    override fun decrypt(payload: ByteArray): ByteArray {
        require(payload.size > GCM_IV_LENGTH) { "Encrypted payload too short" }
        val iv = payload.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = payload.copyOfRange(GCM_IV_LENGTH, payload.size)
        return try {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (e: UnrecoverableKeyException) {
            deleteKeyAlias()
            throw e
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteKeyAlias()
            throw e
        } catch (e: InvalidKeyException) {
            deleteKeyAlias()
            throw e
        } catch (e: ProviderException) {
            deleteKeyAlias()
            throw e
        }
    }

    private fun encryptWithCurrentKey(plaintext: ByteArray): ByteArray {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        require(iv.size == GCM_IV_LENGTH) { "Unexpected GCM IV length: ${iv.size}" }
        val ciphertext = cipher.doFinal(plaintext)
        return iv + ciphertext
    }

    private fun getOrCreateSecretKey(): SecretKey =
        synchronized(keyLock) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) return existing

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE_PROVIDER)
            val spec =
                KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            generator.init(spec)
            generator.generateKey()
        }

    private fun deleteKeyAlias() {
        synchronized(keyLock) {
            runCatching {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply { load(null) }
                if (keyStore.containsAlias(keyAlias)) {
                    keyStore.deleteEntry(keyAlias)
                }
            }
        }
    }
}
