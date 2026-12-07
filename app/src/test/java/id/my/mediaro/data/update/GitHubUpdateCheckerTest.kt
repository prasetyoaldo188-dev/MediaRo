package id.my.mediaro.data.update

import id.my.mediaro.data.network.http.MediaRoHttpClient
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GitHubUpdateCheckerTest {

    @Test
    fun returnsReleaseWhenTagIsNewer() = runTest {
        val update = check(
            """
            {
              "tag_name": "v0.3.2",
              "html_url": "https://github.com/prasetyoaldo188-dev/MediaRo/releases/tag/v0.3.2",
              "name": "MediaRo v0.3.2"
            }
            """.trimIndent(),
        )

        assertNotNull(update)
        assertEquals("0.3.2", update?.latestVersion)
        assertEquals("MediaRo v0.3.2", update?.releaseName)
        assertEquals(
            "https://github.com/prasetyoaldo188-dev/MediaRo/releases/tag/v0.3.2",
            update?.releaseUrl,
        )
    }

    @Test
    fun ignoresSameOrOlderRelease() = runTest {
        assertNull(
            check(
                """
                {"tag_name":"v0.3.1","html_url":"https://github.com/prasetyoaldo188-dev/MediaRo/releases/tag/v0.3.1"}
                """.trimIndent(),
            ),
        )
        assertNull(
            check(
                """
                {"tag_name":"v0.2.9","html_url":"https://github.com/prasetyoaldo188-dev/MediaRo/releases/tag/v0.2.9"}
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun rejectsReleaseWithoutHttpsUrlOrTag() = runTest {
        assertNull(
            check(
                """
                {"tag_name":"v0.3.2","html_url":"http://github.com/prasetyoaldo188-dev/MediaRo/releases/tag/v0.3.2"}
                """.trimIndent(),
            ),
        )
        assertNull(
            check(
                """
                {"tag_name":"","html_url":"https://github.com/prasetyoaldo188-dev/MediaRo/releases/tag/v0.3.2"}
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun returnsNullForErrorOrInvalidResponse() = runTest {
        assertNull(check("""{"message":"Not Found"}""", code = 404))
        assertNull(check("not-json"))
    }

    private suspend fun check(body: String, code: Int = 200) =
        withServer(body, code) { server ->
            GitHubUpdateChecker(
                client = MediaRoHttpClient.create(),
                endpoint = server.url("/releases/latest"),
            ).checkForUpdate("0.3.1")
        }

    private suspend fun <T> withServer(body: String, code: Int, block: suspend (MockWebServer) -> T): T {
        val server = MockWebServer()
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build(),
        )
        server.start()
        return try {
            block(server)
        } finally {
            server.close()
        }
    }
}
