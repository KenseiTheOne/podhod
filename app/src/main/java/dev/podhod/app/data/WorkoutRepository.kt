package dev.podhod.app.data

import dev.podhod.app.domain.Entry
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.Workout
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

/** Synced per-user settings, stored in `users/{uid}/meta/settings`. */
data class UserSettings(
    val activeProgramId: String?,
    val weightStepKg: Double = 2.5,
    /** `true` once the base exercise directory was added to this account (see [WorkoutRepository.ensureBaseExercises]). */
    val baseExercisesSeeded: Boolean = false,
)

/** Everything the user has, for the JSON export: archived exercises and programs included, every session. */
data class ExportSnapshot(
    val exercises: List<Exercise>,
    val programs: List<Program>,
    val settings: UserSettings,
    val sessions: List<Session>,
)

/**
 * All of the signed-in user's training data. Reads are live flows; writes are offline-first: they are applied to
 * the local cache at once and never wait for the server.
 */
interface WorkoutRepository {

    /** All programs, archived ones included, oldest first. */
    fun programs(): Flow<List<Program>>

    /** The whole exercise catalog, archived ones included, sorted by name. */
    fun exercises(): Flow<List<Exercise>>

    fun settings(): Flow<UserSettings>

    /** Every session (in progress and done) of one program, in no particular order. */
    fun sessionsOfProgram(programId: String): Flow<List<Session>>

    /** Every session whose [Session.date] falls into [month], from all programs. */
    fun sessionsInMonth(month: YearMonth): Flow<List<Session>>

    /** One session, or `null` when it does not exist (or was deleted). */
    fun session(id: String): Flow<Session?>

    /** The unfinished session, if any (the latest started one if there are several). */
    fun inProgressSession(): Flow<Session?>

    /** `true` while some local writes have not reached the server yet. */
    fun hasPendingWrites(): Flow<Boolean>

    /** The entry for [exerciseId] in the latest finished session that contains it, from any program. */
    suspend fun lastEntry(exerciseId: String): Entry?

    /**
     * Creates or replaces a program. A blank [Program.id] (or blank workout id) gets a new id; workout letters are
     * recomputed from their positions. Returns the program id.
     */
    suspend fun saveProgram(program: Program): String

    suspend fun archiveProgram(programId: String)

    suspend fun setActiveProgram(programId: String?)

    suspend fun createExercise(name: String): Exercise

    /**
     * Starts an in-progress session of [workout] dated [date], with sets prefilled from each exercise's last
     * finished entry (see [dev.podhod.app.domain.Prefill]). Returns the new session id.
     */
    suspend fun startSession(programId: String, workout: Workout, date: LocalDate): String

    /** Writes the whole session document. Callers debounce frequent edits (~500 ms). */
    suspend fun updateSession(session: Session)

    suspend fun finishSession(sessionId: String)

    suspend fun deleteSession(sessionId: String)

    suspend fun setWeightStep(kg: Double)

    /**
     * Adds the base exercise directory ([BaseExercises]) once per account: when the settings do not say it was done
     * yet, writes every base exercise whose id and name are not in the directory already, and marks the settings.
     * Does nothing when it cannot tell whether it was done (no settings in the cache and no answer from the server).
     */
    suspend fun ensureBaseExercises()

    /**
     * One-time read of all the user's data for the export. Prefers the server (so the file is complete on a device
     * whose cache is behind) and falls back to the local cache when the server does not answer in time.
     */
    suspend fun exportSnapshot(): ExportSnapshot
}
