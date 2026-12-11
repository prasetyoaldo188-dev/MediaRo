package id.my.mediaro.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val MediaRoOrange = Color(0xFFFF6B00)
val MediaRoOrangeDeep = Color(0xFFEA580C)
val MediaRoOrangeSoft = Color(0xFFFFE8D6)
val MediaRoNavy = Color(0xFF0F172A)
val MediaRoNavyRaised = Color(0xFF1E293B)
val MediaRoGlass = Color(0xCCFFFFFF)
val MediaRoGlassDark = Color(0xCC1E293B)
val MediaRoBorder = Color(0x140F172A)
val MediaRoBorderDark = Color(0x1AFFFFFF)

val MediaRoInk = MediaRoNavy
val MediaRoInkSoft = Color(0xFF475569)
val MediaRoCream = Color(0xFFF1F5F9)
val MediaRoCreamSurface = Color(0xFFFFFFFF)
val MediaRoCreamRaised = Color(0xFFF8FAFC)
val MediaRoCreamHigh = Color(0xFFE2E8F0)
val MediaRoWarmBlack = MediaRoNavy
val MediaRoDarkText = Color(0xFFF1F5F9)
val MediaRoMediaScrim = Color(0xFF000000)
val MediaRoOnMediaScrim = Color(0xFFFFFFFF)

@Immutable
data class MediaRoExtendedColors(
    val accentOrange: Color,
    val accentOrangeContainer: Color,
    val onAccentOrangeContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
)

val LightExtendedColors = MediaRoExtendedColors(
    accentOrange = MediaRoOrange,
    accentOrangeContainer = MediaRoOrangeSoft,
    onAccentOrangeContainer = Color(0xFF7A2E00),
    success = Color(0xFF15803D),
    successContainer = Color(0xFFDCFCE7),
    onSuccessContainer = Color(0xFF052E16),
    warning = Color(0xFFB45309),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF451A03),
    info = Color(0xFF1D4ED8),
    infoContainer = Color(0xFFDBEAFE),
    onInfoContainer = Color(0xFF172554),
)

val DarkExtendedColors = MediaRoExtendedColors(
    accentOrange = Color(0xFFFF8A3D),
    accentOrangeContainer = Color(0xFF4A2403),
    onAccentOrangeContainer = Color(0xFFFFE8D6),
    success = Color(0xFF86EFAC),
    successContainer = Color(0xFF14532D),
    onSuccessContainer = Color(0xFFDCFCE7),
    warning = Color(0xFFFCD34D),
    warningContainer = Color(0xFF451A03),
    onWarningContainer = Color(0xFFFEF3C7),
    info = Color(0xFF93C5FD),
    infoContainer = Color(0xFF1E3A8A),
    onInfoContainer = Color(0xFFDBEAFE),
)

val LocalMediaRoExtendedColors = staticCompositionLocalOf { LightExtendedColors }
