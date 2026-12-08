@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package id.my.mediaro.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.ui.graphics.toArgb
import id.my.mediaro.R
import id.my.mediaro.ui.theme.MediaRoMediaScrim
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoOnMediaScrim
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * Full-screen player built on Media3. It deliberately avoids the system chooser so
 * playback stays inside MediaRo and works offline from a MediaStore content URI.
 */
@Composable
fun MediaRoPlayerScreen(
    mediaUri: String,
    mimeType: String?,
    displayName: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val player = remember(mediaUri) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .build()
            .apply {
                val item = MediaItem.Builder()
                    .setUri(Uri.parse(mediaUri))
                    .apply {
                        if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                    }
                    .build()
                setMediaItem(item)
                prepare()
                playWhenReady = true
            }
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var seekHint by remember { mutableStateOf<Int?>(null) }
    var hud by remember { mutableStateOf<String?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var volumeFraction by remember { mutableFloatStateOf(0.5f) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = error.message?.takeIf { it.isNotBlank() }
                    ?: error.errorCodeName
                controlsVisible = true
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(activity) {
        val window = activity?.window
        val original = window?.attributes?.screenBrightness ?: -1f
        onDispose {
            if (window != null) {
                val attributes = window.attributes
                attributes.screenBrightness = original
                window.attributes = attributes
            }
        }
    }

    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.coerceAtLeast(0L)
            delay(500L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    LaunchedEffect(seekHint) {
        if (seekHint != null) {
            delay(650L)
            seekHint = null
        }
    }

    LaunchedEffect(hud) {
        if (hud != null) {
            delay(850L)
            hud = null
        }
    }

    fun seekBy(deltaMs: Long) {
        val target = (player.currentPosition + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(target)
        seekHint = (deltaMs / 1_000L).toInt()
        controlsVisible = true
    }

    fun adjustBrightness(delta: Float) {
        val current = activity?.window?.attributes?.screenBrightness ?: -1f
        val base = if (current < 0f) 0.5f else current
        val next = (base + delta).coerceIn(0.05f, 1f)
        val window = activity?.window ?: return
        val attributes = window.attributes
        attributes.screenBrightness = next
        window.attributes = attributes
        hud = "${(next * 100).toInt()}%"
    }

    fun adjustVolume(delta: Float) {
        val manager = audioManager ?: return
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = (current + (delta * max).toInt()).coerceIn(0, max)
        manager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        volumeFraction = next.toFloat() / max
        hud = "${(volumeFraction * 100).toInt()}%"
    }

    BackHandler(onBack = onClose)

    Box(modifier = Modifier.fillMaxSize().background(MediaRoMediaScrim)) {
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
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (offset.x < size.width / 2f) {
                                seekBy(-5_000L)
                            } else {
                                seekBy(5_000L)
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    var onLeft = true
                    detectVerticalDragGestures(
                        onDragStart = { offset -> onLeft = offset.x < size.width / 2f },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val delta = -dragAmount / size.height
                            if (onLeft) {
                                adjustBrightness(delta)
                            } else {
                                adjustVolume(delta)
                            }
                        },
                    )
                },
        )

        seekHint?.let { seconds ->
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = CircleShape,
                color = MediaRoMediaScrim.copy(alpha = 0.62f),
            ) {
                Text(
                    text = if (seconds >= 0) "+${abs(seconds)}s" else "-${abs(seconds)}s",
                    modifier = Modifier.padding(horizontal = MediaRoSpacing.md, vertical = MediaRoSpacing.sm),
                    style = MaterialTheme.typography.titleMedium,
                    color = MediaRoOnMediaScrim,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        hud?.let { value ->
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = MediaRoSpacing.xxl + MediaRoSpacing.xl),
                shape = MaterialTheme.shapes.large,
                color = MediaRoMediaScrim.copy(alpha = 0.62f),
            ) {
                Text(
                    text = value,
                    modifier = Modifier.padding(horizontal = MediaRoSpacing.md, vertical = MediaRoSpacing.xs),
                    style = MaterialTheme.typography.titleSmall,
                    color = MediaRoOnMediaScrim,
                )
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(MediaRoMediaScrim.copy(alpha = 0.72f), MediaRoMediaScrim.copy(alpha = 0f)),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = MediaRoSpacing.xs, vertical = MediaRoSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.player_close),
                        tint = MediaRoOnMediaScrim,
                    )
                }
                Spacer(modifier = Modifier.width(MediaRoSpacing.xxs))
                Text(
                    text = displayName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = MediaRoOnMediaScrim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(MediaRoMediaScrim.copy(alpha = 0f), MediaRoMediaScrim.copy(alpha = 0.82f)),
                        ),
                    )
                    .padding(horizontal = MediaRoSpacing.sm, vertical = MediaRoSpacing.md),
            ) {
                val safeDuration = durationMs.coerceAtLeast(1L)
                Slider(
                    value = positionMs.toFloat().coerceIn(0f, safeDuration.toFloat()),
                    onValueChange = { value ->
                        positionMs = value.toLong()
                        player.seekTo(positionMs)
                    },
                    valueRange = 0f..safeDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MediaRoOnMediaScrim,
                        activeTrackColor = MediaRoOnMediaScrim,
                        inactiveTrackColor = MediaRoOnMediaScrim.copy(alpha = 0.32f),
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTime(positionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MediaRoOnMediaScrim.copy(alpha = 0.86f),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { seekBy(-10_000L) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_replay_10),
                                contentDescription = stringResource(R.string.player_rewind),
                                tint = MediaRoOnMediaScrim,
                            )
                        }
                        IconButton(
                            onClick = {
                                if (player.isPlaying) player.pause() else player.play()
                                controlsVisible = true
                            },
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                                ),
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.player_pause else R.string.player_play,
                                ),
                                tint = MediaRoOnMediaScrim,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        IconButton(
                            onClick = { seekBy(10_000L) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_forward_10),
                                contentDescription = stringResource(R.string.player_forward),
                                tint = MediaRoOnMediaScrim,
                            )
                        }
                    }
                    Text(
                        text = formatTime(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MediaRoOnMediaScrim.copy(alpha = 0.86f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(R.string.player_gesture_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MediaRoOnMediaScrim.copy(alpha = 0.62f),
                    )
                }
            }
        }

        playerError?.let { message ->
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(MediaRoSpacing.lg),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Column(
                    modifier = Modifier.padding(MediaRoSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.player_error_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(MediaRoSpacing.xs))
                    Text(
                        text = stringResource(R.string.player_error_body),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(modifier = Modifier.height(MediaRoSpacing.xxs))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(MediaRoSpacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.xs)) {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                playerError = null
                                player.prepare()
                                player.play()
                            },
                        ) {
                            Text(stringResource(R.string.player_retry))
                        }
                        androidx.compose.material3.TextButton(onClick = onClose) {
                            Text(stringResource(R.string.player_close))
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L) / 1_000L)
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
