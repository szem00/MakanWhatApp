package com.budgetapp.voiceexpense.update

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Release(val version: String, val apkUrl: String, val sizeBytes: Long)

interface ReleaseSource {
    /** Null if the latest release has no APK. */
    suspend fun latest(): Release?

    /** Replaces whatever is at [target]. */
    suspend fun download(release: Release, target: File, onProgress: (percent: Int) -> Unit)
}

/** The repo is public, so this needs no account or key. */
class GitHubReleases : ReleaseSource {
    override suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        val connection = open(LATEST_RELEASE_URL)
        try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            parseLatestRelease(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun download(release: Release, target: File, onProgress: (percent: Int) -> Unit) =
        withContext(Dispatchers.IO) {
            val connection = open(release.apkUrl)
            try {
                target.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            onProgress((copied * 100 / release.sizeBytes).toInt())
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
        }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 15_000
    }

    private companion object {
        // Leaves out drafts and pre-releases.
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/szem00/MakanWhatApp/releases/latest"
    }
}

internal fun parseLatestRelease(json: String): Release? {
    val release = JSONObject(json)
    val assets = release.getJSONArray("assets")
    val apk = (0 until assets.length())
        .map(assets::getJSONObject)
        .find { it.getString("name").endsWith(".apk") }
        ?: return null
    return Release(
        version = release.getString("tag_name").removePrefix("v"),
        apkUrl = apk.getString("browser_download_url"),
        sizeBytes = apk.getLong("size"),
    )
}

/** False if either version isn't dotted numbers, so an odd tag is never offered as an update. */
internal fun isNewer(version: String, than: String): Boolean {
    val new = versionNumbers(version) ?: return false
    val old = versionNumbers(than) ?: return false
    for (index in 0 until maxOf(new.size, old.size)) {
        val difference = new.getOrElse(index) { 0 } - old.getOrElse(index) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}

private fun versionNumbers(version: String): List<Int>? =
    version.split('.').map { it.toIntOrNull() ?: return null }
