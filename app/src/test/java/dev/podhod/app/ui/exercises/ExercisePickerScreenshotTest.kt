package dev.podhod.app.ui.exercises

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.domain.Exercise
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import org.junit.Rule
import org.junit.Test

/** The exercise picker with a search query: `./gradlew recordPaparazziDebug`. */
class ExercisePickerScreenshotTest {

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

    @Test
    fun pickerDark() = snapshot(ThemeMode.Dark)

    @Test
    fun pickerLight() = snapshot(ThemeMode.Light)

    private fun snapshot(mode: ThemeMode) {
        val state = ExercisePickerState(
            loading = false,
            query = "жим",
            exercises = listOf(
                Exercise("1", "Жим гантелей на наклонной"),
                Exercise("2", "Жим лёжа"),
                Exercise("3", "Жим стоя"),
                Exercise("4", "Французский жим"),
            ),
            createName = "жим",
        )
        paparazzi.snapshot {
            SystemTheme(mode) {
                Box(Modifier.fillMaxSize().systemBackground()) {
                    ExercisePickerScreen(state, onQueryChange = {}, onPick = {}, onCreate = {}, onBack = {})
                }
            }
        }
    }
}
