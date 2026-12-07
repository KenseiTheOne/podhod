package dev.podhod.app.data

import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.NextWorkout
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.SetEntry
import dev.podhod.app.domain.Workout
import dev.podhod.app.domain.WorkoutItem
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryWorkoutRepositoryTest {

    private val zone = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 12, 4)
    private val clock = Clock.fixed(today.atTime(12, 0).atZone(zone).toInstant(), zone)

    private fun seeded() = InMemoryWorkoutRepository.seeded(clock)

    @Test
    fun `seed suggests workout B today`() = runTest {
        val repo = seeded()
        val programId = repo.settings().first().activeProgramId
        val program = repo.programs().first().single { it.id == programId }
        val sessions = repo.sessionsOfProgram(program.id).first()

        assertEquals("Сплит A/B/C", program.name)
        assertEquals(listOf("A", "B", "C"), program.workouts.map { it.letter })
        assertEquals(today.minusDays(32), sessions.minOf { it.date })
        assertEquals("A", sessions.maxBy { it.date }.workoutLetter)
        assertEquals(today.minusDays(2), sessions.maxOf { it.date })
        assertEquals("B", NextWorkout.suggest(program, sessions)?.letter)
    }

    @Test
    fun `seed has no session in progress and no pending writes`() = runTest {
        val repo = seeded()
        assertNull(repo.inProgressSession().first())
        assertFalse(repo.hasPendingWrites().first())
    }

    @Test
    fun `lastEntry returns the latest done entry`() = runTest {
        val repo = seeded()
        val deadlift = repo.lastEntry("seed-deadlift")
        assertNotNull(deadlift)
        assertEquals(100.0, deadlift!!.sets.first().kg, 0.0)
        assertEquals(5, deadlift.sets.first().reps)
        assertNull(repo.lastEntry("unknown"))
    }

    @Test
    fun `lastEntry ignores sessions in progress`() = runTest {
        val repo = seeded()
        val program = repo.programs().first().single()
        val id = repo.startSession(program.id, program.workouts[1], today)
        val started = repo.session(id).first()!!
        repo.updateSession(
            started.copy(entries = started.entries.map { it.copy(sets = listOf(SetEntry(200.0, 1, true))) }),
        )
        assertEquals(100.0, repo.lastEntry("seed-deadlift")!!.sets.first().kg, 0.0)

        repo.finishSession(id)
        assertEquals(200.0, repo.lastEntry("seed-deadlift")!!.sets.first().kg, 0.0)
    }

    @Test
    fun `startSession prefills from history and inProgressSession emits it`() = runTest {
        val repo = seeded()
        val program = repo.programs().first().single()
        val workoutB = program.workouts[1]

        val id = repo.startSession(program.id, workoutB, today)
        val session = repo.inProgressSession().first()

        assertNotNull(session)
        assertEquals(id, session!!.id)
        assertEquals(SessionStatus.IN_PROGRESS, session.status)
        assertEquals(today, session.date)
        assertEquals(Instant.now(clock), session.startedAt)
        assertEquals("B", session.workoutLetter)
        assertEquals("Спина и бицепс", session.workoutName)
        assertEquals(workoutB.items.map { it.exerciseId }, session.exerciseIds)
        val deadlift = session.entries.first()
        assertEquals("Становая тяга", deadlift.exerciseName)
        assertEquals(3, deadlift.sets.size)
        assertTrue(deadlift.sets.all { it.kg == 100.0 && !it.done })
    }

    @Test
    fun `startSession without history uses zero weight and planned reps`() = runTest {
        val repo = seeded()
        val bench = repo.createExercise("  Жим в тренажёре ")
        assertEquals("Жим в тренажёре", bench.name)
        val programId = repo.saveProgram(
            Program(
                id = "",
                name = "Новая",
                workouts = listOf(
                    Workout(
                        id = "",
                        name = "Всё тело",
                        letter = "",
                        items = listOf(WorkoutItem(bench.id, 2, 12)),
                    ),
                ),
            ),
        )
        val program = repo.programs().first().single { it.id == programId }
        assertTrue(program.workouts.single().id.isNotBlank())
        assertEquals("A", program.workouts.single().letter)

        val id = repo.startSession(programId, program.workouts.single(), today)
        val sets = repo.session(id).first()!!.entries.single().sets
        assertEquals(List(2) { SetEntry(0.0, 12, false) }, sets)
    }

    @Test
    fun `update, finish and delete session`() = runTest {
        val repo = seeded()
        val program = repo.programs().first().single()
        val id = repo.startSession(program.id, program.workouts[1], today)

        val started = repo.session(id).first()!!
        val edited = started.copy(date = today.minusDays(1))
        repo.updateSession(edited)
        assertEquals(edited, repo.session(id).first())

        repo.finishSession(id)
        assertEquals(SessionStatus.DONE, repo.session(id).first()!!.status)
        assertNull(repo.inProgressSession().first())
        assertEquals("C", NextWorkout.suggest(program, repo.sessionsOfProgram(program.id).first())?.letter)

        repo.deleteSession(id)
        assertNull(repo.session(id).first())
        assertEquals("B", NextWorkout.suggest(program, repo.sessionsOfProgram(program.id).first())?.letter)
    }

    @Test
    fun `sessionsInMonth filters by date`() = runTest {
        val repo = seeded()
        val all = repo.sessionsOfProgram(SeedData.PROGRAM_ID).first()
        val november = repo.sessionsInMonth(YearMonth.of(2026, 11)).first()
        val december = repo.sessionsInMonth(YearMonth.of(2026, 12)).first()
        assertTrue(november.all { YearMonth.from(it.date) == YearMonth.of(2026, 11) })
        assertTrue(december.all { YearMonth.from(it.date) == YearMonth.of(2026, 12) })
        assertEquals(all.size, november.size + december.size)
    }

    @Test
    fun `settings writes`() = runTest {
        val repo = seeded()
        repo.setWeightStep(1.25)
        repo.setActiveProgram(null)
        assertEquals(UserSettings(activeProgramId = null, weightStepKg = 1.25), repo.settings().first())

        repo.archiveProgram(SeedData.PROGRAM_ID)
        assertTrue(repo.programs().first().single().archived)
    }

    @Test
    fun `ensureBaseExercises adds the base set minus names already there and sets the flag`() = runTest {
        val repo = seeded()
        val before = repo.exercises().first()
        assertFalse(repo.settings().first().baseExercisesSeeded)

        repo.ensureBaseExercises()

        val after = repo.exercises().first()
        val baseNames = BaseExercises.all.map { it.name }
        val seedNames = before.map { it.name }.toSet()
        val duplicates = baseNames.filter { it in seedNames }
        // The prototype already has «Жим лёжа», «Становая тяга», «Подтягивания», ...: those stay single.
        assertEquals(7, duplicates.size)
        assertEquals(before.size + BaseExercises.all.size - duplicates.size, after.size)
        assertTrue(after.containsAll(before))
        assertEquals(after.size, after.map { it.name.lowercase() }.toSet().size)
        assertEquals(1, after.count { it.name == "Жим лёжа" })
        assertEquals("seed-bench", after.single { it.name == "Жим лёжа" }.id)
        assertTrue(after.any { it.id == "base-leg-press" && it.name == "Жим ногами" && !it.archived })
        assertTrue(repo.settings().first().baseExercisesSeeded)
        assertEquals(SeedData.PROGRAM_ID, repo.settings().first().activeProgramId)
    }

    @Test
    fun `ensureBaseExercises adds nothing the second time`() = runTest {
        val repo = seeded()
        repo.ensureBaseExercises()
        val once = repo.exercises().first()

        repo.ensureBaseExercises()

        assertEquals(once, repo.exercises().first())
    }

    @Test
    fun `ensureBaseExercises does nothing when the flag is already set`() = runTest {
        val repo = InMemoryWorkoutRepository(
            SeedData.Snapshot(settings = UserSettings(activeProgramId = null, baseExercisesSeeded = true)),
        )
        repo.ensureBaseExercises()
        assertTrue(repo.exercises().first().isEmpty())
    }

    @Test
    fun `ensureBaseExercises does not revive an archived base exercise`() = runTest {
        val archived = Exercise("base-deadlift", "Становая тяга", archived = true)
        val repo = InMemoryWorkoutRepository(SeedData.Snapshot(exercises = listOf(archived)))

        repo.ensureBaseExercises()

        val after = repo.exercises().first()
        assertEquals(BaseExercises.all.size, after.size)
        assertEquals(archived, after.single { it.id == "base-deadlift" })
    }

    @Test
    fun `ensureBaseExercises does not duplicate the user's own exercise of the same name`() = runTest {
        val own = listOf(Exercise("mine-1", "жим ЛЁЖА"), Exercise("mine-2", " Подъем ног в висе "))
        val repo = InMemoryWorkoutRepository(SeedData.Snapshot(exercises = own))

        repo.ensureBaseExercises()

        val after = repo.exercises().first()
        assertEquals(BaseExercises.all.size, after.size)
        assertTrue(after.containsAll(own))
        assertFalse(after.any { it.id == "base-bench-press" || it.id == "base-hanging-leg-raise" })
    }

    @Test
    fun `base exercises have unique stable ids and names`() {
        val all = BaseExercises.all
        assertEquals(35, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals(all.size, all.map { it.name.lowercase() }.toSet().size)
        assertTrue(all.all { it.id.startsWith("base-") })
    }
}
