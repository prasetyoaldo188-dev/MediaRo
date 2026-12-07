package id.my.mediaro.ui.screens.downloads

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import id.my.mediaro.R
import id.my.mediaro.data.download.DownloadCoordinator
import id.my.mediaro.domain.model.DownloadError
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.repository.DownloadTaskRepository
import id.my.mediaro.ui.components.MediaRoEmptyState
import id.my.mediaro.ui.components.MediaRoFilterChip
import id.my.mediaro.ui.components.MediaRoFilterRow
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTheme
import id.my.mediaro.util.ByteSizeFormatter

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

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .widthIn(max = MediaRoSpacing.contentMaxWidth)
            .fillMaxWidth()
            .padding(
                horizontal = MediaRoSpacing.screenHorizontal,
                vertical = MediaRoSpacing.screenVertical,
            ),
    ) {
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
        Spacer(modifier = Modifier.size(MediaRoSpacing.md))

        DownloadSummary(tasks = tasks)
        Spacer(modifier = Modifier.size(MediaRoSpacing.md))
        MediaRoFilterRow {
            DownloadFilter.entries.forEach { item ->
                MediaRoFilterChip(
                    selected = filter == item,
                    label = stringResource(item.labelRes),
                    onClick = { filterName = item.name },
                )
            }
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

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
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = MediaRoSpacing.xs),
            ) {
                items(filtered, key = { it.id }) { task ->
                    DownloadTaskRow(
                        task = task,
                        onOpen = { onOpenTask(task) },
                        onPause = { onPause(task.id) },
                        onResume = { onResume(task.id) },
                        onRetry = { onRetry(task.id) },
                        onCancel = { onCancel(task.id) },
                        onDelete = { pendingDelete = task },
                        modifier = Modifier.animateItem(),
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadSummary(tasks: List<DownloadTask>) {
    Row(modifier = Modifier.fillMaxWidth()) {
        DownloadSummaryItem(
            label = stringResource(R.string.downloads_summary_total),
            value = tasks.size.toString(),
            modifier = Modifier.weight(1f),
        )
        DownloadSummaryItem(
            label = stringResource(R.string.downloads_summary_active),
            value = tasks.count { it.status.isActive }.toString(),
            modifier = Modifier.weight(1f),
        )
        DownloadSummaryItem(
            label = stringResource(R.string.downloads_summary_completed),
            value = tasks.count { it.status == DownloadStatus.COMPLETED }.toString(),
            modifier = Modifier.weight(1f),
        )
        DownloadSummaryItem(
            label = stringResource(R.string.downloads_summary_failed),
            value = tasks.count { it.status.isFailure }.toString(),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DownloadSummaryItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadTaskRow(
    task: DownloadTask,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                false
            } else {
                true
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = MediaRoSpacing.md),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.downloads_swipe_delete),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
        modifier = modifier.testTag("download-task-${task.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(vertical = MediaRoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DownloadThumbnail(
                uri = task.destinationUri,
                mediaType = task.mediaType,
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.size(2.dp))
                Text(
                    text = friendlyDetails(task),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.size(6.dp))
                val progress = when {
                    task.status == DownloadStatus.COMPLETED -> 1f
                    else -> task.progressFraction ?: 0f
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
            Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
            if (task.status == DownloadStatus.DOWNLOADING) {
                val percent = task.progressFraction?.let { (it * 100).toInt() }
                Text(
                    text = percent?.let { "$it%" } ?: stringResource(R.string.download_status_running_unknown),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            } else {
                Icon(
                    painter = painterResource(statusIcon(task.status)),
                    contentDescription = null,
                    tint = statusTint(task.status),
                    modifier = Modifier.size(20.dp),
                )
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.downloads_item_actions),
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    DownloadActionMenu(
                        task = task,
                        onOpen = onOpen,
                        onPause = onPause,
                        onResume = onResume,
                        onRetry = onRetry,
                        onCancel = onCancel,
                        onDelete = onDelete,
                        onCopyLink = { copyDownloadLink(context, task.sourceUrl) },
                        onOpenBrowser = { openDownloadInBrowser(context, task.sourceUrl) },
                        onDismiss = { menuOpen = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadThumbnail(
    uri: String?,
    mediaType: MediaType,
) {
    val fallbackIcon = when (mediaType) {
        MediaType.VIDEO -> R.drawable.ic_video
        MediaType.AUDIO -> R.drawable.ic_audio
        MediaType.IMAGE -> R.drawable.ic_image
        else -> R.drawable.ic_folder
    }
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (uri.isNullOrBlank() || mediaType == MediaType.AUDIO) {
            Icon(
                painter = painterResource(fallbackIcon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        } else {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = painterResource(fallbackIcon),
                error = painterResource(fallbackIcon),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun DownloadActionMenu(
    task: DownloadTask,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenBrowser: () -> Unit,
    onDismiss: () -> Unit,
) {
    when {
        task.status.canPause -> {
            DownloadActionMenuItem(R.string.download_action_pause, onDismiss, onPause)
            DownloadActionMenuItem(R.string.download_action_cancel, onDismiss, onCancel)
        }

        task.status.canResume && task.isSourceUrlAvailable -> {
            DownloadActionMenuItem(R.string.download_action_resume, onDismiss, onResume)
            DownloadActionMenuItem(R.string.download_action_cancel, onDismiss, onCancel)
        }

        task.status.canResume -> DownloadActionMenuItem(R.string.download_action_cancel, onDismiss, onCancel)

        task.status.canRetry && task.isSourceUrlAvailable -> {
            DownloadActionMenuItem(R.string.download_action_retry, onDismiss, onRetry)
        }

        task.status == DownloadStatus.COMPLETED &&
            !task.destinationUri.isNullOrBlank() -> DownloadActionMenuItem(R.string.download_action_open, onDismiss, onOpen)
    }

    if (task.status == DownloadStatus.NEEDS_USER_ACTION && task.isSourceUrlAvailable) {
        DownloadActionMenuItem(R.string.download_action_copy_link, onDismiss, onCopyLink)
        DownloadActionMenuItem(R.string.download_action_open_browser, onDismiss, onOpenBrowser)
    }
    DownloadActionMenuItem(R.string.download_action_delete, onDismiss, onDelete)
}

@Composable
private fun DownloadActionMenuItem(
    @StringRes labelRes: Int,
    onDismiss: () -> Unit,
    action: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes)) },
        onClick = {
            onDismiss()
            action()
        },
    )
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
private fun friendlyDetails(task: DownloadTask): String {
    val type = stringResource(
        when (task.mediaType) {
            MediaType.VIDEO -> R.string.media_section_video
            MediaType.AUDIO -> R.string.media_section_audio
            MediaType.IMAGE -> R.string.media_section_image
            else -> R.string.media_section_unknown
        },
    )
    val size = task.totalBytes?.takeIf { it > 0L }
        ?: task.downloadedBytes.takeIf { it > 0L }
    return size?.let { "$type · ${ByteSizeFormatter.format(it)}" } ?: type
}

@DrawableRes
private fun statusIcon(status: DownloadStatus): Int = when (status) {
    DownloadStatus.COMPLETED -> R.drawable.ic_check
    DownloadStatus.FAILED,
    DownloadStatus.NEEDS_USER_ACTION,
    DownloadStatus.INSUFFICIENT_STORAGE -> R.drawable.ic_close

    DownloadStatus.PAUSED,
    DownloadStatus.CANCELLED,
    DownloadStatus.RETRY_WAIT,
    DownloadStatus.WAITING_FOR_NETWORK -> R.drawable.ic_pause

    DownloadStatus.QUEUED,
    DownloadStatus.VALIDATING,
    DownloadStatus.DOWNLOADING -> R.drawable.ic_download
}

@Composable
private fun statusTint(status: DownloadStatus) = when (status) {
    DownloadStatus.COMPLETED -> MaterialTheme.colorScheme.primary
    DownloadStatus.FAILED,
    DownloadStatus.NEEDS_USER_ACTION,
    DownloadStatus.INSUFFICIENT_STORAGE -> MaterialTheme.colorScheme.error

    else -> MaterialTheme.colorScheme.onSurfaceVariant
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
