package id.my.mediaro.ui.screens.files

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import id.my.mediaro.R
import id.my.mediaro.data.download.storage.DownloadFileExporter
import id.my.mediaro.data.library.MediaLibraryRepository
import id.my.mediaro.domain.model.DownloadedMedia
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import id.my.mediaro.ui.components.MediaRoCard
import id.my.mediaro.ui.components.MediaRoEmptyState
import id.my.mediaro.ui.components.MediaRoFilterChip
import id.my.mediaro.ui.components.MediaRoFilterRow
import id.my.mediaro.ui.components.MediaRoMediaThumbnail
import id.my.mediaro.ui.components.MediaRoScreen
import id.my.mediaro.ui.components.MediaRoStatusTag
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

    MediaRoScreen(modifier = modifier) {
        Text(
            text = stringResource(R.string.files_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
        Text(
            text = stringResource(R.string.files_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { value -> query = value },
                modifier = Modifier
                    .weight(1f)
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
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = ImeAction.Search,
                ),
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
            FileSortMenu(
                sort = sort,
                onSortChange = { sortName = it.name },
            )
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.md))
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

        when {
            !hasReadPermission -> {
                Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
                MediaRoEmptyState(
                    iconRes = R.drawable.ic_folder,
                    title = stringResource(R.string.files_permission_title),
                    description = stringResource(R.string.files_permission_body),
                    actionLabel = stringResource(R.string.files_permission_action),
                    onAction = onRequestPermission,
                )
            }

            filtered.isEmpty() -> {
                Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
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

            else -> {
                Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
                filtered.forEach { media ->
                    FileCard(
                        media = media,
                        onOpen = { onOpenFile(media) },
                        onShare = { onShare(media) },
                        onExport = { onExport(media) },
                        onDelete = { onDelete(media) },
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                }
            }
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
    }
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

@Composable
private fun FileCard(
    media: DownloadedMedia,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    MediaRoCard(
        modifier = Modifier
            .testTag("file-${media.id}")
            .animateContentSize(),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            MediaRoMediaThumbnail(
                uri = media.contentUri,
                mediaType = media.mediaType,
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = media.displayName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MediaRoStatusTag(text = stringResource(typeLabelRes(media.mediaType)))
                }
                Spacer(modifier = Modifier.size(3.dp))
                Text(
                    text = fileDetails(media),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileAction(textRes = R.string.files_action_open, onClick = onOpen)
            FileAction(textRes = R.string.files_action_share, onClick = onShare)
            Spacer(modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.files_more_actions),
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_export)) },
                        onClick = {
                            menuOpen = false
                            onExport()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_delete)) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FileAction(@StringRes textRes: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(stringResource(textRes))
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
    return displayName.lowercase(Locale.ROOT).contains(needle) ||
        sourceHost?.lowercase(Locale.ROOT)?.contains(needle) == true ||
        mimeType?.lowercase(Locale.ROOT)?.contains(needle) == true
}

private fun FileSort.comparator(): Comparator<DownloadedMedia> = when (this) {
    FileSort.NEWEST -> compareByDescending<DownloadedMedia> { it.createdAtEpochMillis }
    FileSort.OLDEST -> compareBy<DownloadedMedia> { it.createdAtEpochMillis }
    FileSort.NAME -> compareBy<DownloadedMedia> { it.displayName.lowercase(Locale.ROOT) }
}

@StringRes
private fun typeLabelRes(mediaType: MediaType): Int = when (mediaType) {
    MediaType.VIDEO -> R.string.media_section_video
    MediaType.AUDIO -> R.string.media_section_audio
    MediaType.IMAGE -> R.string.media_section_image
    else -> R.string.media_section_unknown
}

private fun fileDetails(media: DownloadedMedia): String {
    val parts = mutableListOf<String>()
    media.mimeType?.let(parts::add)
    media.sizeBytes?.let { parts += ByteSizeFormatter.format(it) }
    media.sourceHost?.let(parts::add)
    return parts.joinToString(" · ")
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
