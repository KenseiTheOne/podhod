package dev.podhod.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.NextWorkout
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A workout of the active program as shown on a tile. */
data class WorkoutOption(val id: String, val letter: String, val name: String)

/** One line of the "ЦЕЛИ" list: an exercise with its plan. */
data class Goal(val name: String, val sets: Int, val reps: Int)

sealed interface TodayContent {

    data object Loading : TodayContent

    /** No usable active program; [emptyProgram] when the program exists but has no workouts. */
    data class NoProgram(val emptyProgram: Boolean = false) : TodayContent

    /** An unfinished session exists: only the "continue" window is shown. */
    data class InProgress(
        val sessionId: String,
        val letter: String,
        val name: String,
        val startedAt: LocalDateTime,
        val doneSets: Int,
        val totalSets: Int,
    ) : TodayContent

    /** Pick a workout and a date, then start it. */
    data class Choose(
        val programId: String,
        val workouts: List<WorkoutOption>,
        val suggestedId: String,
        val selectedId: String,
        /** Date of the latest finished session of the selected workout, or `null` if it was never done. */
        val lastDone: LocalDate?,
        val goals: List<Goal>,
        /** The workout the queue moves on to after a manual pick; `null` when the suggestion is selected. */
        val nextAfter: WorkoutOption?,
        val date: LocalDate,
        val starting: Boolean = false,
    ) : TodayContent {
        val manual: Boolean get() = selectedId != suggestedId
        val selected: WorkoutOption get() = workouts.first { it.id == selectedId }
    }
}

data class TodayState(
    val today: LocalDate,
    val pendingSync: Boolean = false,
    /** Name of the active program, `null` without one. */
    val programName: String? = null,
    val content: TodayContent = TodayContent.Loading,
)

class TodayViewModel(
    private val repository: WorkoutRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    private data class Inputs(
        val today: LocalDate,
        val pickedId: String?,
        val pickedDate: LocalDate?,
        val starting: Boolean,
    )

    private val today = MutableStateFlow(LocalDate.now(clock))
    private val pickedId = MutableStateFlow<String?>(null)
    private val pickedDate = MutableStateFlow<LocalDate?>(null)
    private val starting = MutableStateFlow(false)

    private val inputs: Flow<Inputs> = combine(today, pickedId, pickedDate, starting, ::Inputs)

    private val activeProgram: Flow<Program?> =
        combine(repository.settings(), repository.programs()) { settings, programs ->
            programs.firstOrNull { it.id == settings.activeProgramId && !it.archived }
        }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val programSessions: Flow<List<Session>> =
        activeProgram.map { it?.id }.distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.sessionsOfProgram(id)
        }

    private val world = combine(activeProgram, programSessions, repository.exercises(), repository.inProgressSession()) {
            program, sessions, exercises, inProgress ->
        World(program, sessions, exercises, inProgress)
    }

    private data class World(
        val program: Program?,
        val sessions: List<Session>,
        val exercises: List<Exercise>,
        val inProgress: Session?,
    )

    val state: StateFlow<TodayState> =
        combine(world, repository.hasPendingWrites(), inputs) { world, pending, inputs -> build(world, pending, inputs) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, TodayState(today = today.value))

    private fun build(world: World, pending: Boolean, inputs: Inputs): TodayState {
        val program = world.program
        val base = TodayState(today = inputs.today, pendingSync = pending, programName = program?.name)
        val inProgress = world.inProgress
        if (inProgress != null) {
            val sets = inProgress.entries.flatMap { it.sets }
            return base.copy(
                content = TodayContent.InProgress(
                    sessionId = inProgress.id,
                    letter = inProgress.workoutLetter,
                    name = inProgress.workoutName,
                    startedAt = LocalDateTime.ofInstant(inProgress.startedAt, clock.zone),
                    doneSets = sets.count { it.done },
                    totalSets = sets.size,
                ),
            )
        }
        if (program == null) return base.copy(content = TodayContent.NoProgram())
        val suggested = NextWorkout.suggest(program, world.sessions)
            ?: return base.copy(content = TodayContent.NoProgram(emptyProgram = true))
        val selected = program.workouts.firstOrNull { it.id == inputs.pickedId } ?: suggested
        val names = world.exercises.associate { it.id to it.name }
        val manual = selected.id != suggested.id
        return base.copy(
            content = TodayContent.Choose(
                programId = program.id,
                workouts = program.workouts.map { WorkoutOption(it.id, it.letter, it.name) },
                suggestedId = suggested.id,
                selectedId = selected.id,
                lastDone = world.sessions
                    .filter { it.status == SessionStatus.DONE && it.workoutId == selected.id }
                    .maxOfOrNull { it.date },
                goals = selected.items.map { Goal(names[it.exerciseId].orEmpty(), it.sets, it.reps) },
                nextAfter = if (manual) {
                    NextWorkout.nextAfter(program, selected.id)?.let { WorkoutOption(it.id, it.letter, it.name) }
                } else {
                    null
                },
                date = inputs.pickedDate?.takeIf { !it.isAfter(inputs.today) } ?: inputs.today,
                starting = inputs.starting,
            ),
        )
    }

    /** Selects a workout tile. Picking the suggested one returns to "in turn". */
    fun pick(workoutId: String) {
        pickedId.value = workoutId
    }

    /** Sets the session date; future dates are ignored. */
    fun pickDate(date: LocalDate) {
        if (date.isAfter(today.value)) return
        pickedDate.value = date.takeIf { it != today.value }
    }

    /** Re-reads the current date (the screen comes back after midnight). */
    fun refreshToday() {
        today.value = LocalDate.now(clock)
    }

    /** Starts the selected workout on the selected date and hands the new session id to [onStarted]. */
    fun start(onStarted: (String) -> Unit) {
        val choose = state.value.content as? TodayContent.Choose ?: return
        if (starting.value) return
        starting.value = true
        viewModelScope.launch {
            try {
                val program = repository.programs().first().firstOrNull { it.id == choose.programId } ?: return@launch
                val workout = program.workouts.firstOrNull { it.id == choose.selectedId } ?: return@launch
                val id = repository.startSession(program.id, workout, choose.date)
                pickedId.value = null
                pickedDate.value = null
                onStarted(id)
            } finally {
                starting.value = false
            }
        }
    }
}
