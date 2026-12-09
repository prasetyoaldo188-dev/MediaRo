package id.my.mediaro.data.scraper

import id.my.mediaro.data.media.DrmDetector
import id.my.mediaro.data.media.EmbeddedJsonMediaParser
import id.my.mediaro.data.media.HtmlMediaMetadataParser
import id.my.mediaro.data.media.MediaCandidateDeduplicator
import id.my.mediaro.data.media.MediaCandidateFactory
import id.my.mediaro.data.media.MediaExtractionEngine
import id.my.mediaro.data.media.MediaFormatDetector
import id.my.mediaro.data.media.MediaUrlValidator
import id.my.mediaro.data.media.PlatformMediaExtractorRegistry
import id.my.mediaro.data.scraper.adapter.PlatformScraperRegistry
import id.my.mediaro.data.scraper.fetch.PageFetcher
import id.my.mediaro.data.scraper.parser.HtmlMetadataParser
import id.my.mediaro.data.scraper.security.UnsafeDnsException
import id.my.mediaro.data.url.PlatformCatalog
import id.my.mediaro.data.url.UrlSafety
import id.my.mediaro.domain.model.MediaExtractionError
import id.my.mediaro.domain.model.MediaExtractionResult
import id.my.mediaro.domain.model.MediaExtractionStatus
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.model.UrlDetectionStatus
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.domain.repository.ScraperRepository
import id.my.mediaro.domain.repository.UrlDetectionRepository
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class ScraperRepositoryImpl(
    private val urlDetectionRepository: UrlDetectionRepository,
    private val pageFetcher: PageFetcher,
    private val scraperRegistry: PlatformScraperRegistry,
    private val htmlMetadataParser: HtmlMetadataParser = HtmlMetadataParser(),
    private val mediaExtractionEngine: MediaExtractionEngine =
        defaultMediaExtractionEngine(htmlMetadataParser),
) : ScraperRepository {
    override suspend fun scrape(url: String): ScraperResult = withContext(Dispatchers.IO) {
        try {
            withTimeout(SCRAPE_TIMEOUT_MILLIS) {
                scrapeInternal(url)
            }
        } catch (timeout: TimeoutCancellationException) {
            ScraperResult.failure(
                status = ScraperStatus.TIMEOUT,
                requestUrl = url,
            )
        }
    }

    private suspend fun scrapeInternal(url: String): ScraperResult {
        val detection = urlDetectionRepository.detectCandidate(url)
        val detected = detection.detectedUrl
        val requestUrl = detected?.normalizedUrl ?: url.trim()

        when (detection.status) {
            UrlDetectionStatus.RECOGNIZED,
            UrlDetectionStatus.VALID,
            UrlDetectionStatus.SHORT_LINK_RECOGNIZED -> Unit

            UrlDetectionStatus.UNSUPPORTED_DOMAIN -> return ScraperResult.failure(
                status = ScraperStatus.UNSUPPORTED_DOMAIN,
                requestUrl = requestUrl,
            )

            UrlDetectionStatus.UNSAFE_URL,
            UrlDetectionStatus.UNSUPPORTED_SCHEME -> return ScraperResult.failure(
                status = ScraperStatus.UNSAFE_URL,
                requestUrl = requestUrl,
            )

            else -> return ScraperResult.failure(
                status = ScraperStatus.INVALID_URL,
                requestUrl = requestUrl,
            )
        }

        val detectedUrl = detected ?: return ScraperResult.failure(
            status = ScraperStatus.INVALID_URL,
            requestUrl = requestUrl,
        )
        val platform = detectedUrl.platform ?: return ScraperResult.failure(
            status = ScraperStatus.UNSUPPORTED_PLATFORM,
            requestUrl = requestUrl,
        )
        val initialUrl = requestUrl.toHttpUrlOrNull() ?: return ScraperResult.failure(
            status = ScraperStatus.INVALID_URL,
            requestUrl = requestUrl,
            platform = platform,
        )
        if (!UrlSafety.isSafeRequestUrl(initialUrl)) {
            return ScraperResult.failure(
                status = ScraperStatus.UNSAFE_URL,
                requestUrl = requestUrl,
                platform = platform,
                isShortLink = detectedUrl.isShortLink,
            )
        }

        return try {
            val page = pageFetcher.fetch(initialUrl, platform)
            val document = htmlMetadataParser.parseDocument(page.body, page.finalUrl)
            val metadata = try {
                scraperRegistry.scraperFor(platform).scrape(document, page.finalUrl)
            } catch (exception: Exception) {
                return failure(
                    status = ScraperStatus.PARSE_ERROR,
                    requestUrl = requestUrl,
                    platform = platform,
                    detected = detectedUrl.isShortLink,
                    httpStatus = page.statusCode,
                )
            }
            val mediaExtraction = try {
                mediaExtractionEngine.extract(
                    document = document,
                    baseUrl = page.finalUrl,
                    platform = platform,
                    sourceUrl = page.finalUrl.toString(),
                )
            } catch (exception: Exception) {
                MediaExtractionResult.empty(
                    status = MediaExtractionStatus.PARSE_ERROR,
                    sourceUrl = page.finalUrl.toString(),
                    platform = platform,
                    error = MediaExtractionError.PARSE_ERROR,
                )
            }
            ScraperResult(
                status = if (metadata.hasCoreMetadata) {
                    ScraperStatus.SUCCESS
                } else {
                    ScraperStatus.PARTIAL_SUCCESS
                },
                requestUrl = requestUrl,
                resolvedUrl = page.finalUrl.toString(),
                platform = platform,
                contentKind = PlatformCatalog.classify(platform, page.finalUrl),
                isShortLink = detectedUrl.isShortLink,
                metadata = metadata,
                mediaExtraction = mediaExtraction,
                httpStatus = page.statusCode,
                fetchedAtEpochMillis = page.fetchedAtEpochMillis,
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: ScraperException) {
            failure(
                status = exception.status,
                requestUrl = requestUrl,
                platform = platform,
                detected = detectedUrl.isShortLink,
                httpStatus = exception.httpStatus,
            )
        } catch (exception: IOException) {
            failure(
                status = mapNetworkFailure(exception),
                requestUrl = requestUrl,
                platform = platform,
                detected = detectedUrl.isShortLink,
            )
        } catch (exception: Exception) {
            failure(
                status = ScraperStatus.PARSE_ERROR,
                requestUrl = requestUrl,
                platform = platform,
                detected = detectedUrl.isShortLink,
            )
        }
    }

    private fun failure(
        status: ScraperStatus,
        requestUrl: String,
        platform: UrlPlatform?,
        detected: Boolean,
        httpStatus: Int? = null,
    ): ScraperResult = ScraperResult.failure(
        status = status,
        requestUrl = requestUrl,
        platform = platform,
        isShortLink = detected,
        httpStatus = httpStatus,
    )

    private fun mapNetworkFailure(exception: IOException): ScraperStatus {
        if (exception.hasCause<UnsafeDnsException>()) {
            return ScraperStatus.DNS_REJECTED
        }
        if (exception is SocketTimeoutException || exception is InterruptedIOException) {
            return ScraperStatus.TIMEOUT
        }
        return ScraperStatus.NETWORK_ERROR
    }

    private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean =
        generateSequence(this as Throwable?) { it.cause }.any { it is T }

    private companion object {
        const val SCRAPE_TIMEOUT_MILLIS = 15_000L
    }
}

private fun defaultMediaExtractionEngine(parser: HtmlMetadataParser): MediaExtractionEngine {
    val embeddedJsonParser = EmbeddedJsonMediaParser()
    return MediaExtractionEngine(
        genericParser = HtmlMediaMetadataParser(parser),
        extractorRegistry = PlatformMediaExtractorRegistry(embeddedJsonParser),
        candidateFactory = MediaCandidateFactory(
            urlValidator = MediaUrlValidator(),
            formatDetector = MediaFormatDetector(),
        ),
        deduplicator = MediaCandidateDeduplicator(),
        drmDetector = DrmDetector(),
    )
}
