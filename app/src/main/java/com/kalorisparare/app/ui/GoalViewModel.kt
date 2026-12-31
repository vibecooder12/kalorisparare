package com.kalorisparare.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.ui.common.stored
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * The goal form's ViewModel. It is registered in `ui/goal/` and stays in this package for as long as
 * `GoalScreen.kt` does, which keeps what is typed in the form itself.
 *
 * @param today the day a saved goal applies from.
 */
class GoalViewModel(private val repository: Repository, private val today: () -> LocalDate) : ViewModel() {
    /** Null until the stored settings have been read. */
    val settings: StateFlow<GoalSettings?> =
        repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saved = MutableStateFlow<Boolean?>(null)

    /** How the last [save] went: true when the goal is stored, false when it could not be, null in between. */
    val saved: StateFlow<Boolean?> = _saved

    fun save(settings: GoalSettings, kcal: Int) {
        viewModelScope.launch {
            _saved.value = stored { repository.saveGoal(settings, kcal, today()) }
        }
    }

    /** The screen has told the user how the save went. */
    fun savedShown() { _saved.value = null }
}
