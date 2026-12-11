package id.my.mediaro.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.provider.Settings
import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import id.my.mediaro.R
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private enum class GestureSide {
    BRIGHTNESS,
    VOLUME,
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    controller: MediaController,
    isInPip: Boolean,
    onClose: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    var isPlaying by remember { mutableStateOf(controller.isPlaying) }
    var isBuffering by remember {
        mutableStateOf(controller.playbackState == Player.STATE_BUFFERING)
    }
    var durationMs by remember { mutableLongStateOf(controller.duration.coerceAtLeast(0L)) }
    var positionMs by remember { mutableLongStateOf(controller.currentPosition.coerceAtLeast(0L)) }
    var playerError by remember { mutableStateOf<PlaybackException?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var sliderPosition by remember { mutableStateOf<Float?>(null) }

    var gestureVisible by remember { mutableStateOf(false) }
    var gestureSide by remember { mutableStateOf(GestureSide.BRIGHTNESS) }
    var gestureValue by remember { mutableFloatStateOf(0f) }

    val title = controller.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                durationMs = controller.duration.coerceAtLeast(0L)
                if (state == Player.STATE_READY) playerError = null
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = error
            }
        }
        controller.addListener(listener)
        onDispose { controller.removeListener(listener) }
    }

    DisposableEffect(activity) {
        val originalBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
        onDispose {
            activity?.let { act ->
                val params = act.window.attributes
                params.screenBrightness = originalBrightness
                act.window.attributes = params
            }
        }
    }

    LaunchedEffect(controller, isPlaying) {
        while (true) {
            positionMs = controller.currentPosition.coerceAtLeast(0L)
            durationMs = controller.duration.coerceAtLeast(0L)
            delay(if (isPlaying) 500L else 1_000L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isInPip) {
        if (controlsVisible && isPlaying && !isInPip) {
            delay(CONTROLS_HIDE_DELAY_MILLIS)
            controlsVisible = false
        }
    }

    val currentActivity by rememberUpdatedState(activity)
    val currentAudioManager by rememberUpdatedState(audioManager)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { playerView -> playerView.player = controller },
            onRelease = { playerView -> playerView.player = null },
        )

        if (!isInPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(controller) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                val side = if (offset.x < size.width / 2f) {
                                    GestureSide.BRIGHTNESS
                                } else {
                                    GestureSide.VOLUME
                                }
                                gestureSide = side
                                gestureValue = when (side) {
                                    GestureSide.BRIGHTNESS -> currentActivity
                                        ?.currentScreenBrightness()
                                        ?: context.readSystemBrightness()

                                    GestureSide.VOLUME -> currentAudioManager
                                        ?.volumeFraction()
                                        ?: 0f
                                }
                                gestureVisible = true
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                val height = size.height.coerceAtLeast(1).toFloat()
                                val delta = -dragAmount / (height * GESTURE_SENSITIVITY_FACTOR)
                                when (gestureSide) {
                                    GestureSide.BRIGHTNESS -> {
                                        val next = (gestureValue + delta).coerceIn(
                                            MIN_BRIGHTNESS,
                                            1f,
                                        )
                                        gestureValue = next
                                        currentActivity?.setScreenBrightness(next)
                                    }

                                    GestureSide.VOLUME -> {
                                        val manager = currentAudioManager
                                        if (manager != null) {
                                            val next = (gestureValue + delta).coerceIn(0f, 1f)
                                            gestureValue = next
                                            manager.setVolumeFraction(next)
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                gestureVisible = false
                            },
                            onDragCancel = {
                                gestureVisible = false
                            },
                        )
                    }
                    .pointerInput(controller) {
                        detectTapGestures(
                            onTap = { controlsVisible = !controlsVisible },
                            onDoubleTap = { offset ->
                                val leftSide = offset.x < size.width / 2f
                                val delta = if (leftSide) -DOUBLE_TAP_SEEK_MILLIS else DOUBLE_TAP_SEEK_MILLIS
                                val target = (controller.currentPosition + delta)
                                    .coerceIn(0L, controller.duration.coerceAtLeast(0L))
                                controller.seekTo(target)
                                positionMs = target
                                controlsVisible = true
                            },
                        )
                    },
            )
        }

        if (isBuffering && playerError == null) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
            )
        }

        playerError?.let { error ->
            if (!isInPip) {
                PlayerErrorPanel(
                    message = error.message,
                    onRetry = {
                        playerError = null
                        controller.prepare()
                        controller.play()
                    },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        AnimatedVisibility(
            visible = gestureVisible && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            GestureIndicator(
                side = gestureSide,
                value = gestureValue,
            )
        }

        AnimatedVisibility(
            visible = controlsVisible && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                            ),
                        ),
                )

                PlayerTopBar(
                    title = title ?: stringResource(R.string.app_name),
                    onClose = onClose,
                    onEnterPip = onEnterPip,
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerCircleButton(
                        iconRes = R.drawable.ic_replay_10,
                        contentDescription = stringResource(R.string.player_rewind),
                        size = 52.dp,
                        iconSize = 26.dp,
                        onClick = {
                            val target = (controller.currentPosition - SEEK_STEP_MILLIS)
                                .coerceAtLeast(0L)
                            controller.seekTo(target)
                            positionMs = target
                        },
                    )
                    PlayerCircleButton(
                        iconRes = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.player_pause else R.string.player_play,
                        ),
                        size = 72.dp,
                        iconSize = 38.dp,
                        filled = true,
                        onClick = {
                            if (controller.isPlaying) controller.pause() else controller.play()
                        },
                    )
                    PlayerCircleButton(
                        iconRes = R.drawable.ic_forward_10,
                        contentDescription = stringResource(R.string.player_forward),
                        size = 52.dp,
                        iconSize = 26.dp,
                        onClick = {
                            val target = (controller.currentPosition + SEEK_STEP_MILLIS)
                                .coerceAtMost(controller.duration.coerceAtLeast(0L))
                            controller.seekTo(target)
                            positionMs = target
                        },
                    )
                }

                PlayerBottomBar(
                    positionMs = sliderPosition
                        ?.let { (it * durationMs).toLong() }
                        ?: positionMs,
                    durationMs = durationMs,
                    sliderValue = sliderPosition
                        ?: if (durationMs > 0L) {
                            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        },
                    onSliderChange = { sliderPosition = it },
                    onSliderChangeFinished = {
                        val fraction = sliderPosition
                        if (fraction != null && durationMs > 0L) {
                            val target = (fraction * durationMs).toLong()
                            controller.seekTo(target)
                            positionMs = target
                        }
                        sliderPosition = null
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun PlayerTopBar(
    title: String,
    onClose: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.player_close),
                tint = Color.White,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onEnterPip, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_picture_in_picture),
                contentDescription = stringResource(R.string.player_pip),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun PlayerCircleButton(
    iconRes: Int,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = if (filled) 0.55f else 0.4f)),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun PlayerBottomBar(
    positionMs: Long,
    durationMs: Long,
    sliderValue: Float,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Slider(
            value = sliderValue,
            onValueChange = onSliderChange,
            onValueChangeFinished = onSliderChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.32f),
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatPlaybackTime(positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.86f),
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = formatPlaybackTime(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.86f),
            )
        }
    }
}

@Composable
private fun GestureIndicator(
    side: GestureSide,
    value: Float,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.72f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(
                    if (side == GestureSide.BRIGHTNESS) {
                        R.drawable.ic_brightness
                    } else {
                        R.drawable.ic_volume
                    },
                ),
                contentDescription = stringResource(
                    if (side == GestureSide.BRIGHTNESS) {
                        R.string.player_brightness
                    } else {
                        R.string.player_volume
                    },
                ),
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { value.coerceIn(0f, 1f) },
                modifier = Modifier
                    .width(120.dp)
                    .height(6.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.28f),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${(value.coerceIn(0f, 1f) * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun PlayerErrorPanel(
    message: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(24.dp),
        shape = RoundedCornerShape(20.dp),
        color = Color.Black.copy(alpha = 0.82f),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.player_error_title),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.player_error_body),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
            )
            if (!message.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.56f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                onClick = onRetry,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary,
            ) {
                Text(
                    text = stringResource(R.string.player_retry),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

private fun formatPlaybackTime(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L) / 1_000L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Activity.currentScreenBrightness(): Float {
    val override = window.attributes.screenBrightness
    return if (override >= 0f) override else readSystemBrightness()
}

private fun Activity.setScreenBrightness(value: Float) {
    val params = window.attributes
    params.screenBrightness = value.coerceIn(MIN_BRIGHTNESS, 1f)
    window.attributes = params
}

private fun Context.readSystemBrightness(): Float = runCatching {
    Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS)
}.getOrDefault(128) / 255f

private fun AudioManager.volumeFraction(): Float {
    val max = getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (max <= 0) return 0f
    return getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()
}

private fun AudioManager.setVolumeFraction(value: Float) {
    val max = getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (max <= 0) return
    val target = (value.coerceIn(0f, 1f) * max).roundToInt()
    if (target != getStreamVolume(AudioManager.STREAM_MUSIC)) {
        setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }
}

private const val CONTROLS_HIDE_DELAY_MILLIS = 3_500L
private const val GESTURE_SENSITIVITY_FACTOR = 0.9f
private const val DOUBLE_TAP_SEEK_MILLIS = 5_000L
private const val SEEK_STEP_MILLIS = 10_000L
private const val MIN_BRIGHTNESS = 0.02f
