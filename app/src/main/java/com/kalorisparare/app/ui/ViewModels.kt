package com.kalorisparare.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kalorisparare.app.CalorieApp
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.Product
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.SavedFood
import com.kalorisparare.app.domain.DaySummary
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.isStoreBarcode
import com.kalorisparare.app.domain.normalizeBarcode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate

val AppViewModelFactory = viewModelFactory {
    initializer { DayViewModel((this[APPLICATION_KEY] as CalorieApp).repository) }
    initializer { SearchViewModel((this[APPLICATION_KEY] as CalorieApp).repository) }
    initializer { HistoryViewModel((this[APPLICATION_KEY] as CalorieApp).repository) }
    initializer { GoalViewModel((this[APPLICATION_KEY] as CalorieApp).repository) }
}

private val whileVisible = SharingStarted.WhileSubscribed(5_000)

/** Something the user should know about a food that was looked up by barcode. */
enum class PrefillNotice { NOT_FOUND, STORE_BARCODE, NO_CALORIES }

/** What the food form starts with when the food comes from a search or a scan. */
data class FoodPrefill(
    val name: String = "",
    val unitKcal: Int? = null,
    val unit: FoodUnit = FoodUnit.GRAM,
    val amount: Double = 100.0,
    val servingAmount: Double? = null,
    val packageAmount: Double? = null,
    val barcode: String? = null,
    val remember: Boolean = false,
    val notice: PrefillNotice? = null,
)

fun Product.toPrefill() = FoodPrefill(
    name = name,
    unitKcal = kcalPer100,
    unit = unit,
    amount = servingAmount ?: 100.0,
    servingAmount = servingAmount,
    packageAmount = packageAmount,
    barcode = barcode,
)

fun SavedFood.toPrefill() =
    FoodPrefill(name = name, unitKcal = unitKcal, unit = unit, amount = amount, barcode = barcode)

/** What is open on top of the diary, if anything. The entry is null when adding a new one. */
sealed interface EntryForm {
    data class Food(val meal: Meal, val entry: FoodEntry? = null, val prefill: FoodPrefill? = null) : EntryForm
    data class Search(val meal: Meal, val query: String = "") : EntryForm
    data class Scan(val meal: Meal) : EntryForm
    data class Exercise(val entry: ExerciseEntry? = null) : EntryForm
}

sealed interface Lookup {
    data object Idle : Lookup
    data object Loading : Lookup
    data class Failed(val barcode: String) : Lookup
}

data class DayState(
    val summary: DaySummary,
    val food: List<FoodEntry>,
    val exercise: List<ExerciseEntry>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DayViewModel(private val repository: Repository) : ViewModel() {
    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today

    private val _date = MutableStateFlow(_today.value)
    val date: StateFlow<LocalDate> = _date

    private val _form = MutableStateFlow<EntryForm?>(null)
    val form: StateFlow<EntryForm?> = _form

    private val _lookup = MutableStateFlow<Lookup>(Lookup.Idle)
    val lookup: StateFlow<Lookup> = _lookup
    private var lookupJob: Job? = null

    val state: StateFlow<DayState?> = _date.flatMapLatest { day ->
        combine(
            repository.summaries(day, day),
            repository.foodOn(day),
            repository.exerciseOn(day),
        ) { summaries, food, exercise -> DayState(summaries.single(), food, exercise) }
    }.stateIn(viewModelScope, whileVisible, null)

    val savedFoods: StateFlow<List<SavedFood>> =
        repository.savedFoods.stateIn(viewModelScope, whileVisible, emptyList())

    /** Follows along to the new day if the app was left open on "today" past midnight. */
    fun refreshToday() {
        val now = LocalDate.now()
        if (_date.value == _today.value && _form.value == null) _date.value = now
        _today.value = now
    }

    fun showDate(date: LocalDate) { _date.value = date }
    fun open(form: EntryForm) = show(form)
    fun closeForm() = show(null)

    private fun show(form: EntryForm?) {
        lookupJob?.cancel()
        _lookup.value = Lookup.Idle
        _form.value = form
    }

    /** Finds a product by barcode, among the saved foods first, and opens the food form with what was found. */
    fun lookUp(code: String, meal: Meal) {
        if (_lookup.value == Lookup.Loading) return
        val barcode = normalizeBarcode(code)
        _lookup.value = Lookup.Loading
        lookupJob = viewModelScope.launch {
            val prefill = try {
                repository.savedByBarcode(barcode)?.toPrefill()
                    ?: repository.productByBarcode(barcode)?.let { product ->
                        product.toPrefill().copy(
                            barcode = barcode,
                            remember = true,
                            notice = if (product.kcalPer100 == null) PrefillNotice.NO_CALORIES else null,
                        )
                    }
                    ?: unknownProduct(barcode)
            } catch (_: IOException) {
                _lookup.value = Lookup.Failed(barcode)
                return@launch
            }
            show(EntryForm.Food(meal, prefill = prefill))
        }
    }

    /** Opens an empty form that remembers the barcode, for when the database can't be reached. */
    fun fillInManually(barcode: String, meal: Meal) =
        show(EntryForm.Food(meal, prefill = unknownProduct(barcode).copy(notice = null)))

    private fun unknownProduct(barcode: String) =
        if (isStoreBarcode(barcode)) {
            FoodPrefill(notice = PrefillNotice.STORE_BARCODE)
        } else {
            FoodPrefill(barcode = barcode, remember = true, notice = PrefillNotice.NOT_FOUND)
        }

    fun saveFood(entry: FoodEntry, remember: Boolean, barcode: String?) =
        launchAndClose { repository.logFood(entry, remember, barcode) }
    fun saveExercise(entry: ExerciseEntry) = launchAndClose { repository.saveExercise(entry) }
    fun deleteFood(entry: FoodEntry) = launchAndClose { repository.deleteFood(entry) }
    fun deleteExercise(entry: ExerciseEntry) = launchAndClose { repository.deleteExercise(entry) }

    fun restoreFood(entry: FoodEntry) { viewModelScope.launch { repository.restoreFood(entry) } }
    fun restoreExercise(entry: ExerciseEntry) { viewModelScope.launch { repository.saveExercise(entry) } }
    fun deleteSavedFood(food: SavedFood) { viewModelScope.launch { repository.deleteSavedFood(food) } }

    private fun launchAndClose(block: suspend () -> Unit) {
        closeForm()
        viewModelScope.launch { block() }
    }
}

sealed interface OnlineSearch {
    data object NotStarted : OnlineSearch
    data object Loading : OnlineSearch
    data object Failed : OnlineSearch
    data class Done(val products: List<Product>) : OnlineSearch
}

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(private val repository: Repository) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val inEnglish = MutableStateFlow(false)

    /** Matches in the bundled Swedish list, updated while typing. */
    val swedishFoods: StateFlow<List<Product>> = combine(_query, inEnglish, ::Pair)
        .mapLatest { (query, inEnglish) -> repository.searchSwedishFoods(query, inEnglish) }
        .stateIn(viewModelScope, whileVisible, emptyList())

    private val _online = MutableStateFlow<OnlineSearch>(OnlineSearch.NotStarted)
    val online: StateFlow<OnlineSearch> = _online
    private var onlineJob: Job? = null

    fun setQuery(query: String) {
        if (query == _query.value) return
        _query.value = query
        onlineJob?.cancel()
        _online.value = OnlineSearch.NotStarted
    }

    fun setEnglish(english: Boolean) { inEnglish.value = english }

    fun searchOnline() {
        val query = _query.value
        if (query.isBlank() || _online.value == OnlineSearch.Loading) return
        _online.value = OnlineSearch.Loading
        onlineJob = viewModelScope.launch {
            _online.value = try {
                OnlineSearch.Done(repository.searchProducts(query))
            } catch (_: IOException) {
                OnlineSearch.Failed
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(repository: Repository) : ViewModel() {
    private val today = MutableStateFlow(LocalDate.now())
    private val _days = MutableStateFlow(7)
    val days: StateFlow<Int> = _days

    val summaries: StateFlow<List<DaySummary>?> = combine(today, _days, ::Pair).flatMapLatest { (today, days) ->
        repository.summaries(today.minusDays(days - 1L), today)
    }.stateIn(viewModelScope, whileVisible, null)

    fun refreshToday() { today.value = LocalDate.now() }
    fun showDays(days: Int) { _days.value = days }
}

class GoalViewModel(private val repository: Repository) : ViewModel() {
    /** Null until the stored settings have been read. */
    val settings: StateFlow<GoalSettings?> = repository.settings.stateIn(viewModelScope, whileVisible, null)

    fun save(settings: GoalSettings, kcal: Int) {
        viewModelScope.launch { repository.saveGoal(settings, kcal, LocalDate.now()) }
    }
}
