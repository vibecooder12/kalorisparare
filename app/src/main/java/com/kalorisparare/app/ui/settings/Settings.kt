package com.kalorisparare.app.ui.settings

import com.kalorisparare.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.ui.nav.Shell
import kotlinx.serialization.Serializable

private const val DEVELOPER_TAPS = 7

/** The settings screen, which the gear on every main screen opens. */
@Serializable
data object Settings : NavKey

fun EntryProviderScope<NavKey>.settingsEntries(shell: Shell) {
    entry<Settings> {
        val settings = shell.container.settings
        val viewModel = viewModel { SettingsViewModel(settings) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        // Builds made for testing have the developer's part. In other builds it is unlocked by seven taps on the
        // version, as on the phone itself.
        val developer = state.developer || LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        var taps by remember { mutableIntStateOf(0) }
        val unlocked = stringResource(R.string.developer_on)
        SettingsScreen(
            state,
            onTheme = viewModel::setTheme,
            onColor = viewModel::setColor,
            onLanguage = viewModel::setLanguage,
            onCounting = viewModel::setCounting,
            onFeverTest = viewModel::setFeverTest.takeIf { developer },
            onBack = shell.navigator::back,
            onVersionTap = {
                if (!developer && ++taps >= DEVELOPER_TAPS) {
                    viewModel.unlockDeveloper()
                    shell.messages.show(unlocked)
                }
            },
        )
    }
}
