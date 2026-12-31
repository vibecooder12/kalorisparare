package com.kalorisparare.app.ui

import com.kalorisparare.app.domain.FEVER_BONUS_KCAL
import com.kalorisparare.app.domain.FEVER_STREAK_DAYS
import androidx.compose.ui.res.pluralStringResource
import java.time.LocalDate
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.domain.Points
import androidx.compose.ui.platform.testTag
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.Sex
import com.kalorisparare.app.domain.SuggestedGoal
import com.kalorisparare.app.ui.common.MainHeader
import java.time.format.DateTimeFormatter
import androidx.compose.material3.HorizontalDivider
import com.kalorisparare.app.domain.MacroPreset
import com.kalorisparare.app.ui.goal.label
import java.time.format.FormatStyle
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

/**
 * @property next the next day that can be a fever day.
 * @property streak how many days in a row, up to yesterday, the calorie goal has been kept.
 */
data class FeverInfo(val next: LocalDate, val streak: Int)

@Composable
fun GoalScreen(
    viewModel: GoalViewModel,
    macroPreset: MacroPreset?,
    fever: FeverInfo?,
    onSettings: () -> Unit,
    onLogWeight: () -> Unit,
    onMacroGoal: () -> Unit,
    counting: Counting = Counting.CALORIES,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        MainHeader(stringResource(R.string.goal_title), onSettings)
        state?.let {
            GoalForm(
                it, macroPreset, fever, viewModel::edit, viewModel::save, viewModel::takeOffer, viewModel::keepGoal,
                onLogWeight, onMacroGoal, counting,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalForm(
    state: GoalFormState,
    macroPreset: MacroPreset?,
    fever: FeverInfo?,
    edit: ((GoalDraft) -> GoalDraft) -> Unit,
    onSave: () -> Unit,
    onTakeOffer: () -> Unit,
    onKeepGoal: () -> Unit,
    onLogWeight: () -> Unit,
    onMacroGoal: () -> Unit,
    counting: Counting,
) {
    val locale = appLocale()
    val draft = state.draft
    val settings = state.settings
    val suggestion = state.suggestion

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val goalInForce = state.goalInForce
        if (state.offer != null && goalInForce != null) OfferCard(state.offer, goalInForce, onTakeOffer, onKeepGoal)

        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            GoalMode.entries.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = draft.mode == item,
                    onClick = { edit { it.copy(mode = item) } },
                    shape = SegmentedButtonDefaults.itemShape(index, GoalMode.entries.size),
                ) {
                    Text(stringResource(if (item == GoalMode.SUGGESTED) R.string.mode_suggested else R.string.mode_manual))
                }
            }
        }

        if (draft.mode == GoalMode.MANUAL) {
            NumberField(
                draft.manual, { text -> edit { it.copy(manual = text) } }, stringResource(R.string.manual_goal),
                settings.manualKcal != null,
                Modifier.fillMaxWidth(),
                supportingText = stringResource(
                    R.string.allowed_range,
                    GoalCalculator.manualRange.first.grouped(locale),
                    GoalCalculator.manualRange.last.grouped(locale),
                ),
                imeAction = ImeAction.Done,
            )
        } else {
            Label(R.string.sex)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(draft.sex == Sex.FEMALE, { edit { it.copy(sex = Sex.FEMALE) } }, { Text(stringResource(R.string.female)) })
                FilterChip(draft.sex == Sex.MALE, { edit { it.copy(sex = Sex.MALE) } }, { Text(stringResource(R.string.male)) })
            }
            NumberField(
                draft.birthYear, { text -> edit { it.copy(birthYear = text) } }, stringResource(R.string.birth_year),
                settings.birthYear != null,
                Modifier.fillMaxWidth(),
                supportingText = stringResource(R.string.adults_only),
            )
            // One field on each line: side by side their labels did not fit with large text.
            NumberField(
                draft.height, { text -> edit { it.copy(height = text) } }, stringResource(R.string.height_cm),
                settings.heightCm != null,
                Modifier.fillMaxWidth(), decimal = true,
                error = rangeText(GoalCalculator.heightRange),
                imeAction = if (state.weight == null) ImeAction.Next else ImeAction.Done,
            )
            if (state.weight == null) {
                NumberField(
                    draft.weight, { text -> edit { it.copy(weight = text) } }, stringResource(R.string.weight_kg),
                    state.typedWeight != null,
                    Modifier.fillMaxWidth(), decimal = true,
                    supportingText = stringResource(R.string.goal_weight_first),
                    error = rangeText(GoalCalculator.weightRange),
                    imeAction = ImeAction.Done,
                )
            } else {
                LoggedWeight(state.weight, onLogWeight)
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
                            .selectable(draft.activity == level, role = Role.RadioButton) { edit { it.copy(activity = level) } },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = draft.activity == level, onClick = null)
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
                    FilterChip(draft.weeklyChange == change, { edit { it.copy(weeklyChange = change) } }, { Text(text) })
                }
            }
            SuggestionCard(suggestion, draft.sex, draft.weeklyChange)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(draft.exerciseAdds, role = Role.Switch) { on -> edit { it.copy(exerciseAdds = on) } },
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
            Switch(checked = draft.exerciseAdds, onCheckedChange = null)
        }

        // In points, the budget follows the calorie goal: this is what the goal above gives.
        val goalKcal = state.goal
        if (counting == Counting.POINTS && goalKcal != null) PointsBudget(goalKcal)

        Button(onClick = onSave, enabled = state.goal != null, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.save_goal))
        }

        // The macro goal is a choice of its own, stored when it is made: it is not part of the form above.
        if (macroPreset != null) {
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(stringResource(R.string.macro_goal), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(macroPreset.label) + ": " +
                            stringResource(R.string.macro_shares, macroPreset.protein, macroPreset.carbs, macroPreset.fat),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onMacroGoal) { Text(stringResource(R.string.macro_goal_change)) }
            }
        }

        if (fever != null) {
            HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.fever_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.fever_rule, FEVER_STREAK_DAYS.toString(), FEVER_BONUS_KCAL.grouped(locale)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(fever.next)
                Text(
                    stringResource(R.string.fever_next, day) + " " +
                        pluralStringResource(R.plurals.fever_streak, fever.streak, fever.streak),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun rangeText(range: ClosedFloatingPointRange<Double>): String {
    val locale = appLocale()
    return stringResource(R.string.allowed_range, range.start.short(locale), range.endInclusive.short(locale))
}

/** The user's weight comes from the weight log once it has one, and is changed there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoggedWeight(weight: WeightEntry, onLogWeight: () -> Unit) {
    val locale = appLocale()
    val date = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(stringResource(R.string.goal_weight), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.goal_weight_logged, weight.kg.short(locale), weight.date.format(date)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onLogWeight) { Text(stringResource(R.string.goal_weight_change)) }
    }
}

/** A new weight or a new year has moved the suggestion. The goal stays until the user takes the new one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfferCard(offer: SuggestedGoal, goalInForce: Int, onTake: () -> Unit, onKeep: () -> Unit) {
    val locale = appLocale()
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.goal_offer_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(R.string.goal_offer_body, offer.kcal.grouped(locale), goalInForce.grouped(locale)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onTake) { Text(stringResource(R.string.goal_offer_take, offer.kcal.grouped(locale))) }
                OutlinedButton(onClick = onKeep) {
                    Text(stringResource(R.string.goal_offer_keep, goalInForce.grouped(locale)))
                }
            }
        }
    }
}

@Composable
private fun Label(@StringRes text: Int) {
    Text(stringResource(text), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

/** The points a day that a calorie goal of [goalKcal] gives, with how they are counted. */
@Composable
private fun PointsBudget(goalKcal: Int) {
    val locale = appLocale()
    Card(Modifier.fillMaxWidth().testTag("points_budget")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.points_budget_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.points_per_day, Points.budget(goalKcal).grouped(locale)),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(stringResource(R.string.weekly_points_extra, Points.weekly(Points.budget(goalKcal)).grouped(locale)))
            Text(
                stringResource(
                    R.string.points_budget_help,
                    goalKcal.grouped(locale),
                    Points.ZERO_FOOD_KCAL.grouped(locale),
                    Points.KCAL_PER_POINT.toInt().grouped(locale),
                    Points.MINIMUM_BUDGET.grouped(locale),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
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
