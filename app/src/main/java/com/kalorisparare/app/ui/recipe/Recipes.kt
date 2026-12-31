package com.kalorisparare.app.ui.recipe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.MAX_ENTRY_KCAL
import com.kalorisparare.app.domain.RecipeWithIngredients
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.food.FoodForm
import com.kalorisparare.app.ui.food.FoodPrefill
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * The user's recipes, to log one of them or to change them.
 *
 * @property date the day and [meal] that a chosen recipe is logged for.
 */
@Serializable
data class Recipes(@Serializable(with = DateSerializer::class) val date: LocalDate, val meal: Meal?) : NavKey

/**
 * The screen where a recipe is put together. What is typed is stored as it is typed, so nothing is lost when
 * Android puts the app away.
 *
 * @property date the day and [meal] that the user was logging for when they came here. The forms for the
 *   ingredients carry them along, so that the way back is the same.
 */
@Serializable
data class RecipeEditor(
    val id: Long,
    @Serializable(with = DateSerializer::class) val date: LocalDate,
    val meal: Meal?,
) : NavKey

/**
 * The recipe as the food form takes it. A dish with a weight comes with its figures per 100 g and the size of a
 * portion, so that it can be logged in grams or in portions; one without is logged in portions only.
 */
fun RecipeWithIngredients.toPrefill(name: String): FoodPrefill {
    val per100 = kcalPer100
    val portion = gramsPerPortion
    return if (byWeight && per100 != null && portion != null && portion in 1.0..FoodUnit.GRAM.maxAmount) {
        FoodPrefill(
            name = name, unitKcal = per100, unit = FoodUnit.GRAM, amount = portion, servingAmount = portion,
            macros = macrosPer100, startInPortions = true,
            portionKcal = kcalPerPortion.coerceAtMost(MAX_ENTRY_KCAL), portionMacros = macrosPerPortion,
            pointsPerKcal = pointsPerKcal,
        )
    } else {
        FoodPrefill(
            name = name, unitKcal = kcalPerPortion.coerceAtMost(MAX_ENTRY_KCAL), unit = FoodUnit.PORTION, amount = 1.0,
            macros = macrosPerPortion, pointsPerKcal = pointsPerKcal,
        )
    }
}

fun EntryProviderScope<NavKey>.recipeEntries(shell: Shell) {
    val navigator = shell.navigator
    entry<Recipes> { key ->
        val repository = shell.container.repository
        val all by repository.recipes.collectAsStateWithLifecycle(null)
        // A recipe that was started and left without a name or an ingredient is not shown. The next new one uses it.
        val recipes = all?.filter { it.usable || it.recipe.name.isNotBlank() }
        val scope = rememberCoroutineScope()
        val unnamed = stringResource(R.string.recipe_unnamed)
        val couldNotSave = stringResource(R.string.could_not_save)
        RecipesScreen(
            recipes = recipes,
            onLog = { recipe ->
                val name = recipe.recipe.name.trim().ifEmpty { unnamed }
                navigator.open(FoodForm(key.date, key.meal, prefill = recipe.toPrefill(name)))
            },
            onEdit = { recipe -> navigator.open(RecipeEditor(recipe.recipe.id, key.date, key.meal)) },
            onNew = {
                scope.launch {
                    var id = 0L
                    if (stored { id = repository.newRecipe() }) {
                        navigator.open(RecipeEditor(id, key.date, key.meal))
                    } else {
                        shell.messages.show(couldNotSave)
                    }
                }
            },
            onBack = navigator::back,
        )
    }
    entry<RecipeEditor> { key ->
        val repository = shell.container.repository
        val locale = appLocale()
        val viewModel = viewModel { RecipeEditorViewModel(createSavedStateHandle(), key.id, repository, locale) }
        // Typed text has to come back at once, or the keyboard and the field disagree about what it says.
        val state by viewModel.state.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)
        val deleted = stringResource(R.string.recipe_deleted)
        val undo = stringResource(R.string.undo)
        val couldNotSave = stringResource(R.string.could_not_save)
        RecipeEditorScreen(
            state = state,
            onName = viewModel::setName,
            onPortions = viewModel::setPortions,
            onCooked = viewModel::setCooked,
            onAddIngredient = { navigator.open(FoodForm(key.date, key.meal, recipeId = key.id)) },
            onIngredient = { navigator.open(FoodForm(key.date, key.meal, entryId = it.id, recipeId = key.id)) },
            onDelete = {
                viewModel.delete { gone ->
                    if (gone != null) {
                        shell.messages.show(deleted, undo) { stored { repository.restoreRecipe(gone) } }
                        navigator.back()
                    } else {
                        shell.messages.show(couldNotSave)
                    }
                }
            },
            onBack = navigator::back,
        )
    }
}
