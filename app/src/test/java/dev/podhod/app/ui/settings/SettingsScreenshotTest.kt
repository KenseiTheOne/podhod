package dev.podhod.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.data.AppUser
import dev.podhod.app.ui.system.SystemBottomBar
import dev.podhod.app.ui.system.SystemTab
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import org.junit.Rule
import org.junit.Test

/** The settings screen at the prototype's 390×844 dp in both themes: `./gradlew recordPaparazziDebug`. */
class SettingsScreenshotTest {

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
    fun settingsDark() = snapshot(ThemeMode.Dark)

    @Test
    fun settingsLight() = snapshot(ThemeMode.Light)

    private fun snapshot(mode: ThemeMode) {
        val state = SettingsState(
            user = AppUser(uid = "u1", displayName = "Тестовый пользователь", email = "test@example.com"),
            pendingWrites = false,
            theme = mode,
            weightStepKg = 2.5,
            export = ExportStatus.Idle,
        )
        paparazzi.snapshot {
            SystemTheme(mode) {
                Column(Modifier.fillMaxSize().systemBackground()) {
                    Box(Modifier.weight(1f)) { SettingsScreen(state, versionName = "0.1.0", actions = SettingsActions()) }
                    SystemBottomBar(selected = SystemTab.Settings, onSelect = {})
                }
            }
        }
    }
}
