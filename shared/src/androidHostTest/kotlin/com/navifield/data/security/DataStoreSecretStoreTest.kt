package com.navifield.data.security

import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.security.ProviderException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class DataStoreSecretStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun encryptedRoundTripPersistsNonPlaintextCiphertextAndClearsIndividually() =
        runTest {
            val dataStore = createTempDataStore("roundtrip.preferences_pb")
            val cipher = InMemoryAesGcmAead()
            val store = DataStoreSecretStore(dataStore = dataStore, aeadCipher = cipher)

            assertNull(store.getNavidromePassword())
            assertNull(store.getGeminiApiKey())

            store.saveNavidromePassword("super-secret-navi-pass")
            store.saveGeminiApiKey("AIza-secret-gemini-key")

            assertEquals("super-secret-navi-pass", store.getNavidromePassword())
            assertEquals("AIza-secret-gemini-key", store.getGeminiApiKey())

            val rawPrefs = dataStore.data.first()
            val storedPass = rawPrefs[stringPreferencesKey("encrypted_navidrome_password")]
            val storedGemini = rawPrefs[stringPreferencesKey("encrypted_gemini_api_key")]
            assertTrue(!storedPass.isNullOrBlank())
            assertTrue(!storedGemini.isNullOrBlank())
            assertNotEquals("super-secret-navi-pass", storedPass)
            assertNotEquals("AIza-secret-gemini-key", storedGemini)

            store.clearNavidromePassword()
            assertNull(store.getNavidromePassword())
            assertEquals("AIza-secret-gemini-key", store.getGeminiApiKey())

            store.clearAll()
            assertNull(store.getNavidromePassword())
            assertNull(store.getGeminiApiKey())
        }

    @Test
    fun corruptedCiphertextOrKeystoreInvalidationRecoversSafelyByClearingEntry() =
        runTest {
            val dataStore = createTempDataStore("recovery.preferences_pb")
            val originalKey = InMemoryAesGcmAead()
            val storeWithOriginalKey = DataStoreSecretStore(dataStore = dataStore, aeadCipher = originalKey)

            storeWithOriginalKey.saveNavidromePassword("pass-before-reset")
            storeWithOriginalKey.saveGeminiApiKey("gemini-before-reset")

            // Simulate Keystore key invalidation by reading with a rotated key
            val rotatedKey = InMemoryAesGcmAead()
            val storeAfterReset = DataStoreSecretStore(dataStore = dataStore, aeadCipher = rotatedKey)
            assertNull(storeAfterReset.getNavidromePassword())
            assertNull(dataStore.data.first()[stringPreferencesKey("encrypted_navidrome_password")])

            // Simulate corrupted base64/ciphertext bytes
            dataStore.edit { prefs ->
                prefs[stringPreferencesKey("encrypted_gemini_api_key")] = "not-valid-ciphertext!!!"
            }
            assertNull(storeAfterReset.getGeminiApiKey())
            assertNull(dataStore.data.first()[stringPreferencesKey("encrypted_gemini_api_key")])

            // Simulate permanent key invalidation wrapped in ProviderException -> clears entry
            val permanentProviderFailCipher =
                object : AeadCipher {
                    override fun encrypt(plaintext: ByteArray): ByteArray = originalKey.encrypt(plaintext)

                    override fun decrypt(payload: ByteArray): ByteArray =
                        throw ProviderException("Key invalidated", KeyPermanentlyInvalidatedException("biometric reset"))
                }
            val storeWithPermanentFail = DataStoreSecretStore(dataStore = dataStore, aeadCipher = permanentProviderFailCipher)
            storeWithPermanentFail.saveNavidromePassword("pass-to-clear")
            assertNull(storeWithPermanentFail.getNavidromePassword())
            assertNull(dataStore.data.first()[stringPreferencesKey("encrypted_navidrome_password")])

            // Simulate transient ProviderException (binder pressure) -> returns null WITHOUT wiping encrypted DataStore entry
            val transientProviderFailCipher =
                object : AeadCipher {
                    override fun encrypt(plaintext: ByteArray): ByteArray = originalKey.encrypt(plaintext)

                    override fun decrypt(payload: ByteArray): ByteArray =
                        throw ProviderException("Transient KeyMint binder failure")
                }
            val storeWithTransientFail = DataStoreSecretStore(dataStore = dataStore, aeadCipher = transientProviderFailCipher)
            storeWithTransientFail.saveNavidromePassword("pass-to-preserve")
            assertNull(storeWithTransientFail.getNavidromePassword())
            assertNotNull(dataStore.data.first()[stringPreferencesKey("encrypted_navidrome_password")])

            // DataStore IOException returns null safely instead of throwing uncaught
            val ioFailingDataStore =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw IOException("Disk busy") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                        throw IOException("Disk busy")
                }
            val storeWithIoFail = DataStoreSecretStore(dataStore = ioFailingDataStore, aeadCipher = originalKey)
            assertNull(storeWithIoFail.getNavidromePassword())
        }

    private fun createTempDataStore(fileName: String): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { tempFolder.newFile(fileName) },
        )

    private class InMemoryAesGcmAead : AeadCipher {
        private val secretKey: SecretKey =
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        private val random = SecureRandom()

        override fun encrypt(plaintext: ByteArray): ByteArray {
            val iv = ByteArray(12).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(plaintext)
            return iv + encrypted
        }

        override fun decrypt(payload: ByteArray): ByteArray {
            require(payload.size > 12) { "Ciphertext payload too short" }
            val iv = payload.copyOfRange(0, 12)
            val ciphertext = payload.copyOfRange(12, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            return cipher.doFinal(ciphertext)
        }
    }
}
