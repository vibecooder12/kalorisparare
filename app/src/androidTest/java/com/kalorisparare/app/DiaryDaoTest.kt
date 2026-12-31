package com.kalorisparare.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.GoalChangeRow
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.data.WeightsMigration
import com.kalorisparare.app.domain.FoodUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DiaryDaoTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java,
    ).addAutoMigrationSpec(WeightsMigration({ null })).build()
    private val dao = database.diary()
    private val day = LocalDate.of(2026, 6, 15)

    @After fun close() = database.close()

    private fun food(name: String, kcal: Int, date: LocalDate = day) =
        FoodEntry(date = date, meal = Meal.LUNCH, name = name, unitKcal = kcal, amount = 1.0, unit = FoodUnit.PORTION, kcal = kcal)

    private suspend fun train(name: String, minutes: Int, activity: String? = null, kcalPerMinute: Double? = null) =
        dao.upsertExercise(ExerciseEntry(0, day, name, minutes, minutes * 5, activity, kcalPerMinute))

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

    @Test fun exerciseKeepsThePresetItWasMadeFrom() = runBlocking {
        dao.upsertExercise(ExerciseEntry(date = day, name = "Run", minutes = null, kcal = 250))
        train("Löpning", 30, "running", 9.8)
        val (typed, preset) = dao.exerciseOn(day).first()
        assertEquals(listOf(null, null), typed.run { listOf(activity, kcalPerMinute) })
        assertEquals(listOf<Any?>("running", 9.8), preset.run { listOf(activity, kcalPerMinute) })
    }

    @Test fun latestOfEachExerciseTakesPresetsByIdAndTypedOnesByName() = runBlocking {
        assertTrue(dao.latestOfEachExercise().first().isEmpty())
        train("Löpning", 30, "running", 9.8)
        train("Yoga", 60)
        train("Running", 45, "running", 9.6)
        train("yoga", 20)
        train("Running", 15)
        train("Cykling", 40, "cycling", 7.1)
        train("Yoga", 50)

        val latest = dao.latestOfEachExercise().first()
        assertEquals(
            listOf("Yoga" to 50, "Cykling" to 40, "Running" to 15, "yoga" to 20, "Running" to 45),
            latest.map { it.name to it.minutes },
        )
        assertEquals(listOf(null, "cycling", null, null, "running"), latest.map { it.activity })

        // Changing an entry does not make it newer, and when the latest is removed the one before it takes its place.
        dao.upsertExercise(latest[3].copy(minutes = 25))
        dao.deleteExercise(latest[0])
        dao.deleteExercise(latest[4])
        assertEquals(
            listOf("Cykling" to 40, "Running" to 15, "yoga" to 25, "Yoga" to 60, "Löpning" to 30),
            dao.latestOfEachExercise().first().map { it.name to it.minutes },
        )
    }

    @Test fun weightsAreKeptOnePerDayOldestFirst() = runBlocking {
        assertNull(dao.latestWeight().first())
        assertNull(dao.latestWeightNow())
        dao.upsertWeight(WeightEntry(day, 81.0))
        dao.upsertWeight(WeightEntry(day.minusDays(7), 82.5))
        dao.upsertWeight(WeightEntry(day.minusDays(3), 81.8))
        dao.upsertWeight(WeightEntry(day.minusDays(3), 81.6))

        assertEquals(
            listOf(WeightEntry(day.minusDays(7), 82.5), WeightEntry(day.minusDays(3), 81.6), WeightEntry(day, 81.0)),
            dao.weights().first(),
        )
        assertEquals(WeightEntry(day, 81.0), dao.latestWeight().first())
        assertEquals(WeightEntry(day, 81.0), dao.latestWeightNow())

        dao.deleteWeight(day)
        dao.deleteWeight(day.plusDays(1))
        assertEquals(WeightEntry(day.minusDays(3), 81.6), dao.latestWeight().first())
        assertEquals(2, dao.weights().first().size)
    }

    @Test fun aGoalIsSavedTogetherWithItsWeightIfThatIsANewOne() = runBlocking {
        dao.saveGoal(GoalChangeRow(day, 1890), WeightEntry(day, 82.5))
        dao.saveGoal(GoalChangeRow(day.plusDays(3), 1850), WeightEntry(day.plusDays(3), 82.5))
        dao.saveGoal(GoalChangeRow(day.plusDays(5), 1840), WeightEntry(day.plusDays(5), 81.0))
        dao.saveGoal(GoalChangeRow(day.plusDays(5), 1830), null)

        assertEquals(listOf(WeightEntry(day, 82.5), WeightEntry(day.plusDays(5), 81.0)), dao.weights().first())
        val goals = listOf(GoalChangeRow(day, 1890), GoalChangeRow(day.plusDays(3), 1850), GoalChangeRow(day.plusDays(5), 1830))
        assertEquals(goals, dao.goalChangesNow())
        assertEquals(goals, dao.goalChanges().first())
    }
}
