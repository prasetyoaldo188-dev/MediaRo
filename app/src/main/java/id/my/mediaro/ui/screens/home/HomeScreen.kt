package id.my.mediaro.ui.screens.home

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import id.my.mediaro.BuildConfig
import id.my.mediaro.R
import id.my.mediaro.data.url.UrlDetectionRepositoryImpl
import id.my.mediaro.domain.model.AppUpdate
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.NetworkState
import id.my.mediaro.domain.model.PlatformType
import id.my.mediaro.domain.model.NetworkStatus
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.UrlDetectionResult
import id.my.mediaro.domain.model.UrlDetectionStatus
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.domain.repository.AppUpdateRepository
import id.my.mediaro.domain.repository.ScraperRepository
import id.my.mediaro.domain.repository.UrlDetectionRepository
import id.my.mediaro.domain.usecase.HeroMedia
import id.my.mediaro.domain.usecase.HeroQuality
import id.my.mediaro.domain.usecase.HeroQualityKind
import id.my.mediaro.domain.provider.ScraperProviderFactory
import id.my.mediaro.domain.usecase.SmartQualitySelector
import id.my.mediaro.ui.components.MediaRoBrandMark
import id.my.mediaro.ui.components.MediaRoConnectivityStatus
import id.my.mediaro.ui.components.MediaRoIconTile
import id.my.mediaro.ui.components.MediaRoLoadingGlyph
import id.my.mediaro.ui.components.MediaRoPrimaryButton
import id.my.mediaro.ui.components.MediaRoScraperResultCard
import id.my.mediaro.ui.components.MediaRoShimmer
import id.my.mediaro.ui.components.MediaRoShimmerLine
import id.my.mediaro.ui.components.MediaRoUrlResultCard
import id.my.mediaro.ui.components.MediaRoVideoPreviewDialog
import id.my.mediaro.ui.theme.LocalMediaRoExtendedColors
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTheme
import id.my.mediaro.util.ByteSizeFormatter

private const val MAX_INPUT_LENGTH = 2_048
private const val MAX_BATCH_INPUT_LENGTH = 8_192

@Composable
fun HomeScreen(
    networkStatus: NetworkStatus = NetworkStatus.unknown(),
    urlDetectionRepository: UrlDetectionRepository,
    scraperRepository: ScraperRepository,
    updateRepository: AppUpdateRepository? = null,
    smartQualityEnabled: Boolean = true,
    sharedUrlText: String? = null,
    onSharedUrlConsumed: () -> Unit = {},
    onDownloadCandidate: (MediaCandidate) -> Unit = {},
    onDownloadBatch: (List<MediaCandidate>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val scraperViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(scraperRepository, updateRepository),
    )
    val scraperState by scraperViewModel.uiState.collectAsState()
    val hero by scraperViewModel.heroState.collectAsState()
    val batchState by scraperViewModel.batchState.collectAsState()
    val updateInfo by scraperViewModel.updateState.collectAsState()
    var url by rememberSaveable { mutableStateOf("") }
    var batchMode by rememberSaveable { mutableStateOf(false) }
    var selectedPlatform by rememberSaveable { mutableStateOf(PlatformType.TIKTOK) }
    var selectedServerId by rememberSaveable {
        mutableStateOf(ScraperProviderFactory.DEFAULT_SERVER_ID)
    }
    var result by remember { mutableStateOf<UrlDetectionResult?>(null) }
    var showQualitySheet by rememberSaveable { mutableStateOf(false) }
    var lastAutoSheetResult by rememberSaveable { mutableStateOf<String?>(null) }
    var previewRequest by remember { mutableStateOf<PreviewRequest?>(null) }

    fun analyze(input: String) {
        val trimmed = input.trim()
        focusManager.clearFocus()
        showQualitySheet = false
        lastAutoSheetResult = null
        previewRequest = null
        if (trimmed.isEmpty()) {
            result = null
            scraperViewModel.reset()
            return
        }
        scraperViewModel.reset()
        scraperViewModel.resetBatch()
        val detection = urlDetectionRepository.detect(trimmed)
        result = detection
        PlatformType.from(detection.detectedUrl?.platform)?.let { selectedPlatform = it }
        url = detection.detectedUrl?.normalizedUrl
            ?: detection.candidates.firstOrNull()?.normalizedUrl
            ?: trimmed.take(MAX_INPUT_LENGTH)
        val detectedUrl = detection.detectedUrl
        if (detectedUrl != null && detection.status.canAutoExtract()) {
            scraperViewModel.scrape(
                url = detectedUrl.normalizedUrl,
                platform = detectedUrl.platform,
            )
        }
    }

    fun analyzeBatch(input: String) {
        val trimmed = input.trim()
        focusManager.clearFocus()
        showQualitySheet = false
        lastAutoSheetResult = null
        previewRequest = null
        if (trimmed.isEmpty()) {
            result = null
            scraperViewModel.resetBatch()
            return
        }
        scraperViewModel.reset()
        val detection = urlDetectionRepository.detect(trimmed)
        result = null
        val urls = buildList {
            detection.detectedUrl
                ?.takeIf { detection.status.canAutoExtract() }
                ?.normalizedUrl
                ?.let { add(it) }
            detection.candidates
                .filter { candidate -> candidate.platform != null }
                .forEach { candidate -> add(candidate.normalizedUrl) }
        }.distinct()
        if (urls.isEmpty()) {
            scraperViewModel.resetBatch()
            result = detection
            return
        }
        url = urls.joinToString("\n")
        scraperViewModel.scrapeBatch(urls)
    }

    fun runAnalysis(input: String) {
        if (batchMode) analyzeBatch(input) else analyze(input)
    }

    fun pasteFromClipboard() {
        val clip = clipboard?.primaryClip
        val pasted = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(context)?.toString()?.trim()
        } else {
            null
        }
        if (!pasted.isNullOrEmpty()) {
            url = pasted.take(if (batchMode) MAX_BATCH_INPUT_LENGTH else MAX_INPUT_LENGTH)
            runAnalysis(url)
        } else {
            focusManager.clearFocus()
        }
    }

    fun toggleBatchMode() {
        batchMode = !batchMode
        result = null
        showQualitySheet = false
        scraperViewModel.reset()
        scraperViewModel.resetBatch()
        focusManager.clearFocus()
    }

    LaunchedEffect(sharedUrlText) {
        val sharedText = sharedUrlText?.trim()
        if (sharedText.isNullOrEmpty()) {
            return@LaunchedEffect
        }
        batchMode = false
        analyze(sharedText)
        onSharedUrlConsumed()
    }

    LaunchedEffect(hero, scraperState.result?.requestUrl) {
        val resultKey = scraperState.result?.requestUrl
        if (hero != null && resultKey != null && resultKey != lastAutoSheetResult) {
            lastAutoSheetResult = resultKey
            showQualitySheet = true
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = MediaRoSpacing.xxl),
    ) {
        item {
            DashboardHero(
                networkStatus = networkStatus,
                batchMode = batchMode,
                onToggleBatchMode = ::toggleBatchMode,
            ) {
                FloatingSearchBar(
                    value = url,
                    onValueChange = { value ->
                        val limit = if (batchMode) MAX_BATCH_INPUT_LENGTH else MAX_INPUT_LENGTH
                        val next = value.take(limit)
                        if (next != url) {
                            url = next
                            result = null
                            showQualitySheet = false
                            scraperViewModel.reset()
                            scraperViewModel.resetBatch()
                        }
                    },
                    batchMode = batchMode,
                    isLoading = scraperState.isLoading,
                    onPaste = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        pasteFromClipboard()
                    },
                    onClear = {
                        url = ""
                        result = null
                        showQualitySheet = false
                        previewRequest = null
                        scraperViewModel.reset()
                        scraperViewModel.resetBatch()
                        focusManager.clearFocus()
                    },
                    onAnalyze = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        runAnalysis(url)
                    },
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(MediaRoSpacing.xl))
            PlatformCards(
                selected = selectedPlatform,
                onSelect = { platform -> selectedPlatform = platform },
            )
        }

        item {
            Spacer(modifier = Modifier.height(MediaRoSpacing.lg))
            ServerSection(
                selectedServerId = selectedServerId,
                onSelect = { selectedServerId = it },
            )
        }

        if (networkStatus.state == NetworkState.OFFLINE ||
            networkStatus.state == NetworkState.LOCAL_ONLY
        ) {
            item {
                Spacer(modifier = Modifier.height(MediaRoSpacing.md))
                Column(
                    modifier = Modifier.padding(horizontal = MediaRoSpacing.screenHorizontal),
                ) {
                    OfflineCard(
                        retryEnabled = url.isNotBlank(),
                        onRetry = {
                            if (url.isNotBlank()) runAnalysis(url)
                        },
                    )
                }
            }
        }

        if (!batchMode) {
            item {
                Spacer(modifier = Modifier.height(MediaRoSpacing.lg))
                Column(
                    modifier = Modifier.padding(horizontal = MediaRoSpacing.screenHorizontal),
                ) {
                    AnimatedVisibility(
                        visible = scraperState.isLoading,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140)),
                    ) {
                        HeroShimmerCard(onCancel = scraperViewModel::cancel)
                    }

                    AnimatedVisibility(
                        visible = hero != null && !scraperState.isLoading,
                        enter = fadeIn(tween(220)) + scaleIn(
                            initialScale = 0.94f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                        exit = fadeOut(tween(140)) + scaleOut(
                            targetScale = 0.96f,
                            animationSpec = tween(140),
                        ),
                    ) {
                        hero?.let { media ->
                            HeroSection(
                                media = media,
                                onPlay = { candidate ->
                                    previewRequest = PreviewRequest(candidate.url, media.title)
                                },
                                onChooseQuality = {
                                    showQualitySheet = true
                                },
                            )
                        }
                    }

                    if (!scraperState.isLoading && hero == null && scraperState.result != null) {
                        val hasCandidates = scraperState.result
                            ?.mediaExtraction
                            ?.candidates
                            ?.isNotEmpty() == true
                        Spacer(modifier = Modifier.height(MediaRoSpacing.md))
                        if (hasCandidates) {
                            NoHdCard(onRetry = { if (url.isNotBlank()) analyze(url) })
                        } else {
                            MediaRoScraperResultCard(
                                state = scraperState,
                                onCancel = scraperViewModel::cancel,
                                onRetry = scraperViewModel::retry,
                            )
                        }
                    }

                    result?.let { detection ->
                        if (detection.detectedUrl == null || !detection.status.canAutoExtract()) {
                            Spacer(modifier = Modifier.height(MediaRoSpacing.md))
                            MediaRoUrlResultCard(
                                result = detection,
                                onSelectCandidate = { candidate ->
                                    batchMode = false
                                    analyze(candidate.normalizedUrl)
                                },
                            )
                        }
                    }
                }
            }
        }

        if (batchMode && (batchState.isRunning || batchState.items.isNotEmpty())) {
            item {
                Spacer(modifier = Modifier.height(MediaRoSpacing.lg))
                Column(
                    modifier = Modifier.padding(horizontal = MediaRoSpacing.screenHorizontal),
                ) {
                    BatchResultsCard(
                        state = batchState,
                        onCancel = scraperViewModel::cancelBatch,
                        onClear = {
                            scraperViewModel.resetBatch()
                            result = null
                        },
                        onDownloadAll = { onDownloadBatch(batchState.readyCandidates) },
                    )
                }
            }
        }

        if (batchMode &&
            result != null &&
            !batchState.isRunning &&
            batchState.items.isEmpty()
        ) {
            item {
                result?.let { detection ->
                    Spacer(modifier = Modifier.height(MediaRoSpacing.md))
                    Column(
                        modifier = Modifier.padding(horizontal = MediaRoSpacing.screenHorizontal),
                    ) {
                        MediaRoUrlResultCard(
                            result = detection,
                            onSelectCandidate = { candidate ->
                                batchMode = false
                                analyze(candidate.normalizedUrl)
                            },
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(MediaRoSpacing.xl))
            Column(
                modifier = Modifier.padding(horizontal = MediaRoSpacing.screenHorizontal),
            ) {
                Text(
                    text = stringResource(R.string.home_privacy_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(MediaRoSpacing.md))
                Text(
                    text = stringResource(R.string.home_version, BuildConfig.VERSION_NAME),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showQualitySheet) {
        hero?.let { media ->
            QualitySheet(
                media = media,
                smartQualityEnabled = smartQualityEnabled,
                onDismiss = { showQualitySheet = false },
                onSelect = { candidate ->
                    showQualitySheet = false
                    onDownloadCandidate(candidate)
                },
            )
        }
    }

    updateInfo?.let { update ->
        AppUpdateDialog(
            update = update,
            onDismiss = scraperViewModel::dismissUpdate,
        )
    }

    previewRequest?.let { request ->
        MediaRoVideoPreviewDialog(
            mediaUrl = request.url,
            title = request.title,
            onDismiss = { previewRequest = null },
        )
    }
}

@Composable
private fun AppUpdateDialog(
    update: AppUpdate,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.update_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.update_dialog_body, update.latestVersion),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val opened = runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(update.releaseUrl)),
                        )
                    }.isSuccess
                    if (opened) onDismiss()
                },
            ) {
                Text(stringResource(R.string.update_dialog_update_now))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.update_dialog_later))
            }
        },
        shape = MaterialTheme.shapes.large,
    )
}

@Composable
private fun DashboardHero(
    networkStatus: NetworkStatus,
    batchMode: Boolean,
    onToggleBatchMode: () -> Unit,
    searchBar: @Composable () -> Unit,
) {
    val ext = LocalMediaRoExtendedColors.current
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(
                    listOf(ext.heroStart, ext.heroMiddle, ext.heroEnd),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = MediaRoSpacing.screenHorizontal,
                    vertical = MediaRoSpacing.lg,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MediaRoBrandMark(inverted = true, size = 40.dp, iconSize = 22.dp)
                Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = stringResource(R.string.app_tagline),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
                MediaRoConnectivityStatus(
                    status = networkStatus,
                    onBrand = true,
                    showDetail = false,
                )
                Box {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            menuExpanded = true
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.home_more_options),
                            tint = Color.White.copy(alpha = 0.9f),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(
                                        if (batchMode) {
                                            R.string.home_batch_exit
                                        } else {
                                            R.string.home_batch_menu
                                        },
                                    ),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_link),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleBatchMode()
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(MediaRoSpacing.xxl))
            Text(
                text = stringResource(R.string.home_hero_title),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(MediaRoSpacing.xs))
            Text(
                text = stringResource(R.string.home_hero_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.88f),
            )
            Spacer(modifier = Modifier.height(MediaRoSpacing.lg))
            searchBar()
        }
    }
}

@Composable
private fun PlatformCards(
    selected: PlatformType,
    onSelect: (PlatformType) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = MediaRoSpacing.screenHorizontal),
        ) {
            Text(
                text = stringResource(R.string.home_platform_section),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(MediaRoSpacing.xxs))
            Text(
                text = stringResource(R.string.home_platform_section_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = MediaRoSpacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.sm),
        ) {
            items(PlatformType.entries, key = { it.name }) { platform ->
                PlatformCard(
                    platform = platform,
                    selected = selected == platform,
                    onClick = { onSelect(platform) },
                )
            }
        }
    }
}

private data class PlatformVisual(
    val iconRes: Int,
    val accent: Color,
)

private fun platformVisual(platform: PlatformType): PlatformVisual = when (platform) {
    PlatformType.TIKTOK -> PlatformVisual(
        iconRes = R.drawable.ic_tiktok,
        accent = TikTokAccent,
    )

    PlatformType.INSTAGRAM -> PlatformVisual(
        iconRes = R.drawable.ic_instagram,
        accent = Color(0xFFC13584),
    )

    PlatformType.YOUTUBE -> PlatformVisual(
        iconRes = R.drawable.ic_youtube,
        accent = Color(0xFFCC0000),
    )
}

private val TikTokAccent = Color(0xFF0B756E)

@Composable
private fun PlatformCard(
    platform: PlatformType,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val visual = platformVisual(platform)
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(20.dp)
    val borderColor = if (selected) visual.accent else MaterialTheme.colorScheme.outlineVariant
    val container = if (selected) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    Box(
        modifier = Modifier
            .width(168.dp)
            .height(124.dp)
            .clip(shape)
            .background(container)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = shape,
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(MediaRoSpacing.md),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(visual.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(visual.iconRes),
                        contentDescription = null,
                        tint = visual.accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(visual.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = platformLabel(platform),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = platformDescription(platform),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun platformDescription(platform: PlatformType): String = when (platform) {
    PlatformType.TIKTOK -> stringResource(R.string.home_platform_tiktok_desc)
    PlatformType.INSTAGRAM -> stringResource(R.string.home_platform_instagram_desc)
    PlatformType.YOUTUBE -> stringResource(R.string.home_platform_youtube_desc)
}

@Composable
private fun ServerSection(
    selectedServerId: String,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MediaRoSpacing.screenHorizontal),
    ) {
        Text(
            text = stringResource(R.string.home_server_section),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(MediaRoSpacing.xs))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(
                    selected = true,
                    role = Role.RadioButton,
                    onClick = { onSelect(ScraperProviderFactory.DEFAULT_SERVER_ID) },
                )
                .padding(vertical = MediaRoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaRoIconTile(
                iconRes = R.drawable.ic_server,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = serverLabel(selectedServerId),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.home_server_primary_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = stringResource(R.string.home_server_selected),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun serverLabel(serverId: String): String = when (serverId) {
    ScraperProviderFactory.DEFAULT_SERVER_ID -> stringResource(R.string.home_server_primary)
    else -> stringResource(R.string.home_server_primary)
}

@Composable
private fun platformLabel(platform: PlatformType): String = when (platform) {
    PlatformType.TIKTOK -> stringResource(R.string.url_platform_tiktok)
    PlatformType.INSTAGRAM -> stringResource(R.string.url_platform_instagram)
    PlatformType.YOUTUBE -> stringResource(R.string.url_platform_youtube)
}

@Composable
private fun FloatingSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    batchMode: Boolean,
    isLoading: Boolean,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onAnalyze: () -> Unit,
) {
    val inputLabel = stringResource(R.string.home_input_title)
    val analyzeInteraction = remember { MutableInteractionSource() }
    val analyzePressed by analyzeInteraction.collectIsPressedAsState()
    val analyzeScale by animateFloatAsState(
        targetValue = if (analyzePressed) 0.9f else 1f,
        animationSpec = spring(
            dampingRatio = 0.6f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "analyze-button-scale",
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home-url-input")
                    .semantics { contentDescription = inputLabel },
                placeholder = {
                    Text(
                        text = stringResource(
                            if (batchMode) {
                                R.string.home_batch_placeholder
                            } else {
                                R.string.home_url_placeholder
                            },
                        ),
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_link),
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    val hasInput = value.isNotEmpty()
                    IconButton(
                        onClick = if (hasInput) onClear else onPaste,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (hasInput) R.drawable.ic_close else R.drawable.ic_paste,
                            ),
                            contentDescription = stringResource(
                                if (hasInput) R.string.home_clear else R.string.home_paste,
                            ),
                        )
                    }
                },
                singleLine = !batchMode,
                minLines = if (batchMode) 3 else 1,
                maxLines = if (batchMode) 6 else 1,
                shape = RoundedCornerShape(22.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = if (batchMode) ImeAction.Default else ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (!batchMode) onAnalyze() },
                ),
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.xxs))
            FilledIconButton(
                onClick = onAnalyze,
                enabled = value.isNotBlank() && !isLoading,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("home-analyze-button")
                    .graphicsLayer {
                        scaleX = analyzeScale
                        scaleY = analyzeScale
                    },
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                interactionSource = analyzeInteraction,
            ) {
                if (isLoading) {
                    MediaRoLoadingGlyph(color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = stringResource(
                            if (batchMode) {
                                R.string.home_analyze_batch
                            } else {
                                R.string.home_analyze
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroShimmerCard(onCancel: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = shape,
            )
            .testTag("scraper-loading")
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            MediaRoShimmer(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(0.dp),
            )
        }
        Column(modifier = Modifier.padding(MediaRoSpacing.md)) {
            MediaRoShimmerLine(width = 220.dp, height = 16.dp)
            Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
            MediaRoShimmerLine(width = 140.dp, height = 12.dp)
            Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
            Text(
                text = stringResource(R.string.scraper_loading_title),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.scraper_cancel))
                }
            }
        }
    }
}

@Composable
private fun HeroSection(
    media: HeroMedia,
    onPlay: (MediaCandidate) -> Unit,
    onChooseQuality: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier = Modifier.fillMaxWidth()) {
        HeroMediaCard(
            media = media,
            onPlay = onPlay,
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
        MediaRoPrimaryButton(
            text = stringResource(R.string.home_quality_button),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onChooseQuality()
            },
            iconRes = R.drawable.ic_download,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home-quality-button"),
        )
    }
}

@Composable
private fun HeroMediaCard(
    media: HeroMedia,
    onPlay: (MediaCandidate) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val previewCandidate = media.previewCandidate
    val canPreview = previewCandidate?.mediaType == MediaType.VIDEO
    val shape = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = shape,
            )
            .testTag("scraper-result"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(
                        Brush.linearGradient(
                            listOf(
                                LocalMediaRoExtendedColors.current.heroStart,
                                LocalMediaRoExtendedColors.current.heroEnd,
                            ),
                        ),
                    ),
            ) {
                media.thumbnailUrl?.let { thumbnail ->
                    AsyncImage(
                        model = thumbnail,
                        contentDescription = media.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.12f),
                                    Color.Black.copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                )

                Text(
                    text = platformLabel(media.platform),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(MediaRoSpacing.md)
                        .background(Color.Black.copy(alpha = 0.72f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )

                if (canPreview && previewCandidate != null) {
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPlay(previewCandidate)
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(68.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_play),
                                contentDescription = stringResource(R.string.home_preview_play),
                                tint = Color.White,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(MediaRoSpacing.md),
                ) {
                    Text(
                        text = media.title.ifBlank { stringResource(R.string.home_media_untitled) },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QualitySheet(
    media: HeroMedia,
    smartQualityEnabled: Boolean,
    onDismiss: () -> Unit,
    onSelect: (MediaCandidate) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
                text = stringResource(R.string.home_quality_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Text(
                text = stringResource(R.string.home_quality_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.md))
            media.qualities.forEachIndexed { index, quality ->
                QualityOption(
                    quality = quality,
                    recommended = smartQualityEnabled && index == 0,
                    onClick = { onSelect(quality.candidate) },
                )
                if (index != media.qualities.lastIndex) {
                    Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
                }
            }
        }
    }
}

@Composable
private fun QualityOption(
    quality: HeroQuality,
    recommended: Boolean,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val ext = LocalMediaRoExtendedColors.current
    val title = when (quality.kind) {
        HeroQualityKind.VIDEO -> quality.label ?: stringResource(R.string.home_quality_video)
        HeroQualityKind.AUDIO -> stringResource(R.string.home_quality_audio_only)
        HeroQualityKind.IMAGE -> quality.label ?: stringResource(R.string.home_quality_image)
    }
    val container = when (quality.kind) {
        HeroQualityKind.VIDEO -> MaterialTheme.colorScheme.primaryContainer
        HeroQualityKind.AUDIO -> ext.infoContainer
        HeroQualityKind.IMAGE -> ext.accentCyanContainer
    }
    val content = when (quality.kind) {
        HeroQualityKind.VIDEO -> MaterialTheme.colorScheme.onPrimaryContainer
        HeroQualityKind.AUDIO -> ext.onInfoContainer
        HeroQualityKind.IMAGE -> ext.onAccentCyanContainer
    }
    val icon = when (quality.kind) {
        HeroQualityKind.VIDEO -> R.drawable.ic_video
        HeroQualityKind.AUDIO -> R.drawable.ic_audio
        HeroQualityKind.IMAGE -> R.drawable.ic_image
    }
    val details = buildList {
        quality.candidate.fileSizeBytes?.let { add(ByteSizeFormatter.format(it)) }
        quality.candidate.qualityLabel
            ?.takeIf { it.isNotBlank() && quality.label == null }
            ?.let(::add)
    }.joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
    ) {
        Row(
            modifier = Modifier.padding(vertical = MediaRoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaRoIconTile(
                iconRes = icon,
                containerColor = container,
                contentColor = content,
                size = 44.dp,
                iconSize = 20.dp,
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (recommended) {
                        Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
                        Text(
                            text = stringResource(R.string.home_quality_recommended),
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    CircleShape,
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                if (details.isNotBlank()) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun NoHdCard(onRetry: () -> Unit) {
    val ext = LocalMediaRoExtendedColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = shape,
            )
            .padding(MediaRoSpacing.md)
            .testTag("scraper-result"),
    ) {
        Row(
            modifier = Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaRoIconTile(
                iconRes = R.drawable.ic_info,
                containerColor = ext.warningContainer,
                contentColor = ext.onWarningContainer,
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_no_hd_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.home_no_hd_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.home_offline_retry))
            }
        }
    }
}

@Composable
private fun OfflineCard(
    retryEnabled: Boolean,
    onRetry: () -> Unit,
) {
    val ext = LocalMediaRoExtendedColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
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
        Row(
            modifier = Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaRoIconTile(
                iconRes = R.drawable.ic_info,
                containerColor = ext.warningContainer,
                contentColor = ext.onWarningContainer,
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_offline_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.home_offline_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onRetry,
                enabled = retryEnabled,
            ) {
                Text(stringResource(R.string.home_offline_retry))
            }
        }
    }
}

@Composable
private fun BatchResultsCard(
    state: BatchUiState,
    onCancel: () -> Unit,
    onClear: () -> Unit,
    onDownloadAll: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_batch_ready_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (state.isRunning) {
                        stringResource(
                            R.string.home_batch_progress,
                            state.completed,
                            state.total,
                        )
                    } else {
                        stringResource(
                            R.string.home_batch_ready_body,
                            state.readyCandidates.size,
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isRunning) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.scraper_cancel))
                }
            } else {
                TextButton(onClick = onClear) {
                    Text(stringResource(R.string.home_batch_clear))
                }
            }
        }
        if (state.isRunning) {
            Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
        state.items.forEach { item ->
            val best = item.bestCandidate
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(
                        if (best != null) R.drawable.ic_check else R.drawable.ic_close,
                    ),
                    contentDescription = null,
                    tint = if (best != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.result.metadata.title
                            ?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.home_media_untitled),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                    )
                    Text(
                        text = if (best != null) {
                            SmartQualitySelector.qualitySummary(best)
                                ?: stringResource(R.string.media_section_unknown)
                        } else {
                            stringResource(R.string.home_batch_item_failed)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (!state.isRunning && state.readyCandidates.isNotEmpty()) {
            Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
            MediaRoPrimaryButton(
                text = stringResource(
                    R.string.home_download_all,
                    state.readyCandidates.size,
                ),
                onClick = onDownloadAll,
                iconRes = R.drawable.ic_download,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun platformLabel(platform: UrlPlatform?): String = when (platform) {
    UrlPlatform.TIKTOK -> stringResource(R.string.url_platform_tiktok)
    UrlPlatform.INSTAGRAM -> stringResource(R.string.url_platform_instagram)
    UrlPlatform.FACEBOOK -> stringResource(R.string.url_platform_facebook)
    UrlPlatform.YOUTUBE -> stringResource(R.string.url_platform_youtube)
    UrlPlatform.PINTEREST -> stringResource(R.string.url_platform_pinterest)
    UrlPlatform.X -> stringResource(R.string.url_platform_x)
    UrlPlatform.REDDIT -> stringResource(R.string.url_platform_reddit)
    null -> stringResource(R.string.url_platform_unknown)
}

private fun UrlDetectionStatus.canAutoExtract(): Boolean =
    this == UrlDetectionStatus.RECOGNIZED ||
        this == UrlDetectionStatus.VALID ||
        this == UrlDetectionStatus.SHORT_LINK_RECOGNIZED

private data class PreviewRequest(
    val url: String,
    val title: String,
)

private object PreviewScraperRepository : ScraperRepository {
    override suspend fun scrape(url: String): ScraperResult =
        ScraperResult.failure(ScraperStatus.INVALID_URL, requestUrl = url)
}

@Preview(name = "Beranda Terang", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenLightPreview() {
    MediaRoTheme(themeMode = ThemeMode.LIGHT) {
        HomeScreen(
            urlDetectionRepository = UrlDetectionRepositoryImpl(),
            scraperRepository = PreviewScraperRepository,
        )
    }
}

@Preview(name = "Beranda Gelap", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenDarkPreview() {
    MediaRoTheme(themeMode = ThemeMode.DARK) {
        HomeScreen(
            urlDetectionRepository = UrlDetectionRepositoryImpl(),
            scraperRepository = PreviewScraperRepository,
        )
    }
}
