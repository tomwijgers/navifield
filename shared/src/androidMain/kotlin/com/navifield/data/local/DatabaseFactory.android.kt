package com.navifield.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.navifield.domain.dispatchers.AppDispatchers

/**
 * Creates the Android Room KMP [NavifieldDatabase] configured with [BundledSQLiteDriver].
 */
fun createNavifieldDatabase(
    context: Context,
    appDispatchers: AppDispatchers,
): NavifieldDatabase {
    val appContext = context.applicationContext
    val dbFile = appContext.getDatabasePath(NavifieldDatabase.DATABASE_NAME)
    dbFile.parentFile?.mkdirs()
    return Room.databaseBuilder<NavifieldDatabase>(
        context = appContext,
        name = dbFile.absolutePath,
    )
        .addMigrations(*ALL_NAVIFIELD_MIGRATIONS)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(appDispatchers.io)
        .build()
}
