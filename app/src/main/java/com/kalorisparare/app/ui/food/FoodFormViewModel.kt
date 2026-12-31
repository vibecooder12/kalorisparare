package com.kalorisparare.app.ui.food

import com.kalorisparare.app.data.RecipeIngredient
import kotlin.math.roundToInt
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.SavedFood
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.MAX_ENTRY_KCAL
import com.kalorisparare.app.domain.Points
import com.kalorisparare.app.domain.UnitMacros
import com.kalorisparare.app.domain.maxMacroGrams
import com.kalorisparare.app.domain.toDecimalOrNull
import com.kalorisparare.app.domain.totalKcal
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.short
import com.kalorisparare.app.ui.toIntIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.Locale

private const val DRAFT = "draft"
private const val VISIBLE_SAVED_FOODS = 5

/** What is typed and chosen in the food form. The numbers are kept as the texts they were typed as. */
@Serializable
data class FoodDraft(
    val name: String,
    val unit: FoodUnit,
    val kcal: String,
    val amount: String,
    /** Null until the user has chosen one. */
    val meal: Meal?,
    val remember: Boolean,
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    /** How many grams or ml one portion is, for counting a product's calories per 100 to a portion. */
    val portionSize: String = "",
    val saturatedFat: String = "",
    val sugar: String = "",
    val fiber: String = "",
    /** True for a food that costs no points. */
    val zeroPoint: Boolean = false,
)

/** How the food form ended. */
sealed interface FoodFormResult {
    data class Saved(val date: LocalDate) : FoodFormResult
    data class Deleted(val entry: FoodEntry) : FoodFormResult

    /** The entry that was to be changed is not in the diary any more. */
    data object Gone : FoodFormResult
}

/**
 * @property editing true when the form changes an entry that is in the diary.
 * @property draft null until the entry to change has been read.
 * @property failed true when the last attempt to store something did not go through.
 * @property result set when the form is done and should close.
 */
data class FoodFormState(
    val editing: Boolean,
    val prefill: FoodPrefill?,
    /** True when the form is for an ingredient of a recipe, not for the diary. */
    val forRecipe: Boolean = false,
    val draft: FoodDraft? = null,
    val savedFoods: List<SavedFood> = emptyList(),
    val failed: Boolean = false,
    val result: FoodFormResult? = null,
    /**
     * Points per calorie that the food came with, or null when its points are counted from what is typed. A dish
     * from a recipe has them.
     */
    val pointsPerKcal: Double? = null,
) {
    /** The typed calories, or null if they can't be used. */
    val kcalValue: Int? get() = draft?.run { kcal.toIntIn(0..unit.maxKcal) }

    /** The typed amount, or null if it can't be used. */
    val amountValue: Double?
        get() = draft?.run { amount.toDecimalOrNull()?.takeIf { it > 0 && it <= unit.maxAmount } }

    /**
     * True when the form can count the calories of a portion itself: the food came from a database with its
     * calories per 100 g or ml, and the user logs it in portions. All that is needed is the size of a portion.
     */
    val countsPortion: Boolean
        get() = draft?.unit == FoodUnit.PORTION && prefill?.unitKcal != null && prefill.unit != FoodUnit.PORTION

    /** The typed size of a portion in g or ml, or null if it is empty or can't be used. */
    val portionSizeValue: Double? get() = draft?.portionSize?.toPortionSize()

    val portionSizeOk: Boolean get() = draft?.portionSize.isNullOrBlank() || portionSizeValue != null

    val total: Int?
        get() {
            val unit = draft?.unit ?: return null
            return totalKcal(kcalValue ?: return null, amountValue ?: return null, unit)
        }

    /** A typed macro in grams: null when the field is empty, [Double.NaN] when what it holds can't be used. */
    private fun grams(text: String?, unit: FoodUnit?): Double? {
        if (text.isNullOrBlank() || unit == null) return null
        return text.toDecimalOrNull()?.takeIf { it >= 0 && it <= unit.maxMacroGrams() } ?: Double.NaN
    }

    val proteinOk: Boolean get() = grams(draft?.protein, draft?.unit)?.isNaN() != true
    val carbsOk: Boolean get() = grams(draft?.carbs, draft?.unit)?.isNaN() != true
    val fatOk: Boolean get() = grams(draft?.fat, draft?.unit)?.isNaN() != true
    val saturatedFatOk: Boolean get() = grams(draft?.saturatedFat, draft?.unit)?.isNaN() != true
    val sugarOk: Boolean get() = grams(draft?.sugar, draft?.unit)?.isNaN() != true
    val fiberOk: Boolean get() = grams(draft?.fiber, draft?.unit)?.isNaN() != true

    /** The typed macros, per portion or per 100 g or ml like the calories. Null when none is given. */
    val macros: UnitMacros?
        get() = draft?.run {
            UnitMacros(
                grams(protein, unit), grams(carbs, unit), grams(fat, unit),
                grams(saturatedFat, unit), grams(sugar, unit), grams(fiber, unit),
            ).orNull()
        }

    /** What the entry costs in points, or null until the calories and the amount are usable. */
    val points: Int?
        get() {
            val draft = draft ?: return null
            val kcal = total ?: return null
            val amount = amountValue ?: return null
            if (!proteinOk || !saturatedFatOk || !sugarOk || !fiberOk) return null
            return Points.raw(kcal, macros?.total(amount, draft.unit), draft.zeroPoint, pointsPerKcal).roundToInt()
        }

    /** False when the total is more than one entry may hold. */
    val totalOk: Boolean get() = total.let { it != null && it <= MAX_ENTRY_KCAL }

    /** The saved food with the name that is typed. */
    val match: SavedFood? get() = draft?.let { draft -> savedFoods.firstOrNull { it.name.equals(draft.name.trim(), ignoreCase = true) } }

    /** True when saving the food for next time would change nothing. */
    val alreadySaved: Boolean
        get() = match.let {
            it != null && it.unitKcal == kcalValue && it.unit == draft?.unit && it.unitMacros == macros &&
                it.zeroPoint == draft?.zeroPoint &&
                (prefill?.barcode == null || prefill.barcode == it.barcode)
        }

    /** Saved foods to offer while a new entry is typed in by hand. */
    val suggestions: List<SavedFood>
        get() {
            val name = draft?.name?.trim() ?: return emptyList()
            if (editing || prefill != null) return emptyList()
            return savedFoods.filter { it != match && it.name.contains(name, ignoreCase = true) }.take(VISIBLE_SAVED_FOODS)
        }

    val canSave: Boolean
        get() = draft?.name?.isNotBlank() == true && totalOk && proteinOk && carbsOk && fatOk && portionSizeOk &&
            saturatedFatOk && sugarOk && fiberOk &&
            (forRecipe || draft.meal != null)
}

/** An ingredient as the form works with it: a diary entry, on the day and meal that the form carries along. */
fun RecipeIngredient.toEntry(date: LocalDate, meal: Meal?) =
    FoodEntry(
        id, date, meal ?: Meal.BREAKFAST, name, unitKcal, amount, unit, kcal, unitProtein, unitCarbs, unitFat,
        unitSaturatedFat, unitSugar, unitFiber, zeroPoint,
    )

fun FoodEntry.toIngredient(recipeId: Long) =
    RecipeIngredient(
        id, recipeId, name, unitKcal, amount, unit, kcal, unitProtein, unitCarbs, unitFat,
        unitSaturatedFat, unitSugar, unitFiber, zeroPoint,
    )

private fun String.toPortionSize(): Double? = toDecimalOrNull()?.takeIf { it > 0 && it <= FoodUnit.GRAM.maxAmount }

/**
 * The food form. What is typed is kept through rotation and through Android putting the app away.
 *
 * @param locale for the numbers that the form fills in itself.
 */
class FoodFormViewModel(
    private val saved: SavedStateHandle,
    private val key: FoodForm,
    private val repository: Repository,
    private val locale: Locale,
) : ViewModel() {
    private val _state =
        MutableStateFlow(
            FoodFormState(
                editing = key.entryId != null, prefill = key.prefill, forRecipe = key.recipeId != null,
                pointsPerKcal = key.prefill?.pointsPerKcal,
            ),
        )
    val state: StateFlow<FoodFormState> = _state

    private var existing: FoodEntry? = null
    private var storing = false

    init {
        val restored = saved.get<String>(DRAFT)?.let { Json.decodeFromString<FoodDraft>(it) }
        if (key.entryId == null) {
            _state.update { it.copy(draft = restored ?: draftOf(null)) }
        } else {
            viewModelScope.launch {
                val entry = if (key.recipeId != null) {
                    repository.ingredient(key.entryId)?.toEntry(key.date, key.meal)
                } else {
                    repository.foodOn(key.date).first().firstOrNull { it.id == key.entryId }
                }
                existing = entry
                _state.update {
                    if (entry == null) {
                        it.copy(result = FoodFormResult.Gone)
                    } else {
                        it.copy(draft = restored ?: draftOf(entry), pointsPerKcal = entry.pointsPerKcal)
                    }
                }
            }
        }
        viewModelScope.launch {
            repository.savedFoods.collect { foods -> _state.update { it.copy(savedFoods = foods) } }
        }
    }

    private fun grams(value: Double?) = value?.short(locale) ?: ""

    private fun draftOf(entry: FoodEntry?): FoodDraft {
        val prefill = key.prefill
        val macros = if (entry != null) entry.unitMacros else prefill?.macros
        return FoodDraft(
            protein = grams(macros?.protein),
            carbs = grams(macros?.carbs),
            fat = grams(macros?.fat),
            saturatedFat = grams(macros?.saturatedFat),
            sugar = grams(macros?.sugar),
            fiber = grams(macros?.fiber),
            zeroPoint = entry?.zeroPoint ?: prefill?.zeroPoint ?: false,
            name = entry?.name ?: prefill?.name ?: "",
            unit = entry?.unit ?: prefill?.unit ?: FoodUnit.PORTION,
            kcal = (entry?.unitKcal ?: prefill?.unitKcal)?.toString() ?: "",
            amount = (entry?.amount ?: prefill?.amount ?: 1.0).short(locale),
            meal = entry?.meal ?: key.meal,
            remember = prefill?.remember ?: false,
        ).let { draft ->
            // A recipe is counted in portions from the start: one portion of the size it was made for.
            val size = prefill?.servingAmount
            if (entry == null && prefill?.startInPortions == true && prefill.unitKcal != null && size != null) {
                perPortion(draft.copy(unit = FoodUnit.PORTION, amount = "1", portionSize = size.short(locale)), prefill, size)
            } else {
                draft
            }
        }
    }

    private fun edit(change: FoodFormState.(FoodDraft) -> FoodDraft) {
        _state.update { state ->
            val draft = state.draft ?: return
            state.copy(draft = state.change(draft), failed = false)
        }
        _state.value.draft?.let { saved[DRAFT] = Json.encodeToString(it) }
    }

    fun setName(name: String) = edit { it.copy(name = name) }
    fun setKcal(kcal: String) = edit { it.copy(kcal = kcal) }
    fun setAmount(amount: String) = edit { it.copy(amount = amount) }
    fun setProtein(grams: String) = edit { it.copy(protein = grams) }
    fun setCarbs(grams: String) = edit { it.copy(carbs = grams) }
    fun setFat(grams: String) = edit { it.copy(fat = grams) }
    fun setSaturatedFat(grams: String) = edit { it.copy(saturatedFat = grams) }
    fun setSugar(grams: String) = edit { it.copy(sugar = grams) }
    fun setFiber(grams: String) = edit { it.copy(fiber = grams) }
    fun setZeroPoint(zero: Boolean) = edit { it.copy(zeroPoint = zero) }
    fun setMeal(meal: Meal) = edit { it.copy(meal = meal) }
    fun setRemember(remember: Boolean) = edit { it.copy(remember = remember) }

    /** The size of a portion. With it, the calories and macros of a portion are counted from those per 100. */
    fun setPortionSize(size: String) = edit { draft ->
        val changed = draft.copy(portionSize = size)
        val value = size.toPortionSize()
        if (value != null && copy(draft = changed).countsPortion) perPortion(changed, prefill!!, value) else changed
    }

    /** [draft] with what one portion of [size] g or ml holds, counted from the database's figures per 100. */
    private fun perPortion(draft: FoodDraft, prefill: FoodPrefill, size: Double): FoodDraft {
        // To one decimal, like the figures on a package.
        fun scaled(per100: Double?) =
            grams(per100?.let { ((it * size / 10).roundToInt() / 10.0).coerceAtMost(FoodUnit.PORTION.maxMacroGrams()) })
        // A portion of exactly the size that the food came with is known as it is, without the rounding per 100.
        if (prefill.portionKcal != null && size == prefill.servingAmount) {
            val exact = prefill.portionMacros
            return draft.copy(
                kcal = prefill.portionKcal.toString(),
                protein = grams(exact?.protein), carbs = grams(exact?.carbs), fat = grams(exact?.fat),
                saturatedFat = grams(exact?.saturatedFat), sugar = grams(exact?.sugar), fiber = grams(exact?.fiber),
            )
        }
        return draft.copy(
            kcal = (prefill.unitKcal!! * size / 100).roundToInt().toString(),
            protein = scaled(prefill.macros?.protein),
            carbs = scaled(prefill.macros?.carbs),
            fat = scaled(prefill.macros?.fat),
            saturatedFat = scaled(prefill.macros?.saturatedFat),
            sugar = scaled(prefill.macros?.sugar),
            fiber = scaled(prefill.macros?.fiber),
        )
    }

    fun setUnit(unit: FoodUnit) = edit { draft ->
        val sameBasis = draft.unit.basis == unit.basis
        draft.copy(
            unit = unit,
            // "1" makes sense for portions and "100" for weights, so swap amounts nobody typed.
            amount = if (!sameBasis && (prefill != null || amountValue == draft.unit.basis)) {
                unit.basis.short(locale)
            } else {
                draft.amount
            },
            // Calories from the database are per 100 g or ml and would be wrong per portion.
            kcal = if (!sameBasis && prefill?.unitKcal != null) {
                if (unit.basis == prefill.unit.basis) prefill.unitKcal.toString() else ""
            } else {
                draft.kcal
            },
        ).let { changed ->
            // The same goes for the macros that came with the calories.
            if (!sameBasis && prefill?.macros != null) {
                val macros = prefill.macros.takeIf { unit.basis == prefill.unit.basis }
                changed.copy(
                    protein = grams(macros?.protein), carbs = grams(macros?.carbs), fat = grams(macros?.fat),
                    saturatedFat = grams(macros?.saturatedFat), sugar = grams(macros?.sugar), fiber = grams(macros?.fiber),
                )
            } else {
                changed
            }
        }.let { changed ->
            // In portions, a product's calories per 100 are counted to one portion when its size is known: typed
            // before, or told by the database.
            val size = changed.portionSize.toPortionSize() ?: prefill?.servingAmount
            if (!sameBasis && size != null && copy(draft = changed).countsPortion) {
                perPortion(changed.copy(portionSize = size.short(locale)), prefill!!, size)
            } else {
                changed
            }
        }
    }

    /** Fills in the form from a saved food. */
    fun pick(food: SavedFood) {
        _state.update { it.copy(pointsPerKcal = food.pointsPerKcal) }
        fill(food)
    }

    private fun fill(food: SavedFood) = edit {
        it.copy(
            name = food.name, unit = food.unit, kcal = food.unitKcal.toString(), amount = food.amount.short(locale),
            protein = grams(food.unitProtein), carbs = grams(food.unitCarbs), fat = grams(food.unitFat),
            saturatedFat = grams(food.unitSaturatedFat), sugar = grams(food.unitSugar), fiber = grams(food.unitFiber),
            zeroPoint = food.zeroPoint,
        )
    }

    /** Takes a food off the list of saved foods. */
    fun forget(food: SavedFood) {
        viewModelScope.launch {
            val stored = stored { repository.deleteSavedFood(food) }
            _state.update { it.copy(failed = !stored) }
        }
    }

    fun save() {
        val state = _state.value
        val draft = state.draft ?: return
        val unitKcal = state.kcalValue ?: return
        val amount = state.amountValue ?: return
        val total = state.total ?: return
        if (!state.canSave) return
        val entry = FoodEntry(
            id = existing?.id ?: 0,
            date = existing?.date ?: key.date,
            // An ingredient belongs to no meal; the table of diary entries wants one all the same.
            meal = draft.meal ?: if (key.recipeId != null) Meal.BREAKFAST else return,
            name = draft.name.trim(),
            unitKcal = unitKcal,
            amount = amount,
            unit = draft.unit,
            kcal = total,
            unitProtein = state.macros?.protein,
            unitCarbs = state.macros?.carbs,
            unitFat = state.macros?.fat,
            unitSaturatedFat = state.macros?.saturatedFat,
            unitSugar = state.macros?.sugar,
            unitFiber = state.macros?.fiber,
            zeroPoint = draft.zeroPoint,
            pointsPerKcal = state.pointsPerKcal,
        )
        finish(FoodFormResult.Saved(entry.date)) {
            if (key.recipeId != null) {
                repository.saveIngredient(entry.toIngredient(key.recipeId))
            } else {
                repository.logFood(entry, draft.remember && !state.alreadySaved, key.prefill?.barcode)
            }
        }
    }

    fun delete() {
        val entry = existing ?: return
        finish(FoodFormResult.Deleted(entry)) {
            if (key.recipeId != null) repository.deleteIngredient(entry.id) else repository.deleteFood(entry)
        }
    }

    /**
     * The form closes only once the change is stored. Until then it stays as it is, and a change that did not go
     * through can be tried again.
     */
    private fun finish(result: FoodFormResult, change: suspend () -> Unit) {
        if (storing || _state.value.result != null) return
        storing = true
        viewModelScope.launch {
            val stored = stored(change)
            storing = false
            _state.update { if (stored) it.copy(result = result, failed = false) else it.copy(failed = true) }
        }
    }
}
