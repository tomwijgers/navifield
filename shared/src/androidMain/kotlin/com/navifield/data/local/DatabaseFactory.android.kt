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
    val dbFile = context.applicationContext.getDatabasePath(NavifieldDatabase.DATABASE_NAME)
    return Room.databaseBuilder<NavifieldDatabase>(
        context = context.applicationContext,
        name = dbFile.absolutePath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(appDispatchers.io)
        .build()
}
