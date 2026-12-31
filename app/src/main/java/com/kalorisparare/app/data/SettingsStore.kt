package com.kalorisparare.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("goal_settings")

class SettingsStore(private val context: Context) {
    private val mode = stringPreferencesKey("mode")
    private val manualKcal = intPreferencesKey("manual_kcal")
    private val sex = stringPreferencesKey("sex")
    private val birthYear = intPreferencesKey("birth_year")
    private val heightCm = doublePreferencesKey("height_cm")
    private val weightKg = doublePreferencesKey("weight_kg")
    private val activity = stringPreferencesKey("activity")
    private val weeklyChange = doublePreferencesKey("weekly_change_kg")
    private val exerciseAdds = booleanPreferencesKey("exercise_adds_to_budget")

    val settings: Flow<GoalSettings> = context.dataStore.data.map { p ->
        val defaults = GoalSettings()
        GoalSettings(
            mode = enumOrNull<GoalMode>(p[mode]) ?: defaults.mode,
            manualKcal = p[manualKcal],
            sex = enumOrNull<Sex>(p[sex]),
            birthYear = p[birthYear],
            heightCm = p[heightCm],
            weightKg = p[weightKg],
            activity = enumOrNull<ActivityLevel>(p[activity]) ?: defaults.activity,
            weeklyChangeKg = p[weeklyChange] ?: defaults.weeklyChangeKg,
            exerciseAddsToBudget = p[exerciseAdds] ?: defaults.exerciseAddsToBudget,
        )
    }

    suspend fun save(s: GoalSettings) {
        context.dataStore.edit { p ->
            p[mode] = s.mode.name
            p.setOrRemove(manualKcal, s.manualKcal)
            p.setOrRemove(sex, s.sex?.name)
            p.setOrRemove(birthYear, s.birthYear)
            p.setOrRemove(heightCm, s.heightCm)
            p.setOrRemove(weightKg, s.weightKg)
            p[activity] = s.activity.name
            p[weeklyChange] = s.weeklyChangeKg
            p[exerciseAdds] = s.exerciseAddsToBudget
        }
    }

    private fun <T : Any> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else set(key, value)
    }

    private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? =
        enumValues<E>().firstOrNull { it.name == name }
}
