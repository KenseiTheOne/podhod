package dev.podhod.app.ui.today

import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.data.SeedData
import dev.podhod.app.domain.SessionStatus
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {

    private val zone = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 12, 4)
    private val clock = Clock.fixed(today.atTime(12, 0).atZone(zone).toInstant(), zone)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun choose(vm: TodayViewModel) = vm.state.value.content as TodayContent.Choose

    @Test
    fun `seed suggests B in turn with its goals`() = runTest {
        val vm = TodayViewModel(InMemoryWorkoutRepository.seeded(clock), clock)

        val state = vm.state.value
        val content = choose(vm)
        assertEquals("Сплит A/B/C", state.programName)
        assertEquals(today, state.today)
        assertFalse(state.pendingSync)
        assertEquals("B", content.selected.letter)
        assertFalse(content.manual)
        assertNull(content.nextAfter)
        assertEquals(today, content.date)
        assertNotNull(content.lastDone)
        assertTrue(content.lastDone!!.isBefore(today))
        assertEquals(
            listOf("Становая тяга", "Подтягивания", "Тяга штанги в наклоне", "Подъём штанги на бицепс"),
            content.goals.map { it.name },
        )
        assertEquals(Goal("Становая тяга", 3, 5), content.goals.first())
        assertEquals(listOf("A", "B", "C"), content.workouts.map { it.letter })
    }

    @Test
    fun `manual pick shows the workout the queue continues with`() = runTest {
        val vm = TodayViewModel(InMemoryWorkoutRepository.seeded(clock), clock)

        vm.pick("seed-w-c")

        val content = choose(vm)
        assertTrue(content.manual)
        assertEquals("C", content.selected.letter)
        assertEquals("A", content.nextAfter?.letter)
        assertEquals("Приседания", content.goals.first().name)

        vm.pick(content.suggestedId)
        assertFalse(choose(vm).manual)
        assertNull(choose(vm).nextAfter)
    }

    @Test
    fun `start creates a prefilled in-progress session and the screen switches to continue`() = runTest {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val vm = TodayViewModel(repo, clock)
        var opened: String? = null

        vm.start { opened = it }

        val id = opened!!
        val session = repo.session(id).first()!!
        assertEquals(SessionStatus.IN_PROGRESS, session.status)
        assertEquals("B", session.workoutLetter)
        assertEquals(today, session.date)
        val deadlift = session.entries.first()
        assertEquals(listOf(100.0, 100.0, 100.0), deadlift.sets.map { it.kg })
        assertTrue(deadlift.sets.none { it.done })

        val content = vm.state.value.content as TodayContent.InProgress
        assertEquals(id, content.sessionId)
        assertEquals("B", content.letter)
        assertEquals("Спина и бицепс", content.name)
        assertEquals(0, content.doneSets)
        assertEquals(12, content.totalSets)
    }

    @Test
    fun `picked date is used for the session and future dates are ignored`() = runTest {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val vm = TodayViewModel(repo, clock)

        vm.pickDate(today.plusDays(1))
        assertEquals(today, choose(vm).date)

        vm.pickDate(today.minusDays(1))
        assertEquals(today.minusDays(1), choose(vm).date)

        var opened: String? = null
        vm.start { opened = it }
        assertEquals(today.minusDays(1), repo.session(opened!!).first()!!.date)
    }

    @Test
    fun `finishing a manual pick moves the queue on from it`() = runTest {
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val vm = TodayViewModel(repo, clock)

        vm.pick("seed-w-c")
        var opened: String? = null
        vm.start { opened = it }
        repo.finishSession(opened!!)

        val content = choose(vm)
        assertEquals("A", content.selected.letter)
        assertFalse(content.manual)
    }

    @Test
    fun `no active program shows the notice`() = runTest {
        val vm = TodayViewModel(InMemoryWorkoutRepository(SeedData.Snapshot(), clock), clock)

        assertEquals(TodayContent.NoProgram(), vm.state.value.content)
        assertNull(vm.state.value.programName)
    }
}
