package id.my.mediaro.data.provider

import id.my.mediaro.domain.model.MediaStream
import id.my.mediaro.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

    val sizes = probeContentLengths(client, videoUrls, userAgent, referer)
    if (sizes.isEmpty()) return streams

    val hdSizes = streams
        .filter { it.isHdVideo() }
        .mapNotNull { stream -> sizes[stream.url] }
        .toSet()

    return streams.filterNot { stream ->
        if (stream.mediaType != MediaType.VIDEO) return@filterNot false
        val size = sizes[stream.url]
        when {
            size != null && size < MIN_VIDEO_BYTES -> true
            stream.is720Video() && size != null && size in hdSizes -> true
            else -> false
        }
    }
}

private fun MediaStream.isHdVideo(): Boolean =
    mediaType == MediaType.VIDEO &&
        label?.let { it.contains("1080", ignoreCase = true) || it.equals("hd", ignoreCase = true) } == true

private fun MediaStream.is720Video(): Boolean =
    mediaType == MediaType.VIDEO && label?.contains("720", ignoreCase = true) == true

private suspend fun probeContentLengths(
    client: OkHttpClient,
    urls: List<String>,
    userAgent: String,
    referer: String?,
): Map<String, Long> = coroutineScope {
    urls.map { url ->
        async(Dispatchers.IO) { url to contentLength(client, url, userAgent, referer) }
    }.awaitAll()
        .mapNotNull { (url, size) -> size?.let { url to it } }
        .toMap()
}

private fun contentLength(
    client: OkHttpClient,
    url: String,
    userAgent: String,
    referer: String?,
): Long? =
    requestContentLength(client, url, userAgent, referer, head = true)
        ?: requestContentLength(client, url, userAgent, referer, head = false)

private fun requestContentLength(
    client: OkHttpClient,
    url: String,
    userAgent: String,
    referer: String?,
    head: Boolean,
): Long? = runCatching {
    val builder = Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .header("Accept-Encoding", "identity")
        .apply {
            referer?.takeIf { it.isNotBlank() }?.let { header("Referer", it) }
            if (head) head() else header("Range", "bytes=0-0")
        }
    client.newCall(builder.build()).execute().use { response ->
        if (!response.isSuccessful) return@use null
        val contentRange = response.header("Content-Range")
        if (contentRange != null) {
            return@use contentRange.substringAfter('/').toLongOrNull()?.takeIf { it > 0L }
        }
        response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
    }
}.getOrNull()

private const val MIN_VIDEO_BYTES = 2L * 1024L * 1024L
