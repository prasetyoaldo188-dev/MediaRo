package id.my.mediaro.data.download.http

import id.my.mediaro.data.download.network.DownloadDns
import id.my.mediaro.data.network.http.BrowserHeaderInterceptor
import id.my.mediaro.data.network.http.HttpsOnlyInterceptor
import id.my.mediaro.data.network.http.MediaCdnHeaderPolicy
import id.my.mediaro.data.utils.DiagnosticLogger
import java.net.Proxy
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

object DownloadHttpClient {
    const val CONNECT_TIMEOUT_SECONDS = 30L
    const val READ_TIMEOUT_SECONDS = 30L
    const val WRITE_TIMEOUT_SECONDS = 30L

    const val CHROME_ANDROID_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/114.0.0.0 Mobile Safari/537.36"
    const val TIKTOK_REFERER = "https://www.tiktok.com/"
    const val ACCEPT_MEDIA = "video/mp4,video/*;q=0.9,*/*;q=0.8"
    const val ACCEPT_ANY = "*/*"
    const val ACCEPT_LANGUAGE = "en-US,en;q=0.9,id;q=0.8"
    const val ACCEPT_ENCODING_IDENTITY = "identity"

    fun applyBrowserHeaders(
        builder: Request.Builder,
        url: HttpUrl,
        accept: String = ACCEPT_MEDIA,
    ): Request.Builder = builder
        .header("User-Agent", CHROME_ANDROID_USER_AGENT)
        .header(
            "Referer",
            MediaCdnHeaderPolicy.refererFor(url.host) ?: TIKTOK_REFERER,
        )
        .header("Accept", accept)
        .header("Accept-Language", ACCEPT_LANGUAGE)

    fun create(dns: Dns = DownloadDns()): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .proxy(Proxy.NO_PROXY)
        .dns(dns)
        .addInterceptor(HttpsOnlyInterceptor())
        .addInterceptor(BrowserHeaderInterceptor())
        .addInterceptor { chain ->
            val request = chain.request()
            DiagnosticLogger.log(TAG, "REQUEST: url=${request.url}, method=${request.method}")
            val response = chain.proceed(request)
            DiagnosticLogger.log(
                TAG,
                "RESPONSE: code=${response.code}, " +
                    "content-type=${response.header("Content-Type")}, " +
                    "content-length=${response.header("Content-Length")}",
            )
            response
        }
        .build()

    private const val TAG = "DownloadHttp"
}
