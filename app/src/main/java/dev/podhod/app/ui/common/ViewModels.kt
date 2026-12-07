package dev.podhod.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.podhod.app.AppContainer
import dev.podhod.app.PodhodApp

/** The app's dependency container, from the application context. */
@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as PodhodApp).container

/**
 * A [ViewModel] scoped to the current navigation entry (or activity), built from the [AppContainer].
 * Inside [create], `createSavedStateHandle()` gives the entry's arguments and saved state.
 * Pass [key] when one screen needs several instances of the same class (e.g. per session id).
 *
 * ```
 * val vm = appViewModel { WorkoutViewModel(it.workoutRepository, sessionId) }
 * ```
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: CreationExtras.(AppContainer) -> VM,
): VM {
    val container = appContainer()
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}
