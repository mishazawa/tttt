package com.tttt.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Small app-wide settings kept in a DataStore. */
class AppSettings(private val dataStore: DataStore<Preferences>) {

    /** True once the owner chose "Download" or "Skip" on the first-run screen. */
    val firstRunCompleted: Flow<Boolean> = dataStore.data.map { it[FIRST_RUN_COMPLETED] ?: false }

    suspend fun completeFirstRun() {
        dataStore.edit { it[FIRST_RUN_COMPLETED] = true }
    }

    private companion object {
        val FIRST_RUN_COMPLETED = booleanPreferencesKey("first_run_completed")
    }
}
