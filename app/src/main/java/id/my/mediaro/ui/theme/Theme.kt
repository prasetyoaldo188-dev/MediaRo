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
    primary = MediaRoOrange,
    onPrimary = Color.White,
    primaryContainer = MediaRoOrangeSoft,
    onPrimaryContainer = Color(0xFF7A2E00),
    secondary = MediaRoNavy,
    onSecondary = Color.White,
    secondaryContainer = MediaRoCreamHigh,
    onSecondaryContainer = MediaRoNavy,
    tertiary = MediaRoOrangeDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEDD5),
    onTertiaryContainer = Color(0xFF7C2D12),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF450A0A),
    background = MediaRoCream,
    onBackground = MediaRoNavy,
    surface = MediaRoGlass,
    onSurface = MediaRoNavy,
    surfaceVariant = MediaRoCreamHigh,
    onSurfaceVariant = MediaRoInkSoft,
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    scrim = Color.Black,
    inverseSurface = MediaRoNavy,
    inverseOnSurface = Color(0xFFF8FAFC),
    inversePrimary = Color(0xFFFFB380),
    surfaceDim = Color(0xFFE2E8F0),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xE6FFFFFF),
    surfaceContainer = MediaRoGlass,
    surfaceContainerHigh = Color(0xE6FFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF8A3D),
    onPrimary = Color(0xFF2A1200),
    primaryContainer = Color(0xFF4A2403),
    onPrimaryContainer = Color(0xFFFFDBC2),
    secondary = Color(0xFFCBD5E1),
    onSecondary = MediaRoNavy,
    secondaryContainer = MediaRoNavyRaised,
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFFFDBA74),
    onTertiary = Color(0xFF2A1200),
    tertiaryContainer = Color(0xFF7C2D12),
    onTertiaryContainer = Color(0xFFFFEDD5),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    background = MediaRoNavy,
    onBackground = MediaRoDarkText,
    surface = MediaRoGlassDark,
    onSurface = MediaRoDarkText,
    surfaceVariant = MediaRoNavyRaised,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF334155),
    scrim = Color.Black,
    inverseSurface = MediaRoDarkText,
    inverseOnSurface = MediaRoNavy,
    inversePrimary = MediaRoOrange,
    surfaceDim = Color(0xFF0B1220),
    surfaceBright = MediaRoNavyRaised,
    surfaceContainerLowest = Color(0xFF0B1220),
    surfaceContainerLow = Color(0xCC1E293B),
    surfaceContainer = MediaRoGlassDark,
    surfaceContainerHigh = Color(0xE61E293B),
    surfaceContainerHighest = Color(0xFF273449),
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
