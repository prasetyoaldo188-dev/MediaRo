package id.my.mediaro

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIdentityTest {

    @Test
    fun applicationIdMatchesReleaseIdentity() {
        assertEquals("id.my.mediaro", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun initialVersionIsSet() {
        assertEquals("0.3.1", BuildConfig.VERSION_NAME)
        assertEquals(4L, BuildConfig.VERSION_CODE.toLong())
    }
}
