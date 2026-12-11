package dev.podhod.app.update

import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why an update step failed; each has its own message in the UI. */
enum class UpdateError {
    /** GitHub or the download did not answer. */
    Network,

    /** The downloaded file is not the size the release lists. */
    Incomplete,

    /** The APK is not signed with the running app's certificate. */
    Signature,

    /** The APK is another app or another version than its name says. */
    WrongPackage,

    /** The file could not be written. */
    Storage,

    /** Install permission was not granted. */
    Permission,

    /** The system installer refused or failed. */
    Install,
}

class UpdateException(val error: UpdateError, message: String, cause: Throwable? = null) : Exception(message, cause)

sealed interface UpdateStatus {
    /** Nothing going on; the panel shows [UpdateState.available] if there is one. */
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Downloading(val percent: Int) : UpdateStatus

    /** Handed to the system installer; its confirmation window is up or about to be. */
    data object Installing : UpdateStatus
    data class Failed(val error: UpdateError) : UpdateStatus
}

data class UpdateState(
    /** `false` in debug builds: their signature differs from the release one, so they never update. */
    val enabled: Boolean,
    val currentVersion: String,
    /** A newer release, if one is known. */
    val available: AvailableUpdate? = null,
    val status: UpdateStatus = UpdateStatus.Idle,
    /** Version code the user hid the notice for on the "Today" screen. */
    val dismissedCode: Int = 0,
) {
    val busy: Boolean
        get() = status is UpdateStatus.Checking || status is UpdateStatus.Downloading || status is UpdateStatus.Installing

    /** The "Today" notice: an update the user has not hidden. */
    val showNotice: Boolean
        get() = enabled && available != null && available.versionCode > dismissedCode
}

/** Device-local memory of the updater (DataStore in the app). */
interface UpdatePrefs {
    suspend fun lastUpdateCheck(): Long
    suspend fun setLastUpdateCheck(millis: Long)
    val dismissedUpdateCode: Flow<Int>
    suspend fun setDismissedUpdateCode(code: Int)
    suspend fun cachedUpdate(): String?
    suspend fun setCachedUpdate(json: String?)
}

/** Download, verification and install, on Android in [AndroidUpdatePlatform]. */
interface UpdatePlatform {
    /** The APK of [update], downloaded with progress in percent, or reused when already complete. */
    suspend fun download(update: AvailableUpdate, onProgress: (Int) -> Unit): File

    /** Throws [UpdateException] unless [file] is this app, at [update]'s version, signed like the running app. */
    suspend fun verify(file: File, update: AvailableUpdate)

    /** Hands [file] to the system installer; the outcome arrives through [UpdateManager.onInstallResult]. */
    suspend fun install(file: File)

    /** Deletes downloaded APKs except the one of [keep]. */
    suspend fun cleanUp(keep: AvailableUpdate?)
}

/**
 * The app's self-update from GitHub Releases. Lives as long as the process ([scope] is the app scope) so a
 * download goes on while the user moves between screens. Checks at launch at most once per six hours, silently;
 * a check from Settings reports its errors. Never touches the startup path: [start] runs in the background.
 */
class UpdateManager(
    private val enabled: Boolean,
    currentVersion: String,
    private val currentCode: Int,
    private val latestRelease: suspend () -> GitHubRelease?,
    private val prefs: UpdatePrefs,
    private val platform: UpdatePlatform,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val autoCheckDelayMillis: Long = AUTO_CHECK_DELAY_MILLIS,
    private val log: (String, Throwable) -> Unit = { message, error -> Log.w(TAG, message, error) },
) {

    private val mutableState = MutableStateFlow(UpdateState(enabled, currentVersion))
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    private var job: Job? = null

    /** At launch: restore the known update, clean old downloads, then check if six hours have passed. */
    fun start() {
        if (!enabled) return
        scope.launch {
            prefs.dismissedUpdateCode.collect { code -> mutableState.update { it.copy(dismissedCode = code) } }
        }
        job = scope.launch {
            val cached = Releases.decode(prefs.cachedUpdate())?.takeIf { Releases.isNewer(it.versionCode, currentCode) }
            if (cached != null) mutableState.update { it.copy(available = cached) }
            runQuietly { platform.cleanUp(keep = cached) }
            if (Releases.shouldAutoCheck(now(), prefs.lastUpdateCheck())) {
                delay(autoCheckDelayMillis)
                runCheck(manual = false)
            }
        }
    }

    /** The "check for updates" button. */
    fun check() {
        if (!enabled || state.value.busy) return
        job = scope.launch { runCheck(manual = true) }
    }

    /** Downloads, verifies and installs [UpdateState.available]. The caller has made sure installs are allowed. */
    fun install() {
        val update = state.value.available
        if (!enabled || update == null || state.value.busy) return
        job = scope.launch {
            try {
                setStatus(UpdateStatus.Downloading(0))
                val file = platform.download(update) { percent -> setStatus(UpdateStatus.Downloading(percent)) }
                platform.verify(file, update)
                setStatus(UpdateStatus.Installing)
                platform.install(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateException) {
                log("Update failed", e)
                setStatus(UpdateStatus.Failed(e.error))
            } catch (e: IOException) {
                log("Update download failed", e)
                setStatus(UpdateStatus.Failed(UpdateError.Network))
            } catch (e: Exception) {
                log("Update install failed", e)
                setStatus(UpdateStatus.Failed(UpdateError.Install))
            }
        }
    }

    /** Hides the "Today" notice until a newer version than the current one comes out. */
    fun dismiss() {
        val code = state.value.available?.versionCode ?: return
        mutableState.update { it.copy(dismissedCode = code) }
        scope.launch { prefs.setDismissedUpdateCode(code) }
    }

    /** The user came back from the system settings without allowing installs. */
    fun onPermissionDenied() {
        if (!state.value.busy) setStatus(UpdateStatus.Failed(UpdateError.Permission))
    }

    /**
     * Outcome of the system installer. Success usually never arrives: the update replaces this process. A user
     * who closes the confirmation window gets the update offered again (the download is kept).
     */
    fun onInstallResult(result: InstallResult) {
        setStatus(
            when (result) {
                InstallResult.Success, InstallResult.Aborted -> UpdateStatus.Idle
                InstallResult.Failed -> UpdateStatus.Failed(UpdateError.Install)
            },
        )
    }

    private suspend fun runCheck(manual: Boolean) {
        val before = state.value.status
        setStatus(UpdateStatus.Checking)
        val release = try {
            latestRelease()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Update check failed", e)
            setStatus(if (manual) UpdateStatus.Failed(UpdateError.Network) else before)
            return
        }
        val update = release?.let { Releases.findUpdate(it, currentCode) }
        runQuietly {
            prefs.setLastUpdateCheck(now())
            prefs.setCachedUpdate(update?.let(Releases::encode))
        }
        mutableState.update {
            it.copy(available = update, status = if (update == null) UpdateStatus.UpToDate else UpdateStatus.Idle)
        }
        if (update == null) runQuietly { platform.cleanUp(keep = null) }
    }

    private fun setStatus(status: UpdateStatus) = mutableState.update { it.copy(status = status) }

    private suspend fun runQuietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Update housekeeping failed", e)
        }
    }

    companion object {
        private const val TAG = "Update"

        /** Lets the first screen and Firestore settle before the network check. */
        const val AUTO_CHECK_DELAY_MILLIS = 3_000L
    }
}

enum class InstallResult { Success, Aborted, Failed }
