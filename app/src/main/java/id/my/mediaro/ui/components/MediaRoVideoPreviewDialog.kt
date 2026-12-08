@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package id.my.mediaro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import id.my.mediaro.R
import id.my.mediaro.ui.theme.MediaRoMediaScrim
import id.my.mediaro.ui.theme.MediaRoOnMediaScrim
import id.my.mediaro.ui.theme.MediaRoPineLight
import id.my.mediaro.ui.theme.MediaRoSpacing
import kotlinx.coroutines.delay

@Composable
fun MediaRoVideoPreviewDialog(
    mediaUrl: String,
    title: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var previewEnded by remember(mediaUrl) { mutableStateOf(false) }
    var isBuffering by remember(mediaUrl) { mutableStateOf(true) }
    var hasError by remember(mediaUrl) { mutableStateOf(false) }

    val player = remember(mediaUrl) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .build()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                hasError = true
                isBuffering = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        player.setMediaItem(MediaItem.fromUri(mediaUrl))
        player.prepare()
        player.playWhenReady = true
        delay(PREVIEW_DURATION_MILLIS)
        player.pause()
        previewEnded = true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(MediaRoSpacing.md),
            shape = MaterialTheme.shapes.extraLarge,
            color = MediaRoMediaScrim,
            contentColor = MediaRoOnMediaScrim,
            shadowElevation = 24.dp,
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MediaRoMediaScrim),
                ) {
                    AndroidView(
                        factory = { viewContext ->
                            PlayerView(viewContext).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShutterBackgroundColor(MediaRoMediaScrim.toArgb())
                                this.player = player
                            }
                        },
                        update = { view -> view.player = player },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(MediaRoMediaScrim),
                    )

                    if (isBuffering && !hasError) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(36.dp),
                            color = MediaRoOnMediaScrim,
                            strokeWidth = 3.dp,
                        )
                    }

                    if (hasError) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(MediaRoSpacing.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(MediaRoSpacing.xs),
                        ) {
                            Text(
                                text = stringResource(R.string.home_preview_error),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MediaRoOnMediaScrim,
                            )
                            Text(
                                text = stringResource(R.string.home_preview_error_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MediaRoOnMediaScrim.copy(alpha = 0.72f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(MediaRoSpacing.xs),
                        shape = CircleShape,
                        color = MediaRoMediaScrim.copy(alpha = 0.52f),
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.home_preview_close),
                                tint = MediaRoOnMediaScrim,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, MediaRoMediaScrim.copy(alpha = 0.78f)),
                                ),
                            )
                            .padding(
                                start = MediaRoSpacing.md,
                                end = MediaRoSpacing.md,
                                top = MediaRoSpacing.xxl,
                                bottom = MediaRoSpacing.sm,
                            ),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MediaRoOnMediaScrim,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = MediaRoSpacing.md,
                            vertical = MediaRoSpacing.sm,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (previewEnded) {
                            stringResource(R.string.home_preview_ended)
                        } else {
                            stringResource(R.string.home_preview_hint)
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MediaRoOnMediaScrim.copy(alpha = 0.78f),
                    )
                    Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
                    Text(
                        text = stringResource(R.string.home_preview_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MediaRoPineLight,
                    )
                }
            }
        }
    }
}

private const val PREVIEW_DURATION_MILLIS = 5_000L
