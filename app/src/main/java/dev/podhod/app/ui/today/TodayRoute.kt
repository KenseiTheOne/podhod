package dev.podhod.app.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.podhod.app.ui.Nav
import dev.podhod.app.ui.common.appViewModel
import dev.podhod.app.ui.system.SystemTab

@Composable
fun TodayRoute(nav: Nav) {
    val vm = appViewModel { TodayViewModel(it.workoutRepository) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.refreshToday() }
    val callbacks = remember(vm, nav) {
        TodayCallbacks(
            onPick = vm::pick,
            onPickDate = vm::pickDate,
            onStart = { vm.start(nav::openWorkout) },
            onContinue = nav::openWorkout,
            onOpenPrograms = { nav.openTab(SystemTab.Programs) },
        )
    }
    TodayScreen(state, callbacks)
}
