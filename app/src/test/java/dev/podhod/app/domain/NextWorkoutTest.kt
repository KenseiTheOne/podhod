package dev.podhod.app.domain

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextWorkoutTest {

    private val a = workout("wa", "A")
    private val b = workout("wb", "B")
    private val c = workout("wc", "C")
    private val program = Program(id = "p1", name = "Split A/B/C", workouts = listOf(a, b, c))

    private var counter = 0

    private fun workout(id: String, letter: String) =
        Workout(id = id, name = "Workout $letter", letter = letter, items = emptyList())

    private fun session(
        workout: Workout,
        date: String,
        startedAt: String = "${date}T10:00:00Z",
        status: SessionStatus = SessionStatus.DONE,
        programId: String = program.id,
    ) = Session(
        id = "s${counter++}",
        date = LocalDate.parse(date),
        startedAt = Instant.parse(startedAt),
        status = status,
        programId = programId,
        workoutId = workout.id,
        workoutName = workout.name,
        workoutLetter = workout.letter,
        entries = emptyList(),
    )

    @Test
    fun `empty history suggests the first workout`() {
        assertEquals(a, NextWorkout.suggest(program, emptyList()))
    }

    @Test
    fun `regular rotation goes A to B to C and back to A`() {
        val history = mutableListOf(session(a, "2026-12-01"))
        assertEquals(b, NextWorkout.suggest(program, history))
        history += session(b, "2026-12-02")
        assertEquals(c, NextWorkout.suggest(program, history))
        history += session(c, "2026-12-03")
        assertEquals(a, NextWorkout.suggest(program, history))
    }

    @Test
    fun `manual pick of C instead of B continues the queue with A`() {
        val history = listOf(session(a, "2026-12-01"), session(c, "2026-12-02"))
        assertEquals(a, NextWorkout.suggest(program, history))
    }

    @Test
    fun `in-progress sessions are ignored`() {
        val history = listOf(
            session(a, "2026-12-01"),
            session(b, "2026-12-02", status = SessionStatus.IN_PROGRESS),
        )
        assertEquals(b, NextWorkout.suggest(program, history))
    }

    @Test
    fun `only an in-progress session means the first workout`() {
        val history = listOf(session(b, "2026-12-02", status = SessionStatus.IN_PROGRESS))
        assertEquals(a, NextWorkout.suggest(program, history))
    }

    @Test
    fun `workout removed from the program suggests the first workout`() {
        val removed = workout("w-removed", "D")
        val history = listOf(session(b, "2026-12-01"), session(removed, "2026-12-02"))
        assertEquals(a, NextWorkout.suggest(program, history))
    }

    @Test
    fun `two sessions on the same day are ordered by startedAt`() {
        val later = session(b, "2026-12-04", startedAt = "2026-12-04T18:00:00Z")
        val earlier = session(a, "2026-12-04", startedAt = "2026-12-04T08:00:00Z")
        assertEquals(c, NextWorkout.suggest(program, listOf(later, earlier)))
        assertEquals(c, NextWorkout.suggest(program, listOf(earlier, later)))
    }

    @Test
    fun `date wins over startedAt for a session logged retroactively`() {
        val today = session(a, "2026-12-04", startedAt = "2026-12-04T08:00:00Z")
        val backdated = session(c, "2026-12-03", startedAt = "2026-12-04T20:00:00Z")
        assertEquals(b, NextWorkout.suggest(program, listOf(today, backdated)))
    }

    @Test
    fun `sessions of other programs are ignored`() {
        val history = listOf(
            session(a, "2026-12-01"),
            session(b, "2026-12-02", programId = "other"),
        )
        assertEquals(b, NextWorkout.suggest(program, history))
    }

    @Test
    fun `program without workouts suggests nothing`() {
        val empty = program.copy(workouts = emptyList())
        assertNull(NextWorkout.suggest(empty, listOf(session(a, "2026-12-01"))))
        assertNull(NextWorkout.nextAfter(empty, a.id))
    }

    @Test
    fun `nextAfter returns the following workout and wraps around`() {
        assertEquals(b, NextWorkout.nextAfter(program, a.id))
        assertEquals(c, NextWorkout.nextAfter(program, b.id))
        assertEquals(a, NextWorkout.nextAfter(program, c.id))
    }

    @Test
    fun `nextAfter an unknown workout returns the first workout`() {
        assertEquals(a, NextWorkout.nextAfter(program, "missing"))
    }

    @Test
    fun `single-workout program always suggests that workout`() {
        val single = program.copy(workouts = listOf(a))
        assertEquals(a, NextWorkout.suggest(single, listOf(session(a, "2026-12-01"))))
    }
}
