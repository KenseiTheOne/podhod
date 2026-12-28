package dev.podhod.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.podhod.app.R
import dev.podhod.app.ui.system.PanelButton
import dev.podhod.app.ui.system.PanelRadius
import dev.podhod.app.ui.system.SystemAlertHeader
import dev.podhod.app.ui.system.SystemConfirmDialog
import dev.podhod.app.ui.system.SystemIcons
import dev.podhod.app.ui.system.SystemTextButton
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.TouchTarget
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.glowing
import dev.podhod.app.ui.system.systemGlow
import dev.podhod.app.ui.system.systemPanel
import java.time.LocalDate
import kotlin.math.abs

/** User actions of the calendar screen. */
class CalendarActions(
    val onPrevMonth: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
    val onToday: () -> Unit = {},
    val onSelect: (LocalDate) -> Unit = {},
    val onEdit: (SessionCard) -> Unit = {},
    val onDelete: (SessionCard) -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onDismissDelete: () -> Unit = {},
)

private val Shape = RoundedCornerShape(PanelRadius)

/** "ЖУРНАЛ": the month grid with workout letters and the panel of the selected day. */
@Composable
fun CalendarScreen(state: CalendarState, actions: CalendarActions, modifier: Modifier = Modifier, showDialog: Boolean = true) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Header(state.doneCount, showToday = state.canGoNext, onToday = actions.onToday)
        MonthBar(state, actions)
        Column(
            modifier = Modifier.monthSwipe(onPrev = actions.onPrevMonth, onNext = actions.onNextMonth),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WeekdayHeader()
            DayGrid(state, actions.onSelect)
        }
        DayPanel(state, actions)
    }
    val pending = state.pendingDelete
    if (pending != null && showDialog) {
        SystemConfirmDialog(
            title = stringResource(R.string.calendar_confirm_title),
            text = deleteQuestion(pending),
            confirmLabel = stringResource(R.string.calendar_delete),
            dismissLabel = stringResource(R.string.calendar_cancel),
            onConfirm = actions.onConfirmDelete,
            onDismiss = actions.onDismissDelete,
        )
    }
}

/** "Удалить тренировку B от 2 декабря?" */
@Composable
fun deleteQuestion(card: SessionCard): String =
    stringResource(
        R.string.calendar_delete_question,
        card.letter,
        card.date.dayOfMonth,
        stringArrayResource(R.array.calendar_months_genitive)[card.date.monthValue - 1],
    )

/**
 * Pages the month with a horizontal swipe over the grid: right to the previous month, left to the next.
 *
 * Only a drag that leaves touch slop mostly sideways (within about 27° of horizontal) is claimed. Anything steeper is
 * left unconsumed, so a tilted vertical fling that starts on the grid still scrolls the screen, and a tap never leaves
 * touch slop, so it reaches the day cell.
 */
private fun Modifier.monthSwipe(onPrev: () -> Unit, onNext: () -> Unit): Modifier = pointerInput(onPrev, onNext) {
    val threshold = SwipeThreshold.toPx()
    awaitEachGesture {
        // The day cell under the finger has already consumed the down for its own tap.
        val down = awaitFirstDown(requireUnconsumed = false)
        var total = 0f
        val drag = awaitTouchSlopOrCancellation(down.id) { change, over ->
            if (abs(over.x) > 2 * abs(over.y)) {
                change.consume()
                total = over.x
            }
        } ?: return@awaitEachGesture
        val released = horizontalDrag(drag.id) { change ->
            total += change.positionChange().x
            change.consume()
        }
        if (released) {
            when {
                total > threshold -> onPrev()
                total < -threshold -> onNext()
            }
        }
    }
}

private val SwipeThreshold = 56.dp

@Composable
private fun Header(doneCount: Int, showToday: Boolean, onToday: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        HeaderTitle(doneCount, Modifier.weight(1f))
        if (showToday) {
            // The bottom tab is called "Сегодня" too: a screen reader gets what this button does instead.
            val description = stringResource(R.string.calendar_today_description)
            SystemTextButton(
                text = stringResource(R.string.calendar_today),
                onClick = onToday,
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
    }
}

@Composable
private fun HeaderTitle(doneCount: Int, modifier: Modifier) {
    val c = SystemTheme.colors
    Column(modifier) {
        Text(stringResource(R.string.calendar_month_count, doneCount), style = SystemTheme.type.caption, color = c.muted)
        Text(
            text = caps(stringResource(R.string.calendar_title)),
            modifier = Modifier
                .padding(top = 2.dp)
                .semantics { heading() },
            style = SystemTheme.type.screenTitle.glowing(),
            color = c.text,
        )
    }
}

@Composable
private fun MonthBar(state: CalendarState, actions: CalendarActions) {
    val months = stringArrayResource(R.array.calendar_months_nominative)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MonthButton(SystemIcons.Back, stringResource(R.string.calendar_prev_month), enabled = true, actions.onPrevMonth)
        Text(
            text = caps(stringResource(R.string.calendar_month_title, months[state.month.monthValue - 1], state.month.year)),
            // Paging and "Сегодня" change the month without moving focus: announce the new one.
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = SystemTheme.type.title.copy(fontFamily = SystemTheme.type.label.fontFamily, fontWeight = FontWeight.Bold, letterSpacing = 0.12.em),
            color = SystemTheme.colors.text,
            textAlign = TextAlign.Center,
        )
        MonthButton(ForwardIcon, stringResource(R.string.calendar_next_month), enabled = state.canGoNext, actions.onNextMonth)
    }
}

@Composable
private fun MonthButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val c = SystemTheme.colors
    Box(
        modifier = Modifier
            .size(TouchTarget)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(Shape)
            .background(c.field)
            .border(1.dp, c.fieldBorder, Shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = c.accentText)
    }
}

@Composable
private fun WeekdayHeader() {
    val days = stringArrayResource(R.array.calendar_weekdays_short)
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEach { day ->
            Text(
                text = caps(day),
                modifier = Modifier.weight(1f),
                style = SystemTheme.type.columnHeader.copy(letterSpacing = 0.08.em),
                color = SystemTheme.colors.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DayGrid(state: CalendarState, onSelect: (LocalDate) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        state.cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { cell -> DayCellView(cell, Modifier.weight(1f)) { onSelect(cell.date) } }
            }
        }
    }
}

@Composable
private fun DayCellView(cell: DayCell, modifier: Modifier, onClick: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    val months = stringArrayResource(R.array.calendar_months_genitive)
    val month = months[cell.date.monthValue - 1]
    val partial = stringResource(R.string.calendar_letter_partial)
    val description = if (cell.letters.isEmpty()) {
        stringResource(R.string.calendar_day_without_sessions, cell.date.dayOfMonth, month)
    } else {
        val letters = cell.letters.joinToString(", ") {
            // The amber color is all a sighted user gets, so a screen reader has to hear it.
            if (it.progress == SessionProgress.Partial) "${it.letter} $partial" else it.letter
        }
        stringResource(R.string.calendar_day_with_sessions, cell.date.dayOfMonth, month, letters)
    }
    val border = when {
        cell.isSelected -> c.accent
        cell.isToday -> c.accentText
        cell.letters.isNotEmpty() -> c.fieldBorder
        else -> Color.Transparent
    }
    Column(
        modifier = modifier
            // A minimum, not a fixed height: a large font scale grows the cell instead of clipping the letters.
            .heightIn(min = 46.dp)
            .alpha(
                when {
                    !cell.inMonth -> 0.4f
                    // Dimmed less than the neighbouring months, so the edge of the month stays visible.
                    !cell.isSelectable -> 0.6f
                    else -> 1f
                },
            )
            .systemGlow(if (cell.isSelected) c.checkGlow else null)
            .clip(Shape)
            .background(if (cell.letters.isNotEmpty()) c.soft else Color.Transparent)
            .border(1.dp, border, Shape)
            .selectable(selected = cell.isSelected, enabled = cell.isSelectable, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description }
            // Keeps the text off the border once it is taller than the minimum; no effect at the default font scale.
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = cell.date.dayOfMonth.toString(),
            style = t.small.copy(
                fontWeight = if (cell.isToday) FontWeight.ExtraBold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
                lineHeight = 16.sp,
            ),
            color = if (cell.isToday) c.accentText else c.muted,
        )
        Row(Modifier.heightIn(min = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            val letterStyle = t.tileLetter.copy(fontSize = 15.sp, lineHeight = 18.sp)
            // A day without sessions still holds one blank line of the letter style, so all cells are equally tall at
            // any font scale.
            if (cell.letters.isEmpty()) Text(" ", style = letterStyle, maxLines = 1)
            cell.letters.forEach { letter ->
                Text(
                    text = letter.letter,
                    style = when (letter.progress) {
                        SessionProgress.InProgress -> letterStyle
                        SessionProgress.Partial -> letterStyle.glowing(glow = c.warningGlow)
                        SessionProgress.Complete -> letterStyle.glowing()
                    },
                    color = when (letter.progress) {
                        SessionProgress.InProgress -> c.accentText.copy(alpha = 0.4f)
                        SessionProgress.Partial -> c.warning
                        SessionProgress.Complete -> c.accentText
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun DayPanel(state: CalendarState, actions: CalendarActions) {
    val sessions = state.selectedSessions
    if (sessions.isEmpty()) {
        Column(
            Modifier
                .fillMaxWidth()
                .systemPanel()
                .padding(16.dp),
        ) {
            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = caps(dayTitle(state.selectedDate)),
                    style = SystemTheme.type.label.copy(fontSize = 13.sp),
                    color = SystemTheme.colors.muted,
                )
                Text(stringResource(R.string.calendar_day_empty), style = SystemTheme.type.body, color = SystemTheme.colors.muted)
            }
        }
    } else {
        sessions.forEach { SessionPanel(it, actions) }
    }
}

/** "Среда, 2 декабря". */
@Composable
private fun dayTitle(date: LocalDate): String =
    stringResource(
        R.string.calendar_day_title,
        stringArrayResource(R.array.calendar_weekdays_full)[date.dayOfWeek.value - 1],
        date.dayOfMonth,
        stringArrayResource(R.array.calendar_months_genitive)[date.monthValue - 1],
    )

@Composable
private fun SessionPanel(card: SessionCard, actions: CalendarActions) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    val partial = card.progress == SessionProgress.Partial
    val tint = if (partial) c.warning else c.accentText
    Column(
        Modifier
            .fillMaxWidth()
            .systemPanel(active = card.progress != SessionProgress.InProgress)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SystemAlertHeader(
            text = stringResource(
                when (card.progress) {
                    SessionProgress.InProgress -> R.string.calendar_session_in_progress
                    SessionProgress.Partial -> R.string.calendar_session_partial
                    SessionProgress.Complete -> R.string.calendar_session_done
                },
            ),
            warning = partial,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(40.dp)
                    .systemGlow(if (partial) c.warningGlow else c.iconGlow)
                    .border(1.5.dp, tint, Shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(card.letter, style = t.tileLetter.copy(fontSize = 20.sp), color = tint)
            }
            Column(Modifier.weight(1f)) {
                Text(caps(card.name), style = t.headingSmall.copy(fontSize = 17.sp), color = c.text)
                Text(dayTitle(card.date), Modifier.padding(top = 2.dp), style = t.caption, color = c.muted)
            }
        }
        Column {
            card.exercises.forEach { line ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .topBorder(c.fieldBorder)
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(line.name, style = t.bodyStrong, color = c.text)
                        Text(line.sets, Modifier.padding(top = 2.dp), style = t.caption, color = c.muted)
                    }
                    Text(
                        text = "[${line.done}/${line.total}]",
                        style = t.counter.copy(fontSize = 13.sp),
                        // Within a partly done session only the exercises that fell short stand out.
                        color = if (line.complete) c.accentText else tint,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelButton(stringResource(R.string.calendar_edit), { actions.onEdit(card) }, color = c.text, filled = true)
            PanelButton(stringResource(R.string.calendar_delete), { actions.onDelete(card) }, color = c.danger, filled = false)
        }
    }
}

/** 1 dp line along the top edge (CSS `border-top`). */
private fun Modifier.topBorder(color: Color): Modifier = drawBehind {
    drawLine(color, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
}

/** Chevron pointing right, the mirror of [SystemIcons.Back]. */
private val ForwardIcon: ImageVector =
    ImageVector.Builder(name = "Forward", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes("M9 6l6 6-6 6"),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()
