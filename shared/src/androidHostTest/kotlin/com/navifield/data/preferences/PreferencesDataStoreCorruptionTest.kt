package com.navifield.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.navifield.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PreferencesDataStoreCorruptionTest {
    @Test
    fun corruptedDataStoreFileRecoversSafelyViaReplaceFileCorruptionHandler() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val fileName = "corrupt_${UUID.randomUUID()}.preferences_pb"
            val target = File(context.filesDir, "datastore/$fileName")
            target.parentFile?.mkdirs()
            target.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x7F, -1, -2, 0x10))

            val dataStore = createPreferencesDataStore(context = context, fileName = fileName)
            val key = stringPreferencesKey("test_key")

            assertNull(dataStore.data.first()[key])
            dataStore.edit { it[key] = "recovered" }
            assertEquals("recovered", dataStore.data.first()[key])
            target.delete()
        }

    @Test
    fun preferencesRepositoryFallsBackCleanlyOnDataStoreIoException() =
        runTest {
            val failingStore =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw IOException("Transient read error") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                        throw IOException("Transient write error")
                }
            val repo = DataStoreAppPreferencesRepository(failingStore)
            assertNull(repo.observeServerConfig().first())
            assertEquals(ThemeMode.DARK, repo.observeThemeMode().first())
        }
}
