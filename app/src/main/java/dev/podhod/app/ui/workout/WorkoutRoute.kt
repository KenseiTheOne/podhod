package dev.podhod.app.ui.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.podhod.app.ui.Nav
import dev.podhod.app.ui.common.appViewModel
import dev.podhod.app.ui.system.SystemTab

@Composable
fun WorkoutRoute(sessionId: String, nav: Nav) {
    val vm = appViewModel(key = sessionId) { WorkoutViewModel(it.workoutRepository, sessionId, it.appScope) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.flush() }

    val picked by nav.pickedExerciseId.collectAsStateWithLifecycle()
    LaunchedEffect(picked) {
        picked?.let {
            vm.addExercise(it)
            nav.consumePickedExercise()
        }
    }

    val callbacks = remember(vm, nav) {
        // Out of the screen once finished: back where a session opened already finished came from, else to the calendar.
        val leave = { if (vm.state.value.finished) nav.back() else nav.openTab(SystemTab.Calendar) }
        WorkoutCallbacks(
            onBack = nav::back,
            onToggleSet = vm::toggleSet,
            onKg = vm::setKg,
            onReps = vm::changeReps,
            onSetReps = vm::setReps,
            onAddSet = vm::addSet,
            onRemoveSet = vm::removeSet,
            onMoveExercise = vm::moveExercise,
            onMoveSet = vm::moveSet,
            onAddExercise = {
                vm.dismissToast()
                nav.pickExercise()
            },
            onFinish = { vm.finish(leave) },
            onComplete = vm::complete,
            onSuccessClosed = leave,
            onCancel = { vm.cancel(nav::back) },
        )
    }
    WorkoutScreen(state, callbacks)
}
