package id.my.mediaro.ui.screens.home

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.my.mediaro.R
import id.my.mediaro.domain.model.NetworkState
import id.my.mediaro.domain.model.NetworkStatus
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.ui.components.MediaRoBrandMark
import id.my.mediaro.ui.components.MediaRoConnectivityStatus
import id.my.mediaro.ui.components.MediaRoPrimaryButton
import id.my.mediaro.ui.components.mediaRoPressScale
import id.my.mediaro.ui.components.rememberMediaRoReducedMotion
import id.my.mediaro.ui.components.urlPlatformIconRes
import id.my.mediaro.ui.components.urlPlatformLabelRes
import id.my.mediaro.ui.theme.MediaRoDimensions
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTitleCaps
import java.util.Locale
import kotlinx.coroutines.delay

private const val MAX_INPUT_LENGTH = 2_048
private const val STAGGER_STEP_MILLIS = 70L

private data class PlatformEntry(
    val platform: UrlPlatform,
    val enabled: Boolean,
)

private val platformEntries = listOf(
    PlatformEntry(UrlPlatform.TIKTOK, enabled = true),
    PlatformEntry(UrlPlatform.INSTAGRAM, enabled = false),
    PlatformEntry(UrlPlatform.FACEBOOK, enabled = false),
    PlatformEntry(UrlPlatform.YOUTUBE, enabled = false),
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PlatformPickerScreen(
    networkStatus: NetworkStatus,
    onSelectPlatform: (UrlPlatform) -> Unit,
    onAnalyze: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val reducedMotion = rememberMediaRoReducedMotion()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    var url by rememberSaveable { mutableStateOf("") }

    fun pasteFromClipboard() {
        val clip = clipboard?.primaryClip
        val pasted = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(context)?.toString()?.trim()
        } else {
            null
        }
        if (!pasted.isNullOrEmpty()) {
            url = pasted.take(MAX_INPUT_LENGTH)
        } else {
            focusManager.clearFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = MediaRoSpacing.screenHorizontal,
                vertical = MediaRoSpacing.screenVertical,
            ),
    ) {
        PlatformPickerHeader()

        if (networkStatus.state == NetworkState.OFFLINE) {
            Spacer(modifier = Modifier.size(MediaRoSpacing.md))
            OfflineNotice(status = networkStatus)
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
        Text(
            text = stringResource(R.string.home_choose_platform),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.xs),
        ) {
            platformEntries.forEachIndexed { index, entry ->
                StaggeredAppear(
                    index = index,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.weight(1f),
                ) {
                    PlatformCard(
                        entry = entry,
                        onClick = { onSelectPlatform(entry.platform) },
                        reducedMotion = reducedMotion,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.xl))
        HomeLinkComposer(
            value = url,
            onValueChange = { value -> url = value.take(MAX_INPUT_LENGTH) },
            onPaste = ::pasteFromClipboard,
            onClear = {
                url = ""
                focusManager.clearFocus()
            },
            onAnalyze = {
                if (url.isNotBlank()) {
                    focusManager.clearFocus()
                    onAnalyze(url.trim())
                }
            },
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
        Text(
            text = stringResource(R.string.home_footer_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlatformPickerHeader(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MediaRoBrandMark(size = 38.dp, iconSize = 20.dp)
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Text(
                text = stringResource(R.string.app_name).uppercase(Locale.ROOT),
                style = MediaRoTitleCaps,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        Text(
            text = stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OfflineNotice(
    status: NetworkStatus,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(
            MediaRoDimensions.border,
            MaterialTheme.colorScheme.outline,
        ),
    ) {
        Box(
            modifier = Modifier.padding(
                horizontal = MediaRoSpacing.md,
                vertical = MediaRoSpacing.xs,
            ),
        ) {
            MediaRoConnectivityStatus(status = status, showDetail = false)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun PlatformCard(
    entry: PlatformEntry,
    onClick: () -> Unit,
    reducedMotion: Boolean,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val sharedIconModifier = if (
        entry.enabled &&
        sharedTransitionScope != null &&
        animatedVisibilityScope != null
    ) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                rememberSharedContentState("platform-icon-${entry.platform.name}"),
                animatedVisibilityScope,
            )
        }
    } else {
        Modifier
    }
    val iconContainer = if (entry.enabled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)
    }
    val iconTint = if (entry.enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    }
    val cardColor = if (entry.enabled) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    }
    val border = if (entry.enabled) {
        BorderStroke(
            MediaRoDimensions.border,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
        )
    } else {
        BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        )
    }
    val statusColor = if (entry.enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    }
    val statusLabel = if (entry.enabled) {
        stringResource(R.string.home_platform_active)
    } else {
        stringResource(R.string.home_platform_soon)
    }

    Surface(
        onClick = onClick,
        enabled = entry.enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 112.dp)
            .mediaRoPressScale(
                interactionSource = interactionSource,
                reducedMotion = reducedMotion,
            )
            .testTag("platform-card-${entry.platform.name}"),
        shape = MaterialTheme.shapes.medium,
        color = cardColor,
        border = border,
        interactionSource = interactionSource,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = MediaRoSpacing.xxs,
                vertical = MediaRoSpacing.sm,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(color = iconContainer, shape = CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(urlPlatformIconRes(entry.platform)),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .size(24.dp)
                        .then(sharedIconModifier),
                )
            }
            Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
            Text(
                text = stringResource(urlPlatformLabelRes(entry.platform)),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (entry.enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(color = statusColor, shape = CircleShape),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun HomeLinkComposer(
    value: String,
    onValueChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onAnalyze: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inputLabel = stringResource(R.string.home_input_title)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = inputLabel,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Text(
                text = stringResource(R.string.url_platform_tiktok),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home-url-input")
                .semantics { contentDescription = inputLabel },
            placeholder = {
                Text(text = stringResource(R.string.home_url_placeholder))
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
            singleLine = true,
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
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onAnalyze() },
            ),
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
        MediaRoPrimaryButton(
            text = stringResource(R.string.home_analyze),
            onClick = onAnalyze,
            enabled = value.isNotBlank(),
            iconRes = R.drawable.ic_search,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home-analyze-button"),
        )
    }
}

@Composable
private fun StaggeredAppear(
    index: Int,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(reducedMotion, index) {
        if (reducedMotion) {
            visible = true
        } else {
            delay(index * STAGGER_STEP_MILLIS)
            visible = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = 0.72f, stiffness = 420f)
        },
        label = "stagger-$index",
    )
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress
            scaleX = 0.9f + 0.1f * progress
            scaleY = 0.9f + 0.1f * progress
            translationY = (1f - progress) * 24.dp.toPx()
        },
    ) {
        content()
    }
}
