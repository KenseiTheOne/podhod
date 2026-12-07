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
import dev.podhod.app.domain.letterFor
import java.time.Instant
import java.time.LocalDate

/**
 * Mapping between Firestore document data and domain models. Pure functions over `Map<String, Any?>`, so they
 * run in plain JVM tests. Field names follow the data model in the design doc. Dates are `yyyy-MM-dd` strings,
 * `startedAt` / `createdAt` are [Timestamp]s. Readers accept any [Number] for numeric fields, because Firestore
 * returns whole numbers as `Long` even when they were written as `Double`.
 */
object Dto {

    // --- exercises/{id} ---

    fun exerciseToMap(exercise: Exercise): Map<String, Any?> = mapOf(
        "name" to exercise.name,
        "archived" to exercise.archived,
    )

    fun exerciseFromMap(id: String, data: Map<String, Any?>): Exercise = Exercise(
        id = id,
        name = data.string("name"),
        archived = data["archived"] as? Boolean ?: false,
    )

    // --- programs/{id} ---

    /** Workout letters are written from positions (A, B, C, ...); [createdAt] is written only when given. */
    fun programToMap(program: Program, createdAt: Instant? = null): Map<String, Any?> = buildMap {
        put("name", program.name)
        put("archived", program.archived)
        put(
            "workouts",
            program.workouts.mapIndexed { index, workout ->
                mapOf(
                    "id" to workout.id,
                    "name" to workout.name,
                    "letter" to letterFor(index),
                    "items" to workout.items.map { item ->
                        mapOf("exerciseId" to item.exerciseId, "sets" to item.sets, "reps" to item.reps)
                    },
                )
            },
        )
        if (createdAt != null) put("createdAt", Timestamp(createdAt))
    }

    fun programFromMap(id: String, data: Map<String, Any?>): Program = Program(
        id = id,
        name = data.string("name"),
        archived = data["archived"] as? Boolean ?: false,
        workouts = data.maps("workouts").mapIndexed { index, workout ->
            Workout(
                id = workout.string("id"),
                name = workout.string("name"),
                letter = (workout["letter"] as? String)?.takeIf { it.isNotBlank() } ?: letterFor(index),
                items = workout.maps("items").map { item ->
                    WorkoutItem(
                        exerciseId = item.string("exerciseId"),
                        sets = item.int("sets"),
                        reps = item.int("reps"),
                    )
                },
            )
        },
    )

    /** `createdAt` of a program document, used only for ordering. */
    fun programCreatedAt(data: Map<String, Any?>): Instant? = (data["createdAt"] as? Timestamp)?.toInstant()

    // --- sessions/{id} ---

    fun sessionToMap(session: Session): Map<String, Any?> = mapOf(
        "date" to session.date.toString(),
        "startedAt" to Timestamp(session.startedAt),
        "programId" to session.programId,
        "workoutId" to session.workoutId,
        "workoutName" to session.workoutName,
        "workoutLetter" to session.workoutLetter,
        "status" to session.status.wire,
        "exerciseIds" to session.exerciseIds,
        "entries" to session.entries.map { entry ->
            mapOf(
                "exerciseId" to entry.exerciseId,
                "exerciseName" to entry.exerciseName,
                "sets" to entry.sets.map { set ->
                    mapOf("kg" to set.kg, "reps" to set.reps, "done" to set.done)
                },
            )
        },
    )

    fun sessionFromMap(id: String, data: Map<String, Any?>): Session = Session(
        id = id,
        date = LocalDate.parse(data.string("date")),
        startedAt = (data["startedAt"] as? Timestamp)?.toInstant() ?: Instant.EPOCH,
        status = SessionStatus.fromWire(data.string("status")),
        programId = data.string("programId"),
        workoutId = data.string("workoutId"),
        workoutName = data.string("workoutName"),
        workoutLetter = data.string("workoutLetter"),
        entries = data.maps("entries").map { entry ->
            Entry(
                exerciseId = entry.string("exerciseId"),
                exerciseName = entry.string("exerciseName"),
                sets = entry.maps("sets").map { set ->
                    SetEntry(
                        kg = (set["kg"] as? Number)?.toDouble() ?: 0.0,
                        reps = set.int("reps"),
                        done = set["done"] as? Boolean ?: false,
                    )
                },
            )
        },
    )

    // --- meta/settings ---

    fun settingsToMap(settings: UserSettings): Map<String, Any?> = mapOf(
        "activeProgramId" to settings.activeProgramId,
        "weightStepKg" to settings.weightStepKg,
        "baseExercisesSeeded" to settings.baseExercisesSeeded,
    )

    /** A missing document (`null`) reads as the defaults. */
    fun settingsFromMap(data: Map<String, Any?>?): UserSettings = UserSettings(
        activeProgramId = data?.get("activeProgramId") as? String,
        weightStepKg = (data?.get("weightStepKg") as? Number)?.toDouble() ?: UserSettings(null).weightStepKg,
        baseExercisesSeeded = data?.get("baseExercisesSeeded") as? Boolean ?: false,
    )

    private fun Map<String, Any?>.string(key: String): String = this[key] as? String ?: ""

    private fun Map<String, Any?>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.maps(key: String): List<Map<String, Any?>> =
        (this[key] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map { it as Map<String, Any?> }
}
