package com.kalorisparare.app.ui.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.MAX_ENTRY_KCAL
import com.kalorisparare.app.domain.MAX_MINUTES
import com.kalorisparare.app.ui.EntrySheet
import com.kalorisparare.app.ui.NumberField
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.grouped

@Composable
fun ExerciseSheet(state: ExerciseFormState, viewModel: ExerciseFormViewModel, onDismiss: () -> Unit) {
    val locale = appLocale()
    EntrySheet(
        title = stringResource(if (state.editing) R.string.edit_exercise else R.string.add_exercise),
        canSave = state.canSave,
        onSave = viewModel::save,
        onDelete = if (state.editing) viewModel::delete else null,
        onDismiss = onDismiss,
        failed = state.failed,
    ) {
        val draft = state.draft ?: return@EntrySheet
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
    }
}
