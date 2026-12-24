package com.budgetapp.voiceexpense.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first

/**
 * Your own Places API key. It's kept on the phone because anyone can read strings out of a published
 * APK. [builtIn] is the one a debug build carries, used until a key is saved here.
 */
class PlacesKeySettings(private val dataStore: DataStore<Preferences>, private val builtIn: String = "") {
    /** Blank when there's no key. */
    suspend fun get(): String = dataStore.savedPreferences.first()[PLACES_API_KEY] ?: builtIn

    suspend fun set(key: String) {
        dataStore.edit { it[PLACES_API_KEY] = key.trim() }
    }

    private companion object {
        val PLACES_API_KEY = stringPreferencesKey("places_api_key")
    }
}
