package com.brewledger.app.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun isNewerVersion_handlesSemverAndVPrefix() {
        assertTrue(AppUpdateManager.isNewerVersion("v1.9.0", "1.8.0"))
        assertTrue(AppUpdateManager.isNewerVersion("1.10.0", "1.9.9"))
        assertTrue(AppUpdateManager.isNewerVersion("v2.0.0", "1.9.9"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.8.1", "v1.8.0"))

        assertFalse(AppUpdateManager.isNewerVersion("v1.8.0", "1.8.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.7.3", "1.8.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.8.0", "v1.8.1"))
    }

    @Test
    fun parseReleaseInfo_extractsApkAssetAndMetadata() {
        val payload = """
            {
              "tag_name": "v1.9.0",
              "html_url": "https://github.com/PierreBesson/brewlog/releases/tag/v1.9.0",
              "body": "Added auto-updater and EN/FR/ZH translations.",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://example.com/checksums.txt"
                },
                {
                  "name": "brewlog-v1.9.0.apk",
                  "browser_download_url": "https://example.com/brewlog-v1.9.0.apk"
                }
              ]
            }
        """.trimIndent()

        val root = Json.parseToJsonElement(payload).jsonObject
        val info = AppUpdateManager.parseReleaseInfo(root)
        assertNotNull(info)
        assertEquals("1.9.0", info!!.versionName)
        assertEquals("v1.9.0", info.tagName)
        assertEquals("brewlog-v1.9.0.apk", info.apkFileName)
        assertEquals("https://example.com/brewlog-v1.9.0.apk", info.apkUrl)
    }

    @Test
    fun parseReleaseInfo_returnsNullWithoutApkAsset() {
        val payload = """
            {
              "tag_name": "v1.9.0",
              "assets": [
                {
                  "name": "notes.txt",
                  "browser_download_url": "https://example.com/notes.txt"
                }
              ]
            }
        """.trimIndent()

        val root = Json.parseToJsonElement(payload).jsonObject
        assertNull(AppUpdateManager.parseReleaseInfo(root))
    }
}
