package id.my.mediaro.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ByteSizeFormatterTest {

    @Test
    fun `formats bytes below one kibibyte as raw bytes`() {
        assertEquals("0 B", ByteSizeFormatter.format(0))
        assertEquals("1023 B", ByteSizeFormatter.format(1023))
    }

    @Test
    fun `formats kibibytes with no decimals`() {
        assertEquals("1 KB", ByteSizeFormatter.format(1024))
        assertEquals("999 KB", ByteSizeFormatter.format(999 * 1024L))
    }

    @Test
    fun `formats mebibytes with one decimal`() {
        assertEquals("1.0 MB", ByteSizeFormatter.format(1_048_576))
        assertEquals("1.5 MB", ByteSizeFormatter.format(1_572_864))
    }

    @Test
    fun `formats gibibytes with one decimal`() {
        assertEquals("1.0 GB", ByteSizeFormatter.format(1_073_741_824))
        assertEquals("2.5 GB", ByteSizeFormatter.format(2_684_354_560))
    }

    @Test
    fun `keeps negative values explicit`() {
        assertEquals("-5 B", ByteSizeFormatter.format(-5))
    }
}
