package dev.podhod.app.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.podhod.app.ui.Nav
import dev.podhod.app.ui.common.appViewModel

/** The calendar tab: [CalendarScreen] over [CalendarViewModel]. */
@Composable
fun CalendarRoute(nav: Nav) {
    val vm = appViewModel { CalendarViewModel(it.workoutRepository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val actions = remember(vm, nav) {
        CalendarActions(
            onPrevMonth = vm::previousMonth,
            onNextMonth = vm::nextMonth,
            onSelect = vm::select,
            onEdit = { nav.openWorkout(it.id) },
            onDelete = vm::requestDelete,
            onConfirmDelete = vm::confirmDelete,
            onDismissDelete = vm::dismissDelete,
        )
    }
    CalendarScreen(state, actions)
}
