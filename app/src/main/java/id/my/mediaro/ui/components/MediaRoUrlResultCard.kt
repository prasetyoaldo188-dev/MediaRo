package id.my.mediaro.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.my.mediaro.R
import id.my.mediaro.domain.model.DetectedUrl
import id.my.mediaro.domain.model.UrlDetectionResult
import id.my.mediaro.domain.model.UrlDetectionStatus
import id.my.mediaro.ui.theme.LocalMediaRoExtendedColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaRoUrlResultCard(
    result: UrlDetectionResult,
    onSelectCandidate: (DetectedUrl) -> Unit,
    modifier: Modifier = Modifier,
) {
    val copy = detectionCopy(result.status)
    val tone = detectionTone(result.status)

    MediaRoCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.Top) {
            MediaRoIconTile(
                iconRes = copy.iconRes,
                containerColor = tone.containerColor(),
                contentColor = tone.contentColor(),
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
                        text = stringResource(statusTagRes(result.status)),
                        tone = tone,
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

        result.detectedUrl?.let { detectedUrl ->
            Spacer(modifier = Modifier.size(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ResultChip(stringResource(urlPlatformLabelRes(detectedUrl.platform)))
                ResultChip(stringResource(urlContentKindLabelRes(detectedUrl.contentKind)))
                ResultChip(detectedUrl.host)
            }
        }

        if (result.status == UrlDetectionStatus.MULTIPLE_URLS && result.candidates.isNotEmpty()) {
            Spacer(modifier = Modifier.size(14.dp))
            Text(
                text = stringResource(R.string.url_multiple_choose),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            result.candidates.forEach { candidate ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(urlPlatformLabelRes(candidate.platform)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = candidate.normalizedUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = { onSelectCandidate(candidate) }) {
                        Text(stringResource(R.string.url_multiple_select))
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultChip(text: String) {
    MediaRoStatusTag(text = text, tone = MediaRoStatusTone.NEUTRAL)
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

private fun detectionTone(status: UrlDetectionStatus): MediaRoStatusTone = when (status) {
    UrlDetectionStatus.RECOGNIZED,
    UrlDetectionStatus.VALID,
    UrlDetectionStatus.SHORT_LINK_RECOGNIZED -> MediaRoStatusTone.SUCCESS

    UrlDetectionStatus.MULTIPLE_URLS -> MediaRoStatusTone.INFO
    UrlDetectionStatus.EMPTY,
    UrlDetectionStatus.NO_URL_FOUND,
    UrlDetectionStatus.INPUT_TOO_LONG -> MediaRoStatusTone.NEUTRAL

    UrlDetectionStatus.UNSUPPORTED_DOMAIN,
    UrlDetectionStatus.UNSUPPORTED_SCHEME -> MediaRoStatusTone.WARNING

    UrlDetectionStatus.INVALID_FORMAT,
    UrlDetectionStatus.UNSAFE_URL -> MediaRoStatusTone.ERROR
}

private data class DetectionCopy(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    @DrawableRes val iconRes: Int,
)

private fun detectionCopy(status: UrlDetectionStatus): DetectionCopy {
    return when (status) {
        UrlDetectionStatus.EMPTY -> DetectionCopy(
            titleRes = R.string.url_status_empty_title,
            bodyRes = R.string.url_status_empty_body,
            iconRes = R.drawable.ic_link,
        )

        UrlDetectionStatus.INPUT_TOO_LONG -> DetectionCopy(
            titleRes = R.string.url_status_too_long_title,
            bodyRes = R.string.url_status_too_long_body,
            iconRes = R.drawable.ic_info,
        )

        UrlDetectionStatus.NO_URL_FOUND -> DetectionCopy(
            titleRes = R.string.url_status_no_url_title,
            bodyRes = R.string.url_status_no_url_body,
            iconRes = R.drawable.ic_info,
        )

        UrlDetectionStatus.MULTIPLE_URLS -> DetectionCopy(
            titleRes = R.string.url_status_multiple_title,
            bodyRes = R.string.url_status_multiple_body,
            iconRes = R.drawable.ic_link,
        )

        UrlDetectionStatus.VALID -> DetectionCopy(
            titleRes = R.string.url_status_valid_title,
            bodyRes = R.string.url_status_valid_body,
            iconRes = R.drawable.ic_check,
        )

        UrlDetectionStatus.RECOGNIZED -> DetectionCopy(
            titleRes = R.string.url_status_recognized_title,
            bodyRes = R.string.url_status_recognized_body,
            iconRes = R.drawable.ic_check,
        )

        UrlDetectionStatus.SHORT_LINK_RECOGNIZED -> DetectionCopy(
            titleRes = R.string.url_status_short_title,
            bodyRes = R.string.url_status_short_body,
            iconRes = R.drawable.ic_link,
        )

        UrlDetectionStatus.UNSUPPORTED_DOMAIN -> DetectionCopy(
            titleRes = R.string.url_status_domain_title,
            bodyRes = R.string.url_status_domain_body,
            iconRes = R.drawable.ic_info,
        )

        UrlDetectionStatus.UNSUPPORTED_SCHEME -> DetectionCopy(
            titleRes = R.string.url_status_scheme_title,
            bodyRes = R.string.url_status_scheme_body,
            iconRes = R.drawable.ic_shield,
        )

        UrlDetectionStatus.INVALID_FORMAT -> DetectionCopy(
            titleRes = R.string.url_status_invalid_title,
            bodyRes = R.string.url_status_invalid_body,
            iconRes = R.drawable.ic_info,
        )

        UrlDetectionStatus.UNSAFE_URL -> DetectionCopy(
            titleRes = R.string.url_status_unsafe_title,
            bodyRes = R.string.url_status_unsafe_body,
            iconRes = R.drawable.ic_shield,
        )
    }
}

@StringRes
private fun statusTagRes(status: UrlDetectionStatus): Int {
    return when (status) {
        UrlDetectionStatus.RECOGNIZED,
        UrlDetectionStatus.SHORT_LINK_RECOGNIZED -> R.string.url_tag_recognized

        UrlDetectionStatus.VALID -> R.string.url_tag_valid

        UrlDetectionStatus.MULTIPLE_URLS -> R.string.url_tag_multiple

        UrlDetectionStatus.UNSUPPORTED_DOMAIN,
        UrlDetectionStatus.UNSUPPORTED_SCHEME -> R.string.url_tag_unsupported

        UrlDetectionStatus.UNSAFE_URL -> R.string.url_tag_unsafe

        UrlDetectionStatus.EMPTY,
        UrlDetectionStatus.INPUT_TOO_LONG,
        UrlDetectionStatus.NO_URL_FOUND,
        UrlDetectionStatus.INVALID_FORMAT -> R.string.url_tag_attention
    }
}
