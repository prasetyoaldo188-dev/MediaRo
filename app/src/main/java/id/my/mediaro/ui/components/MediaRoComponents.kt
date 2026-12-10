package id.my.mediaro.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import id.my.mediaro.R
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.ui.navigation.MediaRoDestination
import id.my.mediaro.ui.theme.LocalMediaRoExtendedColors
import id.my.mediaro.ui.theme.MediaRoDimensions
import id.my.mediaro.ui.theme.MediaRoSpacing

@Composable
fun MediaRoBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
) {
    val container = MaterialTheme.colorScheme.primary
    val content = MaterialTheme.colorScheme.onPrimary
    Surface(
        modifier = modifier.size(size),
        shape = MaterialTheme.shapes.medium,
        color = container,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_mediaro_mark),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun MediaRoBottomBar(
    selected: MediaRoDestination,
    onSelect: (MediaRoDestination) -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
) {
    val destinations = MediaRoDestination.entries
    val selectedIndex = destinations.indexOf(selected).coerceAtLeast(0)
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(MediaRoDimensions.border, MaterialTheme.colorScheme.outline),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            val itemWidth = maxWidth / destinations.size.toFloat()
            val indicatorX by animateDpAsState(
                targetValue = itemWidth * selectedIndex +
                    (itemWidth - MediaRoDimensions.navIndicatorWidth) / 2f,
                animationSpec = if (reducedMotion) {
                    snap()
                } else {
                    spring(
                        dampingRatio = 0.78f,
                        stiffness = 420f,
                    )
                },
                label = "nav-indicator",
            )
            Box(
                modifier = Modifier
                    .offset(
                        x = indicatorX,
                        y = MediaRoDimensions.navIndicatorTop,
                    )
                    .size(
                        width = MediaRoDimensions.navIndicatorWidth,
                        height = MediaRoDimensions.navIndicatorHeight,
                    )
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                    ),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                destinations.forEach { destination ->
                    val isSelected = selected == destination
                    val iconColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "nav-icon-color",
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "nav-label-color",
                    )
                    val labelWeight by animateIntAsState(
                        targetValue = if (isSelected) 700 else 500,
                        animationSpec = tween(durationMillis = 180),
                        label = "nav-label-weight",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.08f else 1f,
                        animationSpec = if (reducedMotion) {
                            snap()
                        } else {
                            spring(
                                dampingRatio = 0.55f,
                                stiffness = 640f,
                            )
                        },
                        label = "nav-icon-scale",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = MediaRoDimensions.navItemMinHeight)
                            .selectable(
                                selected = isSelected,
                                onClick = {
                                    if (!isSelected) {
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelect(destination)
                                },
                                role = Role.Tab,
                            )
                            .padding(
                                horizontal = MediaRoSpacing.xxs,
                                vertical = MediaRoSpacing.xs,
                            )
                            .testTag("nav-${destination.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top,
                    ) {
                        Icon(
                            painter = painterResource(destination.iconRes),
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier
                                .size(MediaRoDimensions.navIconSize)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )
                        Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
                        Text(
                            text = stringResource(destination.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight(labelWeight),
                            ),
                            color = labelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MediaRoScreen(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = MediaRoSpacing.contentMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = MediaRoSpacing.screenHorizontal,
                    vertical = MediaRoSpacing.screenVertical,
                ),
            content = content,
        )
    }
}

@Composable
fun MediaRoHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            trailing()
        }
    }
}

@Composable
fun MediaRoSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            if (description != null) {
                Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            trailing()
        }
    }
}

@Composable
fun MediaRoNotice(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    tone: MediaRoStatusTone = MediaRoStatusTone.NEUTRAL,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val container = tone.containerColor()
    val content = tone.contentColor()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(MediaRoSpacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            MediaRoIconTile(
                iconRes = iconRes,
                containerColor = content.copy(alpha = 0.12f),
                contentColor = content,
                size = 40.dp,
                iconSize = 20.dp,
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                )
                Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.82f),
                )
                if (actionLabel != null && onAction != null) {
                    Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
                    TextButton(
                        onClick = onAction,
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = MediaRoSpacing.xs),
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = content,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MediaRoIconTile(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    shape: Shape = MaterialTheme.shapes.small,
    border: BorderStroke? = null,
) {
    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = containerColor,
        border = border,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun MediaRoMediaThumbnail(
    uri: String?,
    mediaType: MediaType,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    shape: Shape = MaterialTheme.shapes.small,
) {
    val context = LocalContext.current
    val fallbackIcon = when (mediaType) {
        MediaType.VIDEO -> R.drawable.ic_video
        MediaType.AUDIO -> R.drawable.ic_audio
        MediaType.IMAGE -> R.drawable.ic_image
        else -> R.drawable.ic_folder
    }
    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        if (uri.isNullOrBlank() || mediaType == MediaType.AUDIO) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(fallbackIcon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(uri)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = painterResource(fallbackIcon),
                error = painterResource(fallbackIcon),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

enum class MediaRoStatusTone {
    NEUTRAL,
    PRIMARY,
    SUCCESS,
    WARNING,
    ERROR,
    INFO,
}

@Composable
fun MediaRoStatusTone.containerColor(): Color = when (this) {
    MediaRoStatusTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh
    MediaRoStatusTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
    MediaRoStatusTone.SUCCESS -> LocalMediaRoExtendedColors.current.successContainer
    MediaRoStatusTone.WARNING -> LocalMediaRoExtendedColors.current.warningContainer
    MediaRoStatusTone.ERROR -> MaterialTheme.colorScheme.errorContainer
    MediaRoStatusTone.INFO -> LocalMediaRoExtendedColors.current.infoContainer
}

@Composable
fun MediaRoStatusTone.contentColor(): Color = when (this) {
    MediaRoStatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    MediaRoStatusTone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
    MediaRoStatusTone.SUCCESS -> LocalMediaRoExtendedColors.current.onSuccessContainer
    MediaRoStatusTone.WARNING -> LocalMediaRoExtendedColors.current.onWarningContainer
    MediaRoStatusTone.ERROR -> MaterialTheme.colorScheme.onErrorContainer
    MediaRoStatusTone.INFO -> LocalMediaRoExtendedColors.current.onInfoContainer
}

@Composable
fun MediaRoStatusTag(
    text: String,
    modifier: Modifier = Modifier,
    tone: MediaRoStatusTone = MediaRoStatusTone.PRIMARY,
) {
    val container = tone.containerColor()
    val content = tone.contentColor()
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MediaRoSpacing.xs, vertical = MediaRoSpacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(content.copy(alpha = 0.85f), CircleShape),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = content,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun MediaRoFilterRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(MediaRoSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun <T> MediaRoCategoryFilterRow(
    items: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
) {
    MediaRoFilterRow(modifier = modifier) {
        items.forEach { item ->
            MediaRoFilterChip(
                selected = item == selected,
                label = label(item),
                onClick = { onSelect(item) },
            )
        }
    }
}

@Composable
fun MediaRoFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(durationMillis = 180),
        label = "chip-container",
    )
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.RadioButton,
                )
                .heightIn(min = 48.dp)
                .padding(horizontal = MediaRoSpacing.md, vertical = MediaRoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun MediaRoEmptyState(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = MediaRoSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.size(56.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.md))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
        MediaRoPrimaryButton(
            text = actionLabel,
            onClick = onAction,
            modifier = Modifier.widthIn(max = 280.dp),
        )
        if (secondaryActionLabel != null && onSecondaryAction != null) {
            Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
            TextButton(onClick = onSecondaryAction) {
                Text(secondaryActionLabel)
            }
        }
    }
}

@Composable
fun MediaRoPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes iconRes: Int? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}
