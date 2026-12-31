package com.kalorisparare.app.domain

import com.kalorisparare.app.data.Recipe
import com.kalorisparare.app.data.RecipeIngredient
import kotlin.math.roundToInt

/** The most portions one recipe can be divided into. */
const val MAX_RECIPE_PORTIONS = 100.0

/** The heaviest a finished dish can be said to be, in grams. */
const val MAX_RECIPE_GRAMS = 100_000.0

/** A recipe with what is in it, and what that adds up to. */
data class RecipeWithIngredients(val recipe: Recipe, val ingredients: List<RecipeIngredient>) {
    /** The calories of the whole dish. */
    val kcal: Int get() = ingredients.sumOf { it.kcal }

    /** How many ingredients have no macros. With any, the dish has none either: a part would say too little. */
    val withoutMacros: Int get() = ingredients.count { it.macros == null }

    /** The macros of the whole dish. Null unless every ingredient has them. */
    val macros: Macros?
        get() = if (ingredients.isEmpty() || withoutMacros > 0) null else ingredients.mapNotNull { it.macros }.reduce(Macros::plus)

    /** What the ingredients weigh together, in g or ml. Null when one of them is counted in portions. */
    val ingredientGrams: Double?
        get() = if (ingredients.isEmpty() || ingredients.any { it.unit == FoodUnit.PORTION }) null else ingredients.sumOf { it.amount }

    /** What the finished dish weighs: what the user said, or else what the ingredients weigh. */
    val grams: Double? get() = recipe.cookedGrams ?: ingredientGrams

    val kcalPerPortion: Int get() = (kcal / recipe.portions).roundToInt()
    val gramsPerPortion: Double? get() = grams?.let { it / recipe.portions }

    /** Per 100 g of the finished dish. Null without a weight. */
    val kcalPer100: Int? get() = grams?.takeIf { it > 0 }?.let { (kcal * 100 / it).roundToInt() }

    /**
     * What the dish costs in points for each of its calories: the sum of what its ingredients cost, so that those
     * that cost nothing stay free in the dish. Null for a dish without calories.
     */
    val pointsPerKcal: Double? get() = kcal.takeIf { it > 0 }?.let { ingredients.sumOf { it.rawPoints } / it }

    /** What one portion costs in points. */
    val pointsPerPortion: Int get() = (ingredients.sumOf { it.rawPoints } / recipe.portions).roundToInt()

    /** True when there is something to log. */
    val usable: Boolean get() = ingredients.isNotEmpty()

    private fun Macros.per(divisor: Double) = UnitMacros(
        protein = (protein / divisor * 10).roundToInt() / 10.0,
        carbs = (carbs / divisor * 10).roundToInt() / 10.0,
        fat = (fat / divisor * 10).roundToInt() / 10.0,
    )

    val macrosPerPortion: UnitMacros? get() = macros?.per(recipe.portions)
    val macrosPer100: UnitMacros? get() = grams?.takeIf { it > 0 }?.let { weight -> macros?.per(weight / 100) }

    /**
     * True when the dish can be logged by weight as well as by the portion: it has a weight, and its calories per
     * 100 g are something a food can have.
     */
    val byWeight: Boolean get() = kcalPer100?.let { it <= MAX_KCAL_PER_100 } == true
}
