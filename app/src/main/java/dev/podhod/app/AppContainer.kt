package dev.podhod.app

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import dev.podhod.app.data.AuthRepository
import dev.podhod.app.data.FakeAuthRepository
import dev.podhod.app.data.FirebaseAuthRepository
import dev.podhod.app.data.FirestoreProvider
import dev.podhod.app.data.FirestoreWorkoutRepository
import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.data.SettingsStore
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.update.AndroidUpdatePlatform
import dev.podhod.app.update.GitHubReleaseSource
import dev.podhod.app.update.UpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Manual DI. Without `app/google-services.json` the build sets [BuildConfig.USE_FAKE_BACKEND] and the app runs on
 * an in-memory backend with seeded test data and a fake sign-in; otherwise it uses Firebase Auth and Firestore.
 */
class AppContainer(context: Context) {

    val useFakeBackend: Boolean = BuildConfig.USE_FAKE_BACKEND

    /** Lives as long as the process. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsStore: SettingsStore = SettingsStore(context)

    /** `null` with the fake backend. */
    val firestoreProvider: FirestoreProvider? = if (useFakeBackend) null else FirestoreProvider()

    val authRepository: AuthRepository =
        if (firestoreProvider == null) {
            FakeAuthRepository()
        } else {
            FirebaseAuthRepository(context, FirebaseAuth.getInstance(), firestoreProvider)
        }

    val workoutRepository: WorkoutRepository =
        if (firestoreProvider == null) {
            InMemoryWorkoutRepository.seeded()
        } else {
            FirestoreWorkoutRepository(firestoreProvider, MappedStateFlow(authRepository.currentUser) { it?.uid })
        }

    val updatePlatform: AndroidUpdatePlatform = AndroidUpdatePlatform(context)

    /** Self-update from GitHub Releases; off in debug builds, whose signature differs from the release one. */
    val updateManager: UpdateManager = UpdateManager(
        enabled = !BuildConfig.DEBUG,
        currentVersion = BuildConfig.VERSION_NAME,
        currentCode = BuildConfig.VERSION_CODE,
        latestRelease = GitHubReleaseSource(userAgent = "Podhod/${BuildConfig.VERSION_NAME}")::latest,
        prefs = settingsStore,
        platform = updatePlatform,
        scope = appScope,
    )

    init {
        // In the background; never delays the first screen.
        updateManager.start()

        // Each time a user is signed in (at launch or after sign-in), make sure their directory got the base
        // exercises. In the background, off the UI; a sign-out cancels it.
        appScope.launch {
            authRepository.currentUser.map { it?.uid }.distinctUntilChanged().collectLatest { uid ->
                if (uid == null) return@collectLatest
                try {
                    workoutRepository.ensureBaseExercises()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w(TAG, "Adding the base exercises failed", error)
                }
            }
        }
    }

    private companion object {
        const val TAG = "AppContainer"
    }
}

/**
 * [source] seen through [transform], with no coroutine in between: a fresh collector (or a [value] read) sees the
 * new uid in the same instant the auth state changes. A `stateIn` copy lags behind, so a listener started right
 * after sign-in could still read the signed-out uid and report an empty first load.
 */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class MappedStateFlow<T, R>(
    private val source: StateFlow<T>,
    private val transform: (T) -> R,
) : StateFlow<R> {
    override val value: R get() = transform(source.value)
    override val replayCache: List<R> get() = listOf(value)

    override suspend fun collect(collector: FlowCollector<R>): Nothing {
        source.map(transform).distinctUntilChanged().collect(collector)
        awaitCancellation()
    }
}
