package dev.podhod.app.data

import dev.podhod.app.domain.Entry
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.Workout
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * [WorkoutRepository] kept in memory, for running the app before a Firebase project exists and for tests.
 * Nothing survives a restart; there is no server, so [hasPendingWrites] is always `false`.
 */
class InMemoryWorkoutRepository(
    initial: SeedData.Snapshot = SeedData.Snapshot(),
    private val clock: Clock = Clock.systemDefaultZone(),
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : WorkoutRepository {

    private val programs = MutableStateFlow(initial.programs)
    private val exercises = MutableStateFlow(initial.exercises)
    private val settings = MutableStateFlow(initial.settings)
    private val sessions = MutableStateFlow(initial.sessions)

    override fun programs(): Flow<List<Program>> = programs

    override fun exercises(): Flow<List<Exercise>> = exercises.map { list -> list.sortedBy { it.name.lowercase() } }

    override fun settings(): Flow<UserSettings> = settings

    override fun sessionsOfProgram(programId: String): Flow<List<Session>> =
        sessions.map { list -> list.filter { it.programId == programId } }.distinctUntilChanged()

    override fun sessionsInMonth(month: YearMonth): Flow<List<Session>> =
        sessions.map { list -> list.filter { YearMonth.from(it.date) == month } }.distinctUntilChanged()

    override fun session(id: String): Flow<Session?> =
        sessions.map { list -> list.firstOrNull { it.id == id } }.distinctUntilChanged()

    override fun inProgressSession(): Flow<Session?> =
        sessions.map { list ->
            list.filter { it.status == SessionStatus.IN_PROGRESS }.maxByOrNull { it.startedAt }
        }.distinctUntilChanged()

    override fun hasPendingWrites(): Flow<Boolean> = flowOf(false)

    override suspend fun lastEntry(exerciseId: String): Entry? =
        sessions.value
            .filter { it.status == SessionStatus.DONE && exerciseId in it.exerciseIds }
            .maxWithOrNull(compareBy<Session>({ it.date }, { it.startedAt }))
            ?.entries
            ?.firstOrNull { it.exerciseId == exerciseId }

    override suspend fun saveProgram(program: Program): String {
        val normalized = SessionDrafts.normalize(program, newId)
        programs.update { list ->
            if (list.any { it.id == normalized.id }) {
                list.map { if (it.id == normalized.id) normalized else it }
            } else {
                list + normalized
            }
        }
        return normalized.id
    }

    override suspend fun archiveProgram(programId: String) {
        programs.update { list -> list.map { if (it.id == programId) it.copy(archived = true) else it } }
    }

    override suspend fun setActiveProgram(programId: String?) {
        settings.update { it.copy(activeProgramId = programId) }
    }

    override suspend fun createExercise(name: String): Exercise {
        val exercise = Exercise(id = newId(), name = name.trim())
        exercises.update { it + exercise }
        return exercise
    }

    override suspend fun startSession(programId: String, workout: Workout, date: LocalDate): String {
        val session = SessionDrafts.newSession(
            id = newId(),
            programId = programId,
            workout = workout,
            date = date,
            startedAt = Instant.now(clock),
            exercises = exercises.value,
            lastEntry = ::lastEntry,
        )
        sessions.update { it + session }
        return session.id
    }

    override suspend fun updateSession(session: Session) {
        sessions.update { list ->
            if (list.any { it.id == session.id }) list.map { if (it.id == session.id) session else it } else list + session
        }
    }

    override suspend fun finishSession(sessionId: String) {
        sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(status = SessionStatus.DONE) else it }
        }
    }

    override suspend fun deleteSession(sessionId: String) {
        sessions.update { list -> list.filterNot { it.id == sessionId } }
    }

    override suspend fun setWeightStep(kg: Double) {
        settings.update { it.copy(weightStepKg = kg) }
    }

    override suspend fun ensureBaseExercises() {
        if (settings.value.baseExercisesSeeded) return
        exercises.update { list ->
            list + BaseExercises.missing(list.map { it.id }, list.map { it.name }).map { Exercise(it.id, it.name) }
        }
        settings.update { it.copy(baseExercisesSeeded = true) }
    }

    override suspend fun exportSnapshot(): ExportSnapshot = ExportSnapshot(
        exercises = exercises.value.sortedBy { it.name.lowercase() },
        programs = programs.value,
        settings = settings.value,
        sessions = sessions.value.sortedWith(compareBy<Session>({ it.date }, { it.startedAt })),
    )

    companion object {
        /** A repository filled with the prototype's "Сплит A/B/C" program and a month of history before [today]. */
        fun seeded(clock: Clock = Clock.systemDefaultZone()): InMemoryWorkoutRepository =
            InMemoryWorkoutRepository(SeedData.prototype(LocalDate.now(clock), clock.zone), clock)
    }
}
