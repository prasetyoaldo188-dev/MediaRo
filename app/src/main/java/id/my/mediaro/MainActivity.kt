package id.my.mediaro

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import id.my.mediaro.data.url.SharedTextExtractor
import id.my.mediaro.ui.MediaRoApp

class MainActivity : ComponentActivity() {
    private val sharedUrlText = mutableStateOf<String?>(null)
    private val requestedDestination = mutableStateOf<String?>(null)
    private val requestedDownloadTaskId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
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
                downloadTaskRepository = container.downloadTaskRepository,
                downloadHistoryRepository = container.downloadHistoryRepository,
                downloadCoordinator = container.downloadCoordinator,
                downloadFileExporter = container.downloadFileExporter,
                mediaStoreLibrary = container.mediaStoreLibrary,
                mediaLibraryRepository = container.mediaLibraryRepository,
                sharedUrlText = sharedUrlText.value,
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

    companion object {
        const val EXTRA_DESTINATION = "mediaro.extra.destination"
        const val EXTRA_DOWNLOAD_TASK_ID = "mediaro.extra.download_task_id"
    }
}
