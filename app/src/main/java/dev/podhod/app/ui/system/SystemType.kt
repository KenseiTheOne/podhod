package dev.podhod.app.ui.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.podhod.app.R

/** Headings, numbers and caps labels. */
val Exo2 = FontFamily(
    Font(R.font.exo2_medium, FontWeight.Medium),
    Font(R.font.exo2_semibold, FontWeight.SemiBold),
    Font(R.font.exo2_bold, FontWeight.Bold),
    Font(R.font.exo2_extrabold, FontWeight.ExtraBold),
)

/** Body text. */
val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

private const val TABULAR = "tnum"

/**
 * Text styles of the "System" style. Styles meant for caps text do not transform case themselves:
 * pass text through [caps] (Compose has no text-transform).
 */
@Immutable
data class SystemTypography(
    /** Window title next to the "!" square: 15sp 700, 0.22em, caps. */
    val windowTitle: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.22.em),
    /** Screen title (h1): 28sp 800, 0.06em, caps. */
    val screenTitle: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, letterSpacing = 0.06.em),
    /** Workout title inside a window ("B · Спина и бицепс"): 22sp 700, 0.04em, caps. */
    val heading: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 0.04.em),
    /** Top bar title: 18sp 700, 0.04em, caps. */
    val headingSmall: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 0.04.em),
    /** Section label ("ЦЕЛИ", "ДРУГОЕ ЗАДАНИЕ"): 12sp 700, 0.2em, caps. */
    val label: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.2.em),
    /** Small status label ("[ СИСТЕМА ]"): 11sp 700, 0.2em, caps. */
    val labelSmall: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.2.em),
    /** Table column header ("ВЕС, КГ"): 11sp 600, 0.12em, caps. */
    val columnHeader: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.12.em),
    /** Badge ("[ АКТИВНА ]"): 11sp 800, 0.16em. */
    val badge: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 0.16.em),
    /** Stepper value: 20sp 700, tabular. */
    val number: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 20.sp, fontFeatureSettings = TABULAR),
    /** Window counter ("[2/3]"): 15sp 800, tabular. */
    val counter: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, fontFeatureSettings = TABULAR),
    /** Set number inside the check square: 16sp 800. */
    val setNumber: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, fontFeatureSettings = TABULAR),
    /** Tile letter: 22sp 800. */
    val tileLetter: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp),
    /** Primary button: 16sp 800, 0.14em, caps. */
    val button: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, letterSpacing = 0.14.em),
    /** Secondary text button ("+ ПОДХОД"): 14sp 700, 0.08em, caps. */
    val textButton: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.08.em),
    /** Sync pill: 12sp 600, 0.12em. */
    val pill: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.12.em),
    /** Bottom bar label: 12sp, 0.06em (700 when selected). */
    val tab: TextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.06.em),
    /** Exercise name in a window: 17sp 800. */
    val title: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp),
    /** Main text: 15sp. */
    val body: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 15.sp),
    /** Control text ("Изменить", segmented options): 14sp 700. */
    val bodyStrong: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 14.sp),
    /** Toast text: 14sp. */
    val bodySmall: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    /** Secondary text (dates, "Прошлый раз: …"): 13sp. */
    val caption: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 13.sp, fontFeatureSettings = TABULAR),
    /** Tile label: 12sp. */
    val small: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 12.sp),
)

val LocalSystemTypography = staticCompositionLocalOf { SystemTypography() }

/** Upper-cases a label the way CSS `text-transform: uppercase` would. */
fun caps(text: String): String = text.uppercase()

/**
 * Adds the theme's text glow (dark theme only). CSS blur is a Gaussian of sigma = blur / 2; Android's
 * shadow layer radius maps to sigma = radius * 0.57735 + 0.5, so the radius is converted accordingly.
 * [glow] replaces the accent glow for text of another color.
 */
@Composable
fun TextStyle.glowing(enabled: Boolean = true, glow: SystemShadow? = LocalSystemColors.current.textGlow): TextStyle {
    if (!enabled || glow == null) return this
    return copy(shadow = glow.toTextShadow(LocalDensity.current))
}

internal fun SystemShadow.toTextShadow(density: Density): Shadow =
    Shadow(color = color, offset = Offset.Zero, blurRadius = with(density) { cssBlurToRadiusPx(blur) })

/** Converts a CSS blur radius to an Android blur radius in px (see [glowing]). */
internal fun Density.cssBlurToRadiusPx(blur: Dp): Float {
    val sigma = blur.toPx() / 2f
    return ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.5f)
}
