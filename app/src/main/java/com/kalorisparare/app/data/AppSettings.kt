package com.kalorisparare.app.data

import androidx.datastore.preferences.core.doublePreferencesKey
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.domain.MacroPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

/** How the app should look: like the rest of the phone, or always light or always dark. */
enum class ThemeChoice { SYSTEM, LIGHT, DARK }

/**
 * The language of the app: the phone's, or one that the user chose for this app. Stored by name: keep the names.
 *
 * @property tag the language, or null for the phone's.
 */
enum class LanguageChoice(val tag: String?) { SYSTEM(null), SWEDISH("sv"), ENGLISH("en") }

/**
 * The colour the app is drawn in, in its light and its dark theme alike. Stored by name: keep the names.
 *
 * @property hue how far the green theme's colours are turned, in degrees of OKLCH hue.
 * @property chroma how much stronger the colours are than the green theme's.
 */
enum class AppColor(val hue: Double, val chroma: Double) {
    GREEN(0.0, 1.0),
    RED(-135.0, 1.9),
    ORANGE(-108.0, 1.5),
    PINK(-165.0, 1.6),
    PURPLE(140.0, 1.5),
    BLUE(95.0, 1.5),
}

private val Context.appSettingsFile: DataStore<Preferences> by preferencesDataStore(
    name = "app_settings",
    // A file that can't be read is replaced by an empty one: the app then looks like the phone again.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * The settings of the app itself: the theme, the macro goal, the goal weight and the developer's fever switch. They are kept in the file `app_settings`, apart from
 * the goal in `goal_settings`. Keep the file's name and the keys in it between versions.
 */
class AppSettings(private val file: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.appSettingsFile)

    private val themeKey = stringPreferencesKey("theme")

    /** The user's choice, and [ThemeChoice.SYSTEM] until they have made one. */
    val theme: Flow<ThemeChoice> = file.data
        // Storage that fails gives the look of the phone, instead of an app that does not start.
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { stored -> ThemeChoice.entries.firstOrNull { it.name == stored[themeKey] } ?: ThemeChoice.SYSTEM }
        .distinctUntilChanged()

    private val languageKey = stringPreferencesKey("language")

    /** The language the user chose, and [LanguageChoice.SYSTEM] until they have chosen. */
    val language: Flow<LanguageChoice> = file.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { stored -> LanguageChoice.entries.firstOrNull { it.name == stored[languageKey] } ?: LanguageChoice.SYSTEM }
        .distinctUntilChanged()

    /** @throws IOException if the choice can't be stored. */
    suspend fun setLanguage(choice: LanguageChoice) {
        file.edit { it[languageKey] = choice.name }
    }

    private val countingKey = stringPreferencesKey("counting")

    /** What the diary is counted in, and [Counting.CALORIES] until the user chooses points. */
    val counting: Flow<Counting> = file.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { stored -> Counting.entries.firstOrNull { it.name == stored[countingKey] } ?: Counting.CALORIES }
        .distinctUntilChanged()

    /** @throws IOException if the choice can't be stored. */
    suspend fun setCounting(counting: Counting) {
        file.edit { it[countingKey] = counting.name }
    }

    private val colorKey = stringPreferencesKey("color")

    /** The colour the user chose, and [AppColor.GREEN] until they have chosen. */
    val color: Flow<AppColor> = file.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { stored -> AppColor.entries.firstOrNull { it.name == stored[colorKey] } ?: AppColor.GREEN }
        .distinctUntilChanged()

    /** @throws IOException if the choice can't be stored. */
    suspend fun setColor(color: AppColor) {
        file.edit { it[colorKey] = color.name }
    }

    private val macroKey = stringPreferencesKey("macro_preset")
    private val feverTestKey = booleanPreferencesKey("fever_test")

    private val stored = file.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    /** How the user wants the day's calories divided, and [MacroPreset.BALANCED] until they have chosen. */
    val macroPreset: Flow<MacroPreset> = stored
        .map { stored -> MacroPreset.entries.firstOrNull { it.name == stored[macroKey] } ?: MacroPreset.BALANCED }
        .distinctUntilChanged()

    private val developerKey = booleanPreferencesKey("developer")

    /** True once the user has unlocked the developer's part of the settings. */
    val developer: Flow<Boolean> = stored.map { it[developerKey] ?: false }.distinctUntilChanged()

    /** @throws IOException if the choice can't be stored. */
    suspend fun setDeveloper(on: Boolean) {
        file.edit { it[developerKey] = on }
    }

    /** The developer's switch that makes today a fever day. Off until it is turned on. */
    val feverTest: Flow<Boolean> = stored.map { it[feverTestKey] ?: false }.distinctUntilChanged()

    private val goalWeightKey = doublePreferencesKey("goal_weight_kg")

    /** The weight the user wants to reach, in kg, or null when they have not set one. */
    val goalWeight: Flow<Double?> = stored.map { it[goalWeightKey] }.distinctUntilChanged()

    /** Stores the goal weight, or removes it with null. @throws IOException if it can't be stored. */
    suspend fun setGoalWeight(kg: Double?) {
        file.edit { if (kg == null) it.remove(goalWeightKey) else it[goalWeightKey] = kg }
    }

    /** @throws IOException if the choice can't be stored. */
    suspend fun setMacroPreset(preset: MacroPreset) {
        file.edit { it[macroKey] = preset.name }
    }

    /** @throws IOException if the choice can't be stored. */
    suspend fun setFeverTest(on: Boolean) {
        file.edit { it[feverTestKey] = on }
    }

    /** @throws IOException if the choice can't be stored. */
    suspend fun setTheme(choice: ThemeChoice) {
        file.edit { it[themeKey] = choice.name }
    }
}
