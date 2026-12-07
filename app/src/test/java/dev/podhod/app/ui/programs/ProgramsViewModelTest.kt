package dev.podhod.app.ui.programs

import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.data.SeedData
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Workout
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgramsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.of(2026, 12, 4)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `active program comes first with the queue suggestion and history stats`() = runTest(dispatcher) {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        repo.saveProgram(Program("reserve", "Фулбади", workouts = listOf(Workout("w1", "Всё тело", "", emptyList()))))
        repo.saveProgram(Program("old", "Старое", archived = true, workouts = emptyList()))
        val vm = ProgramsViewModel(repo, clock)

        val state = vm.state.first { !it.loading }

        assertEquals(listOf(SeedData.PROGRAM_ID, "reserve", "old"), state.programs.map { it.id })
        assertEquals(listOf(ProgramStatus.Active, ProgramStatus.Reserve, ProgramStatus.Archived), state.programs.map { it.status })
        val active = state.programs[0]
        assertEquals("seed-w-b", active.nextWorkoutId) // the seed history ends with A
        assertEquals(14, active.doneCount)
        assertEquals(today.minusDays(32), active.firstDate)
        assertEquals(listOf(4, 4, 4), active.workouts.map { it.exerciseCount })
        assertNull(state.programs[1].nextWorkoutId)
        assertEquals(0, state.programs[1].doneCount)
        assertEquals(12, state.exerciseCount)
        assertEquals(today, state.today)
    }

    @Test
    fun `dates of the current year omit the year`() {
        assertEquals("2 ноября", formatDay(LocalDate.of(2026, 11, 2), today))
        assertEquals("28 октября 2025", formatDay(LocalDate.of(2025, 10, 28), today))
    }
}
