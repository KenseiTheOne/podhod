package dev.podhod.app.ui.workout

import androidx.lifecycle.ViewModelStore
import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Format
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.SetEntry
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {

    private val zone = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 12, 4)
    private val clock = Clock.fixed(today.atTime(12, 0).atZone(zone).toInstant(), zone)

    /** Counts session writes on top of the in-memory repository; with [gate], finishing waits for it. */
    private class CountingRepository(val inner: InMemoryWorkoutRepository) : WorkoutRepository by inner {
        var writes = 0
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun updateSession(session: Session) {
            writes++
            inner.updateSession(session)
        }
        override suspend fun finishSession(sessionId: String) {
            gate?.await()
            inner.finishSession(sessionId)
        }
    }

    private lateinit var repo: CountingRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repo = CountingRepository(InMemoryWorkoutRepository.seeded(clock))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Starts today's suggestion (B) and opens it. */
    private suspend fun TestScope.open(): Pair<WorkoutViewModel, String> {
        val program = repo.programs().first().single()
        val id = repo.startSession(program.id, program.workouts[1], today)
        return WorkoutViewModel(repo, id, this) to id
    }

    private suspend fun stored(id: String): Session = repo.session(id).first()!!

    @Test
    fun `opens the session with last time from history`() = runTest {
        val (vm, _) = open()

        val state = vm.state.value
        assertFalse(state.loading)
        assertEquals("B", state.letter)
        assertEquals("Спина и бицепс", state.name)
        assertEquals(4, state.exercises.size)
        assertEquals(0, state.doneCount)
        assertEquals(12, state.totalCount)
        val deadlift = state.exercises.first()
        assertEquals("Становая тяга", deadlift.name)
        assertEquals("100×5 · 100×5 · 100×4", deadlift.last)
        assertEquals(listOf(SetEntry(100.0, 5), SetEntry(100.0, 5), SetEntry(100.0, 4)), deadlift.sets)
    }

    @Test
    fun `toggle, typed weight and reps stepper edit sets, reps floor at zero`() = runTest {
        val (vm, _) = open()

        vm.toggleSet(0, 1)
        vm.setKg(0, 0, 102.5)
        vm.changeReps(0, 0, 1)
        vm.setKg(1, 0, 1.25) // pull-ups start at 5 kg

        val sets = vm.state.value.exercises
        assertTrue(sets[0].sets[1].done)
        assertEquals(SetEntry(102.5, 6), sets[0].sets[0])
        assertEquals(1.25, sets[1].sets[0].kg, 0.0)

        vm.setKg(1, 0, 0.0)
        assertEquals(0.0, vm.state.value.exercises[1].sets[0].kg, 0.0)
        repeat(10) { vm.changeReps(1, 0, -1) }
        assertEquals(0, vm.state.value.exercises[1].sets[0].reps)
        vm.toggleSet(0, 1)
        assertFalse(vm.state.value.exercises[0].sets[1].done)
    }

    @Test
    fun `typed weight is kept within 0 and the maximum and rounded to hundredths`() = runTest {
        val (vm, _) = open()

        vm.setKg(0, 0, -5.0)
        assertEquals(0.0, vm.state.value.exercises[0].sets[0].kg, 0.0)
        vm.setKg(0, 0, 5_000.0)
        assertEquals(Format.MAX_KG, vm.state.value.exercises[0].sets[0].kg, 0.0)
        vm.setKg(0, 0, 0.1 + 0.2)
        assertEquals(0.3, vm.state.value.exercises[0].sets[0].kg, 0.0)
    }

    @Test
    fun `typed reps set the count, kept within 0 and the maximum`() = runTest {
        val (vm, id) = open()

        vm.setReps(0, 0, 12)
        assertEquals(SetEntry(100.0, 12), vm.state.value.exercises[0].sets[0])
        vm.setReps(0, 1, 0)
        assertEquals(0, vm.state.value.exercises[0].sets[1].reps)
        vm.setReps(0, 2, -3)
        assertEquals(0, vm.state.value.exercises[0].sets[2].reps)
        vm.setReps(1, 0, 5_000)
        assertEquals(Format.MAX_REPS, vm.state.value.exercises[1].sets[0].reps)
        vm.setReps(0, 9, 10) // no such set
        assertEquals(3, vm.state.value.exercises[0].sets.size)

        advanceTimeBy(WorkoutViewModel.SAVE_DEBOUNCE_MS + 1)
        assertEquals(12, stored(id).entries[0].sets[0].reps)
    }

    @Test
    fun `reps stepper stops at the maximum`() = runTest {
        val (vm, _) = open()

        vm.setReps(0, 0, Format.MAX_REPS)
        vm.changeReps(0, 0, 1)

        assertEquals(Format.MAX_REPS, vm.state.value.exercises[0].sets[0].reps)
    }

    @Test
    fun `typing the same reps again schedules no write`() = runTest {
        val (vm, _) = open()

        vm.setReps(0, 0, 5) // deadlift is already 5 reps
        advanceTimeBy(10_000)

        assertEquals(0, repo.writes)
    }

    @Test
    fun `done and total counts for the finish question`() = runTest {
        val (vm, _) = open()

        vm.toggleSet(0, 0)
        vm.toggleSet(0, 1)
        vm.toggleSet(2, 0)
        vm.addSet(3)

        val state = vm.state.value
        assertEquals(3, state.doneCount)
        assertEquals(13, state.totalCount)
    }

    @Test
    fun `setting the same weight again schedules no write`() = runTest {
        val (vm, _) = open()

        vm.setKg(0, 0, 100.0) // deadlift is already 100 kg
        advanceTimeBy(10_000)

        assertEquals(0, repo.writes)
    }

    @Test
    fun `weight of a set that is not there is ignored`() = runTest {
        val (vm, _) = open()
        val before = vm.state.value.exercises

        vm.setKg(0, 9, 50.0)
        vm.setKg(9, 0, 50.0)

        assertEquals(before, vm.state.value.exercises)
    }

    @Test
    fun `add set copies the last one under a new key`() = runTest {
        val (vm, _) = open()
        val keys = vm.state.value.exercises[0].setKeys

        vm.addSet(0)

        val deadlift = vm.state.value.exercises[0]
        assertEquals(SetEntry(100.0, 4), deadlift.sets[3])
        assertEquals(4, deadlift.setKeys.size)
        assertEquals(keys, deadlift.setKeys.take(3))
        assertFalse(deadlift.setKeys[3] in keys)
    }

    @Test
    fun `every exercise and set has its own key, also an exercise added twice`() = runTest {
        val (vm, _) = open()

        vm.addExercise("seed-squat")
        vm.addExercise("seed-squat")

        val exercises = vm.state.value.exercises
        assertEquals(exercises.size, exercises.map { it.key }.toSet().size)
        val setKeys = exercises.flatMap { it.setKeys }
        assertEquals(exercises.sumOf { it.sets.size }, setKeys.toSet().size)
    }

    @Test
    fun `moving an exercise reorders this session only and keeps its key`() = runTest {
        val (vm, id) = open()
        val program = repo.programs().first().single()
        vm.setKg(0, 0, 105.0)
        val deadlift = vm.state.value.exercises[0]

        vm.moveExercise(0, 2)

        val names = vm.state.value.exercises.map { it.name }
        assertEquals(listOf("Подтягивания", "Тяга штанги в наклоне", "Становая тяга"), names.take(3))
        assertEquals(deadlift, vm.state.value.exercises[2])
        advanceTimeBy(WorkoutViewModel.SAVE_DEBOUNCE_MS + 1)
        val stored = stored(id).entries
        assertEquals(names, stored.map { it.exerciseName })
        assertEquals(105.0, stored[2].sets[0].kg, 0.0)
        assertEquals(program, repo.programs().first().single())

        vm.moveExercise(2, 0)
        assertEquals("Становая тяга", vm.state.value.exercises[0].name)
    }

    @Test
    fun `moving an exercise out of range or to its own place changes nothing`() = runTest {
        val (vm, _) = open()
        val before = vm.state.value.exercises

        vm.moveExercise(1, 1)
        vm.moveExercise(-1, 0)
        vm.moveExercise(0, 4)
        vm.moveExercise(9, 0)
        advanceTimeBy(10_000)

        assertEquals(before, vm.state.value.exercises)
        assertEquals(0, repo.writes)
    }

    @Test
    fun `moving a set reorders the exercise's sets with their keys and is saved`() = runTest {
        val (vm, id) = open()
        vm.toggleSet(0, 2)
        val before = vm.state.value.exercises[0]

        vm.moveSet(0, 2, 0)

        val deadlift = vm.state.value.exercises[0]
        assertEquals(listOf(SetEntry(100.0, 4, done = true), SetEntry(100.0, 5), SetEntry(100.0, 5)), deadlift.sets)
        assertEquals(listOf(before.setKeys[2], before.setKeys[0], before.setKeys[1]), deadlift.setKeys)
        assertEquals(before.key, deadlift.key)
        advanceTimeBy(WorkoutViewModel.SAVE_DEBOUNCE_MS + 1)
        assertEquals(deadlift.sets, stored(id).entries[0].sets)

        vm.moveSet(0, 0, 1)
        assertEquals(SetEntry(100.0, 4, done = true), vm.state.value.exercises[0].sets[1])
    }

    @Test
    fun `moving a set out of range or to its own place changes nothing`() = runTest {
        val (vm, _) = open()
        val before = vm.state.value.exercises

        vm.moveSet(0, 1, 1)
        vm.moveSet(0, 0, 3)
        vm.moveSet(0, -1, 0)
        vm.moveSet(9, 0, 1)
        advanceTimeBy(10_000)

        assertEquals(before, vm.state.value.exercises)
        assertEquals(0, repo.writes)
    }

    @Test
    fun `removing a set drops its key`() = runTest {
        val (vm, _) = open()
        val keys = vm.state.value.exercises[0].setKeys

        vm.removeSet(0, 1)

        assertEquals(listOf(keys[0], keys[2]), vm.state.value.exercises[0].setKeys)
    }

    @Test
    fun `removing a middle set moves the later sets up and is saved`() = runTest {
        val (vm, id) = open()
        vm.setKg(0, 2, 90.0)

        vm.removeSet(0, 1)

        assertEquals(listOf(SetEntry(100.0, 5), SetEntry(90.0, 4)), vm.state.value.exercises[0].sets)
        advanceTimeBy(WorkoutViewModel.SAVE_DEBOUNCE_MS + 1)
        assertEquals(listOf(SetEntry(100.0, 5), SetEntry(90.0, 4)), stored(id).entries[0].sets)
    }

    @Test
    fun `removing a marked set takes it out of the done count`() = runTest {
        val (vm, _) = open()
        vm.toggleSet(0, 0)
        vm.toggleSet(0, 1)
        assertEquals(2, vm.state.value.doneCount)

        vm.removeSet(0, 0)

        assertEquals(1, vm.state.value.doneCount)
        assertEquals(11, vm.state.value.totalCount)
        assertEquals(listOf(SetEntry(100.0, 5, done = true), SetEntry(100.0, 4)), vm.state.value.exercises[0].sets)
    }

    @Test
    fun `removing the only set of an exercise removes the exercise`() = runTest {
        val (vm, id) = open()
        vm.removeSet(0, 2)
        vm.removeSet(0, 1)
        assertEquals(1, vm.state.value.exercises[0].sets.size)

        vm.removeSet(0, 0)

        assertEquals(3, vm.state.value.exercises.size)
        assertEquals("Подтягивания", vm.state.value.exercises[0].name)
        advanceTimeBy(WorkoutViewModel.SAVE_DEBOUNCE_MS + 1)
        assertEquals(3, stored(id).entries.size)
    }

    @Test
    fun `removing a set that is not there changes nothing`() = runTest {
        val (vm, _) = open()
        val before = vm.state.value.exercises

        vm.removeSet(0, 3)
        vm.removeSet(9, 0)
        advanceTimeBy(10_000)

        assertEquals(before, vm.state.value.exercises)
        assertEquals(0, repo.writes)
    }

    @Test
    fun `added exercise is prefilled from its history with a 3 x 8 plan`() = runTest {
        val (vm, id) = open()

        vm.addExercise("seed-squat")

        val squat = vm.state.value.exercises.last()
        assertEquals("Приседания", squat.name)
        assertEquals(3, squat.sets.size)
        assertTrue(squat.sets.all { it.kg == 90.0 && !it.done })
        assertEquals("90×8 · 90×8 · 90×8", squat.last)
        advanceTimeBy(WorkoutViewModel.SAVE_DEBOUNCE_MS + 1)
        assertEquals("seed-squat", stored(id).entries.last().exerciseId)
    }

    @Test
    fun `edits are written once after the debounce`() = runTest {
        val (vm, id) = open()

        vm.toggleSet(0, 0)
        vm.setKg(0, 0, 102.0)
        vm.setKg(0, 0, 102.5) // typed "102,5" one character at a time
        vm.changeReps(0, 1, 1)
        advanceTimeBy(WorkoutViewModel.SAVE_DEBOUNCE_MS - 1)
        assertEquals(0, repo.writes)

        advanceTimeBy(2)
        assertEquals(1, repo.writes)
        val sets = stored(id).entries[0].sets
        assertEquals(SetEntry(102.5, 5, done = true), sets[0])
        assertEquals(6, sets[1].reps)

        advanceTimeBy(10_000)
        assertEquals(1, repo.writes)
    }

    @Test
    fun `flush writes the pending edit at once`() = runTest {
        val (vm, id) = open()

        vm.toggleSet(0, 0)
        vm.flush()

        assertEquals(1, repo.writes)
        assertTrue(stored(id).entries[0].sets[0].done)
        advanceTimeBy(10_000)
        assertEquals(1, repo.writes)
    }

    @Test
    fun `clearing the view model writes the pending edit`() = runTest {
        val (vm, id) = open()
        val store = ViewModelStore()
        store.put("workout", vm)

        vm.toggleSet(2, 2)
        store.clear()

        assertEquals(1, repo.writes)
        assertTrue(stored(id).entries[2].sets[2].done)
    }

    @Test
    fun `completing an exercise shows the toast until timeout or the next action`() = runTest {
        val (vm, _) = open()

        vm.toggleSet(0, 0)
        vm.toggleSet(0, 1)
        assertNull(vm.state.value.toast)
        vm.toggleSet(0, 2)
        assertEquals(WorkoutToast("Становая тяга", 3), vm.state.value.toast)

        advanceTimeBy(WorkoutViewModel.TOAST_MS + 1)
        runCurrent()
        assertNull(vm.state.value.toast)

        vm.toggleSet(0, 2)
        vm.toggleSet(0, 2)
        assertEquals(WorkoutToast("Становая тяга", 3), vm.state.value.toast)
        vm.setKg(1, 0, 7.5)
        assertNull(vm.state.value.toast)
    }

    @Test
    fun `finish saves edits and marks the session done`() = runTest {
        val (vm, id) = open()
        var finished = false

        vm.toggleSet(0, 0)
        vm.finish { finished = true }

        assertTrue(finished)
        val session = stored(id)
        assertEquals(SessionStatus.DONE, session.status)
        assertTrue(session.entries[0].sets[0].done)
        assertNull(repo.inProgressSession().first())

        vm.toggleSet(0, 1)
        advanceTimeBy(10_000)
        assertFalse(stored(id).entries[0].sets[1].done)
    }

    @Test
    fun `finish calls back only once the repository has taken the writes`() = runTest {
        val (vm, id) = open()
        val gate = CompletableDeferred<Unit>()
        repo.gate = gate
        var finished = false

        vm.toggleSet(0, 0)
        vm.finish { finished = true }
        runCurrent()
        assertFalse(finished)

        gate.complete(Unit)
        runCurrent()
        assertTrue(finished)
        assertEquals(SessionStatus.DONE, stored(id).status)
    }

    @Test
    fun `complete saves the session, marks it done, then raises success`() = runTest {
        val (vm, id) = open()
        val gate = CompletableDeferred<Unit>()
        repo.gate = gate
        vm.state.value.exercises.forEachIndexed { e, ex -> ex.sets.indices.forEach { vm.toggleSet(e, it) } }
        assertTrue(vm.state.value.allDone)

        vm.complete()
        runCurrent()
        assertFalse(vm.state.value.success)

        gate.complete(Unit)
        runCurrent()
        assertTrue(vm.state.value.success)
        val session = stored(id)
        assertEquals(SessionStatus.DONE, session.status)
        assertTrue(session.entries.all { e -> e.sets.all { it.done } })

        vm.complete() // a second press does nothing more
        assertEquals(1, repo.writes)
    }

    @Test
    fun `all done needs every set done and at least one set`() = runTest {
        val (vm, _) = open()
        assertFalse(vm.state.value.allDone)
        assertFalse(WorkoutState(loading = false).allDone)

        vm.state.value.exercises.forEachIndexed { e, ex -> ex.sets.indices.forEach { vm.toggleSet(e, it) } }
        assertTrue(vm.state.value.allDone)
        vm.toggleSet(3, 0)
        assertFalse(vm.state.value.allDone)
    }

    @Test
    fun `cancel deletes the session`() = runTest {
        val (vm, id) = open()
        var closed = false

        vm.toggleSet(0, 0)
        vm.cancel { closed = true }
        advanceTimeBy(10_000)

        assertTrue(closed)
        assertNull(repo.session(id).first())
        assertEquals(0, repo.writes)
    }

    @Test
    fun `a finished session opens without last time and stays done`() = runTest {
        val (first, id) = open()
        first.finish {}

        val vm = WorkoutViewModel(repo, id, this)
        assertTrue(vm.state.value.finished)
        assertTrue(vm.state.value.exercises.all { it.last == null })
    }

    @Test
    fun `missing session is reported`() = runTest {
        val vm = WorkoutViewModel(repo, "nope", this)

        assertTrue(vm.state.value.missing)
    }
}
