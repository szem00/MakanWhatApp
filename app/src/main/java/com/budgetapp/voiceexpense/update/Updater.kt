package com.budgetapp.voiceexpense.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UpdateState {
    data object NotChecked : UpdateState

    data object Checking : UpdateState

    data object CheckFailed : UpdateState

    data object UpToDate : UpdateState

    data class Found(val release: Release, val download: Download = Download.NotStarted) : UpdateState
}

sealed interface Download {
    data object NotStarted : Download

    data class Running(val percent: Int) : Download

    data object Failed : Download

    data object Done : Download
}

/**
 * Finds, downloads and hands over new versions. There's one for the whole app, so a download carries
 * on while you move between screens.
 */
class Updater(
    private val source: ReleaseSource,
    private val installedVersion: String,
    private val apk: File,
    private val openInstaller: (File) -> Unit,
    private val clock: Clock = Clock.systemUTC(),
    private val scope: CoroutineScope = MainScope(),
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.NotChecked)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var job: Job? = null
    private var lastChecked: Instant? = null

    /** For checking without being asked. A failed check doesn't count, so the next call tries again. */
    fun checkIfDue() {
        val due = lastChecked?.let { Duration.between(it, clock.instant()) >= CHECK_INTERVAL } ?: true
        if (due) check()
    }

    fun check() {
        // An update already found stays on offer, so checking can't throw away its download.
        if (job?.isActive == true || _state.value is UpdateState.Found) return
        _state.value = UpdateState.Checking
        job = scope.launch {
            _state.value = try {
                val latest = source.latest()
                lastChecked = clock.instant()
                if (latest != null && isNewer(latest.version, than = installedVersion)) {
                    UpdateState.Found(latest)
                } else {
                    // Left over from installing the version that's running now.
                    apk.delete()
                    UpdateState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.CheckFailed
            }
        }
    }

    /** Downloads the update, then opens Android's installer, which asks before installing. */
    fun update() {
        val found = _state.value as? UpdateState.Found ?: return
        when (found.download) {
            is Download.Running -> Unit
            // Android clears the cache when storage runs low.
            Download.Done -> if (apk.exists()) openInstaller(apk) else download(found)
            Download.NotStarted, Download.Failed -> download(found)
        }
    }

    private fun download(found: UpdateState.Found) {
        _state.value = found.copy(download = Download.Running(0))
        job = scope.launch {
            try {
                source.download(found.release, apk) { percent ->
                    _state.value = found.copy(download = Download.Running(percent))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = found.copy(download = Download.Failed)
                return@launch
            }
            _state.value = found.copy(download = Download.Done)
            // Android ignores this if you've left the app, so the Install button covers coming back.
            openInstaller(apk)
        }
    }

    companion object {
        private val CHECK_INTERVAL = Duration.ofHours(12)

        fun create(context: Context, installedVersion: String) = Updater(
            source = GitHubReleases(),
            installedVersion = installedVersion,
            apk = File(context.cacheDir, "updates/MakanWhat.apk"),
            openInstaller = { openInstaller(context, it) },
        )
    }
}

private fun openInstaller(context: Context, apk: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
