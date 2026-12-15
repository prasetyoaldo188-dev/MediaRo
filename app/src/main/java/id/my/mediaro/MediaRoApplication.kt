package id.my.mediaro

import android.app.Application
import android.content.Context
import android.os.Build
import coil3.ImageLoader
import coil3.SingletonImageLoader
import id.my.mediaro.crash.AnrExitReporter
import id.my.mediaro.crash.CrashHandler
import id.my.mediaro.data.utils.DiagnosticLogger
import id.my.mediaro.di.AppContainer
import id.my.mediaro.di.ImageLoaderConfig

class MediaRoApplication : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return
        DiagnosticLogger.install(this)
        CrashHandler.install(this)
        container = AppContainer(this)
        container.recoverDownloads()
        AnrExitReporter.reportIfNeeded(this)
    }

    override fun newImageLoader(context: Context): ImageLoader = ImageLoaderConfig.create(context)

    private fun isCrashProcess(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            getProcessName().endsWith(":crash")
}
