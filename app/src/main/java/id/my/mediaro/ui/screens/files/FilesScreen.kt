package id.my.mediaro.ui.screens.files

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import id.my.mediaro.R
import id.my.mediaro.data.download.storage.DownloadFileExporter
import id.my.mediaro.data.library.MediaLibraryRepository
import id.my.mediaro.domain.model.DownloadedMedia
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import id.my.mediaro.ui.components.MediaRoEmptyState
import id.my.mediaro.ui.components.MediaRoFilterChip
import id.my.mediaro.ui.components.MediaRoFilterRow
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTheme
import id.my.mediaro.util.ByteSizeFormatter
import id.my.mediaro.util.MediaPermissions
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FileFilter(@StringRes val labelRes: Int) {
    ALL(R.string.files_filter_all),
    VIDEO(R.string.files_filter_video),
    AUDIO(R.string.files_filter_audio),
    IMAGE(R.string.files_filter_image),
}

private enum class FileSort(@StringRes val labelRes: Int) {
    NEWEST(R.string.files_sort_newest),
    OLDEST(R.string.files_sort_oldest),
    NAME(R.string.files_sort_name),
}

@Composable
fun FilesScreen(
    historyRepository: DownloadHistoryRepository,
    fileExporter: DownloadFileExporter,
    mediaLibraryRepository: MediaLibraryRepository,
    onOpenHome: () -> Unit,
    onOpenFile: (DownloadedMedia) -> Unit,
    onDeleteFile: suspend (DownloadedMedia) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val filesFlow = remember(historyRepository) { historyRepository.observeAll() }
    val files by filesFlow.collectAsState(initial = emptyList())
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val shareChooserTitle = stringResource(R.string.files_share_chooser)
    val scope = rememberCoroutineScope()
    var hasReadPermission by remember {
        mutableStateOf(MediaPermissions.hasReadPermission(context))
    }
    var isSyncing by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<DownloadedMedia?>(null) }
    var pendingDelete by remember { mutableStateOf<DownloadedMedia?>(null) }
    var exportTarget by remember { mutableStateOf<DownloadedMedia?>(null) }

    fun syncLibrary() {
        if (!hasReadPermission) return
        scope.launch {
            isSyncing = true
            withContext(Dispatchers.IO) {
                runCatching { mediaLibraryRepository.syncStorageWithDatabase() }
            }
            isSyncing = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasReadPermission = MediaPermissions.hasReadPermission(context)
        if (hasReadPermission) syncLibrary()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { targetUri: Uri? ->
        val media = exportTarget
        exportTarget = null
        if (targetUri != null && media != null) {
            scope.launch {
                val success = withContext(Dispatchers.IO) {
                    fileExporter.export(Uri.parse(media.contentUri), targetUri)
                }
                Toast.makeText(
                    context,
                    if (success) R.string.files_export_success else R.string.files_export_failed,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun deleteFile(media: DownloadedMedia) {
        scope.launch {
            val deleted = withContext(Dispatchers.IO) {
                runCatching { onDeleteFile(media) }.getOrDefault(false)
            }
            Toast.makeText(
                context,
                if (deleted) R.string.files_delete_success else R.string.files_delete_failed,
                Toast.LENGTH_SHORT,
            ).show()
            if (deleted) syncLibrary()
        }
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val media = pendingDelete
        pendingDelete = null
        if (result.resultCode == Activity.RESULT_OK && media != null) {
            deleteFile(media)
        }
    }

    fun beginDelete(media: DownloadedMedia) {
        val uri = runCatching { Uri.parse(media.contentUri) }.getOrNull()
        val request = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            uri != null &&
            uri.authority == MediaStore.AUTHORITY
        ) {
            runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, listOf(uri)).intentSender
            }.getOrNull()
        } else {
            null
        }
        if (request != null) {
            pendingDelete = media
            deleteLauncher.launch(IntentSenderRequest.Builder(request).build())
        } else {
            deleteFile(media)
        }
    }

    fun shareFile(media: DownloadedMedia) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = media.mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, Uri.parse(media.contentUri))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, shareChooserTitle))
        } catch (error: ActivityNotFoundException) {
            Toast.makeText(context, R.string.files_share_failed, Toast.LENGTH_SHORT).show()
        } catch (error: SecurityException) {
            Toast.makeText(context, R.string.files_share_failed, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        if (hasReadPermission) syncLibrary()
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = MediaPermissions.hasReadPermission(context)
                if (granted != hasReadPermission) {
                    hasReadPermission = granted
                }
                if (granted) syncLibrary()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    deleteTarget?.let { media ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.files_delete_title)) },
            text = { Text(stringResource(R.string.files_delete_body, media.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        beginDelete(media)
                    },
                ) {
                    Text(stringResource(R.string.files_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.dialog_close))
                }
            },
        )
    }

    FilesScreenContent(
        files = files,
        hasReadPermission = hasReadPermission,
        isSyncing = isSyncing,
        onRequestPermission = {
            permissionLauncher.launch(MediaPermissions.requestReadPermissions())
        },
        onOpenHome = onOpenHome,
        onOpenFile = onOpenFile,
        onShare = ::shareFile,
        onExport = { media ->
            exportTarget = media
            exportLauncher.launch(media.displayName)
        },
        onDelete = { media -> deleteTarget = media },
        modifier = modifier,
    )
}

@Composable
private fun FilesScreenContent(
    files: List<DownloadedMedia>,
    hasReadPermission: Boolean,
    isSyncing: Boolean,
    onRequestPermission: () -> Unit,
    onOpenHome: () -> Unit,
    onOpenFile: (DownloadedMedia) -> Unit,
    onShare: (DownloadedMedia) -> Unit,
    onExport: (DownloadedMedia) -> Unit,
    onDelete: (DownloadedMedia) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filterName by rememberSaveable { mutableStateOf(FileFilter.ALL.name) }
    var sortName by rememberSaveable { mutableStateOf(FileSort.NEWEST.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var previewTarget by remember { mutableStateOf<DownloadedMedia?>(null) }
    val filter = FileFilter.entries.firstOrNull { it.name == filterName }
        ?: FileFilter.ALL
    val sort = FileSort.entries.firstOrNull { it.name == sortName }
        ?: FileSort.NEWEST
    val filtered = files
        .filter { media -> filter.matches(media.mediaType) && media.matches(query) }
        .sortedWith(sort.comparator())
    val emptyTitle = when (filter) {
        FileFilter.ALL -> R.string.files_empty_all_title
        FileFilter.VIDEO -> R.string.files_empty_video_title
        FileFilter.AUDIO -> R.string.files_empty_audio_title
        FileFilter.IMAGE -> R.string.files_empty_image_title
    }
    val emptyDescription = when {
        query.isNotBlank() -> stringResource(R.string.files_empty_search_body)
        else -> stringResource(
            when (filter) {
                FileFilter.ALL -> R.string.files_empty_all_body
                FileFilter.VIDEO -> R.string.files_empty_video_body
                FileFilter.AUDIO -> R.string.files_empty_audio_body
                FileFilter.IMAGE -> R.string.files_empty_image_body
            },
        )
    }
    val emptyIcon = when (filter) {
        FileFilter.ALL -> R.drawable.ic_folder
        FileFilter.VIDEO -> R.drawable.ic_video
        FileFilter.AUDIO -> R.drawable.ic_audio
        FileFilter.IMAGE -> R.drawable.ic_image
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .widthIn(max = MediaRoSpacing.contentMaxWidth)
            .fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerLow,
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                )
                .padding(
                    start = MediaRoSpacing.screenHorizontal,
                    end = MediaRoSpacing.screenHorizontal,
                    top = MediaRoSpacing.screenVertical,
                    bottom = MediaRoSpacing.sm,
                ),
        ) {
            Text(
                text = stringResource(R.string.files_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Text(
                text = stringResource(R.string.files_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 12.dp,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    ),
                ) {
                    TextField(
                        value = query,
                        onValueChange = { value -> query = value },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("files-search-input"),
                        placeholder = { Text(stringResource(R.string.files_search_placeholder)) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = stringResource(R.string.files_search_clear),
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                        ),
                    )
                }
                Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
                FileSortMenu(
                    sort = sort,
                    onSortChange = { sortName = it.name },
                )
            }

            Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
            MediaRoFilterRow {
                FileFilter.entries.forEach { item ->
                    MediaRoFilterChip(
                        selected = filter == item,
                        label = stringResource(item.labelRes),
                        onClick = { filterName = item.name },
                    )
                }
            }

            if (isSyncing) {
                Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        when {
            !hasReadPermission -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MediaRoSpacing.screenHorizontal),
                ) {
                    MediaRoEmptyState(
                        iconRes = R.drawable.ic_folder,
                        title = stringResource(R.string.files_permission_title),
                        description = stringResource(R.string.files_permission_body),
                        actionLabel = stringResource(R.string.files_permission_action),
                        onAction = onRequestPermission,
                    )
                }
            }

            filtered.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MediaRoSpacing.screenHorizontal),
                ) {
                    MediaRoEmptyState(
                        iconRes = emptyIcon,
                        title = stringResource(emptyTitle),
                        description = emptyDescription,
                        actionLabel = stringResource(
                            if (filter == FileFilter.ALL && query.isBlank()) {
                                R.string.action_open_home
                            } else {
                                R.string.action_show_all
                            },
                        ),
                        onAction = {
                            if (filter == FileFilter.ALL && query.isBlank()) {
                                onOpenHome()
                            } else {
                                filterName = FileFilter.ALL.name
                                query = ""
                            }
                        },
                    )
                }
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 118.dp),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(bottom = MediaRoSpacing.lg),
                ) {
                    items(filtered, key = { it.contentUri }) { media ->
                        FileGridItem(
                            media = media,
                            onClick = { previewTarget = media },
                        )
                    }
                }
            }
        }
    }

    previewTarget?.let { media ->
        MediaPreviewSheet(
            media = media,
            onDismiss = { previewTarget = null },
            onOpen = { onOpenFile(media) },
            onShare = { onShare(media) },
            onExport = { onExport(media) },
            onDelete = { onDelete(media) },
        )
    }
}

@Composable
private fun FileGridItem(
    media: DownloadedMedia,
    onClick: () -> Unit,
) {
    val duration = rememberMediaDurationSeconds(media)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .testTag("file-${media.id}"),
        contentAlignment = Alignment.Center,
    ) {
        if (media.mediaType == MediaType.VIDEO || media.mediaType == MediaType.IMAGE) {
            AsyncImage(
                model = media.contentUri,
                contentDescription = media.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_audio),
                contentDescription = media.displayName,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp),
            )
        }

        duration?.let { seconds ->
            Text(
                text = formatDuration(seconds),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.66f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaPreviewSheet(
    media: DownloadedMedia,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = MediaRoSpacing.lg,
                    end = MediaRoSpacing.lg,
                    bottom = MediaRoSpacing.xxl,
                ),
        ) {
            Text(
                text = media.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Text(
                text = friendlyMediaDetails(media),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.md))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (media.mediaType == MediaType.IMAGE) 1f else 16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                when (media.mediaType) {
                    MediaType.VIDEO, MediaType.AUDIO -> InlineMediaPlayer(
                        uri = media.contentUri,
                        mimeType = media.mimeType,
                    )

                    MediaType.IMAGE -> AsyncImage(
                        model = media.contentUri,
                        contentDescription = media.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )

                    else -> Icon(
                        painter = painterResource(R.drawable.ic_folder),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.size(MediaRoSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onDismiss(); onOpen() }) {
                    Text(stringResource(R.string.files_action_open))
                }
                TextButton(onClick = { onDismiss(); onShare() }) {
                    Text(stringResource(R.string.files_action_share))
                }
                TextButton(onClick = { onDismiss(); onExport() }) {
                    Text(stringResource(R.string.files_action_export))
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { onDismiss(); onDelete() }) {
                    Text(
                        text = stringResource(R.string.files_action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun InlineMediaPlayer(
    uri: String,
    mimeType: String?,
) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context)
            .build()
            .apply {
                setMediaItem(
                    MediaItem.Builder()
                        .setUri(Uri.parse(uri))
                        .apply {
                            if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                        }
                        .build(),
                )
                prepare()
                playWhenReady = true
            }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                useController = true
                this.player = player
            }
        },
        update = { view -> view.player = player },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun rememberMediaDurationSeconds(media: DownloadedMedia): Long? {
    val context = LocalContext.current
    val duration by produceState<Long?>(null, media.contentUri, media.mediaType) {
        if (media.mediaType != MediaType.VIDEO) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(media.contentUri))
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?.div(1_000L)
                } finally {
                    retriever.release()
                }
            }.getOrNull()
        }
    }
    return duration
}

private fun formatDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    return "%d:%02d".format(Locale.ROOT, safe / 60, safe % 60)
}

private fun friendlyMediaDetails(media: DownloadedMedia): String {
    val type = when (media.mediaType) {
        MediaType.VIDEO -> "Video"
        MediaType.AUDIO -> "Audio"
        MediaType.IMAGE -> "Gambar"
        else -> "Media"
    }
    return media.sizeBytes?.let { "$type · ${ByteSizeFormatter.format(it)}" } ?: type
}

@Composable
private fun FileSortMenu(
    sort: FileSort,
    onSortChange: (FileSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("files-sort-button"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sort),
                contentDescription = stringResource(R.string.files_sort_label),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            FileSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes)) },
                    onClick = {
                        expanded = false
                        onSortChange(option)
                    },
                    trailingIcon = {
                        if (option == sort) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                            )
                        }
                    },
                )
            }
        }
    }
}

private fun FileFilter.matches(mediaType: MediaType): Boolean = when (this) {
    FileFilter.ALL -> true
    FileFilter.VIDEO -> mediaType == MediaType.VIDEO
    FileFilter.AUDIO -> mediaType == MediaType.AUDIO
    FileFilter.IMAGE -> mediaType == MediaType.IMAGE
}

private fun DownloadedMedia.matches(query: String): Boolean {
    val needle = query.trim().lowercase(Locale.ROOT)
    if (needle.isEmpty()) return true
    return displayName.lowercase(Locale.ROOT).contains(needle)
}

private fun FileSort.comparator(): Comparator<DownloadedMedia> = when (this) {
    FileSort.NEWEST -> compareByDescending<DownloadedMedia> { it.createdAtEpochMillis }
    FileSort.OLDEST -> compareBy<DownloadedMedia> { it.createdAtEpochMillis }
    FileSort.NAME -> compareBy<DownloadedMedia> { it.displayName.lowercase(Locale.ROOT) }
}

@Preview(name = "File Saya Terang", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun FilesScreenLightPreview() {
    MediaRoTheme(themeMode = ThemeMode.LIGHT) {
        FilesScreenContent(
            files = previewFiles(),
            hasReadPermission = true,
            isSyncing = false,
            onRequestPermission = {},
            onOpenHome = {},
            onOpenFile = {},
            onShare = {},
            onExport = {},
            onDelete = {},
        )
    }
}

@Preview(name = "File Saya Gelap", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun FilesScreenDarkPreview() {
    MediaRoTheme(themeMode = ThemeMode.DARK) {
        FilesScreenContent(
            files = previewFiles(),
            hasReadPermission = true,
            isSyncing = false,
            onRequestPermission = {},
            onOpenHome = {},
            onOpenFile = {},
            onShare = {},
            onExport = {},
            onDelete = {},
        )
    }
}

private fun previewFiles(): List<DownloadedMedia> = listOf(
    DownloadedMedia(
        id = "preview-file",
        displayName = "Video Contoh.mp4",
        sourceHost = "cdn.example.com",
        mediaType = MediaType.VIDEO,
        mimeType = "video/mp4",
        contentUri = "content://media/external/downloads/1",
        sizeBytes = 12_582_912L,
        createdAtEpochMillis = 1L,
    ),
)
