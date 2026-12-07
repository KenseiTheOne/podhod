package dev.podhod.app.data

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import dev.podhod.app.domain.Entry
import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Program
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import dev.podhod.app.domain.Workout
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [WorkoutRepository] over Cloud Firestore, everything under `users/{uid}/` (see the data model in the design doc).
 *
 * Offline-first: writes go to the local cache and are not awaited, so they succeed in airplane mode and sync later.
 * Reads are snapshot listeners; when the user signs out ([uid] becomes `null`) they switch to empty values.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreWorkoutRepository(
    private val firestore: FirestoreProvider,
    private val uid: StateFlow<String?>,
) : WorkoutRepository {

    /** Writes issued by this process that the server has not acknowledged yet (see [hasPendingWrites]). */
    private val trackedWrites = MutableStateFlow(0)

    private fun user(uid: String): DocumentReference = firestore.get().collection("users").document(uid)
    private fun programsOf(uid: String): CollectionReference = user(uid).collection("programs")
    private fun exercisesOf(uid: String): CollectionReference = user(uid).collection("exercises")
    private fun sessionsOf(uid: String): CollectionReference = user(uid).collection("sessions")
    private fun settingsOf(uid: String): DocumentReference = user(uid).collection("meta").document("settings")

    private fun requireUid(): String = checkNotNull(uid.value) { "Not signed in" }

    /** Runs [body] for the signed-in user, or emits [signedOut] while nobody is signed in. */
    private fun <T> perUser(signedOut: T, body: (String) -> Flow<T>): Flow<T> =
        uid.flatMapLatest { current ->
            if (current == null) {
                flowOf(signedOut)
            } else {
                body(current).catch { error ->
                    Log.w(TAG, "Listener failed", error)
                    emit(signedOut)
                }
            }
        }

    override fun programs(): Flow<List<Program>> = perUser(emptyList()) { uid ->
        programsOf(uid).snapshots().map { snapshot ->
            snapshot.documents
                .sortedBy { Dto.programCreatedAt(it.data.orEmpty()) ?: Instant.MAX }
                .map { Dto.programFromMap(it.id, it.data.orEmpty()) }
        }
    }

    override fun exercises(): Flow<List<Exercise>> = perUser(emptyList()) { uid ->
        exercisesOf(uid).snapshots().map { snapshot ->
            snapshot.documents.map { Dto.exerciseFromMap(it.id, it.data.orEmpty()) }.sortedBy { it.name.lowercase() }
        }
    }

    override fun settings(): Flow<UserSettings> = perUser(UserSettings(null)) { uid ->
        settingsOf(uid).snapshots().map { Dto.settingsFromMap(it.data) }
    }

    override fun sessionsOfProgram(programId: String): Flow<List<Session>> = perUser(emptyList()) { uid ->
        sessionsOf(uid).whereEqualTo("programId", programId).snapshots().map { it.toSessions() }
    }

    override fun sessionsInMonth(month: YearMonth): Flow<List<Session>> = perUser(emptyList()) { uid ->
        sessionsOf(uid)
            .whereGreaterThanOrEqualTo("date", month.atDay(1).toString())
            .whereLessThanOrEqualTo("date", month.atEndOfMonth().toString())
            .snapshots()
            .map { it.toSessions() }
    }

    override fun session(id: String): Flow<Session?> = perUser(null) { uid ->
        sessionsOf(uid).document(id).snapshots().map { doc ->
            doc.data?.let { Dto.sessionFromMap(doc.id, it) }
        }
    }

    override fun inProgressSession(): Flow<Session?> = perUser(null) { uid ->
        sessionsOf(uid)
            .whereEqualTo("status", SessionStatus.IN_PROGRESS.wire)
            .snapshots()
            .map { snapshot -> snapshot.toSessions().maxByOrNull { it.startedAt } }
    }

    /**
     * Pending writes as seen by metadata-including listeners on the user's documents (covers writes left over from
     * a previous run), combined with this process's own unacknowledged writes (covers deletes and old sessions
     * outside the listened range).
     */
    override fun hasPendingWrites(): Flow<Boolean> {
        val fromListeners = perUser(false) { uid ->
            combine(
                programsOf(uid).snapshots(MetadataChanges.INCLUDE).map { it.metadata.hasPendingWrites() },
                exercisesOf(uid).snapshots(MetadataChanges.INCLUDE).map { it.metadata.hasPendingWrites() },
                settingsOf(uid).snapshots(MetadataChanges.INCLUDE).map { it.metadata.hasPendingWrites() },
                sessionsOf(uid)
                    .orderBy("startedAt", Query.Direction.DESCENDING)
                    .limit(RECENT_SESSIONS)
                    .snapshots(MetadataChanges.INCLUDE)
                    .map { it.metadata.hasPendingWrites() },
            ) { flags -> flags.any { it } }
        }
        return combine(fromListeners, trackedWrites) { listeners, tracked -> listeners || tracked > 0 }
            .distinctUntilChanged()
    }

    override suspend fun lastEntry(exerciseId: String): Entry? {
        val query = sessionsOf(requireUid())
            .whereArrayContains("exerciseIds", exerciseId)
            .whereEqualTo("status", SessionStatus.DONE.wire)
            .orderBy("date", Query.Direction.DESCENDING)
            .limit(1)
        // Cache first: the snapshot listeners keep it in sync, and a gym with a weak signal must not
        // stall the start of a workout. The server is asked (with a timeout) only when the cache has nothing.
        val cached = runCatching { query.get(Source.CACHE).await() }
            .onFailure { Log.w(TAG, "lastEntry($exerciseId): cache read failed", it) }
            .getOrNull()
        val snapshot = cached?.takeUnless { it.isEmpty }
            ?: runCatching { withTimeoutOrNull(SERVER_READ_TIMEOUT_MS) { query.get(Source.SERVER).await() } }
                .onFailure { Log.w(TAG, "lastEntry($exerciseId): server read failed", it) }
                .getOrNull()
            ?: return null
        return snapshot.toSessions().firstOrNull()?.entries?.firstOrNull { it.exerciseId == exerciseId }
    }

    override suspend fun saveProgram(program: Program): String {
        val programs = programsOf(requireUid())
        val isNew = program.id.isBlank()
        val normalized = SessionDrafts.normalize(program) { programs.document().id }
        val data = Dto.programToMap(normalized, createdAt = if (isNew) Instant.now() else null)
        // Merge keeps `createdAt` of an existing program; the other fields (arrays included) are replaced.
        programs.document(normalized.id).set(data, SetOptions.merge()).track("saveProgram")
        return normalized.id
    }

    override suspend fun archiveProgram(programId: String) {
        programsOf(requireUid()).document(programId)
            .set(mapOf("archived" to true), SetOptions.merge())
            .track("archiveProgram")
    }

    override suspend fun setActiveProgram(programId: String?) {
        settingsOf(requireUid()).set(mapOf("activeProgramId" to programId), SetOptions.merge()).track("setActiveProgram")
    }

    override suspend fun createExercise(name: String): Exercise {
        val doc = exercisesOf(requireUid()).document()
        val exercise = Exercise(id = doc.id, name = name.trim())
        doc.set(Dto.exerciseToMap(exercise)).track("createExercise")
        return exercise
    }

    override suspend fun startSession(programId: String, workout: Workout, date: LocalDate): String {
        val doc = sessionsOf(requireUid()).document()
        val session = SessionDrafts.newSession(
            id = doc.id,
            programId = programId,
            workout = workout,
            date = date,
            startedAt = Instant.now(),
            exercises = exercises().first(),
            lastEntry = ::lastEntry,
        )
        doc.set(Dto.sessionToMap(session)).track("startSession")
        return doc.id
    }

    override suspend fun updateSession(session: Session) {
        sessionsOf(requireUid()).document(session.id).set(Dto.sessionToMap(session)).track("updateSession")
    }

    override suspend fun finishSession(sessionId: String) {
        sessionsOf(requireUid()).document(sessionId)
            .update("status", SessionStatus.DONE.wire)
            .track("finishSession")
    }

    override suspend fun deleteSession(sessionId: String) {
        sessionsOf(requireUid()).document(sessionId).delete().track("deleteSession")
    }

    override suspend fun setWeightStep(kg: Double) {
        settingsOf(requireUid()).set(mapOf("weightStepKg" to kg), SetOptions.merge()).track("setWeightStep")
    }

    override suspend fun ensureBaseExercises() {
        val uid = requireUid()
        val settingsDoc = settingsOf(uid)
        // The cache is enough when it holds the settings document. Without it (a new account or a fresh device)
        // only the server can tell whether another device already seeded: no answer, no seeding this time.
        val cached = runCatching { settingsDoc.get(Source.CACHE).await() }.getOrNull()?.takeIf { it.exists() }
        val settings = cached
            ?: runCatching { withTimeoutOrNull(SERVER_READ_TIMEOUT_MS) { settingsDoc.get(Source.SERVER).await() } }
                .onFailure { Log.w(TAG, "ensureBaseExercises: settings server read failed", it) }
                .getOrNull()
            ?: run {
                Log.i(TAG, "ensureBaseExercises: settings unknown, skipping for now")
                return
            }
        if (Dto.settingsFromMap(settings.data).baseExercisesSeeded) return

        val existing = serverThenCache("ensureBaseExercises: exercises", SERVER_READ_TIMEOUT_MS) {
            exercisesOf(uid).get(it).await()
        }.documents
        val missing = BaseExercises.missing(
            existingIds = existing.map { it.id },
            existingNames = existing.map { Dto.exerciseFromMap(it.id, it.data.orEmpty()).name },
        )
        // The reads above swallow errors, cancellation included: do not write for a user who has signed out since.
        currentCoroutineContext().ensureActive()
        if (this.uid.value != uid) return
        val exercises = exercisesOf(uid)
        val batch = firestore.get().batch()
        for (base in missing) {
            // Merge with a stable id: a device seeding at the same moment writes the same documents.
            batch.set(exercises.document(base.id), Dto.exerciseToMap(Exercise(base.id, base.name)), SetOptions.merge())
        }
        batch.set(settingsDoc, mapOf("baseExercisesSeeded" to true), SetOptions.merge())
        batch.commit().track("ensureBaseExercises")
        Log.i(TAG, "ensureBaseExercises: added ${missing.size} base exercises")
    }

    override suspend fun exportSnapshot(): ExportSnapshot = coroutineScope {
        val uid = requireUid()
        val exercises = async {
            serverThenCache("export exercises") { exercisesOf(uid).get(it).await() }
                .documents.map { Dto.exerciseFromMap(it.id, it.data.orEmpty()) }
                .sortedBy { it.name.lowercase() }
        }
        val programs = async {
            serverThenCache("export programs") { programsOf(uid).get(it).await() }
                .documents
                .sortedBy { Dto.programCreatedAt(it.data.orEmpty()) ?: Instant.MAX }
                .map { Dto.programFromMap(it.id, it.data.orEmpty()) }
        }
        val settings = async {
            // A settings document that was never written is missing from the cache too: read it as the defaults.
            runCatching { serverThenCache("export settings") { settingsOf(uid).get(it).await() } }
                .onFailure { Log.w(TAG, "export settings: no copy, using defaults", it) }
                .getOrNull()
                .let { Dto.settingsFromMap(it?.data) }
        }
        val sessions = async {
            serverThenCache("export sessions") { sessionsOf(uid).get(it).await() }
                .toSessions()
                .sortedWith(compareBy<Session>({ it.date }, { it.startedAt }))
        }
        ExportSnapshot(exercises.await(), programs.await(), settings.await(), sessions.await())
    }

    /** [read] from the server within [timeoutMs]; on a timeout or an error, from the local cache. */
    private suspend fun <T : Any> serverThenCache(
        what: String,
        timeoutMs: Long = EXPORT_SERVER_TIMEOUT_MS,
        read: suspend (Source) -> T,
    ): T {
        val fromServer = runCatching { withTimeoutOrNull(timeoutMs) { read(Source.SERVER) } }
            .onFailure { Log.w(TAG, "$what: server read failed, using the cache", it) }
            .getOrNull()
        return fromServer ?: read(Source.CACHE)
    }

    private fun com.google.firebase.firestore.QuerySnapshot.toSessions(): List<Session> =
        documents.mapNotNull { doc ->
            runCatching { Dto.sessionFromMap(doc.id, doc.data.orEmpty()) }
                .onFailure { Log.w(TAG, "Skipping malformed session ${doc.id}", it) }
                .getOrNull()
        }

    /** Fire-and-forget: counts the write as pending until the server acknowledges it; failures are logged. */
    private fun Task<Void>.track(what: String) {
        trackedWrites.update { it + 1 }
        addOnCompleteListener { task ->
            trackedWrites.update { it - 1 }
            task.exception?.let { Log.w(TAG, "$what failed", it) }
        }
    }

    private companion object {
        const val TAG = "FirestoreRepo"
        const val RECENT_SESSIONS = 50L
        const val SERVER_READ_TIMEOUT_MS = 3_000L
        const val EXPORT_SERVER_TIMEOUT_MS = 5_000L
    }
}
