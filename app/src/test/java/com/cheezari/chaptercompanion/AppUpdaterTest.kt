package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun extractVersionCodeFromAssetNameParsesValidSuffix() {
        assertEquals(105, extractVersionCodeFromAssetName("ABCD-v1.1.0-vc105.apk"))
        assertEquals(42, extractVersionCodeFromAssetName("abcd-beta-VC42.APK"))
        assertNull(extractVersionCodeFromAssetName("ABCD-v1.1.0.apk"))
        assertNull(extractVersionCodeFromAssetName("ABCD-v1.1.0-vc0.apk"))
    }

    @Test
    fun compareVersionNamesOrdersSemverAndPrereleases() {
        assertTrue(compareVersionNames("v1.1.0", "1.0.9-debug") > 0)
        assertTrue(compareVersionNames("1.0.0", "1.0.0-beta.1") > 0)
        assertTrue(compareVersionNames("1.0.0-beta.10", "1.0.0-beta.2") > 0)
        assertEquals(0, compareVersionNames("v1.2.3-debug", "1.2.3"))
    }

    @Test
    fun selectBestReleaseSkipsDraftsAndMissingApks() {
        val candidates = listOf(
            ReleaseCandidate(
                tagName = "v2.0.0",
                name = "v2.0.0",
                body = "Draft",
                isPrerelease = false,
                isDraft = true,
                apkAssetName = "ABCD-v2.0.0-vc200.apk",
                apkDownloadUrl = "https://example.com/v2.apk",
                apkSizeBytes = 10_000_000L,
                publishedAt = ""
            ),
            ReleaseCandidate(
                tagName = "v1.5.0",
                name = "v1.5.0",
                body = "No APK",
                isPrerelease = false,
                isDraft = false,
                apkAssetName = "",
                apkDownloadUrl = "",
                apkSizeBytes = 0L,
                publishedAt = ""
            )
        )
        val result = selectBestRelease(candidates, "1.0.0", 1, includeBeta = true)
        assertTrue(result is UpdateCheckResult.UpToDate)
    }

    @Test
    fun selectBestReleaseHonorsBetaToggleAndVersionCode() {
        val stable = ReleaseCandidate(
            tagName = "v1.1.0",
            name = "ABCD v1.1.0",
            body = "Stable notes",
            isPrerelease = false,
            isDraft = false,
            apkAssetName = "ABCD-v1.1.0-vc110.apk",
            apkDownloadUrl = "https://example.com/stable.apk",
            apkSizeBytes = 20_000_000L,
            publishedAt = ""
        )
        val beta = ReleaseCandidate(
            tagName = "v1.2.0-beta.feat.115",
            name = "ABCD v1.2.0-beta.feat.115",
            body = "Beta notes",
            isPrerelease = true,
            isDraft = false,
            apkAssetName = "ABCD-v1.2.0-beta.feat.115-vc115.apk",
            apkDownloadUrl = "https://example.com/beta.apk",
            apkSizeBytes = 21_000_000L,
            publishedAt = ""
        )

        val stableOnly = selectBestRelease(listOf(stable, beta), "1.0.0", 100, includeBeta = false)
        assertTrue(stableOnly is UpdateCheckResult.UpdateAvailable)
        assertEquals("1.1.0", (stableOnly as UpdateCheckResult.UpdateAvailable).update.versionName)

        val withBeta = selectBestRelease(listOf(stable, beta), "1.0.0", 100, includeBeta = true)
        assertTrue(withBeta is UpdateCheckResult.UpdateAvailable)
        assertEquals(115, (withBeta as UpdateCheckResult.UpdateAvailable).update.versionCode)

        val alreadyNewer = selectBestRelease(listOf(stable, beta), "1.2.0", 120, includeBeta = true)
        assertTrue(alreadyNewer is UpdateCheckResult.UpToDate)
    }

    @Test
    fun selectBestReleaseFallsBackToVersionNameWhenVersionCodeMissing() {
        val candidate = ReleaseCandidate(
            tagName = "v1.3.0",
            name = "v1.3.0",
            body = "",
            isPrerelease = false,
            isDraft = false,
            apkAssetName = "ABCD-v1.3.0.apk",
            apkDownloadUrl = "https://example.com/v1.3.0.apk",
            apkSizeBytes = 15_000_000L,
            publishedAt = ""
        )
        val newer = selectBestRelease(listOf(candidate), "1.2.0", 100, includeBeta = false)
        assertTrue(newer is UpdateCheckResult.UpdateAvailable)

        val older = selectBestRelease(listOf(candidate), "1.4.0", 100, includeBeta = false)
        assertTrue(older is UpdateCheckResult.UpToDate)
    }
}
