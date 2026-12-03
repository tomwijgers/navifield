package com.navifield.domain.repository

/**
 * Hook invoked during disconnect to clear local databases and cached media directories.
 */
fun interface DisconnectCleaner {
    /**
     * Execution priority (lower values execute earlier). Background work cancellation uses [PRIORITY_CANCEL_WORK];
     * storage and cache deletion uses [PRIORITY_STORAGE].
     */
    val priority: Int
        get() = PRIORITY_STORAGE

    suspend fun clearLocalData()

    companion object {
        const val PRIORITY_CANCEL_WORK: Int = 0
        const val PRIORITY_STORAGE: Int = 100
    }
}
