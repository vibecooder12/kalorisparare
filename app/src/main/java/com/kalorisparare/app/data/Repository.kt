package com.kalorisparare.app.data

import com.kalorisparare.app.domain.RecipeWithIngredients
import com.kalorisparare.app.domain.DaySummary
import com.kalorisparare.app.domain.FEVER_STREAK_DAYS
import com.kalorisparare.app.domain.withFever
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.GoalChange
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.SuggestedGoal
import com.kalorisparare.app.domain.goalOn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** How many activities [Repository.recentExercises] offers at most. */
private const val RECENT_EXERCISES = 8

/** @param today the date of today, asked for every time it is needed. */
class Repository(
    private val dao: DiaryDao,
    private val store: SettingsStore,
    private val swedishFoods: SwedishFoods,
    private val openFoodFacts: OpenFoodFacts,
    private val today: () -> LocalDate = LocalDate::now,
    /** The developer's switch: while true, today is a fever day whatever came before it. */
    private val feverTest: Flow<Boolean> = flowOf(false),
) {
    // A goal is saved in several writes, see saveGoal. Held while that goes on, and while something is read that
    // must not come from the middle of it.
    private val goalSave = Mutex()

    /** The goal form as it was saved. Its weight is the user's current one: the latest logged, null before that. */
    val settings: Flow<GoalSettings> =
        combine(store.settings, dao.latestWeight().afterInterruptedSave()) { settings, weight ->
            settings.copy(weightKg = weight?.kg)
        }

    val savedFoods: Flow<List<SavedFood>> = dao.savedFoods()

    /** Every goal the user has saved, oldest first. [goalOn] tells which of them applies on a day. */
    val goalChanges: Flow<List<GoalChange>> = dao.goalChanges().afterInterruptedSave().map { it.toGoalChanges() }

    /**
     * The goal that the app suggests today, when the user follows the suggestion and it is another goal than the one
     * in force: a new weight or a new year has moved it. Null otherwise. The goal never changes by itself: the user
     * takes the suggestion over with [saveGoal], and it applies from that day.
     */
    val suggestionToConfirm: Flow<SuggestedGoal?> =
        merge(store.settings, dao.latestWeight().afterInterruptedSave(), dao.goalChanges().afterInterruptedSave())
            .conflate()
            .map { suggestionNow() }
            .distinctUntilChanged()

    /** The weights the user has logged, at most one a day, oldest first. */
    val weights: Flow<List<WeightEntry>> = dao.weights().afterInterruptedSave()

    /**
     * What the user has trained lately, for doing it again: the entry made last of each preset activity and of each
     * activity they named themselves, the newest first. Typed names are one activity whatever their upper and lower
     * case and the spaces around them.
     */
    val recentExercises: Flow<List<ExerciseEntry>> = dao.latestOfEachExercise().map { entries ->
        entries.distinctBy { it.activity?.let { id -> "preset" to id } ?: ("typed" to it.name.trim().lowercase()) }
            .take(RECENT_EXERCISES)
    }

    fun foodOn(date: LocalDate) = dao.foodOn(date)
    fun exerciseOn(date: LocalDate) = dao.exerciseOn(date)

    /**
     * One summary per day in the range, oldest first, including days without entries. Fever days have their bonus:
     * to know them, the days before the range are read too.
     */
    fun summaries(from: LocalDate, to: LocalDate): Flow<List<DaySummary>> {
        val first = from.minusDays(FEVER_STREAK_DAYS.toLong())
        return combine(
            dao.foodTotals(first, to),
            dao.exerciseTotals(first, to),
            goalChanges,
            settings,
            feverTest,
        ) { food, exercise, goals, settings, feverTest ->
            val eaten = food.associate { it.date to it.kcal }
            val burned = exercise.associate { it.date to it.kcal }
            generateSequence(first) { it.plusDays(1) }.takeWhile { it <= to }.map { day ->
                DaySummary(
                    date = day,
                    eaten = eaten[day] ?: 0,
                    burned = burned[day] ?: 0,
                    goal = goals.goalOn(day),
                    exerciseAddsToBudget = settings.exerciseAddsToBudget,
                )
            }.toList().withFever(forced = today().takeIf { feverTest }).drop(FEVER_STREAK_DAYS)
        }
    }

    /** Foods from the bundled Swedish list; works offline. */
    suspend fun searchSwedishFoods(query: String, inEnglish: Boolean) = swedishFoods.search(query, inEnglish)

    /** @throws java.io.IOException if the service can't be reached. */
    suspend fun searchProducts(query: String): List<Product> = openFoodFacts.search(query)

    suspend fun savedByBarcode(barcode: String): SavedFood? = dao.savedByBarcode(barcode)

    /** @throws java.io.IOException if the service can't be reached. */
    suspend fun productByBarcode(barcode: String): Product? = openFoodFacts.product(barcode)

    suspend fun logFood(entry: FoodEntry, remember: Boolean, barcode: String?) =
        dao.logFood(entry, remember, barcode, System.currentTimeMillis())

    suspend fun restoreFood(entry: FoodEntry) = dao.upsertFood(entry)
    suspend fun deleteFood(entry: FoodEntry) = dao.deleteFood(entry)
    suspend fun saveExercise(entry: ExerciseEntry) = dao.upsertExercise(entry)
    suspend fun deleteExercise(entry: ExerciseEntry) = dao.deleteExercise(entry)
    suspend fun deleteSavedFood(food: SavedFood) = dao.deleteSaved(food)

    /** The user's recipes with their ingredients, the newest first. */
    val recipes: Flow<List<RecipeWithIngredients>> = combine(dao.recipes(), dao.ingredients()) { recipes, ingredients ->
        val byRecipe = ingredients.groupBy { it.recipeId }
        recipes.map { RecipeWithIngredients(it, byRecipe[it.id].orEmpty()) }
    }

    /** Makes an empty recipe and returns its id. */
    suspend fun newRecipe(): Long = dao.insertRecipe(Recipe())
    suspend fun updateRecipe(recipe: Recipe) = dao.updateRecipe(recipe)
    suspend fun deleteRecipe(id: Long) = dao.deleteRecipe(id)
    suspend fun restoreRecipe(recipe: RecipeWithIngredients) = dao.restoreRecipe(recipe.recipe, recipe.ingredients)
    suspend fun ingredient(id: Long): RecipeIngredient? = dao.ingredient(id)
    suspend fun saveIngredient(ingredient: RecipeIngredient) = dao.upsertIngredient(ingredient)
    suspend fun deleteIngredient(id: Long) = dao.deleteIngredient(id)

    /**
     * Logs [kg] as the weight of [date], in place of the one that day had. It is kept with one decimal.
     *
     * @throws IllegalArgumentException if that is not 30 to 350 kg, the limits of the goal form.
     */
    suspend fun saveWeight(date: LocalDate, kg: Double) {
        val logged = requireNotNull(loggedKg(kg)) { "$kg kg is not a weight from 30 to 350 kg" }
        finishGoalSave()
        dao.upsertWeight(WeightEntry(date, logged))
    }

    suspend fun deleteWeight(date: LocalDate) {
        finishGoalSave()
        dao.deleteWeight(date)
    }

    /**
     * Stores the goal form and applies [kcal] from [today] on, leaving earlier days' goals as they were. The weight
     * on the form is logged for [today], unless it is the user's current weight already.
     *
     * The form is kept in the settings file and the rest in the diary, and the app can be stopped between the two.
     * The settings file therefore also says which goal the form gave, until the diary has it, and whoever reads or
     * changes goals and weights next finishes the save first. So a save happens as a whole or not at all.
     */
    suspend fun saveGoal(settings: GoalSettings, kcal: Int, today: LocalDate) = goalSave.withLock {
        finishInterruptedSave()
        val goal = PendingGoal(today, kcal, settings.weightKg?.let(::loggedKg))
        store.save(settings, goal)
        writeToDiary(goal)
    }

    private suspend fun writeToDiary(goal: PendingGoal) {
        dao.saveGoal(GoalChangeRow(goal.from, goal.kcal), goal.weightKg?.let { WeightEntry(goal.from, it) })
        store.clearPendingGoal()
    }

    /** Only while holding [goalSave]. */
    private suspend fun finishInterruptedSave() {
        store.pendingGoal()?.let { writeToDiary(it) }
    }

    private suspend fun finishGoalSave() = goalSave.withLock { finishInterruptedSave() }

    /** This flow, once a goal save that the app did not live to finish has been finished. */
    private fun <T> Flow<T>.afterInterruptedSave(): Flow<T> = flow {
        try {
            finishGoalSave()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The phone's storage can't be written now, most likely because it is full. What is stored is shown as
            // it is, and the next one to read or write tries again.
        }
        emitAll(this@afterInterruptedSave)
    }

    /** From one reading of what is stored, never from the middle of a goal save. */
    private suspend fun suggestionNow(): SuggestedGoal? = goalSave.withLock {
        // A save that could not be finished: the goal form is ahead of the diary, and comparing them says nothing.
        if (store.pendingGoal() != null) return@withLock null
        val settings = store.settings.first().copy(weightKg = dao.latestWeightNow()?.kg)
        if (settings.mode != GoalMode.SUGGESTED) return@withLock null
        val today = today()
        val goal = dao.goalChangesNow().toGoalChanges().goalOn(today)
        GoalCalculator.suggest(settings, today)?.takeIf { it.kcal != goal }
    }
}

private fun List<GoalChangeRow>.toGoalChanges() = map { GoalChange(it.fromDate, it.kcal) }
