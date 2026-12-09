package id.my.mediaro.data.update

import id.my.mediaro.domain.model.AppUpdate
import id.my.mediaro.domain.repository.AppUpdateRepository
import id.my.mediaro.domain.usecase.VersionComparator
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class GitHubUpdateChecker(
    client: OkHttpClient,
    private val endpoint: HttpUrl = DEFAULT_ENDPOINT,
    private val userAgent: String = DEFAULT_USER_AGENT,
    timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
) : AppUpdateRepository {
    private val updateClient: OkHttpClient = client.newBuilder()
        .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .writeTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun checkForUpdate(currentVersion: String): AppUpdate? =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", userAgent)
                .get()
                .build()
            runCatching {
                updateClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    parseRelease(response.body.string(), currentVersion)
                }
            }.getOrNull()
        }

    private fun parseRelease(body: String, currentVersion: String): AppUpdate? {
        val json = JSONObject(body)
        val tagName = json.optString("tag_name").trim()
        val releaseUrl = json.optString("html_url").trim()
        if (tagName.isBlank() || releaseUrl.isBlank()) return null
        if (releaseUrl.toHttpUrlOrNull()?.isHttps != true) return null
        if (!VersionComparator.isNewer(tagName, currentVersion)) return null
        return AppUpdate(
            latestVersion = tagName.removePrefix("v").removePrefix("V"),
            releaseUrl = releaseUrl,
            releaseName = json.optString("name").trim().takeIf { it.isNotEmpty() },
        )
    }

    companion object {
        val DEFAULT_ENDPOINT: HttpUrl =
            "https://api.github.com/repos/prasetyoaldo188-dev/MediaRo/releases/latest"
                .toHttpUrl()
        const val DEFAULT_USER_AGENT = "MediaRo-Android"
        const val DEFAULT_TIMEOUT_MILLIS = 5_000L
    }
}
