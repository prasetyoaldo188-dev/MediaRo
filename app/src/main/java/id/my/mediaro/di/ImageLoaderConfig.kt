package id.my.mediaro.di

import android.content.Context
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import id.my.mediaro.data.network.http.HttpsOnlyInterceptor
import id.my.mediaro.data.scraper.security.IpSafety
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

object ImageLoaderConfig {
    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 30L
    private const val WRITE_TIMEOUT_SECONDS = 30L
    private const val CALL_TIMEOUT_SECONDS = 60L

    fun create(context: Context): ImageLoader {
        val client = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .dns(PublicOnlyDns)
            .addInterceptor(HttpsOnlyInterceptor())
            .addInterceptor(LocalHostBlocker)
            .build()

        return ImageLoader.Builder(context)
            .components {
                add(VideoFrameDecoder.Factory())
                add(OkHttpNetworkFetcherFactory(client))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.15)
                    .build()
            }
            .diskCachePolicy(CachePolicy.DISABLED)
            .crossfade(true)
            .build()
    }

    private object PublicOnlyDns : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addresses = Dns.SYSTEM.lookup(hostname)
            if (addresses.isEmpty() || addresses.any { !IpSafety.isPublic(it) }) {
                throw UnknownHostException("Host gambar tidak diizinkan: $hostname")
            }
            return addresses
        }
    }

    private object LocalHostBlocker : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val host = chain.request().url.host.lowercase()
            if (isLocalHostName(host)) {
                throw IOException("Host gambar lokal tidak diizinkan.")
            }
            return chain.proceed(chain.request())
        }

        private fun isLocalHostName(host: String): Boolean {
            if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) {
                return true
            }
            val literal = host.removePrefix("[").removeSuffix("]")
            val looksLikeIpv4 = IPV4_PATTERN.matches(literal)
            val looksLikeIpv6 = literal.contains(':')
            if (!looksLikeIpv4 && !looksLikeIpv6) return false
            val address = runCatching { InetAddress.getByName(literal) }.getOrNull() ?: return true
            return !IpSafety.isPublic(address)
        }

        private val IPV4_PATTERN = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
    }
}
