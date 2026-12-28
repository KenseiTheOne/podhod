package dev.podhod.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.domain.SetEntry
import dev.podhod.app.ui.system.ConfirmPanel
import dev.podhod.app.ui.system.NoticePanel
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import org.junit.Rule
import org.junit.Test

/** The workout screen, 390 dp wide and tall enough for all four exercises: `./gradlew recordPaparazziDebug`. */
class WorkoutScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DEVICE,
        theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false,
        useDeviceResolution = true,
    )

    /** The prototype's state: 5 of 12 sets done, pull-ups just completed. */
    private val state = WorkoutState(
        loading = false,
        letter = "B",
        name = "Спина и бицепс",
        exercises = listOf(
            ExerciseUi(
                "deadlift", "Становая тяга", "100×5 · 100×5 · 100×5",
                listOf(SetEntry(100.0, 5, true), SetEntry(100.0, 5, true), SetEntry(100.0, 5)),
            ),
            ExerciseUi(
                "pullups", "Подтягивания (доп. вес)", "5×8 · 5×8 · 5×6",
                listOf(SetEntry(5.0, 8, true), SetEntry(5.0, 8, true), SetEntry(5.0, 6, true)),
            ),
            ExerciseUi(
                "row", "Тяга штанги в наклоне", "60×8 · 60×8 · 60×8",
                listOf(SetEntry(60.0, 8), SetEntry(60.0, 8), SetEntry(60.0, 8)),
            ),
            ExerciseUi(
                "curl", "Подъём штанги на бицепс", null,
                listOf(SetEntry(32.5, 10), SetEntry(32.5, 10), SetEntry(32.5, 9)),
            ),
        ),
        toast = WorkoutToast("Подтягивания (доп. вес)", 3),
    )

    @Test
    fun workoutDark() = snapshot(ThemeMode.Dark)

    @Test
    fun workoutLight() = snapshot(ThemeMode.Light)

    /** "Удалить подход 3?" over the screen, for an ordinary set. */
    @Test
    fun workoutDeleteSetDark() = snapshot(ThemeMode.Dark) {
        ConfirmOverlay("Подтверждение", deleteSetQuestion(state.exercises[0], 2), "Удалить", "Отмена")
    }

    /** The same question for the only set of an exercise: it says the exercise leaves the session. */
    @Test
    fun workoutDeleteLastSetLight() = snapshot(ThemeMode.Light) {
        val exercise = ExerciseUi("curl", "Подъём штанги на бицепс", null, listOf(SetEntry(32.5, 10)))
        ConfirmOverlay("Подтверждение", deleteSetQuestion(exercise, 0), "Удалить", "Отмена")
    }

    /** "Завершить задание?" with sets left: not all conditions met, then the done and total set counts. */
    @Test
    fun workoutFinishConfirmDark() = snapshot(ThemeMode.Dark) {
        ConfirmOverlay("Завершить задание?", finishQuestion(state), "Завершить", "Отмена", destructive = false)
    }

    /** One exercise half done: grips on the panel and every set, the finish button grey. */
    @Test
    fun workoutFinishGreyDark() = short(ThemeMode.Dark, oneExercise)

    /** Every set done: the finish button in accent with its glow at the pulse's brightest. */
    @Test
    fun workoutFinishReadyDark() = short(ThemeMode.Dark, allDone)

    @Test
    fun workoutFinishReadyLight() = short(ThemeMode.Light, allDone)

    /** The window after finishing with every set done. */
    @Test
    fun workoutSuccessDark() = short(ThemeMode.Dark, allDone) {
        Overlay {
            NoticePanel(
                title = "Задание выполнено",
                text = "Вы успешно справились с заданием",
                buttonLabel = "ОК",
                onDismiss = {},
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }

    /** The widest numbers a set takes: two- and three-digit reps next to a five-digit weight. */
    @Test
    fun workoutWideNumbersLight() = snapshot(
        ThemeMode.Light,
        state.copy(
            exercises = state.exercises.mapIndexed { i, ex ->
                if (i != 0) ex else ex.copy(sets = listOf(SetEntry(999.99, 999, true), SetEntry(250.5, 100), SetEntry(0.0, 12), SetEntry(100.0, 0)))
            },
            toast = null,
        ),
    )

    private val oneExercise = state.copy(exercises = state.exercises.take(1), toast = null)

    private val allDone = oneExercise.copy(
        exercises = oneExercise.exercises.map { ex -> ex.copy(sets = ex.sets.map { it.copy(done = true) }) },
    )

    /** Paparazzi does not draw dialog windows: the scrim and the window are drawn in place. */
    @Composable
    private fun Overlay(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim), contentAlignment = Alignment.Center) {
            content()
        }
    }

    @Composable
    private fun ConfirmOverlay(title: String, text: String, confirmLabel: String, dismissLabel: String, destructive: Boolean = true) {
        Overlay {
            ConfirmPanel(
                title = title,
                text = text,
                confirmLabel = confirmLabel,
                dismissLabel = dismissLabel,
                onConfirm = {},
                onDismiss = {},
                modifier = Modifier.padding(horizontal = 24.dp),
                destructive = destructive,
            )
        }
    }

    private fun snapshot(mode: ThemeMode, state: WorkoutState = this.state, overlay: (@Composable () -> Unit)? = null) {
        paparazzi.snapshot {
            SystemTheme(mode) {
                Box(Modifier.fillMaxSize().systemBackground()) {
                    // Animations held still: the finish button's pulse would make the frame depend on timing.
                    WorkoutScreen(state, WorkoutCallbacks(), animations = false)
                    overlay?.invoke()
                }
            }
        }
    }

    /** A phone-height screen, for states with one exercise. */
    private fun short(mode: ThemeMode, state: WorkoutState, overlay: (@Composable () -> Unit)? = null) {
        paparazzi.unsafeUpdateConfig(deviceConfig = deviceConfigFor(SHORT_HEIGHT_DP))
        snapshot(mode, state, overlay)
    }

    private fun deviceConfigFor(heightDp: Int) = DEVICE.copy(screenHeight = heightDp * 3)

    private companion object {
        const val HEIGHT_DP = 1780
        const val SHORT_HEIGHT_DP = 760
        val DEVICE = DeviceConfig.PIXEL_5.copy(
            screenWidth = 390 * 3,
            screenHeight = HEIGHT_DP * 3,
            xdpi = 480,
            ydpi = 480,
            density = Density.XXHIGH,
            softButtons = false,
        )
    }
}
