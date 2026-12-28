package dev.podhod.app.ui.system

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * One CSS-like `box-shadow` layer: [blur] is the CSS blur radius, [offsetY] the vertical offset.
 * A zero-blur layer with [spread] is a hard ring around the shape.
 */
@Immutable
data class SystemShadow(
    val color: Color,
    val blur: Dp,
    val offsetY: Dp = 0.dp,
    val spread: Dp = 0.dp,
)

/** Design tokens of the "System" style. Values mirror the `theme()` function of the prototype screens. */
@Immutable
data class SystemColors(
    val isDark: Boolean,
    /** Screen base color. */
    val background: Color,
    /** Radial glow at the top of the screen. */
    val backgroundGlow: Color,
    /** Panel vertical gradient, top and bottom. */
    val panelTop: Color,
    val panelBottom: Color,
    val panelTopDim: Color,
    val panelBottomDim: Color,
    val panelBorder: Color,
    val panelBorderDim: Color,
    /** Corner brackets of a panel. */
    val corner: Color,
    /** Peak color of the gradient divider under a window title. */
    val divider: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val danger: Color,
    /** Amber: a session finished with some sets left undone. */
    val warning: Color,
    /** Background of a done set row, a selected tile. */
    val soft: Color,
    /** Border of an unchecked set check. */
    val ring: Color,
    val field: Color,
    val fieldBorder: Color,
    /** Top/bottom bars. */
    val bar: Color,
    val barBorder: Color,
    /** Outer layers of an active panel (outermost first). */
    val panelGlow: List<SystemShadow>,
    /** Inner glow of an active panel, dark theme only. */
    val panelInnerGlow: SystemShadow?,
    /** Outer layers of an inactive panel. */
    val panelGlowDim: List<SystemShadow>,
    val panelInnerGlowDim: SystemShadow?,
    val buttonGlow: SystemShadow,
    val checkGlow: SystemShadow,
    /** Glow of the "!" square, dark theme only. */
    val iconGlow: SystemShadow?,
    /** Text glow (CSS text-shadow), dark theme only. */
    val textGlow: SystemShadow?,
    /** [iconGlow] and [textGlow] of [warning] elements, dark theme only. */
    val warningGlow: SystemShadow?,
)

private val GlowCyan = Color(0xFF4CC9F0)
private val BorderCyan = Color(0xFF6FD6F5)
private val TextCyan = Color(0xFF7FDBFF)
private val DeepBlue = Color(0xFF0B6FB0)
private val Amber = Color(0xFFFFB03A)

val DarkSystemColors = SystemColors(
    isDark = true,
    background = Color(0xFF050A14),
    backgroundGlow = GlowCyan.copy(alpha = 0.20f),
    panelTop = Color(16, 40, 72).copy(alpha = 0.78f),
    panelBottom = Color(8, 20, 40).copy(alpha = 0.78f),
    panelTopDim = Color(16, 40, 72).copy(alpha = 0.5f),
    panelBottomDim = Color(8, 20, 40).copy(alpha = 0.5f),
    panelBorder = BorderCyan.copy(alpha = 0.55f),
    panelBorderDim = BorderCyan.copy(alpha = 0.28f),
    corner = Color(0xFF9BE7FF),
    divider = BorderCyan.copy(alpha = 0.8f),
    text = Color(0xFFE6F4FF),
    muted = Color(0xFF8FA6C4),
    accent = GlowCyan,
    onAccent = Color(0xFF03111F),
    accentText = TextCyan,
    danger = Color(0xFFFF8F8F),
    warning = Amber,
    soft = GlowCyan.copy(alpha = 0.12f),
    ring = Color(0xFF3A5A82),
    field = Color(3, 10, 20).copy(alpha = 0.65f),
    fieldBorder = BorderCyan.copy(alpha = 0.28f),
    bar = Color(4, 9, 18).copy(alpha = 0.94f),
    barBorder = BorderCyan.copy(alpha = 0.22f),
    panelGlow = listOf(
        SystemShadow(GlowCyan.copy(alpha = 0.28f), blur = 22.dp),
        SystemShadow(BorderCyan.copy(alpha = 0.08f), blur = 0.dp, spread = 1.dp),
    ),
    panelInnerGlow = SystemShadow(GlowCyan.copy(alpha = 0.10f), blur = 28.dp),
    panelGlowDim = emptyList(),
    panelInnerGlowDim = SystemShadow(GlowCyan.copy(alpha = 0.06f), blur = 24.dp),
    buttonGlow = SystemShadow(GlowCyan.copy(alpha = 0.55f), blur = 18.dp),
    checkGlow = SystemShadow(GlowCyan.copy(alpha = 0.6f), blur = 12.dp),
    iconGlow = SystemShadow(TextCyan.copy(alpha = 0.45f), blur = 10.dp),
    textGlow = SystemShadow(TextCyan.copy(alpha = 0.55f), blur = 10.dp),
    warningGlow = SystemShadow(Amber.copy(alpha = 0.5f), blur = 10.dp),
)

val LightSystemColors = SystemColors(
    isDark = false,
    background = Color(0xFFEAF2FB),
    backgroundGlow = DeepBlue.copy(alpha = 0.16f),
    panelTop = Color.White.copy(alpha = 0.94f),
    panelBottom = Color(238, 246, 255).copy(alpha = 0.94f),
    panelTopDim = Color.White.copy(alpha = 0.7f),
    panelBottomDim = Color(238, 246, 255).copy(alpha = 0.7f),
    panelBorder = DeepBlue.copy(alpha = 0.45f),
    panelBorderDim = DeepBlue.copy(alpha = 0.22f),
    corner = DeepBlue,
    divider = DeepBlue.copy(alpha = 0.6f),
    text = Color(0xFF0B1A2E),
    muted = Color(0xFF4F5F78),
    accent = DeepBlue,
    onAccent = Color.White,
    accentText = Color(0xFF0B5E96),
    danger = Color(0xFFC0392B),
    // Darker than the dark theme's amber: small letters must stay readable on a near-white panel.
    warning = Color(0xFFA85800),
    soft = DeepBlue.copy(alpha = 0.09f),
    ring = Color(0xFF9FB3CC),
    field = Color.White.copy(alpha = 0.9f),
    fieldBorder = DeepBlue.copy(alpha = 0.28f),
    bar = Color.White.copy(alpha = 0.94f),
    barBorder = DeepBlue.copy(alpha = 0.2f),
    panelGlow = listOf(
        SystemShadow(DeepBlue.copy(alpha = 0.16f), blur = 22.dp, offsetY = 6.dp),
        SystemShadow(DeepBlue.copy(alpha = 0.05f), blur = 0.dp, spread = 1.dp),
    ),
    panelInnerGlow = null,
    panelGlowDim = listOf(SystemShadow(DeepBlue.copy(alpha = 0.08f), blur = 10.dp, offsetY = 2.dp)),
    panelInnerGlowDim = null,
    buttonGlow = SystemShadow(DeepBlue.copy(alpha = 0.35f), blur = 16.dp, offsetY = 4.dp),
    checkGlow = SystemShadow(DeepBlue.copy(alpha = 0.35f), blur = 8.dp, offsetY = 2.dp),
    iconGlow = null,
    textGlow = null,
    warningGlow = null,
)

val LocalSystemColors = staticCompositionLocalOf { DarkSystemColors }
