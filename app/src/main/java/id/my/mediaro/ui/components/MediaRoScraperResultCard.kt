package id.my.mediaro.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.my.mediaro.R
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.ui.screens.home.ScraperUiState
import id.my.mediaro.ui.theme.LocalMediaRoExtendedColors
import id.my.mediaro.ui.theme.MediaRoSpacing

@Composable
fun MediaRoScraperResultCard(
    state: ScraperUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onDownloadCandidate: (MediaCandidate) -> Unit = {},
) {
    if (!state.isLoading && state.result == null) return
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = shape,
            )
            .padding(MediaRoSpacing.md),
    ) {
        if (state.isLoading) {
            ScraperLoadingCard(onCancel = onCancel, modifier = Modifier)
        } else {
            state.result?.let { result ->
                ScraperResultContent(
                    result = result,
                    onRetry = onRetry,
                    modifier = Modifier,
                    onDownloadCandidate = onDownloadCandidate,
                )
            }
        }
    }
}

@Composable
private fun ScraperLoadingCard(
    onCancel: () -> Unit,
    modifier: Modifier,
) {
    val loadingTitle = stringResource(R.string.scraper_loading_title)
    Column(modifier = modifier.fillMaxWidth().testTag("scraper-loading")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MediaRoLoadingGlyph()
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = loadingTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.size(3.dp))
                Text(
                    text = stringResource(R.string.scraper_loading_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.size(16.dp))
        MediaRoShimmerLine(width = 220.dp, height = 14.dp)
        Spacer(modifier = Modifier.size(10.dp))
        MediaRoShimmerLine(width = 280.dp, height = 12.dp)
        Spacer(modifier = Modifier.size(8.dp))
        MediaRoShimmerLine(width = 160.dp, height = 12.dp)
        Spacer(modifier = Modifier.size(6.dp))
        TextButton(
            onClick = onCancel,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("scraper-cancel"),
        ) {
            Text(stringResource(R.string.scraper_cancel))
        }
    }
}

@Composable
private fun ScraperResultContent(
    result: ScraperResult,
    onRetry: () -> Unit,
    modifier: Modifier,
    onDownloadCandidate: (MediaCandidate) -> Unit,
) {
    val media = result.mediaExtraction
    if (media != null && media.candidates.isNotEmpty()) {
        MediaRoMediaCandidatesSection(
            result = media,
            modifier = modifier.testTag("scraper-result"),
            onDownload = onDownloadCandidate,
        )
        return
    }

    val copy = scraperStatusCopy(result.status)
    Column(modifier = modifier.fillMaxWidth().testTag("scraper-result")) {
        Row(verticalAlignment = Alignment.Top) {
            MediaRoIconTile(
                iconRes = copy.iconRes,
                containerColor = copy.tone.containerColor(),
                contentColor = copy.tone.contentColor(),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(copy.titleRes),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MediaRoStatusTag(
                        text = stringResource(scraperTagRes(result.status)),
                        tone = copy.tone,
                    )
                }
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = stringResource(copy.bodyRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (result.canRetry) {
            Spacer(modifier = Modifier.size(12.dp))
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("scraper-retry"),
            ) {
                Text(stringResource(R.string.scraper_retry))
            }
        }
    }
}

@Composable
private fun MediaRoStatusTone.containerColor() = when (this) {
    MediaRoStatusTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
    MediaRoStatusTone.SUCCESS -> LocalMediaRoExtendedColors.current.successContainer
    MediaRoStatusTone.WARNING -> LocalMediaRoExtendedColors.current.warningContainer
    MediaRoStatusTone.ERROR -> MaterialTheme.colorScheme.errorContainer
    MediaRoStatusTone.INFO -> LocalMediaRoExtendedColors.current.infoContainer
    MediaRoStatusTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
private fun MediaRoStatusTone.contentColor() = when (this) {
    MediaRoStatusTone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
    MediaRoStatusTone.SUCCESS -> LocalMediaRoExtendedColors.current.onSuccessContainer
    MediaRoStatusTone.WARNING -> LocalMediaRoExtendedColors.current.onWarningContainer
    MediaRoStatusTone.ERROR -> MaterialTheme.colorScheme.onErrorContainer
    MediaRoStatusTone.INFO -> LocalMediaRoExtendedColors.current.onInfoContainer
    MediaRoStatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

private data class ScraperCopy(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    @DrawableRes val iconRes: Int,
    val tone: MediaRoStatusTone,
)

private fun scraperStatusCopy(status: ScraperStatus): ScraperCopy = when (status) {
    ScraperStatus.IDLE -> ScraperCopy(
        titleRes = R.string.scraper_idle_title,
        bodyRes = R.string.scraper_idle_body,
        iconRes = R.drawable.ic_link,
        tone = MediaRoStatusTone.NEUTRAL,
    )

    ScraperStatus.FETCHING -> ScraperCopy(
        titleRes = R.string.scraper_loading_title,
        bodyRes = R.string.scraper_loading_body,
        iconRes = R.drawable.ic_search,
        tone = MediaRoStatusTone.PRIMARY,
    )

    ScraperStatus.SUCCESS -> ScraperCopy(
        titleRes = R.string.scraper_success_title,
        bodyRes = R.string.scraper_success_body,
        iconRes = R.drawable.ic_check,
        tone = MediaRoStatusTone.SUCCESS,
    )

    ScraperStatus.PARTIAL_SUCCESS -> ScraperCopy(
        titleRes = R.string.scraper_partial_title,
        bodyRes = R.string.scraper_partial_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.WARNING,
    )

    ScraperStatus.UNSUPPORTED_PLATFORM -> ScraperCopy(
        titleRes = R.string.scraper_unsupported_platform_title,
        bodyRes = R.string.scraper_unsupported_platform_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.WARNING,
    )

    ScraperStatus.UNSUPPORTED_DOMAIN -> ScraperCopy(
        titleRes = R.string.scraper_unsupported_domain_title,
        bodyRes = R.string.scraper_unsupported_domain_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.WARNING,
    )

    ScraperStatus.UNSUPPORTED_CONTENT_TYPE -> ScraperCopy(
        titleRes = R.string.scraper_content_type_title,
        bodyRes = R.string.scraper_content_type_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.WARNING,
    )

    ScraperStatus.INVALID_URL -> ScraperCopy(
        titleRes = R.string.scraper_invalid_url_title,
        bodyRes = R.string.scraper_invalid_url_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.ERROR,
    )

    ScraperStatus.UNSAFE_URL -> ScraperCopy(
        titleRes = R.string.scraper_unsafe_url_title,
        bodyRes = R.string.scraper_unsafe_url_body,
        iconRes = R.drawable.ic_shield,
        tone = MediaRoStatusTone.ERROR,
    )

    ScraperStatus.DNS_REJECTED -> ScraperCopy(
        titleRes = R.string.scraper_dns_title,
        bodyRes = R.string.scraper_dns_body,
        iconRes = R.drawable.ic_shield,
        tone = MediaRoStatusTone.ERROR,
    )

    ScraperStatus.REDIRECT_REJECTED -> ScraperCopy(
        titleRes = R.string.scraper_redirect_title,
        bodyRes = R.string.scraper_redirect_body,
        iconRes = R.drawable.ic_shield,
        tone = MediaRoStatusTone.ERROR,
    )

    ScraperStatus.HTTP_ERROR -> ScraperCopy(
        titleRes = R.string.scraper_http_title,
        bodyRes = R.string.scraper_http_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.ERROR,
    )

    ScraperStatus.NETWORK_ERROR -> ScraperCopy(
        titleRes = R.string.scraper_network_title,
        bodyRes = R.string.scraper_network_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.ERROR,
    )

    ScraperStatus.TIMEOUT -> ScraperCopy(
        titleRes = R.string.scraper_timeout_title,
        bodyRes = R.string.scraper_timeout_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.WARNING,
    )

    ScraperStatus.RESPONSE_TOO_LARGE -> ScraperCopy(
        titleRes = R.string.scraper_too_large_title,
        bodyRes = R.string.scraper_too_large_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.WARNING,
    )

    ScraperStatus.ACCESS_RESTRICTED -> ScraperCopy(
        titleRes = R.string.scraper_restricted_title,
        bodyRes = R.string.scraper_restricted_body,
        iconRes = R.drawable.ic_shield,
        tone = MediaRoStatusTone.WARNING,
    )

    ScraperStatus.PARSE_ERROR -> ScraperCopy(
        titleRes = R.string.scraper_parse_title,
        bodyRes = R.string.scraper_parse_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.ERROR,
    )

    ScraperStatus.CANCELLED -> ScraperCopy(
        titleRes = R.string.scraper_cancelled_title,
        bodyRes = R.string.scraper_cancelled_body,
        iconRes = R.drawable.ic_info,
        tone = MediaRoStatusTone.NEUTRAL,
    )
}

@StringRes
private fun scraperTagRes(status: ScraperStatus): Int = when (status) {
    ScraperStatus.SUCCESS -> R.string.scraper_tag_success
    ScraperStatus.PARTIAL_SUCCESS -> R.string.scraper_tag_partial
    ScraperStatus.FETCHING -> R.string.scraper_tag_processing
    ScraperStatus.CANCELLED -> R.string.scraper_tag_cancelled
    ScraperStatus.IDLE -> R.string.scraper_tag_idle
    else -> R.string.scraper_tag_failed
}
