package id.my.mediaro.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val MediaRoPine = Color(0xFF0E5A4C)
val MediaRoPineLight = Color(0xFF7CD7BF)
val MediaRoParchment = Color(0xFFF6F4EF)
val MediaRoInk = Color(0xFF171A17)
val MediaRoNight = Color(0xFF0D110E)

@Immutable
data class MediaRoExtendedColors(
    val accentCyan: Color,
    val accentCyanContainer: Color,
    val onAccentCyanContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroGlow: Color,
    val heroHighlight: Color,
)

val LightExtendedColors = MediaRoExtendedColors(
    accentCyan = Color(0xFF2C5C86),
    accentCyanContainer = Color(0xFFDCE8F5),
    onAccentCyanContainer = Color(0xFF0A2138),
    success = Color(0xFF1E6B47),
    successContainer = Color(0xFFD6EFDF),
    onSuccessContainer = Color(0xFF06351D),
    warning = Color(0xFF7A5A00),
    warningContainer = Color(0xFFFBEBC4),
    onWarningContainer = Color(0xFF2A1E00),
    info = Color(0xFF2C5C86),
    infoContainer = Color(0xFFDCE8F5),
    onInfoContainer = Color(0xFF0A2138),
    heroStart = Color(0xFFEAE6DE),
    heroEnd = Color(0xFFEAE6DE),
    heroGlow = Color(0xFF1E6B47),
    heroHighlight = Color(0xFF7A5A00),
)

val DarkExtendedColors = MediaRoExtendedColors(
    accentCyan = Color(0xFF9FC5F0),
    accentCyanContainer = Color(0xFF16324C),
    onAccentCyanContainer = Color(0xFFD9E7FA),
    success = Color(0xFF7FD9A9),
    successContainer = Color(0xFF123A26),
    onSuccessContainer = Color(0xFFC9F4D9),
    warning = Color(0xFFE9C46A),
    warningContainer = Color(0xFF3E2F06),
    onWarningContainer = Color(0xFFFFE8B8),
    info = Color(0xFF9FC5F0),
    infoContainer = Color(0xFF16324C),
    onInfoContainer = Color(0xFFD9E7FA),
    heroStart = Color(0xFF222A24),
    heroEnd = Color(0xFF222A24),
    heroGlow = Color(0xFF7FD9A9),
    heroHighlight = Color(0xFFE9C46A),
)

val LocalMediaRoExtendedColors = staticCompositionLocalOf { LightExtendedColors }
