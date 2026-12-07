package id.my.mediaro.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.ThemePalette

private val OceanLight = lightColorScheme(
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

private val OceanDark = darkColorScheme(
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

private val MidnightLight = lightColorScheme(
    primary = Color(0xFF3D5AFE),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF00105C),
    secondary = Color(0xFF5B5D72),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E1F9),
    onSecondaryContainer = Color(0xFF181A2C),
    tertiary = Color(0xFF006A6A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF9CF1EF),
    onTertiaryContainer = Color(0xFF002020),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7F8FF),
    onBackground = Color(0xFF191B23),
    surface = Color.White,
    onSurface = Color(0xFF191B23),
    surfaceVariant = Color(0xFFE2E1EC),
    onSurfaceVariant = Color(0xFF45464F),
    outline = Color(0xFF767680),
    outlineVariant = Color(0xFFC6C5D0),
    inversePrimary = Color(0xFFBAC3FF),
    surfaceDim = Color(0xFFD8D9E3),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F3FC),
    surfaceContainer = Color(0xFFEDEDF7),
    surfaceContainerHigh = Color(0xFFE8E7F1),
    surfaceContainerHighest = Color(0xFFE2E2EC),
)

private val MidnightDark = darkColorScheme(
    primary = Color(0xFFBAC3FF),
    onPrimary = Color(0xFF08218A),
    primaryContainer = Color(0xFF293CA0),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFFC4C5DD),
    onSecondary = Color(0xFF2D2F42),
    secondaryContainer = Color(0xFF434659),
    onSecondaryContainer = Color(0xFFE0E1F9),
    tertiary = Color(0xFF80D4D3),
    onTertiary = Color(0xFF003737),
    tertiaryContainer = Color(0xFF005050),
    onTertiaryContainer = Color(0xFF9CF1EF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0B0F1A),
    onBackground = Color(0xFFE3E1EC),
    surface = Color(0xFF0F1320),
    onSurface = Color(0xFFE3E1EC),
    surfaceVariant = Color(0xFF45464F),
    onSurfaceVariant = Color(0xFFC6C5D0),
    outline = Color(0xFF90909A),
    outlineVariant = Color(0xFF3A3B45),
    inversePrimary = Color(0xFF3D5AFE),
    surfaceDim = Color(0xFF0B0F1A),
    surfaceBright = Color(0xFF2A2E3D),
    surfaceContainerLowest = Color(0xFF070A12),
    surfaceContainerLow = Color(0xFF121624),
    surfaceContainer = Color(0xFF171B2A),
    surfaceContainerHigh = Color(0xFF1F2333),
    surfaceContainerHighest = Color(0xFF292D3E),
)

private val SunsetLight = lightColorScheme(
    primary = Color(0xFFC4491B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCF),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Color(0xFF77574A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBCF),
    onSecondaryContainer = Color(0xFF2C150C),
    tertiary = Color(0xFF6C5D2F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF6E1A7),
    onTertiaryContainer = Color(0xFF231B00),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFF8F4),
    onBackground = Color(0xFF221A17),
    surface = Color.White,
    onSurface = Color(0xFF221A17),
    surfaceVariant = Color(0xFFF5DED4),
    onSurfaceVariant = Color(0xFF53433D),
    outline = Color(0xFF85736C),
    outlineVariant = Color(0xFFD8C2B9),
    inversePrimary = Color(0xFFFFB59A),
    surfaceDim = Color(0xFFE8D6CE),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF1EA),
    surfaceContainer = Color(0xFFFCEAE2),
    surfaceContainerHigh = Color(0xFFF6E4DD),
    surfaceContainerHighest = Color(0xFFF0DFD7),
)

private val SunsetDark = darkColorScheme(
    primary = Color(0xFFFFB59A),
    onPrimary = Color(0xFF5C1900),
    primaryContainer = Color(0xFF8A2E08),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFFE7BEAE),
    onSecondary = Color(0xFF442A20),
    secondaryContainer = Color(0xFF5D4034),
    onSecondaryContainer = Color(0xFFFFDBCF),
    tertiary = Color(0xFFD9C58D),
    onTertiary = Color(0xFF3A2F04),
    tertiaryContainer = Color(0xFF534619),
    onTertiaryContainer = Color(0xFFF6E1A7),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A120E),
    onBackground = Color(0xFFF0DFD7),
    surface = Color(0xFF1F1713),
    onSurface = Color(0xFFF0DFD7),
    surfaceVariant = Color(0xFF53433D),
    onSurfaceVariant = Color(0xFFD8C2B9),
    outline = Color(0xFFA08C84),
    outlineVariant = Color(0xFF53433D),
    inversePrimary = Color(0xFFC4491B),
    surfaceDim = Color(0xFF1A120E),
    surfaceBright = Color(0xFF42332C),
    surfaceContainerLowest = Color(0xFF140D0A),
    surfaceContainerLow = Color(0xFF221A16),
    surfaceContainer = Color(0xFF271E1A),
    surfaceContainerHigh = Color(0xFF322823),
    surfaceContainerHighest = Color(0xFF3D332D),
)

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
    val context = LocalContext.current
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val effectivePalette = when {
        themePalette == ThemePalette.DYNAMIC && supportsDynamic -> ThemePalette.DYNAMIC
        themePalette == ThemePalette.DYNAMIC ->
            if (darkTheme) ThemePalette.MIDNIGHT else ThemePalette.OCEAN

        else -> themePalette
    }
    val colorScheme = when {
        effectivePalette == ThemePalette.DYNAMIC &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        effectivePalette == ThemePalette.DYNAMIC ->
            if (darkTheme) MidnightDark else OceanLight

        effectivePalette == ThemePalette.MIDNIGHT ->
            if (darkTheme) MidnightDark else MidnightLight

        effectivePalette == ThemePalette.SUNSET ->
            if (darkTheme) SunsetDark else SunsetLight

        else -> if (darkTheme) OceanDark else OceanLight
    }
    val extended = extendedColorsFor(
        palette = if (effectivePalette == ThemePalette.DYNAMIC) {
            ThemePalette.OCEAN
        } else {
            effectivePalette
        },
        dark = darkTheme,
    )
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

private fun extendedColorsFor(palette: ThemePalette, dark: Boolean): MediaRoExtendedColors {
    val base = if (dark) DarkExtendedColors else LightExtendedColors
    return when (palette) {
        ThemePalette.MIDNIGHT -> base.copy(
            heroStart = if (dark) Color(0xFF080B16) else Color(0xFF101A3A),
            heroMiddle = if (dark) Color(0xFF16204A) else Color(0xFF1D2E66),
            heroEnd = if (dark) Color(0xFF293CA0) else Color(0xFF3D5AFE),
            heroGlow = Color(0xFF8B9CFF),
            heroHighlight = Color(0xFF80D4D3),
        )

        ThemePalette.SUNSET -> base.copy(
            heroStart = if (dark) Color(0xFF2A0F06) else Color(0xFF6B1F05),
            heroMiddle = if (dark) Color(0xFF5C1900) else Color(0xFF9C350D),
            heroEnd = Color(0xFFC4491B),
            heroGlow = Color(0xFFFFB59A),
            heroHighlight = Color(0xFFF6E1A7),
        )

        ThemePalette.OCEAN, ThemePalette.DYNAMIC -> base
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
