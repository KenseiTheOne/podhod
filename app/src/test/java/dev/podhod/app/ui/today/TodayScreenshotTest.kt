package dev.podhod.app.ui.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import dev.podhod.app.update.AvailableUpdate
import dev.podhod.app.update.UpdateState
import dev.podhod.app.update.UpdateStatus
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test

/** The "Today" screen at the prototype's 390×844 dp (without the bottom bar): `./gradlew recordPaparazziDebug`. */
class TodayScreenshotTest {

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

    private val workouts = listOf(
        WorkoutOption("a", "A", "Грудь и трицепс"),
        WorkoutOption("b", "B", "Спина и бицепс"),
        WorkoutOption("c", "C", "Ноги и плечи"),
    )

    private val suggested = TodayContent.Choose(
        programId = "p",
        workouts = workouts,
        suggestedId = "b",
        selectedId = "b",
        lastDone = LocalDate.of(2026, 11, 27),
        goals = listOf(
            Goal("Становая тяга", 3, 5),
            Goal("Подтягивания", 3, 8),
            Goal("Тяга в наклоне", 3, 8),
            Goal("Бицепс со штангой", 3, 10),
        ),
        nextAfter = null,
        date = today,
    )

    private val manual = suggested.copy(
        selectedId = "c",
        lastDone = LocalDate.of(2026, 11, 30),
        goals = listOf(
            Goal("Приседания", 3, 8),
            Goal("Румынская тяга", 3, 10),
            Goal("Жим стоя", 3, 8),
            Goal("Махи гантелями", 3, 15),
        ),
        nextAfter = workouts[0],
        date = today.minusDays(1),
    )

    private val inProgress = TodayContent.InProgress(
        sessionId = "s",
        letter = "B",
        name = "Спина и бицепс",
        startedAt = LocalDateTime.of(2026, 12, 4, 18, 40),
        doneSets = 5,
        totalSets = 12,
    )

    private val update = UpdateState(
        enabled = true,
        currentVersion = "0.1.0",
        available = AvailableUpdate(
            versionName = "0.2.0",
            versionCode = 57,
            downloadUrl = "https://example.com/podhod-0.2.0-57.apk",
            size = 7_340_032,
            notes = "• Ручной ввод веса с клавиатуры\n• Удаление лишнего подхода\n• Обновление приложения из GitHub",
        ),
    )

    @Test
    fun todayDark() = snapshot(ThemeMode.Dark, suggested)

    @Test
    fun todayUpdateDark() = snapshot(ThemeMode.Dark, suggested, update = update)

    @Test
    fun todayUpdateLight() = snapshot(ThemeMode.Light, suggested, update = update)

    @Test
    fun todayUpdateDownloadingDark() =
        snapshot(ThemeMode.Dark, suggested, update = update.copy(status = UpdateStatus.Downloading(42)))

    @Test
    fun todayLight() = snapshot(ThemeMode.Light, suggested)

    @Test
    fun todayManualDark() = snapshot(ThemeMode.Dark, manual)

    @Test
    fun todayProgressDark() = snapshot(ThemeMode.Dark, inProgress)

    @Test
    fun todayNoProgramDark() = snapshot(ThemeMode.Dark, TodayContent.NoProgram(), programName = null)

    private fun snapshot(
        mode: ThemeMode,
        content: TodayContent,
        programName: String? = "Сплит A/B/C",
        update: UpdateState? = null,
    ) {
        paparazzi.snapshot {
            SystemTheme(mode) {
                Box(Modifier.fillMaxSize().systemBackground()) {
                    TodayScreen(
                        state = TodayState(today = today, programName = programName, content = content),
                        callbacks = TodayCallbacks(),
                        update = update,
                    )
                }
            }
        }
    }
}
