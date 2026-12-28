package dev.podhod.app.ui.program

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.podhod.app.R
import dev.podhod.app.domain.letterFor
import dev.podhod.app.ui.Nav
import dev.podhod.app.ui.common.appViewModel
import dev.podhod.app.ui.system.DashedButton
import dev.podhod.app.ui.system.Exo2
import dev.podhod.app.ui.system.FieldShape
import dev.podhod.app.ui.system.GlowButton
import dev.podhod.app.ui.system.ReorderHandle
import dev.podhod.app.ui.system.Stepper
import dev.podhod.app.ui.system.SystemBadge
import dev.podhod.app.ui.system.SystemConfirmDialog
import dev.podhod.app.ui.system.SystemLabel
import dev.podhod.app.ui.system.SystemTextButton
import dev.podhod.app.ui.system.SystemTextField
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.SystemTopBar
import dev.podhod.app.ui.system.TouchTarget
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.rememberReorderState
import dev.podhod.app.ui.system.reorderItem
import dev.podhod.app.ui.system.systemGlow
import dev.podhod.app.ui.system.systemPanel

/** Everything the editor screen can ask for; implemented by [ProgramEditViewModel]. */
interface ProgramEditActions {
    fun rename(name: String)
    fun toggleExpanded(workoutId: String)
    fun startRename(workoutId: String)
    fun finishRename()
    fun renameWorkout(workoutId: String, name: String)
    fun addWorkout()
    fun deleteWorkout(workoutId: String)
    fun moveWorkout(from: Int, to: Int)
    fun removeExercise(workoutId: String, index: Int)
    fun setPlan(workoutId: String, index: Int, sets: Int, reps: Int)

    /** Opens the picker for [workoutId]; the chosen exercise is added to it. */
    fun pickExercise(workoutId: String)
    fun makeActive()

    /** Archives the program and closes the screen. */
    fun archive()
    fun back()

    /** Does nothing; for previews and screenshot tests. */
    object Noop : ProgramEditActions {
        override fun rename(name: String) = Unit
        override fun toggleExpanded(workoutId: String) = Unit
        override fun startRename(workoutId: String) = Unit
        override fun finishRename() = Unit
        override fun renameWorkout(workoutId: String, name: String) = Unit
        override fun addWorkout() = Unit
        override fun deleteWorkout(workoutId: String) = Unit
        override fun moveWorkout(from: Int, to: Int) = Unit
        override fun removeExercise(workoutId: String, index: Int) = Unit
        override fun setPlan(workoutId: String, index: Int, sets: Int, reps: Int) = Unit
        override fun pickExercise(workoutId: String) = Unit
        override fun makeActive() = Unit
        override fun archive() = Unit
        override fun back() = Unit
    }
}

@Composable
fun ProgramEditRoute(programId: String?, nav: Nav, pickedExerciseId: String?, onPickedConsumed: () -> Unit) {
    val defaultName = stringResource(R.string.program_edit_default_name)
    val defaultWorkout = stringResource(R.string.program_edit_default_workout)
    val vm = appViewModel(key = "program-edit:${programId ?: "new"}") {
        ProgramEditViewModel(it.workoutRepository, programId, it.appScope, defaultName, defaultWorkout)
    }
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(pickedExerciseId, state.loading) {
        if (pickedExerciseId != null && !state.loading) {
            vm.addPickedExercise(pickedExerciseId)
            onPickedConsumed()
        }
    }
    // Write pending edits when the screen goes away (picker on top, app in the background).
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.flush() }

    val actions = remember(vm, nav) {
        object : ProgramEditActions {
            override fun rename(name: String) = vm.rename(name)
            override fun toggleExpanded(workoutId: String) = vm.toggleExpanded(workoutId)
            override fun startRename(workoutId: String) = vm.startRename(workoutId)
            override fun finishRename() = vm.finishRename()
            override fun renameWorkout(workoutId: String, name: String) = vm.renameWorkout(workoutId, name)
            override fun addWorkout() = vm.addWorkout()
            override fun deleteWorkout(workoutId: String) = vm.deleteWorkout(workoutId)
            override fun moveWorkout(from: Int, to: Int) = vm.moveWorkout(from, to)
            override fun removeExercise(workoutId: String, index: Int) = vm.removeExercise(workoutId, index)
            override fun setPlan(workoutId: String, index: Int, sets: Int, reps: Int) = vm.setPlan(workoutId, index, sets, reps)
            override fun pickExercise(workoutId: String) {
                vm.beginPick(workoutId)
                nav.pickExercise()
            }
            override fun makeActive() = vm.makeActive()
            override fun archive() {
                vm.archive()
                nav.back()
            }
            override fun back() {
                vm.flush()
                nav.back()
            }
        }
    }
    ProgramEditScreen(state, actions)
}

@Composable
fun ProgramEditScreen(state: ProgramEditState, actions: ProgramEditActions, modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    var planDialog by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var deleteDialog by remember { mutableStateOf<String?>(null) }
    var archiveDialog by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        SystemTopBar(
            title = stringResource(R.string.program_edit_title),
            backDescription = stringResource(R.string.program_edit_back),
            onBack = actions::back,
        ) {
            if (state.isActive) SystemBadge(stringResource(R.string.programs_active), Modifier.padding(end = 6.dp))
        }
        if (state.loading) return@Column
        if (state.missing) {
            Text(
                stringResource(R.string.programs_empty),
                Modifier.padding(16.dp),
                style = SystemTheme.type.bodySmall,
                color = c.muted,
            )
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val nameLabel = stringResource(R.string.program_edit_name)
            Column {
                SystemLabel(nameLabel)
                SystemTextField(
                    value = state.name,
                    onValueChange = actions::rename,
                    modifier = Modifier.padding(top = 6.dp),
                    description = nameLabel,
                )
            }
            Text(
                stringResource(R.string.program_edit_hint),
                style = SystemTheme.type.caption.copy(lineHeight = 19.sp),
                color = c.muted,
            )

            WorkoutList(
                state = state,
                actions = actions,
                onEditPlan = { workoutId, index -> planDialog = workoutId to index },
                onDelete = { deleteDialog = it },
            )

            DashedButton(stringResource(R.string.program_edit_add_workout, state.nextLetter), actions::addWorkout)

            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineAction(
                    text = stringResource(if (state.isActive) R.string.program_edit_already_active else R.string.program_edit_make_active),
                    enabled = !state.isActive,
                    onClick = actions::makeActive,
                )
                if (!state.archived) {
                    PlainAction(stringResource(R.string.program_edit_archive), c.danger) { archiveDialog = true }
                }
            }
        }
    }

    planDialog?.let { (workoutId, index) ->
        val item = state.workouts.firstOrNull { it.id == workoutId }?.items?.getOrNull(index)
        if (item == null) {
            planDialog = null
        } else {
            PlanDialog(
                item = item,
                onChange = { sets, reps -> actions.setPlan(workoutId, index, sets, reps) },
                onDismiss = { planDialog = null },
            )
        }
    }
    deleteDialog?.let { workoutId ->
        val workout = state.workouts.firstOrNull { it.id == workoutId }
        if (workout == null) {
            deleteDialog = null
        } else {
            SystemConfirmDialog(
                title = stringResource(R.string.program_edit_delete_workout_title, workout.letter),
                text = stringResource(R.string.program_edit_delete_workout_text, workout.name),
                confirmLabel = stringResource(R.string.program_edit_delete),
                dismissLabel = stringResource(R.string.program_edit_cancel),
                onConfirm = {
                    deleteDialog = null
                    actions.deleteWorkout(workoutId)
                },
                onDismiss = { deleteDialog = null },
            )
        }
    }
    if (archiveDialog) {
        SystemConfirmDialog(
            title = stringResource(R.string.program_edit_archive_title),
            text = stringResource(
                if (state.isActive) R.string.program_edit_archive_text_active else R.string.program_edit_archive_text,
                state.name,
            ),
            confirmLabel = stringResource(R.string.program_edit_archive),
            dismissLabel = stringResource(R.string.program_edit_cancel),
            onConfirm = {
                archiveDialog = false
                actions.archive()
            },
            onDismiss = { archiveDialog = false },
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Workouts with drag-to-reorder

@Composable
private fun WorkoutList(
    state: ProgramEditState,
    actions: ProgramEditActions,
    onEditPlan: (workoutId: String, index: Int) -> Unit,
    onDelete: (workoutId: String) -> Unit,
) {
    val byId = state.workouts.associateBy { it.id }
    val reorder = rememberReorderState(keys = state.workouts.map { it.id }, onMove = actions::moveWorkout, spacing = 14.dp)
    // Drop a drag order that no longer matches the workouts (one was added or removed meanwhile).
    val order = reorder.displayOrder(state.workouts.map { it.id })

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        order.forEachIndexed { index, id ->
            val workout = byId[id] ?: return@forEachIndexed
            key(id) {
                WorkoutPanel(
                    workout = workout,
                    letter = letterFor(index),
                    expanded = state.expandedId == id,
                    renaming = state.renamingId == id,
                    actions = actions,
                    onEditPlan = { onEditPlan(id, it) },
                    onDelete = { onDelete(id) },
                    handle = { ReorderHandle(reorder, id, stringResource(R.string.program_edit_reorder)) },
                    modifier = Modifier.reorderItem(reorder, id),
                )
            }
        }
    }
}

private val WorkoutNameStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.04.em)
private val TileLetterStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
private val PlanStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 14.sp, fontFeatureSettings = "tnum")
private val AddExerciseStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.1.em)

@Composable
private fun WorkoutPanel(
    workout: WorkoutDraft,
    letter: String,
    expanded: Boolean,
    renaming: Boolean,
    actions: ProgramEditActions,
    onEditPlan: (index: Int) -> Unit,
    onDelete: () -> Unit,
    handle: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier
            .fillMaxWidth()
            .systemPanel(active = expanded, brackets = expanded)
            .clip(FieldShape),
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            handle()
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .systemGlow(c.iconGlow)
                    .border(1.5.dp, c.accentText, FieldShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(letter, style = TileLetterStyle, color = c.accentText)
            }
            if (renaming) {
                val focus = remember { FocusRequester() }
                SystemTextField(
                    value = workout.name,
                    onValueChange = { actions.renameWorkout(workout.id, it) },
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .focusRequester(focus),
                    description = stringResource(R.string.program_edit_rename_workout),
                    minHeight = TouchTarget,
                    textStyle = t.body.copy(fontWeight = FontWeight.Bold),
                    onImeAction = actions::finishRename,
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
                SystemTextButton(stringResource(R.string.program_edit_rename_done), actions::finishRename, capsStyle = false)
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = TouchTarget)
                        .clip(FieldShape)
                        .clickable(role = Role.Button) { actions.toggleExpanded(workout.id) }
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = caps(workout.name),
                            modifier = if (expanded) Modifier.clickable { actions.startRename(workout.id) } else Modifier,
                            style = WorkoutNameStyle,
                            color = c.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            pluralStringResource(R.plurals.program_edit_goal_count, workout.items.size, workout.items.size),
                            style = t.small,
                            color = c.muted,
                        )
                    }
                    Text(if (expanded) "▲" else "▼", style = t.body.copy(fontSize = 16.sp), color = c.accentText)
                }
            }
        }
        if (expanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind { drawLine(c.fieldBorder, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
            ) {
                workout.items.forEachIndexed { index, item ->
                    PlanRow(
                        item = item,
                        onPlan = { onEditPlan(index) },
                        onRemove = { actions.removeExercise(workout.id, index) },
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = TouchTarget)
                        .clip(FieldShape)
                        .clickable(role = Role.Button) { actions.pickExercise(workout.id) }
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(caps(stringResource(R.string.program_edit_add_exercise)), style = AddExerciseStyle, color = c.accentText)
                }
                SystemTextButton(
                    text = stringResource(R.string.program_edit_delete_workout),
                    onClick = onDelete,
                    modifier = Modifier.align(Alignment.End),
                    color = c.danger,
                    capsStyle = false,
                )
            }
        }
    }
}

@Composable
private fun PlanRow(item: PlanItem, onPlan: () -> Unit, onRemove: () -> Unit) {
    val c = SystemTheme.colors
    val plan = stringResource(R.string.program_edit_plan, item.sets, item.reps)
    val planDescription = stringResource(R.string.program_edit_plan_description, plan)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(c.fieldBorder, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
            }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .rotate(45f)
                .background(c.accentText),
        )
        Text(
            text = item.name ?: stringResource(R.string.program_edit_unknown_exercise),
            modifier = Modifier.weight(1f),
            style = SystemTheme.type.body,
            color = c.text,
        )
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 72.dp, minHeight = 40.dp)
                .clip(FieldShape)
                .background(c.field)
                .border(1.dp, c.fieldBorder, FieldShape)
                .clickable(role = Role.Button, onClick = onPlan)
                .semantics { contentDescription = planDescription }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(plan, style = PlanStyle, color = c.text)
        }
        val removeLabel = stringResource(R.string.program_edit_remove_exercise)
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(FieldShape)
                .clickable(role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = removeLabel },
            contentAlignment = Alignment.Center,
        ) {
            Text("×", style = SystemTheme.type.body.copy(fontSize = 20.sp), color = c.muted)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Buttons and dialogs

@Composable
private fun OutlineAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    val c = SystemTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(FieldShape)
            .border(1.dp, if (enabled) c.panelBorder else c.fieldBorder, FieldShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = SystemTheme.type.body.copy(fontWeight = FontWeight.Bold), color = if (enabled) c.accentText else c.muted)
    }
}

@Composable
private fun PlainAction(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(FieldShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = SystemTheme.type.body.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun DialogPanel(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .systemPanel()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

@Composable
private fun PlanDialog(item: PlanItem, onChange: (sets: Int, reps: Int) -> Unit, onDismiss: () -> Unit) {
    val c = SystemTheme.colors
    DialogPanel(onDismiss) {
        Text(item.name ?: stringResource(R.string.program_edit_unknown_exercise), style = SystemTheme.type.title, color = c.text)
        val setsLabel = stringResource(R.string.program_edit_plan_sets)
        val repsLabel = stringResource(R.string.program_edit_plan_reps)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SystemLabel(setsLabel)
            Stepper(
                value = item.sets.toString(),
                onMinus = { onChange((item.sets - 1).coerceAtLeast(1), item.reps) },
                onPlus = { onChange((item.sets + 1).coerceAtMost(ProgramEditViewModel.MAX_SETS), item.reps) },
                minusDescription = stringResource(R.string.program_edit_sets_minus),
                plusDescription = stringResource(R.string.program_edit_sets_plus),
                valueDescription = setsLabel,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SystemLabel(repsLabel)
            Stepper(
                value = item.reps.toString(),
                onMinus = { onChange(item.sets, (item.reps - 1).coerceAtLeast(1)) },
                onPlus = { onChange(item.sets, (item.reps + 1).coerceAtMost(ProgramEditViewModel.MAX_REPS)) },
                minusDescription = stringResource(R.string.set_reps_minus),
                plusDescription = stringResource(R.string.set_reps_plus),
                valueDescription = repsLabel,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        GlowButton(stringResource(R.string.program_edit_plan_done), onDismiss, Modifier.padding(top = 4.dp))
    }
}
