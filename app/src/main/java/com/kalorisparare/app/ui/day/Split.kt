package com.kalorisparare.app.ui.day

import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.domain.Macros

/** The day's calories per meal, every meal in its usual order, also those with nothing eaten. */
fun mealSplit(food: List<FoodEntry>): List<Pair<Meal, Int>> =
    Meal.entries.map { meal -> meal to food.filter { it.meal == meal }.sumOf { it.kcal } }

/** The day's points per meal, as [mealSplit] gives the calories. */
fun mealPointSplit(food: List<FoodEntry>): List<Pair<Meal, Int>> =
    Meal.entries.map { meal -> meal to food.filter { it.meal == meal }.sumOf { it.points } }

/**
 * The day's protein, carbohydrates and fat.
 *
 * @property macros the grams in the entries that have macros.
 * @property without how many entries have none, and so are not part of [macros].
 */
data class MacroSplit(val macros: Macros, val without: Int) {
    /** Calories from protein, carbohydrates and fat, in that order. */
    val kcal: List<Int> get() = listOf(macros.proteinKcal, macros.carbsKcal, macros.fatKcal)
    val grams: List<Double> get() = listOf(macros.protein, macros.carbs, macros.fat)
}

fun macroSplit(food: List<FoodEntry>): MacroSplit {
    val known = food.mapNotNull { it.macros }
    return MacroSplit(known.fold(Macros()) { sum, macros -> sum + macros }, food.size - known.size)
}

/**
 * Each value as a whole percentage of their sum, so that the percentages add up to exactly 100: the ones that
 * lose most by being rounded down get the points that are left over. All zeros when there is nothing to share.
 */
fun percents(values: List<Int>): List<Int> {
    val sum = values.sum()
    if (sum <= 0) return values.map { 0 }
    val floors = values.map { it * 100 / sum }
    val left = 100 - floors.sum()
    val byRemainder = values.indices.sortedByDescending { values[it] * 100 % sum }
    return floors.mapIndexed { index, floor -> if (byRemainder.indexOf(index) < left) floor + 1 else floor }
}
