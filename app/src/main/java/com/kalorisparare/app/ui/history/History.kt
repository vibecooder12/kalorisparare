package com.kalorisparare.app.ui.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.HistoryScreen
import com.kalorisparare.app.ui.HistoryViewModel
import com.kalorisparare.app.ui.common.MainHeader
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.settings.Settings
import kotlinx.serialization.Serializable

/** The tab with the last days compared with the goal. */
@Serializable
data object HistoryTab : NavKey

fun EntryProviderScope<NavKey>.historyEntries(shell: Shell) {
    entry<HistoryTab> {
        val container = shell.container
        val viewModel = viewModel { HistoryViewModel(createSavedStateHandle(), container.repository, container.today) }
        // The app may have been left open past midnight.
        LifecycleResumeEffect(viewModel) {
            viewModel.refreshToday()
            onPauseOrDispose {}
        }
        Column(Modifier.fillMaxSize()) {
            MainHeader(stringResource(R.string.tab_history), onSettings = { shell.navigator.open(Settings) })
            HistoryScreen(viewModel, onOpenDay = shell.navigator::showDay)
        }
    }
}
