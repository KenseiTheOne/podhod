package dev.podhod.app.ui.system

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.podhod.app.R
import kotlinx.coroutines.isActive

/**
 * The scrolling list a drag can scroll: hold a dragged item near the top or bottom edge of its viewport
 * ([reorderViewport]) and the list scrolls under it. One per list, shared by every [ReorderState] inside it.
 */
@Stable
class ReorderScroller(internal val scrollable: ScrollableState) {
    internal var top = 0f
    internal var bottom = 0f
}

/** Marks the viewport of [scroller]'s list: the edges where a drag starts scrolling. */
fun Modifier.reorderViewport(scroller: ReorderScroller): Modifier = onGloballyPositioned {
    val bounds = it.boundsInWindow()
    scroller.top = bounds.top
    scroller.bottom = bounds.bottom
}

/**
 * Drag-to-reorder of one vertical list by a handle ([ReorderHandle]), the program editor's pattern for its workouts.
 *
 * While a drag is on, [order] holds the order the screen shows, so swaps take effect in the very next frame without
 * waiting for the view model's state to come back. The dragged item follows the finger by [offset]; once it has
 * passed half of a neighbour, the two swap and `onMove(from, to)` reports it, one step at a time.
 */
@Stable
class ReorderState internal constructor(
    private val spacingPx: Float,
    private val haptics: HapticFeedback,
    internal val scroller: ReorderScroller?,
) {
    /** The order shown while dragging; `null` when idle. */
    private var order by mutableStateOf<List<Any>?>(null)
    var draggingKey by mutableStateOf<Any?>(null)
        private set
    /** How far the dragged item is drawn from its place in the list. */
    var offset by mutableFloatStateOf(0f)
        private set
    internal val heights = mutableMapOf<Any, Int>()

    /** The list keys and move callback of the latest composition. */
    internal var keys: List<Any> = emptyList()
    internal var onMove: (from: Int, to: Int) -> Unit = { _, _ -> }

    /** Finger position in window coordinates, for autoscroll; NaN when unknown. */
    internal var pointerY = Float.NaN

    /** The keys in the order to show: [order] while it still holds the same items, else [keys]. */
    @Suppress("UNCHECKED_CAST") // [order] only ever holds keys given as [keys]
    fun <K : Any> displayOrder(keys: List<K>): List<K> =
        (order?.takeIf { it.size == keys.size && it.toSet() == keys.toSet() } as List<K>?) ?: keys

    fun isDragging(key: Any): Boolean = draggingKey == key

    internal fun start(key: Any) {
        order = keys
        draggingKey = key
        offset = 0f
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /** The finger moved by [dy]: follow it and swap with neighbours it has passed. */
    internal fun drag(dy: Float) {
        offset += dy
        swap(movingDown = dy > 0)
    }

    /** The list scrolled by [dy] under a held item: keep the item under the finger. */
    internal fun scrolled(dy: Float) {
        offset += dy
        swap(movingDown = dy > 0)
    }

    private fun swap(movingDown: Boolean) {
        val key = draggingKey ?: return
        val list = order?.toMutableList() ?: return
        var index = list.indexOf(key)
        if (index < 0) return
        // Swap with the neighbour once the dragged item has passed half of it; repeat for fast drags.
        // Only in the direction the finger moves: after a swap the offset flips sign, and checking both
        // directions made it swap back and forth forever (an ANR on the device).
        var guard = list.size
        while (guard-- > 0) {
            val down = movingDown && index < list.lastIndex && offset > 0 &&
                offset > (heights[list[index + 1]] ?: Int.MAX_VALUE) / 2f
            val up = !movingDown && index > 0 && offset < 0 &&
                -offset > (heights[list[index - 1]] ?: Int.MAX_VALUE) / 2f
            if (!down && !up) break
            val target = if (down) index + 1 else index - 1
            val passed = (heights[list[target]] ?: 0) + spacingPx
            offset += if (down) -passed else passed
            list.add(target, list.removeAt(index))
            onMove(index, target)
            index = target
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        order = list
    }

    internal fun end() {
        draggingKey = null
        offset = 0f
        order = null
        pointerY = Float.NaN
    }

    /** One step up (-1) or down (+1) without dragging, for accessibility actions. */
    internal fun moveBy(key: Any, delta: Int) {
        val from = keys.indexOf(key)
        val to = from + delta
        if (from < 0 || to !in keys.indices) return
        onMove(from, to)
    }

    /** Pixels per second to scroll while the finger is held near an edge: negative up, positive down. */
    internal fun autoscrollSpeed(edgePx: Float, maxSpeedPx: Float): Float {
        val s = scroller ?: return 0f
        val y = pointerY
        if (y.isNaN() || s.bottom <= s.top) return 0f
        val zone = edgePx.coerceAtMost((s.bottom - s.top) / 4)
        return when {
            y < s.top + zone -> -maxSpeedPx * ((s.top + zone - y) / zone).coerceIn(0f, 1f)
            y > s.bottom - zone -> maxSpeedPx * ((y - (s.bottom - zone)) / zone).coerceIn(0f, 1f)
            else -> 0f
        }
    }
}

/**
 * A [ReorderState] for a list showing [keys] (unique, stable), separated by [spacing]; [onMove] gets every one-step
 * swap. With [scroller], a drag held near the list's edge scrolls it.
 */
@Composable
fun rememberReorderState(
    keys: List<Any>,
    onMove: (from: Int, to: Int) -> Unit,
    spacing: Dp = 0.dp,
    scroller: ReorderScroller? = null,
): ReorderState {
    val spacingPx = with(LocalDensity.current) { spacing.toPx() }
    val edgePx = with(LocalDensity.current) { AutoscrollEdge.toPx() }
    val speedPx = with(LocalDensity.current) { AutoscrollSpeed.toPx() }
    val haptics = LocalHapticFeedback.current
    val state = remember(spacingPx, haptics, scroller) { ReorderState(spacingPx, haptics, scroller) }
    // Plain fields set during composition: the handles composed right after read them for their actions.
    state.keys = keys
    state.onMove = onMove
    val dragging = state.draggingKey != null
    if (scroller != null) {
        LaunchedEffect(state, dragging) {
            if (!dragging) return@LaunchedEffect
            var last = withFrameNanos { it }
            while (isActive) {
                val now = withFrameNanos { it }
                val speed = state.autoscrollSpeed(edgePx, speedPx)
                if (speed != 0f) {
                    val consumed = scroller.scrollable.scrollBy(speed * (now - last) / 1_000_000_000f)
                    if (consumed != 0f) state.scrolled(consumed)
                }
                last = now
            }
        }
    }
    return state
}

/** On each item of a reorderable list: measures it and draws it lifted and following the finger while dragged. */
fun Modifier.reorderItem(state: ReorderState, key: Any): Modifier = this
    .onSizeChanged { state.heights[key] = it.height }
    .zIndex(if (state.isDragging(key)) 1f else 0f)
    .graphicsLayer {
        val dragging = state.isDragging(key)
        translationY = if (dragging) state.offset else 0f
        if (dragging) {
            scaleX = 1.02f
            scaleY = 1.02f
        }
    }

/** Starts a drag of [key] from this element only, so the rest of the item still scrolls the list. */
fun Modifier.reorderDrag(state: ReorderState, key: Any): Modifier = composed {
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { coordinates[0] = it }
        .pointerInput(state, key) {
            fun track(local: Offset) {
                val c = coordinates[0]
                state.pointerY = if (c != null && c.isAttached) c.localToWindow(local).y else Float.NaN
            }
            detectDragGestures(
                onDragStart = {
                    state.start(key)
                    track(it)
                },
                onDragEnd = { state.end() },
                onDragCancel = { state.end() },
                onDrag = { change, amount ->
                    change.consume()
                    track(change.position)
                    state.drag(amount.y)
                },
            )
        }
}

/**
 * The ⠿ grip: drags [key] in [state] and offers "Выше" / "Ниже" accessibility actions. Without [state] it is only
 * drawn (the component kit).
 */
@Composable
fun ReorderHandle(
    state: ReorderState?,
    key: Any,
    description: String,
    modifier: Modifier = Modifier,
    width: Dp = 36.dp,
) {
    val upLabel = stringResource(R.string.reorder_move_up)
    val downLabel = stringResource(R.string.reorder_move_down)
    Box(
        modifier = modifier
            .size(width = width, height = TouchTarget)
            .then(if (state != null) Modifier.reorderDrag(state, key) else Modifier)
            .semantics {
                contentDescription = description
                if (state != null) {
                    val index = state.keys.indexOf(key)
                    customActions = buildList {
                        if (index > 0) add(CustomAccessibilityAction(upLabel) { state.moveBy(key, -1); true })
                        if (index in 0 until state.keys.lastIndex) add(CustomAccessibilityAction(downLabel) { state.moveBy(key, 1); true })
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(SystemIcons.Grip, contentDescription = null, modifier = Modifier.size(18.dp), tint = SystemTheme.colors.muted)
    }
}

/** How close to the viewport edge a held drag starts scrolling, and the speed at the very edge. */
private val AutoscrollEdge = 72.dp
private val AutoscrollSpeed = 900.dp
