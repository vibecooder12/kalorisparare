package com.kalorisparare.app.ui.food

import com.kalorisparare.app.ui.recipe.Recipes
import com.kalorisparare.app.ui.recipe.RecipeEditor
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.Product
import com.kalorisparare.app.data.SavedFood
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.UnitMacros
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.nav.BottomSheetSceneStrategy
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.scan.Scan
import com.kalorisparare.app.ui.search.Search
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * The form for a food entry, as a bottom sheet.
 *
 * @property date the day the entry is logged on.
 * @property meal the meal that is chosen when the form opens, or null when the user is to choose one in the form.
 * @property entryId the entry to change, or null to add a new one.
 * @property prefill what a search or a scan found, for a new entry.
 * @property recipeId set when the form is for an ingredient of that recipe instead of the diary. [entryId] is then
 *   the ingredient to change, and [date] and [meal] are only carried along.
 */
@Serializable
data class FoodForm(
    @Serializable(with = DateSerializer::class) val date: LocalDate,
    val meal: Meal?,
    val entryId: Long? = null,
    val prefill: FoodPrefill? = null,
    val recipeId: Long? = null,
) : NavKey

/** Something the user should know about a food that was looked up by barcode. */
enum class PrefillNotice { NOT_FOUND, STORE_BARCODE, NO_CALORIES }

/** What the food form starts with when the food comes from a search or a scan. */
@Serializable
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
    val macros: UnitMacros? = null,
    /** True for a food that is logged by the portion first, such as a recipe: the form opens counted in portions. */
    val startInPortions: Boolean = false,
    /** What one portion of [servingAmount] holds when that is known exactly, and not only through the figures per 100. */
    val portionKcal: Int? = null,
    val portionMacros: UnitMacros? = null,
    /** True for a food that costs no points. */
    val zeroPoint: Boolean = false,
    /** Points per calorie, for a food whose points are given instead of counted: a dish from a recipe. */
    val pointsPerKcal: Double? = null,
)

fun Product.toPrefill() = FoodPrefill(
    name = name,
    unitKcal = kcalPer100,
    unit = unit,
    amount = servingAmount ?: 100.0,
    servingAmount = servingAmount,
    packageAmount = packageAmount,
    barcode = barcode,
    macros = macrosPer100,
    zeroPoint = zeroPoint,
)

fun SavedFood.toPrefill() =
    FoodPrefill(
        name = name, unitKcal = unitKcal, unit = unit, amount = amount, barcode = barcode, macros = unitMacros,
        zeroPoint = zeroPoint, pointsPerKcal = pointsPerKcal,
    )

fun EntryProviderScope<NavKey>.foodEntries(shell: Shell) {
    entry<FoodForm>(metadata = BottomSheetSceneStrategy.sheet()) { key ->
        val repository = shell.container.repository
        val locale = appLocale()
        val viewModel = viewModel { FoodFormViewModel(createSavedStateHandle(), key, repository, locale) }
        val counting by shell.container.settings.counting.collectAsStateWithLifecycle(Counting.CALORIES)
        // Typed text has to come back at once, or the keyboard and the field disagree about what it says.
        val state by viewModel.state.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)

        val deleted = stringResource(R.string.entry_deleted)
        val undo = stringResource(R.string.undo)
        LaunchedEffect(state.result) {
            when (val result = state.result) {
                is FoodFormResult.Saved -> {
                    // An ingredient goes back to its recipe, closing the search it may have come through.
                    if (key.recipeId != null) {
                        shell.navigator.open(RecipeEditor(key.recipeId, key.date, key.meal))
                    } else {
                        shell.navigator.showDay(result.date)
                    }
                }
                is FoodFormResult.Deleted -> {
                    shell.messages.show(deleted, undo) {
                        stored {
                            if (key.recipeId != null) {
                                repository.saveIngredient(result.entry.toIngredient(key.recipeId))
                            } else {
                                repository.restoreFood(result.entry)
                            }
                        }
                    }
                    shell.navigator.back()
                }
                FoodFormResult.Gone -> shell.navigator.back()
                null -> {}
            }
        }

        FoodSheet(
            state = state,
            viewModel = viewModel,
            counting = counting,
            onSearch = { meal, name -> shell.navigator.open(Search(key.date, meal, name, key.recipeId)) },
            onScan = { meal -> shell.navigator.open(Scan(key.date, meal, key.recipeId)) },
            onRecipes = { meal -> shell.navigator.open(Recipes(key.date, meal)) },
            onDismiss = shell.navigator::back,
        )
    }
}
