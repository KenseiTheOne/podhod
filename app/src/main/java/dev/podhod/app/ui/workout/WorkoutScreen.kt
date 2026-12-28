package dev.podhod.app.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.podhod.app.R
import dev.podhod.app.ui.system.GlowButton
import dev.podhod.app.ui.system.PanelRadius
import dev.podhod.app.ui.system.ReorderHandle
import dev.podhod.app.ui.system.ReorderScroller
import dev.podhod.app.ui.system.SetColumnGap
import dev.podhod.app.ui.system.SetHandleColumn
import dev.podhod.app.ui.system.SetRow
import dev.podhod.app.ui.system.SetTableHeader
import dev.podhod.app.ui.system.SystemAlertHeader
import dev.podhod.app.ui.system.SystemConfirmDialog
import dev.podhod.app.ui.system.SystemIcons
import dev.podhod.app.ui.system.SystemNoticeDialog
import dev.podhod.app.ui.system.SystemShadow
import dev.podhod.app.ui.system.SystemTextButton
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.SystemToast
import dev.podhod.app.ui.system.TouchTarget
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.glowing
import dev.podhod.app.ui.system.rememberReorderState
import dev.podhod.app.ui.system.reorderItem
import dev.podhod.app.ui.system.reorderViewport
import dev.podhod.app.ui.system.systemGlow
import dev.podhod.app.ui.system.systemPanel

/** What the workout screen can ask for. Exercise and set arguments are list indices. */
data class WorkoutCallbacks(
    val onBack: () -> Unit = {},
    val onToggleSet: (exercise: Int, set: Int) -> Unit = { _, _ -> },
    val onKg: (exercise: Int, set: Int, kg: Double) -> Unit = { _, _, _ -> },
    val onReps: (exercise: Int, set: Int, delta: Int) -> Unit = { _, _, _ -> },
    val onSetReps: (exercise: Int, set: Int, reps: Int) -> Unit = { _, _, _ -> },
    val onAddSet: (exercise: Int) -> Unit = {},
    val onRemoveSet: (exercise: Int, set: Int) -> Unit = { _, _ -> },
    /** One step of a drag: exercise [from] now stands at [to] in this session. */
    val onMoveExercise: (from: Int, to: Int) -> Unit = { _, _ -> },
    /** One step of a drag: set [from] of [exercise] now stands at [to]. */
    val onMoveSet: (exercise: Int, from: Int, to: Int) -> Unit = { _, _, _ -> },
    val onAddExercise: () -> Unit = {},
    /** Finish and leave: confirmed with sets left undone, or saving a session opened already finished. */
    val onFinish: () -> Unit = {},
    /** Finish with every set done: no question; once saved, [WorkoutState.success] brings up the "well done" window. */
    val onComplete: () -> Unit = {},
    /** The "well done" window was closed (its button, back or a tap outside): leave the screen. */
    val onSuccessClosed: () -> Unit = {},
    val onCancel: () -> Unit = {},
)

private val ControlShape = RoundedCornerShape(PanelRadius)

/**
 * The workout screen. [animations] = false holds the finish button's pulse at its brightest, for screenshot tests.
 */
@Composable
fun WorkoutScreen(state: WorkoutState, callbacks: WorkoutCallbacks, modifier: Modifier = Modifier, animations: Boolean = true) {
    when {
        state.loading -> Box(modifier.fillMaxSize())
        state.missing -> MissingSession(callbacks.onBack, modifier)
        else -> Workout(state, callbacks, modifier, animations)
    }
}

@Composable
private fun Workout(state: WorkoutState, callbacks: WorkoutCallbacks, modifier: Modifier, animations: Boolean) {
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    /** The set waiting for "Удалить подход N?": exercise and set indices. */
    var confirmDelete by rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val scroller = remember(listState) { ReorderScroller(listState) }
    val keys: List<Any> = state.exercises.map { it.key }
    val byKey = state.exercises.withIndex().associateBy { it.value.key }
    val reorder = rememberReorderState(
        keys = keys,
        onMove = { from, to ->
            listState.keepPositionOnMove(from, to)
            callbacks.onMoveExercise(from, to)
        },
        scroller = scroller,
    )
    val order = reorder.displayOrder(keys)
    // Keeps the text on screen while the toast animates out.
    var shownToast by remember { mutableStateOf(state.toast) }
    if (state.toast != null) shownToast = state.toast
    Column(modifier.fillMaxSize()) {
        Header(state, callbacks.onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .reorderViewport(scroller),
                // The host already keeps the screen clear of the navigation bar; this is the gap under the last button.
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
            ) {
                items(order, key = { it }) { key ->
                    val (index, exercise) = byKey[key] ?: return@items
                    val dragging = reorder.isDragging(key)
                    ExercisePanel(
                        exercise = exercise,
                        finished = state.finished,
                        dragging = dragging,
                        scroller = scroller,
                        handle = {
                            ReorderHandle(reorder, key, stringResource(R.string.workout_reorder_exercise, exercise.name), width = SetHandleColumn)
                        },
                        onToggle = { set ->
                            val wasDone = exercise.sets.getOrNull(set)?.done == true
                            haptic.performHapticFeedback(if (wasDone) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                            callbacks.onToggleSet(index, set)
                        },
                        onKg = { set, kg -> callbacks.onKg(index, set, kg) },
                        onReps = { set, delta -> callbacks.onReps(index, set, delta) },
                        onSetReps = { set, reps -> callbacks.onSetReps(index, set, reps) },
                        onAddSet = { callbacks.onAddSet(index) },
                        onDeleteSet = { set -> confirmDelete = index to set },
                        onMoveSet = { from, to -> callbacks.onMoveSet(index, from, to) },
                        modifier = Modifier
                            .reorderItem(reorder, key)
                            // The dragged panel follows the finger itself; the others slide into their new places.
                            .then(if (dragging) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                            .padding(bottom = 12.dp),
                    )
                }
                item(key = "add") { AddExerciseButton(callbacks.onAddExercise) }
                if (!state.finished) {
                    item(key = "cancel") {
                        SystemTextButton(
                            text = stringResource(R.string.workout_cancel),
                            onClick = { confirmCancel = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 8.dp),
                            color = SystemTheme.colors.muted,
                            capsStyle = false,
                        )
                    }
                }
                // Last in the list rather than pinned: a pinned bar ate screen height that the sets need.
                item(key = "finish") {
                    FinishButton(
                        text = stringResource(if (state.finished) R.string.workout_save else R.string.workout_finish),
                        // Grey while sets are left, yet still pressable; accent and breathing once all are done.
                        ready = state.finished || state.allDone,
                        pulse = !state.finished && state.allDone,
                        animate = animations,
                        onClick = {
                            when {
                                // A finished session is only being edited: saving it asks nothing.
                                state.finished -> callbacks.onFinish()
                                state.allDone -> callbacks.onComplete()
                                else -> confirmFinish = true
                            }
                        },
                        modifier = Modifier.padding(top = if (state.finished) 12.dp else 4.dp),
                    )
                }
            }
            // Always floats over the list: an inline toast pushed every row down and back up again,
            // so a tap right after finishing an exercise could land on the wrong set.
            FloatingToast(visible = state.toast != null, toast = shownToast)
        }
    }
    val deleting = confirmDelete?.let { (ex, set) -> state.exercises.getOrNull(ex)?.takeIf { set in it.sets.indices }?.let { it to set } }
    if (deleting != null) {
        SystemConfirmDialog(
            title = stringResource(R.string.workout_delete_set_title),
            text = deleteSetQuestion(deleting.first, deleting.second),
            confirmLabel = stringResource(R.string.workout_delete_set_confirm),
            dismissLabel = stringResource(R.string.workout_delete_set_dismiss),
            onConfirm = {
                val (ex, set) = confirmDelete ?: return@SystemConfirmDialog
                confirmDelete = null
                callbacks.onRemoveSet(ex, set)
            },
            onDismiss = { confirmDelete = null },
        )
    } else if (confirmDelete != null) {
        // The set went away under the dialog (edited elsewhere): nothing to ask about.
        confirmDelete = null
    }
    if (confirmFinish && !state.finished && !state.success) {
        SystemConfirmDialog(
            title = stringResource(R.string.workout_finish_title),
            text = finishQuestion(state),
            confirmLabel = stringResource(R.string.workout_finish_confirm),
            dismissLabel = stringResource(R.string.workout_finish_dismiss),
            destructive = false,
            onConfirm = {
                confirmFinish = false
                callbacks.onFinish()
            },
            onDismiss = { confirmFinish = false },
        )
    }
    if (state.success) {
        // Closing it by the button, back or a tap outside all leave once.
        var left by remember { mutableStateOf(false) }
        SystemNoticeDialog(
            title = stringResource(R.string.workout_success_title),
            text = stringResource(R.string.workout_success_text),
            buttonLabel = stringResource(R.string.workout_success_ok),
            onDismiss = {
                if (!left) {
                    left = true
                    callbacks.onSuccessClosed()
                }
            },
        )
    }
    if (confirmCancel) {
        SystemConfirmDialog(
            title = stringResource(R.string.workout_cancel_title),
            text = stringResource(R.string.workout_cancel_text),
            confirmLabel = stringResource(R.string.workout_cancel_confirm),
            dismissLabel = stringResource(R.string.workout_cancel_dismiss),
            onConfirm = {
                confirmCancel = false
                callbacks.onCancel()
            },
            onDismiss = { confirmCancel = false },
        )
    }
}

@Composable
private fun Header(state: WorkoutState, onBack: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    val progress = if (state.totalCount == 0) 0f else state.doneCount.toFloat() / state.totalCount
    val progressDescription = stringResource(R.string.workout_progress_description, state.doneCount, state.totalCount)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bar)
            .drawBehind { drawLine(c.barBorder, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val back = stringResource(R.string.workout_back)
            Box(
                modifier = Modifier
                    .size(TouchTarget)
                    .clip(ControlShape)
                    .clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = back },
                contentAlignment = Alignment.Center,
            ) {
                Icon(SystemIcons.Back, contentDescription = null, modifier = Modifier.size(24.dp), tint = c.text)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = caps(stringResource(if (state.finished) R.string.workout_status_done else R.string.workout_status_in_progress)),
                    style = t.labelSmall.glowing(),
                    color = c.accentText,
                    maxLines = 1,
                )
                Text(
                    text = caps("${state.letter} · ${state.name}"),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .semantics { heading() },
                    style = t.headingSmall,
                    color = c.text,
                )
            }
            Text(
                text = stringResource(R.string.workout_counter, state.doneCount, state.totalCount),
                modifier = Modifier.padding(end = 6.dp),
                style = t.counter.copy(fontSize = 18.sp).glowing(),
                color = c.accentText,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(c.fieldBorder)
                .semantics {
                    contentDescription = progressDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                },
        ) {
            if (progress > 0f) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .systemGlow(c.buttonGlow, 0.dp)
                        .background(c.accent),
                )
            }
        }
    }
}

/** The toast over the top of the list; it never moves the rows under it. */
@Composable
private fun FloatingToast(visible: Boolean, toast: WorkoutToast?) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.padding(12.dp),
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        toast?.let { Toast(it) }
    }
}

@Composable
private fun Toast(toast: WorkoutToast, modifier: Modifier = Modifier) {
    SystemToast(
        title = stringResource(R.string.workout_toast_title),
        text = stringResource(R.string.workout_toast_text, toast.exerciseName, toast.sets),
        modifier = modifier,
    )
}

@Composable
private fun ExercisePanel(
    exercise: ExerciseUi,
    finished: Boolean,
    dragging: Boolean,
    scroller: ReorderScroller,
    handle: @Composable () -> Unit,
    onToggle: (Int) -> Unit,
    onKg: (Int, Double) -> Unit,
    onReps: (Int, Int) -> Unit,
    onSetReps: (Int, Int) -> Unit,
    onAddSet: () -> Unit,
    onDeleteSet: (Int) -> Unit,
    onMoveSet: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    // Sets lacking a key (built by hand in a preview) fall back to their place.
    val setKeys: List<Any> = exercise.sets.indices.map { i -> exercise.setKeys.getOrNull(i) ?: "set$i" }
    val setReorder = rememberReorderState(keys = setKeys, onMove = onMoveSet, spacing = SetSpacing, scroller = scroller)
    val setOrder = setReorder.displayOrder(setKeys)
    Column(
        modifier = modifier
            .fillMaxWidth()
            // Lifted, the translucent panel gets an opaque base so the panels it passes do not show through.
            .then(if (dragging) Modifier.background(c.background, ControlShape) else Modifier)
            .systemPanel(active = exercise.complete || dragging)
            .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(SetSpacing),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SetColumnGap), verticalAlignment = Alignment.CenterVertically) {
            handle()
            Column(Modifier.weight(1f)) {
                Text(exercise.name, Modifier.semantics { heading() }, style = t.title, color = c.text)
                if (!finished) {
                    Text(
                        text = exercise.last?.let { stringResource(R.string.workout_last_time, it) }
                            ?: stringResource(R.string.workout_last_time_first),
                        modifier = Modifier.padding(top = 3.dp),
                        style = t.caption,
                        color = c.muted,
                    )
                }
            }
            Text(
                text = stringResource(R.string.workout_exercise_counter, exercise.done, exercise.total),
                modifier = Modifier.padding(start = 4.dp),
                style = t.counter.glowing(exercise.complete),
                color = c.accentText,
            )
        }
        if (exercise.sets.isNotEmpty()) SetTableHeader(withHandle = true)
        setOrder.forEachIndexed { position, key ->
            // Callbacks take the set's place in the session; the number shown follows the order on screen.
            val i = setKeys.indexOf(key)
            val set = exercise.sets.getOrNull(i) ?: return@forEachIndexed
            key(key) {
                val number = position + 1
                SetRow(
                    number = number,
                    kg = set.kg,
                    reps = set.reps,
                    done = set.done,
                    onToggle = { onToggle(i) },
                    onKgChange = { onKg(i, it) },
                    onRepsChange = { onSetReps(i, it) },
                    onRepsMinus = { onReps(i, -1) },
                    onRepsPlus = { onReps(i, 1) },
                    onDelete = { onDeleteSet(i) },
                    modifier = Modifier.reorderItem(setReorder, key),
                    dragging = setReorder.isDragging(key),
                    handle = {
                        ReorderHandle(setReorder, key, stringResource(R.string.set_reorder_description, number), width = SetHandleColumn)
                    },
                )
            }
        }
        SystemTextButton(
            text = stringResource(R.string.workout_add_set),
            onClick = onAddSet,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Gap between the rows of an exercise panel. */
private val SetSpacing = 8.dp

/**
 * "Удалить подход 2 упражнения «Становая тяга»?"; for the only set, also that the exercise leaves the session.
 */
@Composable
internal fun deleteSetQuestion(exercise: ExerciseUi, set: Int): String {
    val question = stringResource(R.string.workout_delete_set_question, set + 1, exercise.name)
    return if (exercise.sets.size > 1) question else "$question ${stringResource(R.string.workout_delete_set_last)}"
}

/**
 * The finish confirmation with sets left undone: "Не все условия задания выполнены. Точно завершить?" and, on the next
 * line, "Выполнено 5 из 12 подходов." (the plural form follows the total).
 */
@Composable
internal fun finishQuestion(state: WorkoutState): String =
    stringResource(R.string.workout_finish_incomplete) + "\n" +
        pluralStringResource(R.plurals.workout_finish_text, state.totalCount, state.doneCount, state.totalCount)

/**
 * A move that takes the first visible item away from the top, or puts another there, would scroll the list: the lazy
 * list keeps its first visible item in place by key. Pinning the position keeps the content still under the finger.
 */
private fun LazyListState.keepPositionOnMove(from: Int, to: Int) {
    val first = firstVisibleItemIndex
    if (from == first || to == first) requestScrollToItem(first, firstVisibleItemScrollOffset)
}

/**
 * The last button of the list. Not [ready] (sets left undone): grey, still pressable. Ready: the accent
 * [GlowButton]; with [pulse], its glow slowly breathes ([PULSE_HALF_MS] each way). [animate] = false holds the
 * glow at its brightest.
 */
@Composable
private fun FinishButton(
    text: String,
    ready: Boolean,
    pulse: Boolean,
    animate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    if (!ready) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = TouchTarget)
                .clip(ControlShape)
                .background(c.field)
                .border(1.dp, c.fieldBorder, ControlShape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(caps(text), style = SystemTheme.type.button, color = c.muted, textAlign = TextAlign.Center)
        }
        return
    }
    Box(modifier.fillMaxWidth()) {
        if (pulse) {
            val glow: State<Float> = if (animate) {
                rememberInfiniteTransition(label = "finish glow").animateFloat(
                    initialValue = PULSE_LOW,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(PULSE_HALF_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                    label = "finish glow alpha",
                )
            } else {
                remember { mutableFloatStateOf(1f) }
            }
            val shadow = SystemShadow(c.buttonGlow.color, blur = PulseBlur, offsetY = c.buttonGlow.offsetY)
            // Read in the layer only: the pulse redraws the glow without recomposing the button.
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = glow.value }
                    .systemGlow(shadow),
            )
        }
        GlowButton(text = text, onClick = onClick)
    }
}

/** The pulse: alpha of the extra glow from [PULSE_LOW] to 1 and back, one way in [PULSE_HALF_MS]. */
private const val PULSE_LOW = 0.25f
private const val PULSE_HALF_MS = 1_000
private val PulseBlur = 26.dp

/** Dashed "+ Упражнение в эту тренировку". */
@Composable
private fun AddExerciseButton(onClick: () -> Unit) {
    val c = SystemTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(ControlShape)
            .drawBehind {
                val w = 1.dp.toPx()
                drawRoundRect(
                    color = c.fieldBorder,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(PanelRadius.toPx()),
                    style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.workout_add_exercise),
            style = SystemTheme.type.bodyStrong.copy(fontWeight = FontWeight.SemiBold),
            color = c.muted,
        )
    }
}

@Composable
private fun MissingSession(onBack: () -> Unit, modifier: Modifier) {
    Box(modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .systemPanel()
                .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SystemAlertHeader(stringResource(R.string.workout_missing_title))
            Text(
                text = stringResource(R.string.workout_missing),
                modifier = Modifier.fillMaxWidth(),
                style = SystemTheme.type.body,
                color = SystemTheme.colors.text,
                textAlign = TextAlign.Center,
            )
            GlowButton(stringResource(R.string.workout_back), onClick = onBack)
        }
    }
}
