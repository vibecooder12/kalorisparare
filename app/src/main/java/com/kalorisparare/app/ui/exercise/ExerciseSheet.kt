package com.kalorisparare.app.ui.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.MAX_ENTRY_KCAL
import com.kalorisparare.app.domain.MAX_MINUTES
import com.kalorisparare.app.domain.TrainingActivity
import com.kalorisparare.app.ui.EntrySheet
import com.kalorisparare.app.ui.NumberField
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.short
import java.util.Locale

/** The lengths that one tap gives. */
private val QUICK_MINUTES = listOf(15, 30, 45, 60, 90)

/**
 * @param onChangeActivity the user wants to choose the activity anew in the list.
 * @param onLogWeight the user wants to log their weight, which the calories per minute are counted on.
 */
@Composable
fun ExerciseSheet(
    state: ExerciseFormState,
    viewModel: ExerciseFormViewModel,
    onChangeActivity: () -> Unit,
    onLogWeight: () -> Unit,
    onDismiss: () -> Unit,
) {
    val presetName = state.activity?.let { stringResource(it.nameRes) }
    EntrySheet(
        title = stringResource(if (state.editing) R.string.edit_exercise else R.string.add_exercise),
        canSave = state.canSave,
        onSave = { viewModel.save(presetName) },
        onDelete = if (state.editing) viewModel::delete else null,
        onDismiss = onDismiss,
        failed = state.failed,
    ) {
        val draft = state.draft ?: return@EntrySheet
        val activity = state.activity
        val rate = state.rate
        if (activity != null && rate != null) {
            PresetFields(state, draft, activity, rate, viewModel, onChangeActivity, onLogWeight)
        } else {
            OwnFields(state, draft, viewModel, onChangeActivity)
        }
    }
}

/** A preset: what it is and gives per minute, the minutes, and the calories that follow from them. */
@Composable
private fun PresetFields(
    state: ExerciseFormState,
    draft: ExerciseDraft,
    activity: TrainingActivity,
    rate: ExerciseRate,
    viewModel: ExerciseFormViewModel,
    onChangeActivity: () -> Unit,
    onLogWeight: () -> Unit,
) {
    val locale = appLocale()
    val perMinute = rate.kcalPerMinute.asRate(locale)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(activity.nameRes), style = MaterialTheme.typography.titleMedium)
        Text(
            when (rate) {
                is ExerciseRate.Saved -> stringResource(R.string.exercise_rate_saved, perMinute)
                is ExerciseRate.AtWeight ->
                    stringResource(R.string.activities_rate_at_weight, perMinute, rate.weightKg.short(locale))
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (rate is ExerciseRate.AtWeight && !rate.logged) {
            Text(
                stringResource(R.string.activities_weight_standard, rate.weightKg.short(locale)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ButtonLine {
            OutlinedButton(onClick = onChangeActivity) { Text(stringResource(R.string.exercise_change_activity)) }
            if (rate is ExerciseRate.AtWeight && !rate.logged) {
                OutlinedButton(onClick = onLogWeight) { Text(stringResource(R.string.log_weight)) }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NumberField(
            draft.minutes, viewModel::setMinutes, stringResource(R.string.exercise_minutes), state.minutesOk,
            Modifier.fillMaxWidth(),
            error = stringResource(R.string.number_whole_range, 1.grouped(locale), MAX_MINUTES.grouped(locale)),
        )
        ButtonLine {
            QUICK_MINUTES.forEach { minutes ->
                FilterChip(
                    selected = state.minutesValue == minutes,
                    onClick = { viewModel.setMinutes(minutes.toString()) },
                    label = { Text(stringResource(R.string.minutes_short, minutes)) },
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val minutes = state.minutesValue
        val calculated = state.calculatedKcal
        NumberField(
            state.kcalText, viewModel::setKcal, stringResource(R.string.kcal_burned), state.kcalValue != null,
            Modifier.fillMaxWidth(),
            // Says which of the two figures the field holds: the calculation, or the user's own.
            supportingText = when {
                !state.followsRate && calculated != null ->
                    stringResource(R.string.exercise_kcal_own, kcalText(calculated, locale))
                !state.followsRate -> stringResource(R.string.exercise_kcal_own_no_minutes)
                minutes != null -> stringResource(
                    R.string.exercise_kcal_calculated,
                    stringResource(R.string.minutes_short, minutes),
                    stringResource(R.string.activities_rate, perMinute),
                )
                else -> stringResource(R.string.exercise_kcal_waits)
            },
            error = stringResource(R.string.number_whole_range, 1.grouped(locale), MAX_ENTRY_KCAL.grouped(locale)),
            imeAction = ImeAction.Done,
        )
        if (!state.followsRate) {
            TextButton(onClick = viewModel::followRate) { Text(stringResource(R.string.exercise_use_calculated)) }
        }
    }

    Text(
        stringResource(R.string.activities_counted),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** An activity of the user's own: a name and the calories, as the user knows them. */
@Composable
private fun OwnFields(
    state: ExerciseFormState,
    draft: ExerciseDraft,
    viewModel: ExerciseFormViewModel,
    onChangeActivity: () -> Unit,
) {
    val locale = appLocale()
    OutlinedTextField(
        value = draft.name,
        onValueChange = viewModel::setName,
        label = { Text(stringResource(R.string.exercise_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField(
            draft.kcal, viewModel::setKcal, stringResource(R.string.kcal_burned), state.kcalValue != null,
            Modifier.weight(1f),
            error = stringResource(R.string.number_whole_range, 1.grouped(locale), MAX_ENTRY_KCAL.grouped(locale)),
        )
        NumberField(
            draft.minutes, viewModel::setMinutes, stringResource(R.string.minutes_optional), state.minutesOk,
            Modifier.weight(1f),
            error = stringResource(R.string.number_whole_range, 1.grouped(locale), MAX_MINUTES.grouped(locale)),
            imeAction = ImeAction.Done,
        )
    }
    ButtonLine {
        OutlinedButton(onClick = onChangeActivity) { Text(stringResource(R.string.exercise_choose_from_list)) }
    }
}

@Composable
private fun kcalText(kcal: Int, locale: Locale): String = stringResource(R.string.kcal_value, kcal.grouped(locale))

/** Buttons or chips side by side, on more lines when the texts are too large to share one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonLine(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}
