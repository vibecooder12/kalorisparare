package com.kalorisparare.app.domain

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Protein, carbohydrates and fat in grams, for as much food as the calories beside them apply to: one portion, or
 * 100 g or ml. Each is null when it is not known.
 *
 * [saturatedFat], [sugar] and [fiber] are what points are counted from besides the calories and the protein, see
 * [Points]. The sugar is the added sugar where that is known.
 */
@Serializable
data class UnitMacros(
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
    val saturatedFat: Double? = null,
    val sugar: Double? = null,
    val fiber: Double? = null,
) {
    /** True when the food has macros to show: protein, carbohydrates or fat. */
    val known: Boolean get() = protein != null || carbs != null || fat != null

    /** The grams in [amount] of the food. What is not known counts as nothing. */
    fun total(amount: Double, unit: FoodUnit): Macros {
        val factor = amount / unit.basis
        return Macros(
            (protein ?: 0.0) * factor, (carbs ?: 0.0) * factor, (fat ?: 0.0) * factor,
            (saturatedFat ?: 0.0) * factor, (sugar ?: 0.0) * factor, (fiber ?: 0.0) * factor,
        )
    }

    /** This with nothing kept that is not known at all, so that "nothing given" is always null. */
    fun orNull(): UnitMacros? = takeIf { known || saturatedFat != null || sugar != null || fiber != null }
}

/** Grams of protein, carbohydrates and fat that were eaten, and of what else points are counted from. */
data class Macros(
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val saturatedFat: Double = 0.0,
    val sugar: Double = 0.0,
    val fiber: Double = 0.0,
) {
    operator fun plus(other: Macros) = Macros(
        protein + other.protein, carbs + other.carbs, fat + other.fat,
        saturatedFat + other.saturatedFat, sugar + other.sugar, fiber + other.fiber,
    )

    /** The calories that each gives: 4 kcal per gram of protein and of carbohydrates, 9 per gram of fat. */
    val proteinKcal: Int get() = (protein * KCAL_PER_G_PROTEIN).roundToInt()
    val carbsKcal: Int get() = (carbs * KCAL_PER_G_CARBS).roundToInt()
    val fatKcal: Int get() = (fat * KCAL_PER_G_FAT).roundToInt()
}

const val KCAL_PER_G_PROTEIN = 4
const val KCAL_PER_G_CARBS = 4
const val KCAL_PER_G_FAT = 9

/** A food cannot hold more than its own weight of a macro. A portion has no weight, so it gets a generous limit. */
fun FoodUnit.maxMacroGrams(): Double = if (this == FoodUnit.PORTION) 1_000.0 else 100.0
