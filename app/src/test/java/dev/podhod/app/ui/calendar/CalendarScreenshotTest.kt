package dev.podhod.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.ui.system.ConfirmPanel
import dev.podhod.app.ui.system.SystemBottomBar
import dev.podhod.app.ui.system.SystemTab
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.systemBackground
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

/**
 * The calendar on the seed data at the prototype's 390×1020 dp (the screen scrolls on a phone), December 2026 with
 * the latest session day selected: `./gradlew recordPaparazziDebug`.
 */
class CalendarScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 390 * 3,
            screenHeight = 1020 * 3,
            xdpi = 480,
            ydpi = 480,
            density = Density.XXHIGH,
            softButtons = false,
        ),
        theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false,
        useDeviceResolution = true,
    )

    private val zone = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 12, 4)

    private fun seedState(): CalendarState = runBlocking {
        val clock = Clock.fixed(today.atTime(12, 0).atZone(zone).toInstant(), zone)
        val repo = InMemoryWorkoutRepository.seeded(clock)
        val month = YearMonth.from(today)
        val sessions = listOf(month.minusMonths(1), month, month.plusMonths(1)).flatMap { repo.sessionsInMonth(it).first() }
        CalendarState.build(month, today, sessions, selected = null)
    }

    @Test
    fun calendarDark() = snapshot(ThemeMode.Dark)

    @Test
    fun calendarLight() = snapshot(ThemeMode.Light)

    @Test
    fun calendarDeleteDark() = snapshot(ThemeMode.Dark, deleteDialog = true)

    private fun snapshot(mode: ThemeMode, deleteDialog: Boolean = false) {
        val state = seedState()
        paparazzi.snapshot {
            SystemTheme(mode) {
                Box(Modifier.fillMaxSize().systemBackground()) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) { CalendarScreen(state, CalendarActions(), showDialog = false) }
                        SystemBottomBar(selected = SystemTab.Calendar, onSelect = {})
                    }
                    if (deleteDialog) {
                        // Paparazzi does not draw dialog windows: the scrim and the window are drawn in place.
                        Box(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim),
                            contentAlignment = Alignment.Center,
                        ) {
                            val card = state.selectedSessions.single()
                            ConfirmPanel(
                                title = "Подтверждение",
                                text = deleteQuestion(card),
                                confirmLabel = "Удалить",
                                dismissLabel = "Отмена",
                                onConfirm = {},
                                onDismiss = {},
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
