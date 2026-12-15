package id.my.mediaro.data.provider

import id.my.mediaro.data.download.http.DownloadHttpClient
import id.my.mediaro.data.network.http.MediaCdnHeaderPolicy
import id.my.mediaro.domain.model.MediaStream
import id.my.mediaro.domain.model.MediaType
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

internal suspend fun dropDuplicateLowerQualityStreams(
    streams: List<MediaStream>,
    client: OkHttpClient,
    userAgent: String,
    referer: String?,
): List<MediaStream> {
    val videoUrls = streams
        .filter { it.mediaType == MediaType.VIDEO }
        .map { it.url }
        .distinct()
    if (videoUrls.isEmpty()) return streams

    val probes = probeMedia(client, videoUrls, userAgent, referer)
    if (probes.isEmpty()) return streams

    val hdSizes = streams
        .filter { it.isHdVideo() }
        .mapNotNull { stream -> probes[stream.url]?.lengthBytes }
        .toSet()

    return streams.filterNot { stream ->
        if (stream.mediaType != MediaType.VIDEO) return@filterNot false
        val probe = probes[stream.url]
        when {
            stream.url.isAudioPath() -> true
            probe?.contentType?.startsWith("audio/") == true -> true
            probe?.lengthBytes != null && probe.lengthBytes < MIN_VIDEO_BYTES -> true
            stream.is720Video() &&
                probe?.lengthBytes != null &&
                probe.lengthBytes in hdSizes -> true

            else -> false
        }
    }
}

private fun String.isAudioPath(): Boolean {
    val path = substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
    return path.endsWith(".mp3") || path.endsWith(".m4a")
}

private fun MediaStream.isHdVideo(): Boolean =
    mediaType == MediaType.VIDEO &&
        label?.let { it.contains("1080", ignoreCase = true) || it.equals("hd", ignoreCase = true) } == true

private fun MediaStream.is720Video(): Boolean =
    mediaType == MediaType.VIDEO && label?.contains("720", ignoreCase = true) == true

private data class MediaProbe(
    val contentType: String?,
    val lengthBytes: Long?,
)

private suspend fun probeMedia(
    client: OkHttpClient,
    urls: List<String>,
    userAgent: String,
    referer: String?,
): Map<String, MediaProbe> = coroutineScope {
    urls.map { url ->
        async(Dispatchers.IO) { url to probe(client, url, userAgent, referer) }
    }.awaitAll()
        .mapNotNull { (url, probe) -> probe?.let { url to it } }
        .toMap()
}

private fun probe(
    client: OkHttpClient,
    url: String,
    userAgent: String,
    referer: String?,
): MediaProbe? {
    val parsed = url.toHttpUrlOrNull() ?: return null
    return requestProbe(client, parsed, userAgent, referer, head = true)
        ?: requestProbe(client, parsed, userAgent, referer, head = false)
}

private fun requestProbe(
    client: OkHttpClient,
    url: HttpUrl,
    userAgent: String,
    referer: String?,
    head: Boolean,
): MediaProbe? = runCatching {
    val resolvedReferer = MediaCdnHeaderPolicy.refererFor(url.host)
        ?: referer?.takeIf { it.isNotBlank() }
        ?: DownloadHttpClient.TIKTOK_REFERER
    val resolvedUserAgent = if (MediaCdnHeaderPolicy.refererFor(url.host) != null) {
        DownloadHttpClient.CHROME_ANDROID_USER_AGENT
    } else {
        userAgent
    }
    val builder = Request.Builder()
        .url(url)
        .header("User-Agent", resolvedUserAgent)
        .header("Referer", resolvedReferer)
        .header("Accept", DownloadHttpClient.ACCEPT_MEDIA)
        .header("Accept-Encoding", DownloadHttpClient.ACCEPT_ENCODING_IDENTITY)
        .apply { if (head) head() else header("Range", "bytes=0-0") }
    client.newCall(builder.build()).execute().use { response ->
        if (response.code == 403 || response.code == 405 || response.code == 501) {
            return@use null
        }
        if (!response.isSuccessful) return@use null
        val contentType = response.header("Content-Type")
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
        val contentRange = response.header("Content-Range")
        val length = contentRange
            ?.substringAfter('/')
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?: response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
            ?: response.body.contentLength().takeIf { it > 0L }
        MediaProbe(contentType = contentType, lengthBytes = length)
    }
}.getOrNull()

private const val MIN_VIDEO_BYTES = 1L * 1024L * 1024L
