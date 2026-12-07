package id.my.mediaro.domain.usecase

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun detectsNewerPatchVersion() {
        assertTrue(VersionComparator.isNewer("0.3.2", "0.3.1"))
    }

    @Test
    fun acceptsTagPrefixAndIgnoresPreReleaseSuffix() {
        assertTrue(VersionComparator.isNewer("v0.4.0", "0.3.1"))
        assertTrue(VersionComparator.isNewer("v0.3.2-beta", "0.3.1"))
    }

    @Test
    fun sameVersionIsNotNewer() {
        assertFalse(VersionComparator.isNewer("v0.3.1", "0.3.1"))
        assertFalse(VersionComparator.isNewer("0.3.1.0", "0.3.1"))
    }

    @Test
    fun olderVersionIsNotNewer() {
        assertFalse(VersionComparator.isNewer("0.3.0", "0.3.1"))
        assertFalse(VersionComparator.isNewer("v0.2.9", "0.3.1"))
    }

    @Test
    fun comparesMinorBeforePatch() {
        assertTrue(VersionComparator.isNewer("0.4.0", "0.3.9"))
        assertFalse(VersionComparator.isNewer("0.3.9", "0.4.0"))
    }

    @Test
    fun comparesMultiDigitSegmentsNumerically() {
        assertTrue(VersionComparator.isNewer("0.3.10", "0.3.9"))
        assertFalse(VersionComparator.isNewer("0.3.9", "0.3.10"))
    }
}
