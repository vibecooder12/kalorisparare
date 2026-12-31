package com.kalorisparare.app.domain

import java.time.LocalDate
import kotlin.math.roundToInt

enum class Sex { FEMALE, MALE }

/** Everyday activity only. Logged workouts are counted separately, so they must not be included here. */
enum class ActivityLevel(val factor: Double) {
    SEDENTARY(1.2),
    LIGHT(1.375),
    MODERATE(1.55),
    HIGH(1.725),
}

enum class GoalMode { SUGGESTED, MANUAL }

data class GoalSettings(
    val mode: GoalMode = GoalMode.SUGGESTED,
    val manualKcal: Int? = null,
    val sex: Sex? = null,
    val birthYear: Int? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val activity: ActivityLevel = ActivityLevel.SEDENTARY,
    val weeklyChangeKg: Double = 0.0,
    val exerciseAddsToBudget: Boolean = true,
)

/**
 * @property raisedToMinimum true when the plain calculation landed below the lowest goal the app suggests.
 * @property weeklyChangeKg the weight change per week that [kcal] gives, negative when losing. It is the wanted one,
 * unless the goal was raised to the minimum: then it is what the minimum leaves of it, see
 * [GoalCalculator.weeklyChangeAt].
 */
data class SuggestedGoal(
    val kcal: Int,
    val maintenanceKcal: Int,
    val raisedToMinimum: Boolean,
    val weeklyChangeKg: Double,
)

/** A goal that applies from [from] until the next change. */
data class GoalChange(val from: LocalDate, val kcal: Int)

object GoalCalculator {
    val heightRange = 100.0..250.0
    val weightRange = 30.0..350.0
    val ageRange = 18..100
    val manualRange = 500..10_000

    private const val KCAL_PER_KG = 7700.0

    fun minimumKcal(sex: Sex) = if (sex == Sex.FEMALE) 1200 else 1500

    /** Mifflin-St Jeor resting expenditure times activity, shifted by the wanted weight change. Null if data is missing. */
    fun suggest(settings: GoalSettings, today: LocalDate): SuggestedGoal? {
        val sex = settings.sex ?: return null
        val age = today.year - (settings.birthYear ?: return null)
        val height = settings.heightCm ?: return null
        val weight = settings.weightKg ?: return null
        if (age !in ageRange || height !in heightRange || weight !in weightRange) return null

        val resting = 10 * weight + 6.25 * height - 5 * age + if (sex == Sex.MALE) 5 else -161
        val maintenance = resting * settings.activity.factor
        val target = roundToTen(maintenance + settings.weeklyChangeKg * KCAL_PER_KG / 7)
        val minimum = minimumKcal(sex)
        val kcal = maxOf(target, minimum)
        val maintenanceKcal = roundToTen(maintenance)
        return SuggestedGoal(
            kcal = kcal,
            maintenanceKcal = maintenanceKcal,
            raisedToMinimum = target < minimum,
            weeklyChangeKg = if (target < minimum) weeklyChangeAt(kcal, maintenanceKcal) else settings.weeklyChangeKg,
        )
    }

    /**
     * The weight change per week, to one decimal, of eating [kcal] a day when [maintenanceKcal] keeps the weight.
     * It takes the two figures as the user sees them, so that the pace can be checked by hand.
     */
    fun weeklyChangeAt(kcal: Int, maintenanceKcal: Int): Double =
        ((kcal - maintenanceKcal) * 7 / KCAL_PER_KG * 10).roundToInt() / 10.0

    private fun roundToTen(value: Double) = (value / 10).roundToInt() * 10
}

/** The goal in force on [date]. Days before the first goal use the first one. */
fun List<GoalChange>.goalOn(date: LocalDate): Int? {
    val sorted = sortedBy { it.from }
    return (sorted.lastOrNull { it.from <= date } ?: sorted.firstOrNull())?.kcal
}

data class DaySummary(
    val date: LocalDate,
    val eaten: Int,
    val burned: Int,
    val goal: Int?,
    val exerciseAddsToBudget: Boolean,
    /** Calories on top of the goal on this day: [FEVER_BONUS_KCAL] on a fever day, else nothing. */
    val bonus: Int = 0,
    /** What the figures are in: calories, or points when the user counts in those. */
    val counting: Counting = Counting.CALORIES,
    /** The day's budget in calories when the other figures are in points, for what is counted from calories. */
    val budgetKcal: Int? = null,
) {
    val fever: Boolean get() = bonus > 0

    /** What may be eaten on the day: the goal, a fever day's bonus, and the exercise when the user counts it. */
    val budget: Int? get() = goal?.let { it + bonus + if (exerciseAddsToBudget) burned else 0 }

    /** The day's budget in calories, whatever the summary is counted in. */
    val calorieBudget: Int? get() = if (counting == Counting.CALORIES) budget else budgetKcal

    /** Negative when over budget. */
    val remaining: Int? get() = budget?.let { it - eaten }
}
