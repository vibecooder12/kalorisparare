package com.kalorisparare.app.ui.recipe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.RecipeIngredient
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.MAX_RECIPE_GRAMS
import com.kalorisparare.app.domain.MAX_RECIPE_PORTIONS
import com.kalorisparare.app.domain.RecipeWithIngredients
import com.kalorisparare.app.domain.UnitMacros
import com.kalorisparare.app.ui.NumberField
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.BackHeader
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.short
import java.util.Locale
import kotlin.math.roundToInt

/** @param recipes the newest first, or null until they have been read. */
@Composable
fun RecipesScreen(
    recipes: List<RecipeWithIngredients>?,
    onLog: (RecipeWithIngredients) -> Unit,
    onEdit: (RecipeWithIngredients) -> Unit,
    onNew: () -> Unit,
    onBack: () -> Unit,
) {
    val locale = appLocale()
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.recipes), onBack)
        if (recipes == null) return@Column
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(if (recipes.isEmpty()) R.string.recipes_empty else R.string.recipes_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onNew, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(stringResource(R.string.recipe_new), Modifier.padding(start = 8.dp))
                    }
                }
            }
            items(recipes, key = { it.recipe.id }) { recipe ->
                val name = recipe.recipe.name.ifBlank { stringResource(R.string.recipe_unnamed) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = recipe.usable, onClickLabel = stringResource(R.string.recipe_log)) { onLog(recipe) }
                        .heightIn(min = 64.dp)
                        .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (recipe.usable) {
                                stringResource(
                                    R.string.recipe_row, recipe.recipe.portions.short(locale),
                                    recipe.kcalPerPortion.grouped(locale),
                                )
                            } else {
                                stringResource(R.string.recipe_no_ingredients)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onEdit(recipe) }) {
                        Icon(Icons.Default.Edit, stringResource(R.string.recipe_edit, name))
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeEditorScreen(
    state: RecipeEditorState,
    onName: (String) -> Unit,
    onPortions: (String) -> Unit,
    onCooked: (String) -> Unit,
    onAddIngredient: () -> Unit,
    onIngredient: (RecipeIngredient) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    val locale = appLocale()
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.recipe), onBack)
        val recipe = state.recipe ?: return@Column
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = onName,
                label = { Text(stringResource(R.string.recipe_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            NumberField(
                state.portions, onPortions, stringResource(R.string.recipe_portions), state.portionsValue != null,
                Modifier.fillMaxWidth(),
                decimal = true,
                error = stringResource(R.string.number_above_zero, MAX_RECIPE_PORTIONS.toInt().grouped(locale)),
                imeAction = ImeAction.Done,
            )

            Column {
                Text(
                    stringResource(R.string.recipe_ingredients),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                if (recipe.ingredients.isEmpty()) {
                    Text(
                        stringResource(R.string.recipe_no_ingredients),
                        Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                recipe.ingredients.forEach { ingredient ->
                    FlowRow(
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = stringResource(R.string.edit)) { onIngredient(ingredient) }
                            .heightIn(min = 56.dp)
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.padding(end = 12.dp)) {
                            Text(ingredient.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                amountOf(ingredient, locale),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(stringResource(R.string.kcal_value, ingredient.kcal.grouped(locale)))
                    }
                    HorizontalDivider()
                }
                OutlinedButton(onClick = onAddIngredient, modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(stringResource(R.string.recipe_add_ingredient), Modifier.padding(start = 8.dp))
                }
            }

            val sum = recipe.ingredientGrams
            NumberField(
                state.cooked, onCooked, stringResource(R.string.recipe_cooked), state.cookedOk,
                Modifier.fillMaxWidth(),
                decimal = true,
                supportingText = if (sum != null) {
                    stringResource(R.string.recipe_cooked_help_sum, sum.roundToInt().grouped(locale))
                } else {
                    stringResource(R.string.recipe_cooked_help_needed)
                },
                error = stringResource(R.string.recipe_cooked_error, MAX_RECIPE_GRAMS.toInt().grouped(locale)),
                imeAction = ImeAction.Done,
            )

            if (recipe.usable) Summary(recipe, locale)
            if (state.failed) {
                Text(
                    stringResource(R.string.could_not_save),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
            }
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.recipe_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun amountOf(ingredient: RecipeIngredient, locale: Locale): String {
    val amount = ingredient.amount.short(locale)
    return when (ingredient.unit) {
        FoodUnit.PORTION -> stringResource(R.string.portions_of, amount, ingredient.unitKcal.grouped(locale))
        FoodUnit.GRAM -> stringResource(R.string.grams_value, amount)
        FoodUnit.MILLILITER -> stringResource(R.string.milliliters_value, amount)
    }
}

/** What the dish adds up to: all of it, one portion and, when it has a weight, 100 g. */
@Composable
private fun Summary(recipe: RecipeWithIngredients, locale: Locale) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable
            fun kcal(value: Int, grams: Double?) = if (grams == null) {
                stringResource(R.string.kcal_value, value.grouped(locale))
            } else {
                stringResource(R.string.recipe_kcal_grams, value.grouped(locale), grams.roundToInt().grouped(locale))
            }
            Line(R.string.recipe_total, kcal(recipe.kcal, recipe.grams), null, locale)
            Line(R.string.recipe_per_portion, kcal(recipe.kcalPerPortion, recipe.gramsPerPortion), recipe.macrosPerPortion, locale)
            recipe.kcalPer100?.takeIf { recipe.byWeight }?.let {
                Line(R.string.recipe_per_100, stringResource(R.string.kcal_value, it.grouped(locale)), recipe.macrosPer100, locale)
            }
            if (recipe.withoutMacros > 0) {
                Text(
                    pluralStringResource(R.plurals.recipe_macros_missing, recipe.withoutMacros, recipe.withoutMacros),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(label: Int, value: String, macros: UnitMacros?, locale: Locale) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(label), Modifier.padding(end = 12.dp))
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        if (macros != null) {
            Text(
                stringResource(
                    R.string.recipe_macros,
                    (macros.protein ?: 0.0).short(locale), (macros.carbs ?: 0.0).short(locale), (macros.fat ?: 0.0).short(locale),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
