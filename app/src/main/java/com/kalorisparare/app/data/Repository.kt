package com.kalorisparare.app.data

import com.kalorisparare.app.domain.DaySummary
import com.kalorisparare.app.domain.GoalChange
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.goalOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class Repository(
    private val dao: DiaryDao,
    private val store: SettingsStore,
    private val swedishFoods: SwedishFoods,
    private val openFoodFacts: OpenFoodFacts,
) {
    val settings: Flow<GoalSettings> = store.settings
    val savedFoods: Flow<List<SavedFood>> = dao.savedFoods()

    fun foodOn(date: LocalDate) = dao.foodOn(date)
    fun exerciseOn(date: LocalDate) = dao.exerciseOn(date)

    /** One summary per day in the range, oldest first, including days without entries. */
    fun summaries(from: LocalDate, to: LocalDate): Flow<List<DaySummary>> = combine(
        dao.foodTotals(from, to),
        dao.exerciseTotals(from, to),
        goals(),
        settings,
    ) { food, exercise, goals, settings ->
        val eaten = food.associate { it.date to it.kcal }
        val burned = exercise.associate { it.date to it.kcal }
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { day ->
            DaySummary(
                date = day,
                eaten = eaten[day] ?: 0,
                burned = burned[day] ?: 0,
                goal = goals.goalOn(day),
                exerciseAddsToBudget = settings.exerciseAddsToBudget,
            )
        }.toList()
    }

    /** Foods from the bundled Swedish list; works offline. */
    suspend fun searchSwedishFoods(query: String, inEnglish: Boolean) = swedishFoods.search(query, inEnglish)

    /** @throws java.io.IOException if the service can't be reached. */
    suspend fun searchProducts(query: String): List<Product> = openFoodFacts.search(query)

    suspend fun savedByBarcode(barcode: String): SavedFood? = dao.savedByBarcode(barcode)

    /** @throws java.io.IOException if the service can't be reached. */
    suspend fun productByBarcode(barcode: String): Product? = openFoodFacts.product(barcode)

    private fun goals(): Flow<List<GoalChange>> =
        dao.goalChanges().map { rows -> rows.map { GoalChange(it.fromDate, it.kcal) } }

    suspend fun logFood(entry: FoodEntry, remember: Boolean, barcode: String?) =
        dao.logFood(entry, remember, barcode, System.currentTimeMillis())

    suspend fun restoreFood(entry: FoodEntry) = dao.upsertFood(entry)
    suspend fun deleteFood(entry: FoodEntry) = dao.deleteFood(entry)
    suspend fun saveExercise(entry: ExerciseEntry) = dao.upsertExercise(entry)
    suspend fun deleteExercise(entry: ExerciseEntry) = dao.deleteExercise(entry)
    suspend fun deleteSavedFood(food: SavedFood) = dao.deleteSaved(food)

    /** Stores the settings and applies [kcal] from [today] on, leaving earlier days' goals as they were. */
    suspend fun saveGoal(settings: GoalSettings, kcal: Int, today: LocalDate) {
        store.save(settings)
        dao.upsertGoal(GoalChangeRow(today, kcal))
    }
}
