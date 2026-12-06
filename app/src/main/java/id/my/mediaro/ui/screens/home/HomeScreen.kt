package id.my.mediaro.ui.screens.home

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import id.my.mediaro.BuildConfig
import id.my.mediaro.R
import id.my.mediaro.data.url.UrlDetectionRepositoryImpl
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.NetworkStatus
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.UrlDetectionResult
import id.my.mediaro.domain.model.UrlDetectionStatus
import id.my.mediaro.domain.repository.ScraperRepository
import id.my.mediaro.domain.repository.UrlDetectionRepository
import id.my.mediaro.ui.components.MediaRoBrandMark
import id.my.mediaro.ui.components.MediaRoCard
import id.my.mediaro.ui.components.MediaRoConnectivityStatus
import id.my.mediaro.ui.components.MediaRoInfoRow
import id.my.mediaro.ui.components.MediaRoPrimaryButton
import id.my.mediaro.ui.components.MediaRoScraperResultCard
import id.my.mediaro.ui.components.MediaRoScreen
import id.my.mediaro.ui.components.MediaRoUrlResultCard
import id.my.mediaro.ui.theme.LocalMediaRoExtendedColors
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTheme

private const val MAX_INPUT_LENGTH = 2_048

@Composable
fun HomeScreen(
    networkStatus: NetworkStatus = NetworkStatus.unknown(),
    urlDetectionRepository: UrlDetectionRepository,
    scraperRepository: ScraperRepository,
    sharedUrlText: String? = null,
    onSharedUrlConsumed: () -> Unit = {},
    onDownloadCandidate: (MediaCandidate) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val scraperViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(scraperRepository),
    )
    val scraperState by scraperViewModel.uiState.collectAsState()
    var url by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<UrlDetectionResult?>(null) }

    fun analyze(input: String) {
        val trimmed = input.trim()
        focusManager.clearFocus()
        if (trimmed.isEmpty()) {
            result = null
            scraperViewModel.reset()
            return
        }
        scraperViewModel.reset()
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

    LaunchedEffect(sharedUrlText) {
        val sharedText = sharedUrlText?.trim()
        if (sharedText.isNullOrEmpty()) {
            return@LaunchedEffect
        }
        analyze(sharedText)
        onSharedUrlConsumed()
    }

    MediaRoScreen(modifier = modifier) {
        HomeHero(networkStatus = networkStatus)
        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))

        MediaRoCard {
            Text(
                text = stringResource(R.string.home_input_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Text(
                text = stringResource(R.string.home_input_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.md))
            OutlinedTextField(
                value = url,
                onValueChange = { value ->
                    val next = value.take(MAX_INPUT_LENGTH)
                    if (next != url) {
                        url = next
                        result = null
                        scraperViewModel.reset()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home-url-input"),
                placeholder = { Text(stringResource(R.string.home_url_placeholder)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_link),
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val clip = clipboard?.primaryClip
                            val pasted = if (clip != null && clip.itemCount > 0) {
                                clip.getItemAt(0).coerceToText(context)?.toString()?.trim()
                            } else {
                                null
                            }
                            if (!pasted.isNullOrEmpty()) {
                                analyze(pasted)
                            } else {
                                focusManager.clearFocus()
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_paste),
                            contentDescription = stringResource(R.string.home_paste),
                        )
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { analyze(url) },
                ),
            )

            if (url.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            url = ""
                            result = null
                            scraperViewModel.reset()
                            focusManager.clearFocus()
                        },
                    ) {
                        Text(stringResource(R.string.home_clear))
                    }
                }
            } else {
                Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
            }

            MediaRoPrimaryButton(
                text = stringResource(R.string.home_analyze),
                onClick = { analyze(url) },
                enabled = url.isNotBlank(),
                iconRes = R.drawable.ic_search,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home-analyze-button"),
            )
        }

        result?.let { detection ->
            if (detection.detectedUrl == null || !detection.status.canAutoExtract()) {
                Spacer(modifier = Modifier.size(MediaRoSpacing.md))
                MediaRoUrlResultCard(
                    result = detection,
                    onSelectCandidate = { candidate ->
                        analyze(candidate.normalizedUrl)
                    },
                )
            }
        }

        if (scraperState.isLoading || scraperState.result != null) {
            Spacer(modifier = Modifier.size(MediaRoSpacing.md))
            MediaRoScraperResultCard(
                state = scraperState,
                onCancel = scraperViewModel::cancel,
                onRetry = scraperViewModel::retry,
                onDownloadCandidate = onDownloadCandidate,
            )
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.md))
        MediaRoCard {
            MediaRoInfoRow(
                iconRes = R.drawable.ic_shield,
                title = stringResource(R.string.home_privacy_title),
                description = stringResource(R.string.home_privacy_body),
            )
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
        Text(
            text = stringResource(R.string.home_version, BuildConfig.VERSION_NAME),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HomeHero(networkStatus: NetworkStatus) {
    val ext = LocalMediaRoExtendedColors.current
    val heroBrush = Brush.linearGradient(
        listOf(ext.heroStart, ext.heroMiddle, ext.heroEnd),
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.Transparent,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .background(heroBrush)
                .padding(MediaRoSpacing.lg),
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
            }

            Spacer(modifier = Modifier.size(MediaRoSpacing.xl))
            Text(
                text = stringResource(R.string.home_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.xs)) {
                HeroPill(stringResource(R.string.home_hero_pill_local))
                HeroPill(stringResource(R.string.home_hero_pill_account))
            }
        }
    }
}

@Composable
private fun HeroPill(text: String) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            Color.White.copy(alpha = 0.36f),
        ),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
        )
    }
}

private fun UrlDetectionStatus.canAutoExtract(): Boolean =
    this == UrlDetectionStatus.RECOGNIZED ||
        this == UrlDetectionStatus.VALID ||
        this == UrlDetectionStatus.SHORT_LINK_RECOGNIZED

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
