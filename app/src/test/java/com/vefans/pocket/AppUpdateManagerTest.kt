package com.vefans.pocket

import com.vefans.pocket.data.update.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun normalizeVersion_stripsPrefixesAndSuffixes() {
        assertEquals("1.5.0", AppUpdateManager.normalizeVersion("v1.5.0"))
        assertEquals("2.0.1", AppUpdateManager.normalizeVersion(" V2.0.1-beta.1 "))
        assertEquals("1.4.0", AppUpdateManager.normalizeVersion("1.4.0+build6"))
    }

    @Test
    fun isRemoteVersionNewer_comparesSemverCorrectly() {
        assertTrue(AppUpdateManager.isRemoteVersionNewer("1.1.2", "v1.2"))
        assertFalse(AppUpdateManager.isRemoteVersionNewer("1.2", "v1.2.0"))
        assertTrue(AppUpdateManager.isRemoteVersionNewer("1.4.0", "1.4.1"))
        assertTrue(AppUpdateManager.isRemoteVersionNewer("1.4.0", "v1.5.0"))
        assertTrue(AppUpdateManager.isRemoteVersionNewer("1.4.0", "2.0.0"))
        assertTrue(AppUpdateManager.isRemoteVersionNewer("1.9.0", "1.10.0"))
        assertTrue(AppUpdateManager.isRemoteVersionNewer("1.4", "1.4.1"))

        assertFalse(AppUpdateManager.isRemoteVersionNewer("1.4.0", "1.4.0"))
        assertFalse(AppUpdateManager.isRemoteVersionNewer("1.4.0", "v1.4.0"))
        assertFalse(AppUpdateManager.isRemoteVersionNewer("1.4.0", "1.3.9"))
        assertFalse(AppUpdateManager.isRemoteVersionNewer("2.0.0", "1.99.99"))
    }

    @Test
    fun formatBytes_formatsKilobytesAndMegabytes() {
        assertEquals("", AppUpdateManager.formatBytes(0L))
        assertEquals("512 KB", AppUpdateManager.formatBytes(512L * 1024L))
        assertEquals("2.50 MB", AppUpdateManager.formatBytes((2.5 * 1024 * 1024).toLong()))
    }
}
