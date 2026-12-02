package com.navifield.data.repository

import android.content.Context
import com.navifield.data.dispatchers.DefaultAppDispatchers
import com.navifield.data.local.NavifieldDatabase
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.repository.DisconnectCleaner
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Clears Room database tables and app-private offline/lookahead/cover-art cache directories on disconnect.
 */
class AndroidDisconnectCleaner(
    context: Context,
    private val database: NavifieldDatabase,
    private val dispatchers: AppDispatchers = DefaultAppDispatchers(),
) : DisconnectCleaner {
    private val appContext = context.applicationContext

    override suspend fun clearLocalData() =
        withContext(dispatchers.io) {
            database.clearAllTables()
            File(appContext.filesDir, "offline_verified").deleteRecursively()
            File(appContext.cacheDir, "lookahead_verified").deleteRecursively()
            File(appContext.cacheDir, "cover_art").deleteRecursively()
            Unit
        }
}
