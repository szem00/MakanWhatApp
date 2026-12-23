package com.budgetapp.voiceexpense.update

import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdaterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val newer = Release("0.6.0", "https://example.com/new.apk", 100)
    private val installed = mutableListOf<String>()
    private val clock = MovableClock()
    private val source = FakeSource()
    private lateinit var apk: File
    private lateinit var updater: Updater

    @Before
    fun setUp() {
        apk = File(folder.root, "MakanWhat.apk")
        updater = Updater(
            source = source,
            installedVersion = "0.5.1",
            apk = apk,
            openInstaller = { installed += it.readText() },
            clock = clock,
            scope = CoroutineScope(Dispatchers.Unconfined),
        )
    }

    @Test
    fun aNewerReleaseIsFound() {
        source.release = newer
        updater.check()
        assertEquals(UpdateState.Found(newer), updater.state.value)
    }

    @Test
    fun theSameVersionIsUpToDateAndItsDownloadIsDeleted() {
        apk.writeText("already installed")
        source.release = newer.copy(version = "0.5.1")
        updater.check()
        assertEquals(UpdateState.UpToDate, updater.state.value)
        assertFalse(apk.exists())
    }

    @Test
    fun automaticChecksWaitTwelveHoursAfterOneThatWorked() {
        updater.checkIfDue()
        clock.now += Duration.ofHours(11)
        updater.checkIfDue()
        assertEquals(1, source.checks)
        clock.now += Duration.ofHours(1)
        updater.checkIfDue()
        assertEquals(2, source.checks)
    }

    @Test
    fun aFailedCheckIsTriedAgainNextTime() {
        source.failure = IOException("offline")
        updater.checkIfDue()
        assertEquals(UpdateState.CheckFailed, updater.state.value)
        source.failure = null
        updater.checkIfDue()
        assertEquals(UpdateState.UpToDate, updater.state.value)
    }

    @Test
    fun updatingDownloadsThenOpensTheInstaller() {
        source.release = newer
        source.finishDownload = CompletableDeferred()
        updater.check()
        updater.update()
        assertEquals(UpdateState.Found(newer, Download.Running(40)), updater.state.value)
        assertTrue(installed.isEmpty())

        source.finishDownload.complete(Unit)
        assertEquals(UpdateState.Found(newer, Download.Done), updater.state.value)
        assertEquals(listOf("apk 1"), installed)
    }

    @Test
    fun aSecondTapOrCheckWhileDownloadingChangesNothing() {
        source.release = newer
        source.finishDownload = CompletableDeferred()
        updater.check()
        updater.update()
        updater.update()
        updater.check()
        assertEquals(1, source.downloads)
        assertEquals(1, source.checks)
        assertEquals(UpdateState.Found(newer, Download.Running(40)), updater.state.value)
    }

    @Test
    fun aFailedDownloadCanBeTriedAgain() {
        source.release = newer
        updater.check()
        source.failure = IOException("connection lost")
        updater.update()
        assertEquals(UpdateState.Found(newer, Download.Failed), updater.state.value)
        assertTrue(installed.isEmpty())

        source.failure = null
        updater.update()
        assertEquals(listOf("apk 2"), installed)
    }

    @Test
    fun installingAgainReusesTheDownloadUnlessAndroidClearedIt() {
        source.release = newer
        updater.check()
        updater.update()
        updater.update()
        assertEquals(listOf("apk 1", "apk 1"), installed)

        apk.delete()
        updater.update()
        assertEquals(listOf("apk 1", "apk 1", "apk 2"), installed)
    }

    private class MovableClock : Clock() {
        var now: Instant = Instant.parse("2026-12-23T04:00:00Z")

        override fun instant() = now
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId) = this
    }

    private class FakeSource : ReleaseSource {
        var release: Release? = null
        var failure: IOException? = null
        var finishDownload = CompletableDeferred(Unit)
        var checks = 0
        var downloads = 0

        override suspend fun latest(): Release? {
            checks++
            failure?.let { throw it }
            return release
        }

        override suspend fun download(release: Release, target: File, onProgress: (percent: Int) -> Unit) {
            downloads++
            failure?.let { throw it }
            onProgress(40)
            finishDownload.await()
            target.writeText("apk $downloads")
        }
    }
}
