package dev.fieldnote.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The brand colours: a deep field green, an amber for warnings and a red for errors. */
internal object Palette {
    val Green = Color(0xFF1F6F5C)
    val GreenLight = Color(0xFF7FD4BC)
    val Amber = Color(0xFFB7791F)
    val AmberLight = Color(0xFFF2C063)
    val Red = Color(0xFFB3261E)
    val RedLight = Color(0xFFF2B8B5)
}

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Palette.Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE8DF),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4B6359),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE8E2),
    onSecondaryContainer = Color(0xFF0B1F18),
    tertiary = Palette.Amber,
    onTertiary = Color.White,
    error = Palette.Red,
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFFAF8F4),
    onBackground = Color(0xFF1C1B18),
    surface = Color(0xFFFAF8F4),
    onSurface = Color(0xFF1C1B18),
    surfaceVariant = Color(0xFFECE8E1),
    onSurfaceVariant = Color(0xFF47443E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F2ED),
    surfaceContainer = Color(0xFFF0EDE7),
    surfaceContainerHigh = Color(0xFFEAE6E0),
    surfaceContainerHighest = Color(0xFFE4E0D9),
    outline = Color(0xFF79756D),
    outlineVariant = Color(0xFFCFCAC1),
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Palette.GreenLight,
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF005142),
    onPrimaryContainer = Color(0xFF9BF1D8),
    secondary = Color(0xFFB3CCC1),
    onSecondary = Color(0xFF1F352D),
    secondaryContainer = Color(0xFF354B43),
    onSecondaryContainer = Color(0xFFCFE8DD),
    tertiary = Palette.AmberLight,
    onTertiary = Color(0xFF422C00),
    error = Palette.RedLight,
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF141311),
    onBackground = Color(0xFFE7E2DB),
    surface = Color(0xFF141311),
    onSurface = Color(0xFFE7E2DB),
    surfaceVariant = Color(0xFF48453F),
    onSurfaceVariant = Color(0xFFCBC5BC),
    surfaceContainerLowest = Color(0xFF0F0E0C),
    surfaceContainerLow = Color(0xFF1C1B18),
    surfaceContainer = Color(0xFF211F1C),
    surfaceContainerHigh = Color(0xFF2B2926),
    surfaceContainerHighest = Color(0xFF363430),
    outline = Color(0xFF948F86),
    outlineVariant = Color(0xFF48453F),
)

/** Colours Material 3 does not name but Fieldnote needs: warnings and success. */
@Immutable
public data class StatusColors(
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
)

internal val LightStatusColors = StatusColors(
    warning = Palette.Amber,
    onWarning = Color.White,
    warningContainer = Color(0xFFFCEBCB),
    onWarningContainer = Color(0xFF3B2600),
    success = Palette.Green,
    successContainer = Color(0xFFCDE8DF),
    onSuccessContainer = Color(0xFF00201A),
)

internal val DarkStatusColors = StatusColors(
    warning = Palette.AmberLight,
    onWarning = Color(0xFF422C00),
    warningContainer = Color(0xFF5E4100),
    onWarningContainer = Color(0xFFFFDEA6),
    success = Palette.GreenLight,
    successContainer = Color(0xFF005142),
    onSuccessContainer = Color(0xFF9BF1D8),
)

internal val LocalStatusColors = staticCompositionLocalOf { LightStatusColors }
