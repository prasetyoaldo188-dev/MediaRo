package id.my.mediaro.ui.screens.downloads

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import id.my.mediaro.R
import id.my.mediaro.data.download.DownloadCoordinator
import id.my.mediaro.domain.model.DownloadError
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.repository.DownloadTaskRepository
import id.my.mediaro.ui.components.MediaRoCard
import id.my.mediaro.ui.components.MediaRoEmptyState
import id.my.mediaro.ui.components.MediaRoFilterChip
import id.my.mediaro.ui.components.MediaRoFilterRow
import id.my.mediaro.ui.components.MediaRoIconTile
import id.my.mediaro.ui.components.MediaRoScreen
import id.my.mediaro.ui.components.MediaRoStatusTag
import id.my.mediaro.ui.components.MediaRoStatusTone
import id.my.mediaro.ui.components.MediaRoSummaryTile
import id.my.mediaro.ui.theme.LocalMediaRoExtendedColors
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTheme
import id.my.mediaro.util.ByteSizeFormatter
import java.util.Locale

private enum class DownloadFilter(@StringRes val labelRes: Int) {
    ALL(R.string.downloads_filter_all),
    ACTIVE(R.string.downloads_filter_active),
    QUEUED(R.string.downloads_filter_queued),
    PAUSED(R.string.downloads_filter_paused),
    COMPLETED(R.string.downloads_filter_completed),
    FAILED(R.string.downloads_filter_failed),
    CANCELLED(R.string.downloads_filter_cancelled),
}

@Composable
fun DownloadsScreen(
    repository: DownloadTaskRepository,
    coordinator: DownloadCoordinator,
    onOpenHome: () -> Unit,
    onOpenTask: (DownloadTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: DownloadsViewModel = viewModel(
        factory = DownloadsViewModel.factory(repository, coordinator),
    )
    val tasks by viewModel.tasks.collectAsState()
    val actionFailed by viewModel.actionFailed.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(actionFailed) {
        if (actionFailed) {
            Toast.makeText(
                context,
                R.string.downloads_action_failed,
                Toast.LENGTH_SHORT,
            ).show()
            viewModel.acknowledgeActionFailure()
        }
    }

    DownloadsScreenContent(
        tasks = tasks,
        onOpenHome = onOpenHome,
        onOpenTask = onOpenTask,
        onPause = viewModel::pause,
        onResume = viewModel::resume,
        onRetry = viewModel::retry,
        onCancel = viewModel::cancel,
        onDelete = viewModel::delete,
        modifier = modifier,
    )
}

@Composable
private fun DownloadsScreenContent(
    tasks: List<DownloadTask>,
    onOpenHome: () -> Unit,
    onOpenTask: (DownloadTask) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filterName by rememberSaveable { mutableStateOf(DownloadFilter.ALL.name) }
    var pendingDelete by remember { mutableStateOf<DownloadTask?>(null) }
    val filter = DownloadFilter.entries.firstOrNull { it.name == filterName }
        ?: DownloadFilter.ALL
    val filtered = tasks.filter { task -> filter.matches(task.status) }
    val emptyTitle = when (filter) {
        DownloadFilter.ALL -> R.string.downloads_empty_all_title
        DownloadFilter.ACTIVE -> R.string.downloads_empty_active_title
        DownloadFilter.QUEUED -> R.string.downloads_empty_queued_title
        DownloadFilter.PAUSED -> R.string.downloads_empty_paused_title
        DownloadFilter.COMPLETED -> R.string.downloads_empty_completed_title
        DownloadFilter.FAILED -> R.string.downloads_empty_failed_title
        DownloadFilter.CANCELLED -> R.string.downloads_empty_cancelled_title
    }
    val emptyDescription = when (filter) {
        DownloadFilter.ALL -> R.string.downloads_empty_all_body
        DownloadFilter.ACTIVE -> R.string.downloads_empty_active_body
        DownloadFilter.QUEUED -> R.string.downloads_empty_queued_body
        DownloadFilter.PAUSED -> R.string.downloads_empty_paused_body
        DownloadFilter.COMPLETED -> R.string.downloads_empty_completed_body
        DownloadFilter.FAILED -> R.string.downloads_empty_failed_body
        DownloadFilter.CANCELLED -> R.string.downloads_empty_cancelled_body
    }

    pendingDelete?.let { task ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.download_delete_title)) },
            text = { Text(stringResource(R.string.download_delete_body, task.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDelete(task.id)
                    },
                ) {
                    Text(stringResource(R.string.download_action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.dialog_close))
                }
            },
        )
    }

    MediaRoScreen(modifier = modifier) {
        Text(
            text = stringResource(R.string.downloads_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
        Text(
            text = stringResource(R.string.downloads_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.xs),
        ) {
            MediaRoSummaryTile(
                label = stringResource(R.string.downloads_summary_total),
                value = tasks.size.toString(),
                modifier = Modifier.weight(1f),
            )
            MediaRoSummaryTile(
                label = stringResource(R.string.downloads_summary_active),
                value = tasks.count { it.status.isActive }.toString(),
                modifier = Modifier.weight(1f),
                tone = MediaRoStatusTone.PRIMARY,
            )
            MediaRoSummaryTile(
                label = stringResource(R.string.downloads_summary_completed),
                value = tasks.count { it.status == DownloadStatus.COMPLETED }.toString(),
                modifier = Modifier.weight(1f),
                tone = MediaRoStatusTone.SUCCESS,
            )
            MediaRoSummaryTile(
                label = stringResource(R.string.downloads_summary_failed),
                value = tasks.count { it.status.isFailure }.toString(),
                modifier = Modifier.weight(1f),
                tone = MediaRoStatusTone.ERROR,
            )
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
        MediaRoFilterRow {
            DownloadFilter.entries.forEach { item ->
                MediaRoFilterChip(
                    selected = filter == item,
                    label = stringResource(item.labelRes),
                    onClick = { filterName = item.name },
                )
            }
        }

        if (filtered.isEmpty()) {
            Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
            MediaRoEmptyState(
                iconRes = R.drawable.ic_download,
                title = stringResource(emptyTitle),
                description = stringResource(emptyDescription),
                actionLabel = stringResource(
                    if (filter == DownloadFilter.ALL) {
                        R.string.action_open_home
                    } else {
                        R.string.action_show_all
                    },
                ),
                onAction = {
                    if (filter == DownloadFilter.ALL) {
                        onOpenHome()
                    } else {
                        filterName = DownloadFilter.ALL.name
                    }
                },
            )
        } else {
            Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
            filtered.forEach { task ->
                DownloadTaskCard(
                    task = task,
                    onOpen = { onOpenTask(task) },
                    onPause = { onPause(task.id) },
                    onResume = { onResume(task.id) },
                    onRetry = { onRetry(task.id) },
                    onCancel = { onCancel(task.id) },
                    onDelete = { pendingDelete = task },
                )
                Spacer(modifier = Modifier.size(10.dp))
            }
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    MediaRoCard(modifier = Modifier.testTag("download-task-${task.id}")) {
        Row(verticalAlignment = Alignment.Top) {
            MediaRoIconTile(
                iconRes = mediaIcon(task.mediaType),
                containerColor = task.status.tone().containerColor(),
                contentColor = task.status.tone().contentColor(),
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = task.displayName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MediaRoStatusTag(
                        text = stringResource(statusLabelRes(task.status)),
                        tone = task.status.tone(),
                    )
                }
                Spacer(modifier = Modifier.size(3.dp))
                Text(
                    text = detailsText(task),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                task.error?.let { error ->
                    Spacer(modifier = Modifier.size(3.dp))
                    Text(
                        text = stringResource(errorLabelRes(error)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (task.status == DownloadStatus.NEEDS_USER_ACTION) {
                    Spacer(modifier = Modifier.size(3.dp))
                    Text(
                        text = stringResource(R.string.download_needs_action_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (task.status.isActive) {
            Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
            val progress = task.progressFraction
            if (progress != null && task.status == DownloadStatus.DOWNLOADING) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                task.status.canPause -> {
                    DownloadAction(textRes = R.string.download_action_pause, onClick = onPause)
                    DownloadAction(textRes = R.string.download_action_cancel, onClick = onCancel)
                }

                task.status.canResume && task.isSourceUrlAvailable -> {
                    DownloadAction(textRes = R.string.download_action_resume, onClick = onResume)
                    DownloadAction(textRes = R.string.download_action_cancel, onClick = onCancel)
                }

                task.status.canResume -> {
                    DownloadAction(textRes = R.string.download_action_cancel, onClick = onCancel)
                }

                task.status.canRetry && task.isSourceUrlAvailable -> {
                    DownloadAction(textRes = R.string.download_action_retry, onClick = onRetry)
                    DownloadAction(textRes = R.string.download_action_delete, onClick = onDelete)
                }

                task.status.canRetry -> {
                    DownloadAction(textRes = R.string.download_action_delete, onClick = onDelete)
                }

                task.status == DownloadStatus.COMPLETED && !task.destinationUri.isNullOrBlank() -> {
                    DownloadAction(textRes = R.string.download_action_open, onClick = onOpen)
                    DownloadAction(textRes = R.string.download_action_delete, onClick = onDelete)
                }

                task.status == DownloadStatus.COMPLETED -> {
                    DownloadAction(textRes = R.string.download_action_delete, onClick = onDelete)
                }

                task.status == DownloadStatus.CANCELLED -> {
                    DownloadAction(textRes = R.string.download_action_delete, onClick = onDelete)
                }

                else -> Unit
            }
        }
        if (task.status == DownloadStatus.NEEDS_USER_ACTION && task.isSourceUrlAvailable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DownloadAction(
                    textRes = R.string.download_action_copy_link,
                    onClick = { copyDownloadLink(context, task.sourceUrl) },
                )
                DownloadAction(
                    textRes = R.string.download_action_open_browser,
                    onClick = { openDownloadInBrowser(context, task.sourceUrl) },
                )
            }
        }
    }
}

private fun copyDownloadLink(context: Context, url: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("MediaRo", url))
    Toast.makeText(context, R.string.download_link_copied, Toast.LENGTH_SHORT).show()
}

private fun openDownloadInBrowser(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (error: ActivityNotFoundException) {
        Toast.makeText(context, R.string.download_open_browser_failed, Toast.LENGTH_SHORT).show()
    } catch (error: SecurityException) {
        Toast.makeText(context, R.string.download_open_browser_failed, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun DownloadAction(@StringRes textRes: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(stringResource(textRes))
    }
}

private fun DownloadFilter.matches(status: DownloadStatus): Boolean = when (this) {
    DownloadFilter.ALL -> true
    DownloadFilter.ACTIVE -> status.isActive
    DownloadFilter.QUEUED -> status == DownloadStatus.QUEUED
    DownloadFilter.PAUSED -> status == DownloadStatus.PAUSED
    DownloadFilter.COMPLETED -> status == DownloadStatus.COMPLETED
    DownloadFilter.FAILED -> status.isFailure
    DownloadFilter.CANCELLED -> status == DownloadStatus.CANCELLED
}

private val DownloadStatus.isFailure: Boolean
    get() = this == DownloadStatus.FAILED ||
        this == DownloadStatus.NEEDS_USER_ACTION ||
        this == DownloadStatus.INSUFFICIENT_STORAGE

private fun DownloadStatus.tone(): MediaRoStatusTone = when (this) {
    DownloadStatus.COMPLETED -> MediaRoStatusTone.SUCCESS
    DownloadStatus.FAILED,
    DownloadStatus.NEEDS_USER_ACTION,
    DownloadStatus.INSUFFICIENT_STORAGE -> MediaRoStatusTone.ERROR

    DownloadStatus.CANCELLED,
    DownloadStatus.PAUSED,
    DownloadStatus.RETRY_WAIT,
    DownloadStatus.WAITING_FOR_NETWORK -> MediaRoStatusTone.WARNING

    DownloadStatus.QUEUED -> MediaRoStatusTone.NEUTRAL
    DownloadStatus.VALIDATING -> MediaRoStatusTone.INFO
    DownloadStatus.DOWNLOADING -> MediaRoStatusTone.PRIMARY
}

@Composable
private fun MediaRoStatusTone.containerColor() = when (this) {
    MediaRoStatusTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh
    MediaRoStatusTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
    MediaRoStatusTone.SUCCESS -> LocalMediaRoExtendedColors.current.successContainer
    MediaRoStatusTone.WARNING -> LocalMediaRoExtendedColors.current.warningContainer
    MediaRoStatusTone.ERROR -> MaterialTheme.colorScheme.errorContainer
    MediaRoStatusTone.INFO -> LocalMediaRoExtendedColors.current.infoContainer
}

@Composable
private fun MediaRoStatusTone.contentColor() = when (this) {
    MediaRoStatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    MediaRoStatusTone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
    MediaRoStatusTone.SUCCESS -> LocalMediaRoExtendedColors.current.onSuccessContainer
    MediaRoStatusTone.WARNING -> LocalMediaRoExtendedColors.current.onWarningContainer
    MediaRoStatusTone.ERROR -> MaterialTheme.colorScheme.onErrorContainer
    MediaRoStatusTone.INFO -> LocalMediaRoExtendedColors.current.onInfoContainer
}

@StringRes
private fun statusLabelRes(status: DownloadStatus): Int = when (status) {
    DownloadStatus.QUEUED -> R.string.download_status_queued
    DownloadStatus.VALIDATING -> R.string.download_status_validating
    DownloadStatus.WAITING_FOR_NETWORK -> R.string.download_status_waiting_network
    DownloadStatus.DOWNLOADING -> R.string.download_status_downloading
    DownloadStatus.RETRY_WAIT -> R.string.download_status_retry_wait
    DownloadStatus.PAUSED -> R.string.download_status_paused
    DownloadStatus.COMPLETED -> R.string.download_status_completed
    DownloadStatus.FAILED -> R.string.download_status_failed
    DownloadStatus.CANCELLED -> R.string.download_status_cancelled
    DownloadStatus.NEEDS_USER_ACTION -> R.string.download_status_needs_user_action
    DownloadStatus.INSUFFICIENT_STORAGE -> R.string.download_status_insufficient_storage
}

@StringRes
private fun errorLabelRes(error: DownloadError): Int = when (error) {
    DownloadError.INVALID_URL -> R.string.download_error_invalid_url
    DownloadError.UNSAFE_URL -> R.string.download_error_unsafe_url
    DownloadError.DNS_REJECTED -> R.string.download_error_dns
    DownloadError.REDIRECT_REJECTED -> R.string.download_error_redirect
    DownloadError.NETWORK_UNAVAILABLE -> R.string.download_error_network
    DownloadError.TIMEOUT -> R.string.download_error_timeout
    DownloadError.HTTP_ERROR -> R.string.download_error_http
    DownloadError.ACCESS_RESTRICTED -> R.string.download_error_access
    DownloadError.CONTENT_TYPE_REJECTED -> R.string.download_error_content_type
    DownloadError.CONTENT_SIGNATURE_MISMATCH -> R.string.download_error_signature
    DownloadError.CONTENT_ENCODING_REJECTED -> R.string.download_error_encoding
    DownloadError.STORAGE_ERROR -> R.string.download_error_storage
    DownloadError.INSUFFICIENT_STORAGE -> R.string.download_error_insufficient_storage
    DownloadError.EXPIRED_LINK -> R.string.download_error_expired_link
    DownloadError.ENCRYPTION_ERROR -> R.string.download_error_encryption
    DownloadError.UNSUPPORTED_MANIFEST -> R.string.download_error_manifest
    DownloadError.INTERRUPTED -> R.string.download_error_interrupted
    DownloadError.UNKNOWN -> R.string.download_error_unknown
}

private fun mediaIcon(mediaType: MediaType): Int = when (mediaType) {
    MediaType.VIDEO -> R.drawable.ic_video
    MediaType.AUDIO -> R.drawable.ic_audio
    MediaType.IMAGE -> R.drawable.ic_image
    else -> R.drawable.ic_download
}

private fun detailsText(task: DownloadTask): String {
    val parts = mutableListOf<String>()
    parts += task.format.storageValue.uppercase(Locale.ROOT)
    val totalBytes = task.totalBytes
    if (totalBytes != null) {
        parts += "${ByteSizeFormatter.format(task.downloadedBytes)} / ${ByteSizeFormatter.format(totalBytes)}"
    } else if (task.downloadedBytes > 0L) {
        parts += ByteSizeFormatter.format(task.downloadedBytes)
    }
    task.progressFraction?.let { fraction ->
        parts += "${(fraction * 100).toInt()}%"
    }
    task.sourceHost?.let(parts::add)
    return parts.joinToString(" · ")
}

@Preview(name = "Unduhan Terang", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DownloadsScreenLightPreview() {
    MediaRoTheme(themeMode = ThemeMode.LIGHT) {
        DownloadsScreenContent(
            tasks = previewTasks(),
            onOpenHome = {},
            onOpenTask = {},
            onPause = {},
            onResume = {},
            onRetry = {},
            onCancel = {},
            onDelete = {},
        )
    }
}

@Preview(name = "Unduhan Gelap", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DownloadsScreenDarkPreview() {
    MediaRoTheme(themeMode = ThemeMode.DARK) {
        DownloadsScreenContent(
            tasks = previewTasks(),
            onOpenHome = {},
            onOpenTask = {},
            onPause = {},
            onResume = {},
            onRetry = {},
            onCancel = {},
            onDelete = {},
        )
    }
}

private fun previewTasks(): List<DownloadTask> = listOf(
    DownloadTask(
        id = "preview-running",
        displayName = "Video Contoh.mp4",
        sourceHost = "cdn.example.com",
        mediaType = MediaType.VIDEO,
        format = MediaFormat.MP4,
        mimeType = "video/mp4",
        sourceUrl = "",
        status = DownloadStatus.DOWNLOADING,
        totalBytes = 12_582_912L,
        downloadedBytes = 5_242_880L,
        destinationUri = null,
        partialPath = null,
        etag = null,
        lastModified = null,
        contentType = "video/mp4",
        error = null,
        retryCount = 0,
        createdAtEpochMillis = 1L,
        updatedAtEpochMillis = 2L,
        completedAtEpochMillis = null,
    ),
    DownloadTask(
        id = "preview-failed",
        displayName = "Audio Contoh.mp3",
        sourceHost = "cdn.example.com",
        mediaType = MediaType.AUDIO,
        format = MediaFormat.MP3,
        mimeType = "audio/mpeg",
        sourceUrl = "",
        status = DownloadStatus.FAILED,
        totalBytes = null,
        downloadedBytes = 0L,
        destinationUri = null,
        partialPath = null,
        etag = null,
        lastModified = null,
        contentType = null,
        error = DownloadError.NETWORK_UNAVAILABLE,
        retryCount = 3,
        createdAtEpochMillis = 1L,
        updatedAtEpochMillis = 2L,
        completedAtEpochMillis = null,
    ),
)
