package dev.podhod.app.ui.system

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Corner radius of panels, fields and buttons. */
val PanelRadius = 4.dp
private val BracketLength = 14.dp
private val BracketThickness = 2.dp
private val BorderWidth = 1.dp

/**
 * A "System" window: vertical gradient fill, 1 dp border, 14×2 dp corner brackets and a glow, all in one draw pass.
 * Dark theme: soft outer halo plus inner glow. Light theme: soft drop shadow.
 * [active] = false switches to the dim tokens (dim fill and border, no outer halo).
 * Content padding is up to the caller.
 */
fun Modifier.systemPanel(active: Boolean = true, brackets: Boolean = true): Modifier = composed {
    val c = SystemTheme.colors
    drawWithCache {
        val radius = PanelRadius.toPx()
        val rect = Rect(Offset.Zero, size)
        val shape = roundRectPath(rect, radius)
        val fill = Brush.verticalGradient(
            if (active) listOf(c.panelTop, c.panelBottom) else listOf(c.panelTopDim, c.panelBottomDim),
        )
        val outer = if (active) c.panelGlow else c.panelGlowDim
        val inner = if (active) c.panelInnerGlow else c.panelInnerGlowDim
        val border = if (active) c.panelBorder else c.panelBorderDim
        val bw = BorderWidth.toPx()
        val len = BracketLength.toPx()
        val th = BracketThickness.toPx()
        onDrawBehind {
            outer.forEach { drawOuterShadow(it, rect, radius, shape) }
            drawRoundRect(fill, cornerRadius = CornerRadius(radius))
            if (brackets) {
                clipPath(shape) {
                    val l = bw
                    val t = bw
                    val r = size.width - bw
                    val b = size.height - bw
                    // Each corner: one horizontal and one vertical bar, as in the prototype's background layers.
                    drawRect(c.corner, Offset(l, t), Size(len, th))
                    drawRect(c.corner, Offset(l, t), Size(th, len))
                    drawRect(c.corner, Offset(r - len, t), Size(len, th))
                    drawRect(c.corner, Offset(r - th, t), Size(th, len))
                    drawRect(c.corner, Offset(l, b - th), Size(len, th))
                    drawRect(c.corner, Offset(l, b - len), Size(th, len))
                    drawRect(c.corner, Offset(r - len, b - th), Size(len, th))
                    drawRect(c.corner, Offset(r - th, b - len), Size(th, len))
                }
            }
            inner?.let { drawInnerShadow(it, rect, radius, shape) }
            drawRoundRect(
                color = border,
                topLeft = Offset(bw / 2, bw / 2),
                size = Size(size.width - bw, size.height - bw),
                cornerRadius = CornerRadius(radius - bw / 2),
                style = Stroke(bw),
            )
        }
    }
}

/** Outer glow or shadow under an opaque control (button, check, tile), drawn outside its rounded shape. */
fun Modifier.systemGlow(shadow: SystemShadow?, radius: Dp = PanelRadius): Modifier =
    if (shadow == null) {
        this
    } else {
        drawWithCache {
            val r = radius.toPx()
            val rect = Rect(Offset.Zero, size)
            val shape = roundRectPath(rect, r)
            onDrawBehind { drawOuterShadow(shadow, rect, r, shape) }
        }
    }

/** Screen background: base color with a radial glow at the top, as in the prototype's `rootBg`. */
fun Modifier.systemBackground(): Modifier = composed {
    val c = SystemTheme.colors
    drawWithCache {
        // radial-gradient(120% 55% at 50% -12%, glow, transparent 62%) over a phone-height reference,
        // so the glow keeps its look on long scrolling content.
        val refHeight = size.height.coerceAtMost(844.dp.toPx())
        val rx = size.width * 1.2f
        val ry = refHeight * 0.55f
        val center = Offset(size.width / 2, -0.12f * refHeight)
        val brush = Brush.radialGradient(
            0f to c.backgroundGlow,
            0.62f to c.backgroundGlow.copy(alpha = 0f),
            center = center,
            radius = rx,
        )
        onDrawBehind {
            drawRect(c.background)
            scale(scaleX = 1f, scaleY = ry / rx, pivot = center) {
                drawRect(brush, topLeft = Offset(0f, center.y - rx), size = Size(size.width, rx * 2))
            }
        }
    }
}

private fun roundRectPath(rect: Rect, radius: Float) = Path().apply {
    addRoundRect(RoundRect(rect, CornerRadius(radius)))
}

/** Mask filters on hardware-accelerated canvases are supported from API 28; older devices get stacked layers. */
private val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

/** CSS `box-shadow` (outer): drawn only outside [shape], like the browser does. */
internal fun DrawScope.drawOuterShadow(shadow: SystemShadow, rect: Rect, radius: Float, shape: Path) {
    val spread = shadow.spread.toPx()
    val dy = shadow.offsetY.toPx()
    val box = Rect(rect.left - spread, rect.top - spread + dy, rect.right + spread, rect.bottom + spread + dy)
    val r = radius + spread
    clipPath(shape, ClipOp.Difference) {
        if (shadow.blur.value <= 0f) {
            drawRoundRect(shadow.color, box.topLeft, box.size, CornerRadius(r))
            return@clipPath
        }
        if (blurSupported) {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = shadow.color.toArgb()
                maskFilter = BlurMaskFilter(cssBlurToRadiusPx(shadow.blur), BlurMaskFilter.Blur.NORMAL)
            }
            drawIntoCanvas { it.nativeCanvas.drawRoundRect(box.left, box.top, box.right, box.bottom, r, r, paint) }
        } else {
            stackedOuter(shadow.color, box, r, shadow.blur.toPx())
        }
    }
}

/** CSS `box-shadow: inset`: a blurred frame around the shape, clipped to it. */
internal fun DrawScope.drawInnerShadow(shadow: SystemShadow, rect: Rect, radius: Float, shape: Path) {
    val blur = shadow.blur.toPx()
    clipPath(shape) {
        if (blurSupported) {
            val frame = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(rect.inflate(blur * 2))
                addRoundRect(RoundRect(rect, CornerRadius(radius)))
            }
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = shadow.color.toArgb()
                maskFilter = BlurMaskFilter(cssBlurToRadiusPx(shadow.blur), BlurMaskFilter.Blur.NORMAL)
            }
            drawIntoCanvas { it.nativeCanvas.drawPath(frame.asAndroidPath(), paint) }
        } else {
            val steps = 8
            val stroke = blur / steps
            for (i in 0 until steps) {
                val inset = stroke * i + stroke / 2
                val a = shadow.color.alpha * 0.5f * (1f - i.toFloat() / steps) * 2f / steps
                drawRoundRect(
                    color = shadow.color.copy(alpha = a.coerceIn(0f, 1f)),
                    topLeft = Offset(inset, inset),
                    size = Size(rect.width - inset * 2, rect.height - inset * 2),
                    cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f)),
                    style = Stroke(stroke),
                )
            }
        }
    }
}

private fun DrawScope.stackedOuter(color: Color, box: Rect, radius: Float, blur: Float) {
    val steps = 8
    val each = color.alpha * 0.5f * 2f / steps
    for (i in 1..steps) {
        val grow = blur * i / steps
        drawRoundRect(
            color = color.copy(alpha = each),
            topLeft = Offset(box.left - grow, box.top - grow),
            size = Size(box.width + grow * 2, box.height + grow * 2),
            cornerRadius = CornerRadius(radius + grow),
        )
    }
}
