package com.kalorisparare.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.preferencesDataStoreFile
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.time.LocalDate

private const val FILE = "goal_settings"

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = FILE,
    // A file that can't be read is replaced by an empty one. The user then fills in the goal form again, instead of
    // having an app that stops every time it starts. The diary and its goals are not in this file.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * A goal that the settings file has and the diary perhaps not yet, see [Repository.saveGoal].
 *
 * @property weightKg the weight on the goal form, which is logged for [from] together with the goal.
 */
data class PendingGoal(val from: LocalDate, val kcal: Int, val weightKg: Double?)

/**
 * Has the phone write down which files the folder of [file] holds now, so that a file that was put there or exchanged
 * is the one that a sudden shutdown leaves. False on a file system where a folder can not be asked for that.
 */
internal fun syncFolderOf(file: File): Boolean {
    val folder = file.absoluteFile.parentFile ?: return false
    return try {
        FileChannel.open(folder.toPath(), StandardOpenOption.READ).use { it.force(true) }
        true
    } catch (_: IOException) {
        false
    }
}

/**
 * What the user filled in on the goal form, kept in the settings file goal_settings.
 *
 * @param toStorage has the phone write the file down as it is now. Until then a change is only as safe as DataStore
 * makes it: the new file is put in the old one's place, and the phone writes that swap down when it suits it, which
 * can be seconds later. After a sudden shutdown in between the old file is back, while the diary, which is written
 * down at once, has kept what it was given since.
 */
class SettingsStore(private val data: DataStore<Preferences>, private val toStorage: () -> Unit = {}) {
    constructor(context: Context) : this(context.dataStore, { syncFolderOf(context.preferencesDataStoreFile(FILE)) })

    private val mode = stringPreferencesKey("mode")
    private val manualKcal = intPreferencesKey("manual_kcal")
    private val sex = stringPreferencesKey("sex")
    private val birthYear = intPreferencesKey("birth_year")
    private val heightCm = doublePreferencesKey("height_cm")
    private val activity = stringPreferencesKey("activity")
    private val weeklyChange = doublePreferencesKey("weekly_change_kg")
    private val exerciseAdds = booleanPreferencesKey("exercise_adds_to_budget")

    private val pendingFrom = longPreferencesKey("pending_goal_from")
    private val pendingKcal = intPreferencesKey("pending_goal_kcal")
    private val pendingWeight = doublePreferencesKey("pending_goal_weight_kg")

    // Where version 0.2.0 kept the user's weight. The diary has it now, see WeightsMigration.
    private val legacyWeight = doublePreferencesKey("weight_kg")

    /** Without the weight: that is the latest one in the diary, and [Repository.settings] fills it in. */
    val settings: Flow<GoalSettings> = data.data.map { p ->
        val defaults = GoalSettings()
        GoalSettings(
            mode = enumOrNull<GoalMode>(p[mode]) ?: defaults.mode,
            manualKcal = p[manualKcal],
            sex = enumOrNull<Sex>(p[sex]),
            birthYear = p[birthYear],
            heightCm = p[heightCm],
            activity = enumOrNull<ActivityLevel>(p[activity]) ?: defaults.activity,
            weeklyChangeKg = p[weeklyChange] ?: defaults.weeklyChangeKg,
            exerciseAddsToBudget = p[exerciseAdds] ?: defaults.exerciseAddsToBudget,
        )
    }

    /** Stores the form and, in the same write, the [goal] that it gives and that the diary is to get next. */
    suspend fun save(s: GoalSettings, goal: PendingGoal) = write { p ->
        p[mode] = s.mode.name
        p.setOrRemove(manualKcal, s.manualKcal)
        p.setOrRemove(sex, s.sex?.name)
        p.setOrRemove(birthYear, s.birthYear)
        p.setOrRemove(heightCm, s.heightCm)
        p[activity] = s.activity.name
        p[weeklyChange] = s.weeklyChangeKg
        p[exerciseAdds] = s.exerciseAddsToBudget
        p[pendingFrom] = goal.from.toEpochDay()
        p[pendingKcal] = goal.kcal
        p.setOrRemove(pendingWeight, goal.weightKg)
    }

    /** The goal of the latest [save], until [clearPendingGoal] tells that the diary has it. */
    suspend fun pendingGoal(): PendingGoal? {
        val p = data.data.first()
        return PendingGoal(
            from = LocalDate.ofEpochDay(p[pendingFrom] ?: return null),
            kcal = p[pendingKcal] ?: return null,
            weightKg = p[pendingWeight],
        )
    }

    suspend fun clearPendingGoal() = write { p ->
        p.remove(pendingFrom)
        p.remove(pendingKcal)
        p.remove(pendingWeight)
    }

    /** The weight that version 0.2.0 kept here. Null if there is none, or when the diary has taken it over. */
    suspend fun legacyWeightKg(): Double? = data.data.first()[legacyWeight]

    /** For when the diary has the weight of version 0.2.0: from then on there is only the diary's. */
    suspend fun forgetLegacyWeight() {
        if (legacyWeight in data.data.first()) write { it.remove(legacyWeight) }
    }

    /** Changes the file, and is done when the phone has written the change down, see [toStorage]. */
    private suspend fun write(change: (MutablePreferences) -> Unit) {
        data.edit { change(it) }
        withContext(Dispatchers.IO) { toStorage() }
    }

    private fun <T : Any> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else set(key, value)
    }

    private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? =
        enumValues<E>().firstOrNull { it.name == name }
}
