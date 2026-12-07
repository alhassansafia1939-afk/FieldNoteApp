package dev.fieldnote.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.fieldnote.ui.resources.Res
import dev.fieldnote.ui.resources.inter_bold
import dev.fieldnote.ui.resources.inter_medium
import dev.fieldnote.ui.resources.inter_regular
import dev.fieldnote.ui.resources.inter_semibold
import org.jetbrains.compose.resources.Font

/** Inter, bundled with the app so it works offline on every platform. */
@Composable
internal fun interFamily(): FontFamily = FontFamily(
    Font(Res.font.inter_regular, FontWeight.Normal),
    Font(Res.font.inter_medium, FontWeight.Medium),
    Font(Res.font.inter_semibold, FontWeight.SemiBold),
    Font(Res.font.inter_bold, FontWeight.Bold),
)

/**
 * Builds the type scale. [large] is used on phones outdoors: body text at 18 sp.
 */
internal fun fieldnoteTypography(family: FontFamily, large: Boolean): Typography {
    val scale = if (large) LARGE_SCALE else 1f
    fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = (size * scale).sp,
        lineHeight = (line * scale).sp,
        letterSpacing = tracking.sp,
    )
    return Typography(
        displaySmall = style(size = 34, line = 42, weight = FontWeight.SemiBold, tracking = -0.5),
        headlineLarge = style(size = 30, line = 38, weight = FontWeight.SemiBold, tracking = -0.25),
        headlineMedium = style(size = 26, line = 34, weight = FontWeight.SemiBold),
        headlineSmall = style(size = 22, line = 30, weight = FontWeight.SemiBold),
        titleLarge = style(size = 20, line = 28, weight = FontWeight.SemiBold),
        titleMedium = style(size = 16, line = 24, weight = FontWeight.SemiBold),
        titleSmall = style(size = 14, line = 20, weight = FontWeight.SemiBold),
        bodyLarge = style(size = 16, line = 24, weight = FontWeight.Normal),
        bodyMedium = style(size = 14, line = 20, weight = FontWeight.Normal),
        bodySmall = style(size = 12, line = 16, weight = FontWeight.Normal),
        labelLarge = style(size = 15, line = 20, weight = FontWeight.SemiBold, tracking = 0.1),
        labelMedium = style(size = 13, line = 16, weight = FontWeight.Medium, tracking = 0.2),
        labelSmall = style(size = 11, line = 16, weight = FontWeight.Medium, tracking = 0.3),
    )
}

/** Phone text is 12.5% larger, which puts body text at 18 sp. */
private const val LARGE_SCALE = 1.125f
