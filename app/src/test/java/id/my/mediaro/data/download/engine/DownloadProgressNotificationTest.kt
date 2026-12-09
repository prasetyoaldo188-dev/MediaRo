package id.my.mediaro.data.download.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadProgressNotificationTest {
    @Test
    fun percentOnlyChangesWhenIntegerPercentChanges() {
        assertEquals(0, progressPercent(0, 1_000))
        assertEquals(9, progressPercent(99, 1_000))
        assertEquals(10, progressPercent(100, 1_000))
        assertEquals(100, progressPercent(1_000, 1_000))
        assertEquals(100, progressPercent(2_000, 1_000))
    }

    @Test
    fun unknownOrInvalidTotalHasNoPercent() {
        assertNull(progressPercent(100, null))
        assertNull(progressPercent(100, 0))
        assertNull(progressPercent(100, -1))
    }

    @Test
    fun samePercentDoesNotNotify() {
        assertFalse(shouldNotifyProgress(10, 10, 10_000, 0))
    }

    @Test
    fun changedPercentWithinOneSecondDoesNotNotify() {
        assertFalse(shouldNotifyProgress(11, 10, 10_999, 10_000))
    }

    @Test
    fun changedPercentAfterOneSecondNotifies() {
        assertTrue(shouldNotifyProgress(11, 10, 11_000, 10_000))
    }
}
