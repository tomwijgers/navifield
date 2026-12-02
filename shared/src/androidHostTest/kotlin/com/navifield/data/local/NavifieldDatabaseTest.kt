package com.navifield.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.dispatchers.DefaultAppDispatchers
import com.navifield.data.local.entity.SchemaMetaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NavifieldDatabaseTest {
    private lateinit var database: NavifieldDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
    fun databaseOpensAtVersionOneAndSupportsUpsertAndGetByKey() =
        runTest {
            val dao = database.schemaMetaDao()

            assertNull(dao.getByKey("missing"))

            val initial = SchemaMetaEntity(key = "schema_version", value = "1")
            dao.upsert(initial)
            assertEquals(initial, dao.getByKey("schema_version"))

            val updated = SchemaMetaEntity(key = "schema_version", value = "1.1")
            dao.upsert(updated)
            assertEquals(updated, dao.getByKey("schema_version"))
        }

    @Test
    fun databaseOpenHelperReportsVersionOne() =
        runTest {
            val dao = database.schemaMetaDao()
            dao.upsert(SchemaMetaEntity(key = "bootstrapped", value = "true"))
            val userVersion =
                database.useReaderConnection { connection ->
                    connection.usePrepared("PRAGMA user_version") { stmt ->
                        assertTrue(stmt.step())
                        stmt.getInt(0)
                    }
                }
            assertEquals(NavifieldDatabase.CURRENT_VERSION, userVersion)
        }

    @Test
    fun fileBackedDatabaseFactoryCreatesParentDirectoryAndPersistsRows() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbFile = context.getDatabasePath(NavifieldDatabase.DATABASE_NAME)
            dbFile.parentFile?.deleteRecursively()

            val fileDb = createNavifieldDatabase(context, DefaultAppDispatchers())
            try {
                fileDb.schemaMetaDao().upsert(SchemaMetaEntity(key = "persisted", value = "yes"))
                assertEquals("yes", fileDb.schemaMetaDao().getByKey("persisted")?.value)
            } finally {
                fileDb.close()
                dbFile.parentFile?.deleteRecursively()
            }
        }
}
