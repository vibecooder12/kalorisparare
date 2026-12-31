package com.kalorisparare.app.data

import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.GoalChange
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import com.kalorisparare.app.domain.SuggestedGoal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

class RepositoryTest {
    private val diary = TestDiary()
    private val repository = diary.repository
    private val day = diary.day

    /** What seed_0_2_0.py fills in: the suggestion is 1 890 kcal in 2026 and 1 880 kcal in 2027. */
    private val form = GoalSettings(
        mode = GoalMode.SUGGESTED,
        sex = Sex.MALE,
        birthYear = 1990,
        heightCm = 180.0,
        weightKg = 82.5,
        activity = ActivityLevel.LIGHT,
        weeklyChangeKg = -0.5,
    )

    private fun suggestion(settings: GoalSettings, today: LocalDate = day) = GoalCalculator.suggest(settings, today)!!

    private fun storage() = SettingsStore(diary.settingsFile)

    private fun exercise(name: String, minutes: Int?, kcal: Int, activity: String? = null, rate: Double? = null) =
        ExerciseEntry(date = day, name = name, minutes = minutes, kcal = kcal, activity = activity, kcalPerMinute = rate)

    @Test fun `weights come oldest first and the latest one is the current weight`() = runBlocking {
        assertNull(repository.settings.first().weightKg)
        repository.saveWeight(day, 81.0)
        repository.saveWeight(day.minusDays(7), 82.5)
        repository.saveWeight(day.minusDays(3), 81.8)

        assertEquals(
            listOf(WeightEntry(day.minusDays(7), 82.5), WeightEntry(day.minusDays(3), 81.8), WeightEntry(day, 81.0)),
            repository.weights.first(),
        )
        assertEquals(81.0, repository.settings.first().weightKg)
    }

    @Test fun `a weight is kept with one decimal and replaces the one of its day`() = runBlocking {
        repository.saveWeight(day, 82.55)
        assertEquals(listOf(WeightEntry(day, 82.6)), repository.weights.first())
        repository.saveWeight(day, 81.449)
        assertEquals(listOf(WeightEntry(day, 81.4)), repository.weights.first())
    }

    @Test fun `weights outside 30 to 350 kg are refused`() {
        for (kg in listOf(29.99, 350.01, 0.0, -82.5, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows("$kg", IllegalArgumentException::class.java) { runBlocking { repository.saveWeight(day, kg) } }
        }
        runBlocking {
            assertTrue(repository.weights.first().isEmpty())
            repository.saveWeight(day, 30.0)
            repository.saveWeight(day.plusDays(1), 350.0)
            assertEquals(listOf(30.0, 350.0), repository.weights.first().map { it.kg })
        }
    }

    @Test fun `removing a weight makes the one before it the current weight`() = runBlocking {
        repository.saveWeight(day.minusDays(1), 82.5)
        repository.saveWeight(day, 81.9)
        repository.deleteWeight(day)
        repository.deleteWeight(day.plusDays(1))
        assertEquals(listOf(WeightEntry(day.minusDays(1), 82.5)), repository.weights.first())
        assertEquals(82.5, repository.settings.first().weightKg)

        repository.deleteWeight(day.minusDays(1))
        assertNull(repository.settings.first().weightKg)
    }

    @Test fun `recent exercises are the latest entry of each activity, newest first`() = runBlocking {
        repository.saveExercise(exercise("Löpning", 30, 300, "running", 10.0))
        repository.saveExercise(exercise("Yoga", 60, 150))
        // The same preset, logged with the app in English.
        repository.saveExercise(exercise("Running", 45, 441, "running", 9.8))
        repository.saveExercise(exercise("Skidor", 90, 700))
        repository.saveExercise(exercise("  YOGA ", 20, 50))
        // Activities that the user named themselves are not the preset, whatever they are called.
        repository.saveExercise(exercise("LÖPNING", null, 120))
        repository.saveExercise(exercise("löpning", 25, 250))
        repository.saveExercise(exercise("running", 10, 80))

        val recent = repository.recentExercises.first()
        assertEquals(listOf("running", "löpning", "  YOGA ", "Skidor", "Running"), recent.map { it.name })
        assertEquals(listOf(10, 25, 20, 90, 45), recent.map { it.minutes })
        assertEquals(listOf(80, 250, 50, 700, 441), recent.map { it.kcal })
        assertEquals(listOf(null, null, null, null, "running"), recent.map { it.activity })
        assertEquals(listOf(null, null, null, null, 9.8), recent.map { it.kcalPerMinute })

        // Changing an entry does not make it newer, and a removed one gives way to the one before it.
        repository.saveExercise(recent[3].copy(minutes = 95))
        repository.deleteExercise(recent[1])
        val afterwards = repository.recentExercises.first()
        assertEquals(listOf("running", "LÖPNING", "  YOGA ", "Skidor", "Running"), afterwards.map { it.name })
        assertEquals(95, afterwards[3].minutes)
    }

    @Test fun `at most eight recent exercises`() = runBlocking {
        for (number in 1..10) repository.saveExercise(exercise("Pass $number", number, 100))
        assertEquals((10 downTo 3).map { "Pass $it" }, repository.recentExercises.first().map { it.name })
    }

    @Test fun `saving a goal stores the form and applies the goal from that day`() = runBlocking {
        repository.saveGoal(form, 1900, day)
        repository.saveGoal(form.copy(mode = GoalMode.MANUAL, manualKcal = 2100), 2100, day.plusDays(2))

        assertEquals(form.copy(mode = GoalMode.MANUAL, manualKcal = 2100), repository.settings.first())
        assertEquals(listOf(GoalChange(day, 1900), GoalChange(day.plusDays(2), 2100)), repository.goalChanges.first())
        assertEquals(
            listOf(1900, 1900, 1900, 2100),
            repository.summaries(day.minusDays(1), day.plusDays(2)).first().map { it.goal },
        )
        assertNull(storage().pendingGoal())
    }

    @Test fun `the weight on the goal form is logged for the day of the save, if it is a new one`() = runBlocking {
        repository.saveGoal(form.copy(weightKg = 82.549), 1900, day)
        assertEquals(listOf(WeightEntry(day, 82.5)), repository.weights.first())

        // The form is saved again with the weight it showed: that is no weighing.
        repository.saveGoal(form, 1850, day.plusDays(3))
        assertEquals(listOf(WeightEntry(day, 82.5)), repository.weights.first())

        repository.saveGoal(form.copy(weightKg = 81.0), 1840, day.plusDays(5))
        repository.saveGoal(form.copy(weightKg = 80.5), 1830, day.plusDays(5))
        assertEquals(listOf(WeightEntry(day, 82.5), WeightEntry(day.plusDays(5), 80.5)), repository.weights.first())

        // A form without a weight, or with an impossible one, logs nothing and takes no weight away.
        repository.saveGoal(form.copy(mode = GoalMode.MANUAL, manualKcal = 2000, weightKg = null), 2000, day.plusDays(6))
        repository.saveGoal(form.copy(mode = GoalMode.MANUAL, manualKcal = 2000, weightKg = 500.0), 2000, day.plusDays(7))
        assertEquals(2, repository.weights.first().size)
        assertEquals(80.5, repository.settings.first().weightKg)
    }

    @Test fun `a goal save that the app does not live to finish is finished at the next start`() = runBlocking {
        repository.saveWeight(day.minusDays(10), 84.0)
        diary.dao.failure = IOException("the app is stopped after the settings file and before the diary")
        assertThrows(IOException::class.java) { runBlocking { repository.saveGoal(form, 1890, day) } }
        assertTrue(diary.dao.goalRows.isEmpty())
        assertEquals(PendingGoal(day, 1890, 82.5), storage().pendingGoal())

        // Two days later the app is opened again. The goal applies from the day it was saved.
        diary.dao.failure = null
        diary.day = day.plusDays(2)
        val restarted = diary.restarted().repository
        assertEquals(listOf(GoalChange(day, 1890)), restarted.goalChanges.first())
        assertEquals(listOf(WeightEntry(day.minusDays(10), 84.0), WeightEntry(day, 82.5)), restarted.weights.first())
        assertEquals(form, restarted.settings.first())
        assertNull(storage().pendingGoal())
    }

    @Test fun `every way into the diary finishes a goal save that was cut off`() {
        val readers = listOf<suspend (Repository) -> Unit>(
            { it.settings.first() },
            { it.weights.first() },
            { it.goalChanges.first() },
            { it.summaries(day, day).first() },
            { it.suggestionToConfirm.first() },
            { it.saveGoal(form.copy(weightKg = 82.5), 1890, day) },
        )
        for (read in readers) runBlocking {
            val phone = TestDiary(day)
            SettingsStore(phone.settingsFile).save(form, PendingGoal(day, 1890, 82.5))
            read(phone.repository)
            assertEquals(listOf(GoalChangeRow(day, 1890)), phone.dao.goalRows)
            assertEquals(listOf(WeightEntry(day, 82.5)), phone.dao.weightRows)
            assertNull(SettingsStore(phone.settingsFile).pendingGoal())
        }
    }

    @Test fun `a goal save that was cut off is finished before anything newer is written`() = runBlocking {
        storage().save(form, PendingGoal(day, 1890, 82.5))
        repository.saveWeight(day, 81.0)
        assertEquals(listOf(WeightEntry(day, 81.0)), repository.weights.first())
        assertEquals(listOf(GoalChange(day, 1890)), repository.goalChanges.first())

        storage().save(form, PendingGoal(day.plusDays(1), 1900, 80.0))
        repository.deleteWeight(day.plusDays(1))
        assertEquals(listOf(WeightEntry(day, 81.0)), repository.weights.first())

        // Two days pass between a save that was cut off and the next one: each goal applies from its own day.
        storage().save(form, PendingGoal(day.plusDays(2), 1910, null))
        repository.saveGoal(form.copy(weightKg = null), 1920, day.plusDays(4))
        assertEquals(
            listOf(1890, 1900, 1910, 1920),
            repository.goalChanges.first().map { it.kcal },
        )
    }

    @Test fun `finishing a goal save twice changes nothing`() = runBlocking {
        repository.saveGoal(form, 1890, day)
        repository.saveWeight(day.plusDays(1), 82.0)
        // As if the app was stopped after the diary was written, before the settings file was told so.
        storage().save(form, PendingGoal(day, 1890, 82.5))

        val restarted = diary.restarted().repository
        assertEquals(listOf(GoalChange(day, 1890)), restarted.goalChanges.first())
        assertEquals(listOf(WeightEntry(day, 82.5), WeightEntry(day.plusDays(1), 82.0)), restarted.weights.first())
        assertNull(storage().pendingGoal())
    }

    @Test fun `the form is written down before the diary gets its goal`() = runBlocking {
        repository.saveGoal(form, 1890, day)
        // The phone goes off when the settings file has the new form and the diary has not got its goal yet.
        val changed = form.copy(heightCm = 190.0, weightKg = 80.0)
        diary.dao.failure = IOException("the phone goes off here")
        assertThrows(IOException::class.java) { runBlocking { repository.saveGoal(changed, 1950, day.plusDays(1)) } }
        diary.dao.failure = null

        // So the save is finished afterwards. A diary that is ahead of the settings file would be the other way
        // round: a goal for good, from a form that a sudden shutdown took back.
        val after = diary.afterPowerCut().repository
        assertEquals(changed, after.settings.first())
        assertEquals(listOf(GoalChange(day, 1890), GoalChange(day.plusDays(1), 1950)), after.goalChanges.first())
        assertEquals(listOf(WeightEntry(day, 82.5), WeightEntry(day.plusDays(1), 80.0)), after.weights.first())
    }

    @Test fun `a sudden shutdown does not repeat a goal save over what came after it`() = runBlocking {
        repository.saveGoal(form.copy(weightKg = 80.0), 1860, day)
        repository.saveWeight(day, 79.5)

        val after = diary.afterPowerCut().repository
        assertEquals(listOf(WeightEntry(day, 79.5)), after.weights.first())
        assertEquals(listOf(GoalChange(day, 1860)), after.goalChanges.first())
        assertEquals(form.copy(weightKg = 79.5), after.settings.first())
    }

    @Test fun `a goal save that fails before anything is stored leaves everything as it was`() = runBlocking {
        repository.saveGoal(form, 1890, day)
        diary.settingsFile.failure = IOException("no space left")
        assertThrows(IOException::class.java) {
            runBlocking { repository.saveGoal(form.copy(heightCm = 190.0, weightKg = 90.0), 2000, day.plusDays(1)) }
        }
        diary.settingsFile.failure = null

        val restarted = diary.restarted().repository
        assertEquals(form, restarted.settings.first())
        assertEquals(listOf(GoalChange(day, 1890)), restarted.goalChanges.first())
        assertEquals(listOf(WeightEntry(day, 82.5)), restarted.weights.first())
    }

    @Test fun `the diary can be read while a goal save can not be finished`() = runBlocking {
        repository.saveGoal(form, suggestion(form).kcal, day)
        val changed = form.copy(heightCm = 190.0, weightKg = 80.0)
        diary.day = day.plusDays(1)
        diary.dao.failure = IOException("no space left")
        assertThrows(IOException::class.java) {
            runBlocking { repository.saveGoal(changed, suggestion(changed).kcal, day.plusDays(1)) }
        }

        val restarted = diary.restarted().repository
        assertEquals(listOf(GoalChange(day, suggestion(form).kcal)), restarted.goalChanges.first())
        assertEquals(listOf(WeightEntry(day, 82.5)), restarted.weights.first())
        assertEquals(listOf(suggestion(form).kcal), restarted.summaries(day, day).first().map { it.goal })
        // The form is ahead of the diary, which is no reason to offer its goal as a new suggestion.
        assertEquals(190.0, restarted.settings.first().heightCm)
        assertNull(restarted.suggestionToConfirm.first())
        // What the user does next fails as before, and says so.
        assertThrows(IOException::class.java) { runBlocking { restarted.saveWeight(day.plusDays(1), 80.0) } }

        diary.dao.failure = null
        assertEquals(
            listOf(GoalChange(day, suggestion(form).kcal), GoalChange(day.plusDays(1), suggestion(changed).kcal)),
            restarted.goalChanges.first(),
        )
        assertEquals(changed, restarted.settings.first())
        assertNull(restarted.suggestionToConfirm.first())
    }

    @Test fun `a new weight gives a suggestion to confirm, and the goal stays until the user takes it`() = runBlocking {
        val first = suggestion(form)
        repository.saveGoal(form, first.kcal, day)
        assertNull(repository.suggestionToConfirm.first())

        val later = day.plusDays(7)
        diary.day = later
        repository.saveWeight(later, 80.0)
        val lighter = suggestion(form.copy(weightKg = 80.0), later)
        assertNotEquals(first.kcal, lighter.kcal)
        assertEquals(lighter, repository.suggestionToConfirm.first())
        assertEquals(listOf(GoalChange(day, first.kcal)), repository.goalChanges.first())

        repository.saveGoal(repository.settings.first(), lighter.kcal, later)
        assertNull(repository.suggestionToConfirm.first())
        assertEquals(
            listOf(first.kcal, first.kcal, lighter.kcal),
            repository.summaries(later.minusDays(2), later).first().map { it.goal },
        )

        // Back at the old weight the suggestion is the old goal, which is no longer in force.
        repository.deleteWeight(later)
        assertEquals(first, repository.suggestionToConfirm.first())
        repository.deleteWeight(day)
        assertNull(repository.suggestionToConfirm.first())
    }

    @Test fun `a new year gives a suggestion to confirm`() = runBlocking {
        val newYearsEve = LocalDate.of(2026, 12, 31)
        val newYearsDay = newYearsEve.plusDays(1)
        assertNotEquals(suggestion(form, newYearsEve), suggestion(form, newYearsDay))
        diary.day = newYearsEve
        repository.saveGoal(form, suggestion(form, newYearsEve).kcal, newYearsEve)
        assertNull(repository.suggestionToConfirm.first())

        diary.day = newYearsDay
        assertEquals(suggestion(form, newYearsDay), repository.suggestionToConfirm.first())
    }

    @Test fun `a goal of the user's own is never questioned`() = runBlocking {
        repository.saveGoal(form.copy(mode = GoalMode.MANUAL, manualKcal = 2500), 2500, day)
        assertNull(repository.suggestionToConfirm.first())
        repository.saveWeight(day.plusDays(1), 70.0)
        assertNull(repository.suggestionToConfirm.first())
    }

    @Test fun `there is nothing to confirm before the goal form is filled in`() = runBlocking {
        assertNull(repository.suggestionToConfirm.first())
        repository.saveWeight(day, 82.5)
        assertNull(repository.suggestionToConfirm.first())
    }

    @Test fun `a filled-in form without any goal in the diary is offered as a suggestion`() = runBlocking {
        // Version 0.2.0 could be stopped between storing the form and the goal, and had no way to finish.
        diary.settingsFile.edit {
            it[stringPreferencesKey("mode")] = "SUGGESTED"
            it[stringPreferencesKey("sex")] = "MALE"
            it[intPreferencesKey("birth_year")] = 1990
            it[doublePreferencesKey("height_cm")] = 180.0
            it[stringPreferencesKey("activity")] = "LIGHT"
            it[doublePreferencesKey("weekly_change_kg")] = -0.5
        }
        repository.saveWeight(day, 82.5)
        assertEquals(suggestion(form), repository.suggestionToConfirm.first())
    }

    @Test fun `saving the form with other values never shows as a suggestion on the way`() = runBlocking {
        repository.saveGoal(form, suggestion(form).kcal, day)
        val seen = mutableListOf<SuggestedGoal?>()
        val watching = launch(Dispatchers.Unconfined) { repository.suggestionToConfirm.toList(seen) }

        val changed = form.copy(heightCm = 190.0, weightKg = 90.0, activity = ActivityLevel.HIGH)
        repository.saveGoal(changed, suggestion(changed).kcal, day)
        yield()
        watching.cancel()
        assertEquals(listOf<SuggestedGoal?>(null), seen)
    }

    @Test fun `the food sources of the tests answer like the real ones`() = runBlocking {
        assertEquals(listOf("Havregryn fullkorn"), repository.searchSwedishFoods("havregryn", inEnglish = false).map { it.name })
        assertEquals(375, repository.searchSwedishFoods("oats", inEnglish = true).single().kcalPer100)
        assertTrue(diary.openFoodFacts.asked.isEmpty())

        val bread = diary.openFoodFacts.products.first()
        assertEquals(bread, repository.productByBarcode(bread.barcode!!))
        assertEquals(1, diary.openFoodFacts.asked.size)
        assertNull(repository.productByBarcode("7300000000000"))
        assertEquals(diary.openFoodFacts.products.toSet(), repository.searchProducts("bröd").toSet())

        diary.openFoodFacts.status = 503
        assertThrows(IOException::class.java) { runBlocking { repository.searchProducts("bröd") } }
        Unit
    }

    @Test fun `the diary of the tests keeps foods and exercise like the real one`() = runBlocking {
        val porridge = FoodEntry(
            date = day, meal = Meal.BREAKFAST, name = "Gröt", unitKcal = 250, amount = 1.5, unit = FoodUnit.PORTION,
            kcal = 375,
        )
        repository.logFood(porridge, remember = true, barcode = null)
        repository.logFood(porridge.copy(name = "gröt", unitKcal = 260, kcal = 390), remember = true, barcode = null)
        repository.saveExercise(exercise("Promenad", 45, 300))

        assertEquals(listOf("gröt"), repository.savedFoods.first().map { it.name })
        assertEquals(listOf(1L, 2L), repository.foodOn(day).first().map { it.id })
        val summary = repository.summaries(day, day).first().single()
        assertEquals(765 to 300, summary.eaten to summary.burned)

        // A change that fails halfway leaves no half of it behind.
        diary.dao.failure = IOException("no space left")
        assertThrows(IOException::class.java) { runBlocking { repository.logFood(porridge, remember = true, barcode = null) } }
        assertEquals(2, diary.dao.foodEntries.size)
    }
}
