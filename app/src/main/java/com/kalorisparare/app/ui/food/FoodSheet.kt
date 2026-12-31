package com.kalorisparare.app.ui.food

import androidx.compose.ui.platform.testTag
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.kalorisparare.app.domain.maxMacroGrams
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.SavedFood
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.Points
import kotlin.math.roundToInt
import androidx.compose.material3.Switch
import com.kalorisparare.app.domain.MAX_ENTRY_KCAL
import com.kalorisparare.app.ui.EntrySheet
import com.kalorisparare.app.ui.NumberField
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.FairRow
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.short

@get:StringRes
val Meal.label: Int
    get() = when (this) {
        Meal.BREAKFAST -> R.string.meal_breakfast
        Meal.LUNCH -> R.string.meal_lunch
        Meal.DINNER -> R.string.meal_dinner
        Meal.SNACK -> R.string.meal_snack
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodSheet(
    state: FoodFormState,
    viewModel: FoodFormViewModel,
    counting: Counting = Counting.CALORIES,
    onSearch: (Meal?, String) -> Unit,
    onScan: (Meal?) -> Unit,
    onRecipes: (Meal?) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = appLocale()
    val prefill = state.prefill
    EntrySheet(
        title = stringResource(
            when {
                state.forRecipe -> if (state.editing) R.string.recipe_edit_ingredient else R.string.recipe_add_ingredient
                state.editing -> R.string.edit_food
                else -> R.string.add_food
            },
        ),
        canSave = state.canSave,
        onSave = viewModel::save,
        onDelete = if (state.editing) viewModel::delete else null,
        onDismiss = onDismiss,
        failed = state.failed,
    ) {
        val draft = state.draft ?: return@EntrySheet
        val unit = draft.unit
        prefill?.notice?.let { Notice(it) }
        if (!state.editing && prefill == null) {
            // Side by side when both fit, otherwise one under the other: never broken inside a word.
            FairRow {
                FindButton(rememberVectorPainter(Icons.Default.Search), stringResource(R.string.search)) {
                    onSearch(draft.meal, draft.name.trim())
                }
                FindButton(painterResource(R.drawable.ic_barcode), stringResource(R.string.scan)) {
                    onScan(draft.meal)
                }
                // A recipe is not made of other recipes.
                if (!state.forRecipe) {
                    FindButton(painterResource(R.drawable.ic_recipe), stringResource(R.string.recipes)) {
                        onRecipes(draft.meal)
                    }
                }
            }
        }
        val kcalField = remember { FocusRequester() }
        OutlinedTextField(
            value = draft.name,
            onValueChange = viewModel::setName,
            label = { Text(stringResource(R.string.food_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
            // Straight to the calories. Left to itself, Next stops at the saved foods and the unit chips on a phone
            // that is used with keys rather than by touch, where every button can hold the focus.
            keyboardActions = KeyboardActions(onNext = { kcalField.requestFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )

        val suggestions = state.suggestions
        if (suggestions.isNotEmpty()) {
            Column {
                Text(stringResource(R.string.saved_foods), style = MaterialTheme.typography.titleSmall)
                suggestions.forEach { food ->
                    SavedFoodRow(
                        food = food,
                        kcalText = if (counting == Counting.POINTS) {
                            // What one portion, or 100 g or ml, of the saved food costs.
                            val cost = Points.raw(food.unitKcal, food.unitMacros?.total(food.unit.basis, food.unit), food.zeroPoint, food.pointsPerKcal)
                            stringResource(
                                when (food.unit) {
                                    FoodUnit.PORTION -> R.string.points_value
                                    FoodUnit.GRAM -> R.string.points_per_100_g_value
                                    FoodUnit.MILLILITER -> R.string.points_per_100_ml_value
                                },
                                cost.roundToInt().grouped(locale),
                            )
                        } else {
                            stringResource(food.unit.kcalText, food.unitKcal.grouped(locale))
                        },
                        onPick = { viewModel.pick(food) },
                        onDelete = { viewModel.forget(food) },
                    )
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FoodUnit.entries.forEach { item ->
                FilterChip(
                    selected = unit == item,
                    onClick = { viewModel.setUnit(item) },
                    label = { Text(stringResource(item.label)) },
                )
            }
        }
        // Side by side while both labels have room on one line, otherwise one under the other.
        BoxWithConstraints {
            val beside = maxWidth / LocalDensity.current.fontScale >= 300.dp
            val each = if (beside) (maxWidth - 12.dp) / 2 else maxWidth
            FairRow {
                NumberField(
                    draft.kcal, viewModel::setKcal, stringResource(unit.kcalLabel), state.kcalValue != null,
                    Modifier.width(each).focusRequester(kcalField),
                    error = stringResource(R.string.number_whole_range, 0.grouped(locale), unit.maxKcal.grouped(locale)),
                )
                NumberField(
                    draft.amount, viewModel::setAmount, stringResource(unit.amountLabel), state.amountValue != null,
                    Modifier.width(each), decimal = true,
                    error = stringResource(R.string.number_above_zero, unit.maxAmount.toInt().grouped(locale)),
                    imeAction = ImeAction.Done,
                )
            }
        }
        if (state.countsPortion && prefill != null) {
            val liquid = prefill.unit == FoodUnit.MILLILITER
            NumberField(
                draft.portionSize, viewModel::setPortionSize,
                stringResource(if (liquid) R.string.portion_size_ml else R.string.portion_size_g),
                state.portionSizeOk,
                Modifier.fillMaxWidth(),
                decimal = true,
                supportingText = stringResource(
                    if (liquid) R.string.portion_size_help_ml else R.string.portion_size_help_g,
                    (prefill.unitKcal ?: 0).grouped(locale),
                ),
                error = stringResource(R.string.number_above_zero, FoodUnit.GRAM.maxAmount.toInt().grouped(locale)),
            )
        }
        if (prefill != null && unit == prefill.unit) {
            val quickAmounts = listOfNotNull(
                prefill.servingAmount?.let { R.string.one_serving to it },
                prefill.packageAmount?.let { R.string.whole_package to it },
            )
            if (quickAmounts.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickAmounts.forEach { (label, value) ->
                        val text = value.short(locale)
                        SuggestionChip(
                            onClick = { viewModel.setAmount(text) },
                            label = { Text(stringResource(label, stringResource(unit.amountText, text))) },
                        )
                    }
                }
            }
        }
        val total = state.total
        if (total != null && !state.totalOk) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(
                    stringResource(R.string.entry_too_large, MAX_ENTRY_KCAL.grouped(locale)),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        } else if (total != null && state.amountValue != unit.basis) {
            Text(stringResource(R.string.total_kcal, total.grouped(locale)), style = MaterialTheme.typography.titleMedium)
        }

        MacroFields(state, viewModel)
        if (counting == Counting.POINTS) PointsOfFood(state, viewModel)

        // An ingredient belongs to no meal and is not kept as a food of its own.
        if (state.forRecipe) return@EntrySheet
        // Which meal the food belongs to is the user's to say, when the form was not opened for one.
        if (draft.meal == null) Text(stringResource(R.string.choose_meal), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Meal.entries.forEach {
                FilterChip(
                    modifier = Modifier.testTag("meal_${it.name}"),
                    selected = draft.meal == it,
                    onClick = { viewModel.setMeal(it) },
                    label = { Text(stringResource(it.label)) },
                )
            }
        }

        if (!state.alreadySaved) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(draft.remember, role = Role.Checkbox, onValueChange = viewModel::setRemember),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = draft.remember, onCheckedChange = null)
                Text(
                    stringResource(if (state.match == null) R.string.remember_food else R.string.update_saved_food),
                    Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}

/** One of the two ways to find a food instead of typing it in. Its text stays on one line. */
@Composable
private fun FindButton(icon: Painter, text: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) {
        Icon(icon, null, Modifier.size(20.dp))
        Text(text, Modifier.padding(start = 8.dp), softWrap = false, maxLines = 1)
    }
}

@Composable
private fun Notice(notice: PrefillNotice) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            stringResource(
                when (notice) {
                    PrefillNotice.NOT_FOUND -> R.string.notice_not_found
                    PrefillNotice.STORE_BARCODE -> R.string.notice_store_barcode
                    PrefillNotice.NO_CALORIES -> R.string.notice_no_calories
                },
            ),
            Modifier.padding(16.dp),
        )
    }
}

@get:StringRes
private val FoodUnit.label: Int
    get() = when (this) {
        FoodUnit.PORTION -> R.string.unit_portion
        FoodUnit.GRAM -> R.string.unit_gram
        FoodUnit.MILLILITER -> R.string.unit_milliliter
    }

/**
 * Protein, carbohydrates and fat, for as much as the calories apply to. They are optional, so the fields stay
 * folded away until the user asks for them or the food comes with them.
 */
@Composable
private fun MacroFields(state: FoodFormState, viewModel: FoodFormViewModel) {
    val draft = state.draft ?: return
    val locale = appLocale()
    val given = draft.protein.isNotEmpty() || draft.carbs.isNotEmpty() || draft.fat.isNotEmpty() ||
        draft.saturatedFat.isNotEmpty() || draft.sugar.isNotEmpty() || draft.fiber.isNotEmpty()
    var open by rememberSaveable { mutableStateOf(false) }
    if (!open && !given) {
        TextButton(onClick = { open = true }) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(stringResource(R.string.macros_add), Modifier.padding(start = 8.dp))
        }
        return
    }
    val unit = draft.unit
    val range = stringResource(R.string.macro_range, unit.maxMacroGrams().short(locale))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(
                when (unit) {
                    FoodUnit.PORTION -> R.string.macros_per_portion
                    FoodUnit.GRAM -> R.string.macros_per_100_g
                    FoodUnit.MILLILITER -> R.string.macros_per_100_ml
                },
            ),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        FairRow {
            NumberField(
                draft.protein, viewModel::setProtein, stringResource(R.string.protein_g), state.proteinOk,
                decimal = true, error = range,
            )
            NumberField(
                draft.carbs, viewModel::setCarbs, stringResource(R.string.carbs_g), state.carbsOk,
                decimal = true, error = range,
            )
            NumberField(
                draft.fat, viewModel::setFat, stringResource(R.string.fat_g), state.fatOk,
                decimal = true, error = range,
            )
        }
        // What points are counted from, besides the calories and the protein.
        FairRow {
            NumberField(
                draft.saturatedFat, viewModel::setSaturatedFat, stringResource(R.string.saturated_fat_g), state.saturatedFatOk,
                decimal = true, error = range,
            )
            NumberField(
                draft.sugar, viewModel::setSugar, stringResource(R.string.sugar_g), state.sugarOk,
                decimal = true, error = range,
            )
            NumberField(
                draft.fiber, viewModel::setFiber, stringResource(R.string.fiber_g), state.fiberOk,
                decimal = true, error = range, imeAction = ImeAction.Done,
            )
        }
    }
}

/** What the entry costs in points, and the switch for a food that costs nothing. */
@Composable
private fun PointsOfFood(state: FoodFormState, viewModel: FoodFormViewModel) {
    val draft = state.draft ?: return
    val points = state.points
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (points != null) {
            Text(
                stringResource(R.string.points_of_entry, points.grouped(appLocale())),
                Modifier.testTag("entry_points"),
                style = MaterialTheme.typography.titleMedium,
            )
            // With the calories alone the figure is a rough one, and the user should know what would sharpen it.
            if (!draft.zeroPoint && state.pointsPerKcal == null && state.macros == null) {
                Text(
                    stringResource(R.string.points_from_calories_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(draft.zeroPoint, role = Role.Switch, onValueChange = viewModel::setZeroPoint)
                .testTag("zero_point"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(stringResource(R.string.zero_point_food), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.zero_point_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = draft.zeroPoint, onCheckedChange = null)
        }
    }
}

@get:StringRes
private val FoodUnit.kcalLabel: Int
    get() = when (this) {
        FoodUnit.PORTION -> R.string.kcal_per_portion
        FoodUnit.GRAM -> R.string.kcal_per_100_g
        FoodUnit.MILLILITER -> R.string.kcal_per_100_ml
    }

@get:StringRes
private val FoodUnit.amountLabel: Int
    get() = when (this) {
        FoodUnit.PORTION -> R.string.portions
        FoodUnit.GRAM -> R.string.grams
        FoodUnit.MILLILITER -> R.string.milliliters
    }

/** An amount with its unit, such as "30 g". */
@get:StringRes
private val FoodUnit.amountText: Int
    get() = if (this == FoodUnit.MILLILITER) R.string.milliliters_value else R.string.grams_value

/** Calories with what they apply to, such as "370 kcal per 100 g". */
@get:StringRes
val FoodUnit.kcalText: Int
    get() = when (this) {
        FoodUnit.PORTION -> R.string.kcal_value
        FoodUnit.GRAM -> R.string.kcal_per_100_g_value
        FoodUnit.MILLILITER -> R.string.kcal_per_100_ml_value
    }

@Composable
private fun SavedFoodRow(food: SavedFood, kcalText: String, onPick: () -> Unit, onDelete: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(onClick = onPick).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(food.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(kcalText, Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Clear, stringResource(R.string.forget_food, food.name))
        }
    }
}
