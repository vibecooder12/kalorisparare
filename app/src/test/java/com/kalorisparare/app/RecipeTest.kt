package com.kalorisparare.app

import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.Recipe
import com.kalorisparare.app.data.RecipeIngredient
import com.kalorisparare.app.data.TestDiary
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.RecipeWithIngredients
import com.kalorisparare.app.domain.UnitMacros
import com.kalorisparare.app.ui.food.FoodForm
import com.kalorisparare.app.ui.food.FoodFormViewModel
import com.kalorisparare.app.ui.recipe.toPrefill
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class RecipeTest {
    private fun grams(name: String, per100: Int, amount: Double, macros: UnitMacros? = null) = RecipeIngredient(
        recipeId = 1, name = name, unitKcal = per100, amount = amount, unit = FoodUnit.GRAM,
        kcal = (per100 * amount / 100).toInt(),
        unitProtein = macros?.protein, unitCarbs = macros?.carbs, unitFat = macros?.fat,
    )

    // 400 g pasta and 500 g minced meat and 600 g tomatoes: 1,400 + 1,000 + 120 kcal, 1,500 g, four portions.
    private val bolognese = RecipeWithIngredients(
        Recipe(1, "Bolognese", portions = 4.0),
        listOf(
            grams("Pasta", 350, 400.0, UnitMacros(12.0, 70.0, 2.0)),
            grams("Köttfärs", 200, 500.0, UnitMacros(20.0, 0.0, 14.0)),
            grams("Krossade tomater", 20, 600.0, UnitMacros(1.0, 3.0, 0.0)),
        ),
    )

    @Test
    fun `a dish adds up its ingredients, per portion and per 100 g`() {
        assertEquals(2520, bolognese.kcal)
        assertEquals(1500.0, bolognese.grams!!, 0.0)
        assertEquals(630, bolognese.kcalPerPortion)
        assertEquals(375.0, bolognese.gramsPerPortion!!, 0.0)
        assertEquals(168, bolognese.kcalPer100)
        // 48 + 100 + 6 g protein, 280 + 0 + 18 g carbs, 8 + 70 + 0 g fat.
        assertEquals(UnitMacros(38.5, 74.5, 19.5), bolognese.macrosPerPortion)
        assertEquals(UnitMacros(10.3, 19.9, 5.2), bolognese.macrosPer100)
        assertTrue(bolognese.byWeight)
    }

    @Test
    fun `the weight of the finished dish replaces the weight of the ingredients`() {
        val cooked = bolognese.copy(recipe = bolognese.recipe.copy(cookedGrams = 1260.0))
        assertEquals(200, cooked.kcalPer100)
        assertEquals(315.0, cooked.gramsPerPortion!!, 0.0)
        assertEquals(630, cooked.kcalPerPortion)
    }

    @Test
    fun `an ingredient in portions leaves the dish without a weight, and one without macros leaves it without macros`() {
        val egg = RecipeIngredient(recipeId = 1, name = "Ägg", unitKcal = 80, amount = 2.0, unit = FoodUnit.PORTION, kcal = 160)
        val dish = bolognese.copy(ingredients = bolognese.ingredients + egg)
        assertNull(dish.grams)
        assertFalse(dish.byWeight)
        assertNull(dish.macros)
        assertEquals(1, dish.withoutMacros)
        assertEquals(670, dish.kcalPerPortion)
        val prefill = dish.toPrefill("Bolognese")
        assertEquals(listOf(FoodUnit.PORTION, 670, 1.0), listOf(prefill.unit, prefill.unitKcal, prefill.amount))
        // Once the user says what it weighs, it can be logged by weight again.
        assertTrue(dish.copy(recipe = dish.recipe.copy(cookedGrams = 1600.0)).byWeight)
        assertFalse(RecipeWithIngredients(Recipe(2), emptyList()).usable)
    }

    @Test
    fun `a recipe is logged by the portion with its exact figures, or in grams`() = runBlocking {
        val diary = TestDiary()
        val day = LocalDate.of(2027, 1, 2)
        val key = FoodForm(day, Meal.DINNER, prefill = bolognese.toPrefill("Bolognese"))
        val viewModel = FoodFormViewModel(SavedStateHandle(), key, diary.repository, Locale.forLanguageTag("sv-SE"))
        val draft = viewModel.state.first { it.draft != null }.draft!!
        // One portion is 630 kcal, not the 168 kcal per 100 g times 375 g.
        assertEquals(listOf(FoodUnit.PORTION, "630", "1", "375"), draft.run { listOf(unit, kcal, amount, portionSize) })
        assertEquals(listOf("38,5", "74,5", "19,5"), draft.run { listOf(protein, carbs, fat) })

        viewModel.setUnit(FoodUnit.GRAM)
        viewModel.setAmount("250")
        assertEquals(420, viewModel.state.value.total)
        viewModel.setUnit(FoodUnit.PORTION)
        viewModel.setAmount("1,5")
        viewModel.save()
        viewModel.state.first { it.result != null }
        val entry = diary.dao.foodEntries.single()
        assertEquals(listOf("Bolognese", Meal.DINNER, 945), listOf(entry.name, entry.meal, entry.kcal))
    }

    @Test
    fun `an ingredient is saved to its recipe and not to the diary, and can be changed and removed`() = runBlocking {
        val diary = TestDiary()
        val day = LocalDate.of(2027, 1, 2)
        val swedish = Locale.forLanguageTag("sv-SE")
        val id = diary.repository.newRecipe()
        val adding = FoodFormViewModel(SavedStateHandle(), FoodForm(day, Meal.LUNCH, recipeId = id), diary.repository, swedish)
        adding.state.first { it.draft != null }
        assertTrue(adding.state.value.forRecipe)
        adding.setName("Pasta"); adding.setUnit(FoodUnit.GRAM); adding.setKcal("350"); adding.setAmount("400")
        adding.save()
        adding.state.first { it.result != null }
        assertTrue(diary.dao.foodEntries.isEmpty())
        val stored = diary.repository.recipes.first().single()
        assertEquals(listOf("Pasta" to 1400), stored.ingredients.map { it.name to it.kcal })

        val key = FoodForm(day, Meal.LUNCH, entryId = stored.ingredients.single().id, recipeId = id)
        val changing = FoodFormViewModel(SavedStateHandle(), key, diary.repository, swedish)
        assertEquals("400", changing.state.first { it.draft != null }.draft!!.amount)
        changing.setAmount("200")
        changing.save()
        changing.state.first { it.result != null }
        assertEquals(700, diary.repository.recipes.first().single().kcal)

        // Removing the recipe takes its ingredients along, and undo brings all of it back.
        val whole = diary.repository.recipes.first().single()
        diary.repository.deleteRecipe(id)
        assertTrue(diary.dao.recipeRows.isEmpty() && diary.dao.ingredientRows.isEmpty())
        diary.repository.restoreRecipe(whole)
        assertEquals(whole, diary.repository.recipes.first().single())
    }
}
