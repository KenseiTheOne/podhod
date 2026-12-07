package dev.podhod.app.data

import dev.podhod.app.domain.Entry
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.SetEntry
import dev.podhod.app.domain.Workout
import dev.podhod.app.domain.WorkoutItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Test data for the in-memory backend: the prototype's "Сплит A/B/C" program and a month of finished sessions. */
object SeedData {

    data class Snapshot(
        val programs: List<Program> = emptyList(),
        val exercises: List<Exercise> = emptyList(),
        val settings: UserSettings = UserSettings(activeProgramId = null),
        val sessions: List<Session> = emptyList(),
    )

    const val PROGRAM_ID = "seed-split-abc"

    /** One exercise of the seed program with the working weight of each of its past sessions, oldest first. */
    private class Planned(val id: String, val name: String, val sets: Int, val reps: Int, val kgHistory: List<Double>)

    private class PlannedWorkout(val id: String, val letter: String, val name: String, val items: List<Planned>)

    private val workoutA = PlannedWorkout(
        "seed-w-a", "A", "Грудь и трицепс",
        listOf(
            Planned("seed-bench", "Жим лёжа", 3, 8, listOf(75.0, 75.0, 77.5, 77.5, 80.0)),
            Planned("seed-incline-db", "Жим гантелей на наклонной", 3, 10, listOf(24.0, 24.0, 26.0, 26.0, 26.0)),
            Planned("seed-dips", "Брусья", 3, 10, listOf(0.0, 5.0, 5.0, 10.0, 10.0)),
            Planned("seed-french", "Французский жим", 3, 12, listOf(25.0, 25.0, 27.5, 27.5, 30.0)),
        ),
    )

    private val workoutB = PlannedWorkout(
        "seed-w-b", "B", "Спина и бицепс",
        listOf(
            Planned("seed-deadlift", "Становая тяга", 3, 5, listOf(90.0, 92.5, 95.0, 100.0)),
            Planned("seed-pullups", "Подтягивания", 3, 8, listOf(0.0, 0.0, 2.5, 5.0)),
            Planned("seed-row", "Тяга штанги в наклоне", 3, 8, listOf(55.0, 57.5, 60.0, 60.0)),
            Planned("seed-curl", "Подъём штанги на бицепс", 3, 10, listOf(30.0, 30.0, 32.5, 32.5)),
        ),
    )

    private val workoutC = PlannedWorkout(
        "seed-w-c", "C", "Ноги и плечи",
        listOf(
            Planned("seed-squat", "Приседания", 3, 8, listOf(80.0, 82.5, 85.0, 87.5, 90.0)),
            Planned("seed-rdl", "Румынская тяга", 3, 10, listOf(60.0, 62.5, 65.0, 67.5, 70.0)),
            Planned("seed-ohp", "Жим стоя", 3, 8, listOf(40.0, 40.0, 42.5, 42.5, 45.0)),
            Planned("seed-lateral", "Махи гантелями", 3, 15, listOf(8.0, 8.0, 9.0, 9.0, 10.0)),
        ),
    )

    private val rotation = listOf(workoutA, workoutB, workoutC)

    /**
     * Days between consecutive sessions. The first session (C) is 32 days before today, the last (A) two days
     * before today, so today's suggestion is B.
     */
    private val gaps = listOf(2, 3, 2, 2, 3, 2, 2, 2, 3, 2, 2, 3, 2)

    fun prototype(today: LocalDate, zone: ZoneId): Snapshot {
        val program = Program(
            id = PROGRAM_ID,
            name = "Сплит A/B/C",
            workouts = rotation.map { w ->
                Workout(w.id, w.name, w.letter, w.items.map { WorkoutItem(it.id, it.sets, it.reps) })
            },
        )
        val exercises = rotation.flatMap { w -> w.items.map { Exercise(it.id, it.name) } }

        val sessions = mutableListOf<Session>()
        val seen = mutableMapOf<String, Int>()
        var date = today.minusDays(32)
        for (index in 0..gaps.size) {
            val planned = rotation[(index + 2) % rotation.size] // C, A, B, C, ...
            val occurrence = seen.getOrDefault(planned.id, 0)
            seen[planned.id] = occurrence + 1
            sessions += Session(
                id = "seed-session-$index",
                date = date,
                startedAt = date.atTime(LocalTime.of(18, 30)).atZone(zone).toInstant(),
                status = SessionStatus.DONE,
                programId = PROGRAM_ID,
                workoutId = planned.id,
                workoutName = planned.name,
                workoutLetter = planned.letter,
                entries = planned.items.map { item ->
                    val kg = item.kgHistory[occurrence]
                    Entry(
                        exerciseId = item.id,
                        exerciseName = item.name,
                        sets = List(item.sets) { set ->
                            // The last set is one rep short every other time: a heavy day.
                            val reps = if (set == item.sets - 1) item.reps - occurrence % 2 else item.reps
                            SetEntry(kg = kg, reps = reps, done = true)
                        },
                    )
                },
            )
            if (index < gaps.size) date = date.plusDays(gaps[index].toLong())
        }

        return Snapshot(
            programs = listOf(program),
            exercises = exercises,
            settings = UserSettings(activeProgramId = PROGRAM_ID),
            sessions = sessions,
        )
    }
}
