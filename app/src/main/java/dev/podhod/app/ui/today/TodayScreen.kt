package dev.podhod.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.podhod.app.R
import dev.podhod.app.ui.update.UpdateNotice
import dev.podhod.app.update.UpdateState
import dev.podhod.app.ui.system.GlowButton
import dev.podhod.app.ui.system.PanelRadius
import dev.podhod.app.ui.system.SyncPill
import dev.podhod.app.ui.system.SystemAlertHeader
import dev.podhod.app.ui.system.SystemLabel
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.SystemTile
import dev.podhod.app.ui.system.TouchTarget
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.glowing
import dev.podhod.app.ui.system.systemPanel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** What the "Today" screen can ask for. */
data class TodayCallbacks(
    val onPick: (String) -> Unit = {},
    val onPickDate: (LocalDate) -> Unit = {},
    val onStart: () -> Unit = {},
    val onContinue: (String) -> Unit = {},
    val onOpenPrograms: () -> Unit = {},
    val onUpdate: () -> Unit = {},
    val onDismissUpdate: () -> Unit = {},
)

private val ControlShape = RoundedCornerShape(PanelRadius)

/** Tiles fit three in a row; with more workouts the row scrolls sideways and tiles get this width. */
private val ScrollingTileWidth = 108.dp

@Composable
fun TodayScreen(
    state: TodayState,
    callbacks: TodayCallbacks,
    modifier: Modifier = Modifier,
    /** The app updater; its notice shows on top when a newer release is out and not hidden. */
    update: UpdateState? = null,
) {
    var pickingDate by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Header(state)
        if (update != null && update.showNotice) UpdateNotice(update, callbacks.onUpdate, callbacks.onDismissUpdate)
        state.programName?.let { ProgramLine(it) }
        when (val content = state.content) {
            TodayContent.Loading -> Unit
            is TodayContent.NoProgram -> NoProgramWindow(content, callbacks.onOpenPrograms)
            is TodayContent.InProgress -> InProgressWindow(content, state.today) { callbacks.onContinue(content.sessionId) }
            is TodayContent.Choose -> {
                QuestWindow(content, callbacks.onStart)
                OtherQuests(content, callbacks.onPick)
                DateRow(content.date, state.today) { pickingDate = true }
            }
        }
    }
    val choose = state.content as? TodayContent.Choose
    if (pickingDate && choose != null) {
        SystemDatePickerDialog(
            initial = choose.date,
            today = state.today,
            onPick = {
                pickingDate = false
                callbacks.onPickDate(it)
            },
            onDismiss = { pickingDate = false },
        )
    }
}

@Composable
private fun Header(state: TodayState) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(weekdayDate(state.today), style = t.caption, color = c.muted)
            Text(
                text = caps(stringResource(R.string.today_title)),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .semantics { heading() },
                style = t.screenTitle.glowing(),
                color = c.text,
            )
        }
        SyncPill(pending = state.pendingSync)
    }
}

@Composable
private fun ProgramLine(name: String) {
    val c = SystemTheme.colors
    val full = stringResource(R.string.today_program, name)
    val start = full.lastIndexOf(name)
    Text(
        text = buildAnnotatedString {
            append(full.substring(0, start))
            withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.Bold)) { append(name) }
            append(full.substring(start + name.length))
        },
        style = SystemTheme.type.caption,
        color = c.muted,
    )
}

/** "ЗАДАНИЕ ДНЯ" / "ЗАДАНИЕ ВЫБРАНО" window with the goals and the start button. */
@Composable
private fun QuestWindow(content: TodayContent.Choose, onStart: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    val selected = content.selected
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SystemAlertHeader(stringResource(if (content.manual) R.string.today_quest_manual else R.string.today_quest_suggested))
        Column {
            WorkoutTitle(selected.letter, selected.name)
            val last = content.lastDone?.let { shortDate(it) }
            val sub = when {
                content.manual && last != null -> stringResource(R.string.today_sub_manual, last)
                content.manual -> stringResource(R.string.today_sub_manual_first)
                last != null -> stringResource(R.string.today_sub_suggested, last)
                else -> stringResource(R.string.today_sub_suggested_first)
            }
            Text(sub, Modifier.padding(top = 4.dp), style = t.caption, color = c.muted)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SystemLabel(stringResource(R.string.today_goals))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                content.goals.forEach { GoalRow(it) }
            }
        }
        content.nextAfter?.let {
            Text(
                text = stringResource(R.string.today_queue_continues, it.letter, it.name),
                style = t.caption,
                color = c.muted,
            )
        }
        GlowButton(
            text = stringResource(R.string.today_accept),
            onClick = onStart,
            enabled = !content.starting,
        )
    }
}

@Composable
private fun WorkoutTitle(letter: String, name: String) {
    Text(
        text = caps(stringResource(R.string.today_workout_title, letter, name)),
        style = SystemTheme.type.heading,
        color = SystemTheme.colors.text,
    )
}

@Composable
private fun GoalRow(goal: Goal) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .rotate(45f)
                .background(c.accentText),
        )
        Text(goal.name, Modifier.weight(1f), style = t.body, color = c.text)
        Text(
            text = stringResource(R.string.today_goal_plan, goal.sets, goal.reps),
            style = t.body.merge(t.caption.copy(fontSize = 15.sp)),
            color = c.muted,
            maxLines = 1,
        )
        Text(
            text = stringResource(R.string.today_goal_counter, goal.sets),
            modifier = Modifier.width(44.dp),
            style = t.counter.copy(fontWeight = FontWeight.Bold),
            color = c.accentText,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** "ДРУГОЕ ЗАДАНИЕ": a tile per workout, three to a row; more than three scroll sideways. */
@Composable
private fun OtherQuests(content: TodayContent.Choose, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SystemLabel(stringResource(R.string.today_other))
        val inTurn = stringResource(R.string.today_tile_in_turn)
        @Composable
        fun Tile(option: WorkoutOption, modifier: Modifier) {
            SystemTile(
                letter = option.letter,
                label = tileLabel(option.name),
                tag = if (option.id == content.suggestedId) inTurn else null,
                selected = option.id == content.selectedId,
                onClick = { onPick(option.id) },
                modifier = modifier,
            )
        }
        if (content.workouts.size <= 3) {
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                content.workouts.forEach { Tile(it, Modifier.weight(1f)) }
                repeat(3 - content.workouts.size) { Spacer(Modifier.weight(1f)) }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content.workouts.forEach { Tile(it, Modifier.width(ScrollingTileWidth)) }
            }
        }
    }
}

/** A tile shows the first word of the workout name ("Спина и бицепс" → "Спина"), as in the prototype. */
internal fun tileLabel(name: String): String = name.trim().split(Regex("\\s+")).firstOrNull().orEmpty()

@Composable
private fun DateRow(date: LocalDate, today: LocalDate, onChange: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.today_date), style = t.caption, color = c.muted)
            Text(
                text = dateLabel(date, today),
                modifier = Modifier.padding(top = 2.dp),
                style = t.body.copy(fontWeight = FontWeight.Bold),
                color = c.text,
            )
        }
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = TouchTarget)
                .clip(ControlShape)
                .background(c.field)
                .border(1.dp, c.fieldBorder, ControlShape)
                .clickable(role = Role.Button, onClick = onChange)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.today_date_change), style = t.bodyStrong, color = c.text)
        }
    }
}

/** Shown instead of everything else while a session is unfinished. */
@Composable
private fun InProgressWindow(content: TodayContent.InProgress, today: LocalDate, onContinue: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SystemAlertHeader(stringResource(R.string.today_in_progress_title))
        Column {
            WorkoutTitle(content.letter, content.name)
            val time = content.startedAt.toLocalTime().format(TimeFormat)
            val started = if (content.startedAt.toLocalDate() == today) {
                stringResource(R.string.today_in_progress_started, time)
            } else {
                stringResource(R.string.today_in_progress_started_on, RuDates.dayMonth(content.startedAt.toLocalDate()), time)
            }
            val sets = pluralStringResource(R.plurals.today_in_progress_sets, content.totalSets, content.doneSets, content.totalSets)
            Text("$started · $sets", Modifier.padding(top = 4.dp), style = t.caption, color = c.muted)
        }
        GlowButton(stringResource(R.string.today_continue), onClick = onContinue)
    }
}

@Composable
private fun NoProgramWindow(content: TodayContent.NoProgram, onOpenPrograms: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SystemAlertHeader(stringResource(R.string.today_no_program_title))
        Text(
            text = stringResource(if (content.emptyProgram) R.string.today_empty_program else R.string.today_no_program),
            modifier = Modifier.fillMaxWidth(),
            style = t.title,
            color = c.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(if (content.emptyProgram) R.string.today_empty_program_text else R.string.today_no_program_text),
            modifier = Modifier.fillMaxWidth(),
            style = t.body,
            color = c.muted,
            textAlign = TextAlign.Center,
        )
        GlowButton(stringResource(R.string.today_to_programs), onClick = onOpenPrograms)
    }
}

private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm")

/** "Пт, 4 декабря". */
@Composable
private fun weekdayDate(date: LocalDate): String =
    stringResource(R.string.today_date_other, RuDates.weekdayShort(date), RuDates.dayMonth(date))

/** "Сегодня, 4 декабря" / "Вчера, 3 декабря" / "Ср, 2 декабря". */
@Composable
private fun dateLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.today_date_today, RuDates.dayMonth(date))
    today.minusDays(1) -> stringResource(R.string.today_date_yesterday, RuDates.dayMonth(date))
    else -> weekdayDate(date)
}

/** "27 ноя". */
@Composable
private fun shortDate(date: LocalDate): String {
    val months = stringArrayResource(R.array.today_months_short)
    return "${date.dayOfMonth} ${months[date.monthValue - 1]}"
}
