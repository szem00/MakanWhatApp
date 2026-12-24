package com.budgetapp.voiceexpense.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlacesKeySettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy {
        PreferenceDataStoreFactory.create(produceFile = { File(folder.root, "test.preferences_pb") })
    }

    @Test
    fun thereIsNoKeyToStartWith() = runBlocking {
        assertEquals("", PlacesKeySettings(store).get())
    }

    @Test
    fun aKeySavedInADebugBuildIsStillThereInARelease() = runBlocking {
        val debug = PlacesKeySettings(store, builtIn = "built-in")
        assertEquals("built-in", debug.get())
        debug.set(debug.get())

        assertEquals("built-in", PlacesKeySettings(store).get())
    }

    @Test
    fun aSavedKeyReplacesTheBuiltInOneAndCanBeCleared() = runBlocking {
        val settings = PlacesKeySettings(store, builtIn = "built-in")
        settings.set(" pasted\n")
        assertEquals("pasted", settings.get())

        settings.set("")
        assertEquals("", settings.get())
    }
}
