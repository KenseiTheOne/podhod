package dev.podhod.app.domain

import java.time.Instant
import java.time.LocalDate

/** An exercise from the user's catalog. Never deleted, only archived: history refers to it. */
data class Exercise(
    val id: String,
    val name: String,
    val archived: Boolean = false,
)

/** A planned exercise inside a workout: "3 × 8" is `sets = 3`, `reps = 8`. */
data class WorkoutItem(
    val exerciseId: String,
    val sets: Int,
    val reps: Int,
)

/** One workout of a program. Its position in [Program.workouts] is its place in the queue. */
data class Workout(
    val id: String,
    val name: String,
    /** "A", "B", ... derived from the position when the program is saved, see [letterFor]. */
    val letter: String,
    val items: List<WorkoutItem>,
)

data class Program(
    val id: String,
    val name: String,
    val archived: Boolean = false,
    /** Ordered: this order is the rotation A → B → C → A. */
    val workouts: List<Workout>,
)

enum class SessionStatus(
    /** Value stored in Firestore. */
    val wire: String,
) {
    IN_PROGRESS("in_progress"),
    DONE("done"),
    ;

    companion object {
        fun fromWire(value: String): SessionStatus =
            entries.firstOrNull { it.wire == value }
                ?: throw IllegalArgumentException("Unknown session status: $value")
    }
}

data class SetEntry(
    val kg: Double,
    val reps: Int,
    val done: Boolean = false,
)

/** One exercise as performed in a session. [exerciseName] is a snapshot taken when the session started. */
data class Entry(
    val exerciseId: String,
    val exerciseName: String,
    val sets: List<SetEntry>,
)

/**
 * One training session. [workoutName] and [workoutLetter] are snapshots, so editing the program later
 * does not rewrite history.
 */
data class Session(
    val id: String,
    /** The day the session counts for; can be in the past when logging retroactively. */
    val date: LocalDate,
    /** When the session was actually started; breaks ties between sessions on the same [date]. */
    val startedAt: Instant,
    val status: SessionStatus,
    val programId: String,
    val workoutId: String,
    val workoutName: String,
    val workoutLetter: String,
    val entries: List<Entry>,
) {
    /** Distinct exercise ids, stored alongside the session for the "last time" query. */
    val exerciseIds: List<String>
        get() = entries.map { it.exerciseId }.distinct()

    /** Every set is done, and there is at least one. A session can be finished without it. */
    val allSetsDone: Boolean
        get() = entries.any { it.sets.isNotEmpty() } && entries.all { entry -> entry.sets.all { it.done } }
}
