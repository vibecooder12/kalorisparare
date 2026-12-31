package com.kalorisparare.app.data

import com.kalorisparare.app.domain.FoodUnit

/**
 * A food found in one of the databases.
 *
 * @property kcalPer100 per 100 g or ml, or null if the database doesn't say.
 * @property unit grams or milliliters.
 */
data class Product(
    val name: String,
    val kcalPer100: Int?,
    val unit: FoodUnit = FoodUnit.GRAM,
    val servingAmount: Double? = null,
    val packageAmount: Double? = null,
    val barcode: String? = null,
    val soldInSweden: Boolean = true,
)
