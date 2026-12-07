package dev.podhod.app.ui.exercises

import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.data.SeedData
import dev.podhod.app.domain.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExercisePickerViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun repo() = InMemoryWorkoutRepository(
        SeedData.Snapshot(
            exercises = listOf(
                Exercise("1", "Жим стоя"),
                Exercise("2", "жим лёжа"),
                Exercise("3", "Приседания"),
                Exercise("4", "Жим ногами", archived = true),
            ),
        ),
        newId = { "new" },
    )

    @Test
    fun `lists non-archived exercises sorted by name`() = runTest(dispatcher) {
        val vm = ExercisePickerViewModel(repo())
        advanceUntilIdle()
        assertEquals(listOf("жим лёжа", "Жим стоя", "Приседания"), vm.state.value.exercises.map { it.name })
        assertNull(vm.state.value.createName)
    }

    @Test
    fun `search ignores case and offers to create a name that does not exist yet`() = runTest(dispatcher) {
        val vm = ExercisePickerViewModel(repo())
        vm.setQuery("ЖИМ ")
        advanceUntilIdle()
        assertEquals(listOf("2", "1"), vm.state.value.exercises.map { it.id })
        assertEquals("ЖИМ", vm.state.value.createName)

        vm.setQuery("жим стоя")
        advanceUntilIdle()
        assertNull(vm.state.value.createName) // exact match, case aside

        vm.setQuery("Жим ногами") // archived: hidden, but may be created again
        advanceUntilIdle()
        assertTrue(vm.state.value.exercises.isEmpty())
        assertEquals("Жим ногами", vm.state.value.createName)
    }

    @Test
    fun `create adds the exercise and hands back its id`() = runTest(dispatcher) {
        val repo = repo()
        val vm = ExercisePickerViewModel(repo)
        vm.setQuery("  Тяга блока ")
        advanceUntilIdle()
        var picked: String? = null
        vm.create { picked = it }
        advanceUntilIdle()
        assertEquals("new", picked)
        assertEquals("Тяга блока", repo.exercises().first().first { it.id == "new" }.name)
    }
}
