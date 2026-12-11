package dev.podhod.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.podhod.app.BuildConfig
import dev.podhod.app.data.Exporter
import dev.podhod.app.ui.Nav
import dev.podhod.app.ui.common.appContainer
import dev.podhod.app.ui.common.appViewModel
import dev.podhod.app.ui.update.rememberUpdateAction
import dev.podhod.app.ui.system.ThemeMode
import java.time.LocalDate
import kotlinx.coroutines.flow.map

/** The settings tab: [SettingsScreen] over [SettingsViewModel]; the export goes to a document the user picks. */
@Suppress("UNUSED_PARAMETER") // every tab gets its Nav; settings has nowhere to go
@Composable
fun SettingsRoute(nav: Nav) {
    val vm = appViewModel { container ->
        SettingsViewModel(
            auth = container.authRepository,
            repository = container.workoutRepository,
            themeMode = container.settingsStore.themeMode.map(ThemeMode::fromKey),
            saveTheme = { container.settingsStore.setThemeMode(it.key) },
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val updates = appContainer().updateManager
    val update by updates.state.collectAsStateWithLifecycle()
    val onUpdate = rememberUpdateAction(updates)
    val resolver = LocalContext.current.contentResolver
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Exporter.MIME_TYPE)) { uri ->
        // "wt" truncates when the user picks an existing file to overwrite.
        if (uri != null) vm.export { resolver.openOutputStream(uri, "wt") }
    }
    val actions = remember(vm, saveFile, updates, onUpdate) {
        SettingsActions(
            onTheme = vm::setTheme,
            onExport = { saveFile.launch(Exporter.defaultFileName(LocalDate.now())) },
            onSignOut = vm::requestSignOut,
            onConfirmSignOut = vm::signOut,
            onDismissSignOut = vm::dismissSignOut,
            onCheckUpdates = updates::check,
            onUpdate = onUpdate,
        )
    }
    SettingsScreen(state, BuildConfig.VERSION_NAME, actions, updates = update)
}
