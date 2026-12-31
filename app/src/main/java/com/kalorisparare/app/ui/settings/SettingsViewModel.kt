package com.kalorisparare.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.ThemeChoice
import com.kalorisparare.app.ui.common.stored
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * @property theme the stored choice, or null until it has been read.
 * @property feverTest the developer's switch that makes today a fever day.
 * @property failed true when the last choice could not be stored.
 */
data class SettingsState(
    val theme: ThemeChoice? = null,
    val feverTest: Boolean = false,
    val failed: Boolean = false,
    /** True once the developer's part has been unlocked with taps on the version. */
    val developer: Boolean = false,
)

class SettingsViewModel(private val settings: AppSettings) : ViewModel() {
    private val failed = MutableStateFlow(false)

    val state: StateFlow<SettingsState> = combine(settings.theme, settings.feverTest, failed, settings.developer, ::SettingsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    /** Stores the choice. The whole app follows what is stored, so nothing else is needed for it to change. */
    fun setTheme(choice: ThemeChoice) {
        viewModelScope.launch { failed.value = !stored { settings.setTheme(choice) } }
    }

    /** Shows the developer's part of the settings from now on. */
    fun unlockDeveloper() {
        viewModelScope.launch { failed.value = !stored { settings.setDeveloper(true) } }
    }

    /** The developer's switch: makes today a fever day for as long as it is on. */
    fun setFeverTest(on: Boolean) {
        viewModelScope.launch { failed.value = !stored { settings.setFeverTest(on) } }
    }
}
