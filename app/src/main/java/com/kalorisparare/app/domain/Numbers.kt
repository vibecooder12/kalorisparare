package com.kalorisparare.app.domain

import kotlin.math.roundToInt

/** Accepts both decimal comma and decimal point. */
fun String.toDecimalOrNull(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** @property basis how much the stated calories apply to: one portion, or 100 g or ml. */
enum class FoodUnit(val basis: Double, val maxKcal: Int, val maxAmount: Double) {
    PORTION(1.0, MAX_ENTRY_KCAL, 100.0),
    GRAM(100.0, MAX_KCAL_PER_100, 10_000.0),
    MILLILITER(100.0, MAX_KCAL_PER_100, 10_000.0),
}

fun totalKcal(unitKcal: Int, amount: Double, unit: FoodUnit): Int = (unitKcal * amount / unit.basis).roundToInt()

/** Highest value accepted for one food or exercise entry; catches typing mistakes. */
const val MAX_ENTRY_KCAL = 20_000

/** Pure fat, the most energy-dense food there is, has about 900 kcal per 100 g. */
const val MAX_KCAL_PER_100 = 900
const val MAX_MINUTES = 1440
