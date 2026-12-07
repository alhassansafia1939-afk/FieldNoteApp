package dev.fieldnote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How big touch targets and text should be. */
public enum class Density {
    /** Phones used outdoors: 18 sp body text and 56 dp buttons. */
    Field,

    /** The researcher's desktop: standard sizes. */
    Desk,
}

/** Spacing steps used everywhere, so layouts share one rhythm. */
public object Spacing {
    public val xs: Dp = 4.dp
    public val s: Dp = 8.dp
    public val m: Dp = 16.dp
    public val l: Dp = 24.dp
    public val xl: Dp = 32.dp
    public val xxl: Dp = 48.dp
}

/** Sizes that depend on [Density]. */
public data class Sizes(
    val primaryButtonHeight: Dp,
    val choiceRowHeight: Dp,
    val contentMaxWidth: Dp,
)

private val FieldSizes = Sizes(primaryButtonHeight = 56.dp, choiceRowHeight = 60.dp, contentMaxWidth = 640.dp)
private val DeskSizes = Sizes(primaryButtonHeight = 44.dp, choiceRowHeight = 48.dp, contentMaxWidth = 720.dp)

private val LocalSizes = staticCompositionLocalOf { FieldSizes }
private val LocalDensityMode = staticCompositionLocalOf { Density.Field }

private val FieldnoteShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/**
 * The Fieldnote design system: calm, high-contrast and practical, like a good field notebook.
 * Light is the default because the enumerator app is used in bright sun.
 */
@Composable
public fun FieldnoteTheme(
    density: Density = Density.Field,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val family = interFamily()
    val typography = remember(family, density) { fieldnoteTypography(family, large = density == Density.Field) }
    CompositionLocalProvider(
        LocalStatusColors provides if (darkTheme) DarkStatusColors else LightStatusColors,
        LocalSizes provides if (density == Density.Field) FieldSizes else DeskSizes,
        LocalDensityMode provides density,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = typography,
            shapes = FieldnoteShapes,
            content = content,
        )
    }
}

/** Accessors for the Fieldnote-specific parts of the theme. */
public object FieldnoteTheme {
    /** Warning and success colours. */
    public val status: StatusColors
        @Composable @ReadOnlyComposable
        get() = LocalStatusColors.current

    /** Density-dependent sizes. */
    public val sizes: Sizes
        @Composable @ReadOnlyComposable
        get() = LocalSizes.current

    /** The current density. */
    public val density: Density
        @Composable @ReadOnlyComposable
        get() = LocalDensityMode.current
}
