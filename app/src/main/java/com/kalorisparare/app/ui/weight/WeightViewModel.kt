package com.kalorisparare.app.ui.weight

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.domain.SuggestedGoal
import com.kalorisparare.app.ui.common.stored
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

private const val PERIOD = "period"

/** How far back the chart reaches. */
enum class WeightPeriod {
    MONTH, QUARTER, YEAR, ALL;

    /** The first day the chart shows when it ends [today], or null when it shows everything. */
    fun start(today: LocalDate): LocalDate? = when (this) {
        MONTH -> today.minusMonths(1)
        QUARTER -> today.minusMonths(3)
        YEAR -> today.minusYears(1)
        ALL -> null
    }
}

/** How much heavier [later] is than [earlier] in kg, to one decimal as the weights themselves. */
fun weightChange(earlier: WeightEntry, later: WeightEntry): Double = ((later.kg - earlier.kg) * 10).roundToInt() / 10.0

/** The change from the first weight to the latest one. Null until there are two. */
fun changeSinceStart(entries: List<WeightEntry>): Double? =
    if (entries.size < 2) null else weightChange(entries.first(), entries.last())

/**
 * The change over the last [days] days: from what the user weighed [days] days before [today], which is the last
 * weight up to that day, or the first weight of all if they started later. Null when no weight was logged in
 * those days, or when there is only the one to compare with itself.
 *
 * @param entries oldest first.
 */
fun changeOverDays(entries: List<WeightEntry>, today: LocalDate, days: Long = 30): Double? {
    val latest = entries.lastOrNull() ?: return null
    val from = today.minusDays(days)
    if (latest.date <= from) return null
    val before = entries.lastOrNull { it.date <= from } ?: entries.first()
    return if (before == latest) null else weightChange(before, latest)
}

/**
 * @property entries every weight, oldest first, or null until they have been read.
 * @property suggestion the goal that the app suggests now, when that is another than the goal in force.
 */
data class WeightState(
    val today: LocalDate,
    val entries: List<WeightEntry>? = null,
    val period: WeightPeriod = WeightPeriod.QUARTER,
    val suggestion: SuggestedGoal? = null,
) {
    val latest: WeightEntry? get() = entries?.lastOrNull()
    val sinceStart: Double? get() = entries?.let(::changeSinceStart)
    val lastThirtyDays: Double? get() = entries?.let { changeOverDays(it, today) }

    /**
     * The first day of the chart: where the period starts, or the first weight if that came later, so that a new
     * user's few weights are not pressed against the right edge.
     */
    val chartStart: LocalDate
        get() {
            val first = entries?.firstOrNull()?.date ?: today
            return period.start(today)?.let { maxOf(it, first) } ?: first
        }

    /** The weights that the chart shows, oldest first. */
    val charted: List<WeightEntry> get() = entries.orEmpty().filter { it.date >= chartStart }
}

/** The weight tab. The chosen period is kept through rotation and through Android putting the app away. */
class WeightViewModel(
    private val saved: SavedStateHandle,
    private val repository: Repository,
    private val now: () -> LocalDate,
) : ViewModel() {
    private val today = MutableStateFlow(now())
    private val period = MutableStateFlow(
        WeightPeriod.entries.firstOrNull { it.name == saved.get<String>(PERIOD) } ?: WeightPeriod.QUARTER,
    )

    val state: StateFlow<WeightState> =
        combine(today, period, repository.weights, repository.suggestionToConfirm) { today, period, weights, suggestion ->
            WeightState(today, weights, period, suggestion)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightState(today.value, period = period.value))

    /** Reads the clock again, when the app comes back to the front. */
    fun refreshToday() {
        today.value = now()
    }

    fun show(period: WeightPeriod) {
        this.period.value = period
        saved[PERIOD] = period.name
    }

    /** Takes the weight of a day away and tells [done] whether that went through. */
    fun remove(entry: WeightEntry, done: (Boolean) -> Unit) {
        viewModelScope.launch { done(stored { repository.deleteWeight(entry.date) }) }
    }
}
