package com.kalorisparare.app.ui.settings

import com.kalorisparare.app.data.LanguageChoice
import com.kalorisparare.app.data.AppColor
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.ThemeChoice
import com.kalorisparare.app.domain.Counting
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
    /** The colour of the app, or null until it has been read. */
    val color: AppColor? = null,
    /** The language of the app, or null until it has been read. */
    val language: LanguageChoice? = null,
    /** What the diary is counted in, or null until it has been read. */
    val counting: Counting? = null,
)

class SettingsViewModel(private val settings: AppSettings) : ViewModel() {
    private val failed = MutableStateFlow(false)

    val state: StateFlow<SettingsState> = combine(settings.theme, settings.feverTest, failed, settings.developer, settings.color, ::SettingsState)
        .combine(settings.language) { state, language -> state.copy(language = language) }
        .combine(settings.counting) { state, counting -> state.copy(counting = counting) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    /** Stores the choice. The whole app follows what is stored, so nothing else is needed for it to change. */
    fun setTheme(choice: ThemeChoice) {
        viewModelScope.launch { failed.value = !stored { settings.setTheme(choice) } }
    }

    /** Stores the choice. The screen that is open follows what is stored, and is made anew in that language. */
    fun setLanguage(choice: LanguageChoice) {
        viewModelScope.launch { failed.value = !stored { settings.setLanguage(choice) } }
    }

    /** Stores the choice. The diary, the history and the forms follow what is stored. */
    fun setCounting(counting: Counting) {
        viewModelScope.launch { failed.value = !stored { settings.setCounting(counting) } }
    }

    fun setColor(color: AppColor) {
        viewModelScope.launch { failed.value = !stored { settings.setColor(color) } }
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
