package dev.podhod.app.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.podhod.app.ui.system.GlowButton
import dev.podhod.app.ui.system.SetRow
import dev.podhod.app.ui.system.SetTableHeader
import dev.podhod.app.ui.system.SyncPill
import dev.podhod.app.ui.system.SystemAlertHeader
import dev.podhod.app.ui.system.SystemBadge
import dev.podhod.app.ui.system.SystemBottomBar
import dev.podhod.app.ui.system.SystemLabel
import dev.podhod.app.ui.system.SystemSegmented
import dev.podhod.app.ui.system.SystemTab
import dev.podhod.app.ui.system.SystemTextButton
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.SystemTile
import dev.podhod.app.ui.system.SystemToast
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.glowing
import dev.podhod.app.ui.system.systemBackground
import dev.podhod.app.ui.system.systemPanel

/**
 * Debug gallery of the "System" components on mock data. The switch at the top flips Dark/Light.
 * Debug builds only: the "kit" route of the nav host (no UI entry; `navigate("kit")`).
 */
@Composable
fun KitScreen(initialMode: ThemeMode = ThemeMode.Dark) {
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    SystemTheme(mode) {
        Column(Modifier.fillMaxSize().systemBackground()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SystemLabel("Kit · тема")
                SystemSegmented(
                    options = listOf("Тёмная", "Светлая"),
                    selectedIndex = if (mode == ThemeMode.Light) 1 else 0,
                    onSelect = { mode = if (it == 1) ThemeMode.Light else ThemeMode.Dark },
                )
                ScreenHeader()
                QuestOfTheDay()
                OtherQuestPicker()
                ExerciseWindow()
                InactiveWindow()
                BadgesAndPills()
                SystemToast(title = "[ Система ]", text = "Становая тяга: цель выполнена 3/3")
            }
            var tab by remember { mutableStateOf(SystemTab.Today) }
            SystemBottomBar(selected = tab, onSelect = { tab = it })
        }
    }
}

@Composable
private fun ScreenHeader() {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Column {
            Text("Пт, 4 декабря", style = t.caption, color = c.muted)
            Text(caps("Сегодня"), Modifier.padding(top = 2.dp), style = t.screenTitle.glowing(), color = c.text)
        }
        SyncPill(pending = false)
    }
}

private val Goals = listOf(
    "Становая тяга" to "3 × 5",
    "Подтягивания" to "3 × 8",
    "Тяга в наклоне" to "3 × 8",
    "Бицепс со штангой" to "3 × 10",
)

@Composable
private fun QuestOfTheDay() {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SystemAlertHeader("Задание дня")
        Column {
            Text(caps("B · Спина и бицепс"), style = t.heading, color = c.text)
            Text("По очереди · прошлое выполнение 27 ноя", Modifier.padding(top = 4.dp), style = t.caption, color = c.muted)
        }
        // The goal rows sit 6 dp under their label, as in the prototype (gap 12, margin-top -6).
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SystemLabel("Цели")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Goals.forEach { (name, plan) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(6.dp).rotate(45f).background(c.accentText))
                        Text(name, Modifier.weight(1f), style = t.body, color = c.text)
                        Text(plan, style = t.body.copy(fontFeatureSettings = "tnum"), color = c.muted, maxLines = 1)
                        Text(
                            "[0/3]",
                            Modifier.width(44.dp),
                            style = t.body.copy(fontFamily = t.counter.fontFamily, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = c.accentText,
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
        }
        GlowButton("Принять задание", onClick = {})
    }
}

@Composable
private fun OtherQuestPicker() {
    var picked by rememberSaveable { mutableStateOf("B") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SystemLabel("Другое задание")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("A" to "Грудь", "B" to "Спина", "C" to "Ноги").forEach { (letter, label) ->
                SystemTile(
                    letter = letter,
                    label = label,
                    tag = if (letter == "B") "по очереди" else null,
                    selected = picked == letter,
                    onClick = { picked = letter },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Immutable
private data class MockSet(val kg: Double, val reps: Int, val done: Boolean)

private fun formatKg(kg: Double): String =
    if (kg % 1.0 == 0.0) kg.toLong().toString() else kg.toString().replace('.', ',')

@Composable
private fun ExerciseWindow() {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    val sets = remember {
        mutableStateListOf(MockSet(100.0, 5, true), MockSet(100.0, 5, true), MockSet(100.0, 5, false))
    }
    val doneCount = sets.count { it.done }
    val complete = doneCount == sets.size
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel(active = complete)
            .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Становая тяга", style = t.title, color = c.text)
                Text("Прошлый раз: 100×5 · 100×5 · 100×5", Modifier.padding(top = 3.dp), style = t.caption, color = c.muted)
            }
            Text("[$doneCount/${sets.size}]", style = t.counter.glowing(complete), color = c.accentText)
        }
        SetTableHeader()
        sets.forEachIndexed { i, s ->
            SetRow(
                number = i + 1,
                kg = formatKg(s.kg),
                reps = s.reps.toString(),
                done = s.done,
                onToggle = { sets[i] = s.copy(done = !s.done) },
                onKgMinus = { sets[i] = s.copy(kg = (s.kg - 2.5).coerceAtLeast(0.0)) },
                onKgPlus = { sets[i] = s.copy(kg = s.kg + 2.5) },
                onRepsMinus = { sets[i] = s.copy(reps = (s.reps - 1).coerceAtLeast(0)) },
                onRepsPlus = { sets[i] = s.copy(reps = s.reps + 1) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SystemTextButton("+ Подход", onClick = { sets.add(sets.last().copy(done = false)) }, modifier = Modifier.weight(1f))
            SystemTextButton(
                "− Убрать последний",
                onClick = { if (sets.size > 1) sets.removeAt(sets.lastIndex) },
                modifier = Modifier.weight(1f),
                color = c.muted,
                capsStyle = false,
            )
        }
    }
}

@Composable
private fun InactiveWindow() {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel(active = false)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Фулбоди", style = t.title, color = c.text)
            Text("Неактивное окно · 2 задания", Modifier.padding(top = 3.dp), style = t.caption, color = c.muted)
        }
        SystemBadge("В РЕЗЕРВЕ", active = false)
    }
}

@Composable
private fun BadgesAndPills() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SystemLabel("Метки")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SystemBadge("[ АКТИВНА ]")
            SyncPill(pending = false)
            SyncPill(pending = true)
        }
    }
}
