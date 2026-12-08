package id.my.mediaro.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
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
import id.my.mediaro.ui.components.urlPlatformLabelRes
import id.my.mediaro.ui.theme.MediaRoSpacing

private data class PlatformEntry(
    val platform: UrlPlatform,
    @DrawableRes val iconRes: Int,
)

private val platformEntries = listOf(
    PlatformEntry(UrlPlatform.TIKTOK, R.drawable.ic_tiktok),
    PlatformEntry(UrlPlatform.INSTAGRAM, R.drawable.ic_instagram),
    PlatformEntry(UrlPlatform.YOUTUBE, R.drawable.ic_youtube),
    PlatformEntry(UrlPlatform.X, R.drawable.ic_x),
    PlatformEntry(UrlPlatform.REDDIT, R.drawable.ic_reddit),
    PlatformEntry(UrlPlatform.FACEBOOK, R.drawable.ic_facebook),
    PlatformEntry(UrlPlatform.PINTEREST, R.drawable.ic_pinterest),
)

@Composable
fun PlatformPickerScreen(
    networkStatus: NetworkStatus,
    onSelectPlatform: (UrlPlatform) -> Unit,
    modifier: Modifier = Modifier,
) {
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

@Composable
private fun PlatformCard(
    entry: PlatformEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .testTag("platform-card-${entry.platform.name}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(MediaRoSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(entry.iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(MediaRoSpacing.xxl),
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

@Composable
fun PlatformPlaceholderScreen(
    platform: UrlPlatform,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    Column(modifier = modifier.fillMaxSize()) {
        MediaRoTopBar(
            title = stringResource(urlPlatformLabelRes(platform)),
            onBack = onBack,
        )
    }
}
