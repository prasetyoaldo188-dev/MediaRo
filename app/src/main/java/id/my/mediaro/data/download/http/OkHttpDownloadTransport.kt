package id.my.mediaro.data.download.http

import java.io.IOException
import id.my.mediaro.data.network.http.MediaCdnHeaderPolicy
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

class OkHttpDownloadTransport(
    private val client: OkHttpClient,
) : DownloadHttpTransport {
    override suspend fun execute(
        url: HttpUrl,
        rangeStart: Long?,
        userAgent: String,
    ): DownloadHttpResponse {
        val requestBuilder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", userAgent)
            .header(
                "Referer",
                MediaCdnHeaderPolicy.refererFor(url.host) ?: DownloadHttpClient.TIKTOK_REFERER,
            )
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
        if (rangeStart != null && rangeStart > 0L) {
            requestBuilder.header("Range", "bytes=$rangeStart-")
        }
        val call = client.newCall(requestBuilder.build())

        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(e)
                        }
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (continuation.isActive) {
                            continuation.resume(DownloadHttpResponse(url, response))
                        } else {
                            response.close()
                        }
                    }
                },
            )
        }
    }
}
