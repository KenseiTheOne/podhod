package dev.podhod.app.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.podhod.app.data.AppUser
import dev.podhod.app.data.AuthRepository
import dev.podhod.app.data.Exporter
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.ui.system.ThemeMode
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExportStatus { Idle, Busy, Done, Failed }

data class SettingsState(
    val user: AppUser? = null,
    val pendingWrites: Boolean = false,
    val theme: ThemeMode = ThemeMode.Dark,
    val weightStepKg: Double = 2.5,
    val export: ExportStatus = ExportStatus.Idle,
    val confirmSignOut: Boolean = false,
)

/**
 * Settings: the theme lives on the device ([themeMode] / [saveTheme], backed by the DataStore at the app root, so
 * the whole app re-themes as soon as it is written); the weight step is synced through the repository.
 */
class SettingsViewModel(
    private val auth: AuthRepository,
    private val repository: WorkoutRepository,
    themeMode: Flow<ThemeMode>,
    private val saveTheme: suspend (ThemeMode) -> Unit,
    private val exporter: Exporter = Exporter(repository),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val export = MutableStateFlow(ExportStatus.Idle)
    private val confirmSignOut = MutableStateFlow(false)

    val state: StateFlow<SettingsState> =
        combine(
            auth.currentUser,
            repository.hasPendingWrites(),
            themeMode,
            repository.settings(),
            combine(export, confirmSignOut, ::Pair),
        ) { user, pending, theme, settings, (exportStatus, signOut) ->
            SettingsState(user, pending, theme, settings.weightStepKg, exportStatus, signOut)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState(user = auth.currentUser.value))

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { saveTheme(mode) }
    }

    fun setWeightStep(kg: Double) {
        viewModelScope.launch { repository.setWeightStep(kg) }
    }

    /** Writes the export into the stream from [open] (the document the user picked); `null` counts as a failure. */
    fun export(open: () -> OutputStream?) {
        if (export.value == ExportStatus.Busy) return
        export.value = ExportStatus.Busy
        viewModelScope.launch {
            export.value = try {
                withContext(io) {
                    val out = checkNotNull(open()) { "Could not open the export file" }
                    exporter.write(out)
                }
                ExportStatus.Done
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Export failed", e)
                ExportStatus.Failed
            }
        }
    }

    fun requestSignOut() {
        confirmSignOut.value = true
    }

    fun dismissSignOut() {
        confirmSignOut.value = false
    }

    /** Signs out; the app switches to the sign-in screen by itself. */
    fun signOut() {
        confirmSignOut.value = false
        viewModelScope.launch { auth.signOut() }
    }

    companion object {
        /** The weight step choices, kg. */
        val WEIGHT_STEPS = listOf(1.0, 2.5, 5.0)
        private const val TAG = "Settings"
    }
}
