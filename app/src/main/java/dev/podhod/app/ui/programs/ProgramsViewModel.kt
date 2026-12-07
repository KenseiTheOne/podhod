package dev.podhod.app.ui.programs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.NextWorkout
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class ProgramStatus { Active, Reserve, Archived }

/** One workout line of a program card. */
data class WorkoutLine(
    val id: String,
    val letter: String,
    val name: String,
    val exerciseCount: Int,
)

/** A program on the list, with the numbers its card shows. */
data class ProgramCard(
    val id: String,
    val name: String,
    val status: ProgramStatus,
    val workouts: List<WorkoutLine>,
    /** The workout the queue suggests next; only for the active program. */
    val nextWorkoutId: String?,
    /** Finished sessions of this program. */
    val doneCount: Int,
    val firstDate: LocalDate?,
    val lastDate: LocalDate?,
)

data class ProgramsState(
    val loading: Boolean = true,
    /** Active first, then reserve, then archived; oldest first within a group. */
    val programs: List<ProgramCard> = emptyList(),
    /** Non-archived exercises in the catalog. */
    val exerciseCount: Int = 0,
    /** For date formatting: dates of the current year omit the year. */
    val today: LocalDate = LocalDate.now(),
)

class ProgramsViewModel(
    repository: WorkoutRepository,
    clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val sessionsByProgram: Flow<Map<String, List<Session>>> =
        repository.programs()
            .map { list -> list.map { it.id } }
            .flatMapLatest { ids ->
                if (ids.isEmpty()) {
                    flowOf(emptyMap())
                } else {
                    combine(ids.map { id -> repository.sessionsOfProgram(id).map { id to it } }) { it.toMap() }
                }
            }

    val state: StateFlow<ProgramsState> =
        combine(
            repository.programs(),
            repository.settings(),
            repository.exercises(),
            sessionsByProgram,
        ) { programs, settings, exercises, sessions ->
            ProgramsState(
                loading = false,
                programs = programs
                    .map { card(it, settings.activeProgramId, sessions[it.id].orEmpty()) }
                    .sortedBy { it.status.ordinal },
                exerciseCount = exercises.count { !it.archived },
                today = LocalDate.now(clock),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgramsState(today = LocalDate.now(clock)))

    private fun card(program: Program, activeId: String?, sessions: List<Session>): ProgramCard {
        val status = when {
            program.id == activeId && !program.archived -> ProgramStatus.Active
            program.archived -> ProgramStatus.Archived
            else -> ProgramStatus.Reserve
        }
        val done = sessions.filter { it.status == SessionStatus.DONE }
        return ProgramCard(
            id = program.id,
            name = program.name,
            status = status,
            workouts = program.workouts.map { WorkoutLine(it.id, it.letter, it.name, it.items.size) },
            nextWorkoutId = if (status == ProgramStatus.Active) NextWorkout.suggest(program, sessions)?.id else null,
            doneCount = done.size,
            firstDate = done.minOfOrNull { it.date },
            lastDate = done.maxOfOrNull { it.date },
        )
    }
}
