package dev.podhod.app.ui.calendar

import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.domain.SessionStatus
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {

    private val zone = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 12, 4)
    private val clock = Clock.fixed(today.atTime(12, 0).atZone(zone).toInstant(), zone)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(repo: InMemoryWorkoutRepository = InMemoryWorkoutRepository.seeded(clock)): CalendarViewModel {
        val vm = CalendarViewModel(repo) { today }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    private fun CalendarState.cell(date: LocalDate) = cells.single { it.date == date }

    @Test
    fun `december 2026 grid starts on Monday, November 30`() {
        val days = CalendarState.gridDays(YearMonth.of(2026, 12))
        assertEquals(LocalDate.of(2026, 11, 30), days.first())
        assertEquals(DayOfWeek.MONDAY, days.first().dayOfWeek)
        assertEquals(LocalDate.of(2027, 1, 3), days.last())
        assertEquals(35, days.size)
    }

    @Test
    fun `seed days carry their letters, neighbours included`() = runTest {
        val state = viewModel().state.value

        assertEquals(YearMonth.of(2026, 12), state.month)
        assertEquals(listOf(DayLetter("A", true)), state.cell(LocalDate.of(2026, 12, 2)).letters)
        // The leading day of November keeps its letter (it is drawn dim).
        val nov30 = state.cell(LocalDate.of(2026, 11, 30))
        assertFalse(nov30.inMonth)
        assertEquals(listOf(DayLetter("C", true)), nov30.letters)
        assertTrue(state.cell(LocalDate.of(2026, 12, 3)).letters.isEmpty())
        assertTrue(state.cell(today).isToday)
        assertEquals(1, state.doneCount)
        assertFalse(state.canGoNext)
    }

    @Test
    fun `latest session day is selected and its panel lists done sets`() = runTest {
        val state = viewModel().state.value

        assertEquals(LocalDate.of(2026, 12, 2), state.selectedDate)
        val card = state.selectedSessions.single()
        assertEquals("A", card.letter)
        assertEquals("Грудь и трицепс", card.name)
        val bench = card.exercises.first()
        assertEquals("Жим лёжа", bench.name)
        assertEquals("80×8 · 80×8 · 80×8", bench.sets)
        assertEquals(3, bench.done)
        assertEquals(3, bench.total)
    }

    @Test
    fun `paging back shows November and lets go forward again`() = runTest {
        val vm = viewModel()
        vm.previousMonth()
        val state = vm.state.value

        assertEquals(YearMonth.of(2026, 11), state.month)
        assertEquals(13, state.doneCount)
        assertTrue(state.canGoNext)
        assertEquals(LocalDate.of(2026, 11, 30), state.selectedDate)
        assertEquals("C", state.cell(LocalDate.of(2026, 11, 2)).letters.single().letter)

        vm.nextMonth()
        vm.nextMonth() // beyond the current month: ignored
        assertEquals(YearMonth.of(2026, 12), vm.state.value.month)
    }

    @Test
    fun `day without a session has an empty panel`() = runTest {
        val vm = viewModel()
        vm.select(LocalDate.of(2026, 12, 3))
        val state = vm.state.value
        assertEquals(LocalDate.of(2026, 12, 3), state.selectedDate)
        assertTrue(state.selectedSessions.isEmpty())
        assertTrue(state.cell(LocalDate.of(2026, 12, 3)).isSelected)
    }

    @Test
    fun `delete asks first and then removes the session`() = runTest {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val vm = viewModel(repo)
        val card = vm.state.value.selectedSessions.single()

        vm.requestDelete(card)
        assertEquals(card, vm.state.value.pendingDelete)
        vm.dismissDelete()
        assertEquals(1, vm.state.value.doneCount)

        vm.requestDelete(card)
        vm.confirmDelete()
        val state = vm.state.value
        assertEquals(null, state.pendingDelete)
        assertEquals(0, state.doneCount)
        assertTrue(state.cell(LocalDate.of(2026, 12, 2)).letters.isEmpty())
        assertTrue(repo.sessionsInMonth(YearMonth.of(2026, 12)).first().isEmpty())
    }

    @Test
    fun `several sessions in a day show letters side by side, unfinished dim`() = runTest {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val program = repo.programs().first().single()
        val id = repo.startSession(program.id, program.workouts[1], LocalDate.of(2026, 12, 2))
        val state = viewModel(repo).state.value

        assertEquals(listOf(DayLetter("A", true), DayLetter("B", false)), state.cell(LocalDate.of(2026, 12, 2)).letters)
        assertEquals(1, state.doneCount) // only finished sessions count
        val unfinished = state.selectedSessions.single { it.id == id }
        assertFalse(unfinished.done)
        // Nothing marked done yet: all (prefilled) sets are listed.
        assertEquals(0, unfinished.exercises.first().done)
        assertEquals("100×5 · 100×5 · 100×4", unfinished.exercises.first().sets)
        assertEquals(SessionStatus.IN_PROGRESS, repo.session(id).first()!!.status)
    }
}
