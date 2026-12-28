package dev.podhod.app.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Entry
import dev.podhod.app.domain.Format
import dev.podhod.app.domain.Prefill
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.SetEntry
import dev.podhod.app.domain.WorkoutItem
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One exercise of the session as the screen shows it. */
data class ExerciseUi(
    val exerciseId: String,
    val name: String,
    /** "100×5 · 100×5 · 100×5" from the latest finished session with this exercise; `null` the first time. */
    val last: String?,
    val sets: List<SetEntry>,
    /**
     * Session-local identity, the list key of the exercise's panel. Unlike the index or the exercise id (an exercise
     * can be in a session twice), it stays with the exercise through moves and removals, so a weight being typed
     * stays in its field.
     */
    val key: Long = newUiKey(),
    /** The same identity for each set, in [sets] order. */
    val setKeys: List<Long> = sets.map { newUiKey() },
) {
    val done: Int get() = sets.count { it.done }
    val total: Int get() = sets.size
    val complete: Boolean get() = sets.isNotEmpty() && sets.all { it.done }
}

/** "[ СИСТЕМА ] <name>: цель выполнена n/n". */
data class WorkoutToast(val exerciseName: String, val sets: Int)

data class WorkoutState(
    val loading: Boolean = true,
    /** The session does not exist (deleted elsewhere). */
    val missing: Boolean = false,
    val letter: String = "",
    val name: String = "",
    /** The session was already finished when opened (edited from the calendar). */
    val finished: Boolean = false,
    val exercises: List<ExerciseUi> = emptyList(),
    val toast: WorkoutToast? = null,
    /** The session was just finished with every set done and saved: the "well done" window is up. */
    val success: Boolean = false,
) {
    val doneCount: Int get() = exercises.sumOf { it.done }
    val totalCount: Int get() = exercises.sumOf { it.total }

    /** Every set of the session is done (and there is at least one). */
    val allDone: Boolean get() = totalCount > 0 && doneCount == totalCount
}

private val uiKeys = AtomicLong()

/** A key no other exercise or set of this process has. */
internal fun newUiKey(): Long = uiKeys.incrementAndGet()

/** [list] with the element at [from] taken out and put back at [to]. */
private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

/**
 * Edits one session. Every change shows at once; the session document is written [SAVE_DEBOUNCE_MS] after the last
 * change, and right away on [flush] (screen goes to background) and when the view model is cleared.
 *
 * [writeScope] outlives the view model (the app scope), so the final write is not cancelled with [viewModelScope].
 */
class WorkoutViewModel(
    private val repository: WorkoutRepository,
    private val sessionId: String,
    private val writeScope: CoroutineScope,
) : ViewModel() {

    private val mutableState = MutableStateFlow(WorkoutState())
    val state: StateFlow<WorkoutState> = mutableState.asStateFlow()

    /** The session as loaded; entries are rebuilt from [state] on every write. */
    private var base: Session? = null
    private val loaded = CompletableDeferred<Boolean>()

    /** The session waiting to be written, if any. */
    private var pending: Session? = null
    private var saveJob: Job? = null
    private var toastJob: Job? = null

    /** Set once the session is finished or deleted: later edits are ignored. */
    private var closed = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val session = repository.session(sessionId).first()
        if (session == null) {
            mutableState.update { it.copy(loading = false, missing = true) }
            loaded.complete(false)
            return
        }
        val finished = session.status == SessionStatus.DONE
        // A finished session is its own "last time"; the line is only meaningful while training.
        val lasts = if (finished) {
            session.entries.map { null }
        } else {
            session.entries.map { entry -> viewModelScope.async { repository.lastEntry(entry.exerciseId)?.let(::describe) } }.awaitAll()
        }
        base = session
        mutableState.update {
            it.copy(
                loading = false,
                letter = session.workoutLetter,
                name = session.workoutName,
                finished = finished,
                exercises = session.entries.mapIndexed { i, entry -> ExerciseUi(entry.exerciseId, entry.exerciseName, lasts[i], entry.sets) },
            )
        }
        loaded.complete(true)
    }

    fun toggleSet(exercise: Int, set: Int) = editSet(exercise, set) { it.copy(done = !it.done) }

    /** Sets the weight typed for a set, kept within 0..[Format.MAX_KG]; the same weight again changes nothing. */
    fun setKg(exercise: Int, set: Int, kg: Double) {
        val value = roundKg(kg.coerceIn(0.0, Format.MAX_KG))
        if (mutableState.value.exercises.getOrNull(exercise)?.sets?.getOrNull(set)?.kg == value) return
        editSet(exercise, set) { it.copy(kg = value) }
    }

    /** − / + on the reps stepper, kept within 0..[Format.MAX_REPS]. */
    fun changeReps(exercise: Int, set: Int, delta: Int) =
        editSet(exercise, set) { it.copy(reps = (it.reps + delta).coerceIn(0, Format.MAX_REPS)) }

    /** Sets the reps typed for a set, kept within 0..[Format.MAX_REPS]; the same count again changes nothing. */
    fun setReps(exercise: Int, set: Int, reps: Int) {
        val value = reps.coerceIn(0, Format.MAX_REPS)
        if (mutableState.value.exercises.getOrNull(exercise)?.sets?.getOrNull(set)?.reps == value) return
        editSet(exercise, set) { it.copy(reps = value) }
    }

    /** Appends a set with the last set's weight and reps. */
    fun addSet(exercise: Int) = editExercise(exercise) { ex ->
        val last = ex.sets.lastOrNull()
        ex.copy(sets = ex.sets + SetEntry(kg = last?.kg ?: 0.0, reps = last?.reps ?: DEFAULT_REPS), setKeys = ex.setKeys + newUiKey())
    }

    /** Removes set [set]; the sets after it move up. With one set left, removes the exercise from this session. */
    fun removeSet(exercise: Int, set: Int) {
        val sets = mutableState.value.exercises.getOrNull(exercise)?.sets ?: return
        if (set !in sets.indices) return
        edit(exercise) { list ->
            val ex = list[exercise]
            if (ex.sets.size > 1) {
                val sets = ex.sets.toMutableList().apply { removeAt(set) }
                val keys = ex.setKeys.toMutableList().apply { if (set in indices) removeAt(set) }
                list.toMutableList().also { it[exercise] = ex.copy(sets = sets, setKeys = keys) }
            } else {
                list.toMutableList().also { it.removeAt(exercise) }
            }
        }
    }

    /**
     * Moves exercise [from] to position [to] in this session only (the program keeps its order). Out-of-range
     * indices and a move to the same place change nothing.
     */
    fun moveExercise(from: Int, to: Int) {
        val count = mutableState.value.exercises.size
        if (from == to || from !in 0 until count || to !in 0 until count) return
        edit(null) { it.moved(from, to) }
    }

    /** Moves set [from] of [exercise] to position [to]; the same rules as [moveExercise]. */
    fun moveSet(exercise: Int, from: Int, to: Int) {
        val count = mutableState.value.exercises.getOrNull(exercise)?.sets?.size ?: return
        if (from == to || from !in 0 until count || to !in 0 until count) return
        editExercise(exercise) { ex ->
            val keys = if (ex.setKeys.size == ex.sets.size) ex.setKeys.moved(from, to) else ex.sets.map { newUiKey() }
            ex.copy(sets = ex.sets.moved(from, to), setKeys = keys)
        }
    }

    /** Adds an exercise from the catalog with a default 3 × 8 plan, prefilled from its history. */
    fun addExercise(exerciseId: String) {
        viewModelScope.launch {
            if (!loaded.await() || closed) return@launch
            val exercise = repository.exercises().first().firstOrNull { it.id == exerciseId } ?: return@launch
            val last = repository.lastEntry(exerciseId)
            val sets = Prefill.build(WorkoutItem(exerciseId, DEFAULT_SETS, DEFAULT_REPS), last)
            edit(null) { it + ExerciseUi(exercise.id, exercise.name, last?.let(::describe), sets) }
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        mutableState.update { it.copy(toast = null) }
    }

    /** Writes the pending change now. */
    fun flush() {
        saveJob?.cancel()
        saveJob = null
        val session = pending ?: return
        pending = null
        // Undispatched: the write is handed to the repository before this call returns, keeping writes in order.
        writeScope.launch(start = CoroutineStart.UNDISPATCHED) { repository.updateSession(session) }
    }

    /**
     * Saves the session and marks it done (a session opened already finished is just saved), then, once the
     * repository has taken both writes, calls [onDone].
     */
    fun finish(onDone: () -> Unit) {
        if (closed || base == null) return
        closed = true
        saveJob?.cancel()
        val session = pending
        pending = null
        val write = writeScope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (session != null) repository.updateSession(session)
            repository.finishSession(sessionId)
        }
        // The write runs in the outliving scope; only the callback is tied to the screen.
        viewModelScope.launch {
            write.join()
            onDone()
        }
    }

    /** [finish] with every set done: once saved, raises [WorkoutState.success] instead of leaving the screen. */
    fun complete() = finish { mutableState.update { it.copy(success = true) } }

    /** Deletes the session (an accidental start), then calls [onDone]. */
    fun cancel(onDone: () -> Unit) {
        if (closed || base == null) return
        closed = true
        saveJob?.cancel()
        pending = null
        writeScope.launch(start = CoroutineStart.UNDISPATCHED) { repository.deleteSession(sessionId) }
        onDone()
    }

    override fun onCleared() {
        flush()
    }

    private fun editSet(exercise: Int, set: Int, transform: (SetEntry) -> SetEntry) = editExercise(exercise) { ex ->
        if (set !in ex.sets.indices) ex else ex.copy(sets = ex.sets.toMutableList().also { it[set] = transform(it[set]) })
    }

    private fun editExercise(exercise: Int, transform: (ExerciseUi) -> ExerciseUi) = edit(exercise) { list ->
        list.toMutableList().also { it[exercise] = transform(it[exercise]) }
    }

    /**
     * Applies [transform] to the exercise list, shows the toast when exercise [index] has just become complete
     * (any other change hides it), and schedules a write.
     */
    private fun edit(index: Int?, transform: (List<ExerciseUi>) -> List<ExerciseUi>) {
        if (closed || base == null) return
        val before = mutableState.value.exercises
        if (index != null && index !in before.indices) return
        val after = transform(before)
        val completed = index?.let { i ->
            after.getOrNull(i)?.takeIf { it.complete && before[i].complete.not() && it.exerciseId == before[i].exerciseId }
        }
        toastJob?.cancel()
        mutableState.update { it.copy(exercises = after, toast = completed?.let { ex -> WorkoutToast(ex.name, ex.total) }) }
        if (completed != null) {
            toastJob = viewModelScope.launch {
                delay(TOAST_MS)
                mutableState.update { it.copy(toast = null) }
            }
        }
        scheduleSave()
    }

    private fun scheduleSave() {
        val session = base ?: return
        pending = session.copy(
            entries = mutableState.value.exercises.map { Entry(it.exerciseId, it.name, it.sets) },
        )
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            saveJob = null
            flush()
        }
    }

    companion object {
        const val SAVE_DEBOUNCE_MS = 500L
        const val TOAST_MS = 3_000L
        private const val DEFAULT_SETS = 3
        private const val DEFAULT_REPS = 8

        /** "100×5 · 100×5 · 100×5". */
        fun describe(entry: Entry): String = entry.sets.joinToString(" · ") { "${Format.kg(it.kg)}×${it.reps}" }

        /** To hundredths, the precision a weight can be typed with. */
        private fun roundKg(kg: Double): Double = (kg * 100).roundToLong() / 100.0
    }
}
