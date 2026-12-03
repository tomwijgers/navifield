package com.navifield.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.File

/**
 * Creates a named Jetpack Preferences [DataStore] inside the app's private files directory.
 */
fun createPreferencesDataStore(
    context: Context,
    fileName: String,
): DataStore<Preferences> {
    val appContext = context.applicationContext
    return PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appContext.filesDir, "datastore/$fileName").also { file ->
                file.parentFile?.mkdirs()
            }
        },
    )
}
