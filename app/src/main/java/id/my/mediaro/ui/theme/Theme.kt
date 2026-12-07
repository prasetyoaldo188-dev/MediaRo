package id.my.mediaro.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.ThemePalette

private val LightColors = lightColorScheme(
    primary = MediaRoPine,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE8DF),
    onPrimaryContainer = Color(0xFF06352C),
    secondary = Color(0xFF4E625B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDAE6E0),
    onSecondaryContainer = Color(0xFF0B1F19),
    tertiary = Color(0xFF4E625B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDAE6E0),
    onTertiaryContainer = Color(0xFF0B1F19),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = MediaRoParchment,
    onBackground = MediaRoInk,
    surface = Color(0xFFFCFBF7),
    onSurface = MediaRoInk,
    surfaceVariant = Color(0xFFEAE6DE),
    onSurfaceVariant = Color(0xFF4A5550),
    outline = Color(0xFF6C7670),
    outlineVariant = Color(0xFFD8D3C8),
    scrim = Color.Black,
    inverseSurface = Color(0xFF2F3531),
    inverseOnSurface = Color(0xFFEFF1EC),
    inversePrimary = MediaRoPineLight,
    surfaceDim = Color(0xFFE2DDD3),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAF8F3),
    surfaceContainer = Color(0xFFF2EFE9),
    surfaceContainerHigh = Color(0xFFEAE6DE),
    surfaceContainerHighest = Color(0xFFE2DDD3),
)

private val DarkColors = darkColorScheme(
    primary = MediaRoPineLight,
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF164C40),
    onPrimaryContainer = Color(0xFFC6EFE4),
    secondary = Color(0xFFB3C7BF),
    onSecondary = Color(0xFF1D332B),
    secondaryContainer = Color(0xFF2F443C),
    onSecondaryContainer = Color(0xFFCFE3DA),
    tertiary = Color(0xFFB3C7BF),
    onTertiary = Color(0xFF1D332B),
    tertiaryContainer = Color(0xFF2F443C),
    onTertiaryContainer = Color(0xFFCFE3DA),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF6B1B17),
    onErrorContainer = Color(0xFFFFDAD6),
    background = MediaRoNight,
    onBackground = Color(0xFFE4E7E1),
    surface = Color(0xFF111612),
    onSurface = Color(0xFFE4E7E1),
    surfaceVariant = Color(0xFF2C352E),
    onSurfaceVariant = Color(0xFFB6C1BA),
    outline = Color(0xFF8B958E),
    outlineVariant = Color(0xFF3C463F),
    scrim = Color.Black,
    inverseSurface = Color(0xFFE4E7E1),
    inverseOnSurface = Color(0xFF1D332B),
    inversePrimary = MediaRoPine,
    surfaceDim = MediaRoNight,
    surfaceBright = Color(0xFF2C352E),
    surfaceContainerLowest = Color(0xFF080B09),
    surfaceContainerLow = Color(0xFF151B17),
    surfaceContainer = Color(0xFF1A211C),
    surfaceContainerHigh = Color(0xFF222A24),
    surfaceContainerHighest = Color(0xFF2C352E),
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun MediaRoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themePalette: ThemePalette = ThemePalette.DYNAMIC,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            view.post {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = Color.Transparent.toArgb()
            }
        }
    }

    CompositionLocalProvider(
        LocalMediaRoExtendedColors provides extended,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MediaRoTypography,
            shapes = MediaRoShapes,
            content = content,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
