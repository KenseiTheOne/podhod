package dev.podhod.app.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.podhod.app.R
import dev.podhod.app.ui.system.GlowButton
import dev.podhod.app.ui.system.PanelRadius
import dev.podhod.app.ui.system.SetRow
import dev.podhod.app.ui.system.SetTableHeader
import dev.podhod.app.ui.system.SystemAlertHeader
import dev.podhod.app.ui.system.SystemConfirmDialog
import dev.podhod.app.ui.system.SystemIcons
import dev.podhod.app.ui.system.SystemTextButton
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.SystemToast
import dev.podhod.app.ui.system.TouchTarget
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.glowing
import dev.podhod.app.ui.system.systemGlow
import dev.podhod.app.ui.system.systemPanel

/** What the workout screen can ask for. Exercise and set arguments are list indices. */
data class WorkoutCallbacks(
    val onBack: () -> Unit = {},
    val onToggleSet: (exercise: Int, set: Int) -> Unit = { _, _ -> },
    val onKg: (exercise: Int, set: Int, kg: Double) -> Unit = { _, _, _ -> },
    val onReps: (exercise: Int, set: Int, delta: Int) -> Unit = { _, _, _ -> },
    val onAddSet: (exercise: Int) -> Unit = {},
    val onRemoveLast: (exercise: Int) -> Unit = {},
    val onRemoveSet: (exercise: Int, set: Int) -> Unit = { _, _ -> },
    val onAddExercise: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onCancel: () -> Unit = {},
)

private val ControlShape = RoundedCornerShape(PanelRadius)

@Composable
fun WorkoutScreen(state: WorkoutState, callbacks: WorkoutCallbacks, modifier: Modifier = Modifier) {
    when {
        state.loading -> Box(modifier.fillMaxSize())
        state.missing -> MissingSession(callbacks.onBack, modifier)
        else -> Workout(state, callbacks, modifier)
    }
}

@Composable
private fun Workout(state: WorkoutState, callbacks: WorkoutCallbacks, modifier: Modifier) {
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    /** The set waiting for "Удалить подход N?": exercise and set indices. */
    var confirmDelete by rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val keys = remember(state.exercises) { exerciseKeys(state.exercises) }
    // Keeps the text on screen while the toast animates out.
    var shownToast by remember { mutableStateOf(state.toast) }
    if (state.toast != null) shownToast = state.toast
    Column(modifier.fillMaxSize()) {
        Header(state, callbacks.onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp),
            ) {
                itemsIndexed(state.exercises, key = { index, _ -> keys[index] }) { index, exercise ->
                    ExercisePanel(
                        exercise = exercise,
                        finished = state.finished,
                        last = index == state.exercises.lastIndex,
                        onToggle = { set ->
                            val wasDone = exercise.sets.getOrNull(set)?.done == true
                            haptic.performHapticFeedback(if (wasDone) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                            callbacks.onToggleSet(index, set)
                        },
                        onKg = { set, kg -> callbacks.onKg(index, set, kg) },
                        onReps = { set, delta -> callbacks.onReps(index, set, delta) },
                        onAddSet = { callbacks.onAddSet(index) },
                        onRemoveLast = { callbacks.onRemoveLast(index) },
                        onDeleteSet = { set -> confirmDelete = index to set },
                        modifier = Modifier.padding(bottom = 12.dp),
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
                } else {
                    item(key = "end") { Spacer(Modifier.height(12.dp)) }
                }
            }
            // Always floats over the list: an inline toast pushed every row down and back up again,
            // so a tap right after finishing an exercise could land on the wrong set.
            FloatingToast(visible = state.toast != null, toast = shownToast)
        }
        BottomBar(state.finished, callbacks.onFinish)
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
    last: Boolean,
    onToggle: (Int) -> Unit,
    onKg: (Int, Double) -> Unit,
    onReps: (Int, Int) -> Unit,
    onAddSet: () -> Unit,
    onRemoveLast: () -> Unit,
    onDeleteSet: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = modifier
            .fillMaxWidth()
            .systemPanel(active = exercise.complete)
            .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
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
                style = t.counter.glowing(exercise.complete),
                color = c.accentText,
            )
        }
        if (exercise.sets.isNotEmpty()) SetTableHeader()
        exercise.sets.forEachIndexed { i, set ->
            SetRow(
                number = i + 1,
                kg = set.kg,
                reps = set.reps.toString(),
                done = set.done,
                onToggle = { onToggle(i) },
                onKgChange = { onKg(i, it) },
                onRepsMinus = { onReps(i, -1) },
                onRepsPlus = { onReps(i, 1) },
                onDelete = { onDeleteSet(i) },
                // The last weight of the session closes the keyboard; every other one moves on to the next set.
                kgImeAction = if (last && i == exercise.sets.lastIndex) ImeAction.Done else ImeAction.Next,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SystemTextButton(
                text = stringResource(R.string.workout_add_set),
                onClick = onAddSet,
                modifier = Modifier.weight(1f),
            )
            SystemTextButton(
                text = stringResource(if (exercise.sets.size > 1) R.string.workout_remove_set else R.string.workout_remove_exercise),
                onClick = onRemoveLast,
                modifier = Modifier.weight(1f),
                color = c.muted,
                capsStyle = false,
            )
        }
    }
}

/**
 * "Удалить подход 2 упражнения «Становая тяга»?"; for the only set, also that the exercise leaves the session.
 */
@Composable
internal fun deleteSetQuestion(exercise: ExerciseUi, set: Int): String {
    val question = stringResource(R.string.workout_delete_set_question, set + 1, exercise.name)
    return if (exercise.sets.size > 1) question else "$question ${stringResource(R.string.workout_delete_set_last)}"
}

/**
 * Stable list keys: the exercise id, plus its occurrence number when the session holds the same exercise twice.
 * Index-free, so removing an exercise does not re-create the panels below it (and drop a weight being typed).
 */
internal fun exerciseKeys(exercises: List<ExerciseUi>): List<String> {
    val seen = HashMap<String, Int>()
    return exercises.map { ex ->
        val n = seen.merge(ex.exerciseId, 1, Int::plus)!!
        if (n == 1) ex.exerciseId else "${ex.exerciseId}#$n"
    }
}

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
private fun BottomBar(finished: Boolean, onFinish: () -> Unit) {
    val c = SystemTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .background(c.bar)
            .drawBehind { drawLine(c.barBorder, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 20.dp),
    ) {
        GlowButton(stringResource(if (finished) R.string.workout_save else R.string.workout_finish), onClick = onFinish)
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
