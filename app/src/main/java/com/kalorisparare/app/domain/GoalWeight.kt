package com.kalorisparare.app.domain

import com.kalorisparare.app.data.WeightEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sign

/** How far back weigh-ins count for the pace, and what it takes for them to count as weighing in regularly. */
private const val TREND_DAYS = 28L
private const val TREND_MIN_SPAN_DAYS = 7L
private const val TREND_LATEST_WITHIN_DAYS = 14L

/** A pace slower than this, in kg per week, is standing still: it gives no time worth showing. */
private const val SLOWEST_PACE = 0.05

/** When the user reaches their goal weight, as far as the app can tell. */
sealed interface WeightProjection {
    /** The weight is at the goal, or has passed it from the side the user started on. */
    data object Reached : WeightProjection

    /**
     * @property days from today until the goal weight, at [weeklyKg] kg per week.
     * @property fromWeighIns true when the pace is what the weigh-ins show, false when it is the planned one.
     * @property weighInsAway true when the plan is used because the weigh-ins move away from the goal or stand still.
     */
    data class Estimate(
        val days: Long,
        val date: LocalDate,
        val weeklyKg: Double,
        val fromWeighIns: Boolean,
        val weighInsAway: Boolean = false,
    ) : WeightProjection

    /** Nothing to count on. [weighInsAway] is true when there are weigh-ins, but they do not move towards the goal. */
    data class Unknown(val weighInsAway: Boolean) : WeightProjection
}

/**
 * The pace of the weigh-ins in kg per week, negative when losing: the line that fits the weights of the last four
 * weeks best. Null when the user is not weighing in regularly: fewer than two weights in those weeks, less than a
 * week between the first and the last of them, or none in the last two weeks.
 *
 * @param entries oldest first.
 */
fun weighInPace(entries: List<WeightEntry>, today: LocalDate): Double? {
    val recent = entries.filter { it.date > today.minusDays(TREND_DAYS) && it.date <= today }
    if (recent.size < 2) return null
    val first = recent.first().date
    if (ChronoUnit.DAYS.between(first, recent.last().date) < TREND_MIN_SPAN_DAYS) return null
    if (recent.last().date <= today.minusDays(TREND_LATEST_WITHIN_DAYS)) return null
    val days = recent.map { ChronoUnit.DAYS.between(first, it.date).toDouble() }
    val meanDay = days.average()
    val meanKg = recent.map { it.kg }.average()
    val spread = days.sumOf { (it - meanDay) * (it - meanDay) }
    val perDay = days.indices.sumOf { (days[it] - meanDay) * (recent[it].kg - meanKg) } / spread
    return perDay * 7
}

/**
 * When the user reaches [goalKg]. The pace of the weigh-ins is used when the user weighs in regularly and it leads
 * to the goal. Otherwise the planned pace is used, if there is one and it leads there: 10 kg to lose at 1 kg a week
 * is 10 weeks.
 *
 * @param entries every weight, oldest first, and at least one.
 * @param plannedWeeklyKg the weekly change of the calorie goal, negative when losing, or null without such a plan.
 */
fun projectGoalWeight(
    entries: List<WeightEntry>,
    goalKg: Double,
    plannedWeeklyKg: Double?,
    today: LocalDate,
): WeightProjection {
    val now = entries.last().kg
    val left = goalKg - now
    val start = entries.first().kg
    val passed = (start > goalKg && now <= goalKg) || (start < goalKg && now >= goalKg)
    if (passed || abs(left) < 0.05) return WeightProjection.Reached

    fun leads(pace: Double?) = pace != null && abs(pace) >= SLOWEST_PACE && pace.sign == left.sign
    fun estimate(pace: Double, fromWeighIns: Boolean, away: Boolean = false): WeightProjection {
        val days = ceil(abs(left) / abs(pace) * 7).toLong()
        return WeightProjection.Estimate(days, today.plusDays(days), pace, fromWeighIns, away)
    }

    val pace = weighInPace(entries, today)
    return when {
        leads(pace) -> estimate(pace!!, fromWeighIns = true)
        leads(plannedWeeklyKg) -> estimate(plannedWeeklyKg!!, fromWeighIns = false, away = pace != null)
        else -> WeightProjection.Unknown(weighInsAway = pace != null)
    }
}
