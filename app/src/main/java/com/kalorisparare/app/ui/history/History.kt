package com.kalorisparare.app.ui.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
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
        // The screen is still `ui/HistoryScreen.kt` and has its own heading, so the header only holds the gear
        // until the screen takes the header in.
        Column(Modifier.fillMaxSize()) {
            MainHeader(onSettings = { shell.navigator.open(Settings) }) {}
            HistoryScreen(viewModel, onOpenDay = shell.navigator::showDay)
        }
    }
}
