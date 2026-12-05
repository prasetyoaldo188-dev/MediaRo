package id.my.mediaro.data.media

import id.my.mediaro.domain.model.UrlPlatform
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmbeddedJsonMediaParserTest {
    private val parser = EmbeddedJsonMediaParser()

    @Test
    fun parsesRehydrationScriptLargerThanLegacyBudget() {
        val payload = tiktokPayload(paddingLength = LARGE_PADDING)
        assertTrue(payload.length > LEGACY_SCRIPT_BUDGET)

        val document = parseDocument(page(targetScript(payload)))
        val texts = parser.scriptTexts(document)

        assertEquals(1, texts.size)
        assertTrue(texts.single().length > LEGACY_SCRIPT_BUDGET)
        assertTrue(texts.single().contains("__DEFAULT_SCOPE__"))

        val roots = parser.parseJsonScripts(document)
        assertEquals(1, roots.size)
        val scope = parser.findObjectWithKey(roots.single(), "__DEFAULT_SCOPE__")
        assertNotNull(scope)
        assertNotNull(scope?.optJSONObject("__DEFAULT_SCOPE__")?.optJSONObject("webapp.video-detail"))

        val result = MediaTestSupport.engine().extract(
            document = document,
            baseUrl = TIKTOK_URL.toHttpUrl(),
            platform = UrlPlatform.TIKTOK,
            sourceUrl = TIKTOK_URL,
        )
        assertTrue(result.candidates.any { it.url == PLAY_URL })
    }

    @Test
    fun parsesFixtureWithRehydrationPayloadLargerThanLegacyBudget() {
        val document = MediaTestSupport.document(MediaTestSupport.fixture("tiktok-large-payload"))

        val collection = parser.collectScriptTexts(document)
        assertEquals(1, collection.texts.size)
        assertTrue(collection.texts.single().length > LEGACY_SCRIPT_BUDGET)

        val roots = parser.parseJsonScripts(document)
        assertEquals(1, roots.size)
        val scope = parser.findObjectWithKey(roots.single(), "__DEFAULT_SCOPE__")
        assertNotNull(scope)
        assertNotNull(scope?.optJSONObject("__DEFAULT_SCOPE__")?.optJSONObject("webapp.video-detail"))
    }

    @Test
    fun largeNonTargetScriptBeforeTargetDoesNotHideIt() {
        val genericPayload = JSONObject().put("padding", "y".repeat(200_000)).toString()
        val targetPayload = tiktokPayload(paddingLength = 1_000)
        val document = parseDocument(
            page(
                """<script type="application/json">$genericPayload</script>""" +
                    targetScript(targetPayload),
            ),
        )

        val collection = parser.collectScriptTexts(document)

        assertEquals(2, collection.texts.size)
        assertTrue(collection.texts[0].contains("__DEFAULT_SCOPE__"))
        assertTrue(collection.texts.any { it.length > LEGACY_SCRIPT_BUDGET })

        val roots = parser.parseJsonScripts(document)
        assertEquals(2, roots.size)
        assertTrue(roots.any { parser.findObjectWithKey(it, "__DEFAULT_SCOPE__") != null })
    }

    @Test
    fun oversizedTargetScriptIsSkippedWithoutPartialParsing() {
        val oversizedPayload = tiktokPayload(paddingLength = OVERSIZED_PADDING)
        assertTrue(oversizedPayload.length > EmbeddedJsonMediaParser.MAX_TARGET_SCRIPT_CHARACTERS)
        val validPayload = tiktokPayload(paddingLength = 1_000)
        val document = parseDocument(page(targetScript(oversizedPayload) + targetScript(validPayload)))

        val collection = parser.collectScriptTexts(document)

        assertEquals(1, collection.texts.size)
        assertTrue(collection.texts.single().contains("__DEFAULT_SCOPE__"))
        assertEquals(2, collection.examinedScripts)
        assertEquals(0, collection.examinedGenericScripts)
        val skipped = collection.skipped.single { it.reason == ScriptSkipReason.TARGET_TOO_LARGE }
        assertEquals("__UNIVERSAL_DATA_FOR_REHYDRATION__", skipped.scriptId)
        assertEquals(oversizedPayload.length, skipped.characterCount)

        val roots = parser.parseJsonScripts(document)
        assertEquals(1, roots.size)
        assertNotNull(parser.findObjectWithKey(roots.single(), "__DEFAULT_SCOPE__"))
    }

    @Test
    fun multipleGenericScriptsDoNotHideOrDuplicateLargeTarget() {
        val targetPayload = tiktokPayload(paddingLength = LARGE_PADDING)
        val genericScripts = (0 until 3).joinToString(separator = "") { index ->
            """<script type="application/json">${JSONObject().put("index", index)}</script>"""
        }
        val document = parseDocument(page(genericScripts + targetScript(targetPayload)))

        val roots = parser.parseJsonScripts(document)

        assertEquals(4, roots.size)
        assertEquals(1, roots.count { parser.findObjectWithKey(it, "__DEFAULT_SCOPE__") != null })
    }

    @Test
    fun multipleScriptsFixtureRemainsCompatible() {
        val document = MediaTestSupport.document(
            MediaTestSupport.fixture("embedded-json-multiple-scripts"),
        )

        val roots = parser.parseJsonScripts(document)

        assertEquals(4, roots.size)
        assertEquals(1, roots.count { parser.findObjectWithKey(it, "__DEFAULT_SCOPE__") != null })
    }

    @Test
    fun invalidJsonScriptsDoNotBlockValidTarget() {
        val document = MediaTestSupport.document(
            MediaTestSupport.fixture("embedded-json-invalid-script"),
        )

        val collection = parser.collectScriptTexts(document)
        assertEquals(3, collection.texts.size)

        val roots = parser.parseJsonScripts(document)
        assertEquals(1, roots.size)
        assertNotNull(parser.findObjectWithKey(roots.single(), "__DEFAULT_SCOPE__"))
    }

    @Test
    fun scriptCountLimitIsEnforcedWithoutHidingPrioritizedTarget() {
        val targetPayload = tiktokPayload(paddingLength = 1_000)
        val genericScripts = (0 until 30).joinToString(separator = "") { index ->
            """<script type="application/json">${JSONObject().put("index", index)}</script>"""
        }
        val document = parseDocument(page(genericScripts + targetScript(targetPayload)))

        val collection = parser.collectScriptTexts(document)

        assertEquals(EmbeddedJsonMediaParser.MAX_SCRIPTS, collection.texts.size)
        assertTrue(collection.texts.first().contains("__DEFAULT_SCOPE__"))
        assertEquals(EmbeddedJsonMediaParser.MAX_SCRIPTS - 1, collection.examinedGenericScripts)
        assertEquals(
            1,
            collection.skipped.count { it.reason == ScriptSkipReason.SCRIPT_LIMIT_REACHED },
        )
    }

    @Test
    fun genericTextLimitIsEnforcedConsistently() {
        val genericScripts = (0 until 25).joinToString(separator = "") { index ->
            """<script type="application/json">${JSONObject().put("index", index)}</script>"""
        }
        val document = parseDocument(page(genericScripts))

        val collection = parser.collectScriptTexts(document)

        assertEquals(EmbeddedJsonMediaParser.MAX_SCRIPTS, collection.texts.size)
        assertEquals(EmbeddedJsonMediaParser.MAX_SCRIPTS, collection.examinedGenericScripts)
        assertEquals(
            1,
            collection.skipped.count { it.reason == ScriptSkipReason.SCRIPT_LIMIT_REACHED },
        )
    }

    @Test
    fun oversizedGenericScriptIsSkippedWithoutStoppingLaterScripts() {
        val oversizedGeneric = JSONObject().put("padding", "z".repeat(600_000)).toString()
        val smallGeneric = JSONObject().put("small", true).toString()
        val targetPayload = tiktokPayload(paddingLength = 1_000)
        val document = parseDocument(
            page(
                """<script type="application/json">$oversizedGeneric</script>""" +
                    """<script type="application/json">$smallGeneric</script>""" +
                    targetScript(targetPayload),
            ),
        )

        val collection = parser.collectScriptTexts(document)

        assertTrue(collection.texts.first().contains("__DEFAULT_SCOPE__"))
        assertTrue(collection.texts.any { it.contains("\"small\"") })
        assertEquals(2, collection.examinedGenericScripts)
        val skipped = collection.skipped.single { it.reason == ScriptSkipReason.GENERIC_TOO_LARGE }
        assertEquals(oversizedGeneric.length, skipped.characterCount)
    }

    @Test
    fun targetAfter150GenericScriptsIsFoundBeyondGenericExaminationLimit() {
        val genericScripts = (0 until 150).joinToString(separator = "") { index ->
            """<script type="application/json">${JSONObject().put("index", index)}</script>"""
        }
        val targetPayload = tiktokPayload(paddingLength = 1_000)
        val document = parseDocument(page(genericScripts + targetScript(targetPayload)))

        val collection = parser.collectScriptTexts(document)

        assertTrue(collection.texts.first().contains("__DEFAULT_SCOPE__"))
        assertEquals(EmbeddedJsonMediaParser.MAX_SCRIPTS, collection.texts.size)
        assertEquals(1, collection.texts.count { it.contains("__DEFAULT_SCOPE__") })
        assertEquals(EmbeddedJsonMediaParser.MAX_SCRIPTS - 1, collection.examinedGenericScripts)
        assertEquals(
            1,
            collection.skipped.count { it.reason == ScriptSkipReason.SCRIPT_LIMIT_REACHED },
        )
    }

    @Test
    fun genericExaminationLimitIsEnforcedWithSingleDiagnostic() {
        val scripts = (0 until 150).joinToString(separator = "") { "<script></script>" }
        val document = parseDocument(page(scripts))

        val collection = parser.collectScriptTexts(document)

        assertEquals(EmbeddedJsonMediaParser.MAX_EXAMINED_SCRIPTS, collection.examinedGenericScripts)
        assertEquals(EmbeddedJsonMediaParser.MAX_EXAMINED_SCRIPTS, collection.examinedScripts)
        assertTrue(collection.texts.isEmpty())
        assertEquals(1, collection.skipped.size)
        assertEquals(
            1,
            collection.skipped.count { it.reason == ScriptSkipReason.SCRIPT_LIMIT_REACHED },
        )
    }

    @Test
    fun jsonLdScriptsConsumeExaminationSlotsButNotCharacters() {
        val jsonLdScripts = (0 until 99).joinToString(separator = "") { index ->
            """<script type="application/ld+json">${JSONObject().put("@type", "Thing").put("index", index)}</script>"""
        }
        val generic = JSONObject().put("small", true).toString()
        val document = parseDocument(
            page(jsonLdScripts + """<script type="application/json">$generic</script>"""),
        )

        val collection = parser.collectScriptTexts(document)

        assertEquals(1, collection.texts.size)
        assertTrue(collection.texts.single().contains("\"small\""))
        assertEquals(EmbeddedJsonMediaParser.MAX_EXAMINED_SCRIPTS, collection.examinedGenericScripts)
        assertTrue(collection.skipped.isEmpty())
    }

    @Test
    fun jsonLdScriptsDoNotMakeGenericExaminationLimitAmbiguous() {
        val jsonLdScripts = (0 until 100).joinToString(separator = "") { index ->
            """<script type="application/ld+json">${JSONObject().put("@type", "Thing").put("index", index)}</script>"""
        }
        val generic = JSONObject().put("late", true).toString()
        val document = parseDocument(
            page(jsonLdScripts + """<script type="application/json">$generic</script>"""),
        )

        val collection = parser.collectScriptTexts(document)

        assertTrue(collection.texts.isEmpty())
        assertEquals(EmbeddedJsonMediaParser.MAX_EXAMINED_SCRIPTS, collection.examinedGenericScripts)
        assertEquals(1, collection.skipped.size)
        assertEquals(
            1,
            collection.skipped.count { it.reason == ScriptSkipReason.SCRIPT_LIMIT_REACHED },
        )
    }

    @Test
    fun priorityBudgetExhaustionStopsFurtherDiagnostics() {
        val first = tiktokPayloadOfLength(1_000_000)
        val second = tiktokPayloadOfLength(1_000_000)
        val third = tiktokPayload(paddingLength = 1_000)
        val document = parseDocument(
            page(targetScript(first) + targetScript(second) + targetScript(third)),
        )

        val collection = parser.collectScriptTexts(document)

        assertEquals(2, collection.texts.size)
        assertEquals(listOf(1_000_000, 1_000_000), collection.texts.map { it.length })
        assertEquals(2, collection.examinedScripts)
        assertEquals(0, collection.examinedGenericScripts)
        assertTrue(collection.skipped.isEmpty())
    }

    @Test
    fun genericCumulativeBudgetIsEnforced() {
        val firstGeneric = JSONObject().put("padding", "a".repeat(300_000)).toString()
        val secondGeneric = JSONObject().put("padding", "b".repeat(300_000)).toString()
        val document = parseDocument(
            page(
                """<script type="application/json">$firstGeneric</script>""" +
                    """<script type="application/json">$secondGeneric</script>""",
            ),
        )

        val collection = parser.collectScriptTexts(document)

        assertEquals(1, collection.texts.size)
        assertTrue(collection.texts.single().contains("aaaa"))
        assertEquals(2, collection.examinedScripts)
        assertEquals(2, collection.examinedGenericScripts)
        assertEquals(
            1,
            collection.skipped.count { it.reason == ScriptSkipReason.BUDGET_EXHAUSTED },
        )
    }

    private fun tiktokPayload(paddingLength: Int): String {
        val video = JSONObject()
            .put("duration", 12)
            .put("width", 720)
            .put("height", 1280)
            .put("playAddr", PLAY_URL)
            .put("downloadAddr", DOWNLOAD_URL)
        val itemStruct = JSONObject()
            .put("desc", "Synthetic TikTok rehydration payload")
            .put("video", video)
        val itemInfo = JSONObject().put("itemStruct", itemStruct)
        val videoDetail = JSONObject().put("itemInfo", itemInfo)
        val scope = JSONObject().put("webapp.video-detail", videoDetail)
        val root = JSONObject().put("__DEFAULT_SCOPE__", scope)
        if (paddingLength > 0) {
            root.put("padding", "x".repeat(paddingLength))
        }
        return root.toString()
    }

    private fun tiktokPayloadOfLength(length: Int): String {
        val base = tiktokPayload(paddingLength = 0)
        val overhead = tiktokPayload(paddingLength = 1).length - base.length - 1
        val padding = length - base.length - overhead
        require(padding >= 0) { "Requested payload length is too small: $length" }
        val payload = tiktokPayload(paddingLength = padding)
        require(payload.length == length) {
            "Expected payload length $length but was ${payload.length}"
        }
        return payload
    }

    private fun targetScript(payload: String): String =
        """<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">$payload</script>"""

    private fun page(body: String): String =
        """<!doctype html><html><body>$body</body></html>"""

    private fun parseDocument(html: String): Document = Jsoup.parse(html, TIKTOK_URL)

    private companion object {
        const val TIKTOK_URL = "https://www.tiktok.com/@mediaro/video/1"
        const val PLAY_URL = "https://cdn.example.com/large-play.mp4"
        const val DOWNLOAD_URL = "https://cdn.example.com/large-download.mp4"
        const val LEGACY_SCRIPT_BUDGET = 128_000
        const val LARGE_PADDING = 140_000
        const val OVERSIZED_PADDING = 1_600_000
    }
}
