package com.kalorisparare.app.ui.food

import androidx.lifecycle.SavedStateHandle
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.TestDiary
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.UnitMacros
import com.kalorisparare.app.ui.common.MainDispatcherRule
import com.kalorisparare.app.ui.common.afterRestore
import com.kalorisparare.app.ui.common.await
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.util.Locale

class FoodFormViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val diary = TestDiary()
    private val day = diary.day
    private val swedish = Locale.forLanguageTag("sv-SE")
    private val new = FoodForm(day, Meal.LUNCH)

    private fun viewModel(key: FoodForm = new, handle: SavedStateHandle = SavedStateHandle()) =
        FoodFormViewModel(handle, key, diary.repository, swedish)

    private suspend fun FoodFormViewModel.ready() = state.await { it.draft != null }

    @Test fun `a new entry starts empty, as one portion in the meal it was opened from`() = runBlocking {
        val draft = viewModel().ready().draft!!
        assertEquals(FoodDraft("", FoodUnit.PORTION, "", "1", Meal.LUNCH, remember = false), draft)
    }

    @Test fun `a form opened without a meal cannot be saved until one is chosen`() = runBlocking {
        val viewModel = viewModel(FoodForm(day, null))
        viewModel.ready()
        viewModel.setName("Gröt"); viewModel.setKcal("250")
        assertFalse(viewModel.state.value.canSave)
        viewModel.setMeal(Meal.DINNER)
        assertTrue(viewModel.state.value.canSave)
        viewModel.save()
        viewModel.state.await { it.result != null }
        assertEquals(Meal.DINNER, diary.dao.foodEntries.single().meal)
    }

    @Test fun `saving logs the entry on the form's day and tells which day to show`() = runBlocking {
        val viewModel = viewModel()
        viewModel.setName(" Pasta ")
        viewModel.setKcal("400")
        viewModel.setAmount("1,5")
        viewModel.setMeal(Meal.DINNER)
        viewModel.save()

        assertEquals(FoodFormResult.Saved(day), viewModel.state.await { it.result != null }.result)
        val entry = diary.dao.foodEntries.single()
        assertEquals(listOf("Pasta", Meal.DINNER, 400, 1.5, 600), listOf(entry.name, entry.meal, entry.unitKcal, entry.amount, entry.kcal))
        assertEquals(day, entry.date)
        assertTrue(diary.dao.savedFoodRows.isEmpty())
    }

    @Test fun `what is typed survives the app being put away`() = runBlocking {
        val handle = SavedStateHandle()
        val viewModel = viewModel(handle = handle)
        viewModel.setName("Halvskriven")
        viewModel.setKcal("12")
        viewModel.setUnit(FoodUnit.GRAM)
        viewModel.setMeal(Meal.SNACK)
        viewModel.setRemember(true)
        val typed = viewModel.state.value.draft

        val restored = viewModel(handle = handle.afterRestore()).ready().draft

        assertEquals(typed, restored)
        assertEquals("Halvskriven", restored!!.name)
    }

    @Test fun `a form that cannot be saved says why not by its values`() = runBlocking {
        val viewModel = viewModel()
        viewModel.setName("Pasta")
        assertFalse(viewModel.state.value.canSave)
        viewModel.setKcal("abc")
        assertNull(viewModel.state.value.kcalValue)
        viewModel.setKcal("400")
        viewModel.setAmount("0")
        assertNull(viewModel.state.value.amountValue)
        viewModel.setAmount("100")
        assertFalse("40 000 kcal is more than an entry may hold", viewModel.state.value.totalOk)
        viewModel.setAmount("2")
        assertTrue(viewModel.state.value.canSave)
        viewModel.setName("  ")
        assertFalse(viewModel.state.value.canSave)
    }

    @Test fun `changing unit swaps an amount nobody typed, and keeps one that was typed`() = runBlocking {
        val viewModel = viewModel()
        viewModel.ready()
        viewModel.setUnit(FoodUnit.GRAM)
        assertEquals("100", viewModel.state.value.draft!!.amount)
        viewModel.setAmount("180")
        viewModel.setUnit(FoodUnit.MILLILITER)
        assertEquals("180", viewModel.state.value.draft!!.amount)
        viewModel.setUnit(FoodUnit.PORTION)
        assertEquals("180", viewModel.state.value.draft!!.amount)
    }

    @Test fun `a food kept for next time is offered while typing and fills the form`() = runBlocking {
        val first = viewModel()
        first.setName("Havregrynsgröt")
        first.setKcal("250")
        first.setRemember(true)
        first.save()
        first.state.await { it.result != null }

        val second = viewModel()
        second.setName("havre")
        val offered = second.state.await { it.suggestions.isNotEmpty() }.suggestions.single()
        assertEquals("Havregrynsgröt", offered.name)
        second.pick(offered)

        val state = second.state.value
        assertEquals(listOf("Havregrynsgröt", "250", "1"), state.draft!!.run { listOf(name, kcal, amount) })
        assertTrue("nothing new to keep", state.alreadySaved)
        assertTrue(state.canSave)
    }

    @Test fun `a saved food can be taken off the list`() = runBlocking {
        val first = viewModel()
        first.setName("Gröt")
        first.setKcal("250")
        first.setRemember(true)
        first.save()
        first.state.await { it.result != null }

        val second = viewModel()
        second.forget(second.state.await { it.savedFoods.isNotEmpty() }.savedFoods.single())

        second.state.await { it.savedFoods.isEmpty() }
        assertTrue(diary.dao.savedFoodRows.isEmpty())
    }

    @Test fun `a product from a search fills the form per 100 g and is logged with its barcode when kept`() = runBlocking {
        val prefill = FoodPrefill("LingonGrova", 266, FoodUnit.GRAM, amount = 36.0, servingAmount = 36.0, barcode = "7311071330525")
        val viewModel = viewModel(new.copy(prefill = prefill))
        val draft = viewModel.ready().draft!!
        assertEquals(listOf("LingonGrova", "266", "36"), listOf(draft.name, draft.kcal, draft.amount))

        // Per portion, the calories are counted from the serving that the database tells: 36 g of 266 kcal per 100 g.
        viewModel.setUnit(FoodUnit.PORTION)
        assertEquals(listOf("96", "1", "36"), viewModel.state.value.draft!!.run { listOf(kcal, amount, portionSize) })
        viewModel.setUnit(FoodUnit.GRAM)
        assertEquals(listOf("266", "100"), viewModel.state.value.draft!!.run { listOf(kcal, amount) })

        viewModel.setRemember(true)
        viewModel.save()
        viewModel.state.await { it.result != null }
        assertEquals(266, diary.dao.foodEntries.single().kcal)
        assertEquals("7311071330525", diary.dao.savedFoodRows.single().barcode)
    }

    @Test fun `a portion's calories and macros are counted from the product's figures per 100 and the portion's size`() = runBlocking {
        // The database tells neither the calories of a portion nor its size.
        val prefill = FoodPrefill("Musli", 380, FoodUnit.GRAM, macros = UnitMacros(10.0, 60.0, 8.5))
        val viewModel = viewModel(new.copy(prefill = prefill))
        viewModel.ready()
        viewModel.setUnit(FoodUnit.PORTION)
        assertTrue(viewModel.state.value.countsPortion)
        assertEquals(listOf("", "", "", ""), viewModel.state.value.draft!!.run { listOf(kcal, protein, carbs, fat) })
        assertFalse(viewModel.state.value.canSave)

        // The package says that a portion is 45 g.
        viewModel.setPortionSize("45")
        assertEquals(listOf("171", "4,5", "27", "3,8"), viewModel.state.value.draft!!.run { listOf(kcal, protein, carbs, fat) })
        viewModel.setPortionSize("0")
        assertFalse(viewModel.state.value.canSave)
        viewModel.setPortionSize("60,5")
        assertEquals("230", viewModel.state.value.draft!!.kcal)

        // The size is remembered over a change of unit, and two portions are twice as much.
        viewModel.setUnit(FoodUnit.GRAM)
        assertEquals("380", viewModel.state.value.draft!!.kcal)
        viewModel.setUnit(FoodUnit.PORTION)
        assertEquals("230", viewModel.state.value.draft!!.kcal)
        viewModel.setAmount("2")
        viewModel.save()
        viewModel.state.await { it.result != null }
        val entry = diary.dao.foodEntries.single()
        assertEquals(listOf(FoodUnit.PORTION, 230, 460), listOf(entry.unit, entry.unitKcal, entry.kcal))
        assertEquals(12.2, entry.macros!!.protein, 0.001)

        // A food typed by hand has nothing to count from.
        assertFalse(viewModel().ready().countsPortion)
    }

    @Test fun `macros come with a product, are stored with the entry and the saved food, and follow the unit`() = runBlocking {
        val prefill = FoodPrefill("LingonGrova", 266, FoodUnit.GRAM, amount = 36.0, macros = UnitMacros(8.5, 46.0, 3.9))
        val viewModel = viewModel(new.copy(prefill = prefill))
        assertEquals(listOf("8,5", "46", "3,9"), viewModel.ready().draft!!.run { listOf(protein, carbs, fat) })

        // Per 100 g they would be wrong per portion, like the calories, and they come back with the unit.
        viewModel.setUnit(FoodUnit.PORTION)
        assertEquals(listOf("", "", ""), viewModel.state.value.draft!!.run { listOf(protein, carbs, fat) })
        viewModel.setUnit(FoodUnit.GRAM)
        assertEquals(UnitMacros(8.5, 46.0, 3.9), viewModel.state.value.macros)

        // More than the food weighs can't be saved; an empty field is simply not known.
        viewModel.setFat("120")
        assertFalse(viewModel.state.value.fatOk)
        assertFalse(viewModel.state.value.canSave)
        viewModel.setFat("")
        assertTrue(viewModel.state.value.canSave)
        assertEquals(UnitMacros(8.5, 46.0, null), viewModel.state.value.macros)

        viewModel.setAmount("72")
        viewModel.setRemember(true)
        viewModel.save()
        viewModel.state.await { it.result != null }
        val entry = diary.dao.foodEntries.single()
        assertEquals(UnitMacros(8.5, 46.0, null), entry.unitMacros)
        assertEquals(6.12, entry.macros!!.protein, 0.001)
        assertEquals(UnitMacros(8.5, 46.0, null), diary.dao.savedFoodRows.single().unitMacros)

        // The saved food fills them in again, and the entry opens with them when it is changed.
        val again = viewModel()
        again.pick(again.state.await { it.savedFoods.isNotEmpty() }.savedFoods.single())
        assertEquals(listOf("8,5", "46", ""), again.state.value.draft!!.run { listOf(protein, carbs, fat) })
        val stored = diary.repository.foodOn(entry.date).first().single()
        val changing = viewModel(FoodForm(stored.date, stored.meal, stored.id))
        assertEquals(listOf("8,5", "46", ""), changing.ready().draft!!.run { listOf(protein, carbs, fat) })
    }

    @Test fun `an entry is changed in place and keeps its day`() = runBlocking {
        diary.repository.logFood(FoodEntry(date = day.minusDays(2), meal = Meal.BREAKFAST, name = "Fil", unitKcal = 56, amount = 200.0, unit = FoodUnit.MILLILITER, kcal = 112), false, null)
        val entry = diary.repository.foodOn(day.minusDays(2)).first().single()
        val viewModel = viewModel(FoodForm(entry.date, entry.meal, entry.id))

        val state = viewModel.ready()
        assertTrue(state.editing)
        assertEquals(listOf("Fil", "56", "200"), state.draft!!.run { listOf(name, kcal, amount) })
        viewModel.setAmount("300")
        viewModel.save()

        assertEquals(FoodFormResult.Saved(day.minusDays(2)), viewModel.state.await { it.result != null }.result)
        val stored = diary.dao.foodEntries.single()
        assertEquals(listOf(entry.id, 300.0, 168), listOf(stored.id, stored.amount, stored.kcal))
    }

    @Test fun `deleting hands back the entry, for undo`() = runBlocking {
        diary.repository.logFood(FoodEntry(date = day, meal = Meal.LUNCH, name = "Soppa", unitKcal = 300, amount = 1.0, unit = FoodUnit.PORTION, kcal = 300), false, null)
        val entry = diary.dao.foodEntries.single()
        val viewModel = viewModel(FoodForm(day, Meal.LUNCH, entry.id))
        viewModel.ready()

        viewModel.delete()

        assertEquals(FoodFormResult.Deleted(entry), viewModel.state.await { it.result != null }.result)
        assertTrue(diary.dao.foodEntries.isEmpty())
    }

    @Test fun `an entry that is gone closes the form`() = runBlocking {
        val viewModel = viewModel(FoodForm(day, Meal.LUNCH, entryId = 99))
        assertEquals(FoodFormResult.Gone, viewModel.state.await { it.result != null }.result)
    }

    @Test fun `when the phone cannot store the entry the form stays, says so, and can be tried again`() = runBlocking {
        val viewModel = viewModel()
        viewModel.setName("Pasta")
        viewModel.setKcal("400")
        diary.dao.failure = IOException("no space left")
        viewModel.save()

        val failed = viewModel.state.await { it.failed }
        assertNull(failed.result)
        assertEquals("Pasta", failed.draft!!.name)

        diary.dao.failure = null
        viewModel.save()
        assertEquals(FoodFormResult.Saved(day), viewModel.state.await { it.result != null }.result)
        assertEquals(1, diary.dao.foodEntries.size)
    }
}
