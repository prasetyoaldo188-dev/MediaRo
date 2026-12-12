package id.my.mediaro.data.download.http

import id.my.mediaro.data.download.network.DownloadDns
import id.my.mediaro.data.network.http.BrowserHeaderInterceptor
import id.my.mediaro.data.network.http.HttpsOnlyInterceptor
import java.net.Proxy
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.OkHttpClient

object DownloadHttpClient {
    const val CONNECT_TIMEOUT_SECONDS = 30L
    const val READ_TIMEOUT_SECONDS = 30L
    const val WRITE_TIMEOUT_SECONDS = 30L

    const val CHROME_ANDROID_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/114.0.0.0 Mobile Safari/537.36"
    const val TIKTOK_REFERER = "https://www.tiktok.com/"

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
        .build()
}
