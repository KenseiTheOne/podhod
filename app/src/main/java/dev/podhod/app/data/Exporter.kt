package dev.podhod.app.data

import dev.podhod.app.domain.Entry
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Writes all of the user's data as one pretty-printed JSON file:
 * `{schemaVersion, exportedAt, exercises, programs, settings, sessions}`. There is no import; the file is the
 * user's own copy, readable by people and scripts.
 */
class Exporter(
    private val repository: WorkoutRepository,
    private val clock: Clock = Clock.systemUTC(),
) {

    /** Reads everything (see [WorkoutRepository.exportSnapshot]) and writes the JSON to [out], closing it. */
    suspend fun write(out: OutputStream) {
        val json = encode(repository.exportSnapshot(), Instant.now(clock))
        out.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
    }

    companion object {
        const val SCHEMA_VERSION = 1
        const val MIME_TYPE = "application/json"

        private val json = Json {
            prettyPrint = true
            encodeDefaults = true
        }

        /** "podhod-export-2026-12-04.json". */
        fun defaultFileName(date: LocalDate): String = "podhod-export-$date.json"

        fun encode(snapshot: ExportSnapshot, exportedAt: Instant): String =
            json.encodeToString(ExportFile.serializer(), ExportFile.of(snapshot, exportedAt))
    }
}

// The file format. Field names follow the Firestore data model; dates are `yyyy-MM-dd`, instants ISO-8601 UTC.

@Serializable
internal data class ExportFile(
    val schemaVersion: Int,
    val exportedAt: String,
    val exercises: List<ExportExercise>,
    val programs: List<ExportProgram>,
    val settings: ExportSettings,
    val sessions: List<ExportSession>,
) {
    companion object {
        fun of(snapshot: ExportSnapshot, exportedAt: Instant) = ExportFile(
            schemaVersion = Exporter.SCHEMA_VERSION,
            exportedAt = exportedAt.toString(),
            exercises = snapshot.exercises.map(ExportExercise::of),
            programs = snapshot.programs.map(ExportProgram::of),
            settings = ExportSettings(snapshot.settings.activeProgramId, snapshot.settings.weightStepKg),
            sessions = snapshot.sessions.map(ExportSession::of),
        )
    }
}

@Serializable
internal data class ExportExercise(val id: String, val name: String, val archived: Boolean) {
    companion object {
        fun of(e: Exercise) = ExportExercise(e.id, e.name, e.archived)
    }
}

@Serializable
internal data class ExportProgram(
    val id: String,
    val name: String,
    val archived: Boolean,
    val workouts: List<ExportWorkout>,
) {
    companion object {
        fun of(p: Program) = ExportProgram(
            id = p.id,
            name = p.name,
            archived = p.archived,
            workouts = p.workouts.map { w ->
                ExportWorkout(w.id, w.name, w.letter, w.items.map { ExportWorkoutItem(it.exerciseId, it.sets, it.reps) })
            },
        )
    }
}

@Serializable
internal data class ExportWorkout(val id: String, val name: String, val letter: String, val items: List<ExportWorkoutItem>)

@Serializable
internal data class ExportWorkoutItem(val exerciseId: String, val sets: Int, val reps: Int)

@Serializable
internal data class ExportSettings(val activeProgramId: String?, val weightStepKg: Double)

@Serializable
internal data class ExportSession(
    val id: String,
    val date: String,
    val startedAt: String,
    val status: String,
    val programId: String,
    val workoutId: String,
    val workoutName: String,
    val workoutLetter: String,
    val exerciseIds: List<String>,
    val entries: List<ExportEntry>,
) {
    companion object {
        fun of(s: Session) = ExportSession(
            id = s.id,
            date = s.date.toString(),
            startedAt = s.startedAt.toString(),
            status = s.status.wire,
            programId = s.programId,
            workoutId = s.workoutId,
            workoutName = s.workoutName,
            workoutLetter = s.workoutLetter,
            exerciseIds = s.exerciseIds,
            entries = s.entries.map(ExportEntry::of),
        )
    }
}

@Serializable
internal data class ExportEntry(val exerciseId: String, val exerciseName: String, val sets: List<ExportSet>) {
    companion object {
        fun of(e: Entry) = ExportEntry(e.exerciseId, e.exerciseName, e.sets.map { ExportSet(it.kg, it.reps, it.done) })
    }
}

@Serializable
internal data class ExportSet(val kg: Double, val reps: Int, val done: Boolean)
