package com.kalorisparare.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.domain.FoodUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DiaryDaoTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java,
    ).build()
    private val dao = database.diary()
    private val day = LocalDate.of(2026, 6, 15)

    @After fun close() = database.close()

    private fun food(name: String, kcal: Int, date: LocalDate = day) =
        FoodEntry(date = date, meal = Meal.LUNCH, name = name, unitKcal = kcal, amount = 1.0, unit = FoodUnit.PORTION, kcal = kcal)

    @Test fun totalsAreGroupedByDay() = runBlocking {
        dao.logFood(food("Soup", 300), remember = false, barcode = null, now = 1)
        dao.logFood(food("Bread", 150), remember = false, barcode = null, now = 2)
        dao.logFood(food("Pasta", 600, day.plusDays(1)), remember = false, barcode = null, now = 3)
        dao.logFood(food("Outside", 999, day.plusDays(2)), remember = false, barcode = null, now = 4)
        dao.upsertExercise(ExerciseEntry(date = day, name = "Run", minutes = null, kcal = 250))

        val totals = dao.foodTotals(day, day.plusDays(1)).first().associate { it.date to it.kcal }
        assertEquals(mapOf(day to 450, day.plusDays(1) to 600), totals)
        assertEquals(250, dao.exerciseTotals(day, day).first().single().kcal)
    }

    @Test fun rememberingAFoodTwiceUpdatesIt() = runBlocking {
        dao.logFood(food("Porridge", 300), remember = true, barcode = null, now = 1)
        dao.logFood(food("porridge", 350), remember = true, barcode = null, now = 2)
        val saved = dao.savedFoods().first().single()
        assertEquals("porridge", saved.name)
        assertEquals(350, saved.unitKcal)
    }

    @Test fun rememberedProductIsFoundByBarcode() = runBlocking {
        val code = "7310130321122"
        dao.logFood(food("Oats", 370), remember = true, barcode = code, now = 1)
        assertEquals("Oats", dao.savedByBarcode(code)?.name)

        // Renaming keeps one entry per barcode, and saving again by name alone keeps the barcode.
        dao.logFood(food("Oats, AXA", 375), remember = true, barcode = code, now = 2)
        dao.logFood(food("Oats, AXA", 380), remember = true, barcode = null, now = 3)
        val saved = dao.savedFoods().first().single()
        assertEquals("Oats, AXA" to 380, saved.name to saved.unitKcal)
        assertEquals(code, saved.barcode)
    }

    @Test fun foodsWithoutBarcodeCanCoexist() = runBlocking {
        dao.logFood(food("Soup", 300), remember = true, barcode = null, now = 1)
        dao.logFood(food("Bread", 150), remember = true, barcode = null, now = 2)
        assertEquals(listOf("Bread", "Soup"), dao.savedFoods().first().map { it.name })
    }

    @Test fun deletedEntryCanBeRestored() = runBlocking {
        dao.logFood(food("Soup", 300), remember = false, barcode = null, now = 1)
        val entry = dao.foodOn(day).first().single()
        dao.deleteFood(entry)
        assertTrue(dao.foodOn(day).first().isEmpty())
        dao.upsertFood(entry)
        assertEquals(entry, dao.foodOn(day).first().single())
    }
}
