package com.kalorisparare.app.ui.weight

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.EntrySheet
import com.kalorisparare.app.ui.common.MainHeader
import com.kalorisparare.app.ui.nav.BottomSheetSceneStrategy
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.settings.Settings
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** The tab with the weight tracker. */
@Serializable
data object WeightTab : NavKey

/**
 * The sheet in which a weight is logged. Other forms open it too, when they need the user's weight.
 *
 * @property date the day to log the weight for, or null for today.
 */
@Serializable
data class LogWeight(@Serializable(with = DateSerializer::class) val date: LocalDate? = null) : NavKey

// Both are placeholders until the weight tracker is built: the tab has its header, the sheet its title.
fun EntryProviderScope<NavKey>.weightEntries(shell: Shell) {
    entry<WeightTab> {
        Column(Modifier.fillMaxSize()) {
            MainHeader(stringResource(R.string.tab_weight), onSettings = { shell.navigator.open(Settings) })
        }
    }
    entry<LogWeight>(metadata = BottomSheetSceneStrategy.sheet()) {
        EntrySheet(
            title = stringResource(R.string.log_weight),
            canSave = false,
            onSave = {},
            onDelete = null,
            onDismiss = shell.navigator::back,
        ) {}
    }
}
