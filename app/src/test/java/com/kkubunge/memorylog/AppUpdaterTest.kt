package com.kkubunge.memorylog

import com.kkubunge.memorylog.update.AppUpdater
import com.kkubunge.memorylog.update.RemoteVersionInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun `higher versionCode is treated as newer`() {
        val remote = RemoteVersionInfo(
            versionCode = 105,
            versionName = "1.0.5",
            buildId = "abc1234",
            apkUrl = "https://example.com/app.apk",
        )
        assertTrue(AppUpdater.isNewerVersion(104, "abc1234", remote))
    }

    @Test
    fun `same versionCode with different buildId triggers update when not local`() {
        val remote = RemoteVersionInfo(
            versionCode = 105,
            versionName = "1.0.5",
            buildId = "def5678",
            apkUrl = "https://example.com/app.apk",
        )
        assertTrue(AppUpdater.isNewerVersion(105, "abc1234", remote))
        assertFalse(AppUpdater.isNewerVersion(105, "def5678", remote))
    }

    @Test
    fun `lower versionCode does not trigger update`() {
        val remote = RemoteVersionInfo(
            versionCode = 100,
            versionName = "1.0.0",
            buildId = "abc1234",
            apkUrl = "https://example.com/app.apk",
        )
        assertFalse(AppUpdater.isNewerVersion(102, "xyz9999", remote))
    }
}
