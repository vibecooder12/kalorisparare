package com.kalorisparare.app.ui.goal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.GoalScreen
import com.kalorisparare.app.ui.GoalViewModel
import com.kalorisparare.app.ui.common.MainHeader
import com.kalorisparare.app.ui.day.DiaryTab
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.settings.Settings
import kotlinx.serialization.Serializable

/** The tab with the goal form. */
@Serializable
data object GoalTab : NavKey

fun EntryProviderScope<NavKey>.goalEntries(shell: Shell) {
    entry<GoalTab> {
        val container = shell.container
        val viewModel = viewModel { GoalViewModel(container.repository, container.today) }

        // The diary shows the new goal, so that is where a saved goal leads.
        val saved by viewModel.saved.collectAsStateWithLifecycle()
        val goalSaved = stringResource(R.string.goal_saved)
        val couldNotSave = stringResource(R.string.could_not_save)
        LaunchedEffect(saved) {
            when (saved) {
                true -> {
                    shell.messages.show(goalSaved)
                    shell.navigator.open(DiaryTab)
                }
                false -> shell.messages.show(couldNotSave)
                null -> return@LaunchedEffect
            }
            viewModel.savedShown()
        }

        // The screen is still `ui/GoalScreen.kt` and has its own heading, so the header only holds the gear
        // until the screen takes the header in.
        Column(Modifier.fillMaxSize()) {
            MainHeader(onSettings = { shell.navigator.open(Settings) }) {}
            GoalScreen(viewModel, onSaved = {})
        }
    }
}
