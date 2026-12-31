package com.kalorisparare.app

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.UnitsMigration
import com.kalorisparare.app.domain.FoodUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, AppDatabase::class.java, listOf(UnitsMigration()))

    @Test fun entriesFromTheFirstVersionBecomePortions() = runBlocking {
        val file = "migration-test.db"
        val day = LocalDate.of(2026, 6, 15)
        helper.createDatabase(file, 1).use {
            it.execSQL("INSERT INTO food_entry VALUES (1, ${day.toEpochDay()}, 'LUNCH', 'Soup', 250, 1.5, 375)")
            it.execSQL("INSERT INTO saved_food VALUES (1, 'Soup', 250, 7)")
            it.execSQL("INSERT INTO goal_change VALUES (${day.toEpochDay()}, 2000)")
        }
        helper.runMigrationsAndValidate(file, 2, true).close()

        val database = Room.databaseBuilder(instrumentation.targetContext, AppDatabase::class.java, file).build()
        val entry = database.diary().foodOn(day).first().single()
        assertEquals(listOf<Any>("Soup", 250, 1.5, FoodUnit.PORTION, 375), entry.run { listOf(name, unitKcal, amount, unit, kcal) })
        val saved = database.diary().savedFoods().first().single()
        assertEquals(listOf<Any>("Soup", 250, FoodUnit.PORTION, 1.0), saved.run { listOf(name, unitKcal, unit, amount) })
        assertNull(saved.barcode)
        assertEquals(2000, database.diary().goalChanges().first().single().kcal)
        database.close()
    }
}
