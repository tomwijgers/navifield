package com.navifield.domain.repository

/**
 * Hook invoked during disconnect to clear local databases and cached media directories.
 */
fun interface DisconnectCleaner {
    suspend fun clearLocalData()
}
