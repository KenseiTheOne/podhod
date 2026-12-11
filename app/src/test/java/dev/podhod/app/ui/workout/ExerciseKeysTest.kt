package dev.podhod.app.ui.workout

import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseKeysTest {

    private fun ex(id: String) = ExerciseUi(id, id, null, emptyList())

    @Test
    fun `keys are exercise ids, numbered when an exercise repeats`() {
        assertEquals(
            listOf("squat", "row", "squat#2", "squat#3"),
            exerciseKeys(listOf(ex("squat"), ex("row"), ex("squat"), ex("squat"))),
        )
    }

    @Test
    fun `removing an exercise keeps the keys of the ones after it`() {
        val before = exerciseKeys(listOf(ex("deadlift"), ex("pullups"), ex("row")))
        val after = exerciseKeys(listOf(ex("pullups"), ex("row")))
        assertEquals(before.drop(1), after)
    }
}
