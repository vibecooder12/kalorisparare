package com.kalorisparare.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.SavedFood
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.MAX_ENTRY_KCAL
import com.kalorisparare.app.domain.MAX_MINUTES
import com.kalorisparare.app.domain.toDecimalOrNull
import com.kalorisparare.app.domain.totalKcal
import java.time.LocalDate

private const val VISIBLE_SAVED_FOODS = 5

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodSheet(
    form: EntryForm.Food,
    date: LocalDate,
    savedFoods: List<SavedFood>,
    onSave: (FoodEntry, Boolean, String?) -> Unit,
    onDelete: (FoodEntry) -> Unit,
    onDeleteSaved: (SavedFood) -> Unit,
    onSearch: (Meal, String) -> Unit,
    onScan: (Meal) -> Unit,
    onDismiss: () -> Unit,
) {
    val existing = form.entry
    val prefill = form.prefill
    val locale = appLocale()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: prefill?.name ?: "") }
    var unit by rememberSaveable { mutableStateOf(existing?.unit ?: prefill?.unit ?: FoodUnit.PORTION) }
    var kcal by rememberSaveable { mutableStateOf((existing?.unitKcal ?: prefill?.unitKcal)?.toString() ?: "") }
    var amount by rememberSaveable {
        mutableStateOf((existing?.amount ?: prefill?.amount ?: 1.0).short(locale))
    }
    var meal by rememberSaveable { mutableStateOf(form.meal) }
    var remember by rememberSaveable { mutableStateOf(prefill?.remember ?: false) }

    val kcalValue = kcal.toIntIn(0..unit.maxKcal)
    val amountValue = amount.toDecimalOrNull()?.takeIf { it > 0 && it <= unit.maxAmount }
    val total = if (kcalValue != null && amountValue != null) totalKcal(kcalValue, amountValue, unit) else null
    val totalOk = total != null && total <= MAX_ENTRY_KCAL
    val match = savedFoods.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    val alreadySaved = match != null && match.unitKcal == kcalValue && match.unit == unit &&
        (prefill?.barcode == null || prefill.barcode == match.barcode)

    EntrySheet(
        title = stringResource(if (existing == null) R.string.add_food else R.string.edit_food),
        canSave = name.isNotBlank() && totalOk,
        onSave = {
            if (kcalValue != null && amountValue != null && total != null) {
                onSave(
                    FoodEntry(
                        id = existing?.id ?: 0,
                        date = existing?.date ?: date,
                        meal = meal,
                        name = name.trim(),
                        unitKcal = kcalValue,
                        amount = amountValue,
                        unit = unit,
                        kcal = total,
                    ),
                    remember && !alreadySaved,
                    prefill?.barcode,
                )
            }
        },
        onDelete = existing?.let { { onDelete(it) } },
        onDismiss = onDismiss,
    ) {
        prefill?.notice?.let { Notice(it) }
        if (existing == null && prefill == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { onSearch(meal, name.trim()) }, Modifier.weight(1f)) {
                    Icon(Icons.Default.Search, null, Modifier.size(20.dp))
                    Text(stringResource(R.string.search), Modifier.padding(start = 8.dp))
                }
                FilledTonalButton(onClick = { onScan(meal) }, Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_barcode), null, Modifier.size(20.dp))
                    Text(stringResource(R.string.scan), Modifier.padding(start = 8.dp))
                }
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.food_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        val suggestions = savedFoods
            .filter { it != match && it.name.contains(name.trim(), ignoreCase = true) }
            .take(VISIBLE_SAVED_FOODS)
        if (existing == null && prefill == null && suggestions.isNotEmpty()) {
            Column {
                Text(stringResource(R.string.saved_foods), style = MaterialTheme.typography.titleSmall)
                suggestions.forEach { food ->
                    SavedFoodRow(
                        food = food,
                        kcalText = stringResource(food.unit.kcalText, food.unitKcal.grouped(locale)),
                        onPick = {
                            name = food.name
                            unit = food.unit
                            kcal = food.unitKcal.toString()
                            amount = food.amount.short(locale)
                        },
                        onDelete = { onDeleteSaved(food) },
                    )
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FoodUnit.entries.forEach { item ->
                FilterChip(
                    selected = unit == item,
                    onClick = {
                        // "1" makes sense for portions and "100" for weights, so swap amounts nobody typed.
                        if (unit.basis != item.basis && (prefill != null || amountValue == unit.basis)) {
                            amount = item.basis.short(locale)
                        }
                        // Calories from the database are per 100 g or ml and would be wrong per portion.
                        if (unit.basis != item.basis && prefill?.unitKcal != null) {
                            kcal = if (item.basis == prefill.unit.basis) prefill.unitKcal.toString() else ""
                        }
                        unit = item
                    },
                    label = { Text(stringResource(item.label)) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(kcal, { kcal = it }, stringResource(unit.kcalLabel), kcalValue != null, Modifier.weight(1f))
            NumberField(
                amount, { amount = it }, stringResource(unit.amountLabel), amountValue != null,
                Modifier.weight(1f), decimal = true,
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
                            onClick = { amount = text },
                            label = { Text(stringResource(label, stringResource(unit.amountText, text))) },
                        )
                    }
                }
            }
        }
        if (total != null && !totalOk) {
            Text(
                stringResource(R.string.entry_too_large, MAX_ENTRY_KCAL.grouped(locale)),
                color = MaterialTheme.colorScheme.error,
            )
        } else if (total != null && amountValue != unit.basis) {
            Text(stringResource(R.string.total_kcal, total.grouped(locale)), style = MaterialTheme.typography.titleMedium)
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Meal.entries.forEach {
                FilterChip(selected = meal == it, onClick = { meal = it }, label = { Text(stringResource(it.label)) })
            }
        }

        if (!alreadySaved) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(remember, role = Role.Checkbox) { remember = it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = remember, onCheckedChange = null)
                Text(
                    stringResource(if (match == null) R.string.remember_food else R.string.update_saved_food),
                    Modifier.padding(start = 12.dp),
                )
            }
        }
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

@Composable
fun ExerciseSheet(
    entry: ExerciseEntry?,
    date: LocalDate,
    onSave: (ExerciseEntry) -> Unit,
    onDelete: (ExerciseEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(entry?.name ?: "") }
    var kcal by rememberSaveable { mutableStateOf(entry?.kcal?.toString() ?: "") }
    var minutes by rememberSaveable { mutableStateOf(entry?.minutes?.toString() ?: "") }
    val kcalValue = kcal.toIntIn(1..MAX_ENTRY_KCAL)
    val minutesValue = minutes.toIntIn(1..MAX_MINUTES)
    val minutesOk = minutes.isBlank() || minutesValue != null

    EntrySheet(
        title = stringResource(if (entry == null) R.string.add_exercise else R.string.edit_exercise),
        canSave = name.isNotBlank() && kcalValue != null && minutesOk,
        onSave = {
            if (kcalValue != null) {
                onSave(ExerciseEntry(entry?.id ?: 0, entry?.date ?: date, name.trim(), minutesValue, kcalValue))
            }
        },
        onDelete = entry?.let { { onDelete(it) } },
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.exercise_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(kcal, { kcal = it }, stringResource(R.string.kcal_burned), kcalValue != null, Modifier.weight(1f))
            NumberField(minutes, { minutes = it }, stringResource(R.string.minutes_optional), minutesOk, Modifier.weight(1f))
        }
    }
}

/** A field for numbers that turns red once it holds something that can't be used. */
@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    valid: Boolean,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    supportingText: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = value.isNotBlank() && !valid,
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntrySheet(
    title: String,
    canSave: Boolean,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            content()
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Button(onClick = onSave, enabled = canSave) { Text(stringResource(R.string.save)) }
            }
        }
    }
}
