package dev.podhod.app.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.podhod.app.data.WorkoutRepository
import dev.podhod.app.domain.Exercise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExercisePickerState(
    val loading: Boolean = true,
    val query: String = "",
    /** Non-archived exercises matching [query], sorted by name. */
    val exercises: List<Exercise> = emptyList(),
    /** The catalog has no non-archived exercise at all. */
    val catalogEmpty: Boolean = false,
    /** Trimmed query to offer as a new exercise; `null` when blank or an exercise with this name exists. */
    val createName: String? = null,
)

class ExercisePickerViewModel(private val repository: WorkoutRepository) : ViewModel() {

    private val query = MutableStateFlow("")
    private var creating = false

    val state: StateFlow<ExercisePickerState> =
        combine(query, repository.exercises()) { q, all ->
            val active = all.filterNot { it.archived }.sortedBy { it.name.lowercase() }
            val needle = q.trim()
            ExercisePickerState(
                loading = false,
                query = q,
                exercises = if (needle.isEmpty()) active else active.filter { it.name.contains(needle, ignoreCase = true) },
                catalogEmpty = active.isEmpty(),
                createName = needle.takeIf { n -> n.isNotEmpty() && active.none { it.name.trim().equals(n, ignoreCase = true) } },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ExercisePickerState())

    fun setQuery(value: String) {
        query.value = value
    }

    /** Creates the exercise named by the query and hands its id to [onCreated]. A second tap meanwhile is ignored. */
    fun create(onCreated: (String) -> Unit) {
        val name = state.value.createName ?: return
        if (creating) return
        creating = true
        viewModelScope.launch {
            try {
                onCreated(repository.createExercise(name).id)
            } finally {
                creating = false
            }
        }
    }
}
