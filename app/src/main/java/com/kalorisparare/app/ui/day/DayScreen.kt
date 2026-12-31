package com.kalorisparare.app.ui.day

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LargeFloatingActionButton
import com.kalorisparare.app.ui.common.neonBorder
import com.kalorisparare.app.domain.MacroPreset
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.domain.DaySummary
import com.kalorisparare.app.domain.Points
import com.kalorisparare.app.domain.WeeklyPoints
import com.kalorisparare.app.ui.counted
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.FairRow
import com.kalorisparare.app.ui.common.MainHeader
import com.kalorisparare.app.ui.exercise.exerciseTitle
import com.kalorisparare.app.ui.food.label
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.short
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * @param onDate the user chose a day.
 * @param onMove the user stepped that many days forward, or back with a negative number.
 */
@Composable
fun DayScreen(
    state: DayState,
    macroPreset: MacroPreset?,
    onDate: (LocalDate) -> Unit,
    onMove: (Long) -> Unit,
    onSetGoal: () -> Unit,
    onAdd: () -> Unit,
    onMoveFood: (FoodEntry, Meal) -> Unit,
    onEditFood: (FoodEntry) -> Unit,
    onEditExercise: (ExerciseEntry) -> Unit,
    onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        MainHeader(
            onSettings = onSettings,
            actions = {
                IconButton(onClick = { onMove(-1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_day))
                }
                IconButton(onClick = { onMove(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_day))
                }
            },
        ) { DateTitle(state.date, state.today, onDate) }

        val day = state.content ?: return@Column
        Box(Modifier.weight(1f)) {
        LazyColumn(
            // Room under the last card, so that it can be scrolled clear of the round button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 136.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SummaryCard(day.summary, day.weekly, onSetGoal) }
            if (day.food.isNotEmpty()) item(key = "split") { SplitCard(day.food, macroPreset, day.summary.calorieBudget, counting = day.summary.counting) }
            Meal.entries.forEach { meal ->
                item(key = meal.name) {
                    FoodSection(meal, day.food.filter { it.meal == meal }, day.summary.counting, onEdit = onEditFood, onMove = onMoveFood)
                }
            }
            item(key = "exercise") { ExerciseSection(day.exercise, day.summary.counting, onEdit = onEditExercise) }
        }
        AddButton(onAdd, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
        }
    }
}

/** The day as the screen's title. Pressing it opens a calendar to choose another day from. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RowScope.DateTitle(date: LocalDate, today: LocalDate, onDate: (LocalDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val locale = appLocale()
    val label = when (date) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        today.plusDays(1) -> stringResource(R.string.tomorrow)
        else -> date.format(DateTimeFormatter.ofPattern("EEEE", locale)).replaceFirstChar { it.titlecase(locale) }
    }

    Column(
        Modifier
            .weight(1f)
            .clickable(onClickLabel = stringResource(R.string.choose_date)) { picking = true }
            .semantics { heading() }
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
    ) {
        // A long weekday in a large font is made smaller rather than cut off or broken in two.
        val style = MaterialTheme.typography.headlineSmall
        Text(
            label,
            style = style,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = style.fontSize),
        )
        Text(
            longDate(date, locale),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
                // The slot puts what it is given on top of each other, so the two buttons get a row of their own.
                Row {
                    if (date != today) {
                        TextButton(onClick = {
                            onDate(today)
                            picking = false
                        }) { Text(stringResource(R.string.today)) }
                    }
                    TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) }
                }
            },
        ) { DatePicker(picker) }
    }
}

fun longDate(date: LocalDate, locale: Locale): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMMMyyyy")
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

@Composable
private fun SummaryCard(summary: DaySummary, weekly: WeeklyPoints?, onSetGoal: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        BoxWithConstraints(Modifier.padding(20.dp)) {
            // In a wide window, as on a phone held sideways, the figures go beside the calories that are left
            // instead of under them, so that the card leaves room for the meals.
            val wide = maxWidth >= 560.dp
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Budget(summary, onSetGoal)
                        }
                        Figures(summary, Modifier.weight(1f))
                    }
                } else {
                    Budget(summary, onSetGoal)
                    Figures(summary, Modifier.fillMaxWidth())
                }
                if (summary.fever) Fever(summary.bonus, summary.counting)
                val remaining = summary.remaining
                if (weekly != null) {
                    Text(
                        stringResource(
                            R.string.weekly_points_left,
                            maxOf(0, weekly.left).grouped(appLocale()), weekly.allowance.grouped(appLocale()),
                        ),
                        Modifier.testTag("weekly_points"),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                when {
                    remaining == null || remaining >= 0 -> {}
                    // What the day goes over by comes out of the week's points for as long as they last.
                    weekly != null && weekly.left >= 0 ->
                        Text(stringResource(R.string.weekly_points_used_today, (-remaining).grouped(appLocale())), style = MaterialTheme.typography.bodyLarge)
                    weekly != null -> OverGoal(-weekly.left, summary.counting, R.string.over_weekly_points)
                    else -> OverGoal(-remaining, summary.counting)
                }
                if (summary.goal != null && summary.burned > 0 && !summary.exerciseAddsToBudget) {
                    Text(stringResource(R.string.exercise_not_added), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** The round button at the bottom of the diary, which stays in place while the day scrolls under it. */
@Composable
private fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    LargeFloatingActionButton(onClick = onClick, modifier = modifier, shape = CircleShape) {
        Icon(Icons.Default.Add, stringResource(R.string.add_entry), Modifier.size(36.dp))
    }
}

/** The news that today is a fever day, with what it adds to the day's calories. */
@Composable
private fun Fever(bonus: Int, counting: Counting) {
    Surface(
        modifier = Modifier.neonBorder(),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(stringResource(R.string.fever_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (counting == Counting.POINTS) R.string.fever_banner_points else R.string.fever_banner, bonus.grouped(appLocale())), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** The warning that more has been eaten than the day's goal allows: a sign and words, in the colours for a fault. */
@Composable
private fun OverGoal(over: Int, counting: Counting, @StringRes points: Int = R.string.over_goal_points) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Warning, contentDescription = null)
            Text(stringResource(if (counting == Counting.POINTS) points else R.string.over_goal, over.grouped(appLocale())), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** What is left of the day's calories, or the invitation to set a goal. */
@Composable
private fun Budget(summary: DaySummary, onSetGoal: () -> Unit) {
    val locale = appLocale()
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
                stringResource(
                    when {
                        summary.counting == Counting.POINTS -> if (remaining >= 0) R.string.points_left else R.string.points_over
                        remaining >= 0 -> R.string.kcal_left
                        else -> R.string.kcal_over
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        LinearProgressIndicator(
            progress = { if (budget > 0) (summary.eaten.toFloat() / budget).coerceIn(0f, 1f) else 1f },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        )
    }
}

@Composable
private fun Figures(summary: DaySummary, modifier: Modifier = Modifier) {
    val locale = appLocale()
    FairRow(modifier, spacing = 16.dp) {
        summary.goal?.let { Figure(R.string.goal, (it + summary.bonus).grouped(locale)) }
        Figure(R.string.eaten, summary.eaten.grouped(locale))
        Figure(R.string.burned, summary.burned.grouped(locale))
    }
}

@Composable
private fun Figure(@StringRes label: Int, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, softWrap = false, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleLarge, softWrap = false, maxLines = 1)
    }
}

@Composable
private fun FoodSection(
    meal: Meal,
    entries: List<FoodEntry>,
    counting: Counting,
    onEdit: (FoodEntry) -> Unit,
    onMove: (FoodEntry, Meal) -> Unit,
) {
    val locale = appLocale()
    val name = stringResource(meal.label)
    val points = counting == Counting.POINTS
    Section(name, entries.sumOf { if (points) it.points else it.kcal }, counting) {
        entries.forEach { entry ->
            val amount = entry.amount.short(locale)
            val detail = when (entry.unit) {
                FoodUnit.PORTION ->
                    if (entry.amount == 1.0) null
                    else stringResource(R.string.portions_of, amount, entry.unitKcal.grouped(locale))
                FoodUnit.GRAM -> stringResource(R.string.grams_value, amount)
                FoodUnit.MILLILITER -> stringResource(R.string.milliliters_value, amount)
            }
            // Holding a food down offers the other meals to move it to.
            var moving by remember(entry.id) { mutableStateOf(false) }
            Box {
                EntryRow(entry.name, detail, (if (points) entry.points else entry.kcal).counted(counting), onLongClick = { moving = true }) { onEdit(entry) }
                DropdownMenu(expanded = moving, onDismissRequest = { moving = false }) {
                    Text(
                        stringResource(R.string.move_to),
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Meal.entries.filter { it != meal }.forEach { other ->
                        DropdownMenuItem(
                            text = { Text(stringResource(other.label), style = MaterialTheme.typography.bodyLarge) },
                            onClick = { moving = false; onMove(entry, other) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("move_${other.name}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseSection(entries: List<ExerciseEntry>, counting: Counting, onEdit: (ExerciseEntry) -> Unit) {
    // In points, exercise is worth what its calories are, as in the day's summary.
    fun counted(kcal: Int) = if (counting == Counting.POINTS) Points.fromKcal(kcal) else kcal
    Section(stringResource(R.string.exercise), counted(entries.sumOf { it.kcal }), counting) {
        entries.forEach { entry ->
            val minutes = entry.minutes?.let { stringResource(R.string.minutes_short, it) }
            EntryRow(exerciseTitle(entry), minutes, counted(entry.kcal).counted(counting)) { onEdit(entry) }
        }
    }
}

@Composable
private fun Section(title: String, total: Int, counting: Counting, rows: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (total > 0) {
                Text(
                    total.counted(counting),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        rows()
    }
}

@Composable
private fun EntryRow(name: String, detail: String?, value: String, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClickLabel = stringResource(R.string.edit),
                onLongClickLabel = if (onLongClick != null) stringResource(R.string.move) else null,
                onLongClick = onLongClick,
                onClick = onClick,
            )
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
            value,
            Modifier.padding(start = 12.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
