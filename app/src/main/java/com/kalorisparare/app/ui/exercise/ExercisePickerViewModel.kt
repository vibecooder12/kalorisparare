package com.kalorisparare.app.ui.exercise

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val QUERY = "query"

/**
 * @property query what is typed in the search field.
 * @property loaded false until the weight and the lately used activities have been read. The list waits for
 *   them, so that it does not show figures for one weight first and for another right after.
 * @property weightKg the weight the user logged last, or null if they have logged none.
 * @property recent the entry made last of each activity the user has logged lately, the newest first.
 */
data class ExercisePickerState(
    val query: String = "",
    val loaded: Boolean = false,
    val weightKg: Double? = null,
    val recent: List<ExerciseEntry> = emptyList(),
)

/** The list of activities to choose from. The search text survives rotation and Android putting the app away. */
class ExercisePickerViewModel(private val saved: SavedStateHandle, repository: Repository) : ViewModel() {
    private val _state = MutableStateFlow(ExercisePickerState(query = saved[QUERY] ?: ""))
    val state: StateFlow<ExercisePickerState> = _state

    init {
        viewModelScope.launch {
            combine(repository.settings.map { it.weightKg }, repository.recentExercises) { weightKg, recent ->
                weightKg to recent
            }.collect { (weightKg, recent) ->
                _state.update { it.copy(loaded = true, weightKg = weightKg, recent = recent) }
            }
        }
    }

    fun setQuery(query: String) {
        saved[QUERY] = query
        _state.update { it.copy(query = query) }
    }
}
