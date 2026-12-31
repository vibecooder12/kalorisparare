package com.kalorisparare.app

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.SettingsStore
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.data.WeightsMigration
import com.kalorisparare.app.data.syncFolderOf
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.Sex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.LocalDate

private typealias Rows = List<Map<String, Any?>>

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val file = "migration-test.db"
    private val day = LocalDate.of(2026, 6, 15)
    private val today = LocalDate.of(2026, 12, 31)

    /** Reads the weight that version 0.2.0 kept in its settings file, for the migration to version 3. */
    private var legacyWeight: () -> Double? = { null }

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation, AppDatabase::class.java, listOf(WeightsMigration({ legacyWeight() }, { today })),
    )

    // A settings file for the tests that open the diary as the app does.
    private val settingsFile = context.preferencesDataStoreFile("migration-test")
    private val settingsScope = CoroutineScope(Dispatchers.IO + Job())
    private val settings = PreferenceDataStoreFactory.create(scope = settingsScope) { settingsFile }

    private fun openAsTheAppDoes() =
        diaryDatabase(context, SettingsStore(settings) { syncFolderOf(settingsFile) }, file) { today }

    @Before fun startEmpty() {
        settingsFile.delete()
        context.deleteDatabase(file)
    }

    @After fun cleanUp() {
        runBlocking { settingsScope.coroutineContext.job.cancelAndJoin() }
        startEmpty()
    }

    private fun Cursor.rows(): Rows = use {
        generateSequence { if (moveToNext()) this else null }.map { row ->
            (0 until row.columnCount).associate { column ->
                row.getColumnName(column) to when (row.getType(column)) {
                    Cursor.FIELD_TYPE_NULL -> null
                    Cursor.FIELD_TYPE_INTEGER -> row.getLong(column)
                    Cursor.FIELD_TYPE_FLOAT -> row.getDouble(column)
                    else -> row.getString(column)
                }
            }
        }.toList()
    }

    /** What is in the database file, read without Room. */
    private fun <T> stored(read: (SQLiteDatabase) -> T): T =
        SQLiteDatabase.openDatabase(context.getDatabasePath(file).path, null, SQLiteDatabase.OPEN_READONLY).use(read)

    private fun SQLiteDatabase.rows(table: String) = rawQuery("SELECT * FROM $table ORDER BY 1", null).rows()

    private val version2Tables = listOf("food_entry", "exercise_entry", "saved_food", "goal_change")

    /** A diary as version 0.2.0 leaves it, with rows in every table. Returns them, table by table. */
    private fun createVersion2(goals: Map<LocalDate, Int> = mapOf(day.minusDays(40) to 2000, day to 1890)): Map<String, Rows> {
        helper.createDatabase(file, 2).use { db ->
            db.execSQL(
                "INSERT INTO food_entry (id, date, meal, name, unitKcal, amount, unit, kcal) VALUES " +
                    "(1, ${day.toEpochDay()}, 'BREAKFAST', 'Havregrynsgröt', 250, 1.5, 'PORTION', 375), " +
                    "(2, ${day.plusDays(1).toEpochDay()}, 'LUNCH', 'Köttbullar', 220, 180.0, 'GRAM', 396)",
            )
            db.execSQL(
                "INSERT INTO exercise_entry (id, date, name, minutes, kcal) VALUES " +
                    "(1, ${day.toEpochDay()}, 'Promenad', 45, 300), (5, ${day.plusDays(1).toEpochDay()}, 'Simning', NULL, 420)",
            )
            db.execSQL(
                "INSERT INTO saved_food (id, name, unitKcal, unit, amount, barcode, lastUsed) VALUES " +
                    "(1, 'Havregrynsgröt', 250, 'PORTION', 1.5, NULL, 1781500000000), " +
                    "(2, 'LingonGrova, Pågen', 266, 'GRAM', 36.0, '7311071330525', 1781600000000)",
            )
            for ((from, kcal) in goals) db.execSQL("INSERT INTO goal_change (fromDate, kcal) VALUES (${from.toEpochDay()}, $kcal)")
        }
        return stored { db -> version2Tables.associateWith { db.rows(it) } }
    }

    private fun migrateToVersion3(): Map<String, Rows> {
        helper.runMigrationsAndValidate(file, 3, true).close()
        return stored { db -> (version2Tables + "weight_entry").associateWith { db.rows(it) } }
    }

    private fun weightRow(date: LocalDate, kg: Double) = mapOf("date" to date.toEpochDay(), "kg" to kg)

    @Test fun entriesFromTheFirstVersionBecomePortions() = runBlocking {
        helper.createDatabase(file, 1).use {
            it.execSQL("INSERT INTO food_entry VALUES (1, ${day.toEpochDay()}, 'LUNCH', 'Soup', 250, 1.5, 375)")
            it.execSQL("INSERT INTO saved_food VALUES (1, 'Soup', 250, 7)")
            it.execSQL("INSERT INTO goal_change VALUES (${day.toEpochDay()}, 2000)")
        }
        helper.runMigrationsAndValidate(file, 2, true).close()

        val database = openAsTheAppDoes()
        val entry = database.diary().foodOn(day).first().single()
        assertEquals(listOf<Any>("Soup", 250, 1.5, FoodUnit.PORTION, 375), entry.run { listOf(name, unitKcal, amount, unit, kcal) })
        val saved = database.diary().savedFoods().first().single()
        assertEquals(listOf<Any>("Soup", 250, FoodUnit.PORTION, 1.0), saved.run { listOf(name, unitKcal, unit, amount) })
        assertNull(saved.barcode)
        assertEquals(2000, database.diary().goalChanges().first().single().kcal)
        database.close()
    }

    @Test fun everyRowOfVersion2IsKeptAndTheWeightIsDatedTheLatestGoal() {
        val before = createVersion2()
        assertTrue(before.values.all { it.size == 2 })
        legacyWeight = { 82.5 }
        val after = migrateToVersion3()

        for ((table, rows) in before) {
            val columns = rows.first().keys
            assertEquals(table, rows, after.getValue(table).map { row -> row.filterKeys { it in columns } })
            val added = after.getValue(table).first().keys - columns
            assertEquals(table, if (table == "exercise_entry") setOf("activity", "kcalPerMinute") else emptySet(), added)
            assertTrue(table, after.getValue(table).all { row -> added.all { row[it] == null } })
        }
        assertEquals(listOf(weightRow(day, 82.5)), after.getValue("weight_entry"))
    }

    @Test fun everyRowOfVersion3IsKeptAndHasNoMacrosInVersion4() {
        createVersion2()
        legacyWeight = { 82.5 }
        val before = migrateToVersion3()
        helper.runMigrationsAndValidate(file, 4, true).close()
        val after = stored { db -> before.keys.associateWith { db.rows(it) } }

        val macros = setOf("unitProtein", "unitCarbs", "unitFat")
        for ((table, rows) in before) {
            val columns = rows.first().keys
            assertEquals(table, rows, after.getValue(table).map { row -> row.filterKeys { it in columns } })
            val added = after.getValue(table).first().keys - columns
            assertEquals(table, if (table == "food_entry" || table == "saved_food") macros else emptySet(), added)
            assertTrue(table, after.getValue(table).all { row -> added.all { row[it] == null } })
        }
    }

    @Test fun everyRowOfVersion4IsKeptInVersion5WhichHasEmptyRecipeTables() {
        createVersion2()
        legacyWeight = { 82.5 }
        migrateToVersion3()
        helper.runMigrationsAndValidate(file, 4, true).close()
        val tables = listOf("food_entry", "exercise_entry", "saved_food", "goal_change", "weight_entry")
        val before = stored { db -> tables.associateWith { db.rows(it) } }
        helper.runMigrationsAndValidate(file, 5, true).close()
        val after = stored { db -> (tables + listOf("recipe", "recipe_ingredient")).associateWith { db.rows(it) } }

        for (table in tables) assertEquals(table, before.getValue(table), after.getValue(table))
        assertTrue(before.getValue("food_entry").isNotEmpty())
        assertTrue(after.getValue("recipe").isEmpty())
        assertTrue(after.getValue("recipe_ingredient").isEmpty())
    }

    @Test fun everyRowOfVersion5IsKeptInVersion6AndCostsPointsAsCountedFromItsCalories() {
        createVersion2()
        legacyWeight = { 82.5 }
        migrateToVersion3()
        helper.runMigrationsAndValidate(file, 5, true).close()
        val tables = listOf("food_entry", "exercise_entry", "saved_food", "goal_change", "weight_entry", "recipe", "recipe_ingredient")
        val before = stored { db -> tables.associateWith { db.rows(it) } }
        helper.runMigrationsAndValidate(file, 6, true).close()
        val after = stored { db -> tables.associateWith { db.rows(it) } }

        val nutrients = setOf("unitSaturatedFat", "unitSugar", "unitFiber")
        val added = mapOf(
            "food_entry" to nutrients + "zeroPoint" + "pointsPerKcal",
            "saved_food" to nutrients + "zeroPoint" + "pointsPerKcal",
        )
        assertTrue(before.getValue("food_entry").isNotEmpty())
        for (table in tables) {
            val rows = before.getValue(table)
            if (rows.isEmpty()) continue
            val columns = rows.first().keys
            assertEquals(table, rows, after.getValue(table).map { row -> row.filterKeys { it in columns } })
            assertEquals(table, added[table].orEmpty(), after.getValue(table).first().keys - columns)
            // No food is free and none has figures that it did not have: the points are counted from the calories.
            for (row in after.getValue(table)) {
                if ("zeroPoint" in row) assertEquals(table, 0L, row["zeroPoint"])
                for (column in nutrients + "pointsPerKcal") if (column in row) assertEquals(table, null, row[column])
            }
        }
    }

    @Test fun theDiaryOfVersion2OpensInTheAppWithItsWeight() = runBlocking {
        createVersion2()
        settings.edit {
            it[stringPreferencesKey("sex")] = "MALE"
            it[doublePreferencesKey("weight_kg")] = 82.5
        }
        val store = SettingsStore(settings)

        var database = openAsTheAppDoes()
        assertEquals(listOf(WeightEntry(day, 82.5)), database.diary().weights().first())
        assertEquals(listOf("Promenad" to 45), database.diary().exerciseOn(day).first().map { it.name to it.minutes })
        assertNull(database.diary().exerciseOn(day).first().single().activity)
        // From here on the diary has the weight, and the settings file no longer does.
        assertNull(store.legacyWeightKg())
        assertEquals(Sex.MALE, store.settings.first().sex)

        // The user removes the weight. It does not come back, not even if the settings file had it once more.
        database.diary().deleteWeight(day)
        database.close()
        settings.edit { it[doublePreferencesKey("weight_kg")] = 82.5 }
        database = openAsTheAppDoes()
        assertTrue(database.diary().weights().first().isEmpty())
        assertNull(store.legacyWeightKg())
        database.close()
    }

    @Test fun aNewInstallationTakesNoWeightFromTheSettings() = runBlocking {
        settings.edit { it[doublePreferencesKey("weight_kg")] = 82.5 }
        val database = openAsTheAppDoes()
        assertTrue(database.diary().weights().first().isEmpty())
        database.close()
    }

    @Test fun withoutAGoalTheWeightIsDatedToday() {
        createVersion2(goals = emptyMap())
        legacyWeight = { 82.5 }
        assertEquals(listOf(weightRow(today, 82.5)), migrateToVersion3().getValue("weight_entry"))
    }

    @Test fun aGoalDatedAfterTodayDatesTheWeightToday() {
        createVersion2(goals = mapOf(day to 2000, today.plusDays(3) to 1890))
        legacyWeight = { 82.5 }
        assertEquals(listOf(weightRow(today, 82.5)), migrateToVersion3().getValue("weight_entry"))
    }

    @Test fun onlyAWeightThatTheAppAcceptsIsMoved() {
        for ((inSettings, inDiary) in listOf(null to null, 82.549 to 82.5, 29.9 to null, 400.0 to null, Double.NaN to null)) {
            val before = createVersion2()
            legacyWeight = { inSettings }
            val after = migrateToVersion3()
            assertEquals("$inSettings", listOfNotNull(inDiary?.let { weightRow(day, it) }), after.getValue("weight_entry"))
            assertEquals("$inSettings", before.getValue("goal_change"), after.getValue("goal_change"))
        }
    }

    @Test fun aMigrationThatIsCutOffLeavesVersion2AndIsRunAgain() {
        val before = createVersion2()
        fun tables() = stored { db ->
            db.rawQuery("SELECT name, sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY name", null).rows()
        }
        val tablesBefore = tables()

        legacyWeight = { throw IOException("the app is stopped while it reads the settings file") }
        assertThrows(IOException::class.java) { helper.runMigrationsAndValidate(file, 3, true) }
        assertEquals(2, stored { it.version })
        assertEquals(tablesBefore, tables())
        assertEquals(before, stored { db -> version2Tables.associateWith { db.rows(it) } })

        legacyWeight = { 82.5 }
        val after = migrateToVersion3()
        assertEquals(3, stored { it.version })
        assertEquals(listOf(weightRow(day, 82.5)), after.getValue("weight_entry"))
        assertEquals(before.getValue("food_entry"), after.getValue("food_entry"))
    }

    @Test fun thisPhoneWritesAFolderDownWhenItIsAsked() = runBlocking {
        // SettingsStore relies on it, for a settings file that a sudden shutdown right after a save does not take back.
        settings.edit { it[doublePreferencesKey("weight_kg")] = 82.5 }
        assertTrue(syncFolderOf(settingsFile))
    }
}
