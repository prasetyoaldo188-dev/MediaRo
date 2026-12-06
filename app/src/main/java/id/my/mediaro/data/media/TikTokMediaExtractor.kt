package id.my.mediaro.data.media

import id.my.mediaro.domain.model.MediaExtractionConfidence
import id.my.mediaro.domain.model.MediaExtractionSource
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.UrlPlatform
import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Document

class TikTokMediaExtractor(
    private val embedded: EmbeddedJsonMediaParser,
) : PlatformMediaExtractor {
    override val platform: UrlPlatform = UrlPlatform.TIKTOK

    override fun extract(document: Document, baseUrl: HttpUrl): List<RawMediaCandidate> {
        val output = mutableListOf<RawMediaCandidate>()
        val roots = embedded.parseJsonScripts(document)
        val scope = roots.asSequence()
            .mapNotNull { embedded.findObjectWithKey(it, "__DEFAULT_SCOPE__") }
            .mapNotNull { it.optJSONObject("__DEFAULT_SCOPE__") }
            .firstOrNull()
            ?: return output
        val item = videoItem(scope) ?: return output

        val title = embedded.string(item.opt("desc"))
        val video = item.optJSONObject("video")
        val videoFormat = embedded.string(video?.opt("format"))
        val duration = embedded.long(video?.opt("duration"))
        val width = embedded.int(video?.opt("width"))
        val height = embedded.int(video?.opt("height"))

        val playAddr = embedded.string(video?.opt("playAddr"))
        addUrl(
            url = playAddr,
            title = title,
            duration = duration,
            width = width,
            height = height,
            formatHint = videoFormat,
            mimeType = queryMimeType(playAddr),
            confidence = MediaExtractionConfidence.HIGH,
            output = output,
        )
        val downloadAddr = embedded.string(video?.opt("downloadAddr"))
        addUrl(
            url = downloadAddr,
            title = title,
            duration = duration,
            width = width,
            height = height,
            formatHint = videoFormat,
            mimeType = queryMimeType(downloadAddr),
            confidence = MediaExtractionConfidence.MEDIUM,
            output = output,
        )

        val bitrateInfo = video?.optJSONArray("bitrateInfo")
        if (bitrateInfo != null) {
            for (index in 0 until bitrateInfo.length()) {
                val info = bitrateInfo.optJSONObject(index) ?: continue
                val playAddr = firstUrl(info.opt("PlayAddr"))
                addUrl(
                    url = playAddr,
                    title = title,
                    duration = duration,
                    width = embedded.int(info.opt("Width")) ?: width,
                    height = embedded.int(info.opt("Height")) ?: height,
                    bitrateKbps = embedded.int(info.opt("Bitrate"))?.let { it / 1_000 },
                    fileSizeBytes = embedded.long(info.opt("DataSize")),
                    qualityLabel = embedded.firstNonBlank(
                        embedded.string(info.opt("Quality")),
                        embedded.string(info.opt("CodecType")),
                    ),
                    formatHint = embedded.firstNonBlank(
                        embedded.string(info.opt("Format")),
                        videoFormat,
                    ),
                    mimeType = queryMimeType(playAddr),
                    confidence = MediaExtractionConfidence.HIGH,
                    output = output,
                )
            }
        }

        embedded.string(video?.opt("cover"))?.let { cover ->
            output += RawMediaCandidate(
                url = cover,
                mediaTypeHint = MediaType.IMAGE,
                source = MediaExtractionSource.PLATFORM_METADATA,
                title = title,
                width = width,
                height = height,
                isPreview = true,
                confidence = MediaExtractionConfidence.MEDIUM,
            )
        }

        val images = item.optJSONObject("imagePost")?.optJSONArray("images")
        if (images != null) {
            for (index in 0 until images.length()) {
                val image = images.optJSONObject(index) ?: continue
                val url = firstUrl(image.opt("imageURL")) ?: continue
                output += RawMediaCandidate(
                    url = url,
                    mediaTypeHint = MediaType.IMAGE,
                    source = MediaExtractionSource.PLATFORM_METADATA,
                    title = title,
                    width = embedded.int(image.opt("width")),
                    height = embedded.int(image.opt("height")),
                    confidence = MediaExtractionConfidence.HIGH,
                )
            }
        }

        return output
    }

    private fun addUrl(
        url: String?,
        title: String?,
        duration: Long?,
        width: Int?,
        height: Int?,
        bitrateKbps: Int? = null,
        fileSizeBytes: Long? = null,
        qualityLabel: String? = null,
        formatHint: String? = null,
        mimeType: String? = null,
        confidence: MediaExtractionConfidence,
        output: MutableList<RawMediaCandidate>,
    ) {
        if (url == null) return
        output += RawMediaCandidate(
            url = url,
            mediaTypeHint = MediaType.VIDEO,
            formatHint = formatHint,
            mimeType = mimeType,
            source = MediaExtractionSource.PLATFORM_METADATA,
            title = title,
            width = width,
            height = height,
            durationSeconds = duration,
            bitrateKbps = bitrateKbps,
            fileSizeBytes = fileSizeBytes,
            qualityLabel = qualityLabel,
            confidence = confidence,
        )
    }

    private fun videoItem(scope: JSONObject): JSONObject? =
        itemStruct(scope.optJSONObject("webapp.video-detail"))
            ?: itemStruct(scope.optJSONObject("webapp.reflow.video.detail"))

    private fun itemStruct(detail: JSONObject?): JSONObject? =
        detail?.optJSONObject("itemInfo")?.optJSONObject("itemStruct")

    private fun queryMimeType(url: String?): String? {
        val raw = url?.toHttpUrlOrNull()?.queryParameter("mime_type") ?: return null
        val normalized = raw.substringBefore(';').trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return null
        return if ('/' in normalized) normalized else normalized.replaceFirst('_', '/')
    }

    private fun firstUrl(value: Any?): String? = when (value) {
        is String -> value.takeIf { it.isNotBlank() }
        is JSONObject -> embedded.stringList(value.opt("UrlList")).firstOrNull()
            ?: embedded.string(value.opt("url"))

        is JSONArray -> embedded.stringList(value).firstOrNull()
        else -> null
    }
}
