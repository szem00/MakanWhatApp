package com.budgetapp.voiceexpense

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.budgetapp.voiceexpense.data.PlacesKeySettings
import com.budgetapp.voiceexpense.data.ThemeSettings
import java.io.File
import java.util.UUID

fun testThemeSettings(context: Context) = ThemeSettings(testPreferences(context))

fun testPlacesKey(context: Context) = PlacesKeySettings(testPreferences(context))

/** Each store gets a file of its own, so tests never touch the app's real settings or each other's. */
private fun testPreferences(context: Context): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    produceFile = { File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb") },
)
