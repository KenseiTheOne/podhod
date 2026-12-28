package dev.podhod.app.ui.calendar

import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

    /** A clock the test moves by hand. */
    private inner class MutableClock(var now: LocalDateTime) : Clock() {
        override fun getZone(): ZoneId = this@CalendarViewModelTest.zone
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now.atZone(this@CalendarViewModelTest.zone).toInstant()
    }

    /** Holds back the sessions of every month subscribed to while [open] is `false`, like a slow first snapshot. */
    private class GatedRepository(private val inner: WorkoutRepository) : WorkoutRepository by inner {
        val open = MutableStateFlow(true)

        override fun sessionsInMonth(month: YearMonth): Flow<List<Session>> =
            inner.sessionsInMonth(month).onStart { open.first { it } }
    }

    /** A view model with a subscriber, as on screen; [seen] collects every state it shows. */
    private fun TestScope.viewModel(
        repo: WorkoutRepository = InMemoryWorkoutRepository.seeded(clock),
        now: Clock = clock,
        seen: MutableList<CalendarState>? = null,
    ): CalendarViewModel {
        val vm = CalendarViewModel(repo, now)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { seen?.add(it) } }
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
        assertEquals(listOf(DayLetter("A", SessionProgress.Complete)), state.cell(LocalDate.of(2026, 12, 2)).letters)
        // The leading day of November keeps its letter (it is drawn dim).
        val nov30 = state.cell(LocalDate.of(2026, 11, 30))
        assertFalse(nov30.inMonth)
        assertEquals(listOf(DayLetter("C", SessionProgress.Complete)), nov30.letters)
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
    fun `today jumps back to the current month from far away`() = runTest {
        val vm = viewModel()
        repeat(14) { vm.previousMonth() }
        vm.select(LocalDate.of(2025, 10, 7))
        assertEquals(YearMonth.of(2025, 10), vm.state.value.month)

        vm.goToToday()
        val state = vm.state.value

        assertEquals(YearMonth.of(2026, 12), state.month)
        assertFalse(state.canGoNext)
        assertEquals(LocalDate.of(2026, 12, 2), state.selectedDate) // the default day: latest with a session
    }

    @Test
    fun `days after today cannot be selected`() = runTest {
        val vm = viewModel()
        val before = vm.state.value.selectedDate

        vm.select(today.plusDays(1))

        assertEquals(before, vm.state.value.selectedDate)
        assertFalse(vm.state.value.cell(today.plusDays(1)).isSelectable)
        assertTrue(vm.state.value.cell(today).isSelectable)
    }

    @Test
    fun `today can be selected`() = runTest {
        val vm = viewModel()

        vm.select(today)

        assertEquals(today, vm.state.value.selectedDate)
        assertTrue(vm.state.value.cell(today).isSelected)
    }

    @Test
    fun `a session dated after today keeps its day selectable`() = runTest {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val program = repo.programs().first().single()
        val ahead = today.plusDays(2)
        repo.startSession(program.id, program.workouts[1], ahead)
        val vm = viewModel(repo)

        // The latest day with a session is the default one, and it is after today.
        assertEquals(ahead, vm.state.value.selectedDate)
        assertTrue(vm.state.value.cell(ahead).isSelectable)
        assertFalse(vm.state.value.cell(today.plusDays(1)).isSelectable)

        vm.select(today)
        assertEquals(today, vm.state.value.selectedDate)
        vm.select(ahead) // the way back to the session
        assertEquals(ahead, vm.state.value.selectedDate)
        assertEquals("B", vm.state.value.selectedSessions.single().letter)

        vm.select(today.plusDays(1)) // an empty day after today is still off limits
        assertEquals(ahead, vm.state.value.selectedDate)
    }

    @Test
    fun `refresh after midnight moves today and opens the new day`() = runTest {
        val clock = MutableClock(today.atTime(22, 0))
        val vm = viewModel(now = clock)
        val tomorrow = today.plusDays(1)
        assertFalse(vm.state.value.cell(tomorrow).isSelectable)

        clock.now = tomorrow.atTime(8, 0)
        vm.select(tomorrow) // the date has not been re-read yet: the grid still shows the day as closed
        assertFalse(vm.state.value.cell(tomorrow).isSelected)

        vm.refreshToday()
        val state = vm.state.value
        assertEquals(tomorrow, state.today)
        assertTrue(state.cell(tomorrow).isToday)
        assertTrue(state.cell(tomorrow).isSelectable)
        assertFalse(state.cell(today).isToday)

        vm.select(tomorrow)
        assertEquals(tomorrow, vm.state.value.selectedDate)
    }

    @Test
    fun `refresh in a new month allows paging forward to it`() = runTest {
        val clock = MutableClock(LocalDate.of(2026, 12, 31).atTime(22, 0))
        val vm = viewModel(now = clock)
        assertFalse(vm.state.value.canGoNext)

        clock.now = LocalDate.of(2027, 1, 1).atTime(8, 0)
        vm.nextMonth() // the date has not been re-read yet
        assertEquals(YearMonth.of(2026, 12), vm.state.value.month)

        vm.refreshToday()
        assertTrue(vm.state.value.canGoNext)

        vm.nextMonth()
        val state = vm.state.value
        assertEquals(YearMonth.of(2027, 1), state.month)
        assertFalse(state.canGoNext)
        assertEquals(LocalDate.of(2027, 1, 1), state.selectedDate)
    }

    @Test
    fun `today rolls over at midnight while the screen is shown`() = runTest {
        val clock = MutableClock(today.atTime(23, 59))
        val vm = viewModel(now = clock)
        val tomorrow = today.plusDays(1)

        clock.now = today.atTime(23, 59, 30)
        advanceTimeBy(30_000)
        assertEquals(today, vm.state.value.today) // not midnight yet

        clock.now = tomorrow.atTime(0, 0, 1)
        advanceTimeBy(31_000)
        assertEquals(tomorrow, vm.state.value.today)
        assertTrue(vm.state.value.cell(tomorrow).isToday)
        assertTrue(vm.state.value.cell(tomorrow).isSelectable)

        // And again a day later.
        clock.now = tomorrow.plusDays(1).atTime(0, 0, 1)
        advanceTimeBy(24 * 60 * 60 * 1000L)
        assertEquals(tomorrow.plusDays(1), vm.state.value.today)
    }

    @Test
    fun `paging keeps the shown month until the new one has loaded`() = runTest {
        val repo = GatedRepository(InMemoryWorkoutRepository.seeded(clock))
        val seen = mutableListOf<CalendarState>()
        val vm = viewModel(repo, seen = seen)
        vm.select(today)
        val december = vm.state.value

        repo.open.value = false
        vm.previousMonth()
        assertEquals(december, vm.state.value) // nothing changes on screen, the selection included

        vm.select(LocalDate.of(2026, 12, 3)) // a tap on the outgoing grid is dropped
        assertEquals(december, vm.state.value)

        repo.open.value = true
        val november = vm.state.value
        assertEquals(YearMonth.of(2026, 11), november.month)
        assertEquals(13, november.doneCount)
        assertEquals(LocalDate.of(2026, 11, 30), november.selectedDate) // the default day, not the dropped tap
        // November was never shown without its sessions.
        assertTrue(seen.filter { it.month == YearMonth.of(2026, 11) }.all { it.doneCount == 13 })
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

        assertEquals(
            listOf(DayLetter("A", SessionProgress.Complete), DayLetter("B", SessionProgress.InProgress)),
            state.cell(LocalDate.of(2026, 12, 2)).letters,
        )
        assertEquals(1, state.doneCount) // only finished sessions count
        val unfinished = state.selectedSessions.single { it.id == id }
        assertEquals(SessionProgress.InProgress, unfinished.progress)
        // Nothing marked done yet: all (prefilled) sets are listed.
        assertEquals(0, unfinished.exercises.first().done)
        assertEquals("100×5 · 100×5 · 100×4", unfinished.exercises.first().sets)
        assertEquals(SessionStatus.IN_PROGRESS, repo.session(id).first()!!.status)
    }

    @Test
    fun `a session finished with undone sets is partial until they are filled in`() = runTest {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val day = LocalDate.of(2026, 12, 2)
        val vm = viewModel(repo)
        val full = repo.session(vm.state.value.selectedSessions.single().id).first()!!
        val bench = full.entries.first()
        val short = bench.copy(sets = bench.sets.mapIndexed { i, set -> if (i == 0) set.copy(done = false) else set })

        repo.updateSession(full.copy(entries = listOf(short) + full.entries.drop(1)))
        val card = vm.state.value.selectedSessions.single()
        assertEquals(listOf(DayLetter("A", SessionProgress.Partial)), vm.state.value.cell(day).letters)
        assertEquals(SessionProgress.Partial, card.progress)
        assertFalse(card.exercises[0].complete)
        assertTrue(card.exercises[1].complete)
        assertEquals(1, vm.state.value.doneCount) // it is finished all the same

        repo.updateSession(full)
        assertEquals(listOf(DayLetter("A", SessionProgress.Complete)), vm.state.value.cell(day).letters)
    }

    @Test
    fun `a finished session without a single set is partial`() = runTest {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val vm = viewModel(repo)
        val session = repo.session(vm.state.value.selectedSessions.single().id).first()!!

        repo.updateSession(session.copy(entries = emptyList()))

        assertEquals(SessionProgress.Partial, vm.state.value.selectedSessions.single().progress)
    }
}
