package id.my.mediaro

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import id.my.mediaro.crash.AnrExitReporter
import id.my.mediaro.crash.CrashHandler
import id.my.mediaro.di.AppContainer

class MediaRoApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return
        CrashHandler.install(this)
        container = AppContainer(this)
        container.recoverDownloads()
        AnrExitReporter.reportIfNeeded(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(VideoFrameDecoder.Factory()) }
        .crossfade(true)
        .respectCacheHeaders(false)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.22)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("mediaro_image_cache"))
                .maxSizeBytes(256L * 1024L * 1024L)
                .build()
        }
        .build()

    private fun isCrashProcess(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            getProcessName().endsWith(":crash")
}
