package com.kalorisparare.app.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R

/**
 * The top of a main screen, one that has a tab in the bar: the title to the left, the screen's own actions to the
 * right of it and the gear that opens the settings last.
 *
 * @param title what the screen is called. A screen whose title does more than name it gives its own content,
 *   as the diary does with its date.
 * @param actions icon buttons for what can be done on this screen as a whole.
 */
@Composable
fun MainHeader(
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    title: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = title)
        actions()
        IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, stringResource(R.string.settings))
        }
    }
}

/** A main screen's header with a plain text as its title. */
@Composable
fun MainHeader(
    title: String,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    MainHeader(onSettings, modifier, actions) {
        Text(
            title,
            Modifier.padding(start = 12.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}

/** The top of a screen that was opened from another one: an arrow back and the title. */
@Composable
fun BackHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
    }
}
