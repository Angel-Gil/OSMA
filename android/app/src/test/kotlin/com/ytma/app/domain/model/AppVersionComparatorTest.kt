package com.ytma.app.domain.model

import org.junit.Assert.assertFalse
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
}
