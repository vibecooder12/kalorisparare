package com.kalorisparare.app.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RenameColumn
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import com.kalorisparare.app.domain.FoodUnit
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

enum class Meal { BREAKFAST, LUNCH, DINNER, SNACK }

/**
 * @property unitKcal calories per portion, or per 100 g or ml, depending on [unit].
 * @property kcal total for the entry, calculated from [unitKcal] and [amount].
 */
@Entity(tableName = "food_entry", indices = [Index("date")])
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val meal: Meal,
    val name: String,
    val unitKcal: Int,
    val amount: Double,
    @ColumnInfo(defaultValue = "PORTION") val unit: FoodUnit,
    val kcal: Int,
)

@Entity(tableName = "exercise_entry", indices = [Index("date")])
data class ExerciseEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val name: String,
    val minutes: Int?,
    val kcal: Int,
)

/**
 * @property amount the amount used last, offered again next time.
 * @property barcode normalized with [com.kalorisparare.app.domain.normalizeBarcode].
 */
@Entity(tableName = "saved_food", indices = [Index("name", unique = true), Index("barcode", unique = true)])
data class SavedFood(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val unitKcal: Int,
    @ColumnInfo(defaultValue = "PORTION") val unit: FoodUnit,
    @ColumnInfo(defaultValue = "1") val amount: Double,
    val barcode: String?,
    val lastUsed: Long,
)

@Entity(tableName = "goal_change")
data class GoalChangeRow(@PrimaryKey val fromDate: LocalDate, val kcal: Int)

data class DayTotal(val date: LocalDate, val kcal: Int)

class Converters {
    @TypeConverter fun toEpochDay(date: LocalDate): Long = date.toEpochDay()
    @TypeConverter fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
}

@Dao
interface DiaryDao {
    @Query("SELECT * FROM food_entry WHERE date = :date ORDER BY id")
    fun foodOn(date: LocalDate): Flow<List<FoodEntry>>

    @Query("SELECT * FROM exercise_entry WHERE date = :date ORDER BY id")
    fun exerciseOn(date: LocalDate): Flow<List<ExerciseEntry>>

    @Query("SELECT date, SUM(kcal) AS kcal FROM food_entry WHERE date BETWEEN :from AND :to GROUP BY date")
    fun foodTotals(from: LocalDate, to: LocalDate): Flow<List<DayTotal>>

    @Query("SELECT date, SUM(kcal) AS kcal FROM exercise_entry WHERE date BETWEEN :from AND :to GROUP BY date")
    fun exerciseTotals(from: LocalDate, to: LocalDate): Flow<List<DayTotal>>

    @Upsert suspend fun upsertFood(entry: FoodEntry)
    @Delete suspend fun deleteFood(entry: FoodEntry)
    @Upsert suspend fun upsertExercise(entry: ExerciseEntry)
    @Delete suspend fun deleteExercise(entry: ExerciseEntry)

    @Query("SELECT * FROM saved_food ORDER BY lastUsed DESC")
    fun savedFoods(): Flow<List<SavedFood>>

    @Insert suspend fun insertSaved(food: SavedFood)

    @Query("SELECT * FROM saved_food WHERE name = :name")
    suspend fun savedByName(name: String): SavedFood?

    @Query("SELECT * FROM saved_food WHERE barcode = :barcode")
    suspend fun savedByBarcode(barcode: String): SavedFood?

    @Query("DELETE FROM saved_food WHERE name = :name OR barcode = :barcode")
    suspend fun deleteSavedMatching(name: String, barcode: String?)

    @Query("UPDATE saved_food SET lastUsed = :now, amount = :amount WHERE name = :name AND unit = :unit")
    suspend fun touchSaved(name: String, unit: FoodUnit, amount: Double, now: Long)

    @Delete suspend fun deleteSaved(food: SavedFood)

    /**
     * Saves the diary entry. If [remember] is set, it also becomes a reusable food, replacing one with the same
     * name or [barcode].
     */
    @Transaction
    suspend fun logFood(entry: FoodEntry, remember: Boolean, barcode: String?, now: Long) {
        upsertFood(entry)
        if (!remember) {
            touchSaved(entry.name, entry.unit, entry.amount, now)
            return
        }
        val knownBarcode = barcode ?: savedByName(entry.name)?.barcode
        deleteSavedMatching(entry.name, knownBarcode)
        insertSaved(
            SavedFood(
                name = entry.name,
                unitKcal = entry.unitKcal,
                unit = entry.unit,
                amount = entry.amount,
                barcode = knownBarcode,
                lastUsed = now,
            ),
        )
    }

    @Query("SELECT * FROM goal_change ORDER BY fromDate")
    fun goalChanges(): Flow<List<GoalChangeRow>>

    @Upsert suspend fun upsertGoal(goal: GoalChangeRow)
}

/** Version 2 counts foods in grams and milliliters too, not only in portions. */
@RenameColumn(tableName = "food_entry", fromColumnName = "kcalPerPortion", toColumnName = "unitKcal")
@RenameColumn(tableName = "food_entry", fromColumnName = "portions", toColumnName = "amount")
@RenameColumn(tableName = "saved_food", fromColumnName = "kcalPerPortion", toColumnName = "unitKcal")
class UnitsMigration : AutoMigrationSpec

@Database(
    entities = [FoodEntry::class, ExerciseEntry::class, SavedFood::class, GoalChangeRow::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2, spec = UnitsMigration::class)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun diary(): DiaryDao
}
