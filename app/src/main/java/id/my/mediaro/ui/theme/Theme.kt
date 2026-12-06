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
    primary = MediaRoTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA8F0E9),
    onPrimaryContainer = Color(0xFF00201D),
    secondary = Color(0xFF4A635F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE8E3),
    onSecondaryContainer = Color(0xFF06201D),
    tertiary = Color(0xFF8F4A14),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF2E1500),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = MediaRoPaper,
    onBackground = Color(0xFF171C1E),
    surface = Color.White,
    onSurface = Color(0xFF171C1E),
    surfaceVariant = Color(0xFFDCE4E5),
    onSurfaceVariant = Color(0xFF40484A),
    outline = Color(0xFF70797B),
    outlineVariant = Color(0xFFBFC8C9),
    scrim = Color.Black,
    inverseSurface = Color(0xFF2C3133),
    inverseOnSurface = Color(0xFFEDF1F2),
    inversePrimary = Color(0xFF6FD8CF),
    surfaceDim = Color(0xFFD6DBDD),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFDFD),
    surfaceContainer = Color(0xFFF0F4F5),
    surfaceContainerHigh = Color(0xFFEAF0F1),
    surfaceContainerHighest = Color(0xFFE3E9EA),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF6FD8CF),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF00504A),
    onPrimaryContainer = Color(0xFFA8F0E9),
    secondary = Color(0xFFB4CCC7),
    onSecondary = Color(0xFF1F3531),
    secondaryContainer = Color(0xFF354B47),
    onSecondaryContainer = Color(0xFFCDE8E3),
    tertiary = Color(0xFFFFB77C),
    onTertiary = Color(0xFF4C2600),
    tertiaryContainer = Color(0xFF6D3900),
    onTertiaryContainer = Color(0xFFFFDCC2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = MediaRoGraphite,
    onBackground = Color(0xFFDEE4E5),
    surface = MediaRoGraphite,
    onSurface = Color(0xFFDEE4E5),
    surfaceVariant = Color(0xFF40484A),
    onSurfaceVariant = Color(0xFFBFC8C9),
    outline = Color(0xFF899394),
    outlineVariant = Color(0xFF40484A),
    scrim = Color.Black,
    inverseSurface = Color(0xFFDEE4E5),
    inverseOnSurface = Color(0xFF2C3133),
    inversePrimary = MediaRoTeal,
    surfaceDim = MediaRoGraphite,
    surfaceBright = Color(0xFF353B3C),
    surfaceContainerLowest = Color(0xFF0A0F10),
    surfaceContainerLow = Color(0xFF171C1E),
    surfaceContainer = Color(0xFF1B2122),
    surfaceContainerHigh = Color(0xFF262C2D),
    surfaceContainerHighest = Color(0xFF303638),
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
