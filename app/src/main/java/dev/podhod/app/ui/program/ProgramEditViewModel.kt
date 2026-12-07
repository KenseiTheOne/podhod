package dev.podhod.app.ui.program

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Workout
import dev.podhod.app.domain.WorkoutItem
import dev.podhod.app.domain.letterFor
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** One planned exercise as the editor shows it. */
data class PlanItem(
    val exerciseId: String,
    val name: String?,
    val sets: Int,
    val reps: Int,
)

data class WorkoutDraft(
    val id: String,
    val letter: String,
    val name: String,
    val items: List<PlanItem>,
)

data class ProgramEditState(
    val loading: Boolean = true,
    /** The program id was given but no such program exists. */
    val missing: Boolean = false,
    val name: String = "",
    val workouts: List<WorkoutDraft> = emptyList(),
    /** The one workout shown open; `null` when all are collapsed. */
    val expandedId: String? = null,
    /** The workout whose name is being edited (always the open one). */
    val renamingId: String? = null,
    val isActive: Boolean = false,
    val archived: Boolean = false,
) {
    /** Letter the next added workout gets. */
    val nextLetter: String get() = letterFor(workouts.size)
}

/**
 * Edits one program. Every change is kept in a local draft and written with [WorkoutRepository.saveProgram] after
 * [SAVE_DEBOUNCE_MS] of quiet, and at once by [flush] (leaving the screen, going to the background).
 *
 * @param programId `null` for a new program: it starts as [defaultProgramName] with one empty workout and is
 *   created by its first save, becoming the active program if there is none.
 * @param saveScope where writes run; it outlives the screen so the last save is not lost when it closes.
 */
class ProgramEditViewModel(
    private val repository: WorkoutRepository,
    programId: String?,
    private val saveScope: CoroutineScope,
    private val defaultProgramName: String,
    private val defaultWorkoutName: String,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private data class Ui(
        val loading: Boolean,
        val missing: Boolean = false,
        val expandedId: String? = null,
        val renamingId: String? = null,
    )

    private val draft = MutableStateFlow<Program?>(null)
    private val ui = MutableStateFlow(Ui(loading = true))
    private val dirty = AtomicBoolean(false)
    private val saveLock = Mutex()
    private var debounceJob: Job? = null

    /** The workout that receives the exercise coming back from the picker. */
    private var pickTargetId: String? = null

    val state: StateFlow<ProgramEditState> =
        combine(draft, ui, repository.exercises(), repository.settings()) { program, ui, exercises, settings ->
            if (program == null) {
                ProgramEditState(loading = ui.loading, missing = ui.missing)
            } else {
                val names = exercises.associate { it.id to it.name }
                ProgramEditState(
                    loading = false,
                    name = program.name,
                    workouts = program.workouts.map { w ->
                        WorkoutDraft(w.id, w.letter, w.name, w.items.map { PlanItem(it.exerciseId, names[it.exerciseId], it.sets, it.reps) })
                    },
                    expandedId = ui.expandedId,
                    renamingId = ui.renamingId,
                    isActive = program.id.isNotBlank() && !program.archived && settings.activeProgramId == program.id,
                    archived = program.archived,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ProgramEditState())

    init {
        if (programId == null) {
            val first = Workout(id = newId(), name = defaultWorkoutName, letter = letterFor(0), items = emptyList())
            draft.value = Program(id = "", name = defaultProgramName, workouts = listOf(first))
            ui.value = Ui(loading = false, expandedId = first.id)
        } else {
            viewModelScope.launch {
                val program = withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                    repository.programs().first { list -> list.any { it.id == programId } }
                }?.first { it.id == programId }
                if (program == null) {
                    ui.value = Ui(loading = false, missing = true)
                } else {
                    draft.value = program
                    ui.value = Ui(loading = false)
                }
            }
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Expanding and renaming

    fun toggleExpanded(workoutId: String) {
        ui.update { if (it.expandedId == workoutId) it.copy(expandedId = null, renamingId = null) else it.copy(expandedId = workoutId, renamingId = null) }
    }

    fun startRename(workoutId: String) {
        ui.update { it.copy(expandedId = workoutId, renamingId = workoutId) }
    }

    fun finishRename() {
        ui.update { it.copy(renamingId = null) }
        // An emptied name falls back to the default one rather than leaving a nameless workout.
        val id = ui.value.expandedId ?: return
        if (draft.value?.workouts?.firstOrNull { it.id == id }?.name?.isBlank() == true) {
            renameWorkout(id, defaultWorkoutName)
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Edits

    fun rename(name: String) = change { it.copy(name = name) }

    fun renameWorkout(workoutId: String, name: String) = changeWorkout(workoutId) { it.copy(name = name) }

    fun addWorkout() {
        val workout = Workout(id = newId(), name = defaultWorkoutName, letter = "", items = emptyList())
        change { it.copy(workouts = it.workouts + workout) }
        ui.update { it.copy(expandedId = workout.id, renamingId = null) }
    }

    fun deleteWorkout(workoutId: String) {
        change { p -> p.copy(workouts = p.workouts.filterNot { it.id == workoutId }) }
        ui.update { if (it.expandedId == workoutId) it.copy(expandedId = null, renamingId = null) else it }
    }

    /** Moves the workout at [from] to position [to]; letters follow the new order. */
    fun moveWorkout(from: Int, to: Int) {
        val size = draft.value?.workouts?.size ?: return
        if (from == to || from !in 0 until size || to !in 0 until size) return
        change { p -> p.copy(workouts = p.workouts.toMutableList().apply { add(to, removeAt(from)) }) }
    }

    /** Remembers which workout asked for an exercise, before the picker opens. */
    fun beginPick(workoutId: String) {
        pickTargetId = workoutId
    }

    /**
     * Adds an exercise chosen in the picker to the workout that asked for it (or the open one) with the default
     * 3 × 8 plan. An exercise already in that workout is not added twice.
     */
    fun addPickedExercise(exerciseId: String) {
        val workouts = draft.value?.workouts ?: return
        val target = listOfNotNull(pickTargetId, ui.value.expandedId, workouts.lastOrNull()?.id)
            .firstOrNull { id -> workouts.any { it.id == id } } ?: return
        pickTargetId = null
        changeWorkout(target) { w ->
            if (w.items.any { it.exerciseId == exerciseId }) w else w.copy(items = w.items + WorkoutItem(exerciseId, DEFAULT_SETS, DEFAULT_REPS))
        }
        ui.update { it.copy(expandedId = target) }
    }

    fun removeExercise(workoutId: String, index: Int) = changeWorkout(workoutId) { w ->
        if (index in w.items.indices) w.copy(items = w.items.toMutableList().apply { removeAt(index) }) else w
    }

    /** Sets the plan of one exercise, clamped to 1–[MAX_SETS] sets and 1–[MAX_REPS] reps. */
    fun setPlan(workoutId: String, index: Int, sets: Int, reps: Int) = changeWorkout(workoutId) { w ->
        if (index !in w.items.indices) return@changeWorkout w
        val item = w.items[index].copy(sets = sets.coerceIn(1, MAX_SETS), reps = reps.coerceIn(1, MAX_REPS))
        w.copy(items = w.items.toMutableList().apply { set(index, item) })
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Program-level actions

    /** Makes this program the active one, bringing it back from the archive if needed. */
    fun makeActive() {
        val program = draft.value ?: return
        if (program.archived) draft.value = program.copy(archived = false)
        if (program.archived || program.id.isBlank()) dirty.set(true)
        debounceJob?.cancel()
        saveScope.launch {
            save()
            val id = draft.value?.id
            if (!id.isNullOrBlank()) repository.setActiveProgram(id)
        }
    }

    /** Archives the program; if it was the active one, no program stays active. The screen closes afterwards. */
    fun archive() {
        val program = draft.value ?: return
        debounceJob?.cancel()
        draft.value = program.copy(archived = true)
        // Never saved and untouched: there is nothing to archive.
        if (program.id.isBlank() && !dirty.get()) return
        dirty.set(true)
        saveScope.launch {
            save()
            val id = draft.value?.id
            if (!id.isNullOrBlank()) {
                repository.archiveProgram(id)
                if (repository.settings().first().activeProgramId == id) repository.setActiveProgram(null)
            }
        }
    }

    /** Writes pending changes now instead of after the debounce. */
    fun flush() {
        debounceJob?.cancel()
        if (dirty.get()) saveScope.launch { save() }
    }

    override fun onCleared() {
        flush()
    }

    // -----------------------------------------------------------------------------------------------------------------

    private fun change(transform: (Program) -> Program) {
        draft.update { p -> p?.let(transform)?.relabeled() }
        if (draft.value == null) return
        dirty.set(true)
        debounceJob?.cancel()
        debounceJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            saveScope.launch { save() }
        }
    }

    private fun changeWorkout(workoutId: String, transform: (Workout) -> Workout) = change { p ->
        p.copy(workouts = p.workouts.map { if (it.id == workoutId) transform(it) else it })
    }

    private suspend fun save() = saveLock.withLock {
        if (!dirty.getAndSet(false)) return@withLock
        val program = draft.value ?: return@withLock
        val id = repository.saveProgram(program)
        if (program.id.isBlank()) {
            draft.update { it?.copy(id = id) }
            if (!program.archived && repository.settings().first().activeProgramId == null) {
                repository.setActiveProgram(id)
            }
        }
    }

    private fun Program.relabeled(): Program =
        copy(workouts = workouts.mapIndexed { i, w -> if (w.letter == letterFor(i)) w else w.copy(letter = letterFor(i)) })

    companion object {
        const val SAVE_DEBOUNCE_MS = 500L
        const val DEFAULT_SETS = 3
        const val DEFAULT_REPS = 8
        const val MAX_SETS = 10
        const val MAX_REPS = 50
        private const val LOAD_TIMEOUT_MS = 5_000L
    }
}
