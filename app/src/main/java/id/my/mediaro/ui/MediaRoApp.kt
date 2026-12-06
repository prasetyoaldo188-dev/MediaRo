package id.my.mediaro.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import id.my.mediaro.R
import id.my.mediaro.data.download.DownloadCoordinator
import id.my.mediaro.data.download.storage.DownloadFileExporter
import id.my.mediaro.data.library.FileAvailability
import id.my.mediaro.data.library.MediaLibraryRepository
import id.my.mediaro.data.library.MediaStoreLibrary
import id.my.mediaro.domain.model.DownloadEligibility
import id.my.mediaro.domain.model.DownloadedMedia
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import id.my.mediaro.domain.repository.DownloadTaskRepository
import id.my.mediaro.domain.repository.NetworkConnectivityRepository
import id.my.mediaro.domain.repository.ScraperRepository
import id.my.mediaro.domain.repository.SettingsRepository
import id.my.mediaro.domain.repository.UrlDetectionRepository
import id.my.mediaro.ui.components.MediaRoBottomBar
import id.my.mediaro.ui.navigation.MediaRoDestination
import id.my.mediaro.ui.screens.downloads.DownloadsScreen
import id.my.mediaro.ui.screens.files.FilesScreen
import id.my.mediaro.ui.screens.home.HomeScreen
import id.my.mediaro.ui.screens.settings.SettingsScreen
import id.my.mediaro.ui.theme.MediaRoTheme
import id.my.mediaro.util.MediaPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MediaRoApp(
    settingsRepository: SettingsRepository,
    networkConnectivityRepository: NetworkConnectivityRepository,
    urlDetectionRepository: UrlDetectionRepository,
    scraperRepository: ScraperRepository,
    downloadTaskRepository: DownloadTaskRepository,
    downloadHistoryRepository: DownloadHistoryRepository,
    downloadCoordinator: DownloadCoordinator,
    downloadFileExporter: DownloadFileExporter,
    mediaStoreLibrary: MediaStoreLibrary,
    mediaLibraryRepository: MediaLibraryRepository,
    sharedUrlText: String? = null,
    onSharedUrlConsumed: () -> Unit = {},
    requestedDestination: String? = null,
    requestedDownloadTaskId: String? = null,
    onDestinationConsumed: () -> Unit = {},
) {
    var destinationName by rememberSaveable { mutableStateOf(MediaRoDestination.HOME.name) }
    val themeModeFlow = remember(settingsRepository) {
        settingsRepository.observeThemeMode()
    }
    val themeMode by themeModeFlow.collectAsState(initial = ThemeMode.SYSTEM)
    val networkStatus by networkConnectivityRepository.status.collectAsState()
    val destination = remember(destinationName) {
        MediaRoDestination.entries.firstOrNull { it.name == destinationName }
            ?: MediaRoDestination.HOME
    }
    val stateHolder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val openChooserLabel = stringResource(R.string.files_open_chooser)
    val snackbarHostState = remember { SnackbarHostState() }
    val downloadStartedMessage = stringResource(R.string.download_started)
    val downloadStartFailedMessage = stringResource(R.string.download_start_failed)
    val downloadNotEligibleMessage = stringResource(R.string.download_not_eligible)
    val notificationDeniedMessage = stringResource(R.string.download_notification_denied)
    val storageDeniedMessage = stringResource(R.string.storage_permission_denied)
    val openFailedMessage = stringResource(R.string.files_open_failed)
    val openMissingMessage = stringResource(R.string.files_open_missing)
    var pendingDownload by remember { mutableStateOf<MediaCandidate?>(null) }

    fun openContent(uriValue: String?, mimeType: String?) {
        val uri = uriValue?.takeIf { it.isNotBlank() }?.let { value -> Uri.parse(value) } ?: return
        val resolvedMimeType = mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
        scope.launch {
            val availability = withContext(Dispatchers.IO) {
                mediaStoreLibrary.availability(uri)
            }
            if (availability == FileAvailability.MISSING) {
                withContext(Dispatchers.IO) {
                    runCatching { mediaLibraryRepository.syncStorageWithDatabase() }
                }
                snackbarHostState.showSnackbar(openMissingMessage)
                return@launch
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolvedMimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(Intent.createChooser(intent, openChooserLabel))
            } catch (error: ActivityNotFoundException) {
                snackbarHostState.showSnackbar(openFailedMessage)
            } catch (error: SecurityException) {
                snackbarHostState.showSnackbar(openFailedMessage)
            }
        }
    }

    fun startDownload(candidate: MediaCandidate) {
        val request = DownloadEligibility.requestFor(candidate)
        if (request == null) {
            scope.launch { snackbarHostState.showSnackbar(downloadNotEligibleMessage) }
            return
        }
        scope.launch {
            runCatching { downloadCoordinator.start(request) }
                .onSuccess {
                    destinationName = MediaRoDestination.DOWNLOADS.name
                    snackbarHostState.showSnackbar(downloadStartedMessage)
                }
                .onFailure {
                    snackbarHostState.showSnackbar(downloadStartFailedMessage)
                }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val candidate = pendingDownload
        pendingDownload = null
        if (!granted) {
            scope.launch { snackbarHostState.showSnackbar(notificationDeniedMessage) }
        }
        candidate?.let(::startDownload)
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val candidate = pendingDownload
        pendingDownload = null
        val granted = grants.values.all { it }
        if (!granted) {
            scope.launch { snackbarHostState.showSnackbar(storageDeniedMessage) }
        }
        candidate?.let { pending ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                pendingDownload = pending
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startDownload(pending)
            }
        }
    }

    fun requestNotificationOrStart(candidate: MediaCandidate) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownload = candidate
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startDownload(candidate)
        }
    }

    fun requestDownload(candidate: MediaCandidate) {
        if (!MediaPermissions.hasLegacyWritePermission(context)) {
            pendingDownload = candidate
            storagePermissionLauncher.launch(MediaPermissions.requestLegacyWritePermissions())
        } else {
            requestNotificationOrStart(candidate)
        }
    }

    LaunchedEffect(sharedUrlText) {
        if (!sharedUrlText.isNullOrBlank()) {
            destinationName = MediaRoDestination.HOME.name
        }
    }

    LaunchedEffect(requestedDestination, requestedDownloadTaskId) {
        val requested = requestedDestination
            ?.let { name -> MediaRoDestination.entries.firstOrNull { it.name == name } }
        when {
            requested != null -> destinationName = requested.name
            !requestedDownloadTaskId.isNullOrBlank() ->
                destinationName = MediaRoDestination.DOWNLOADS.name
        }
        if (requested != null || !requestedDownloadTaskId.isNullOrBlank()) {
            onDestinationConsumed()
        }
    }

    MediaRoTheme(themeMode = themeMode) {
        BackHandler(enabled = destination != MediaRoDestination.HOME) {
            destinationName = MediaRoDestination.HOME.name
        }

        Scaffold(
            bottomBar = {
                MediaRoBottomBar(
                    selected = destination,
                    onSelect = { destinationName = it.name },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                AnimatedContent(
                    targetState = destination,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { it / 14 })
                            .togetherWith(fadeOut(tween(140)))
                    },
                    label = "main-tab",
                ) { target ->
                    stateHolder.SaveableStateProvider(target.name) {
                        when (target) {
                            MediaRoDestination.HOME -> HomeScreen(
                                networkStatus = networkStatus,
                                urlDetectionRepository = urlDetectionRepository,
                                scraperRepository = scraperRepository,
                                sharedUrlText = sharedUrlText,
                                onSharedUrlConsumed = onSharedUrlConsumed,
                                onDownloadCandidate = ::requestDownload,
                            )

                            MediaRoDestination.DOWNLOADS -> DownloadsScreen(
                                repository = downloadTaskRepository,
                                coordinator = downloadCoordinator,
                                onOpenHome = { destinationName = MediaRoDestination.HOME.name },
                                onOpenTask = { task ->
                                    openContent(
                                        task.destinationUri,
                                        task.contentType?.takeIf { it.isNotBlank() } ?: task.mimeType,
                                    )
                                },
                            )

                            MediaRoDestination.FILES -> FilesScreen(
                                historyRepository = downloadHistoryRepository,
                                fileExporter = downloadFileExporter,
                                mediaLibraryRepository = mediaLibraryRepository,
                                onOpenHome = { destinationName = MediaRoDestination.HOME.name },
                                onOpenFile = { media: DownloadedMedia ->
                                    openContent(media.contentUri, media.mimeType)
                                },
                                onDeleteFile = { media ->
                                    withContext(Dispatchers.IO) {
                                        val task = downloadTaskRepository.getById(media.id)
                                        if (task != null) {
                                            runCatching {
                                                downloadCoordinator.delete(media.id)
                                            }.isSuccess
                                        } else {
                                            mediaLibraryRepository.delete(
                                                media.id,
                                                media.contentUri,
                                            )
                                        }
                                    }
                                },
                            )

                            MediaRoDestination.SETTINGS -> SettingsScreen(
                                themeMode = themeMode,
                                onThemeModeChange = { requestedMode ->
                                    scope.launch {
                                        settingsRepository.setThemeMode(requestedMode)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
