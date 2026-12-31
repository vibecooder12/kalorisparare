package com.kalorisparare.app.data

import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.UnitMacros

/**
 * A food found in one of the databases.
 *
 * @property kcalPer100 per 100 g or ml, or null if the database doesn't say.
 * @property unit grams or milliliters.
 * @property macrosPer100 protein, carbohydrates and fat per 100 g or ml, or null if the database says none of them.
 */
data class Product(
    val name: String,
    val kcalPer100: Int?,
    val unit: FoodUnit = FoodUnit.GRAM,
    val servingAmount: Double? = null,
    val packageAmount: Double? = null,
    val barcode: String? = null,
    val soldInSweden: Boolean = true,
    val macrosPer100: UnitMacros? = null,
    /** True for a food that costs no points. Only the bundled list of plain foods says so. */
    val zeroPoint: Boolean = false,
)
