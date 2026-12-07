package dev.podhod.app.ui.signin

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

/** The sign-in screen at the prototype's 390×844 dp in both themes: `./gradlew recordPaparazziDebug`. */
class SignInScreenshotTest {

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
    fun signInDark() = snapshot(ThemeMode.Dark)

    @Test
    fun signInLight() = snapshot(ThemeMode.Light)

    @Test
    fun signInErrorDark() = snapshot(ThemeMode.Dark, busy = true, error = "Не удалось войти. Проверь сеть и попробуй ещё раз.")

    private fun snapshot(mode: ThemeMode, busy: Boolean = false, error: String? = null) {
        paparazzi.snapshot {
            SystemTheme(mode) {
                Box(Modifier.fillMaxSize().systemBackground()) {
                    SignInScreen(onSignIn = {}, busy = busy, error = error)
                }
            }
        }
    }
}
