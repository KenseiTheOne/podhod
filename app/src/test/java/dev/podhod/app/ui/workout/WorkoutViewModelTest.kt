package dev.podhod.app.ui.workout

import androidx.lifecycle.ViewModelStore
import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.SetEntry
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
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

    /** Counts session writes on top of the in-memory repository. */
    private class CountingRepository(val inner: InMemoryWorkoutRepository) : WorkoutRepository by inner {
        var writes = 0
        override suspend fun updateSession(session: Session) {
            writes++
            inner.updateSession(session)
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
    fun `toggle and steppers edit sets with the weight step and floors at zero`() = runTest {
        val (vm, _) = open()

        vm.toggleSet(0, 1)
        vm.changeKg(0, 0, 1)
        vm.changeReps(0, 0, 1)
        vm.changeKg(1, 0, -1) // pull-ups start at 5 kg

        val sets = vm.state.value.exercises
        assertTrue(sets[0].sets[1].done)
        assertEquals(SetEntry(102.5, 6), sets[0].sets[0])
        assertEquals(2.5, sets[1].sets[0].kg, 0.0)

        vm.changeKg(1, 0, -1)
        vm.changeKg(1, 0, -1)
        assertEquals(0.0, vm.state.value.exercises[1].sets[0].kg, 0.0)
        repeat(10) { vm.changeReps(1, 0, -1) }
        assertEquals(0, vm.state.value.exercises[1].sets[0].reps)
        vm.toggleSet(0, 1)
        assertFalse(vm.state.value.exercises[0].sets[1].done)
    }

    @Test
    fun `weight step comes from settings`() = runTest {
        val (vm, _) = open()
        repo.setWeightStep(5.0)

        vm.changeKg(0, 0, 1)

        assertEquals(105.0, vm.state.value.exercises[0].sets[0].kg, 0.0)
    }

    @Test
    fun `add set copies the last one and remove drops it, then the exercise`() = runTest {
        val (vm, _) = open()

        vm.addSet(0)
        assertEquals(SetEntry(100.0, 4), vm.state.value.exercises[0].sets[3])

        vm.removeLast(0)
        assertEquals(3, vm.state.value.exercises[0].sets.size)
        vm.removeLast(0)
        vm.removeLast(0)
        assertEquals(1, vm.state.value.exercises[0].sets.size)
        vm.removeLast(0)
        assertEquals(3, vm.state.value.exercises.size)
        assertEquals("Подтягивания", vm.state.value.exercises[0].name)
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
        vm.changeKg(0, 0, 1)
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
        vm.changeKg(1, 0, 1)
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
