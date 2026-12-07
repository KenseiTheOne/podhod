package dev.podhod.app.data

import com.google.firebase.Timestamp
import dev.podhod.app.domain.Entry
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.SetEntry
import dev.podhod.app.domain.Workout
import dev.podhod.app.domain.WorkoutItem
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DtoTest {

    private val program = Program(
        id = "p1",
        name = "Сплит A/B/C",
        archived = false,
        workouts = listOf(
            Workout("w1", "Грудь и трицепс", "A", listOf(WorkoutItem("bench", 3, 8), WorkoutItem("dips", 3, 10))),
            Workout("w2", "Спина и бицепс", "B", listOf(WorkoutItem("deadlift", 3, 5))),
        ),
    )

    private val session = Session(
        id = "s1",
        date = LocalDate.of(2026, 12, 4),
        startedAt = Instant.parse("2026-12-04T15:30:12.345Z"),
        status = SessionStatus.IN_PROGRESS,
        programId = "p1",
        workoutId = "w2",
        workoutName = "Спина и бицепс",
        workoutLetter = "B",
        entries = listOf(
            Entry("deadlift", "Становая тяга", listOf(SetEntry(100.0, 5, true), SetEntry(102.5, 4, false))),
            Entry("pullups", "Подтягивания", emptyList()),
        ),
    )

    @Test
    fun `program round-trips`() {
        val map = Dto.programToMap(program)
        assertEquals(program, Dto.programFromMap("p1", map))
    }

    @Test
    fun `program letters are written from positions`() {
        val shuffled = program.copy(workouts = program.workouts.reversed())
        val restored = Dto.programFromMap("p1", Dto.programToMap(shuffled))
        assertEquals(listOf("A", "B"), restored.workouts.map { it.letter })
        assertEquals(listOf("w2", "w1"), restored.workouts.map { it.id })
    }

    @Test
    fun `program createdAt is written only when given`() {
        assertNull(Dto.programToMap(program)["createdAt"])
        val createdAt = Instant.parse("2026-12-01T10:00:00Z")
        val map = Dto.programToMap(program, createdAt)
        assertEquals(Timestamp(createdAt), map["createdAt"])
        assertEquals(createdAt, Dto.programCreatedAt(map))
    }

    @Test
    fun `session round-trips`() {
        val map = Dto.sessionToMap(session)
        assertEquals(session, Dto.sessionFromMap("s1", map))
    }

    @Test
    fun `session is stored in the wire format`() {
        val map = Dto.sessionToMap(session.copy(status = SessionStatus.DONE))
        assertEquals("2026-12-04", map["date"])
        assertEquals("done", map["status"])
        assertEquals(Timestamp(session.startedAt), map["startedAt"])
        assertEquals(listOf("deadlift", "pullups"), map["exerciseIds"])
    }

    @Test
    fun `session reads whole numbers stored as Long`() {
        val map = Dto.sessionToMap(session).toMutableMap()
        map["entries"] = listOf(
            mapOf(
                "exerciseId" to "deadlift",
                "exerciseName" to "Становая тяга",
                "sets" to listOf(mapOf("kg" to 100L, "reps" to 5L, "done" to true)),
            ),
        )
        val restored = Dto.sessionFromMap("s1", map)
        assertEquals(listOf(SetEntry(100.0, 5, true)), restored.entries.single().sets)
    }

    @Test
    fun `exercise round-trips`() {
        val exercise = Exercise("bench", "Жим лёжа", archived = true)
        assertEquals(exercise, Dto.exerciseFromMap("bench", Dto.exerciseToMap(exercise)))
    }

    @Test
    fun `settings round-trip and default when missing`() {
        val settings = UserSettings(activeProgramId = "p1", weightStepKg = 1.25)
        assertEquals(settings, Dto.settingsFromMap(Dto.settingsToMap(settings)))
        assertEquals(UserSettings(activeProgramId = null, weightStepKg = 2.5), Dto.settingsFromMap(null))
    }

    @Test
    fun `settings with the base exercises flag round-trip`() {
        val settings = UserSettings(activeProgramId = "p1", weightStepKg = 5.0, baseExercisesSeeded = true)
        assertEquals(settings, Dto.settingsFromMap(Dto.settingsToMap(settings)))
    }

    @Test
    fun `settings written before the base exercises flag still parse`() {
        val old = mapOf<String, Any?>("activeProgramId" to "p1", "weightStepKg" to 5L)
        assertEquals(
            UserSettings(activeProgramId = "p1", weightStepKg = 5.0, baseExercisesSeeded = false),
            Dto.settingsFromMap(old),
        )
        // A document holding only the flag (merged into an account with no settings yet) keeps the defaults.
        assertEquals(
            UserSettings(activeProgramId = null, weightStepKg = 2.5, baseExercisesSeeded = true),
            Dto.settingsFromMap(mapOf("baseExercisesSeeded" to true)),
        )
    }
}
