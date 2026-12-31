package com.kalorisparare.app.ui.exercise

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.domain.STANDARD_WEIGHT_KG
import com.kalorisparare.app.domain.TrainingActivity
import com.kalorisparare.app.domain.TrainingGroup
import com.kalorisparare.app.domain.matchesSearch
import com.kalorisparare.app.domain.searchActivities
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.BackButton
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.short
import java.util.Locale

/**
 * The list of activities to choose from: the ones the user logged lately first, then every preset under its
 * heading with its calories per minute at the user's weight. With a search, the ones that match. An activity of
 * the user's own, with a name and calories they type, can always be chosen.
 *
 * @param onPick a preset was chosen.
 * @param onOwn an activity of the user's own was chosen, with the name to start with, which may be empty.
 */
@Composable
fun ExercisePickerScreen(
    state: ExercisePickerState,
    onQuery: (String) -> Unit,
    onPick: (TrainingActivity) -> Unit,
    onOwn: (String) -> Unit,
    onLogWeight: () -> Unit,
    onBack: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val locale = appLocale()
    val query = state.query
    val names = rememberActivityNames()

    // The search is done with when something is chosen: the keyboard goes down and stays down under the form, so
    // that back from the form shows the list, and back from the list leaves it.
    fun searchDone() {
        keyboard?.hide()
        focus.clearFocus()
    }
    val pick: (TrainingActivity) -> Unit = {
        searchDone()
        onPick(it)
    }
    val pickOwn: (String) -> Unit = {
        searchDone()
        onOwn(it)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onBack)
            // The keyboard stays down until the field is touched: most of the time the activity is in the list.
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                label = { Text(stringResource(R.string.exercise_search)) },
                singleLine = true,
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        IconButton(onClick = { onQuery("") }) {
                            Icon(Icons.Default.Clear, stringResource(R.string.clear))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { searchDone() }),
                modifier = Modifier.weight(1f),
            )
        }

        if (!state.loaded) return@Column
        val found = remember(query, names) { searchActivities(query) { names.getValue(it) } }
        val recent = state.recent

        // What the search finds is at the top of the list, so a new search shows the list from its top, wherever
        // the user had scrolled to. Coming back to the same search leaves the list where it was.
        val list = rememberLazyListState()
        var shownFor by rememberSaveable { mutableStateOf(query) }
        LaunchedEffect(query) {
            if (shownFor != query) {
                shownFor = query
                list.scrollToItem(0)
            }
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), state = list) {
            if (query.isBlank()) {
                item { WeightNote(state.weightKg, locale, onLogWeight) }
                if (recent.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.exercise_recent)) }
                    items(recent, key = { "recent ${it.id}" }) { entry ->
                        RecentRow(entry, state.weightKg, locale, pick, pickOwn)
                    }
                }
                item { SectionTitle(stringResource(R.string.exercise_own)) }
                item { OwnRow(name = "", pickOwn) }
                TrainingGroup.entries.forEach { group ->
                    item { SectionTitle(stringResource(group.nameRes)) }
                    items(found.filter { it.group == group }, key = { it.id }) { activity ->
                        ActivityRow(activity, state.weightKg, locale) { pick(activity) }
                    }
                }
            } else {
                // What the user has named themselves is found by its name too.
                val own = recent.filter { it.activity == null && matchesSearch(query, it.name) }
                if (found.isEmpty() && own.isEmpty()) {
                    item { Text(stringResource(R.string.exercise_no_match), Modifier.padding(vertical = 16.dp)) }
                }
                items(own, key = { "recent ${it.id}" }) { entry ->
                    RecentRow(entry, state.weightKg, locale, pick, pickOwn)
                }
                items(found, key = { it.id }) { activity ->
                    ActivityRow(activity, state.weightKg, locale) { pick(activity) }
                }
                item { OwnRow(name = query.trim(), pickOwn) }
            }
            item {
                Column(
                    Modifier.padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Small(stringResource(R.string.activities_counted))
                    Small(stringResource(R.string.activities_estimate))
                    Small(stringResource(R.string.activities_source))
                }
            }
        }
    }
}

/** Which weight the figures in the list are for, and the way to log one when there is none. */
@Composable
private fun WeightNote(weightKg: Double?, locale: Locale, onLogWeight: () -> Unit) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (weightKg != null) {
            Small(stringResource(R.string.activities_weight_logged, weightKg.short(locale)))
        } else {
            Small(stringResource(R.string.activities_weight_standard, STANDARD_WEIGHT_KG.short(locale)))
            OutlinedButton(onClick = onLogWeight) { Text(stringResource(R.string.log_weight)) }
        }
    }
}

@Composable
private fun Small(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun ActivityRow(activity: TrainingActivity, weightKg: Double?, locale: Locale, onClick: () -> Unit) {
    val rate = stringResource(R.string.activities_rate, activity.kcalPerMinute(weightKg).asRate(locale))
    ListRow(stringResource(activity.nameRes), rate, onClick)
}

/**
 * Something the user logged lately. A preset says how long it was last time, and the form starts with that. An
 * activity of the user's own says its minutes and calories, and the form starts with both.
 */
@Composable
private fun RecentRow(
    entry: ExerciseEntry,
    weightKg: Double?,
    locale: Locale,
    onPick: (TrainingActivity) -> Unit,
    onOwn: (String) -> Unit,
) {
    val activity = TrainingActivity.byId(entry.activity)
    val minutes = entry.minutes?.let { stringResource(R.string.minutes_short, it) }
    if (activity != null) {
        val rate = stringResource(R.string.activities_rate, activity.kcalPerMinute(weightKg).asRate(locale))
        val last = minutes?.let { stringResource(R.string.exercise_last_time, it) }
        ListRow(stringResource(activity.nameRes), listOfNotNull(rate, last).joinToString(" · ")) { onPick(activity) }
    } else {
        val kcal = stringResource(R.string.kcal_value, entry.kcal.grouped(locale))
        val detail = stringResource(R.string.exercise_last_time, listOfNotNull(minutes, kcal).joinToString(" · "))
        ListRow(entry.name, detail) { onOwn(entry.name) }
    }
}

/** The way to an activity that is not in the list. With [name], it is what the user searched for. */
@Composable
private fun OwnRow(name: String, onOwn: (String) -> Unit) {
    val title =
        if (name.isEmpty()) stringResource(R.string.exercise_own_new)
        else stringResource(R.string.exercise_own_named, name)
    ListRow(title, stringResource(R.string.exercise_own_detail)) { onOwn(name) }
}

@Composable
private fun ListRow(title: String, detail: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(top = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            detail,
            Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider()
    }
}
