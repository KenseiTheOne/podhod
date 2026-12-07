package dev.podhod.app.ui.program

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import org.junit.Rule
import org.junit.Test

/** The program editor with workout A open, at the prototype's 390×1000 dp: `./gradlew recordPaparazziDebug`. */
class ProgramEditScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 390 * 3,
            screenHeight = 1000 * 3,
            xdpi = 480,
            ydpi = 480,
            density = Density.XXHIGH,
            softButtons = false,
        ),
        theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false,
        useDeviceResolution = true,
    )

    private fun workout(id: String, letter: String, name: String, vararg items: Triple<String, Int, Int>) =
        WorkoutDraft(id, letter, name, items.mapIndexed { i, (n, s, r) -> PlanItem("$id$i", n, s, r) })

    private val state = ProgramEditState(
        loading = false,
        name = "Сплит A/B/C",
        workouts = listOf(
            workout(
                "a", "A", "Грудь и трицепс",
                Triple("Жим лёжа", 3, 8), Triple("Жим гантелей накл.", 3, 10),
                Triple("Брусья", 3, 10), Triple("Французский жим", 3, 12),
            ),
            workout(
                "b", "B", "Спина и бицепс",
                Triple("Становая тяга", 3, 5), Triple("Подтягивания", 3, 8),
                Triple("Тяга в наклоне", 3, 8), Triple("Бицепс со штангой", 3, 10),
            ),
            workout(
                "c", "C", "Ноги и плечи",
                Triple("Приседания", 3, 8), Triple("Румынская тяга", 3, 10),
                Triple("Жим стоя", 3, 8), Triple("Махи гантелями", 3, 15),
            ),
        ),
        expandedId = "a",
        isActive = true,
    )

    @Test
    fun programEditDark() = snapshot(ThemeMode.Dark)

    @Test
    fun programEditLight() = snapshot(ThemeMode.Light)

    private fun snapshot(mode: ThemeMode) {
        paparazzi.snapshot {
            SystemTheme(mode) {
                Box(Modifier.fillMaxSize().systemBackground()) {
                    ProgramEditScreen(state, ProgramEditActions.Noop)
                }
            }
        }
    }
}
