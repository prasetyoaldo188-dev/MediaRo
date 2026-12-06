package id.my.mediaro.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val MediaRoTeal = Color(0xFF0B756E)
val MediaRoTealBright = Color(0xFF2FA79E)
val MediaRoDeepTeal = Color(0xFF063D39)
val MediaRoGraphite = Color(0xFF101415)
val MediaRoCyan = Color(0xFF22B8C4)
val MediaRoOrange = Color(0xFFFF925C)
val MediaRoMist = Color(0xFFEAF0F1)
val MediaRoPaper = Color(0xFFF6F8F9)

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
    accentCoral = Color(0xFF9A4A1B),
    onAccentCoral = Color(0xFFFFFFFF),
    accentCoralContainer = Color(0xFFFFDCC6),
    onAccentCoralContainer = Color(0xFF321200),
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
    heroStart = Color(0xFF063B38),
    heroMiddle = Color(0xFF0A5D57),
    heroEnd = Color(0xFF0B756E),
    heroGlow = Color(0xFF22B8C4),
    heroHighlight = Color(0xFFFF925C),
)

val DarkExtendedColors = MediaRoExtendedColors(
    accentCyan = Color(0xFF5BE3F0),
    onAccentCyan = Color(0xFF00363B),
    accentCyanContainer = Color(0xFF0B3A40),
    onAccentCyanContainer = Color(0xFFC7F5FA),
    accentCoral = Color(0xFFFFB68C),
    onAccentCoral = Color(0xFF522200),
    accentCoralContainer = Color(0xFF4A2A12),
    onAccentCoralContainer = Color(0xFFFFDCC6),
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
    heroStart = Color(0xFF042D2A),
    heroMiddle = Color(0xFF07423D),
    heroEnd = Color(0xFF0A5D57),
    heroGlow = Color(0xFF22B8C4),
    heroHighlight = Color(0xFFFF925C),
)

val LocalMediaRoExtendedColors = staticCompositionLocalOf { LightExtendedColors }
