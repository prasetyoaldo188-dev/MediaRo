package id.my.mediaro

import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import id.my.mediaro.data.url.SharedTextExtractor
import id.my.mediaro.ui.MediaRoApp
import id.my.mediaro.util.ClipboardUrlDetector

class MainActivity : ComponentActivity() {
    private val sharedUrlText = mutableStateOf<String?>(null)
    private val clipboardUrl = mutableStateOf<String?>(null)
    private val requestedDestination = mutableStateOf<String?>(null)
    private val requestedDownloadTaskId = mutableStateOf<String?>(null)
    private var lastClipboardText: String? = null
    private var lastClipboardUrl: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { splash ->
            splash.iconView.animate()
                .scaleX(0.94f)
                .scaleY(0.94f)
                .setDuration(320L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            splash.view.animate()
                .alpha(0f)
                .setDuration(320L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { splash.remove() }
                .start()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MediaRoApplication).container
        sharedUrlText.value = SharedTextExtractor.extractText(this, intent)
        requestedDestination.value = intent.getStringExtra(EXTRA_DESTINATION)
        requestedDownloadTaskId.value = intent.getStringExtra(EXTRA_DOWNLOAD_TASK_ID)
        setContent {
            MediaRoApp(
                settingsRepository = container.settingsRepository,
                networkConnectivityRepository = container.networkConnectivityRepository,
                urlDetectionRepository = container.urlDetectionRepository,
                scraperRepository = container.scraperRepository,
                appUpdateRepository = container.appUpdateChecker,
                downloadTaskRepository = container.downloadTaskRepository,
                downloadHistoryRepository = container.downloadHistoryRepository,
                downloadCoordinator = container.downloadCoordinator,
                downloadFileExporter = container.downloadFileExporter,
                mediaStoreLibrary = container.mediaStoreLibrary,
                mediaLibraryRepository = container.mediaLibraryRepository,
                sharedUrlText = sharedUrlText.value,
                clipboardUrl = clipboardUrl.value,
                onClipboardConsumed = { clipboardUrl.value = null },
                onSharedUrlConsumed = {
                    sharedUrlText.value = null
                    SharedTextExtractor.consume(intent)
                },
                requestedDestination = requestedDestination.value,
                requestedDownloadTaskId = requestedDownloadTaskId.value,
                onDestinationConsumed = {
                    requestedDestination.value = null
                    requestedDownloadTaskId.value = null
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedUrlText.value = SharedTextExtractor.extractText(this, intent)
        requestedDestination.value = intent.getStringExtra(EXTRA_DESTINATION)
        requestedDownloadTaskId.value = intent.getStringExtra(EXTRA_DOWNLOAD_TASK_ID)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) detectClipboardUrl()
    }

    private fun detectClipboardUrl() {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount <= 0) return
        val text = runCatching {
            clip.getItemAt(0).coerceToText(this)?.toString()
        }.getOrNull() ?: return
        if (text == lastClipboardText) return
        lastClipboardText = text
        val detected = ClipboardUrlDetector.detect(text)
        if (detected != null && detected != lastClipboardUrl) {
            lastClipboardUrl = detected
            clipboardUrl.value = detected
        }
    }

    companion object {
        const val EXTRA_DESTINATION = "mediaro.extra.destination"
        const val EXTRA_DOWNLOAD_TASK_ID = "mediaro.extra.download_task_id"
    }
}
