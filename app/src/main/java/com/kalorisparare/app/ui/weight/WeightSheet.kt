package com.kalorisparare.app.ui.weight

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.EntrySheet
import com.kalorisparare.app.ui.NumberField
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.FairRow
import com.kalorisparare.app.ui.day.longDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun WeightSheet(state: LogWeightState, viewModel: LogWeightViewModel, onDismiss: () -> Unit) {
    val locale = appLocale()
    EntrySheet(
        title = stringResource(if (state.changing) R.string.weight_change_title else R.string.log_weight),
        canSave = state.canSave,
        onSave = viewModel::save,
        onDelete = if (state.changing) viewModel::delete else null,
        onDismiss = onDismiss,
        failed = state.failed,
    ) {
        val draft = state.draft ?: return@EntrySheet
        NumberField(
            draft.kg, viewModel::setKg, stringResource(R.string.weight_field), state.kgValue != null,
            Modifier.fillMaxWidth(),
            decimal = true,
            error = stringResource(R.string.weight_field_error),
            imeAction = ImeAction.Done,
        )
        FairRow {
            StepButton(R.string.weight_step_down, R.string.weight_decrease) { viewModel.step(up = false) }
            StepButton(R.string.weight_step_up, R.string.weight_increase) { viewModel.step(up = true) }
        }
        DateButton(state.date, state.today, viewModel::setDate)
        state.replaces?.takeIf { !state.changing }?.let { there ->
            Text(
                stringResource(R.string.weight_replaces, longDate(there.date, locale), there.kg.oneDecimal(locale)),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StepButton(text: Int, description: Int, onClick: () -> Unit) {
    val spoken = stringResource(description)
    OutlinedButton(onClick, Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
        Text(stringResource(text))
    }
}

/** The day the weight is for. Pressing it opens a calendar that ends today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateButton(date: LocalDate, today: LocalDate, onDate: (LocalDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val locale = appLocale()
    val day = longDate(date, locale)
    val choose = stringResource(R.string.choose_date)
    OutlinedButton(
        onClick = { picking = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { onClick(choose, null) },
    ) {
        Text(
            when (date) {
                today -> stringResource(R.string.weight_day_named, stringResource(R.string.today), day)
                today.minusDays(1) -> stringResource(R.string.weight_day_named, stringResource(R.string.yesterday), day)
                else -> day
            },
        )
    }

    if (picking) {
        // The date picker works in UTC milliseconds.
        fun LocalDate.millis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date.millis(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.millis()
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(picker) }
    }
}
