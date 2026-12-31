package com.kalorisparare.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R

/**
 * The frame of a form in a bottom sheet: its title, the form's own fields and the buttons Delete, Cancel and Save.
 * It is the content of an entry that is registered with `BottomSheetSceneStrategy.sheet()`, which gives the
 * sheet itself.
 *
 * @param onDelete null when there is nothing to delete, as in a form for a new entry.
 * @param failed true when saving or deleting did not go through. The form then says so.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntrySheet(
    title: String,
    canSave: Boolean,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    failed: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        content()
        if (failed) {
            Text(
                stringResource(R.string.could_not_save),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
            )
        }
        // The buttons go on lines of their own when the texts are too large to share one.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            itemVerticalAlignment = Alignment.CenterVertically,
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

/**
 * A field for numbers. Once it holds something that can't be used, it shows that with a warning sign and in
 * words, not with the colour alone.
 *
 * @param supportingText shown under the field at all times, such as the range that is allowed.
 * @param error what the field says while its content can't be used. Without it, the field keeps
 *   [supportingText], or says that the number can't be used.
 * @param imeAction what the keyboard's action key does: go to the next field, or [ImeAction.Done] in the last one.
 */
@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    valid: Boolean,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    supportingText: String? = null,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Next,
) {
    val wrong = value.isNotBlank() && !valid
    val message = if (wrong) error ?: supportingText ?: stringResource(R.string.number_invalid) else supportingText
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = wrong,
        trailingIcon = if (wrong) {
            { Icon(Icons.Default.Warning, contentDescription = null) }
        } else {
            null
        },
        supportingText = message?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = imeAction,
        ),
        modifier = modifier,
    )
}
