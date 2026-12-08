package id.my.mediaro.ui.screens.home

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.ui.text.style.TextOverflow
import id.my.mediaro.R
import id.my.mediaro.domain.model.NetworkState
import id.my.mediaro.domain.model.NetworkStatus
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.ui.components.MediaRoConnectivityStatus
import id.my.mediaro.ui.components.MediaRoTopBar
import id.my.mediaro.ui.components.mediaRoPressScale
import id.my.mediaro.ui.components.rememberMediaRoReducedMotion
import id.my.mediaro.ui.components.urlPlatformIconRes
import id.my.mediaro.ui.components.urlPlatformLabelRes
import id.my.mediaro.ui.theme.MediaRoSpacing

private data class PlatformEntry(
    val platform: UrlPlatform,
)

private val platformEntries = listOf(
    PlatformEntry(UrlPlatform.TIKTOK),
    PlatformEntry(UrlPlatform.INSTAGRAM),
    PlatformEntry(UrlPlatform.YOUTUBE),
    PlatformEntry(UrlPlatform.X),
    PlatformEntry(UrlPlatform.REDDIT),
    PlatformEntry(UrlPlatform.FACEBOOK),
    PlatformEntry(UrlPlatform.PINTEREST),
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
        MediaRoTopBar(title = stringResource(R.string.app_name))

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
            columns = GridCells.Fixed(2),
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
            items(platformEntries, key = { it.platform.name }) { entry ->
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
private fun OfflineNotice(
    status: NetworkStatus,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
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
            .aspectRatio(1f)
            .mediaRoPressScale(interactionSource, reducedMotion)
            .testTag("platform-card-${entry.platform.name}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        interactionSource = interactionSource,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(MediaRoSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(urlPlatformIconRes(entry.platform)),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(MediaRoSpacing.xxl)
                    .then(sharedIconModifier),
            )
            Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
            Text(
                text = stringResource(urlPlatformLabelRes(entry.platform)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
