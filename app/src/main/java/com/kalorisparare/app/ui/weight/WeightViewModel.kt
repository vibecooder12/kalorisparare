package com.kalorisparare.app.ui.weight

import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.projectGoalWeight
import com.kalorisparare.app.domain.WeightProjection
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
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
 * weight up to that day. Null when no weight was logged in those days, and for a user who started within them:
 * that is the change since the start, which the tab shows already.
 *
 * @param entries oldest first.
 */
fun changeOverDays(entries: List<WeightEntry>, today: LocalDate, days: Long = 30): Double? {
    val latest = entries.lastOrNull() ?: return null
    val from = today.minusDays(days)
    if (latest.date <= from) return null
    val before = entries.lastOrNull { it.date <= from } ?: return null
    return weightChange(before, latest)
}

/**
 * @property entries every weight, oldest first, or null until they have been read.
 * @property suggestion the goal that the app suggests now, when that is another than the goal in force.
 * @property goalKg the weight the user wants to reach, if they have set one.
 * @property plannedWeeklyKg the weekly change that the calorie goal is made for, or null when the goal is typed in.
 */
data class WeightState(
    val today: LocalDate,
    val entries: List<WeightEntry>? = null,
    val period: WeightPeriod = WeightPeriod.QUARTER,
    val suggestion: SuggestedGoal? = null,
    val goalKg: Double? = null,
    val plannedWeeklyKg: Double? = null,
) {
    /** When the goal weight is reached. Null without a goal weight or without any weight. */
    val projection: WeightProjection?
        get() {
            val goal = goalKg ?: return null
            val weights = entries?.takeIf { it.isNotEmpty() } ?: return null
            return projectGoalWeight(weights, goal, plannedWeeklyKg, today)
        }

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

/**
 * The weight tab. The chosen period is kept through rotation and through Android putting the app away.
 *
 * @param declined the suggested goal that the user has turned down in the goal form, if any.
 */
class WeightViewModel(
    private val saved: SavedStateHandle,
    private val repository: Repository,
    private val now: () -> LocalDate,
    declined: Flow<Int?> = flowOf(null),
    goalWeight: Flow<Double?> = flowOf(null),
) : ViewModel() {
    private val today = MutableStateFlow(now())
    private val period = MutableStateFlow(
        WeightPeriod.entries.firstOrNull { it.name == saved.get<String>(PERIOD) } ?: WeightPeriod.QUARTER,
    )

    val state: StateFlow<WeightState> =
        combine(
            combine(today, period, repository.weights, ::Triple),
            repository.suggestionToConfirm, declined, goalWeight, repository.settings,
        ) { (today, period, weights), suggestion, declined, goalKg, settings ->
            // The pace the calorie goal is made for: what the suggestion gives, which is less than what was asked
            // for when the goal was raised to the lowest one the app suggests.
            val planned = if (settings.mode == GoalMode.SUGGESTED) {
                GoalCalculator.suggest(settings, today)?.weeklyChangeKg ?: settings.weeklyChangeKg
            } else {
                null
            }
            // A suggestion that the user has said no to in the goal form is not offered here either.
            WeightState(today, weights, period, suggestion?.takeIf { it.kcal != declined }, goalKg, planned)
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
