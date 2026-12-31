package com.kalorisparare.app.ui.settings

import androidx.compose.ui.platform.LocalContext
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.ui.nav.Shell
import kotlinx.serialization.Serializable

/** The settings screen, which the gear on every main screen opens. */
@Serializable
data object Settings : NavKey

fun EntryProviderScope<NavKey>.settingsEntries(shell: Shell) {
    entry<Settings> {
        val settings = shell.container.settings
        val viewModel = viewModel { SettingsViewModel(settings) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        // Only builds made for testing have the developer's part.
        val developer = LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        SettingsScreen(
            state,
            onTheme = viewModel::setTheme,
            onFeverTest = viewModel::setFeverTest.takeIf { developer },
            onBack = shell.navigator::back,
        )
    }
}
