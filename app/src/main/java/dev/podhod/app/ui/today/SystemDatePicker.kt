package dev.podhod.app.ui.today

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.podhod.app.R
import dev.podhod.app.ui.system.PanelRadius
import dev.podhod.app.ui.system.SystemTextButton
import dev.podhod.app.ui.system.SystemTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Material 3 date picker in the "System" colors; days after [today] cannot be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SystemDatePickerDialog(
    initial: LocalDate,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = SystemTheme.colors
    val todayMillis = today.toUtcMillis()
    val selectable = remember(todayMillis) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
            override fun isSelectableYear(year: Int): Boolean = year <= today.year
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toUtcMillis(),
        initialDisplayedMonthMillis = initial.toUtcMillis(),
        yearRange = (today.year - 5)..today.year,
        selectableDates = selectable,
    )
    val shape = RoundedCornerShape(PanelRadius)
    val container = c.panelBottom.compositeOver(c.background)
    val colors = DatePickerDefaults.colors(
        containerColor = container,
        titleContentColor = c.muted,
        headlineContentColor = c.text,
        weekdayContentColor = c.muted,
        subheadContentColor = c.muted,
        navigationContentColor = c.text,
        yearContentColor = c.text,
        disabledYearContentColor = c.muted.copy(alpha = 0.38f),
        currentYearContentColor = c.accentText,
        selectedYearContentColor = c.onAccent,
        selectedYearContainerColor = c.accent,
        dayContentColor = c.text,
        disabledDayContentColor = c.muted.copy(alpha = 0.38f),
        selectedDayContentColor = c.onAccent,
        selectedDayContainerColor = c.accent,
        todayContentColor = c.accentText,
        todayDateBorderColor = c.accentText,
        dividerColor = c.fieldBorder,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            SystemTextButton(
                text = stringResource(R.string.today_date_pick_done),
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis == null) onDismiss() else onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                },
            )
        },
        dismissButton = {
            SystemTextButton(
                text = stringResource(R.string.today_date_pick_cancel),
                onClick = onDismiss,
                color = c.muted,
            )
        },
        modifier = Modifier.border(1.dp, c.panelBorder, shape),
        shape = shape,
        colors = colors,
    ) {
        DatePicker(state = state, colors = colors, showModeToggle = false)
    }
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
