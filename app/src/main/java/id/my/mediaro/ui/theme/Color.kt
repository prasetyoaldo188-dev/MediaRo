package id.my.mediaro.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val MediaRoViolet = Color(0xFF6A4CF5)
val MediaRoVioletBright = Color(0xFF8B74FF)
val MediaRoDeepIndigo = Color(0xFF211A45)
val MediaRoMidnight = Color(0xFF101127)
val MediaRoCyan = Color(0xFF45D9E8)
val MediaRoCoral = Color(0xFFFF806F)
val MediaRoLavender = Color(0xFFEEE9FF)
val MediaRoWarmWhite = Color(0xFFFAF9FF)

@Immutable
data class MediaRoExtendedColors(
    val accentCyan: Color,
    val onAccentCyan: Color,
    val accentCyanContainer: Color,
    val onAccentCyanContainer: Color,
    val accentCoral: Color,
    val onAccentCoral: Color,
    val accentCoralContainer: Color,
    val onAccentCoralContainer: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val heroStart: Color,
    val heroMiddle: Color,
    val heroEnd: Color,
    val heroGlow: Color,
    val heroHighlight: Color,
)

val LightExtendedColors = MediaRoExtendedColors(
    accentCyan = Color(0xFF06727E),
    onAccentCyan = Color(0xFFFFFFFF),
    accentCyanContainer = Color(0xFFC7F5FA),
    onAccentCyanContainer = Color(0xFF00363B),
    accentCoral = Color(0xFFB23A2A),
    onAccentCoral = Color(0xFFFFFFFF),
    accentCoralContainer = Color(0xFFFFE0D9),
    onAccentCoralContainer = Color(0xFF3D0D06),
    success = Color(0xFF0B7A4A),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFC4F3DA),
    onSuccessContainer = Color(0xFF00391F),
    warning = Color(0xFF7A5300),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFE8B8),
    onWarningContainer = Color(0xFF2A1A00),
    info = Color(0xFF1F5FBF),
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFD9E7FF),
    onInfoContainer = Color(0xFF001B3D),
    heroStart = Color(0xFF2A1A5E),
    heroMiddle = Color(0xFF4B33CC),
    heroEnd = Color(0xFF6A4CF5),
    heroGlow = Color(0xFF45D9E8),
    heroHighlight = Color(0xFFFF806F),
)

val DarkExtendedColors = MediaRoExtendedColors(
    accentCyan = Color(0xFF5BE3F0),
    onAccentCyan = Color(0xFF00363B),
    accentCyanContainer = Color(0xFF0B3A40),
    onAccentCyanContainer = Color(0xFFC7F5FA),
    accentCoral = Color(0xFFFFB4A3),
    onAccentCoral = Color(0xFF5B1507),
    accentCoralContainer = Color(0xFF4A1A12),
    onAccentCoralContainer = Color(0xFFFFDAD2),
    success = Color(0xFF67E0A3),
    onSuccess = Color(0xFF00391F),
    successContainer = Color(0xFF0E3A28),
    onSuccessContainer = Color(0xFFC4F3DA),
    warning = Color(0xFFFFC65C),
    onWarning = Color(0xFF2A1A00),
    warningContainer = Color(0xFF3D2C05),
    onWarningContainer = Color(0xFFFFE8B8),
    info = Color(0xFFA9C7FF),
    onInfo = Color(0xFF001B3D),
    infoContainer = Color(0xFF12305C),
    onInfoContainer = Color(0xFFD9E7FF),
    heroStart = Color(0xFF191340),
    heroMiddle = Color(0xFF35208F),
    heroEnd = Color(0xFF5B3FE0),
    heroGlow = Color(0xFF45D9E8),
    heroHighlight = Color(0xFFFF806F),
)

val LocalMediaRoExtendedColors = staticCompositionLocalOf { LightExtendedColors }
