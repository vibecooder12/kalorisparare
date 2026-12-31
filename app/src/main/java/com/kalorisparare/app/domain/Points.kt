package com.kalorisparare.app.domain

import kotlin.math.max
import kotlin.math.roundToInt

/** What the diary is counted in. Stored by name in `app_settings`: keep the names. */
enum class Counting { CALORIES, POINTS }

/**
 * Points in the manner of WeightWatchers: a food costs more than its calories when it has saturated fat and added
 * sugar, and less when it has protein and fibre.
 *
 * WeightWatchers does not publish its figures. The weights of a food are a fit to what its app shows for 27 foods
 * (github.com/alekjhiddel/ww_meal_prep_planner, 26 of them exact). The budget follows the method of its patent
 * application US 2021/0125700: the day's energy, less what the free foods are expected to give, divided by the
 * energy of a point. The three figures of the budget are this app's own estimate.
 */
object Points {
    private const val PER_KCAL = 0.03034
    private const val PER_G_SATURATED_FAT = 0.36869
    private const val PER_G_SUGAR = 0.18540
    private const val PER_G_PROTEIN = -0.07317
    private const val PER_G_FIBER = -0.11087

    /** What a point of ordinary food holds, sugar and saturated fat included. */
    const val KCAL_PER_POINT = 30.0

    /** The calories a day that are expected to come from foods that cost nothing. */
    const val ZERO_FOOD_KCAL = 500

    /** Nobody gets a smaller budget than this, as in WeightWatchers' programme. */
    const val MINIMUM_BUDGET = 23

    /** The points of a food before rounding, never below nothing. The weights are in grams. */
    fun raw(kcal: Double, saturatedFat: Double = 0.0, sugar: Double = 0.0, protein: Double = 0.0, fiber: Double = 0.0): Double =
        max(
            0.0,
            kcal * PER_KCAL + saturatedFat * PER_G_SATURATED_FAT + sugar * PER_G_SUGAR +
                protein * PER_G_PROTEIN + fiber * PER_G_FIBER,
        )

    /**
     * The points of [kcal] calories of food with [macros] in it, before rounding.
     *
     * @param zero true for a food that costs nothing.
     * @param perKcal points per calorie when the food's points are given instead of counted: a dish from a recipe
     *   carries what its ingredients cost.
     */
    fun raw(kcal: Int, macros: Macros?, zero: Boolean, perKcal: Double?): Double = when {
        zero -> 0.0
        perKcal != null -> max(0.0, kcal * perKcal)
        else -> raw(kcal.toDouble(), macros?.saturatedFat ?: 0.0, macros?.sugar ?: 0.0, macros?.protein ?: 0.0, macros?.fiber ?: 0.0)
    }

    /**
     * The points a week that may be used on days that go over, for someone with [dailyBudget] points a day.
     * WeightWatchers gives such points too, from 14 a week and more to those with larger budgets; how many is not
     * published, so this share of the daily budget is the app's own estimate.
     */
    fun weekly(dailyBudget: Int): Int = (dailyBudget * WEEKLY_SHARE).roundToInt().coerceIn(MINIMUM_WEEKLY, MAXIMUM_WEEKLY)

    private const val WEEKLY_SHARE = 0.6
    const val MINIMUM_WEEKLY = 14
    const val MAXIMUM_WEEKLY = 42

    /** Calories that are not food, such as exercise or a fever day's bonus, as points. */
    fun fromKcal(kcal: Int): Int = (kcal / KCAL_PER_POINT).roundToInt()

    /** The points a day for someone whose calorie goal is [kcalGoal]. */
    fun budget(kcalGoal: Int): Int = max(MINIMUM_BUDGET, ((kcalGoal - ZERO_FOOD_KCAL) / KCAL_PER_POINT).roundToInt())
}

/** A day's summary counted in points: [eatenPoints] is what the day's food costs. */
fun DaySummary.inPoints(eatenPoints: Int) = copy(
    eaten = eatenPoints,
    burned = Points.fromKcal(burned),
    goal = goal?.let(Points::budget),
    bonus = Points.fromKcal(bonus),
    counting = Counting.POINTS,
    budgetKcal = budget,
)

/**
 * The week's extra points: what a day eats beyond its own budget is taken from them.
 *
 * @property allowance what the week starts with.
 * @property used what the days of the week have gone over by, together.
 */
data class WeeklyPoints(val allowance: Int, val used: Int) {
    /** Negative when the week's points are used up and more. */
    val left: Int get() = allowance - used
}

/**
 * The weekly points of the week that [days] are, as they stand for [day], one of them. The allowance follows that
 * day's budget. Null when the day is not counted in points or has no goal.
 */
fun weeklyPoints(days: List<DaySummary>, day: DaySummary): WeeklyPoints? {
    val goal = day.goal ?: return null
    if (day.counting != Counting.POINTS) return null
    return WeeklyPoints(Points.weekly(goal), days.sumOf { maxOf(0, -(it.remaining ?: 0)) })
}
