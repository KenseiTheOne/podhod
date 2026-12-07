package dev.podhod.app.ui

import dev.podhod.app.ui.system.SystemTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Navigation actions available to a screen. Each destination gets its own instance, bound to its back stack entry,
 * so screens never touch the NavController.
 */
interface Nav {

    /** Opens the workout screen of an existing session (in progress or done). */
    fun openWorkout(sessionId: String)

    /** Opens the program editor for an existing program. */
    fun openProgram(programId: String)

    /** Opens the program editor for a new program. */
    fun newProgram()

    /**
     * Opens the exercise picker. The chosen id comes back to this screen through [pickedExerciseId]
     * (the program editor also gets it as a parameter).
     */
    fun pickExercise()

    /** Called by the exercise picker: hands [exerciseId] to the screen that opened it and closes the picker. */
    fun returnPickedExercise(exerciseId: String)

    /**
     * Switches to a bottom-bar tab, keeping each tab's state. Called from a screen without the bar (workout, editor),
     * it closes that screen first, so the tab it came from does not reopen it later.
     */
    fun openTab(tab: SystemTab)

    /** Closes the current screen. */
    fun back()

    /** The exercise chosen in the picker opened from this screen, until [consumePickedExercise]. */
    val pickedExerciseId: StateFlow<String?>

    fun consumePickedExercise()

    /** Does nothing; for previews and screenshot tests. */
    object Noop : Nav {
        override fun openWorkout(sessionId: String) = Unit
        override fun openProgram(programId: String) = Unit
        override fun newProgram() = Unit
        override fun pickExercise() = Unit
        override fun returnPickedExercise(exerciseId: String) = Unit
        override fun openTab(tab: SystemTab) = Unit
        override fun back() = Unit
        override val pickedExerciseId: StateFlow<String?> = MutableStateFlow<String?>(null).asStateFlow()
        override fun consumePickedExercise() = Unit
    }
}
