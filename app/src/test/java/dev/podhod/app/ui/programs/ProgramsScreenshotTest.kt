package dev.podhod.app.ui.programs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.ui.system.SystemBottomBar
import dev.podhod.app.ui.system.SystemTab
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

/** The programs list at the prototype's 390×844 dp in both themes: `./gradlew recordPaparazziDebug`. */
class ProgramsScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 390 * 3,
            screenHeight = 844 * 3,
            xdpi = 480,
            ydpi = 480,
            density = Density.XXHIGH,
            softButtons = false,
        ),
        theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false,
        useDeviceResolution = true,
    )

    private val today = LocalDate.of(2026, 12, 4)

    private val state = ProgramsState(
        loading = false,
        programs = listOf(
            ProgramCard(
                id = "split",
                name = "Сплит A/B/C",
                status = ProgramStatus.Active,
                workouts = listOf(
                    WorkoutLine("a", "A", "Грудь и трицепс", 4),
                    WorkoutLine("b", "B", "Спина и бицепс", 4),
                    WorkoutLine("c", "C", "Ноги и плечи", 4),
                ),
                nextWorkoutId = "b",
                doneCount = 14,
                firstDate = LocalDate.of(2026, 11, 2),
                lastDate = LocalDate.of(2026, 12, 2),
            ),
            ProgramCard(
                id = "full",
                name = "Фулбади 2×",
                status = ProgramStatus.Reserve,
                workouts = listOf(
                    WorkoutLine("x", "A", "Всё тело, тяжёлый", 5),
                    WorkoutLine("y", "B", "Всё тело, лёгкий", 5),
                ),
                nextWorkoutId = null,
                doneCount = 22,
                firstDate = LocalDate.of(2026, 8, 1),
                lastDate = LocalDate.of(2026, 10, 28),
            ),
        ),
        exerciseCount = 18,
        today = today,
    )

    @Test
    fun programsDark() = snapshot(ThemeMode.Dark)

    @Test
    fun programsLight() = snapshot(ThemeMode.Light)

    private fun snapshot(mode: ThemeMode) {
        paparazzi.snapshot {
            SystemTheme(mode) {
                Column(Modifier.fillMaxSize().systemBackground()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        ProgramsScreen(state, onOpenProgram = {}, onNewProgram = {}, onOpenCatalog = {})
                    }
                    SystemBottomBar(selected = SystemTab.Programs, onSelect = {})
                }
            }
        }
    }
}
