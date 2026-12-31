package com.kalorisparare.app

import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.Macros
import com.kalorisparare.app.domain.UnitMacros
import com.kalorisparare.app.ui.day.macroSplit
import com.kalorisparare.app.ui.day.mealSplit
import com.kalorisparare.app.ui.day.percents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class MacrosTest {
    private val day = LocalDate.of(2026, 12, 31)

    private fun entry(meal: Meal, kcal: Int, amount: Double = 1.0, unit: FoodUnit = FoodUnit.PORTION, macros: UnitMacros? = null) =
        FoodEntry(
            date = day, meal = meal, name = "x", unitKcal = kcal, amount = amount, unit = unit, kcal = kcal,
            unitProtein = macros?.protein, unitCarbs = macros?.carbs, unitFat = macros?.fat,
        )

    @Test fun `macros are counted for the amount that was eaten`() {
        // 180 g of something with 13, 8 and 15 g per 100 g.
        val eaten = UnitMacros(13.0, 8.0, 15.0).total(180.0, FoodUnit.GRAM)
        assertEquals(Macros(23.4, 14.4, 27.0), eaten.let { Macros(round(it.protein), round(it.carbs), round(it.fat)) })
        // One and a half portion, with the fat unknown: it counts as nothing.
        assertEquals(Macros(15.0, 45.0, 0.0), UnitMacros(10.0, 30.0, null).total(1.5, FoodUnit.PORTION))
        assertEquals(listOf(94, 58, 243), eaten.run { listOf(proteinKcal, carbsKcal, fatKcal) })
    }

    @Test fun `an entry without any macro has none`() {
        assertNull(entry(Meal.LUNCH, 300).macros)
        assertNull(UnitMacros().orNull())
        assertEquals(UnitMacros(protein = 0.0), UnitMacros(protein = 0.0).orNull())
    }

    @Test fun `the day is divided by meal, every meal in its place`() {
        val food = listOf(entry(Meal.DINNER, 600), entry(Meal.BREAKFAST, 375), entry(Meal.DINNER, 150))
        assertEquals(
            listOf(Meal.BREAKFAST to 375, Meal.LUNCH to 0, Meal.DINNER to 750, Meal.SNACK to 0),
            mealSplit(food),
        )
    }

    @Test fun `the macros of the day leave out the entries that have none and count them`() {
        val food = listOf(
            entry(Meal.BREAKFAST, 375, amount = 1.5, macros = UnitMacros(10.0, 40.0, 6.0)),
            entry(Meal.LUNCH, 396, amount = 180.0, unit = FoodUnit.GRAM, macros = UnitMacros(13.0, 8.0, 15.0)),
            entry(Meal.SNACK, 200),
        )
        val split = macroSplit(food)
        assertEquals(1, split.without)
        assertEquals(listOf(38.4, 74.4, 36.0), split.grams.map(::round))
        assertEquals(listOf(154, 298, 324), split.kcal)
        assertEquals(0, macroSplit(emptyList()).kcal.sum())
    }

    @Test fun `percentages are whole and add up to a hundred`() {
        assertEquals(listOf(34, 33, 33), percents(listOf(1, 1, 1)))
        assertEquals(listOf(20, 38, 42), percents(listOf(154, 298, 324)))
        assertEquals(listOf(100, 0, 0, 0), percents(listOf(375, 0, 0, 0)))
        assertEquals(listOf(0, 0, 0), percents(listOf(0, 0, 0)))
        assertEquals(100, percents(listOf(375, 396, 450, 7)).sum())
    }

    private fun round(value: Double) = Math.round(value * 10) / 10.0
}
