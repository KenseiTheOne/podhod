package dev.podhod.app.ui.workout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.domain.SetEntry
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import org.junit.Rule
import org.junit.Test

/** The workout screen, 390 dp wide and tall enough for all four exercises: `./gradlew recordPaparazziDebug`. */
class WorkoutScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 390 * 3,
            screenHeight = HEIGHT_DP * 3,
            xdpi = 480,
            ydpi = 480,
            density = Density.XXHIGH,
            softButtons = false,
        ),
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

    private fun snapshot(mode: ThemeMode) {
        paparazzi.snapshot {
            SystemTheme(mode) {
                Box(Modifier.fillMaxSize().systemBackground()) {
                    WorkoutScreen(state, WorkoutCallbacks())
                }
            }
        }
    }

    private companion object {
        const val HEIGHT_DP = 1780
    }
}
