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

private val LightColors = lightColorScheme(
    primary = MediaRoInk,
    onPrimary = MediaRoCream,
    primaryContainer = MediaRoCreamHigh,
    onPrimaryContainer = MediaRoInk,
    secondary = MediaRoInkSoft,
    onSecondary = MediaRoCream,
    secondaryContainer = Color(0xFFEADCC6),
    onSecondaryContainer = MediaRoInk,
    tertiary = MediaRoInkSoft,
    onTertiary = MediaRoCream,
    tertiaryContainer = Color(0xFFEADCC6),
    onTertiaryContainer = MediaRoInk,
    error = Color(0xFF9E3327),
    onError = MediaRoCream,
    errorContainer = Color(0xFFF3D3CB),
    onErrorContainer = Color(0xFF3B0B06),
    background = MediaRoCream,
    onBackground = MediaRoInk,
    surface = MediaRoCreamSurface,
    onSurface = MediaRoInk,
    surfaceVariant = MediaRoCreamHigh,
    onSurfaceVariant = MediaRoInkSoft,
    outline = MediaRoInk,
    outlineVariant = Color(0xFFC9B99E),
    scrim = Color.Black,
    inverseSurface = MediaRoInk,
    inverseOnSurface = MediaRoCream,
    inversePrimary = MediaRoCream,
    surfaceDim = Color(0xFFDCCBB1),
    surfaceBright = Color(0xFFFFF9EF),
    surfaceContainerLowest = Color(0xFFFFF9EF),
    surfaceContainerLow = MediaRoCreamRaised,
    surfaceContainer = Color(0xFFF0E5D4),
    surfaceContainerHigh = MediaRoCreamHigh,
    surfaceContainerHighest = Color(0xFFDDCCB2),
)

private val DarkColors = darkColorScheme(
    primary = MediaRoDarkText,
    onPrimary = MediaRoInk,
    primaryContainer = Color(0xFF2A241C),
    onPrimaryContainer = MediaRoDarkText,
    secondary = Color(0xFFCFC2AE),
    onSecondary = MediaRoInk,
    secondaryContainer = Color(0xFF2A241C),
    onSecondaryContainer = Color(0xFFE9DDCB),
    tertiary = Color(0xFFCFC2AE),
    onTertiary = MediaRoInk,
    tertiaryContainer = Color(0xFF2A241C),
    onTertiaryContainer = Color(0xFFE9DDCB),
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF5E0F08),
    errorContainer = Color(0xFF5E1B14),
    onErrorContainer = Color(0xFFFFDAD4),
    background = MediaRoWarmBlack,
    onBackground = MediaRoDarkText,
    surface = Color(0xFF17130E),
    onSurface = MediaRoDarkText,
    surfaceVariant = Color(0xFF2A241C),
    onSurfaceVariant = Color(0xFFCFC2AE),
    outline = MediaRoDarkText,
    outlineVariant = Color(0xFF4A4034),
    scrim = Color.Black,
    inverseSurface = MediaRoDarkText,
    inverseOnSurface = MediaRoInk,
    inversePrimary = MediaRoInk,
    surfaceDim = MediaRoWarmBlack,
    surfaceBright = Color(0xFF2A241C),
    surfaceContainerLowest = Color(0xFF0B0907),
    surfaceContainerLow = Color(0xFF15110C),
    surfaceContainer = Color(0xFF1A1611),
    surfaceContainerHigh = Color(0xFF221D16),
    surfaceContainerHighest = Color(0xFF2A241C),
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
