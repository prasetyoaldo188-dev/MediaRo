package id.my.mediaro.data.download.engine

import id.my.mediaro.domain.model.DownloadError
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.pow

class DownloadRetryPolicy(
    private val maxRetries: Int = MAX_RETRIES,
    private val baseDelayMillis: Long = BASE_DELAY_MILLIS,
    private val maxDelayMillis: Long = MAX_DELAY_MILLIS,
) {
    fun shouldRetry(
        error: DownloadError,
        httpStatus: Int?,
        retryCount: Int,
    ): Boolean {
        if (retryCount >= maxRetries) return false
        if (error == DownloadError.ACCESS_RESTRICTED) return false
        if (httpStatus == 401 || httpStatus == 403 || httpStatus == 404 || httpStatus == 410) {
            return false
        }
        if (httpStatus == 408 || httpStatus == 416 || httpStatus == 425 || httpStatus == 429) return true
        if (httpStatus != null && httpStatus in 500..599) return true
        if (error == DownloadError.HTTP_ERROR && httpStatus != null) return false
        return error.isRetryable
    }

    fun delayMillis(retryCount: Int, retryAfter: String?): Long {
        parseRetryAfter(retryAfter)?.let { return it.coerceIn(0L, MAX_RETRY_AFTER_MILLIS) }
        val exponential = baseDelayMillis * 2.0.pow(retryCount.toDouble()).toLong()
        return exponential.coerceIn(0L, maxDelayMillis)
    }

    private fun parseRetryAfter(value: String?): Long? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return null
        raw.toLongOrNull()?.let { seconds ->
            return (seconds * 1_000L).coerceAtLeast(0L)
        }
        return runCatching {
            val target = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME)
            (target.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0L)
        }.getOrNull()
    }

    companion object {
        const val MAX_RETRIES = 3
        const val BASE_DELAY_MILLIS = 1_000L
        const val MAX_DELAY_MILLIS = 30_000L
        const val MAX_RETRY_AFTER_MILLIS = 60_000L
    }
}
