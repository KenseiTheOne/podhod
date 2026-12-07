package dev.podhod.app.ui.kit

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.ui.system.ThemeMode
import org.junit.Rule
import org.junit.Test

/** Records the component gallery in both themes: `./gradlew recordPaparazziDebug`. */
class KitScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        // Pixel 5-like phone at 3x, 390 dp wide and tall enough for the whole gallery.
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 390 * 3,
            screenHeight = 1360 * 3,
            xdpi = 480,
            ydpi = 480,
            density = Density.XXHIGH,
            softButtons = false,
        ),
        theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false,
        // Keep full device pixels; by default Paparazzi shrinks snapshots to 1000 px.
        useDeviceResolution = true,
    )

    @Test
    fun kitDark() {
        paparazzi.snapshot { KitScreen(initialMode = ThemeMode.Dark) }
    }

    @Test
    fun kitLight() {
        paparazzi.snapshot { KitScreen(initialMode = ThemeMode.Light) }
    }
}
