package com.kalorisparare.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalorisparare.app.R
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.domain.DaySummary
import com.kalorisparare.app.domain.FoodUnit
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@get:StringRes
val Meal.label: Int
    get() = when (this) {
        Meal.BREAKFAST -> R.string.meal_breakfast
        Meal.LUNCH -> R.string.meal_lunch
        Meal.DINNER -> R.string.meal_dinner
        Meal.SNACK -> R.string.meal_snack
    }

@Composable
fun DayScreen(viewModel: DayViewModel, snackbar: SnackbarHostState, onSetGoal: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val date by viewModel.date.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val form by viewModel.form.collectAsStateWithLifecycle()
    val savedFoods by viewModel.savedFoods.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val undo = stringResource(R.string.undo)
    val deleted = stringResource(R.string.entry_deleted)
    fun offerUndo(restore: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(deleted, undo, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) restore()
        }
    }

    Column(Modifier.fillMaxSize()) {
        DateBar(date, today, onDate = viewModel::showDate)
        val day = state ?: return@Column
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SummaryCard(day.summary, onSetGoal) }
            Meal.entries.forEach { meal ->
                item(key = meal.name) {
                    val entries = day.food.filter { it.meal == meal }
                    FoodSection(
                        meal = meal,
                        entries = entries,
                        onAdd = { viewModel.open(EntryForm.Food(meal)) },
                        onEdit = { viewModel.open(EntryForm.Food(meal, it)) },
                    )
                }
            }
            item(key = "exercise") {
                ExerciseSection(
                    entries = day.exercise,
                    onAdd = { viewModel.open(EntryForm.Exercise()) },
                    onEdit = { viewModel.open(EntryForm.Exercise(it)) },
                )
            }
        }
    }

    when (val open = form) {
        is EntryForm.Food -> FoodSheet(
            form = open,
            date = date,
            savedFoods = savedFoods,
            onSave = viewModel::saveFood,
            onDelete = { entry ->
                viewModel.deleteFood(entry)
                offerUndo { viewModel.restoreFood(entry) }
            },
            onDeleteSaved = viewModel::deleteSavedFood,
            onSearch = { meal, query -> viewModel.open(EntryForm.Search(meal, query)) },
            onScan = { meal -> viewModel.open(EntryForm.Scan(meal)) },
            onDismiss = viewModel::closeForm,
        )
        is EntryForm.Exercise -> ExerciseSheet(
            entry = open.entry,
            date = date,
            onSave = viewModel::saveExercise,
            onDelete = { entry ->
                viewModel.deleteExercise(entry)
                offerUndo { viewModel.restoreExercise(entry) }
            },
            onDismiss = viewModel::closeForm,
        )
        // Search and scan cover the whole screen and are shown by App.
        is EntryForm.Search, is EntryForm.Scan, null -> {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateBar(date: LocalDate, today: LocalDate, onDate: (LocalDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val locale = appLocale()
    val label = when (date) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        today.plusDays(1) -> stringResource(R.string.tomorrow)
        else -> date.format(DateTimeFormatter.ofPattern("EEEE", locale)).replaceFirstChar { it.titlecase(locale) }
    }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onDate(date.minusDays(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_day))
        }
        Column(
            Modifier
                .weight(1f)
                .clickable(onClickLabel = stringResource(R.string.choose_date)) { picking = true }
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.titleLarge)
            Text(
                longDate(date, locale),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onDate(date.plusDays(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_day))
        }
    }

    if (picking) {
        // The date picker works in UTC milliseconds.
        val picker = rememberDatePickerState(date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    picking = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                if (date != today) {
                    TextButton(onClick = {
                        onDate(today)
                        picking = false
                    }) { Text(stringResource(R.string.today)) }
                }
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) { DatePicker(picker) }
    }
}

fun longDate(date: LocalDate, locale: Locale): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMMMyyyy")
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

@Composable
private fun SummaryCard(summary: DaySummary, onSetGoal: () -> Unit) {
    val locale = appLocale()
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val remaining = summary.remaining
            val budget = summary.budget
            if (remaining == null || budget == null) {
                Text(stringResource(R.string.no_goal_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.no_goal_body), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onSetGoal) { Text(stringResource(R.string.set_goal)) }
            } else {
                Column {
                    Text(abs(remaining).grouped(locale), style = MaterialTheme.typography.displayMedium)
                    Text(
                        stringResource(if (remaining >= 0) R.string.kcal_left else R.string.kcal_over),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                LinearProgressIndicator(
                    progress = { if (budget > 0) (summary.eaten.toFloat() / budget).coerceIn(0f, 1f) else 1f },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                )
            }
            Row(Modifier.fillMaxWidth()) {
                summary.goal?.let { Figure(R.string.goal, it.grouped(locale), Modifier.weight(1f)) }
                Figure(R.string.eaten, summary.eaten.grouped(locale), Modifier.weight(1f))
                Figure(R.string.burned, summary.burned.grouped(locale), Modifier.weight(1f))
            }
            if (summary.goal != null && summary.burned > 0 && !summary.exerciseAddsToBudget) {
                Text(stringResource(R.string.exercise_not_added), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Figure(@StringRes label: Int, value: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun FoodSection(
    meal: Meal,
    entries: List<FoodEntry>,
    onAdd: () -> Unit,
    onEdit: (FoodEntry) -> Unit,
) {
    val locale = appLocale()
    val name = stringResource(meal.label)
    Section(name, entries.sumOf { it.kcal }, stringResource(R.string.add_food_to, name), onAdd) {
        entries.forEach { entry ->
            val amount = entry.amount.short(locale)
            val detail = when (entry.unit) {
                FoodUnit.PORTION ->
                    if (entry.amount == 1.0) null
                    else stringResource(R.string.portions_of, amount, entry.unitKcal.grouped(locale))
                FoodUnit.GRAM -> stringResource(R.string.grams_value, amount)
                FoodUnit.MILLILITER -> stringResource(R.string.milliliters_value, amount)
            }
            EntryRow(entry.name, detail, entry.kcal) { onEdit(entry) }
        }
    }
}

@Composable
private fun ExerciseSection(entries: List<ExerciseEntry>, onAdd: () -> Unit, onEdit: (ExerciseEntry) -> Unit) {
    Section(
        title = stringResource(R.string.exercise),
        total = entries.sumOf { it.kcal },
        addLabel = stringResource(R.string.add_exercise),
        onAdd = onAdd,
    ) {
        entries.forEach { entry ->
            EntryRow(entry.name, entry.minutes?.let { stringResource(R.string.minutes_short, it) }, entry.kcal) {
                onEdit(entry)
            }
        }
    }
}

@Composable
private fun Section(title: String, total: Int, addLabel: String, onAdd: () -> Unit, rows: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (total > 0) {
                Text(
                    stringResource(R.string.kcal_value, total.grouped(appLocale())),
                    Modifier.padding(end = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            FilledTonalIconButton(onClick = onAdd) { Icon(Icons.Default.Add, addLabel) }
        }
        rows()
    }
}

@Composable
private fun EntryRow(name: String, detail: String?, kcal: Int, onClick: () -> Unit) {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.edit), onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            stringResource(R.string.kcal_value, kcal.grouped(appLocale())),
            Modifier.padding(start = 12.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
