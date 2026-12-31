package com.kalorisparare.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.LocalDate

class SettingsStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val file = InMemoryPreferences()
    private val store = SettingsStore(file, file::toStorage)
    private val day = LocalDate.of(2026, 6, 15)
    private val form = GoalSettings(
        mode = GoalMode.MANUAL,
        manualKcal = 2100,
        sex = Sex.FEMALE,
        birthYear = 1984,
        heightCm = 168.5,
        activity = ActivityLevel.MODERATE,
        weeklyChangeKg = -0.25,
        exerciseAddsToBudget = false,
    )

    /** Runs [block] on a settings file on disk, and closes the file afterwards as the end of the app does. */
    private fun <T> onDisk(file: File, block: suspend (SettingsStore) -> T): T {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        try {
            val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
            return runBlocking { block(SettingsStore(dataStore) { syncFolderOf(file) }) }
        } finally {
            runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        }
    }

    @Test fun `nothing stored gives an empty form`() = runBlocking {
        assertEquals(GoalSettings(), store.settings.first())
        assertNull(store.pendingGoal())
        assertNull(store.legacyWeightKg())
    }

    @Test fun `the form comes back as it was saved, without its weight`() = runBlocking {
        store.save(form.copy(weightKg = 61.5), PendingGoal(day, 2100, 61.5))
        assertEquals(form, store.settings.first())

        // Fields that are emptied are forgotten, they do not keep their old value.
        val emptied = GoalSettings(mode = GoalMode.SUGGESTED, exerciseAddsToBudget = true)
        store.save(emptied, PendingGoal(day, 2000, null))
        assertEquals(emptied, store.settings.first())
    }

    @Test fun `the goal that the diary is to get stays in the file until it is cleared`() = runBlocking {
        store.save(form, PendingGoal(day, 2100, 61.5))
        assertEquals(PendingGoal(day, 2100, 61.5), store.pendingGoal())

        store.save(form, PendingGoal(day.plusDays(1), 1900, null))
        assertEquals(PendingGoal(day.plusDays(1), 1900, null), store.pendingGoal())

        store.clearPendingGoal()
        assertNull(store.pendingGoal())
        assertEquals(form, store.settings.first())
    }

    @Test fun `a settings file of version 0_2_0 is understood, and its weight can be taken out`() = runBlocking {
        // The keys and types that version 0.2.0 wrote.
        file.edit {
            it[stringPreferencesKey("mode")] = "SUGGESTED"
            it[stringPreferencesKey("sex")] = "MALE"
            it[intPreferencesKey("birth_year")] = 1990
            it[doublePreferencesKey("height_cm")] = 180.0
            it[doublePreferencesKey("weight_kg")] = 82.5
            it[stringPreferencesKey("activity")] = "LIGHT"
            it[doublePreferencesKey("weekly_change_kg")] = -0.5
            it[booleanPreferencesKey("exercise_adds_to_budget")] = true
        }
        val old = GoalSettings(
            mode = GoalMode.SUGGESTED, sex = Sex.MALE, birthYear = 1990, heightCm = 180.0, activity = ActivityLevel.LIGHT,
            weeklyChangeKg = -0.5, exerciseAddsToBudget = true,
        )
        assertEquals(old, store.settings.first())
        assertEquals(82.5, store.legacyWeightKg())

        // Saving the form leaves the old weight where it is: it stays until the diary is known to have it.
        store.save(old, PendingGoal(day, 1890, 82.5))
        assertEquals(82.5, store.legacyWeightKg())

        store.forgetLegacyWeight()
        assertNull(store.legacyWeightKg())
        assertEquals(old, store.settings.first())
        assertEquals(PendingGoal(day, 1890, 82.5), store.pendingGoal())

        // With nothing left to forget the file is not written at all.
        file.failure = IOException("no space left")
        store.forgetLegacyWeight()
    }

    @Test fun `every change is written down before it is done`() = runBlocking {
        store.save(form, PendingGoal(day, 2100, 61.5))
        assertEquals(file.now, file.onStorage)

        store.clearPendingGoal()
        assertEquals(file.now, file.onStorage)

        file.edit { it[doublePreferencesKey("weight_kg")] = 82.5 }
        store.forgetLegacyWeight()
        assertEquals(file.now, file.onStorage)
        assertNull(store.legacyWeightKg())
    }

    @Test fun `the folder of a file can be written down`() {
        assertTrue(syncFolderOf(File(folder.root, "goal_settings.preferences_pb")))
        assertFalse(syncFolderOf(File(folder.root, "no such folder/goal_settings.preferences_pb")))
    }

    @Test fun `what is stored is still there when the file is opened again`() {
        val onDisk = File(folder.root, "goal_settings.preferences_pb")
        onDisk(onDisk) { it.save(form, PendingGoal(day, 2100, 61.5)) }
        onDisk(onDisk) {
            assertEquals(form, it.settings.first())
            assertEquals(PendingGoal(day, 2100, 61.5), it.pendingGoal())
            it.clearPendingGoal()
        }
        onDisk(onDisk) {
            assertEquals(form, it.settings.first())
            assertNull(it.pendingGoal())
        }
    }
}
