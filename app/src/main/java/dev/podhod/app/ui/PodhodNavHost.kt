package dev.podhod.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.podhod.app.BuildConfig
import dev.podhod.app.ui.calendar.CalendarRoute
import dev.podhod.app.ui.exercises.ExercisePickerRoute
import dev.podhod.app.ui.kit.KitScreen
import dev.podhod.app.ui.program.ProgramEditRoute
import dev.podhod.app.ui.programs.ProgramsRoute
import dev.podhod.app.ui.settings.SettingsRoute
import dev.podhod.app.ui.signin.SignInRoute
import dev.podhod.app.ui.system.SystemBottomBar
import dev.podhod.app.ui.system.SystemTab
import dev.podhod.app.ui.today.TodayRoute
import dev.podhod.app.ui.workout.WorkoutRoute
import kotlinx.coroutines.flow.StateFlow

/** Route patterns. */
object Routes {
    const val SIGN_IN = "signin"
    const val TODAY = "today"
    const val WORKOUT = "workout/{sessionId}"
    const val CALENDAR = "calendar"
    const val PROGRAMS = "programs"
    const val PROGRAM = "program/{programId}"
    const val EXERCISES = "exercises"
    const val SETTINGS = "settings"

    /** Debug builds only: the component gallery. Reached with `navigate("kit")`; there is no UI entry. */
    const val KIT = "kit"

    /** The `programId` of a program that does not exist yet. */
    const val NEW_PROGRAM_ID = "new"

    /** Key in the opener's `savedStateHandle` that receives the exercise chosen in the picker. */
    const val PICKED_EXERCISE_ID = "pickedExerciseId"

    fun workout(sessionId: String) = "workout/$sessionId"
    fun program(programId: String) = "program/$programId"

    val tabs: Map<SystemTab, String> = mapOf(
        SystemTab.Today to TODAY,
        SystemTab.Calendar to CALENDAR,
        SystemTab.Programs to PROGRAMS,
        SystemTab.Settings to SETTINGS,
    )

    fun tabOf(route: String?): SystemTab? = tabs.entries.firstOrNull { it.value == route }?.key
}

/**
 * The app's screens. Signed out, the graph holds only the sign-in screen; signed in, the main screens starting at
 * "Today". Switching between the two builds a fresh back stack.
 *
 * Handles system insets and the bottom bar only; every screen draws its own title and top spacing.
 */
@Composable
fun PodhodNavHost(signedIn: Boolean, modifier: Modifier = Modifier) {
    key(signedIn) {
        val controller = rememberNavController()
        val current by controller.currentBackStackEntryAsState()
        val tab = Routes.tabOf(current?.destination?.route)
        Column(modifier.fillMaxSize()) {
            NavHost(
                navController = controller,
                startDestination = if (signedIn) Routes.TODAY else Routes.SIGN_IN,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    // With the bar, the bar keeps clear of the navigation bar; without it, the screen does (and of the IME).
                    .then(if (tab == null) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier),
                enterTransition = { fadeIn(tween(FADE_MS)) },
                exitTransition = { fadeOut(tween(FADE_MS)) },
            ) {
                if (signedIn) mainGraph(controller) else composable(Routes.SIGN_IN) { SignInRoute() }
                if (BuildConfig.DEBUG) composable(Routes.KIT) { KitScreen() }
            }
            if (tab != null) {
                SystemBottomBar(selected = tab, onSelect = { controller.openTab(it) })
            }
        }
    }
}

private const val FADE_MS = 180

private fun NavGraphBuilder.mainGraph(controller: NavHostController) {
    composable(Routes.TODAY) { TodayRoute(rememberNav(controller, it)) }
    composable(
        Routes.WORKOUT,
        arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
    ) { entry ->
        WorkoutRoute(sessionId = entry.arguments?.getString("sessionId").orEmpty(), nav = rememberNav(controller, entry))
    }
    composable(Routes.CALENDAR) { CalendarRoute(rememberNav(controller, it)) }
    composable(Routes.PROGRAMS) { ProgramsRoute(rememberNav(controller, it)) }
    composable(
        Routes.PROGRAM,
        arguments = listOf(navArgument("programId") { type = NavType.StringType }),
    ) { entry ->
        val nav = rememberNav(controller, entry)
        val picked by nav.pickedExerciseId.collectAsState()
        ProgramEditRoute(
            programId = entry.arguments?.getString("programId")?.takeUnless { it == Routes.NEW_PROGRAM_ID },
            nav = nav,
            pickedExerciseId = picked,
            onPickedConsumed = nav::consumePickedExercise,
        )
    }
    composable(Routes.EXERCISES) { ExercisePickerRoute(rememberNav(controller, it)) }
    composable(Routes.SETTINGS) { SettingsRoute(rememberNav(controller, it)) }
}

@Composable
private fun rememberNav(controller: NavHostController, entry: NavBackStackEntry): Nav =
    remember(controller, entry) { EntryNav(controller, entry) }

/** Tab switch with the usual bottom-bar behaviour: one copy of each tab, each tab's stack saved and restored. */
private fun NavHostController.openTab(tab: SystemTab) {
    val route = Routes.tabs.getValue(tab)
    // Close non-tab screens (workout, editor, picker) rather than saving them into the tab they were opened from.
    while (Routes.tabOf(currentDestination?.route) == null && previousBackStackEntry != null) {
        if (!popBackStack()) break
    }
    navigate(route) {
        popUpTo(Routes.TODAY) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * [Nav] bound to one back stack entry. Actions from an entry that is no longer on top are ignored, so a double tap
 * cannot open a screen twice or close two.
 */
private class EntryNav(
    private val controller: NavHostController,
    private val entry: NavBackStackEntry,
) : Nav {

    private val onTop: Boolean get() = controller.currentBackStackEntry == entry

    override fun openWorkout(sessionId: String) = go(Routes.workout(sessionId))
    override fun openProgram(programId: String) = go(Routes.program(programId))
    override fun newProgram() = go(Routes.program(Routes.NEW_PROGRAM_ID))
    override fun pickExercise() = go(Routes.EXERCISES)

    override fun returnPickedExercise(exerciseId: String) {
        if (!onTop) return
        controller.previousBackStackEntry?.savedStateHandle?.set(Routes.PICKED_EXERCISE_ID, exerciseId)
        controller.popBackStack()
    }

    override fun openTab(tab: SystemTab) {
        if (onTop) controller.openTab(tab)
    }

    override fun back() {
        if (onTop) controller.navigateUp()
    }

    override val pickedExerciseId: StateFlow<String?> =
        entry.savedStateHandle.getStateFlow(Routes.PICKED_EXERCISE_ID, null)

    override fun consumePickedExercise() {
        entry.savedStateHandle[Routes.PICKED_EXERCISE_ID] = null
    }

    private fun go(route: String) {
        if (onTop) controller.navigate(route)
    }
}
