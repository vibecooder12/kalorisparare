package com.kalorisparare.app.ui.day

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.DaySummary
import com.kalorisparare.app.domain.WeeklyPoints
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

private const val DAY = "day"

/** What is logged on a day. */
data class DayContent(
    val summary: DaySummary,
    val food: List<FoodEntry>,
    val exercise: List<ExerciseEntry>,
    /** The week's extra points in points mode, null otherwise. */
    val weekly: WeeklyPoints? = null,
)

/**
 * @property date the day that is shown.
 * @property today today's date, for naming [date] as today, yesterday or tomorrow.
 * @property content what is logged on [date], or null until it has been read.
 */
data class DayState(val date: LocalDate, val today: LocalDate, val content: DayContent? = null)

/**
 * The diary of one day.
 *
 * The day the user chose is kept through rotation and through Android putting the app away. Until the user
 * chooses a day, the diary shows today and follows along to the next day at midnight.
 *
 * @param now today's date, which changes while the app is open.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DayViewModel(
    private val saved: SavedStateHandle,
    private val repository: Repository,
    private val now: () -> LocalDate,
) : ViewModel() {
    private val today = MutableStateFlow(now())

    // The chosen day as its epoch day, or null to show today whichever day that is.
    private val chosen = MutableStateFlow(saved.get<Long>(DAY))

    private val shown: LocalDate get() = chosen.value?.let(LocalDate::ofEpochDay) ?: today.value

    val state: StateFlow<DayState> = combine(today, chosen) { today, chosen ->
        DayState(date = chosen?.let(LocalDate::ofEpochDay) ?: today, today = today)
    }.distinctUntilChanged().flatMapLatest { day ->
        // The date changes together with what is logged on it, never ahead of it.
        combine(
            repository.summaries(day.date, day.date),
            repository.foodOn(day.date),
            repository.exerciseOn(day.date),
            repository.weeklyPoints(day.date),
        ) { summaries, food, exercise, weekly -> day.copy(content = DayContent(summaries.single(), food, exercise, weekly)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayState(shown, today.value))

    /** Reads the clock again, when the app comes back to the front. */
    fun refreshToday() {
        today.value = now()
        // A chosen day that has become today is followed from here on, like any today.
        if (shown == today.value) choose(null)
    }

    fun showDate(date: LocalDate) {
        today.value = now()
        choose(date.takeIf { it != today.value })
    }

    /** Goes [days] forward from the day that was asked for last, so that a quick second tap adds to the first. */
    fun move(days: Long) = showDate(shown.plusDays(days))

    private fun choose(date: LocalDate?) {
        val day = date?.toEpochDay()
        chosen.value = day
        saved[DAY] = day
    }
}
