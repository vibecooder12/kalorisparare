package com.kalorisparare.app.data

import androidx.room.Update
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.ProvidedAutoMigrationSpec
import androidx.room.Query
import androidx.room.RenameColumn
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.Macros
import com.kalorisparare.app.domain.Points
import kotlin.math.roundToInt
import com.kalorisparare.app.domain.UnitMacros
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

enum class Meal { BREAKFAST, LUNCH, DINNER, SNACK }

/**
 * @property unitKcal calories per portion, or per 100 g or ml, depending on [unit].
 * @property kcal total for the entry, calculated from [unitKcal] and [amount].
 * @property unitProtein grams of protein in as much as [unitKcal] applies to; likewise [unitCarbs] and [unitFat].
 *   Null when not given, as in every entry from before version 4.
 * @property unitSaturatedFat likewise, with [unitSugar] and [unitFiber]: what points are counted from. Null when not
 *   given, as in every entry from before version 6.
 * @property zeroPoint true for a food that costs no points.
 * @property pointsPerKcal set when the entry's points are given per calorie instead of counted from its figures: a
 *   dish from a recipe costs what its ingredients do.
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
    val unitProtein: Double? = null,
    val unitCarbs: Double? = null,
    val unitFat: Double? = null,
    val unitSaturatedFat: Double? = null,
    val unitSugar: Double? = null,
    val unitFiber: Double? = null,
    @ColumnInfo(defaultValue = "0") val zeroPoint: Boolean = false,
    val pointsPerKcal: Double? = null,
) {
    /** What is known of the food per portion or per 100 g or ml, or null when nothing was given. */
    val unitMacros: UnitMacros?
        get() = UnitMacros(unitProtein, unitCarbs, unitFat, unitSaturatedFat, unitSugar, unitFiber).orNull()

    /** The grams in the whole entry, or null when the entry has no macros. */
    val macros: Macros? get() = unitMacros?.takeIf { it.known }?.total(amount, unit)

    /** What the entry costs in points, before rounding. */
    val rawPoints: Double get() = Points.raw(kcal, unitMacros?.total(amount, unit), zeroPoint, pointsPerKcal)

    /** What the entry costs in points. */
    val points: Int get() = rawPoints.roundToInt()
}

/**
 * @property activity the id of the preset activity that the entry was made from. Null when the user typed the
 *   activity and its calories themselves.
 * @property kcalPerMinute the rate that the preset gave for the user's weight when the entry was made.
 */
@Entity(tableName = "exercise_entry", indices = [Index("date")])
data class ExerciseEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val name: String,
    val minutes: Int?,
    val kcal: Int,
    val activity: String? = null,
    val kcalPerMinute: Double? = null,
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
    val unitProtein: Double? = null,
    val unitCarbs: Double? = null,
    val unitFat: Double? = null,
    val unitSaturatedFat: Double? = null,
    val unitSugar: Double? = null,
    val unitFiber: Double? = null,
    @ColumnInfo(defaultValue = "0") val zeroPoint: Boolean = false,
    val pointsPerKcal: Double? = null,
) {
    val unitMacros: UnitMacros?
        get() = UnitMacros(unitProtein, unitCarbs, unitFat, unitSaturatedFat, unitSugar, unitFiber).orNull()
}

/**
 * A dish that the user has put together from ingredients, to log by the portion or by weight.
 *
 * @property name what the user calls it. Empty until they have typed one.
 * @property portions how many portions the whole dish makes.
 * @property cookedGrams what the finished dish weighs, if the user has said so. Without it, the dish weighs what
 *   its ingredients do, when they are all given by weight.
 */
@Entity(tableName = "recipe")
data class Recipe(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val portions: Double = 1.0,
    val cookedGrams: Double? = null,
)

/** One ingredient of a [Recipe], with the same figures as a diary entry of that food. */
@Entity(tableName = "recipe_ingredient", indices = [Index("recipeId")])
data class RecipeIngredient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val name: String,
    val unitKcal: Int,
    val amount: Double,
    val unit: FoodUnit,
    val kcal: Int,
    val unitProtein: Double? = null,
    val unitCarbs: Double? = null,
    val unitFat: Double? = null,
    val unitSaturatedFat: Double? = null,
    val unitSugar: Double? = null,
    val unitFiber: Double? = null,
    @ColumnInfo(defaultValue = "0") val zeroPoint: Boolean = false,
) {
    val unitMacros: UnitMacros?
        get() = UnitMacros(unitProtein, unitCarbs, unitFat, unitSaturatedFat, unitSugar, unitFiber).orNull()

    /** The grams in the ingredient, or null when it has no macros. */
    val macros: Macros? get() = unitMacros?.takeIf { it.known }?.total(amount, unit)

    /** What the ingredient costs in points, before rounding. */
    val rawPoints: Double get() = Points.raw(kcal, unitMacros?.total(amount, unit), zeroPoint, null)
}

@Entity(tableName = "goal_change")
data class GoalChangeRow(@PrimaryKey val fromDate: LocalDate, val kcal: Int)

/** What the user weighed on a day. [kg] has one decimal, see [loggedKg]. */
@Entity(tableName = "weight_entry")
data class WeightEntry(@PrimaryKey val date: LocalDate, val kg: Double)

/**
 * [kg] as the diary keeps a weight: with one decimal, the way a scale shows it. Null if it is not a weight that the
 * app accepts, which is 30 to 350 kg as in the goal form.
 */
fun loggedKg(kg: Double): Double? {
    if (kg !in GoalCalculator.weightRange) return null
    // Rounded as the number is written, so that 82.55 becomes 82.6. Its binary value lies just below, at 82.5499...
    return BigDecimal.valueOf(kg).setScale(1, RoundingMode.HALF_UP).toDouble()
}

data class DayTotal(val date: LocalDate, val kcal: Int)

class Converters {
    @TypeConverter fun toEpochDay(date: LocalDate): Long = date.toEpochDay()
    @TypeConverter fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
}

@Dao
interface DiaryDao {
    @Query("SELECT * FROM food_entry WHERE date = :date ORDER BY id")
    fun foodOn(date: LocalDate): Flow<List<FoodEntry>>

    @Query("SELECT * FROM food_entry WHERE date BETWEEN :from AND :to ORDER BY id")
    fun foodBetween(from: LocalDate, to: LocalDate): Flow<List<FoodEntry>>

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

    /**
     * The entry made last of each preset activity, and of each activity name that the user typed themselves, the
     * newest first. Typed names that differ in upper and lower case only are different names here.
     */
    @Query(
        "SELECT * FROM exercise_entry WHERE id IN (" +
            "SELECT MAX(id) FROM exercise_entry GROUP BY activity, CASE WHEN activity IS NULL THEN name END" +
            ") ORDER BY id DESC",
    )
    fun latestOfEachExercise(): Flow<List<ExerciseEntry>>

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
                unitProtein = entry.unitProtein,
                unitCarbs = entry.unitCarbs,
                unitFat = entry.unitFat,
                unitSaturatedFat = entry.unitSaturatedFat,
                unitSugar = entry.unitSugar,
                unitFiber = entry.unitFiber,
                zeroPoint = entry.zeroPoint,
                pointsPerKcal = entry.pointsPerKcal,
            ),
        )
    }

    @Query("SELECT * FROM goal_change ORDER BY fromDate")
    fun goalChanges(): Flow<List<GoalChangeRow>>

    @Query("SELECT * FROM goal_change ORDER BY fromDate")
    suspend fun goalChangesNow(): List<GoalChangeRow>

    @Upsert suspend fun upsertGoal(goal: GoalChangeRow)

    @Query("SELECT * FROM weight_entry ORDER BY date")
    fun weights(): Flow<List<WeightEntry>>

    /** The weight of the last day that has one. */
    @Query("SELECT * FROM weight_entry ORDER BY date DESC LIMIT 1")
    fun latestWeight(): Flow<WeightEntry?>

    @Query("SELECT * FROM weight_entry ORDER BY date DESC LIMIT 1")
    suspend fun latestWeightNow(): WeightEntry?

    @Upsert suspend fun upsertWeight(entry: WeightEntry)

    @Query("DELETE FROM weight_entry WHERE date = :date")
    suspend fun deleteWeight(date: LocalDate)

    @Query("SELECT * FROM recipe ORDER BY id DESC")
    fun recipes(): Flow<List<Recipe>>

    @Query("SELECT * FROM recipe_ingredient ORDER BY id")
    fun ingredients(): Flow<List<RecipeIngredient>>

    /** A recipe that was started and left empty: without a name and without ingredients. */
    @Query("SELECT id FROM recipe WHERE name = '' AND id NOT IN (SELECT recipeId FROM recipe_ingredient) LIMIT 1")
    suspend fun emptyRecipeId(): Long?

    /** Returns the id of the new recipe. */
    @Insert suspend fun insertRecipe(recipe: Recipe): Long

    @Update suspend fun updateRecipe(recipe: Recipe)

    @Query("DELETE FROM recipe WHERE id = :id")
    suspend fun deleteRecipeRow(id: Long)

    @Query("DELETE FROM recipe_ingredient WHERE recipeId = :recipeId")
    suspend fun deleteIngredientsOf(recipeId: Long)

    @Query("SELECT * FROM recipe_ingredient WHERE id = :id")
    suspend fun ingredient(id: Long): RecipeIngredient?

    @Upsert suspend fun upsertIngredient(ingredient: RecipeIngredient)

    @Query("DELETE FROM recipe_ingredient WHERE id = :id")
    suspend fun deleteIngredient(id: Long)

    /** Takes a recipe away together with its ingredients. */
    @Transaction
    suspend fun deleteRecipe(id: Long) {
        deleteIngredientsOf(id)
        deleteRecipeRow(id)
    }

    /** Puts a recipe back as it was, ingredients and all, for undo. */
    @Transaction
    suspend fun restoreRecipe(recipe: Recipe, ingredients: List<RecipeIngredient>) {
        insertRecipe(recipe)
        ingredients.forEach { upsertIngredient(it) }
    }

    /** Applies [goal] from its day on. The [weight] it was worked out from is logged with it, if it is a new one. */
    @Transaction
    suspend fun saveGoal(goal: GoalChangeRow, weight: WeightEntry?) {
        if (weight != null && weight.kg != latestWeightNow()?.kg) upsertWeight(weight)
        upsertGoal(goal)
    }
}

/** Version 2 counts foods in grams and milliliters too, not only in portions. */
@RenameColumn(tableName = "food_entry", fromColumnName = "kcalPerPortion", toColumnName = "unitKcal")
@RenameColumn(tableName = "food_entry", fromColumnName = "portions", toColumnName = "amount")
@RenameColumn(tableName = "saved_food", fromColumnName = "kcalPerPortion", toColumnName = "unitKcal")
class UnitsMigration : AutoMigrationSpec

/**
 * Version 3 has a table of weights, and exercise entries remember the preset activity they were made from.
 *
 * Until then the user's weight was a field of the goal form, kept in the settings file. It becomes the first row of
 * the new table, dated the day the goal was last saved, which is when the user last stated it. This is part of the
 * migration, so it happens once, together with the new table or not at all: not again after the user has removed
 * their weights, and never in a new installation, which starts at version 3.
 *
 * @param legacyWeightKg reads the weight in the settings file, null if there is none. If it throws, the migration
 *   is undone and tried again the next time the database is opened.
 * @param today the date for the weight when no goal has been saved.
 */
@ProvidedAutoMigrationSpec
class WeightsMigration(
    private val legacyWeightKg: () -> Double?,
    private val today: () -> LocalDate = LocalDate::now,
) : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        val kg = legacyWeightKg()?.let(::loggedKg) ?: return
        val today = today().toEpochDay()
        val goalSaved = connection.prepare("SELECT MAX(fromDate) FROM goal_change").use { latest ->
            if (latest.step() && !latest.isNull(0)) latest.getLong(0) else today
        }
        connection.prepare("INSERT INTO weight_entry (date, kg) VALUES (?, ?)").use { insert ->
            // Never later than today, in case the phone's clock was ahead when the goal was saved: a weight dated
            // in the future would stay the current weight whatever the user logs.
            insert.bindLong(1, minOf(goalSaved, today))
            insert.bindDouble(2, kg)
            insert.step()
        }
    }
}

@Database(
    entities = [
        FoodEntry::class, ExerciseEntry::class, SavedFood::class, GoalChangeRow::class, WeightEntry::class,
        Recipe::class, RecipeIngredient::class,
    ],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = UnitsMigration::class),
        AutoMigration(from = 2, to = 3, spec = WeightsMigration::class),
        // Version 4 adds protein, carbohydrates and fat to diary entries and saved foods. Older rows have none.
        AutoMigration(from = 3, to = 4),
        // Version 5 has recipes and their ingredients, in two new tables.
        AutoMigration(from = 4, to = 5),
        // Version 6 adds what points are counted from: saturated fat, sugar and fibre, and whether a food is free.
        AutoMigration(from = 5, to = 6),
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun diary(): DiaryDao
}
