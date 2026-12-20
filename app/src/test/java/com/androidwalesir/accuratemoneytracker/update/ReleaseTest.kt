package com.androidwalesir.accuratemoneytracker.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    private val apk = "https://github.com/harshal20m/accurate-money-tracker/releases/download/v0.3.0/app-github-release.apk"
    private fun json(url: String = apk, name: String = "app-github-release.apk") =
        """{"tag_name":"v0.3.0","html_url":"https://github.com/harshal20m/accurate-money-tracker/releases/tag/v0.3.0",
        "body":"**Please update**\r\n\r\n- Fixed: the `app` crashed\r\n- New: a **dot**\r\n\r\nSHA-256: abc","assets":[{"name":"notes.txt","browser_download_url":"x"},{"name":"$name","browser_download_url":"$url"}]}"""

    @Test fun readsTheRelease() {
        val r = Release.parse(json())!!
        assertEquals("0.3.0", r.version)
        assertEquals(apk, r.url)
        assertEquals(listOf("Fixed: the app crashed", "New: a dot"), r.notes)
    }

    @Test fun onlyLinksToOurReleases() {
        val page = "https://github.com/harshal20m/accurate-money-tracker/releases/tag/v0.3.0"
        assertEquals(page, Release.parse(json(url = "https://evil.example/app-github-release.apk"))!!.url)
        assertEquals("another edition has other data", page, Release.parse(json(name = "app-foss-release.apk"))!!.url)
        assertNull(Release.parse("<html>"))
        assertNull(Release.parse("""{"message":"rate limit"}"""))
    }

    @Test fun comparesVersionsAsNumbers() {
        assertTrue(Release.isNewer("0.2.10", "0.2.9-github"))
        assertTrue(Release.isNewer("1.0", "0.9.9"))
        assertFalse(Release.isNewer("0.2.2", "0.2.2-github-debug"))
        assertFalse(Release.isNewer("0.2", "0.2.0"))
        assertFalse(Release.isNewer("0.2.1", "0.2.2-github"))
    }
}
