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
    val hdStreams = streams.filter { it.hasQuality("1080") }
    if (hdStreams.isEmpty()) return streams

    val probeTargets = streams
        .filter { it.mediaType == MediaType.VIDEO && (it.hasQuality("1080") || it.hasQuality("720")) }
        .map { it.url }
        .distinct()
    if (probeTargets.isEmpty()) return streams

    val sizes = probeContentLengths(client, probeTargets, userAgent, referer)
    val hdSizes = hdStreams.mapNotNull { stream -> sizes[stream.url] }.toSet()
    if (hdSizes.isEmpty()) return streams

    return streams.filterNot { stream ->
        stream.hasQuality("720") && sizes[stream.url]?.let { it in hdSizes } == true
    }
}

private fun MediaStream.hasQuality(fragment: String): Boolean =
    mediaType == MediaType.VIDEO &&
        label?.contains(fragment, ignoreCase = true) == true

private suspend fun probeContentLengths(
    client: OkHttpClient,
    urls: List<String>,
    userAgent: String,
    referer: String?,
): Map<String, Long> = coroutineScope {
    urls.map { url ->
        async(Dispatchers.IO) { url to headContentLength(client, url, userAgent, referer) }
    }.awaitAll()
        .mapNotNull { (url, size) -> size?.let { url to it } }
        .toMap()
}

private fun headContentLength(
    client: OkHttpClient,
    url: String,
    userAgent: String,
    referer: String?,
): Long? = runCatching {
    val request = Request.Builder()
        .url(url)
        .head()
        .header("User-Agent", userAgent)
        .apply {
            referer?.takeIf { it.isNotBlank() }?.let { header("Referer", it) }
        }
        .build()
    client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return@use null
        response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
    }
}.getOrNull()
