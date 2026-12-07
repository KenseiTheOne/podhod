package dev.podhod.app.ui.programs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.podhod.app.R
import dev.podhod.app.ui.Nav
import dev.podhod.app.ui.common.appViewModel
import dev.podhod.app.ui.system.DashedButton
import dev.podhod.app.ui.system.Exo2
import dev.podhod.app.ui.system.FieldShape
import dev.podhod.app.ui.system.GradientDivider
import dev.podhod.app.ui.system.SystemBadge
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.glowing
import dev.podhod.app.ui.system.systemPanel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ProgramsRoute(nav: Nav) {
    val vm = appViewModel { ProgramsViewModel(it.workoutRepository) }
    val state by vm.state.collectAsStateWithLifecycle()
    ProgramsScreen(
        state = state,
        onOpenProgram = nav::openProgram,
        onNewProgram = nav::newProgram,
        onOpenCatalog = nav::pickExercise,
    )
}

@Composable
fun ProgramsScreen(
    state: ProgramsState,
    onOpenProgram: (String) -> Unit,
    onNewProgram: () -> Unit,
    onOpenCatalog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text(stringResource(R.string.programs_subtitle), style = SystemTheme.type.caption, color = c.muted)
            Text(
                text = caps(stringResource(R.string.programs_title)),
                modifier = Modifier.padding(top = 2.dp).semantics { heading() },
                style = SystemTheme.type.screenTitle.glowing(),
                color = c.text,
            )
        }

        if (!state.loading && state.programs.isEmpty()) {
            Text(stringResource(R.string.programs_empty), style = SystemTheme.type.bodySmall, color = c.muted)
        }
        state.programs.forEach { card ->
            if (card.status == ProgramStatus.Active) {
                ActiveProgramCard(card, state.today) { onOpenProgram(card.id) }
            } else {
                DimProgramCard(card, state.today) { onOpenProgram(card.id) }
            }
        }

        DashedButton(stringResource(R.string.programs_new), onNewProgram)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .clip(FieldShape)
                .background(c.field)
                .border(1.dp, c.fieldBorder, FieldShape)
                .clickable(role = Role.Button, onClick = onOpenCatalog)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.programs_catalog),
                style = SystemTheme.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = c.text,
            )
            Text(
                stringResource(R.string.programs_catalog_count, state.exerciseCount),
                style = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 14.sp),
                color = c.accentText,
            )
        }
    }
}

private val ProgramNameStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 0.06.em)
private val LetterStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
private val NextStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.1.em)

@Composable
private fun ActiveProgramCard(card: ProgramCard, today: LocalDate, onClick: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel(active = true)
            .clip(FieldShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CardHeader(card.name) { SystemBadge(stringResource(R.string.programs_active)) }
        GradientDivider()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (card.workouts.isEmpty()) {
                Text(stringResource(R.string.programs_no_workouts), style = t.bodySmall, color = c.muted)
            }
            card.workouts.forEach { w ->
                val next = w.id == card.nextWorkoutId
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(w.letter, Modifier.width(20.dp), style = LetterStyle.glowing(next), color = c.accentText, maxLines = 1)
                    Text(
                        text = w.name,
                        modifier = Modifier.weight(1f),
                        style = t.bodySmall.copy(fontWeight = if (next) FontWeight.Bold else FontWeight.Normal),
                        color = c.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (next) {
                        Text(stringResource(R.string.programs_next), style = NextStyle, color = c.accentText, maxLines = 1)
                    } else {
                        Text(stringResource(R.string.programs_exercise_count, w.exerciseCount), style = t.bodySmall, color = c.muted, maxLines = 1)
                    }
                }
            }
        }
        val first = card.firstDate
        Text(
            text = if (first == null) {
                stringResource(R.string.programs_stats_none)
            } else {
                stringResource(R.string.programs_stats_since, card.doneCount, formatDay(first, today))
            },
            style = t.caption,
            color = c.muted,
        )
    }
}

@Composable
private fun DimProgramCard(card: ProgramCard, today: LocalDate, onClick: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel(active = false, brackets = false)
            .clip(FieldShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val badge = stringResource(if (card.status == ProgramStatus.Archived) R.string.programs_archived else R.string.programs_reserve)
        CardHeader(card.name) { SystemBadge(badge, active = false) }
        Text(
            text = if (card.workouts.isEmpty()) {
                stringResource(R.string.programs_no_workouts)
            } else {
                card.workouts.joinToString(" · ") { "${it.letter} — ${it.name}" }
            },
            style = t.bodySmall,
            color = c.muted,
        )
        val last = card.lastDate
        Text(
            text = if (last == null) {
                stringResource(R.string.programs_sessions_none)
            } else {
                pluralStringResource(R.plurals.programs_sessions_last, card.doneCount, card.doneCount, formatDay(last, today))
            },
            style = t.caption,
            color = c.muted,
        )
    }
}

@Composable
private fun CardHeader(name: String, badge: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = caps(name.ifBlank { stringResource(R.string.programs_untitled) }),
            modifier = Modifier.weight(1f),
            style = ProgramNameStyle,
            color = SystemTheme.colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(0.dp))
        badge()
    }
}

private val Russian: Locale = Locale.forLanguageTag("ru")
private val DayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Russian)
private val DayMonthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Russian)

/** "2 ноября"; with the year when it is not the current one: "2 ноября 2025". */
internal fun formatDay(date: LocalDate, today: LocalDate): String =
    (if (date.year == today.year) DayMonth else DayMonthYear).format(date)
