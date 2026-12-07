package dev.podhod.app.ui.program

import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.data.SeedData
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Workout
import dev.podhod.app.domain.WorkoutItem
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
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
class ProgramEditViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC)
    private var ids = 0

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun seeded() = InMemoryWorkoutRepository.seeded(clock)

    private fun TestScope.editor(repo: InMemoryWorkoutRepository, programId: String?): ProgramEditViewModel {
        val vm = ProgramEditViewModel(repo, programId, this, "Новая программа", "Новая тренировка", newId = { "id-${++ids}" })
        advanceUntilIdle()
        return vm
    }

    private suspend fun InMemoryWorkoutRepository.program(id: String): Program = programs().first().first { it.id == id }

    @Test
    fun `loads an existing program with its workouts`() = runTest(dispatcher) {
        val vm = editor(seeded(), SeedData.PROGRAM_ID)
        val state = vm.state.value
        assertFalse(state.loading)
        assertEquals("Сплит A/B/C", state.name)
        assertEquals(listOf("A", "B", "C"), state.workouts.map { it.letter })
        assertEquals("Жим лёжа", state.workouts[0].items[0].name)
        assertTrue(state.isActive)
    }

    @Test
    fun `unknown program id shows the missing state`() = runTest(dispatcher) {
        val vm = editor(seeded(), "nope")
        assertTrue(vm.state.value.missing)
    }

    @Test
    fun `picked exercise goes to the workout that asked for it with a 3 x 8 plan and is saved after the debounce`() =
        runTest(dispatcher) {
            val repo = seeded()
            val vm = editor(repo, SeedData.PROGRAM_ID)
            val newExercise = repo.createExercise("Отжимания")
            advanceUntilIdle()

            vm.toggleExpanded("seed-w-a")
            vm.beginPick("seed-w-b")
            vm.addPickedExercise(newExercise.id)
            runCurrent()

            val b = vm.state.value.workouts.first { it.id == "seed-w-b" }
            assertEquals(PlanItem(newExercise.id, "Отжимания", 3, 8), b.items.last())
            assertEquals("seed-w-b", vm.state.value.expandedId)
            assertEquals(4, repo.program(SeedData.PROGRAM_ID).workouts[1].items.size) // not yet saved

            advanceTimeBy(ProgramEditViewModel.SAVE_DEBOUNCE_MS + 1)
            runCurrent()
            assertEquals(WorkoutItem(newExercise.id, 3, 8), repo.program(SeedData.PROGRAM_ID).workouts[1].items.last())
        }

    @Test
    fun `an exercise already in the workout is not added twice`() = runTest(dispatcher) {
        val repo = seeded()
        val vm = editor(repo, SeedData.PROGRAM_ID)
        vm.beginPick("seed-w-a")
        vm.addPickedExercise("seed-bench")
        advanceUntilIdle()
        assertEquals(4, vm.state.value.workouts[0].items.size)
    }

    @Test
    fun `removing an exercise is saved`() = runTest(dispatcher) {
        val repo = seeded()
        val vm = editor(repo, SeedData.PROGRAM_ID)
        vm.removeExercise("seed-w-c", 0)
        advanceUntilIdle()
        val saved = repo.program(SeedData.PROGRAM_ID).workouts[2].items.map { it.exerciseId }
        assertEquals(listOf("seed-rdl", "seed-ohp", "seed-lateral"), saved)
    }

    @Test
    fun `moving C above B swaps them and recomputes the letters`() = runTest(dispatcher) {
        val repo = seeded()
        val vm = editor(repo, SeedData.PROGRAM_ID)
        vm.moveWorkout(2, 1)
        runCurrent()
        assertEquals(listOf("seed-w-a", "seed-w-c", "seed-w-b"), vm.state.value.workouts.map { it.id })
        assertEquals(listOf("A", "B", "C"), vm.state.value.workouts.map { it.letter })

        advanceUntilIdle()
        val saved = repo.program(SeedData.PROGRAM_ID).workouts
        assertEquals(listOf("seed-w-a", "seed-w-c", "seed-w-b"), saved.map { it.id })
        assertEquals(listOf("A", "B", "C"), saved.map { it.letter })
    }

    @Test
    fun `out of range moves are ignored`() = runTest(dispatcher) {
        val vm = editor(seeded(), SeedData.PROGRAM_ID)
        vm.moveWorkout(0, 3)
        vm.moveWorkout(-1, 0)
        advanceUntilIdle()
        assertEquals(listOf("seed-w-a", "seed-w-b", "seed-w-c"), vm.state.value.workouts.map { it.id })
    }

    @Test
    fun `renaming the program and a workout is saved once after a burst of edits`() = runTest(dispatcher) {
        val repo = seeded()
        val vm = editor(repo, SeedData.PROGRAM_ID)
        vm.rename("Сплит")
        advanceTimeBy(200)
        vm.rename("Сплит 3×")
        vm.startRename("seed-w-b")
        vm.renameWorkout("seed-w-b", "Спина")
        advanceTimeBy(200)
        runCurrent()
        assertEquals("Сплит A/B/C", repo.program(SeedData.PROGRAM_ID).name) // debounce restarted on every edit

        advanceUntilIdle()
        val saved = repo.program(SeedData.PROGRAM_ID)
        assertEquals("Сплит 3×", saved.name)
        assertEquals("Спина", saved.workouts[1].name)
        assertEquals("seed-w-b", vm.state.value.renamingId)
        vm.finishRename()
        runCurrent()
        assertNull(vm.state.value.renamingId)
    }

    @Test
    fun `an emptied workout name falls back to the default one`() = runTest(dispatcher) {
        val vm = editor(seeded(), SeedData.PROGRAM_ID)
        vm.startRename("seed-w-a")
        vm.renameWorkout("seed-w-a", "  ")
        vm.finishRename()
        advanceUntilIdle()
        assertEquals("Новая тренировка", vm.state.value.workouts[0].name)
    }

    @Test
    fun `plan is clamped to 1-10 sets and 1-50 reps`() = runTest(dispatcher) {
        val repo = seeded()
        val vm = editor(repo, SeedData.PROGRAM_ID)
        vm.setPlan("seed-w-a", 0, 0, 99)
        advanceUntilIdle()
        assertEquals(WorkoutItem("seed-bench", 1, 50), repo.program(SeedData.PROGRAM_ID).workouts[0].items[0])
        vm.setPlan("seed-w-a", 0, 11, 5)
        advanceUntilIdle()
        assertEquals(WorkoutItem("seed-bench", 10, 5), repo.program(SeedData.PROGRAM_ID).workouts[0].items[0])
    }

    @Test
    fun `added workout gets the next letter and opens, deleting one relabels the rest`() = runTest(dispatcher) {
        val repo = seeded()
        val vm = editor(repo, SeedData.PROGRAM_ID)
        assertEquals("D", vm.state.value.nextLetter)
        vm.addWorkout()
        runCurrent()
        val added = vm.state.value.workouts.last()
        assertEquals("D", added.letter)
        assertEquals("Новая тренировка", added.name)
        assertEquals(added.id, vm.state.value.expandedId)

        vm.deleteWorkout("seed-w-a")
        advanceUntilIdle()
        assertEquals(listOf("A", "B", "C"), vm.state.value.workouts.map { it.letter })
        assertEquals(listOf("seed-w-b", "seed-w-c", added.id), repo.program(SeedData.PROGRAM_ID).workouts.map { it.id })
        assertNull(vm.state.value.expandedId.takeIf { it == "seed-w-a" })
    }

    @Test
    fun `only one workout is open at a time`() = runTest(dispatcher) {
        val vm = editor(seeded(), SeedData.PROGRAM_ID)
        vm.toggleExpanded("seed-w-a")
        vm.toggleExpanded("seed-w-b")
        runCurrent()
        assertEquals("seed-w-b", vm.state.value.expandedId)
        vm.toggleExpanded("seed-w-b")
        runCurrent()
        assertNull(vm.state.value.expandedId)
    }

    @Test
    fun `archiving the active program clears the active program`() = runTest(dispatcher) {
        val repo = seeded()
        val vm = editor(repo, SeedData.PROGRAM_ID)
        vm.rename("Старый сплит")
        vm.archive()
        advanceUntilIdle()
        val saved = repo.program(SeedData.PROGRAM_ID)
        assertTrue(saved.archived)
        assertEquals("Старый сплит", saved.name) // the pending edit is written first
        assertNull(repo.settings().first().activeProgramId)
    }

    @Test
    fun `archiving a reserve program keeps the active one`() = runTest(dispatcher) {
        val repo = seeded()
        val other = Program("other", "Фулбади", workouts = listOf(Workout("w", "Всё тело", "A", emptyList())))
        repo.saveProgram(other)
        val vm = editor(repo, "other")
        assertFalse(vm.state.value.isActive)
        vm.archive()
        advanceUntilIdle()
        assertTrue(repo.program("other").archived)
        assertEquals(SeedData.PROGRAM_ID, repo.settings().first().activeProgramId)
    }

    @Test
    fun `make active switches the active program and brings an archived one back`() = runTest(dispatcher) {
        val repo = seeded()
        repo.saveProgram(Program("other", "Фулбади", archived = true, workouts = emptyList()))
        val vm = editor(repo, "other")
        assertTrue(vm.state.value.archived)
        vm.makeActive()
        advanceUntilIdle()
        assertFalse(repo.program("other").archived)
        assertEquals("other", repo.settings().first().activeProgramId)
        assertTrue(vm.state.value.isActive)
    }

    @Test
    fun `new program starts with one open workout A and becomes active when none is`() = runTest(dispatcher) {
        val repo = InMemoryWorkoutRepository(
            SeedData.Snapshot(exercises = listOf(Exercise("e1", "Жим лёжа"))),
            clock,
            newId = { "repo-${++ids}" },
        )
        val vm = editor(repo, null)
        val start = vm.state.value
        assertEquals("Новая программа", start.name)
        assertEquals(listOf("A"), start.workouts.map { it.letter })
        assertEquals(start.workouts[0].id, start.expandedId)
        assertFalse(start.isActive)

        vm.addPickedExercise("e1")
        advanceUntilIdle()

        val programs = repo.programs().first()
        assertEquals(1, programs.size)
        assertEquals("Новая программа", programs[0].name)
        assertEquals(listOf(WorkoutItem("e1", 3, 8)), programs[0].workouts[0].items)
        assertEquals(programs[0].id, repo.settings().first().activeProgramId)
        assertTrue(vm.state.value.isActive)

        // Later saves update the same program rather than creating another one.
        vm.rename("Моя программа")
        advanceUntilIdle()
        assertEquals(listOf("Моя программа"), repo.programs().first().map { it.name })
    }

    @Test
    fun `new program does not take over an existing active program`() = runTest(dispatcher) {
        val repo = seeded()
        val vm = editor(repo, null)
        vm.rename("Вторая")
        advanceUntilIdle()
        assertEquals(2, repo.programs().first().size)
        assertEquals(SeedData.PROGRAM_ID, repo.settings().first().activeProgramId)
    }

    @Test
    fun `an untouched new program is not created`() = runTest(dispatcher) {
        val repo = InMemoryWorkoutRepository(clock = clock)
        val vm = editor(repo, null)
        vm.flush()
        advanceUntilIdle()
        assertTrue(repo.programs().first().isEmpty())
    }
}
