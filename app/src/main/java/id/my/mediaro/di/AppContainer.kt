package id.my.mediaro.di

import android.content.Context
import id.my.mediaro.BuildConfig
import id.my.mediaro.data.download.DownloadCoordinator
import id.my.mediaro.data.download.crypto.KeystoreUrlCipher
import id.my.mediaro.data.download.engine.DownloadEngine
import id.my.mediaro.data.download.http.DownloadHttpClient
import id.my.mediaro.data.download.http.OkHttpDownloadTransport
import id.my.mediaro.data.download.notification.DownloadNotificationManager
import id.my.mediaro.data.download.scheduler.AndroidDownloadScheduler
import id.my.mediaro.data.download.storage.AndroidDownloadStorage
import id.my.mediaro.data.download.storage.DownloadFileExporter
import id.my.mediaro.data.library.MediaLibraryRepository
import id.my.mediaro.data.library.MediaStoreLibrary
import id.my.mediaro.data.local.database.MediaRoDatabase
import id.my.mediaro.data.local.preferences.ThemePreferencesDataSource
import id.my.mediaro.data.media.DrmDetector
import id.my.mediaro.data.media.EmbeddedJsonMediaParser
import id.my.mediaro.data.media.HtmlMediaMetadataParser
import id.my.mediaro.data.media.MediaCandidateDeduplicator
import id.my.mediaro.data.media.MediaCandidateFactory
import id.my.mediaro.data.media.MediaExtractionEngine
import id.my.mediaro.data.media.MediaFormatDetector
import id.my.mediaro.data.media.MediaUrlValidator
import id.my.mediaro.data.media.PlatformMediaExtractorRegistry
import id.my.mediaro.data.network.connectivity.AndroidNetworkMonitor
import id.my.mediaro.data.network.http.MediaRoHttpClient
import id.my.mediaro.data.provider.ProviderFirstScraperRepository
import id.my.mediaro.data.provider.ScraperProviderTikTokResolver
import id.my.mediaro.data.provider.SnapTikProvider
import id.my.mediaro.data.provider.SsstikProvider
import id.my.mediaro.data.provider.TikDownloaderProvider
import id.my.mediaro.data.provider.TikWmProvider
import id.my.mediaro.data.repository.DownloadCleanupRepositoryImpl
import id.my.mediaro.data.repository.DownloadHistoryRepositoryImpl
import id.my.mediaro.data.repository.DownloadTaskRepositoryImpl
import id.my.mediaro.data.repository.NetworkConnectivityRepositoryImpl
import id.my.mediaro.data.repository.SettingsRepositoryImpl
import id.my.mediaro.data.scraper.ScraperRepositoryImpl
import id.my.mediaro.data.scraper.adapter.PlatformScraperRegistry
import id.my.mediaro.data.scraper.fetch.SafeHttpFetcher
import id.my.mediaro.data.scraper.parser.HtmlMetadataParser
import id.my.mediaro.data.scraper.transport.OkHttpScraperTransport
import id.my.mediaro.data.scraper.transport.ScraperHttpClient
import id.my.mediaro.data.update.GitHubUpdateChecker
import id.my.mediaro.data.url.UrlDetectionRepositoryImpl
import id.my.mediaro.domain.model.AppUpdate
import id.my.mediaro.domain.provider.ScraperProviderFactory
import id.my.mediaro.domain.provider.ScraperServer
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import id.my.mediaro.domain.repository.DownloadTaskRepository
import id.my.mediaro.domain.repository.NetworkConnectivityRepository
import id.my.mediaro.domain.repository.ScraperRepository
import id.my.mediaro.domain.repository.SettingsRepository
import id.my.mediaro.domain.repository.UrlDetectionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppContainer(context: Context) {
    private val applicationContext = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database = MediaRoDatabase.create(applicationContext)
    private val themePreferences = ThemePreferencesDataSource(
        ThemePreferencesDataSource.createDataStore(applicationContext, applicationScope),
    )
    private val networkMonitor = AndroidNetworkMonitor(applicationContext)

    val downloadHistoryRepository: DownloadHistoryRepository =
        DownloadHistoryRepositoryImpl(database.downloadHistoryDao())

    val mediaStoreLibrary = MediaStoreLibrary(applicationContext)
    val mediaLibraryRepository = MediaLibraryRepository(
        library = mediaStoreLibrary,
        historyRepository = downloadHistoryRepository,
    )

    val downloadTaskRepository: DownloadTaskRepository = DownloadTaskRepositoryImpl(
        dao = database.downloadTaskDao(),
        urlCipher = KeystoreUrlCipher(),
    )

    val downloadNotificationManager = DownloadNotificationManager(applicationContext)
    val settingsRepository: SettingsRepository = SettingsRepositoryImpl(themePreferences)
    @Volatile
    private var saveToGalleryEnabled = true
    private val downloadStorage = AndroidDownloadStorage(
        context = applicationContext,
        saveToGallery = { saveToGalleryEnabled },
        saveTreeUri = { settingsRepository.observeSaveTreeUri().first() },
    )

    init {
        applicationScope.launch {
            settingsRepository.observeSaveToGallery().collect { enabled ->
                saveToGalleryEnabled = enabled
            }
        }
    }
    val downloadFileExporter = DownloadFileExporter(applicationContext)
    private val downloadScheduler = AndroidDownloadScheduler(applicationContext)
    val downloadCleanupRepository = DownloadCleanupRepositoryImpl(database.downloadCleanupDao())

    private val tikWmProvider = TikWmProvider()
    private val ssstikProvider = SsstikProvider()
    private val tikDownloaderProvider = TikDownloaderProvider()
    private val snapTikProvider = SnapTikProvider()
    private val tikTokProviderChain = listOf(
        tikWmProvider,
        snapTikProvider,
        tikDownloaderProvider,
        ssstikProvider,
    )
    private val scraperProviderFactory = ScraperProviderFactory(
        servers = listOf(
            ScraperServer(
                id = ScraperProviderFactory.DEFAULT_SERVER_ID,
                label = tikWmProvider.displayName,
                provider = tikWmProvider,
            ),
            ScraperServer(
                id = "server-snaptik",
                label = snapTikProvider.displayName,
                provider = snapTikProvider,
            ),
            ScraperServer(
                id = "server-tikdownloader",
                label = tikDownloaderProvider.displayName,
                provider = tikDownloaderProvider,
            ),
            ScraperServer(
                id = "server-ssstik",
                label = ssstikProvider.displayName,
                provider = ssstikProvider,
            ),
        ),
    )
    private val tikTokLinkResolver = ScraperProviderTikTokResolver(
        providers = scraperProviderFactory,
        providerChain = tikTokProviderChain,
    )

    val urlDetectionRepository: UrlDetectionRepository = UrlDetectionRepositoryImpl()

    private val scraperHttpClient = ScraperHttpClient.create()
    private val htmlMetadataParser = HtmlMetadataParser()
    private val mediaExtractionEngine = MediaExtractionEngine(
        genericParser = HtmlMediaMetadataParser(htmlMetadataParser),
        extractorRegistry = PlatformMediaExtractorRegistry(EmbeddedJsonMediaParser()),
        candidateFactory = MediaCandidateFactory(
            urlValidator = MediaUrlValidator(),
            formatDetector = MediaFormatDetector(),
        ),
        deduplicator = MediaCandidateDeduplicator(),
        drmDetector = DrmDetector(),
    )

    val scraperRepository: ScraperRepository = ProviderFirstScraperRepository(
        fallback = ScraperRepositoryImpl(
            urlDetectionRepository = urlDetectionRepository,
            pageFetcher = SafeHttpFetcher(
                transport = OkHttpScraperTransport(scraperHttpClient),
            ),
            scraperRegistry = PlatformScraperRegistry(htmlMetadataParser),
            htmlMetadataParser = htmlMetadataParser,
            mediaExtractionEngine = mediaExtractionEngine,
        ),
        providers = scraperProviderFactory,
        providerChain = tikTokProviderChain,
    )

    private val downloadEngine = DownloadEngine(
        repository = downloadTaskRepository,
        historyRepository = downloadHistoryRepository,
        storage = downloadStorage,
        transport = OkHttpDownloadTransport(DownloadHttpClient.create()),
        notifier = downloadNotificationManager,
        scraperRepository = scraperRepository,
        cleanupRepository = downloadCleanupRepository,
    )

    val downloadCoordinator = DownloadCoordinator(
        repository = downloadTaskRepository,
        historyRepository = downloadHistoryRepository,
        storage = downloadStorage,
        scheduler = downloadScheduler,
        notifier = downloadNotificationManager,
        executor = downloadEngine,
        cleanupRepository = downloadCleanupRepository,
        tikTokLinkResolver = tikTokLinkResolver,
    )

    fun recoverDownloads() {
        applicationScope.launch {
            runCatching { downloadCoordinator.recoverInterrupted() }
        }
    }

    val networkConnectivityRepository: NetworkConnectivityRepository =
        NetworkConnectivityRepositoryImpl(networkMonitor, applicationScope)

    private val httpClient by lazy { MediaRoHttpClient.create() }

    private val appUpdateChecker by lazy {
        GitHubUpdateChecker(
            client = httpClient,
            userAgent = "MediaRo/${BuildConfig.VERSION_NAME} (+https://github.com/prasetyoaldo188-dev/MediaRo)",
        )
    }

    suspend fun checkForUpdateIfDue(
        currentVersion: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): AppUpdate? = withContext(Dispatchers.IO) {
        val lastChecked = themePreferences.readLastUpdateCheckEpochMillis()
        val elapsed = lastChecked?.let { nowMillis - it }
        if (elapsed != null && elapsed >= 0 && elapsed < UPDATE_CHECK_INTERVAL_MILLIS) {
            return@withContext null
        }
        themePreferences.setLastUpdateCheckEpochMillis(nowMillis)
        appUpdateChecker.checkForUpdate(currentVersion)
    }

    private companion object {
        const val UPDATE_CHECK_INTERVAL_MILLIS = 6L * 60L * 60L * 1000L
    }
}
