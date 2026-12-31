package com.kalorisparare.app.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.DaySummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

private const val DAYS = "days"

/**
 * The history screen's ViewModel. It is registered in `ui/history/` and stays in this package for as long as
 * `HistoryScreen.kt` does. The other ViewModels are in the folders of their features.
 *
 * @param now today's date, which changes while the app is open.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val saved: SavedStateHandle,
    repository: Repository,
    private val now: () -> LocalDate,
) : ViewModel() {
    private val today = MutableStateFlow(now())

    /** How many days the history shows, ending today. Kept when Android puts the app away. */
    val days: StateFlow<Int> = saved.getStateFlow(DAYS, 7)

    /** Null until the days have been read. */
    val summaries: StateFlow<List<DaySummary>?> = combine(today, days, ::Pair).flatMapLatest { (today, days) ->
        repository.summaries(today.minusDays(days - 1L), today)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshToday() { today.value = now() }
    fun showDays(days: Int) { saved[DAYS] = days }
}
