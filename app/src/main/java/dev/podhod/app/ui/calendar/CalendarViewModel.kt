package dev.podhod.app.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Format
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How far a session got, which decides its color in the calendar. */
enum class SessionProgress {
    /** Not finished yet: drawn dim. */
    InProgress,

    /** Finished with some sets left undone: drawn amber. */
    Partial,

    /** Finished with every set done. */
    Complete;

    companion object {
        fun of(session: Session): SessionProgress = when {
            session.status != SessionStatus.DONE -> InProgress
            session.allSetsDone -> Complete
            else -> Partial
        }
    }
}

/** A session's letter in a day cell. */
data class DayLetter(val letter: String, val progress: SessionProgress)

data class DayCell(
    val date: LocalDate,
    /** `false` for the leading and trailing days of the neighbouring months (drawn dim). */
    val inMonth: Boolean,
    val isToday: Boolean,
    /**
     * `false` for the days after today: they are drawn dim and cannot be selected, like the months after the current
     * one. A day with a session stays selectable even after today (a session dated ahead by another device or a
     * wrong clock must remain reachable).
     */
    val isSelectable: Boolean,
    val isSelected: Boolean,
    val letters: List<DayLetter>,
)

/** One exercise of a session as shown in the day panel. */
data class ExerciseLine(
    val name: String,
    /** "80×8 · 80×8 · 80×7": the done sets, or all of them when none is marked done. */
    val sets: String,
    val done: Int,
    val total: Int,
) {
    val complete: Boolean get() = total > 0 && done == total
}

data class SessionCard(
    val id: String,
    val letter: String,
    val name: String,
    val date: LocalDate,
    val progress: SessionProgress,
    val exercises: List<ExerciseLine>,
)

data class CalendarState(
    val month: YearMonth,
    val today: LocalDate,
    /** The months after the current one are empty by definition, so paging stops at the current month. */
    val canGoNext: Boolean,
    /** Finished sessions dated in [month]. */
    val doneCount: Int,
    /** Whole weeks, Monday first. */
    val cells: List<DayCell>,
    val selectedDate: LocalDate,
    /** Sessions of [selectedDate], in the order they were started. */
    val selectedSessions: List<SessionCard>,
    /** The session waiting for the delete confirmation. */
    val pendingDelete: SessionCard? = null,
) {
    companion object {

        /**
         * The state for [month] given every session dated in it and its neighbours. [selected] `null` picks the
         * latest day of [month] with a session, else [today] when it is in [month], else the first day.
         */
        fun build(
            month: YearMonth,
            today: LocalDate,
            sessions: List<Session>,
            selected: LocalDate?,
            pendingDelete: SessionCard? = null,
        ): CalendarState {
            val byDay = sessions
                .sortedWith(compareBy<Session>({ it.date }, { it.startedAt }))
                .groupBy { it.date }
            val selectedDate = selected
                ?: byDay.keys.filter { YearMonth.from(it) == month }.maxOrNull()
                ?: today.takeIf { YearMonth.from(it) == month }
                ?: month.atDay(1)
            return CalendarState(
                month = month,
                today = today,
                canGoNext = month < YearMonth.from(today),
                doneCount = sessions.count { YearMonth.from(it.date) == month && it.status == SessionStatus.DONE },
                cells = gridDays(month).map { date ->
                    val letters = byDay[date].orEmpty().map { DayLetter(it.workoutLetter, SessionProgress.of(it)) }
                    DayCell(
                        date = date,
                        inMonth = YearMonth.from(date) == month,
                        isToday = date == today,
                        isSelectable = date <= today || letters.isNotEmpty(),
                        isSelected = date == selectedDate,
                        letters = letters,
                    )
                },
                selectedDate = selectedDate,
                selectedSessions = byDay[selectedDate].orEmpty().map(::card),
                pendingDelete = pendingDelete,
            )
        }

        /** Days shown for [month]: whole Monday-first weeks covering it. December 2026 starts on Mon, Nov 30. */
        fun gridDays(month: YearMonth): List<LocalDate> {
            val first = month.atDay(1)
            val lead = first.dayOfWeek.value - 1
            val count = (lead + month.lengthOfMonth() + 6) / 7 * 7
            return List(count) { first.plusDays((it - lead).toLong()) }
        }

        fun card(session: Session) = SessionCard(
            id = session.id,
            letter = session.workoutLetter,
            name = session.workoutName,
            date = session.date,
            progress = SessionProgress.of(session),
            exercises = session.entries.map { entry ->
                val done = entry.sets.filter { it.done }
                ExerciseLine(
                    name = entry.exerciseName,
                    sets = done.ifEmpty { entry.sets }.joinToString(" · ") { "${Format.kg(it.kg)}×${it.reps}" },
                    done = done.size,
                    total = entry.sets.size,
                )
            },
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val repository: WorkoutRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    /**
     * The month the user asked for and the day tapped in it. [selected] `null` (always so right after paging) selects
     * the default day of the month (see [CalendarState.build]).
     */
    private data class Page(val month: YearMonth, val selected: LocalDate? = null)

    private val today = MutableStateFlow(LocalDate.now(clock))

    private val page = MutableStateFlow(Page(YearMonth.from(today.value)))

    private val pendingDelete = MutableStateFlow<SessionCard?>(null)

    /**
     * The requested month with the sessions of its grid (it reaches into both neighbouring months). Nothing is emitted
     * for a month until its sessions have arrived, so paging never shows an empty grid in between.
     */
    private val monthSessions = page.map { it.month }.distinctUntilChanged().flatMapLatest { m ->
        combine(
            repository.sessionsInMonth(m.minusMonths(1)),
            repository.sessionsInMonth(m),
            repository.sessionsInMonth(m.plusMonths(1)),
        ) { prev, current, next -> m to (prev + current + next) }
    }

    /** Re-reads the date when the screen is shown and right after every midnight while it stays shown; emits nothing. */
    private val midnightTicks = flow<Nothing> {
        while (true) {
            refreshToday()
            val now = ZonedDateTime.now(clock)
            val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            delay(Duration.between(now, midnight).toMillis() + 1)
        }
    }

    val state: StateFlow<CalendarState> = merge(
        combine(monthSessions, page, today, pendingDelete) { (m, sessions), requested, date, delete ->
            // While the requested month is loading, the previous one stays on screen as it was.
            if (requested.month == m) CalendarState.build(m, date, sessions, requested.selected, delete) else null
        }.filterNotNull(),
        midnightTicks,
    ).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CalendarState.build(page.value.month, today.value, emptyList(), null),
    )

    /** Re-reads the current date (the screen comes back after midnight). */
    fun refreshToday() {
        today.value = LocalDate.now(clock)
    }

    fun previousMonth() = showMonth(page.value.month.minusMonths(1))

    fun nextMonth() {
        val next = page.value.month.plusMonths(1)
        if (next <= YearMonth.from(today.value)) showMonth(next)
    }

    /** Back to the current month with its default day selected. */
    fun goToToday() = showMonth(YearMonth.from(today.value))

    private fun showMonth(target: YearMonth) {
        page.value = Page(target)
    }

    /** Selects a day of the grid on screen; days that are not [DayCell.isSelectable] are ignored. */
    fun select(date: LocalDate) {
        val shown = state.value
        // Another month is loading: the grid on screen is not the one the tap would apply to.
        if (shown.month != page.value.month) return
        if (shown.cells.none { it.date == date && it.isSelectable }) return
        page.update { it.copy(selected = date) }
    }

    fun requestDelete(card: SessionCard) {
        pendingDelete.value = card
    }

    fun dismissDelete() {
        pendingDelete.value = null
    }

    fun confirmDelete() {
        val card = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch { repository.deleteSession(card.id) }
    }
}

