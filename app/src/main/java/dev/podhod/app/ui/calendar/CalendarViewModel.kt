package dev.podhod.app.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Format
import dev.podhod.app.domain.Session
import dev.podhod.app.domain.SessionStatus
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A session's letter in a day cell; an unfinished session's letter is drawn dim. */
data class DayLetter(val letter: String, val done: Boolean)

data class DayCell(
    val date: LocalDate,
    /** `false` for the leading and trailing days of the neighbouring months (drawn dim). */
    val inMonth: Boolean,
    val isToday: Boolean,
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
)

data class SessionCard(
    val id: String,
    val letter: String,
    val name: String,
    val date: LocalDate,
    val done: Boolean,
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
                    DayCell(
                        date = date,
                        inMonth = YearMonth.from(date) == month,
                        isToday = date == today,
                        isSelected = date == selectedDate,
                        letters = byDay[date].orEmpty().map { DayLetter(it.workoutLetter, it.status == SessionStatus.DONE) },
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
            done = session.status == SessionStatus.DONE,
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
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val month = MutableStateFlow(YearMonth.from(today()))

    /** `null` until the user taps a day: then the default day of the month is selected (see [CalendarState.build]). */
    private val selected = MutableStateFlow<LocalDate?>(null)

    private val pendingDelete = MutableStateFlow<SessionCard?>(null)

    /** The shown month with the sessions of the visible grid (it reaches into both neighbouring months). */
    private val monthSessions = month.flatMapLatest { m ->
        combine(
            repository.sessionsInMonth(m.minusMonths(1)),
            repository.sessionsInMonth(m),
            repository.sessionsInMonth(m.plusMonths(1)),
        ) { prev, current, next -> m to (prev + current + next) }
            .onStart { emit(m to emptyList()) }
    }

    val state: StateFlow<CalendarState> =
        combine(monthSessions, selected, pendingDelete) { (m, sessions), day, delete ->
            CalendarState.build(m, today(), sessions, day, delete)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            CalendarState.build(month.value, today(), emptyList(), null),
        )

    fun previousMonth() = showMonth(month.value.minusMonths(1))

    fun nextMonth() {
        val next = month.value.plusMonths(1)
        if (next <= YearMonth.from(today())) showMonth(next)
    }

    private fun showMonth(target: YearMonth) {
        selected.value = null
        month.value = target
    }

    fun select(date: LocalDate) {
        selected.value = date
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

