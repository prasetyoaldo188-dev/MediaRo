package id.my.mediaro.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import id.my.mediaro.R
import id.my.mediaro.data.download.DownloadCoordinator
import id.my.mediaro.data.download.storage.DownloadFileExporter
import id.my.mediaro.data.library.FileAvailability
import id.my.mediaro.data.library.MediaLibraryRepository
import id.my.mediaro.data.library.MediaStoreLibrary
import id.my.mediaro.domain.model.DownloadEligibility
import id.my.mediaro.domain.model.DownloadQuality
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadedMedia
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import id.my.mediaro.domain.repository.DownloadTaskRepository
import id.my.mediaro.domain.repository.NetworkConnectivityRepository
import id.my.mediaro.domain.repository.ScraperRepository
import id.my.mediaro.domain.repository.SettingsRepository
import id.my.mediaro.domain.repository.UrlDetectionRepository
import id.my.mediaro.ui.components.MediaRoBottomBar
import id.my.mediaro.ui.components.MediaRoNavigationDirection
import id.my.mediaro.ui.components.mediaRoNavigationTransform
import id.my.mediaro.ui.components.rememberMediaRoReducedMotion
import id.my.mediaro.ui.navigation.MediaRoDestination
import id.my.mediaro.ui.player.PlayerActivity
import id.my.mediaro.ui.screens.downloads.DownloadsScreen
import id.my.mediaro.ui.screens.files.FilesScreen
import id.my.mediaro.ui.screens.home.PlatformPickerScreen
import id.my.mediaro.ui.screens.home.PlatformScreen
import id.my.mediaro.ui.screens.settings.SettingsScreen
import id.my.mediaro.ui.theme.MediaRoTheme
import id.my.mediaro.util.MediaPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalSharedTransitionApi::class)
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
    clipboardUrl: String? = null,
    onClipboardConsumed: () -> Unit = {},
    onSharedUrlConsumed: () -> Unit = {},
    requestedDestination: String? = null,
    requestedDownloadTaskId: String? = null,
    onDestinationConsumed: () -> Unit = {},
) {
    var destinationName by rememberSaveable { mutableStateOf(MediaRoDestination.HOME.name) }
    var selectedPlatform by rememberSaveable { mutableStateOf<UrlPlatform?>(null) }
    var settingsResetSignal by rememberSaveable { mutableStateOf(0) }
    var downloadsResetSignal by rememberSaveable { mutableStateOf(0) }
    var filesResetSignal by rememberSaveable { mutableStateOf(0) }
    var pendingClipboardUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val themeModeFlow = remember(settingsRepository) { settingsRepository.observeThemeMode() }
    val themeMode by themeModeFlow.collectAsState(initial = ThemeMode.SYSTEM)
    val smartQualityFlow = remember(settingsRepository) { settingsRepository.observeSmartQuality() }
    val smartQuality by smartQualityFlow.collectAsState(initial = true)
    val clipboardDetectionFlow = remember(settingsRepository) {
        settingsRepository.observeClipboardDetectionEnabled()
    }
    val clipboardDetectionEnabled by clipboardDetectionFlow.collectAsState(initial = true)
    val saveToGalleryFlow = remember(settingsRepository) {
        settingsRepository.observeSaveToGallery()
    }
    val saveToGallery by saveToGalleryFlow.collectAsState(initial = true)
    val downloadQualityFlow = remember(settingsRepository) {
        settingsRepository.observeDownloadQuality()
    }
    val downloadQuality by downloadQualityFlow.collectAsState(initial = DownloadQuality.BEST)
    val saveTreeUriFlow = remember(settingsRepository) {
        settingsRepository.observeSaveTreeUri()
    }
    val saveTreeUri by saveTreeUriFlow.collectAsState(initial = null)
    val networkStatus by networkConnectivityRepository.status.collectAsState()
    val allTasksFlow = remember(downloadTaskRepository) { downloadTaskRepository.observeAll() }
    val allTasks by allTasksFlow.collectAsState(initial = emptyList())
    val destination = remember(destinationName) {
        MediaRoDestination.entries.firstOrNull { it.name == destinationName }
            ?: MediaRoDestination.HOME
    }
    val stateHolder = rememberSaveableStateHolder()
    val platformStateHolder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var contentVisible by remember { mutableStateOf(false) }
    val reducedMotion = rememberMediaRoReducedMotion()
    val contentAlpha by animateFloatAsState(
        targetValue = if (contentVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "app-content-fade",
    )
    LaunchedEffect(Unit) { contentVisible = true }
    val openChooserLabel = stringResource(R.string.files_open_chooser)
    val snackbarHostState = remember { SnackbarHostState() }
    val downloadStartedMessage = stringResource(R.string.download_started)
    val downloadBatchStartedMessage = stringResource(R.string.download_batch_started)
    val downloadStartFailedMessage = stringResource(R.string.download_start_failed)
    val downloadNotEligibleMessage = stringResource(R.string.download_not_eligible)
    val notificationDeniedMessage = stringResource(R.string.download_notification_denied)
    val storageDeniedMessage = stringResource(R.string.storage_permission_denied)
    val openFailedMessage = stringResource(R.string.files_open_failed)
    val openMissingMessage = stringResource(R.string.files_open_missing)
    val clipboardDetectedMessage = stringResource(R.string.clipboard_detected)
    val clipboardActionLabel = stringResource(R.string.clipboard_detected_action)
    val sharePlatformUnknownMessage = stringResource(R.string.share_platform_unknown)
    var pendingDownloads by remember { mutableStateOf<List<MediaCandidate>>(emptyList()) }
    var downloadRequestInFlight by remember { mutableStateOf(false) }
    var knownCompleted by remember { mutableStateOf<Set<String>?>(null) }

    fun openExternally(uri: Uri, mimeType: String?) {
        val resolvedMimeType = mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolvedMimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, openChooserLabel))
        } catch (error: ActivityNotFoundException) {
            scope.launch { snackbarHostState.showSnackbar(openFailedMessage) }
        } catch (error: SecurityException) {
            scope.launch { snackbarHostState.showSnackbar(openFailedMessage) }
        }
    }

    fun openMedia(uriValue: String?, mimeType: String?) {
        val uri = uriValue?.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return
        scope.launch {
            val availability = withContext(Dispatchers.IO) {
                runCatching { mediaStoreLibrary.availability(uri) }
                    .getOrDefault(FileAvailability.UNKNOWN)
            }
            if (availability == FileAvailability.MISSING) {
                withContext(Dispatchers.IO) {
                    runCatching { mediaLibraryRepository.syncStorageWithDatabase() }
                }
                snackbarHostState.showSnackbar(openMissingMessage)
                return@launch
            }
            openExternally(uri, mimeType)
        }
    }

    fun playCandidate(candidate: MediaCandidate) {
        val url = candidate.url.takeIf { it.isNotBlank() } ?: return
        val title = candidate.title?.takeIf { it.isNotBlank() }
        try {
            context.startActivity(PlayerActivity.createIntent(context, url, title))
        } catch (error: ActivityNotFoundException) {
            scope.launch { snackbarHostState.showSnackbar(openFailedMessage) }
        }
    }

    fun playLocalMedia(media: DownloadedMedia) {
        val uri = media.contentUri.takeIf { it.isNotBlank() } ?: return
        if (media.mediaType != MediaType.VIDEO) {
            openMedia(uri, media.mimeType)
            return
        }
        try {
            context.startActivity(
                PlayerActivity.createIntent(context, uri, media.displayName),
            )
        } catch (error: ActivityNotFoundException) {
            scope.launch { snackbarHostState.showSnackbar(openFailedMessage) }
        } catch (error: SecurityException) {
            scope.launch { snackbarHostState.showSnackbar(openFailedMessage) }
        }
    }

    fun enqueueDownloads(candidates: List<MediaCandidate>) {
        val eligible = candidates.filter { DownloadEligibility.requestFor(it) != null }
        if (eligible.isEmpty()) {
            downloadRequestInFlight = false
            scope.launch { snackbarHostState.showSnackbar(downloadNotEligibleMessage) }
            return
        }
        scope.launch {
            try {
                var started = 0
                eligible.forEach { candidate ->
                    val request = DownloadEligibility.requestFor(candidate) ?: return@forEach
                    runCatching { downloadCoordinator.start(request) }
                        .onSuccess { started += 1 }
                }
                if (started > 0) {
                    destinationName = MediaRoDestination.DOWNLOADS.name
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    snackbarHostState.showSnackbar(
                        if (started == 1) {
                            downloadStartedMessage
                        } else {
                            downloadBatchStartedMessage.format(started)
                        },
                    )
                } else {
                    snackbarHostState.showSnackbar(downloadStartFailedMessage)
                }
            } finally {
                downloadRequestInFlight = false
            }
        }
    }

    fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val candidates = pendingDownloads
        pendingDownloads = emptyList()
        if (!granted) {
            scope.launch { snackbarHostState.showSnackbar(notificationDeniedMessage) }
        }
        if (candidates.isNotEmpty()) {
            enqueueDownloads(candidates)
        } else {
            downloadRequestInFlight = false
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val candidates = pendingDownloads
        pendingDownloads = emptyList()
        val granted = grants.values.all { it }
        if (!granted) {
            scope.launch { snackbarHostState.showSnackbar(storageDeniedMessage) }
        }
        if (granted && candidates.isNotEmpty()) {
            if (needsNotificationPermission()) {
                pendingDownloads = candidates
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                enqueueDownloads(candidates)
            }
        } else {
            downloadRequestInFlight = false
        }
    }

    fun requestDownloads(candidates: List<MediaCandidate>) {
        if (candidates.isEmpty() || downloadRequestInFlight) return
        downloadRequestInFlight = true
        if (!MediaPermissions.hasLegacyWritePermission(context)) {
            pendingDownloads = candidates
            storagePermissionLauncher.launch(MediaPermissions.requestLegacyWritePermissions())
        } else if (needsNotificationPermission()) {
            pendingDownloads = candidates
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            enqueueDownloads(candidates)
        }
    }

    fun requestDownload(candidate: MediaCandidate) = requestDownloads(listOf(candidate))

    LaunchedEffect(sharedUrlText) {
        val sharedText = sharedUrlText?.trim()
        if (sharedText.isNullOrEmpty()) {
            return@LaunchedEffect
        }
        val detection = urlDetectionRepository.detect(sharedText)
        val platform = detection.detectedUrl?.platform
            ?: detection.candidates.firstOrNull()?.platform
        destinationName = MediaRoDestination.HOME.name
        if (platform == null || platform != UrlPlatform.TIKTOK) {
            selectedPlatform = null
            pendingClipboardUrl = null
            onSharedUrlConsumed()
            scope.launch { snackbarHostState.showSnackbar(sharePlatformUnknownMessage) }
        } else {
            pendingClipboardUrl = null
            selectedPlatform = platform
        }
    }

    LaunchedEffect(clipboardUrl) {
        val detected = clipboardUrl
        if (!detected.isNullOrBlank()) {
            val result = snackbarHostState.showSnackbar(
                message = clipboardDetectedMessage,
                actionLabel = clipboardActionLabel,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                val platform = urlDetectionRepository.detect(detected)
                    .detectedUrl
                    ?.platform
                if (platform != null) {
                    pendingClipboardUrl = detected
                    selectedPlatform = platform
                    destinationName = MediaRoDestination.HOME.name
                } else {
                    pendingClipboardUrl = null
                    snackbarHostState.showSnackbar(sharePlatformUnknownMessage)
                }
            }
            onClipboardConsumed()
        }
    }

    LaunchedEffect(allTasks) {
        val completed = allTasks
            .filter { it.status == DownloadStatus.COMPLETED }
            .mapTo(mutableSetOf()) { it.id }
        val previous = knownCompleted
        if (previous != null && completed.size > previous.size) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        knownCompleted = completed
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentAlpha
                },
        ) {
            Scaffold(
                bottomBar = {
                    MediaRoBottomBar(
                        selected = destination,
                        onSelect = { target ->
                            val alreadySelected = target == destination
                            when (target) {
                                MediaRoDestination.HOME -> selectedPlatform = null
                                MediaRoDestination.DOWNLOADS -> {
                                    if (alreadySelected) downloadsResetSignal += 1
                                }

                                MediaRoDestination.FILES -> {
                                    if (alreadySelected) filesResetSignal += 1
                                }

                                MediaRoDestination.SETTINGS -> {
                                    if (alreadySelected) settingsResetSignal += 1
                                }
                            }
                            destinationName = target.name
                        },
                        reducedMotion = reducedMotion,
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
                            mediaRoNavigationTransform(
                                direction = if (targetState.ordinal > initialState.ordinal) {
                                    MediaRoNavigationDirection.FORWARD
                                } else {
                                    MediaRoNavigationDirection.BACK
                                },
                                reducedMotion = reducedMotion,
                            )
                        },
                        label = "main-tab",
                    ) { target ->
                        stateHolder.SaveableStateProvider(target.name) {
                            when (target) {
                                MediaRoDestination.HOME -> {
                                    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                                        val sharedTransitionScope = this
                                        AnimatedContent(
                                            targetState = selectedPlatform,
                                            modifier = Modifier.fillMaxSize(),
                                            transitionSpec = {
                                                mediaRoNavigationTransform(
                                                    direction = if (targetState == null) {
                                                        MediaRoNavigationDirection.BACK
                                                    } else {
                                                        MediaRoNavigationDirection.FORWARD
                                                    },
                                                    reducedMotion = reducedMotion,
                                                )
                                            },
                                            label = "platform-navigation",
                                        ) { platform ->
                                            val animatedVisibilityScope = this
                                            if (platform == null) {
                                                PlatformPickerScreen(
                                                    networkStatus = networkStatus,
                                                    onSelectPlatform = { selected ->
                                                        selectedPlatform = selected
                                                    },
                                                    onAnalyze = { input ->
                                                        val detection = urlDetectionRepository.detect(input)
                                                        val targetPlatform = detection.detectedUrl?.platform
                                                            ?: detection.candidates.firstOrNull()?.platform
                                                            ?: UrlPlatform.TIKTOK
                                                        pendingClipboardUrl = input
                                                        selectedPlatform = targetPlatform
                                                    },
                                                    sharedTransitionScope = sharedTransitionScope,
                                                    animatedVisibilityScope = animatedVisibilityScope,
                                                )
                                            } else {
                                                platformStateHolder.SaveableStateProvider(platform.name) {
                                                    PlatformScreen(
                                                        platform = platform,
                                                        networkStatus = networkStatus,
                                                        urlDetectionRepository = urlDetectionRepository,
                                                        scraperRepository = scraperRepository,
                                                        smartQualityEnabled = smartQuality,
                                                        defaultDownloadQuality = downloadQuality,
                                                        downloadInProgress = downloadRequestInFlight,
                                                        sharedUrlText = pendingClipboardUrl ?: sharedUrlText,
                                                        onSharedUrlConsumed = {
                                                            pendingClipboardUrl = null
                                                            onSharedUrlConsumed()
                                                        },
                                                        onBack = { selectedPlatform = null },
                                                        onDownloadCandidate = { candidate ->
                                                            requestDownload(candidate)
                                                        },
                                                        onDownloadBatch = { candidates ->
                                                            requestDownloads(candidates)
                                                        },
                                                        onPlayCandidate = ::playCandidate,
                                                        sharedTransitionScope = sharedTransitionScope,
                                                        animatedVisibilityScope = animatedVisibilityScope,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                MediaRoDestination.DOWNLOADS -> DownloadsScreen(
                                    repository = downloadTaskRepository,
                                    coordinator = downloadCoordinator,
                                    onOpenHome = { destinationName = MediaRoDestination.HOME.name },
                                    onOpenTask = { task ->
                                        openMedia(
                                            task.destinationUri,
                                            task.contentType?.takeIf { it.isNotBlank() }
                                                ?: task.mimeType,
                                        )
                                    },
                                    resetSignal = downloadsResetSignal,
                                )

                                MediaRoDestination.FILES -> FilesScreen(
                                    historyRepository = downloadHistoryRepository,
                                    fileExporter = downloadFileExporter,
                                    mediaLibraryRepository = mediaLibraryRepository,
                                    onOpenHome = { destinationName = MediaRoDestination.HOME.name },
                                    onOpenFile = { media: DownloadedMedia ->
                                        playLocalMedia(media)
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
                                    resetSignal = filesResetSignal,
                                )

                                MediaRoDestination.SETTINGS -> SettingsScreen(
                                    themeMode = themeMode,
                                    smartQuality = smartQuality,
                                    clipboardDetectionEnabled = clipboardDetectionEnabled,
                                    saveToGallery = saveToGallery,
                                    downloadQuality = downloadQuality,
                                    saveTreeUri = saveTreeUri,
                                    resetSignal = settingsResetSignal,
                                    onThemeModeChange = { requestedMode ->
                                        scope.launch { settingsRepository.setThemeMode(requestedMode) }
                                    },
                                    onSmartQualityChange = { enabled ->
                                        scope.launch { settingsRepository.setSmartQuality(enabled) }
                                    },
                                    onClipboardDetectionChange = { enabled ->
                                        scope.launch {
                                            settingsRepository.setClipboardDetectionEnabled(enabled)
                                        }
                                    },
                                    onSaveToGalleryChange = { enabled ->
                                        scope.launch { settingsRepository.setSaveToGallery(enabled) }
                                    },
                                    onDownloadQualityChange = { quality ->
                                        scope.launch { settingsRepository.setDownloadQuality(quality) }
                                    },
                                    onSaveTreeUriChange = { uri ->
                                        scope.launch { settingsRepository.setSaveTreeUri(uri) }
                                    },
                                    onBack = { destinationName = MediaRoDestination.HOME.name },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
