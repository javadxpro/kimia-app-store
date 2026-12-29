package com.kimia.appstore.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {
    @Test fun comparesNumericVersions() {
        assertTrue(VersionComparator.isNewer("v1.10.0", "1.9.9"))
        assertTrue(VersionComparator.isNewer("1.0.1", "1.0"))
        assertEquals(0, VersionComparator.compare("v1.0.0", "1.0"))
    }

    @Test fun stableIsNewerThanPrerelease() {
        assertTrue(VersionComparator.isNewer("1.0.0", "1.0.0-beta"))
        assertFalse(VersionComparator.isNewer("1.0.0-beta", "1.0.0"))
    }

    @Test fun ignoresBuildMetadata() {
        assertEquals(0, VersionComparator.compare("1.0.0+build.2", "1.0.0+build.1"))
    }
}
