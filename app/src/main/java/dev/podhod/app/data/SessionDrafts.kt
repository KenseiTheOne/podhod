package dev.podhod.app.data

import dev.podhod.app.domain.Entry
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Prefill
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.Workout
import dev.podhod.app.domain.letterFor
import java.time.Instant
import java.time.LocalDate

/** Construction helpers shared by the repository implementations. */
internal object SessionDrafts {

    /** A new in-progress session of [workout] with prefilled sets; [lastEntry] looks up the exercise's history. */
    suspend fun newSession(
        id: String,
        programId: String,
        workout: Workout,
        date: LocalDate,
        startedAt: Instant,
        exercises: List<Exercise>,
        lastEntry: suspend (String) -> Entry?,
    ): Session {
        val names = exercises.associate { it.id to it.name }
        val entries = workout.items.map { item ->
            Entry(
                exerciseId = item.exerciseId,
                exerciseName = names[item.exerciseId].orEmpty(),
                sets = Prefill.build(item, lastEntry(item.exerciseId)),
            )
        }
        return Session(
            id = id,
            date = date,
            startedAt = startedAt,
            status = SessionStatus.IN_PROGRESS,
            programId = programId,
            workoutId = workout.id,
            workoutName = workout.name,
            workoutLetter = workout.letter,
            entries = entries,
        )
    }

    /** [program] with ids filled in where blank and letters recomputed from workout positions. */
    fun normalize(program: Program, newId: () -> String): Program = program.copy(
        id = program.id.ifBlank { newId() },
        workouts = program.workouts.mapIndexed { index, workout ->
            workout.copy(id = workout.id.ifBlank { newId() }, letter = letterFor(index))
        },
    )
}
