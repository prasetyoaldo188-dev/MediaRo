package id.my.mediaro.ui.screens.home

import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import id.my.mediaro.domain.model.DetectedUrl
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.NetworkState
import id.my.mediaro.domain.model.NetworkStatus
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.ThemePalette
import id.my.mediaro.domain.model.UrlContentKind
import id.my.mediaro.domain.model.UrlDetectionResult
import id.my.mediaro.domain.model.UrlDetectionStatus
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.domain.repository.ScraperRepository
import id.my.mediaro.domain.repository.SettingsRepository
import id.my.mediaro.domain.repository.UrlDetectionRepository
import id.my.mediaro.domain.usecase.HeroMedia
import id.my.mediaro.domain.usecase.HeroQuality
import id.my.mediaro.domain.usecase.HeroQualityKind
import id.my.mediaro.domain.usecase.SmartQualitySelector
import id.my.mediaro.ui.components.MediaRoIconTile
import id.my.mediaro.ui.components.MediaRoLoadingGlyph
import id.my.mediaro.ui.components.MediaRoNotice
import id.my.mediaro.ui.components.MediaRoPrimaryButton
import id.my.mediaro.ui.components.MediaRoScraperResultCard
import id.my.mediaro.ui.components.MediaRoShimmer
import id.my.mediaro.ui.components.MediaRoShimmerLine
import id.my.mediaro.ui.components.MediaRoStatusTag
import id.my.mediaro.ui.components.MediaRoStatusTone
import id.my.mediaro.ui.components.MediaRoTopBar
import id.my.mediaro.ui.components.MediaRoUrlResultCard
import id.my.mediaro.ui.components.urlPlatformIconRes
import id.my.mediaro.ui.theme.MediaRoMediaScrim
import id.my.mediaro.ui.theme.MediaRoOnMediaScrim
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTheme
import id.my.mediaro.util.ByteSizeFormatter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private const val MAX_INPUT_LENGTH = 2_048
private const val MAX_BATCH_INPUT_LENGTH = 8_192

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PlatformScreen(
    platform: UrlPlatform,
    networkStatus: NetworkStatus = NetworkStatus.unknown(),
    urlDetectionRepository: UrlDetectionRepository,
    scraperRepository: ScraperRepository,
    settingsRepository: SettingsRepository,
    smartQualityEnabled: Boolean = true,
    sharedUrlText: String? = null,
    onSharedUrlConsumed: () -> Unit = {},
    onBack: () -> Unit = {},
    onDownloadCandidate: (MediaCandidate) -> Unit = {},
    onDownloadBatch: (List<MediaCandidate>) -> Unit = {},
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    BackHandler(onBack = onBack)
    val screenPlatformLabel = platformLabel(platform)
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val scraperViewModel: HomeViewModel = viewModel(
        key = "platform-${platform.name}",
        factory = HomeViewModel.factory(scraperRepository),
    )
    val scraperState by scraperViewModel.uiState.collectAsState()
    val hero by scraperViewModel.heroState.collectAsState()
    val batchState by scraperViewModel.batchState.collectAsState()
    var url by rememberSaveable { mutableStateOf("") }
    var batchMode by rememberSaveable { mutableStateOf(false) }
    var result by rememberSaveable(stateSaver = urlDetectionResultSaver) {
        mutableStateOf<UrlDetectionResult?>(null)
    }
    var showQualitySheet by rememberSaveable { mutableStateOf(false) }
    var lastAutoSheetResult by rememberSaveable { mutableStateOf<String?>(null) }
    var showTikTokNotice by rememberSaveable { mutableStateOf(false) }
    var pendingAnalysisInput by rememberSaveable { mutableStateOf<String?>(null) }

    fun analyze(input: String) {
        val trimmed = input.trim()
        focusManager.clearFocus()
        showQualitySheet = false
        lastAutoSheetResult = null
        if (trimmed.isEmpty()) {
            result = null
            scraperViewModel.reset()
            return
        }
        scraperViewModel.reset()
        scraperViewModel.resetBatch()
        val detection = urlDetectionRepository.detect(trimmed)
        result = detection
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

    fun performAnalysis(input: String) {
        if (batchMode) analyzeBatch(input) else analyze(input)
    }

    fun needsTikTokNotice(input: String): Boolean {
        val detection = urlDetectionRepository.detect(input.trim())
        return detection.detectedUrl?.platform == UrlPlatform.TIKTOK ||
            detection.candidates.any { candidate -> candidate.platform == UrlPlatform.TIKTOK }
    }

    fun dismissTikTokNotice() {
        showTikTokNotice = false
        pendingAnalysisInput = null
    }

    fun confirmTikTokNotice() {
        val pending = pendingAnalysisInput
        scope.launch {
            runCatching {
                settingsRepository.setTikTokThirdPartyNoticeAcknowledged(true)
            }
            showTikTokNotice = false
            pendingAnalysisInput = null
            if (pending != null) performAnalysis(pending)
        }
    }

    fun runAnalysis(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || !needsTikTokNotice(trimmed)) {
            performAnalysis(input)
            return
        }
        scope.launch {
            val acknowledged = runCatching {
                settingsRepository.isTikTokThirdPartyNoticeAcknowledged()
            }.getOrDefault(false)
            if (acknowledged) {
                performAnalysis(input)
            } else {
                pendingAnalysisInput = input
                showTikTokNotice = true
            }
        }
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
        runAnalysis(sharedText)
        onSharedUrlConsumed()
    }

    LaunchedEffect(hero, scraperState.result?.requestUrl) {
        val resultKey = scraperState.result?.requestUrl
        if (hero != null && resultKey != null && resultKey != lastAutoSheetResult) {
            lastAutoSheetResult = resultKey
            showQualitySheet = true
        }
    }

    val mismatchPlatform = result
        ?.detectedUrl
        ?.platform
        ?.takeIf { it != platform }

    Column(modifier = modifier.fillMaxSize()) {
        MediaRoTopBar(
            title = screenPlatformLabel,
            onBack = onBack,
            trailing = {
                val sharedIconModifier =
                    if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                        with(sharedTransitionScope) {
                            Modifier.sharedElement(
                                rememberSharedContentState("platform-icon-${platform.name}"),
                                animatedVisibilityScope,
                            )
                        }
                    } else {
                        Modifier
                    }
                Icon(
                    painter = painterResource(urlPlatformIconRes(platform)),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(MediaRoSpacing.lg)
                        .then(sharedIconModifier),
                )
            },
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = MediaRoSpacing.xxl),
        ) {
            item {
                PlatformComposer(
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
                    onPaste = ::pasteFromClipboard,
                    onClear = {
                        url = ""
                        result = null
                        showQualitySheet = false
                        scraperViewModel.reset()
                        scraperViewModel.resetBatch()
                        focusManager.clearFocus()
                    },
                    onAnalyze = { runAnalysis(url) },
                    onToggleBatchMode = ::toggleBatchMode,
                )
            }

            if (mismatchPlatform != null) {
                item {
                    Box(
                        modifier = Modifier.padding(
                            start = MediaRoSpacing.screenHorizontal,
                            end = MediaRoSpacing.screenHorizontal,
                            top = MediaRoSpacing.md,
                        ),
                    ) {
                        MediaRoStatusTag(
                            text = stringResource(
                                R.string.home_platform_mismatch,
                                screenPlatformLabel,
                            ),
                            tone = MediaRoStatusTone.WARNING,
                        )
                    }
                }
            }

            if (networkStatus.state == NetworkState.OFFLINE ||
                networkStatus.state == NetworkState.LOCAL_ONLY
            ) {
                item {
                    Spacer(modifier = Modifier.height(MediaRoSpacing.md))
                    Column(
                        modifier = Modifier.padding(horizontal = MediaRoSpacing.screenHorizontal),
                    ) {
                        MediaRoNotice(
                            iconRes = R.drawable.ic_info,
                            title = stringResource(R.string.home_offline_title),
                            description = stringResource(R.string.home_offline_body),
                            tone = MediaRoStatusTone.WARNING,
                            actionLabel = if (url.isNotBlank()) {
                                stringResource(R.string.home_offline_retry)
                            } else {
                                null
                            },
                            onAction = if (url.isNotBlank()) {
                                { runAnalysis(url) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            if (!batchMode) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = MediaRoSpacing.screenHorizontal),
                    ) {
                        Spacer(modifier = Modifier.height(MediaRoSpacing.lg))
                        AnimatedVisibility(
                            visible = scraperState.isLoading,
                            enter = fadeIn(tween(240)),
                            exit = fadeOut(tween(120)),
                        ) {
                            HeroShimmerCard(onCancel = scraperViewModel::cancel)
                        }

                        AnimatedVisibility(
                            visible = hero != null && !scraperState.isLoading,
                            enter = fadeIn(tween(240)),
                            exit = fadeOut(tween(120)),
                        ) {
                            hero?.let { media ->
                                HeroSection(
                                    media = media,
                                    onChooseQuality = { showQualitySheet = true },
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
                                NoHdCard(onRetry = { if (url.isNotBlank()) runAnalysis(url) })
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
                                        runAnalysis(candidate.normalizedUrl)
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
                                    runAnalysis(candidate.normalizedUrl)
                                },
                            )
                        }
                    }
                }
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

    if (showTikTokNotice) {
        AlertDialog(
            onDismissRequest = ::dismissTikTokNotice,
            title = { Text(stringResource(R.string.tiktok_notice_title)) },
            text = { Text(stringResource(R.string.tiktok_notice_body)) },
            confirmButton = {
                TextButton(onClick = ::confirmTikTokNotice) {
                    Text(stringResource(R.string.tiktok_notice_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = ::dismissTikTokNotice) {
                    Text(stringResource(R.string.tiktok_notice_cancel))
                }
            },
        )
    }

}

@Composable
private fun PlatformComposer(
    value: String,
    onValueChange: (String) -> Unit,
    batchMode: Boolean,
    isLoading: Boolean,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onAnalyze: () -> Unit,
    onToggleBatchMode: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = MediaRoSpacing.screenHorizontal,
                end = MediaRoSpacing.screenHorizontal,
                top = MediaRoSpacing.md,
            ),
    ) {
        LinkComposer(
            value = value,
            onValueChange = onValueChange,
            batchMode = batchMode,
            isLoading = isLoading,
            onPaste = onPaste,
            onClear = onClear,
            onAnalyze = onAnalyze,
            onToggleBatchMode = onToggleBatchMode,
        )
    }
}

@Composable
private fun LinkComposer(
    value: String,
    onValueChange: (String) -> Unit,
    batchMode: Boolean,
    isLoading: Boolean,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onAnalyze: () -> Unit,
    onToggleBatchMode: () -> Unit,
) {
    val inputLabel = stringResource(R.string.home_input_title)
    Column(modifier = Modifier.fillMaxWidth()) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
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
                    modifier = Modifier.size(48.dp),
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
            shape = MaterialTheme.shapes.medium,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = if (batchMode) ImeAction.Default else ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (!batchMode) onAnalyze() },
            ),
        )
        Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
        MediaRoPrimaryButton(
            text = when {
                isLoading -> stringResource(R.string.home_analyze_loading)
                batchMode -> stringResource(R.string.home_analyze_batch)
                else -> stringResource(R.string.home_analyze)
            },
            onClick = onAnalyze,
            enabled = value.isNotBlank() && !isLoading,
            iconRes = if (isLoading) null else R.drawable.ic_search,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home-analyze-button"),
        )
        TextButton(
            onClick = onToggleBatchMode,
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 0.dp),
        ) {
            Text(
                text = stringResource(
                    if (batchMode) {
                        R.string.home_batch_exit
                    } else {
                        R.string.home_batch_action
                    },
                ),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Text(
            text = stringResource(
                if (batchMode) {
                    R.string.home_batch_input_body
                } else {
                    R.string.home_supported_platforms
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HomeFooter() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = MediaRoSpacing.screenHorizontal,
                end = MediaRoSpacing.screenHorizontal,
                top = MediaRoSpacing.xl,
            ),
    ) {
        Text(
            text = stringResource(R.string.home_footer_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
        Text(
            text = stringResource(R.string.home_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HeroShimmerCard(onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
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
                shape = MaterialTheme.shapes.small,
            )
        }
        Column(modifier = Modifier.padding(MediaRoSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MediaRoLoadingGlyph()
                Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
                Text(
                    text = stringResource(R.string.scraper_loading_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
            Text(
                text = stringResource(R.string.scraper_loading_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
            MediaRoShimmerLine(width = 220.dp, height = 12.dp)
            Spacer(modifier = Modifier.height(MediaRoSpacing.xs))
            MediaRoShimmerLine(width = 160.dp, height = 12.dp)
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
    onChooseQuality: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val best = media.qualities.firstOrNull()
    val metadata = buildList {
        media.platform?.let { add(platformLabel(it)) }
        if (best != null) {
            add(
                stringResource(
                    when (best.kind) {
                        HeroQualityKind.VIDEO -> R.string.home_quality_video
                        HeroQualityKind.AUDIO -> R.string.home_media_audio
                        HeroQualityKind.IMAGE -> R.string.home_quality_image
                    },
                ),
            )
            SmartQualitySelector.qualitySummary(best.candidate)
                ?.takeIf { it.isNotBlank() }
                ?.let(::add)
            best.candidate.fileSizeBytes?.let { add(ByteSizeFormatter.format(it)) }
        }
    }.joinToString(" · ")

    Column(modifier = Modifier.fillMaxWidth()) {
        HeroMediaCard(media = media)
        if (metadata.isNotBlank()) {
            Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
            Text(
                text = metadata,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(MediaRoSpacing.md))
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
private fun HeroMediaCard(media: HeroMedia) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .testTag("scraper-result"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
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
                                MediaRoMediaScrim.copy(alpha = 0.08f),
                                MediaRoMediaScrim.copy(alpha = 0.72f),
                            ),
                        ),
                    ),
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(MediaRoSpacing.md),
                shape = MaterialTheme.shapes.extraSmall,
                color = MediaRoMediaScrim.copy(alpha = 0.72f),
            ) {
                Text(
                    text = platformLabel(media.platform),
                    modifier = Modifier.padding(
                        horizontal = MediaRoSpacing.xs,
                        vertical = MediaRoSpacing.xxs,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MediaRoOnMediaScrim,
                )
            }

            Text(
                text = media.title.ifBlank { stringResource(R.string.home_media_untitled) },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(MediaRoSpacing.md),
                style = MaterialTheme.typography.titleLarge,
                color = MediaRoOnMediaScrim,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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
                text = stringResource(R.string.home_quality_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(MediaRoSpacing.xs))
            Text(
                text = stringResource(R.string.home_quality_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(MediaRoSpacing.md))
            media.qualities.forEachIndexed { index, quality ->
                QualityOption(
                    quality = quality,
                    recommended = smartQualityEnabled && index == 0,
                    onClick = { onSelect(quality.candidate) },
                )
                if (index != media.qualities.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
    val title = when (quality.kind) {
        HeroQualityKind.VIDEO -> quality.label ?: stringResource(R.string.home_quality_video)
        HeroQualityKind.AUDIO -> stringResource(R.string.home_quality_audio_only)
        HeroQualityKind.IMAGE -> quality.label ?: stringResource(R.string.home_quality_image)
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = MediaRoSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaRoIconTile(
            iconRes = icon,
            size = 40.dp,
            iconSize = 20.dp,
        )
        Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (recommended) {
                    Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
                    MediaRoStatusTag(
                        text = stringResource(R.string.home_quality_recommended),
                        tone = MediaRoStatusTone.PRIMARY,
                    )
                }
            }
            if (details.isNotBlank()) {
                Spacer(modifier = Modifier.height(MediaRoSpacing.xxs))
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
}

@Composable
private fun NoHdCard(onRetry: () -> Unit) {
    MediaRoNotice(
        iconRes = R.drawable.ic_info,
        title = stringResource(R.string.home_no_hd_title),
        description = stringResource(R.string.home_no_hd_body),
        tone = MediaRoStatusTone.WARNING,
        actionLabel = stringResource(R.string.home_offline_retry),
        onAction = onRetry,
        modifier = Modifier.testTag("scraper-result"),
    )
}

@Composable
private fun BatchResultsCard(
    state: BatchUiState,
    onCancel: () -> Unit,
    onClear: () -> Unit,
    onDownloadAll: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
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
            Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
        state.items.forEach { item ->
            val best = item.bestCandidate
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = MediaRoSpacing.xxs),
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
            Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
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

private const val SAVED_STATUS = "status"
private const val SAVED_DETECTED = "detected"
private const val SAVED_CANDIDATES = "candidates"
private const val SAVED_URL = "url"
private const val SAVED_HOST = "host"
private const val SAVED_PLATFORM = "platform"
private const val SAVED_CONTENT_KIND = "contentKind"
private const val SAVED_SHORT_LINK = "isShortLink"

private val urlDetectionResultSaver = Saver<UrlDetectionResult?, Bundle>(
    save = { result ->
        result?.let { value ->
            Bundle().apply {
                putString(SAVED_STATUS, value.status.name)
                value.detectedUrl?.let { putBundle(SAVED_DETECTED, it.toSaveableBundle()) }
                putParcelableArrayList(
                    SAVED_CANDIDATES,
                    ArrayList(value.candidates.map { it.toSaveableBundle() }),
                )
            }
        }
    },
    restore = { bundle ->
        val statusName = bundle.getString(SAVED_STATUS)
        val status = statusName?.let { name ->
            UrlDetectionStatus.entries.firstOrNull { it.name == name }
        }
        if (status == null) {
            null
        } else {
            UrlDetectionResult(
                status = status,
                detectedUrl = bundle.getBundle(SAVED_DETECTED)?.toDetectedUrl(),
                candidates = bundle.candidateBundles().mapNotNull { it.toDetectedUrl() },
            )
        }
    },
)

private fun DetectedUrl.toSaveableBundle(): Bundle = Bundle().apply {
    putString(SAVED_URL, normalizedUrl)
    putString(SAVED_HOST, host)
    putString(SAVED_PLATFORM, platform?.name)
    putString(SAVED_CONTENT_KIND, contentKind.name)
    putBoolean(SAVED_SHORT_LINK, isShortLink)
}

@Suppress("DEPRECATION")
private fun Bundle.candidateBundles(): List<Bundle> =
    getParcelableArrayList<Bundle>(SAVED_CANDIDATES).orEmpty()

private fun Bundle.toDetectedUrl(): DetectedUrl? {
    val normalizedUrl = getString(SAVED_URL) ?: return null
    val host = getString(SAVED_HOST) ?: return null
    val contentKindName = getString(SAVED_CONTENT_KIND) ?: return null
    val contentKind = UrlContentKind.entries.firstOrNull { it.name == contentKindName } ?: return null
    val platformName = getString(SAVED_PLATFORM)
    return DetectedUrl(
        normalizedUrl = normalizedUrl,
        host = host,
        platform = platformName?.let { name ->
            UrlPlatform.entries.firstOrNull { it.name == name }
        },
        contentKind = contentKind,
        isShortLink = getBoolean(SAVED_SHORT_LINK),
    )
}

private object PreviewScraperRepository : ScraperRepository {
    override suspend fun scrape(url: String): ScraperResult =
        ScraperResult.failure(ScraperStatus.INVALID_URL, requestUrl = url)
}

private object PreviewSettingsRepository : SettingsRepository {
    override fun observeThemeMode() = flowOf(ThemeMode.SYSTEM)

    override fun observeThemePalette() = flowOf(ThemePalette.DYNAMIC)

    override fun observeSmartQuality() = flowOf(true)

    override fun observeClipboardDetectionEnabled() = flowOf(true)

    override suspend fun setThemeMode(themeMode: ThemeMode) = Unit

    override suspend fun setThemePalette(palette: ThemePalette) = Unit

    override suspend fun setSmartQuality(enabled: Boolean) = Unit

    override suspend fun setClipboardDetectionEnabled(enabled: Boolean) = Unit

    override suspend fun isTikTokThirdPartyNoticeAcknowledged(): Boolean = true

    override suspend fun setTikTokThirdPartyNoticeAcknowledged(acknowledged: Boolean) = Unit
}

@Preview(name = "Layar Platform Terang", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PlatformScreenLightPreview() {
    MediaRoTheme(themeMode = ThemeMode.LIGHT) {
        PlatformScreen(
            platform = UrlPlatform.TIKTOK,
            urlDetectionRepository = UrlDetectionRepositoryImpl(),
            scraperRepository = PreviewScraperRepository,
            settingsRepository = PreviewSettingsRepository,
        )
    }
}

@Preview(name = "Layar Platform Gelap", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PlatformScreenDarkPreview() {
    MediaRoTheme(themeMode = ThemeMode.DARK) {
        PlatformScreen(
            platform = UrlPlatform.TIKTOK,
            urlDetectionRepository = UrlDetectionRepositoryImpl(),
            scraperRepository = PreviewScraperRepository,
            settingsRepository = PreviewSettingsRepository,
        )
    }
}
