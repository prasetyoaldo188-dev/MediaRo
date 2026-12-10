package id.my.mediaro.ui.components

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val NAVIGATION_DURATION_MILLIS = 220
private const val NAVIGATION_FADE_OUT_MILLIS = 180
private const val NAVIGATION_SLIDE_DIVISOR = 10
private const val PRESSED_SCALE = 0.97f
private const val PRESS_SPRING_DAMPING = 0.55f
private const val PRESS_SPRING_STIFFNESS = 900f

enum class MediaRoNavigationDirection {
    FORWARD,
    BACK,
}

fun mediaRoNavigationTransform(
    direction: MediaRoNavigationDirection,
    reducedMotion: Boolean,
): ContentTransform {
    if (reducedMotion) {
        return EnterTransition.None togetherWith ExitTransition.None
    }
    val sign = if (direction == MediaRoNavigationDirection.FORWARD) 1 else -1
    val enter = fadeIn(tween(NAVIGATION_DURATION_MILLIS)) +
        slideInHorizontally(tween(NAVIGATION_DURATION_MILLIS)) { width ->
            width / NAVIGATION_SLIDE_DIVISOR * sign
        }
    val exit = fadeOut(tween(NAVIGATION_FADE_OUT_MILLIS)) +
        slideOutHorizontally(tween(NAVIGATION_DURATION_MILLIS)) { width ->
            -width / NAVIGATION_SLIDE_DIVISOR * sign
        }
    return enter togetherWith exit
}

@Composable
fun rememberMediaRoReducedMotion(): Boolean {
    val context = LocalContext.current
    var reducedMotion by remember { mutableStateOf(readReducedMotion(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reducedMotion = readReducedMotion(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }
    return reducedMotion
}

@Composable
fun Modifier.mediaRoPressScale(
    interactionSource: MutableInteractionSource,
    reducedMotion: Boolean,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = PRESS_SPRING_DAMPING,
                stiffness = PRESS_SPRING_STIFFNESS,
            )
        },
        label = "press-scale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun Modifier.mediaRoPressShadow(
    interactionSource: MutableInteractionSource,
    reducedMotion: Boolean,
    shadowColor: Color,
    cornerRadius: Dp,
    shadowOffset: Dp,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val progress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.72f,
                stiffness = 720f,
            )
        },
        label = "press-shadow",
    )
    return drawBehind {
        if (progress > 0f) {
            val offsetPx = shadowOffset.toPx()
            drawRoundRect(
                color = shadowColor.copy(alpha = progress),
                topLeft = Offset(offsetPx, offsetPx),
                size = size,
                cornerRadius = CornerRadius(cornerRadius.toPx()),
            )
        }
    }.graphicsLayer {
        val shift = shadowOffset.toPx() * progress * 0.35f
        translationX = -shift
        translationY = -shift
    }
}

private fun readReducedMotion(context: Context): Boolean {
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    return scale == 0f
}

@Composable
fun MediaRoShimmer(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmer-alpha",
    )
    Box(
        modifier = modifier
            .alpha(alpha)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
fun MediaRoShimmerLine(
    width: Dp,
    height: Dp = 12.dp,
    modifier: Modifier = Modifier,
) {
    MediaRoShimmer(
        modifier = modifier.size(width = width, height = height),
        shape = RoundedCornerShape(height / 2),
    )
}

@Composable
fun MediaRoLoadingGlyph(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val transition = rememberInfiniteTransition(label = "loading-ring")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_050, easing = LinearEasing),
        ),
        label = "loading-angle",
    )
    Canvas(modifier = modifier.size(22.dp)) {
        val stroke = size.minDimension * 0.16f
        drawArc(
            color = color.copy(alpha = 0.22f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = stroke),
        )
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}
