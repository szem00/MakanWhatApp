package com.budgetapp.voiceexpense

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.budgetapp.voiceexpense.data.AppDatabase
import com.budgetapp.voiceexpense.update.Release
import com.budgetapp.voiceexpense.update.ReleaseSource
import com.budgetapp.voiceexpense.update.Updater
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Version 0.5.1 is installed. GitHub and Android's installer are faked. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class UpdateFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<VoiceExpenseApp>()
    private val source = FakeReleaseSource()
    private val opened = CopyOnWriteArrayList<String>()

    private lateinit var database: AppDatabase
    private lateinit var apk: File
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        apk = File(app.cacheDir, "test-update.apk")
        useUpdater(Updater(source, installedVersion = "0.5.1", apk, openInstaller = { opened += it.readText() }))
    }

    @After
    fun tearDown() {
        scenario?.close()
        app.containerOverride = null
        database.close()
        apk.delete()
    }

    private fun useUpdater(updater: Updater?) {
        app.containerOverride = AppContainer(
            database = database,
            themeSettings = testThemeSettings(app),
            placesKey = testPlacesKey(app),
            createVoiceRecognizer = { FakeVoiceRecognizer() },
            updater = updater,
        )
    }

    private fun waitFor(text: String) {
        compose.waitUntilAtLeastOneExists(hasText(text), 5_000)
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("This week")
    }

    private fun openSettings() {
        compose.onNodeWithContentDescription("Budgets and settings").performClick()
        waitFor("App updates")
    }

    @Test
    fun homeOffersANewVersionThenDownloadsAndInstallsIt() {
        source.release = NEW_RELEASE
        source.finishDownload = CompletableDeferred()
        launch()

        waitFor("Version 0.6.0 is available")
        waitFor("9.7 MB download")
        compose.onNodeWithText("Update").performClick()
        waitFor("Downloading… 40%")

        source.finishDownload.complete(Unit)
        waitFor("Downloaded and ready to install")
        assertEquals(listOf("new apk"), opened)
        // For when Android's installer was cancelled.
        compose.onNodeWithText("Install").performClick()
        compose.waitUntil(5_000) { opened.size == 2 }
    }

    @Test
    fun aDownloadCarriesOnFromHomeToSettings() {
        source.release = NEW_RELEASE
        source.finishDownload = CompletableDeferred()
        launch()
        waitFor("Version 0.6.0 is available")
        compose.onNodeWithText("Update").performClick()
        waitFor("Downloading… 40%")

        openSettings()
        waitFor("Downloading… 40%")
        source.finishDownload.complete(Unit)
        waitFor("Downloaded and ready to install")
    }

    @Test
    fun aFailedDownloadCanBeTriedAgain() {
        source.release = NEW_RELEASE
        launch()
        waitFor("Version 0.6.0 is available")
        source.failure = IOException("connection lost")
        compose.onNodeWithText("Update").performClick()
        waitFor("The download failed. Check your internet and try again.")

        source.failure = null
        compose.onNodeWithText("Try again").performClick()
        waitFor("Downloaded and ready to install")
    }

    @Test
    fun settingsChecksWhenAsked() {
        source.failure = IOException("offline")
        launch()
        openSettings()
        waitFor("Couldn't check for updates. Check your internet and try again.")

        source.failure = null
        compose.onNodeWithText("Check for updates").performScrollTo().performClick()
        waitFor("You have the latest version.")

        source.release = NEW_RELEASE
        compose.onNodeWithText("Check for updates").performScrollTo().performClick()
        waitFor("Version 0.6.0 is available")
    }

    @Test
    fun aBuildThatCannotUpdateSaysWhy() {
        useUpdater(null)
        launch()
        openSettings()
        waitFor("Version $APP_VERSION")
        waitFor("This is a debug build. It's signed with a different key from the releases, so it can't update to one.")
        compose.onNodeWithText("Check for updates").assertDoesNotExist()
    }

    private class FakeReleaseSource : ReleaseSource {
        @Volatile
        var release: Release? = null

        @Volatile
        var failure: IOException? = null
        var finishDownload = CompletableDeferred(Unit)

        override suspend fun latest(): Release? {
            failure?.let { throw it }
            return release
        }

        override suspend fun download(release: Release, target: File, onProgress: (percent: Int) -> Unit) {
            failure?.let { throw it }
            onProgress(40)
            finishDownload.await()
            target.writeText("new apk")
        }
    }

    private companion object {
        val NEW_RELEASE = Release("0.6.0", "https://example.com/MakanWhat-0.6.0.apk", 9_735_059)
    }
}
