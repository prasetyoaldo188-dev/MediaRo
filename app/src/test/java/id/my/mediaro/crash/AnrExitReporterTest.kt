package id.my.mediaro.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnrExitReporterTest {
    @Test
    fun extractsOnlyTopMainThreadFrame() {
        val trace = """
            *** *** ***
            "main" prio=5 tid=1 Native
              | group="main" sCount=1 ucsCount=0 flags=1
              at id.my.mediaro.MainActivity.onCreate(MainActivity.kt:42)
              at android.app.Activity.performCreate(Activity.java:9000)
            "RenderThread" prio=5 tid=2 Native
              at android.view.ThreadedRenderer.nSyncAndDrawFrame(Native method)
        """.trimIndent()

        assertEquals(
            "at id.my.mediaro.MainActivity.onCreate(MainActivity.kt:42)",
            formatMainThreadTopFrame(trace),
        )
    }

    @Test
    fun redactsUrlsAndKeepsOnlyOneLine() {
        val trace = """
            "main" prio=5 tid=1 Runnable
              at com.example.Loader.open(Loader.kt:12)
              note=https://example.com/private?token=secret
        """.trimIndent()

        val summary = formatMainThreadTopFrame(trace)
        assertEquals("at com.example.Loader.open(Loader.kt:12)", summary)
        assertNull(summary?.takeIf { it.contains("https://") })
    }

    @Test
    fun returnsNullWithoutMainThreadFrame() {
        val trace = """
            "RenderThread" prio=5 tid=2 Native
              at android.view.ThreadedRenderer.nSyncAndDrawFrame(Native method)
        """.trimIndent()

        assertNull(formatMainThreadTopFrame(trace))
    }

    @Test
    fun redactsUrlInsideTopFrame() {
        assertEquals(
            "at com.example.Http.get(<url>)",
            formatMainThreadTopFrame(
                """
                "main" prio=5 tid=1 Runnable
                  at com.example.Http.get(https://example.com/user?id=1)
                """.trimIndent(),
            ),
        )
    }
}
