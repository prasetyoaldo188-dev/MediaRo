package id.my.mediaro.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import id.my.mediaro.domain.model.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = MediaRoViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E3FF),
    onPrimaryContainer = Color(0xFF231A52),
    secondary = Color(0xFF3A2E7E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5DEFF),
    onSecondaryContainer = MediaRoDeepIndigo,
    tertiary = Color(0xFFB23A2A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0D9),
    onTertiaryContainer = Color(0xFF3D0D06),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410E0B),
    background = MediaRoWarmWhite,
    onBackground = Color(0xFF15122A),
    surface = MediaRoWarmWhite,
    onSurface = Color(0xFF15122A),
    surfaceVariant = Color(0xFFE8E2F4),
    onSurfaceVariant = Color(0xFF4B4560),
    outline = Color(0xFF776F8C),
    outlineVariant = Color(0xFFDCD5EA),
    scrim = Color.Black,
    inverseSurface = Color(0xFF2E2946),
    inverseOnSurface = Color(0xFFF3EFFB),
    inversePrimary = Color(0xFFC8BEFF),
    surfaceDim = Color(0xFFDED9EC),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF4F1FC),
    surfaceContainerHigh = Color(0xFFEDE8FA),
    surfaceContainerHighest = Color(0xFFE5DFF3),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFC9BEFF),
    onPrimary = Color(0xFF2E1F73),
    primaryContainer = Color(0xFF4B35C0),
    onPrimaryContainer = Color(0xFFE9E3FF),
    secondary = Color(0xFFCFC6FF),
    onSecondary = Color(0xFF2A2158),
    secondaryContainer = Color(0xFF3B2F7E),
    onSecondaryContainer = Color(0xFFE6E0FF),
    tertiary = Color(0xFFFFB4A3),
    onTertiary = Color(0xFF5B1507),
    tertiaryContainer = Color(0xFF7E2918),
    onTertiaryContainer = Color(0xFFFFDAD2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = MediaRoMidnight,
    onBackground = Color(0xFFECE7FA),
    surface = MediaRoMidnight,
    onSurface = Color(0xFFECE7FA),
    surfaceVariant = Color(0xFF2A2444),
    onSurfaceVariant = Color(0xFFC9C3DD),
    outline = Color(0xFF958EAF),
    outlineVariant = Color(0xFF3C3658),
    scrim = Color.Black,
    inverseSurface = Color(0xFFECE7FA),
    inverseOnSurface = Color(0xFF2E2946),
    inversePrimary = MediaRoViolet,
    surfaceDim = MediaRoMidnight,
    surfaceBright = Color(0xFF39344F),
    surfaceContainerLowest = Color(0xFF0B0C1D),
    surfaceContainerLow = Color(0xFF171630),
    surfaceContainer = Color(0xFF1C1A38),
    surfaceContainerHigh = Color(0xFF252143),
    surfaceContainerHighest = Color(0xFF2E2A4E),
)

@Composable
fun MediaRoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            view.post {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalMediaRoExtendedColors provides if (darkTheme) {
            DarkExtendedColors
        } else {
            LightExtendedColors
        },
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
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
