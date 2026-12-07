package dev.podhod.app.ui.today

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Russian date pieces from java.time. */
internal object RuDates {

    private val ru: Locale = Locale.forLanguageTag("ru")
    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", ru)

    /** "4 декабря" (genitive month). */
    fun dayMonth(date: LocalDate): String = date.format(dayMonth)

    /** "Пт". */
    fun weekdayShort(date: LocalDate): String =
        date.dayOfWeek.getDisplayName(TextStyle.SHORT, ru).trimEnd('.').replaceFirstChar { it.titlecase(ru) }
}
