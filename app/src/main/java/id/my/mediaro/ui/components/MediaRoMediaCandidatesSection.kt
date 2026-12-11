package id.my.mediaro.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.my.mediaro.R
import id.my.mediaro.domain.model.DownloadEligibility
import id.my.mediaro.domain.model.MediaAvailabilityStatus
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaExtractionResult
import id.my.mediaro.domain.model.MediaExtractionSource
import id.my.mediaro.domain.model.MediaExtractionStatus
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.ui.theme.LocalMediaRoExtendedColors
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
fun MediaRoMediaCandidatesSection(
    result: MediaExtractionResult,
    modifier: Modifier = Modifier,
    onDownload: (MediaCandidate) -> Unit = {},
) {
    val copy = mediaStatusCopy(result.status)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MediaRoIconTile(
                iconRes = R.drawable.ic_video,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(copy.titleRes),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(modifier = Modifier.size(3.dp))
                Text(
                    text = stringResource(copy.bodyRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (result.candidates.isNotEmpty()) {
            Spacer(modifier = Modifier.size(14.dp))
            Text(
                text = stringResource(R.string.media_section_unverified),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.size(8.dp))
            MediaGroups(result.candidates, onDownload)
        }
    }
}

@Composable
private fun MediaGroups(
    candidates: List<MediaCandidate>,
    onDownload: (MediaCandidate) -> Unit,
) {
    val videos = candidates.filter {
        it.mediaType == MediaType.VIDEO && !it.isManifest && !it.isPreview
    }
    val audios = candidates.filter {
        it.mediaType == MediaType.AUDIO && !it.isManifest && !it.isPreview
    }
    val images = candidates.filter {
        it.mediaType == MediaType.IMAGE && !it.isManifest && !it.isPreview
    }
    val previews = candidates.filter { it.isPreview && !it.isManifest }
    val manifests = candidates.filter { it.isManifest }

    MediaGroup(R.string.media_section_video, MediaType.VIDEO, videos, onDownload)
    MediaGroup(R.string.media_section_audio, MediaType.AUDIO, audios, onDownload)
    MediaGroup(R.string.media_section_image, MediaType.IMAGE, images, onDownload)
    MediaGroup(R.string.media_section_preview, MediaType.VIDEO, previews, onDownload)
    MediaGroup(R.string.media_section_manifest, MediaType.VIDEO, manifests, onDownload)
}

@Composable
private fun MediaGroup(
    @StringRes labelRes: Int,
    mediaType: MediaType,
    candidates: List<MediaCandidate>,
    onDownload: (MediaCandidate) -> Unit,
) {
    if (candidates.isEmpty()) return
    Spacer(modifier = Modifier.size(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(typeAccent(mediaType), CircleShape),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "${stringResource(labelRes)} (${candidates.size})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    Spacer(modifier = Modifier.size(8.dp))
    candidates.take(MAX_CANDIDATES_PER_GROUP).forEach { candidate ->
        MediaCandidateCard(candidate, onDownload)
        Spacer(modifier = Modifier.size(10.dp))
    }
    if (candidates.size > MAX_CANDIDATES_PER_GROUP) {
        Text(
            text = stringResource(
                R.string.media_section_more,
                candidates.size - MAX_CANDIDATES_PER_GROUP,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaCandidateCard(
    candidate: MediaCandidate,
    onDownload: (MediaCandidate) -> Unit,
) {
    val eligible = DownloadEligibility.isEligible(candidate)
    val shape = MaterialTheme.shapes.large
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                MediaRoIconTile(
                    iconRes = mediaTypeIcon(candidate.mediaType),
                    containerColor = typeContainer(candidate.mediaType),
                    contentColor = typeContent(candidate.mediaType),
                    size = 42.dp,
                    iconSize = 20.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = candidate.title
                                ?: defaultTitle(candidate),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        candidateTagRes(candidate)?.let { tagRes ->
                            Spacer(modifier = Modifier.width(8.dp))
                            MediaRoStatusTag(
                                text = stringResource(tagRes),
                                tone = if (candidate.availabilityStatus ==
                                    MediaAvailabilityStatus.DRM_PROTECTED
                                ) {
                                    MediaRoStatusTone.ERROR
                                } else {
                                    MediaRoStatusTone.WARNING
                                },
                            )
                        }
                    }
                    candidate.url.toHttpUrlOrNull()?.host?.let { host ->
                        Spacer(modifier = Modifier.size(2.dp))
                        Text(
                            text = host,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            val details = candidateDetails(candidate)
            if (details.isNotEmpty()) {
                Spacer(modifier = Modifier.size(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    details.forEach { detail ->
                        MediaRoDetailChip(detail)
                    }
                }
            }

            Spacer(modifier = Modifier.size(10.dp))
            if (eligible) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = { onDownload(candidate) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("media-download-${candidate.id}"),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.media_section_download),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.media_section_not_downloadable),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MediaRoDetailChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun typeAccent(mediaType: MediaType) = when (mediaType) {
    MediaType.AUDIO -> LocalMediaRoExtendedColors.current.info
    MediaType.IMAGE -> LocalMediaRoExtendedColors.current.accentOrange
    else -> MaterialTheme.colorScheme.primary
}

@Composable
private fun typeContainer(mediaType: MediaType) = when (mediaType) {
    MediaType.AUDIO -> LocalMediaRoExtendedColors.current.infoContainer
    MediaType.IMAGE -> LocalMediaRoExtendedColors.current.accentOrangeContainer
    else -> MaterialTheme.colorScheme.primaryContainer
}

@Composable
private fun typeContent(mediaType: MediaType) = when (mediaType) {
    MediaType.AUDIO -> LocalMediaRoExtendedColors.current.onInfoContainer
    MediaType.IMAGE -> LocalMediaRoExtendedColors.current.onAccentOrangeContainer
    else -> MaterialTheme.colorScheme.onPrimaryContainer
}

@Composable
private fun defaultTitle(candidate: MediaCandidate): String {
    val type = stringResource(mediaTypeLabelRes(candidate.mediaType))
    val quality = candidate.qualityLabel
    return if (quality.isNullOrBlank()) type else "$type · $quality"
}

@Composable
private fun candidateDetails(candidate: MediaCandidate): List<String> {
    val parts = mutableListOf<String>()
    parts += formatLabel(candidate.format)
    candidate.qualityLabel?.takeIf { it.isNotBlank() }?.let(parts::add)
    if (candidate.width != null && candidate.height != null) {
        parts += "${candidate.width}×${candidate.height}"
    }
    candidate.durationSeconds?.let { seconds ->
        parts += formatDuration(seconds)
    }
    candidate.bitrateKbps?.let { parts += "$it kbps" }
    candidate.fileSizeBytes?.let { bytes -> parts += formatFileSize(bytes) }
    parts += stringResource(sourceLabelRes(candidate.source))
    return parts
}

@Composable
private fun formatLabel(format: MediaFormat): String = when (format) {
    MediaFormat.UNKNOWN -> stringResource(R.string.media_format_unknown)
    MediaFormat.HLS -> "HLS"
    MediaFormat.DASH -> "DASH"
    else -> format.storageValue.uppercase(Locale.ROOT)
}

private fun formatDuration(seconds: Long): String {
    val hours = seconds / 3_600
    val minutes = (seconds % 3_600) / 60
    val remaining = seconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, remaining)
    } else {
        "%d:%02d".format(Locale.ROOT, minutes, remaining)
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_073_741_824 -> String.format(Locale.ROOT, "%.1f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576 -> String.format(Locale.ROOT, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024 -> String.format(Locale.ROOT, "%.0f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

@DrawableRes
private fun mediaTypeIcon(mediaType: MediaType): Int = when (mediaType) {
    MediaType.VIDEO -> R.drawable.ic_video
    MediaType.AUDIO -> R.drawable.ic_audio
    MediaType.IMAGE -> R.drawable.ic_image
    else -> R.drawable.ic_download
}

@StringRes
private fun mediaTypeLabelRes(mediaType: MediaType): Int = when (mediaType) {
    MediaType.VIDEO -> R.string.media_section_video
    MediaType.AUDIO -> R.string.media_section_audio
    MediaType.IMAGE -> R.string.media_section_image
    MediaType.UNKNOWN,
    MediaType.OTHER -> R.string.media_section_unknown
}

@StringRes
private fun candidateTagRes(candidate: MediaCandidate): Int? = when {
    candidate.availabilityStatus == MediaAvailabilityStatus.DRM_PROTECTED ->
        R.string.media_section_drm_tag

    candidate.isManifest -> R.string.media_section_manifest_tag
    candidate.isPreview -> R.string.media_section_preview_tag
    else -> null
}

@StringRes
private fun sourceLabelRes(source: MediaExtractionSource): Int = when (source) {
    MediaExtractionSource.OPEN_GRAPH -> R.string.media_source_open_graph
    MediaExtractionSource.TWITTER_CARD -> R.string.media_source_twitter_card
    MediaExtractionSource.HTML_VIDEO -> R.string.media_source_html_video
    MediaExtractionSource.HTML_AUDIO -> R.string.media_source_html_audio
    MediaExtractionSource.JSON_LD -> R.string.media_source_json_ld
    MediaExtractionSource.EMBEDDED_JSON -> R.string.media_source_embedded_json
    MediaExtractionSource.PLATFORM_METADATA -> R.string.media_source_platform_metadata
    MediaExtractionSource.GENERIC_METADATA -> R.string.media_source_generic_metadata
}

private data class MediaStatusCopy(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
)

private fun mediaStatusCopy(status: MediaExtractionStatus): MediaStatusCopy = when (status) {
    MediaExtractionStatus.SUCCESS -> MediaStatusCopy(
        titleRes = R.string.media_section_title_found,
        bodyRes = R.string.media_section_body_found,
    )

    MediaExtractionStatus.PARTIAL_SUCCESS -> MediaStatusCopy(
        titleRes = R.string.media_section_title_partial,
        bodyRes = R.string.media_section_body_partial,
    )

    MediaExtractionStatus.DRM_PROTECTED -> MediaStatusCopy(
        titleRes = R.string.media_section_title_drm,
        bodyRes = R.string.media_section_body_drm,
    )

    MediaExtractionStatus.UNSAFE_MEDIA_URL -> MediaStatusCopy(
        titleRes = R.string.media_section_title_unsafe,
        bodyRes = R.string.media_section_body_unsafe,
    )

    MediaExtractionStatus.INVALID_MEDIA_URL -> MediaStatusCopy(
        titleRes = R.string.media_section_title_invalid,
        bodyRes = R.string.media_section_body_invalid,
    )

    MediaExtractionStatus.UNSUPPORTED_MEDIA -> MediaStatusCopy(
        titleRes = R.string.media_section_title_unsupported,
        bodyRes = R.string.media_section_body_unsupported,
    )

    MediaExtractionStatus.UNSUPPORTED_PLATFORM -> MediaStatusCopy(
        titleRes = R.string.media_section_title_platform,
        bodyRes = R.string.media_section_body_platform,
    )

    MediaExtractionStatus.ACCESS_RESTRICTED -> MediaStatusCopy(
        titleRes = R.string.media_section_title_access,
        bodyRes = R.string.media_section_body_access,
    )

    MediaExtractionStatus.SOURCE_METADATA_UNAVAILABLE -> MediaStatusCopy(
        titleRes = R.string.media_section_title_source,
        bodyRes = R.string.media_section_body_source,
    )

    MediaExtractionStatus.PARSE_ERROR -> MediaStatusCopy(
        titleRes = R.string.media_section_title_parse,
        bodyRes = R.string.media_section_body_parse,
    )

    MediaExtractionStatus.CANCELLED -> MediaStatusCopy(
        titleRes = R.string.media_section_title_cancelled,
        bodyRes = R.string.media_section_body_cancelled,
    )

    MediaExtractionStatus.NO_MEDIA_FOUND -> MediaStatusCopy(
        titleRes = R.string.media_section_title_none,
        bodyRes = R.string.media_section_body_none,
    )

    MediaExtractionStatus.IDLE,
    MediaExtractionStatus.EXTRACTING -> MediaStatusCopy(
        titleRes = R.string.media_section_title_none,
        bodyRes = R.string.media_section_body_none,
    )
}

private const val MAX_CANDIDATES_PER_GROUP = 4
