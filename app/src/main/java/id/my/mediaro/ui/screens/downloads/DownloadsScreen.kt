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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import id.my.mediaro.R
import id.my.mediaro.data.download.DownloadCoordinator
import id.my.mediaro.data.download.TaskProgress
import id.my.mediaro.domain.model.DownloadError
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.repository.DownloadTaskRepository
import id.my.mediaro.ui.components.MediaRoCategoryFilterRow
import id.my.mediaro.ui.components.MediaRoEmptyState
import id.my.mediaro.ui.components.MediaRoHeader
import id.my.mediaro.ui.components.MediaRoMediaThumbnail
import id.my.mediaro.ui.components.MediaRoNotice
import id.my.mediaro.ui.components.MediaRoStatusTone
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
    resetSignal: Int = 0,
    modifier: Modifier = Modifier,
) {
    val viewModel: DownloadsViewModel = viewModel(
        factory = DownloadsViewModel.factory(repository, coordinator),
    )
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val progressMap by viewModel.progress.collectAsStateWithLifecycle()
    val actionFailed by viewModel.actionFailed.collectAsStateWithLifecycle()

    DownloadsScreenContent(
        tasks = tasks,
        progressMap = progressMap,
        actionFailed = actionFailed,
        onDismissActionFailure = viewModel::acknowledgeActionFailure,
        onOpenHome = onOpenHome,
        onOpenTask = onOpenTask,
        onPause = viewModel::pause,
        onResume = viewModel::resume,
        onRetry = viewModel::retry,
        onCancel = viewModel::cancel,
        onDelete = viewModel::delete,
        resetSignal = resetSignal,
        modifier = modifier,
    )
}

@Composable
private fun DownloadsScreenContent(
    tasks: List<DownloadTask>,
    progressMap: Map<String, TaskProgress>,
    actionFailed: Boolean,
    onDismissActionFailure: () -> Unit,
    onOpenHome: () -> Unit,
    onOpenTask: (DownloadTask) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    resetSignal: Int = 0,
    modifier: Modifier = Modifier,
) {
    var filterName by rememberSaveable { mutableStateOf(DownloadFilter.ALL.name) }
    var pendingDelete by remember { mutableStateOf<DownloadTask?>(null) }
    var handledResetSignal by remember { mutableStateOf(resetSignal) }
    LaunchedEffect(resetSignal) {
        if (resetSignal != handledResetSignal) {
            handledResetSignal = resetSignal
            filterName = DownloadFilter.ALL.name
            pendingDelete = null
        }
    }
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
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.download_action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.dialog_close))
                }
            },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = MediaRoSpacing.contentMaxWidth)
                .fillMaxSize(),
        ) {
            Column(
                modifier = Modifier.padding(
                    start = MediaRoSpacing.screenHorizontal,
                    end = MediaRoSpacing.screenHorizontal,
                    top = MediaRoSpacing.screenVertical,
                    bottom = MediaRoSpacing.sm,
                ),
            ) {
                MediaRoHeader(
                    title = stringResource(R.string.downloads_title),
                    subtitle = if (tasks.isEmpty()) {
                        stringResource(R.string.downloads_summary_line_empty)
                    } else {
                        stringResource(
                            R.string.downloads_summary_line,
                            tasks.count { it.status.isActive },
                            tasks.count { it.status == DownloadStatus.COMPLETED },
                        )
                    },
                )
                Spacer(modifier = Modifier.height(MediaRoSpacing.md))
                MediaRoCategoryFilterRow(
                    items = DownloadFilter.entries,
                    selected = filter,
                    onSelect = { item -> filterName = item.name },
                    label = { item -> stringResource(item.labelRes) },
                )
                if (actionFailed) {
                    Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
                    MediaRoNotice(
                        iconRes = R.drawable.ic_info,
                        title = stringResource(R.string.downloads_action_failed_title),
                        description = stringResource(R.string.downloads_action_failed),
                        tone = MediaRoStatusTone.ERROR,
                        actionLabel = stringResource(R.string.dialog_close),
                        onAction = onDismissActionFailure,
                    )
                }
            }

            when {
                filtered.isEmpty() -> Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = MediaRoSpacing.screenHorizontal),
                ) {
                    MediaRoEmptyState(
                        iconRes = emptyIcon(filter),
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
                }

                else -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        start = MediaRoSpacing.screenHorizontal,
                        end = MediaRoSpacing.screenHorizontal,
                        top = MediaRoSpacing.xs,
                        bottom = MediaRoSpacing.lg,
                    ),
                    verticalArrangement = Arrangement.spacedBy(MediaRoSpacing.sm),
                ) {
                    items(filtered, key = { it.id }) { task ->
                        DownloadTaskRow(
                            task = task,
                            taskProgress = progressMap[task.id],
                            modifier = Modifier.animateItem(),
                            onOpen = { onOpenTask(task) },
                            onPause = { onPause(task.id) },
                            onResume = { onResume(task.id) },
                            onRetry = { onRetry(task.id) },
                            onCancel = { onCancel(task.id) },
                            onDelete = { pendingDelete = task },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadTaskRow(
    task: DownloadTask,
    taskProgress: TaskProgress?,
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
    val fraction = taskProgress?.fraction ?: task.progressFraction ?: 0f
    val animatedProgress by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 200),
        label = "download-progress-${task.id}",
    )
    val quickAction = when {
        task.status.canPause -> DownloadQuickAction(
            labelRes = R.string.download_action_pause,
            iconRes = R.drawable.ic_pause,
            action = onPause,
        )

        task.status.canResume && task.isSourceUrlAvailable -> DownloadQuickAction(
            labelRes = R.string.download_action_resume,
            iconRes = R.drawable.ic_play,
            action = onResume,
        )

        task.status.canRetry && task.isSourceUrlAvailable -> DownloadQuickAction(
            labelRes = R.string.download_action_retry,
            iconRes = R.drawable.ic_download,
            action = onRetry,
        )

        task.status == DownloadStatus.COMPLETED &&
            !task.destinationUri.isNullOrBlank() -> DownloadQuickAction(
            labelRes = R.string.download_action_open,
            iconRes = R.drawable.ic_play,
            action = onOpen,
        )

        else -> null
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.medium)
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
                .heightIn(min = 72.dp)
                .background(MaterialTheme.colorScheme.background)
                .padding(vertical = MediaRoSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DownloadCoverThumbnail(task = task)
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(MediaRoSpacing.xxs))
                Text(
                    text = statusLine(task, taskProgress),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (task.status.isFailure && task.error != null) {
                    Text(
                        text = stringResource(errorRes(task.error)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (task.status.isActive) {
                    Spacer(modifier = Modifier.height(MediaRoSpacing.xs))
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(MediaRoSpacing.xxs)
                            .clip(CircleShape),
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
            Spacer(modifier = Modifier.width(MediaRoSpacing.xxs))
            quickAction?.let { action ->
                IconButton(
                    onClick = action.action,
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(
                        painter = painterResource(action.iconRes),
                        contentDescription = stringResource(action.labelRes),
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(48.dp),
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
private fun DownloadCoverThumbnail(task: DownloadTask) {
    val coverUrl = task.coverUrl?.takeIf { it.isNotBlank() }
    if (coverUrl == null) {
        MediaRoMediaThumbnail(
            uri = task.destinationUri,
            mediaType = task.mediaType,
            size = 56.dp,
        )
        return
    }
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = coverUrl,
            contentDescription = task.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private data class DownloadQuickAction(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    val action: () -> Unit,
)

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
private fun statusLine(task: DownloadTask, taskProgress: TaskProgress?): String {
    val status = stringResource(statusLabelRes(task.status))
    val fraction = taskProgress?.takeIf { it.totalBytes != null }?.fraction
        ?: task.progressFraction
    val percent = fraction
        ?.takeIf { task.status.isActive || task.status == DownloadStatus.PAUSED }
        ?.let { "${(it * 100).toInt()}%" }
    val totalBytes = taskProgress?.totalBytes ?: task.totalBytes
    val downloadedBytes = taskProgress?.downloadedBytes ?: task.downloadedBytes
    val details = sizeDetails(task, downloadedBytes, totalBytes).takeIf { it.isNotBlank() }
    return listOfNotNull(status, percent, details).joinToString(" · ")
}

@Composable
private fun sizeDetails(
    task: DownloadTask,
    downloadedBytes: Long,
    totalBytes: Long?,
): String {
    val total = totalBytes?.takeIf { it > 0L }
    val downloaded = downloadedBytes.takeIf { it > 0L }
    return when {
        total != null && downloaded != null &&
            (task.status.isActive || task.status == DownloadStatus.PAUSED) ->
            "${ByteSizeFormatter.format(downloaded)} / ${ByteSizeFormatter.format(total)}"

        total != null -> ByteSizeFormatter.format(total)
        downloaded != null -> ByteSizeFormatter.format(downloaded)
        else -> ""
    }
}

@StringRes
private fun statusLabelRes(status: DownloadStatus): Int = when (status) {
    DownloadStatus.QUEUED -> R.string.download_status_queued
    DownloadStatus.VALIDATING -> R.string.download_status_validating
    DownloadStatus.WAITING_FOR_NETWORK -> R.string.download_status_waiting_network
    DownloadStatus.DOWNLOADING -> R.string.download_status_downloading
    DownloadStatus.PAUSED -> R.string.download_status_paused
    DownloadStatus.RETRY_WAIT -> R.string.download_status_retry_wait
    DownloadStatus.COMPLETED -> R.string.download_status_completed
    DownloadStatus.FAILED -> R.string.download_status_failed
    DownloadStatus.CANCELLED -> R.string.download_status_cancelled
    DownloadStatus.NEEDS_USER_ACTION -> R.string.download_status_needs_user_action
    DownloadStatus.INSUFFICIENT_STORAGE -> R.string.download_status_insufficient_storage
}

@StringRes
private fun errorRes(error: DownloadError): Int = when (error) {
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
    DownloadError.TYPE_MISMATCH -> R.string.download_error_type_mismatch
    DownloadError.CONTENT_ENCODING_REJECTED -> R.string.download_error_encoding
    DownloadError.STORAGE_ERROR -> R.string.download_error_storage
    DownloadError.INSUFFICIENT_STORAGE -> R.string.download_error_insufficient_storage
    DownloadError.EXPIRED_LINK -> R.string.download_error_expired_link
    DownloadError.ENCRYPTION_ERROR -> R.string.download_error_encryption
    DownloadError.UNSUPPORTED_MANIFEST -> R.string.download_error_manifest
    DownloadError.INTERRUPTED -> R.string.download_error_interrupted
    DownloadError.PROVIDER_UNAVAILABLE -> R.string.download_error_provider
    DownloadError.QUALITY_UNAVAILABLE -> R.string.download_error_quality
    DownloadError.UNKNOWN -> R.string.download_error_unknown
}

@DrawableRes
private fun emptyIcon(filter: DownloadFilter): Int = when (filter) {
    DownloadFilter.ALL,
    DownloadFilter.ACTIVE,
    DownloadFilter.QUEUED -> R.drawable.ic_download

    DownloadFilter.PAUSED,
    DownloadFilter.CANCELLED -> R.drawable.ic_pause
    DownloadFilter.COMPLETED -> R.drawable.ic_check
    DownloadFilter.FAILED -> R.drawable.ic_close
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
            progressMap = emptyMap(),
            actionFailed = false,
            onDismissActionFailure = {},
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
            progressMap = emptyMap(),
            actionFailed = false,
            onDismissActionFailure = {},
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
