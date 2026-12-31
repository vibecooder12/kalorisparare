package com.kalorisparare.app.ui.weight

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.MainHeader
import com.kalorisparare.app.ui.day.longDate
import com.kalorisparare.app.ui.grouped
import java.util.Locale

/**
 * @param onLog the user wants to log a weight.
 * @param onChange the user wants to change the weight of a day.
 */
@Composable
fun WeightScreen(
    state: WeightState,
    onLog: () -> Unit,
    onChange: (WeightEntry) -> Unit,
    onRemove: (WeightEntry) -> Unit,
    onPeriod: (WeightPeriod) -> Unit,
    onGoal: () -> Unit,
    onSettings: () -> Unit,
    onGoalWeight: () -> Unit = {},
) {
    val locale = appLocale()
    Column(Modifier.fillMaxSize()) {
        MainHeader(stringResource(R.string.tab_weight), onSettings)
        val entries = state.entries ?: return@Column
        val latest = state.latest
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (latest == null) {
                item { NothingLogged(onLog) }
                return@LazyColumn
            }
            state.suggestion?.let { suggestion ->
                item { NewSuggestion(suggestion.kcal.grouped(locale), onGoal) }
            }
            item { Latest(state, latest, locale, onLog) }
            item { GoalWeightCard(state, locale, onGoalWeight) }
            item { Periods(state.period, onPeriod) }
            item {
                val charted = state.charted
                if (charted.isEmpty()) {
                    Text(stringResource(R.string.weight_none_in_period), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    WeightChart(charted, state.chartStart, state.today, locale)
                }
            }
            item {
                Text(
                    stringResource(R.string.weight_entries),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            // Newest first. Each one is compared with the one before it in time.
            val rows = entries.indices.reversed().map { entries[it] to entries.getOrNull(it - 1) }
            items(rows, key = { it.first.date.toEpochDay() }) { (entry, before) ->
                Column {
                    WeightRow(entry, before, locale, onChange, onRemove)
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun NothingLogged(onLog: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.weight_empty_title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(stringResource(R.string.weight_empty_text))
        LogButton(onLog)
    }
}

@Composable
private fun LogButton(onLog: () -> Unit) {
    Button(onClick = onLog, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(Icons.Default.Add, contentDescription = null)
        Text(stringResource(R.string.log_weight), Modifier.padding(start = 8.dp))
    }
}

/** The suggested goal has moved. The goal itself stays until the user takes the suggestion over in the goal form. */
@Composable
private fun NewSuggestion(kcal: String, onGoal: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.weight_new_suggestion, kcal), Modifier.padding(end = 8.dp))
            TextButton(onClick = onGoal, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.weight_open_goal))
            }
        }
    }
}

@Composable
private fun Latest(state: WeightState, latest: WeightEntry, locale: Locale, onLog: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Read as one: "Latest weight, 81,9 kg, 31 December 2026".
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(stringResource(R.string.weight_latest), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(R.string.weight_amount, latest.kg.oneDecimal(locale)),
                    style = MaterialTheme.typography.displaySmall,
                )
                Text(dayName(latest, state, locale), style = MaterialTheme.typography.bodyMedium)
            }
            state.sinceStart?.let { change ->
                val first = mediumDate(state.entries.orEmpty().first().date, locale)
                Change(stringResource(R.string.weight_since, first), change, locale)
            }
            state.lastThirtyDays?.let { Change(stringResource(R.string.weight_last_30_days), it, locale) }
            Spacer(Modifier.height(12.dp))
            LogButton(onLog)
        }
    }
}

@Composable
private fun dayName(entry: WeightEntry, state: WeightState, locale: Locale): String {
    val date = longDate(entry.date, locale)
    return when (entry.date) {
        state.today -> stringResource(R.string.weight_day_named, stringResource(R.string.today), date)
        state.today.minusDays(1) -> stringResource(R.string.weight_day_named, stringResource(R.string.yesterday), date)
        else -> date
    }
}

/** A line such as "Last 30 days  −0,6 kg". The two wrap onto lines of their own when the texts are large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Change(label: String, change: Double, locale: Locale) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, Modifier.padding(end = 12.dp))
        Text(stringResource(R.string.weight_amount, change.signed(locale)), style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Periods(chosen: WeightPeriod, onPeriod: (WeightPeriod) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (period in WeightPeriod.entries) {
            FilterChip(
                selected = period == chosen,
                onClick = { onPeriod(period) },
                label = {
                    Text(
                        stringResource(
                            when (period) {
                                WeightPeriod.MONTH -> R.string.weight_period_month
                                WeightPeriod.QUARTER -> R.string.weight_period_quarter
                                WeightPeriod.YEAR -> R.string.weight_period_year
                                WeightPeriod.ALL -> R.string.weight_period_all
                            },
                        ),
                    )
                },
                // The tick shows the choice to those who do not see the colour.
                leadingIcon = if (period == chosen) {
                    { Icon(Icons.Default.Check, contentDescription = null) }
                } else {
                    null
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
private fun WeightRow(
    entry: WeightEntry,
    before: WeightEntry?,
    locale: Locale,
    onChange: (WeightEntry) -> Unit,
    onRemove: (WeightEntry) -> Unit,
) {
    val date = longDate(entry.date, locale)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.edit)) { onChange(entry) }
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(date)
            Text(
                if (before == null) {
                    stringResource(R.string.weight_first_entry)
                } else {
                    stringResource(R.string.weight_since_previous, weightChange(before, entry).signed(locale))
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.weight_amount, entry.kg.oneDecimal(locale)),
            Modifier.padding(start = 12.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        IconButton(onClick = { onRemove(entry) }) {
            Icon(Icons.Default.Delete, stringResource(R.string.weight_remove, date))
        }
    }
}
