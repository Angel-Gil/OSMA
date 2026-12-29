package com.osma.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionComparatorTest {

    @Test
    fun detectsNewerPatchMinorAndMajorTags() {
        assertTrue(AppVersionComparator.isNewerVersion("v0.1.1", "0.1.0"))
        assertTrue(AppVersionComparator.isNewerVersion("v0.2.0", "0.1.9"))
        assertTrue(AppVersionComparator.isNewerVersion("v1.0.0", "0.9.9"))
        assertTrue(AppVersionComparator.isNewerVersion("v0.1.2-rc1", "0.1.1"))
    }

    @Test
    fun ignoresEqualOrOlderTags() {
        assertFalse(AppVersionComparator.isNewerVersion("v0.1.0", "0.1.0"))
        assertFalse(AppVersionComparator.isNewerVersion("0.1.0", "v0.1.0"))
        assertFalse(AppVersionComparator.isNewerVersion("v0.0.9", "0.1.0"))
        assertFalse(AppVersionComparator.isNewerVersion("invalid-tag", "0.1.0"))
    }

    @Test
    fun extractsAndMatchesSha256Digests() {
        val sampleHash = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
        assertEquals(sampleHash, ApkIntegrityVerifier.extractSha256Hex("sha256:${sampleHash.uppercase()}"))
        assertEquals(sampleHash, ApkIntegrityVerifier.extractSha256Hex("$sampleHash  app-release.apk"))
        assertNull(ApkIntegrityVerifier.extractSha256Hex("sha256:short"))
        assertTrue(ApkIntegrityVerifier.matchesSha256(sampleHash, "sha256:$sampleHash"))
        assertFalse(ApkIntegrityVerifier.matchesSha256(sampleHash, "0".repeat(64)))
        assertFalse(ApkIntegrityVerifier.matchesSha256(sampleHash, null))
    }

    @Test
    fun restrictsApkUrlsToTrustedGitHubHosts() {
        assertTrue(ApkIntegrityVerifier.isAllowedDownloadUrl("https://github.com/Angel-Gil/OSMA/releases/download/0.2.0/app-release.apk"))
        assertTrue(ApkIntegrityVerifier.isAllowedDownloadUrl("https://objects.githubusercontent.com/abc/app.apk"))
        assertTrue(ApkIntegrityVerifier.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/abc/app.apk"))
        assertFalse(ApkIntegrityVerifier.isAllowedDownloadUrl("http://github.com/Angel-Gil/OSMA/releases/app.apk"))
        assertFalse(ApkIntegrityVerifier.isAllowedDownloadUrl("https://evil.example.com/app.apk"))
        assertFalse(ApkIntegrityVerifier.isAllowedDownloadUrl(null))
    }
}
