package dev.podhod.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PrefillTest {

    private val item = WorkoutItem(exerciseId = "bench", sets = 3, reps = 8)

    private fun entry(vararg sets: SetEntry) = Entry(exerciseId = "bench", exerciseName = "Bench press", sets = sets.toList())

    @Test
    fun `without history weight is zero and reps come from the plan`() {
        val expected = List(3) { SetEntry(kg = 0.0, reps = 8, done = false) }
        assertEquals(expected, Prefill.build(item, null))
    }

    @Test
    fun `entry with no sets behaves like no history`() {
        val expected = List(3) { SetEntry(kg = 0.0, reps = 8, done = false) }
        assertEquals(expected, Prefill.build(item, entry()))
    }

    @Test
    fun `same number of sets copies values and clears done`() {
        val last = entry(
            SetEntry(80.0, 8, done = true),
            SetEntry(82.5, 6, done = true),
            SetEntry(85.0, 5, done = true),
        )
        val expected = listOf(SetEntry(80.0, 8), SetEntry(82.5, 6), SetEntry(85.0, 5))
        assertEquals(expected, Prefill.build(item, last))
    }

    @Test
    fun `fewer sets last time repeat the last set`() {
        val last = entry(SetEntry(80.0, 8, done = true), SetEntry(82.5, 6, done = true))
        val expected = listOf(SetEntry(80.0, 8), SetEntry(82.5, 6), SetEntry(82.5, 6))
        assertEquals(expected, Prefill.build(item, last))
    }

    @Test
    fun `more sets last time are cut to the planned count`() {
        val last = entry(
            SetEntry(80.0, 8, done = true),
            SetEntry(82.5, 6, done = true),
            SetEntry(85.0, 5, done = true),
            SetEntry(87.5, 3, done = true),
            SetEntry(90.0, 1, done = false),
        )
        val expected = listOf(SetEntry(80.0, 8), SetEntry(82.5, 6), SetEntry(85.0, 5))
        assertEquals(expected, Prefill.build(item, last))
    }

    @Test
    fun `planned reps do not override history`() {
        val last = entry(SetEntry(60.0, 12, done = true))
        assertEquals(List(3) { SetEntry(60.0, 12) }, Prefill.build(item, last))
    }

    @Test
    fun `zero planned sets give an empty list`() {
        assertEquals(emptyList<SetEntry>(), Prefill.build(item.copy(sets = 0), entry(SetEntry(80.0, 8))))
    }
}
