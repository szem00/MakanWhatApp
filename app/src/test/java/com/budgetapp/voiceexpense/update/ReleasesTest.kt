package com.budgetapp.voiceexpense.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    @Test
    fun readsTheVersionAndApkFromGitHub() {
        val release = parseLatestRelease(
            """
            {"tag_name": "v0.6.0", "name": "MakanWhat? 0.6.0", "assets": [
              {"name": "checksums.txt", "size": 90, "browser_download_url": "https://github.com/checksums.txt"},
              {"name": "MakanWhat-0.6.0.apk", "size": 9735059, "browser_download_url": "https://github.com/MakanWhat-0.6.0.apk"}
            ]}
            """,
        )
        assertEquals(Release("0.6.0", "https://github.com/MakanWhat-0.6.0.apk", 9_735_059), release)
    }

    @Test
    fun aReleaseWithoutAnApkIsNoRelease() {
        assertNull(parseLatestRelease("""{"tag_name": "v0.6.0", "assets": []}"""))
    }

    @Test
    fun versionsCompareAsNumbers() {
        assertTrue(isNewer("0.6.0", than = "0.5.1"))
        assertTrue(isNewer("0.10.0", than = "0.9.9"))
        assertTrue(isNewer("1.0", than = "0.9.9"))
        assertTrue(isNewer("0.5.1.1", than = "0.5.1"))
        assertFalse(isNewer("0.5.1", than = "0.5.1"))
        assertFalse(isNewer("0.5", than = "0.5.0"))
        assertFalse(isNewer("0.5.0", than = "0.5.1"))
    }

    @Test
    fun aTagThatIsNotAVersionIsNeverNewer() {
        assertFalse(isNewer("nightly", than = "0.5.1"))
        assertFalse(isNewer("1.0-beta", than = "0.5.1"))
    }
}
