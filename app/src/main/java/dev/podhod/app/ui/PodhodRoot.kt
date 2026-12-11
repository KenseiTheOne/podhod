package dev.podhod.app.ui

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.podhod.app.AppContainer
import dev.podhod.app.R
import dev.podhod.app.ui.common.appContainer
import dev.podhod.app.ui.common.appViewModel
import dev.podhod.app.ui.update.UpdateConfirmations
import dev.podhod.app.ui.system.SystemAlertHeader
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import dev.podhod.app.ui.system.systemPanel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take

/** Where the app is between sign-in and the main screens. */
enum class AppStage {
    /** Nobody is signed in: the sign-in screen. */
    SignedOut,

    /** Signed in, but the first programs and settings have not arrived yet (a new device): the loading window. */
    Loading,

    /** Signed in with data: the main screens. */
    Ready,
}

class RootViewModel(container: AppContainer) : ViewModel() {

    /** `null` until the stored theme is read, so a light-theme user does not see a dark first frame. */
    val theme: StateFlow<ThemeMode?> = container.settingsStore.themeMode
        .map(ThemeMode::fromKey)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val stage: StateFlow<AppStage> = container.authRepository.currentUser
        .map { it?.uid }
        .distinctUntilChanged()
        .flatMapLatest { uid ->
            if (uid == null) {
                flowOf(AppStage.SignedOut)
            } else {
                val repo = container.workoutRepository
                combine(repo.programs(), repo.settings()) { _, _ -> AppStage.Ready }
                    .take(1)
                    .onStart { emit(AppStage.Loading) }
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            if (container.authRepository.currentUser.value == null) AppStage.SignedOut else AppStage.Loading,
        )
}

/** The whole UI: theme from the device settings, background, and sign-in, loading or the main screens. */
@Composable
fun PodhodRoot() {
    val vm = appViewModel { RootViewModel(it) }
    val theme by vm.theme.collectAsStateWithLifecycle()
    val stage by vm.stage.collectAsStateWithLifecycle()
    // Until the theme is read the window background (dark) stays on screen; it takes a few milliseconds.
    val mode = theme ?: return
    SystemTheme(mode) {
        SystemBarsStyle(dark = SystemTheme.colors.isDark)
        appContainer().let { UpdateConfirmations(it.updatePlatform, it.updateManager) }
        Box(Modifier.fillMaxSize().systemBackground()) {
            when (stage) {
                AppStage.SignedOut -> PodhodNavHost(signedIn = false)
                AppStage.Loading -> FirstLoadScreen(Modifier.windowInsetsPadding(WindowInsets.safeDrawing))
                AppStage.Ready -> PodhodNavHost(signedIn = true)
            }
        }
    }
}

/** Status and navigation bar icons that read on the current theme's background. */
@Composable
private fun SystemBarsStyle(dark: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LaunchedEffect(activity, dark) {
        val style = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

/** "[ СИСТЕМА ] Загрузка данных…" while a new device pulls the user's data for the first time. */
@Composable
fun FirstLoadScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .fillMaxWidth()
                .systemPanel()
                .padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            SystemAlertHeader(stringResource(R.string.loading_title))
            Text(
                text = stringResource(R.string.loading_text),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                style = SystemTheme.type.body,
                color = SystemTheme.colors.text,
                textAlign = TextAlign.Center,
            )
        }
    }
}
