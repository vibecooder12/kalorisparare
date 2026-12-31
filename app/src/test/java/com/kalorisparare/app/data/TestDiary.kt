package com.kalorisparare.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.normalizeBarcode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import com.kalorisparare.app.domain.Counting
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The app's [Repository] for tests that run without a phone: the real class, on a diary and a settings file that
 * exist in memory only, and with food sources that answer without a network.
 *
 *     val diary = TestDiary()
 *     diary.repository.saveWeight(diary.day, 82.5)
 *     diary.day = diary.day.plusDays(1)                  // the next day
 *     diary.dao.failure = IOException("no space left")   // from now on the phone's storage is full
 *     diary.openFoodFacts.status = 503                   // and the service is down
 *
 * A ViewModel under test is given [repository] and, if it asks what day it is, [today].
 */
class TestDiary private constructor(private val phone: Phone) {
    constructor(day: LocalDate = LocalDate.of(2026, 6, 15)) : this(Phone(day))

    private class Phone(var day: LocalDate) {
        val dao = InMemoryDiaryDao()
        val settingsFile = InMemoryPreferences()
        val openFoodFacts = CannedOpenFoodFacts()
        val counting = MutableStateFlow(Counting.CALORIES)
    }

    /** What the user counts in. A test sets it to points to see the diary in those. */
    var counting: Counting
        get() = phone.counting.value
        set(value) { phone.counting.value = value }

    /** The day it is. A test changes it to let time pass. */
    var day: LocalDate
        get() = phone.day
        set(value) { phone.day = value }

    /** What day it is, as the function that the app hands around: [repository] has this one. */
    val today: () -> LocalDate = { phone.day }

    val dao: InMemoryDiaryDao get() = phone.dao
    val settingsFile: InMemoryPreferences get() = phone.settingsFile
    val openFoodFacts: CannedOpenFoodFacts get() = phone.openFoodFacts

    val repository = Repository(
        dao,
        SettingsStore(settingsFile, settingsFile::toStorage),
        SwedishFoods { SWEDISH_FOODS.byteInputStream() },
        OpenFoodFacts(openFoodFacts::get),
        today,
        counting = phone.counting,
    )

    /** The app after it was closed and opened again: a new [repository] on everything that was stored. */
    fun restarted() = TestDiary(phone)

    /**
     * The app after the phone lost its power and was started again. The diary has everything it was given, as the
     * database writes each change down at once. The settings file is the one that was written down last.
     */
    fun afterPowerCut(): TestDiary {
        settingsFile.powerCut()
        return restarted()
    }
}

/** The Swedish food list of the tests, in the format of livsmedel.tsv: number, Swedish name, English name, kcal. */
const val SWEDISH_FOODS = "1\tHavregryn fullkorn\tRolled oats wholegrain\t375\n" +
    "2\tKöttbullar stekta\tMeatballs fried\t228\n" +
    "3\tFilmjölk fett 3%\tSoured milk fat 3%\t56\n" +
    "4\tKnäckebröd råg\tCrispbread rye\t334\n"

/**
 * The diary without a database. It answers as the queries of [DiaryDao] do, which DiaryDaoTest runs for real on a
 * device. Made for tests in which one thing happens at a time.
 */
class InMemoryDiaryDao : DiaryDao {
    private data class Tables(
        val food: List<FoodEntry> = emptyList(),
        val exercise: List<ExerciseEntry> = emptyList(),
        val saved: List<SavedFood> = emptyList(),
        val goals: List<GoalChangeRow> = emptyList(),
        val weights: List<WeightEntry> = emptyList(),
        // The highest id each table has given out. As in the database, a removed row's id is not used again.
        val foodId: Long = 0,
        val exerciseId: Long = 0,
        val savedId: Long = 0,
        val recipes: List<Recipe> = emptyList(),
        val ingredients: List<RecipeIngredient> = emptyList(),
        val recipeId: Long = 0,
        val ingredientId: Long = 0,
    )

    private val stored = MutableStateFlow(Tables())
    private var transaction: Tables? = null

    /** Set it to let every change fail from now on, as it does when the phone's storage is full. */
    var failure: Exception? = null

    /** What is stored, table by table, in no particular order. */
    val foodEntries: List<FoodEntry> get() = stored.value.food
    val exerciseEntries: List<ExerciseEntry> get() = stored.value.exercise
    val savedFoodRows: List<SavedFood> get() = stored.value.saved
    val goalRows: List<GoalChangeRow> get() = stored.value.goals
    val weightRows: List<WeightEntry> get() = stored.value.weights
    val recipeRows: List<Recipe> get() = stored.value.recipes
    val ingredientRows: List<RecipeIngredient> get() = stored.value.ingredients

    private fun <T> watch(select: Tables.() -> T): Flow<T> = stored.map { it.select() }.distinctUntilChanged()

    private fun <T> read(select: Tables.() -> T): T = (transaction ?: stored.value).select()

    private fun change(change: Tables.() -> Tables) {
        failure?.let { throw it }
        val after = (transaction ?: stored.value).change()
        if (transaction != null) transaction = after else stored.value = after
    }

    /** As in the database: the changes show all at once, and none of them if one fails. */
    private suspend fun <T> inTransaction(block: suspend () -> T): T {
        transaction = stored.value
        try {
            return block().also { stored.value = checkNotNull(transaction) }
        } finally {
            transaction = null
        }
    }

    override fun foodOn(date: LocalDate) = watch { food.filter { it.date == date }.sortedBy { it.id } }

    override fun foodBetween(from: LocalDate, to: LocalDate) =
        watch { food.filter { it.date in from..to }.sortedBy { it.id } }

    override fun exerciseOn(date: LocalDate) = watch { exercise.filter { it.date == date }.sortedBy { it.id } }

    override fun foodTotals(from: LocalDate, to: LocalDate) =
        watch { totals(food.filter { it.date in from..to }.map { it.date to it.kcal }) }

    override fun exerciseTotals(from: LocalDate, to: LocalDate) =
        watch { totals(exercise.filter { it.date in from..to }.map { it.date to it.kcal }) }

    private fun totals(entries: List<Pair<LocalDate, Int>>) =
        entries.groupBy({ it.first }, { it.second }).map { (date, kcal) -> DayTotal(date, kcal.sum()) }

    override suspend fun upsertFood(entry: FoodEntry) = change {
        val id = if (entry.id == 0L) foodId + 1 else entry.id
        copy(food = food.filterNot { it.id == id } + entry.copy(id = id), foodId = maxOf(foodId, id))
    }

    override suspend fun deleteFood(entry: FoodEntry) = change { copy(food = food.filterNot { it.id == entry.id }) }

    override suspend fun upsertExercise(entry: ExerciseEntry) = change {
        val id = if (entry.id == 0L) exerciseId + 1 else entry.id
        copy(exercise = exercise.filterNot { it.id == id } + entry.copy(id = id), exerciseId = maxOf(exerciseId, id))
    }

    override suspend fun deleteExercise(entry: ExerciseEntry) =
        change { copy(exercise = exercise.filterNot { it.id == entry.id }) }

    override fun latestOfEachExercise() = watch {
        exercise.groupBy { it.activity to it.name.takeIf { _ -> it.activity == null } }
            .map { (_, entries) -> entries.maxBy { it.id } }
            .sortedByDescending { it.id }
    }

    override fun savedFoods() = watch { saved.sortedByDescending { it.lastUsed } }

    override suspend fun insertSaved(food: SavedFood) = change {
        val id = if (food.id == 0L) savedId + 1 else food.id
        check(saved.none { it.id == id }) { "UNIQUE constraint failed: saved_food.id" }
        check(saved.none { it.name sameAs food.name }) { "UNIQUE constraint failed: saved_food.name" }
        check(food.barcode == null || saved.none { it.barcode == food.barcode }) {
            "UNIQUE constraint failed: saved_food.barcode"
        }
        copy(saved = saved + food.copy(id = id), savedId = maxOf(savedId, id))
    }

    override suspend fun savedByName(name: String) = read { saved.firstOrNull { it.name sameAs name } }

    override suspend fun savedByBarcode(barcode: String) = read { saved.firstOrNull { it.barcode == barcode } }

    override suspend fun deleteSavedMatching(name: String, barcode: String?) = change {
        copy(saved = saved.filterNot { it.name sameAs name || (barcode != null && it.barcode == barcode) })
    }

    override suspend fun touchSaved(name: String, unit: FoodUnit, amount: Double, now: Long) = change {
        copy(saved = saved.map { if (it.name sameAs name && it.unit == unit) it.copy(lastUsed = now, amount = amount) else it })
    }

    override suspend fun deleteSaved(food: SavedFood) = change { copy(saved = saved.filterNot { it.id == food.id }) }

    override suspend fun logFood(entry: FoodEntry, remember: Boolean, barcode: String?, now: Long) =
        inTransaction { super.logFood(entry, remember, barcode, now) }

    override fun goalChanges() = watch { goals.sortedBy { it.fromDate } }

    override suspend fun goalChangesNow() = read { goals.sortedBy { it.fromDate } }

    override suspend fun upsertGoal(goal: GoalChangeRow) =
        change { copy(goals = goals.filterNot { it.fromDate == goal.fromDate } + goal) }

    override fun recipes() = watch { recipes.sortedByDescending { it.id } }

    override fun ingredients() = watch { ingredients.sortedBy { it.id } }

    override suspend fun emptyRecipeId() =
        read { recipes.firstOrNull { r -> r.name.isEmpty() && ingredients.none { it.recipeId == r.id } }?.id }

    override suspend fun insertRecipe(recipe: Recipe): Long {
        change {
            val id = if (recipe.id == 0L) recipeId + 1 else recipe.id
            copy(recipes = recipes + recipe.copy(id = id), recipeId = maxOf(recipeId, id))
        }
        return read { if (recipe.id == 0L) recipeId else recipe.id }
    }

    override suspend fun updateRecipe(recipe: Recipe) =
        change { copy(recipes = recipes.map { if (it.id == recipe.id) recipe else it }) }

    override suspend fun deleteRecipeRow(id: Long) = change { copy(recipes = recipes.filterNot { it.id == id }) }

    override suspend fun deleteIngredientsOf(recipeId: Long) =
        change { copy(ingredients = ingredients.filterNot { it.recipeId == recipeId }) }

    override suspend fun ingredient(id: Long) = read { ingredients.firstOrNull { it.id == id } }

    override suspend fun upsertIngredient(ingredient: RecipeIngredient) = change {
        val id = if (ingredient.id == 0L) ingredientId + 1 else ingredient.id
        copy(ingredients = ingredients.filterNot { it.id == id } + ingredient.copy(id = id), ingredientId = maxOf(ingredientId, id))
    }

    override suspend fun deleteIngredient(id: Long) = change { copy(ingredients = ingredients.filterNot { it.id == id }) }

    override suspend fun deleteRecipe(id: Long) = inTransaction { super.deleteRecipe(id) }

    override suspend fun restoreRecipe(recipe: Recipe, ingredients: List<RecipeIngredient>) =
        inTransaction { super.restoreRecipe(recipe, ingredients) }

    override fun weights() = watch { weights.sortedBy { it.date } }

    override fun latestWeight() = watch { weights.maxByOrNull { it.date } }

    override suspend fun latestWeightNow() = read { weights.maxByOrNull { it.date } }

    override suspend fun upsertWeight(entry: WeightEntry) =
        change { copy(weights = weights.filterNot { it.date == entry.date } + entry) }

    override suspend fun deleteWeight(date: LocalDate) = change { copy(weights = weights.filterNot { it.date == date }) }

    override suspend fun saveGoal(goal: GoalChangeRow, weight: WeightEntry?) =
        inTransaction { super.saveGoal(goal, weight) }

    /** As the database compares the names of saved foods: only A to Z ignore case, so "Ägg" and "ägg" differ. */
    private infix fun String.sameAs(other: String): Boolean {
        fun String.folded() = map { if (it in 'A'..'Z') it.lowercaseChar() else it }
        return folded() == other.folded()
    }
}

/** The settings file without a file. */
class InMemoryPreferences : DataStore<Preferences> {
    private val stored = MutableStateFlow(emptyPreferences())
    private val writing = Mutex()

    /** Set it to let every write fail from now on, as it does when the phone's storage is full. */
    var failure: IOException? = null

    /** What is stored. */
    val now: Preferences get() = stored.value

    /** What a sudden shutdown leaves of it: the file as it was when [toStorage] was called last. */
    var onStorage: Preferences = emptyPreferences()
        private set

    /** Has the phone write the file down as it is now. */
    fun toStorage() {
        onStorage = stored.value
    }

    /** The phone loses its power: every write since the last [toStorage] is gone. */
    fun powerCut() {
        stored.value = onStorage
    }

    override val data: Flow<Preferences> = stored

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = writing.withLock {
        val changed = transform(stored.value).toPreferences()
        failure?.let { throw it }
        changed.also { stored.value = it }
    }
}

/**
 * Open Food Facts without the network. A search finds every one of [products] that has calories, whatever is
 * searched for, and a barcode finds the product that has it.
 */
class CannedOpenFoodFacts {
    var products = listOf(
        Product("LingonGrova Pågen", 266, servingAmount = 36.0, packageAmount = 500.0, barcode = "7311071330525"),
        Product("Mellanmjölk Arla", 46, FoodUnit.MILLILITER, packageAmount = 1000.0, barcode = "7310865004703"),
    )

    /** The HTTP status of every answer. With 404 nothing is found, and any other than 200 is a service out of order. */
    var status = 200

    /** The addresses that the app has asked for, in order. One search asks more than once. */
    val asked: MutableList<String> = CopyOnWriteArrayList()

    fun get(url: String): HttpResult {
        asked += url
        if (status != 200) return HttpResult(status, "")
        if ("/search?" in url) {
            return HttpResult(200, JSONObject().put("hits", JSONArray(products.map { it.toJson() })).toString())
        }
        val barcode = normalizeBarcode(url.substringAfter("/product/").substringBefore(".json"))
        val product = products.firstOrNull { it.barcode == barcode } ?: return HttpResult(404, "")
        return HttpResult(200, JSONObject().put("status", 1).put("product", product.toJson()).toString())
    }

    /** As the service writes a product, with what [parseProduct] reads. */
    private fun Product.toJson() = JSONObject()
        .put("code", barcode)
        .put("product_name", name)
        .put("nutriments", JSONObject().put("energy-kcal_100g", kcalPer100))
        .put("product_quantity_unit", if (unit == FoodUnit.MILLILITER) "ml" else "g")
        .put("serving_quantity", servingAmount)
        .put("product_quantity", packageAmount)
        .put("countries_tags", JSONArray(listOf(if (soldInSweden) "en:sweden" else "en:france")))
}
