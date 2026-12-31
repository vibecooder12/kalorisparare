package com.kalorisparare.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import com.kalorisparare.app.domain.SuggestedGoal
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

private val weeklyChanges = listOf(-1.0, -0.75, -0.5, -0.25, 0.0, 0.25, 0.5)

@get:StringRes
private val ActivityLevel.label: Int
    get() = when (this) {
        ActivityLevel.SEDENTARY -> R.string.activity_sedentary
        ActivityLevel.LIGHT -> R.string.activity_light
        ActivityLevel.MODERATE -> R.string.activity_moderate
        ActivityLevel.HIGH -> R.string.activity_high
    }

@Composable
fun GoalScreen(viewModel: GoalViewModel, onSaved: () -> Unit) {
    val stored by viewModel.settings.collectAsStateWithLifecycle()
    stored?.let { settings ->
        GoalForm(settings, onSave = { new, kcal ->
            viewModel.save(new, kcal)
            onSaved()
        })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalForm(stored: GoalSettings, onSave: (GoalSettings, Int) -> Unit) {
    val locale = appLocale()
    val today = LocalDate.now()
    var mode by rememberSaveable { mutableStateOf(stored.mode) }
    var manual by rememberSaveable { mutableStateOf(stored.manualKcal?.toString() ?: "") }
    var sex by rememberSaveable { mutableStateOf(stored.sex) }
    var birthYear by rememberSaveable { mutableStateOf(stored.birthYear?.toString() ?: "") }
    var height by rememberSaveable { mutableStateOf(stored.heightCm?.short(locale) ?: "") }
    var weight by rememberSaveable { mutableStateOf(stored.weightKg?.short(locale) ?: "") }
    var activity by rememberSaveable { mutableStateOf(stored.activity) }
    var weeklyChange by rememberSaveable { mutableDoubleStateOf(stored.weeklyChangeKg) }
    var exerciseAdds by rememberSaveable { mutableStateOf(stored.exerciseAddsToBudget) }

    val birthYears = today.year - GoalCalculator.ageRange.last..today.year - GoalCalculator.ageRange.first
    val settings = GoalSettings(
        mode = mode,
        manualKcal = manual.toIntIn(GoalCalculator.manualRange),
        sex = sex,
        birthYear = birthYear.toIntIn(birthYears),
        heightCm = height.toDecimalIn(GoalCalculator.heightRange),
        weightKg = weight.toDecimalIn(GoalCalculator.weightRange),
        activity = activity,
        weeklyChangeKg = weeklyChange,
        exerciseAddsToBudget = exerciseAdds,
    )
    val suggestion = GoalCalculator.suggest(settings, today)
    val goal = if (mode == GoalMode.MANUAL) settings.manualKcal else suggestion?.kcal

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.goal_title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            GoalMode.entries.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = mode == item,
                    onClick = { mode = item },
                    shape = SegmentedButtonDefaults.itemShape(index, GoalMode.entries.size),
                ) {
                    Text(stringResource(if (item == GoalMode.SUGGESTED) R.string.mode_suggested else R.string.mode_manual))
                }
            }
        }

        if (mode == GoalMode.MANUAL) {
            NumberField(
                manual, { manual = it }, stringResource(R.string.manual_goal), settings.manualKcal != null,
                Modifier.fillMaxWidth(),
                supportingText = stringResource(
                    R.string.allowed_range,
                    GoalCalculator.manualRange.first.grouped(locale),
                    GoalCalculator.manualRange.last.grouped(locale),
                ),
            )
        } else {
            Label(R.string.sex)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(sex == Sex.FEMALE, { sex = Sex.FEMALE }, { Text(stringResource(R.string.female)) })
                FilterChip(sex == Sex.MALE, { sex = Sex.MALE }, { Text(stringResource(R.string.male)) })
            }
            NumberField(
                birthYear, { birthYear = it }, stringResource(R.string.birth_year), settings.birthYear != null,
                Modifier.fillMaxWidth(),
                supportingText = stringResource(R.string.adults_only),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(
                    height, { height = it }, stringResource(R.string.height_cm), settings.heightCm != null,
                    Modifier.weight(1f), decimal = true,
                )
                NumberField(
                    weight, { weight = it }, stringResource(R.string.weight_kg), settings.weightKg != null,
                    Modifier.weight(1f), decimal = true,
                )
            }

            Label(R.string.activity)
            Text(
                stringResource(R.string.activity_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.selectableGroup()) {
                ActivityLevel.entries.forEach { level ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(activity == level, role = Role.RadioButton) { activity = level },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = activity == level, onClick = null)
                        Text(stringResource(level.label), Modifier.padding(start = 12.dp))
                    }
                }
            }

            Label(R.string.weekly_change)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                weeklyChanges.forEach { change ->
                    val text = when {
                        change == 0.0 -> stringResource(R.string.keep_weight)
                        change > 0 -> stringResource(R.string.kg_value, "+" + change.short(locale))
                        else -> stringResource(R.string.kg_value, "\u2212" + (-change).short(locale))
                    }
                    FilterChip(weeklyChange == change, { weeklyChange = change }, { Text(text) })
                }
            }
            SuggestionCard(suggestion, sex, weeklyChange)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(exerciseAdds, role = Role.Switch) { exerciseAdds = it },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(stringResource(R.string.exercise_adds), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.exercise_adds_help),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = exerciseAdds, onCheckedChange = null)
        }

        Button(
            onClick = { goal?.let { onSave(settings, it) } },
            enabled = goal != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.save_goal)) }
    }
}

@Composable
private fun Label(@StringRes text: Int) {
    Text(stringResource(text), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun SuggestionCard(suggestion: SuggestedGoal?, sex: Sex?, wantedChangeKg: Double) {
    val locale = appLocale()
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (suggestion == null) {
                Text(stringResource(R.string.suggestion_missing))
                return@Column
            }
            Text(stringResource(R.string.suggested_goal), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.kcal_per_day, suggestion.kcal.grouped(locale)),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(stringResource(R.string.maintenance, suggestion.maintenanceKcal.grouped(locale)))
            if (suggestion.raisedToMinimum) Text(minimumNote(suggestion, sex, wantedChangeKg, locale))
            Text(stringResource(R.string.estimate_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** What the user gets when the pace they chose would take them below the lowest goal: that goal, and its pace. */
@Composable
private fun minimumNote(suggestion: SuggestedGoal, sex: Sex?, wantedChangeKg: Double, locale: Locale): String {
    val minimum = stringResource(
        if (sex == Sex.FEMALE) R.string.goal_minimum_female else R.string.goal_minimum_male,
        suggestion.kcal.grouped(locale),
    )
    val pace = abs(suggestion.weeklyChangeKg).short(locale)
    val wanted = abs(wantedChangeKg).short(locale)
    val outcome = when {
        // Only when keeping the weight takes less than the lowest goal.
        suggestion.weeklyChangeKg > 0 -> stringResource(R.string.goal_minimum_gain, pace)
        suggestion.weeklyChangeKg == 0.0 -> stringResource(R.string.goal_minimum_no_change)
        // The goal was raised by so little that the pace still rounds to the chosen one.
        pace == wanted -> stringResource(R.string.goal_minimum_loss_same, pace)
        else -> stringResource(R.string.goal_minimum_loss, pace, wanted)
    }
    return "$minimum $outcome"
}
