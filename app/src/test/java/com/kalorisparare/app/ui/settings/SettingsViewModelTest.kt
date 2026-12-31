package com.kalorisparare.app.ui.settings

import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.InMemoryPreferences
import com.kalorisparare.app.data.ThemeChoice
import com.kalorisparare.app.ui.common.MainDispatcherRule
import com.kalorisparare.app.ui.common.await
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val file = InMemoryPreferences()

    @Test fun `the app follows the system until the user chooses`() = runBlocking {
        assertEquals(ThemeChoice.SYSTEM, AppSettings(file).theme.first())
    }

    @Test fun `the chosen theme is stored and is there after a restart`() = runBlocking {
        val viewModel = SettingsViewModel(AppSettings(file))
        val collecting = launch { viewModel.state.collect {} }
        viewModel.state.await { it.theme == ThemeChoice.SYSTEM }

        viewModel.setTheme(ThemeChoice.DARK)

        viewModel.state.await { it.theme == ThemeChoice.DARK }
        assertEquals(ThemeChoice.DARK, AppSettings(file).theme.first())
        collecting.cancel()
    }

    @Test fun `a choice that cannot be stored is told and the theme stays`() = runBlocking {
        val viewModel = SettingsViewModel(AppSettings(file))
        val collecting = launch { viewModel.state.collect {} }
        viewModel.setTheme(ThemeChoice.LIGHT)
        viewModel.state.await { it.theme == ThemeChoice.LIGHT }

        file.failure = IOException("no space left")
        viewModel.setTheme(ThemeChoice.DARK)

        val state = viewModel.state.await { it.failed }
        assertEquals(ThemeChoice.LIGHT, state.theme)
        collecting.cancel()
    }
}
