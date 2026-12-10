package id.my.mediaro.ui.screens.home

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import id.my.mediaro.R
import id.my.mediaro.domain.model.NetworkState
import id.my.mediaro.domain.model.NetworkStatus
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.ui.components.MediaRoConnectivityStatus
import id.my.mediaro.ui.components.mediaRoPressShadow
import id.my.mediaro.ui.components.rememberMediaRoReducedMotion
import id.my.mediaro.ui.components.urlPlatformIconRes
import id.my.mediaro.ui.components.urlPlatformLabelRes
import id.my.mediaro.ui.theme.MediaRoDimensions
import id.my.mediaro.ui.theme.MediaRoEyebrowCaps
import id.my.mediaro.ui.theme.MediaRoItemTitleCaps
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTitleCaps
import java.util.Locale

private data class PlatformEntry(
    val platform: UrlPlatform,
)

private val platformEntries = listOf(
    PlatformEntry(UrlPlatform.TIKTOK),
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PlatformPickerScreen(
    networkStatus: NetworkStatus,
    onSelectPlatform: (UrlPlatform) -> Unit,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val reducedMotion = rememberMediaRoReducedMotion()
    Column(modifier = modifier.fillMaxSize()) {
        PlatformPickerHeader()

        if (networkStatus.state == NetworkState.OFFLINE) {
            Box(
                modifier = Modifier.padding(
                    start = MediaRoSpacing.screenHorizontal,
                    end = MediaRoSpacing.screenHorizontal,
                    bottom = MediaRoSpacing.md,
                ),
            ) {
                OfflineNotice(status = networkStatus)
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = MediaRoDimensions.platformGridMinWidth),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = MediaRoSpacing.screenHorizontal,
                end = MediaRoSpacing.screenHorizontal,
                top = MediaRoSpacing.xs,
                bottom = MediaRoSpacing.lg,
            ),
            horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MediaRoSpacing.sm),
        ) {
            items(
                items = platformEntries,
                key = { it.platform.name },
                span = {
                    GridItemSpan(
                        if (platformEntries.size == 1) maxLineSpan else 1,
                    )
                },
            ) { entry ->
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
}

@Composable
private fun PlatformPickerHeader(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = MediaRoSpacing.screenHorizontal,
                vertical = MediaRoSpacing.md,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.app_name).uppercase(Locale.ROOT),
            style = MediaRoTitleCaps,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        Text(
            text = stringResource(R.string.home_platform_supported_label)
                .uppercase(Locale.ROOT),
            style = MediaRoEyebrowCaps,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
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
        border = BorderStroke(MediaRoDimensions.border, MaterialTheme.colorScheme.outline),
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
    val sharedIconModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                rememberSharedContentState("platform-icon-${entry.platform.name}"),
                animatedVisibilityScope,
            )
        }
    } else {
        Modifier
    }
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MediaRoDimensions.platformItemMinHeight)
            .mediaRoPressShadow(
                interactionSource = interactionSource,
                reducedMotion = reducedMotion,
                shadowColor = MaterialTheme.colorScheme.outline,
                cornerRadius = MediaRoDimensions.smallCorner,
                shadowOffset = MediaRoDimensions.pressShadowOffset,
            )
            .testTag("platform-card-${entry.platform.name}"),
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(MediaRoDimensions.border, MaterialTheme.colorScheme.outline),
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = MediaRoSpacing.md,
                    vertical = MediaRoSpacing.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(urlPlatformIconRes(entry.platform)),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(MediaRoSpacing.lg)
                    .then(sharedIconModifier),
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.md))
            Text(
                text = stringResource(urlPlatformLabelRes(entry.platform))
                    .uppercase(Locale.ROOT),
                style = MediaRoItemTitleCaps,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
