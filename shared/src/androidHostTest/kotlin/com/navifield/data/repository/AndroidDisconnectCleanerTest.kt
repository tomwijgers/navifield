package com.navifield.data.repository

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.local.entity.SchemaMetaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidDisconnectCleanerTest {
    private lateinit var context: Context
    private lateinit var database: NavifieldDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room.inMemoryDatabaseBuilder<NavifieldDatabase>(context = context)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun clearLocalDataWipesDatabaseTablesAndOfflineCacheDirectories() =
        runTest {
            database.schemaMetaDao().upsert(SchemaMetaEntity(key = "last_sync", value = "2026-12-02"))
            assertNotNull(database.schemaMetaDao().getByKey("last_sync"))

            val offlineDir = File(context.filesDir, "offline_verified").apply { mkdirs() }
            val lookaheadDir = File(context.cacheDir, "lookahead_verified").apply { mkdirs() }
            val coverArtDir = File(context.cacheDir, "cover_art").apply { mkdirs() }
            File(offlineDir, "trk1.flac").writeText("audio")
            File(lookaheadDir, "trk2.opus").writeText("cache")
            File(coverArtDir, "cover_1_512").writeText("art")

            val cleaner = AndroidDisconnectCleaner(context = context, database = database)
            cleaner.clearLocalData()

            assertNull(database.schemaMetaDao().getByKey("last_sync"))
            assertFalse(offlineDir.exists())
            assertFalse(lookaheadDir.exists())
            // cover_art directory is managed exclusively by CoverArtCacheManager so live DiskLruCache is not broken
            assertTrue(coverArtDir.exists())
        }
}
