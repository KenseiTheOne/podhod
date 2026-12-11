package dev.podhod.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.data.AppUser
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import dev.podhod.app.update.AvailableUpdate
import dev.podhod.app.update.UpdateError
import dev.podhod.app.update.UpdateState
import dev.podhod.app.update.UpdateStatus
import org.junit.Rule
import org.junit.Test

/**
 * The settings screen with its "Обновления" panel, on a screen tall enough to show the whole column (390×1180 dp):
 * `./gradlew recordPaparazziDebug`.
 */
class SettingsUpdatesScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 390 * 3,
            screenHeight = 1180 * 3,
            xdpi = 480,
            ydpi = 480,
            density = Density.XXHIGH,
            softButtons = false,
        ),
        theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false,
        useDeviceResolution = true,
    )

    private val available = UpdateState(
        enabled = true,
        currentVersion = "0.1.0",
        available = AvailableUpdate(
            versionName = "0.2.0",
            versionCode = 57,
            downloadUrl = "https://example.com/podhod-0.2.0-57.apk",
            size = 7_340_032,
            notes = "Что нового\n• Ручной ввод веса с клавиатуры\n• Удаление лишнего подхода\n• Обновление приложения из GitHub",
        ),
    )

    @Test
    fun settingsUpdatesDark() = snapshot(ThemeMode.Dark, available)

    @Test
    fun settingsUpdatesLight() = snapshot(ThemeMode.Light, available)

    @Test
    fun settingsUpdatesErrorDark() =
        snapshot(ThemeMode.Dark, available.copy(status = UpdateStatus.Failed(UpdateError.Signature)))

    @Test
    fun settingsUpdatesDebugLight() = snapshot(ThemeMode.Light, UpdateState(enabled = false, currentVersion = "0.1.0-3-gabc1234-dirty"))

    private fun snapshot(mode: ThemeMode, updates: UpdateState) {
        val state = SettingsState(
            user = AppUser(uid = "u1", displayName = "Тестовый пользователь", email = "test@example.com"),
            theme = mode,
        )
        paparazzi.snapshot {
            SystemTheme(mode) {
                Box(Modifier.fillMaxSize().systemBackground()) {
                    SettingsScreen(state, versionName = updates.currentVersion, actions = SettingsActions(), updates = updates)
                }
            }
        }
    }
}
