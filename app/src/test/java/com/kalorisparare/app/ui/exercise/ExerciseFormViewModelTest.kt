package com.kalorisparare.app.ui.exercise

import androidx.lifecycle.SavedStateHandle
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.TestDiary
import com.kalorisparare.app.domain.TrainingActivity
import com.kalorisparare.app.domain.exerciseKcal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseFormViewModelTest {
    private val diary = TestDiary()
    private val day = diary.day
    private val run = TrainingActivity.RUN_10
    private val swim = TrainingActivity.SWIM

    @Before fun mainThread() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun reset() = Dispatchers.resetMain()

    /** The form for [key], once it has read what it starts with. */
    private suspend fun form(key: ExerciseForm, saved: SavedStateHandle = SavedStateHandle()): ExerciseFormViewModel =
        ExerciseFormViewModel(saved, key, diary.repository).also { form ->
            form.state.first { it.draft != null || it.result != null }
        }

    private val ExerciseFormViewModel.now get() = state.value

    private suspend fun ExerciseFormViewModel.saved(presetName: String? = null): ExerciseFormResult {
        save(presetName)
        return state.first { it.result != null || it.failed }.result ?: error("the save did not go through")
    }

    /** An entry that is in the diary, with the id the diary gave it. */
    private suspend fun logged(entry: ExerciseEntry): ExerciseEntry {
        diary.repository.saveExercise(entry)
        return diary.dao.exerciseEntries.last()
    }

    private fun preset(activity: TrainingActivity, minutes: Int, kcalPerMinute: Double, kcal: Int? = null) =
        ExerciseEntry(
            date = day, name = "Löpning", minutes = minutes, kcal = kcal ?: exerciseKcal(kcalPerMinute, minutes),
            activity = activity.id, kcalPerMinute = kcalPerMinute,
        )

    @Test fun `the calories are the minutes times the rate at the logged weight, and both are saved`() = runTest {
        diary.repository.saveWeight(day, 82.5)
        val form = form(ExerciseForm(day, activity = run.id))
        val rate = run.kcalPerMinute(82.5)
        assertEquals(ExerciseRate.AtWeight(rate, 82.5, logged = true), form.now.rate)
        assertEquals("nothing to save before the minutes are given", false, form.now.canSave)
        assertEquals("", form.now.kcalText)

        form.setMinutes("30")
        assertTrue(form.now.followsRate)
        assertEquals(exerciseKcal(rate, 30).toString(), form.now.kcalText)
        form.setMinutes("45")
        assertEquals(exerciseKcal(rate, 45).toString(), form.now.kcalText)

        assertEquals(ExerciseFormResult.Saved(day), form.saved("Löpning, 10 km/h"))
        val entry = diary.dao.exerciseEntries.single()
        assertEquals(
            ExerciseEntry(entry.id, day, "Löpning, 10 km/h", 45, exerciseKcal(rate, 45), run.id, rate),
            entry,
        )
    }

    @Test fun `without a logged weight the rate is for 70 kg, and it follows a weight that is logged meanwhile`() =
        runTest {
            val form = form(ExerciseForm(day, activity = run.id))
            assertEquals(ExerciseRate.AtWeight(run.kcalPerMinute(null), 70.0, logged = false), form.now.rate)
            form.setMinutes("30")
            assertEquals(exerciseKcal(run.kcalPerMinute(70.0), 30).toString(), form.now.kcalText)

            diary.repository.saveWeight(day, 90.0)
            val rate = form.state.first { it.rate?.kcalPerMinute == run.kcalPerMinute(90.0) }.rate
            assertEquals(ExerciseRate.AtWeight(run.kcalPerMinute(90.0), 90.0, logged = true), rate)
            assertEquals("30", form.now.draft?.minutes)
            assertEquals(exerciseKcal(run.kcalPerMinute(90.0), 30).toString(), form.now.kcalText)
        }

    @Test fun `a typed figure stops the calories from following, until the user asks for the calculation again`() =
        runTest {
            val form = form(ExerciseForm(day, activity = run.id))
            form.setMinutes("30")
            form.setKcal("250")
            assertFalse(form.now.followsRate)
            form.setMinutes("60")
            assertEquals("250", form.now.kcalText)
            assertEquals(exerciseKcal(run.kcalPerMinute(null), 60), form.now.calculatedKcal)

            form.setKcal("")
            assertFalse("an emptied field is still the user's own", form.now.followsRate)
            assertFalse(form.now.canSave)

            form.followRate()
            assertTrue(form.now.followsRate)
            assertEquals(exerciseKcal(run.kcalPerMinute(null), 60).toString(), form.now.kcalText)
        }

    @Test fun `a typed figure is saved with the preset and its rate`() = runTest {
        val form = form(ExerciseForm(day, activity = run.id))
        form.setMinutes("30")
        form.setKcal("250")
        form.saved("Running")
        val entry = diary.dao.exerciseEntries.single()
        assertEquals(250, entry.kcal)
        assertEquals(run.id, entry.activity)
        assertEquals(run.kcalPerMinute(null), entry.kcalPerMinute)
    }

    @Test fun `the field handing back the text it was given is not the user typing`() = runTest {
        val form = form(ExerciseForm(day, activity = run.id))
        form.setMinutes("30")
        form.setKcal(form.now.kcalText)
        assertTrue(form.now.followsRate)
    }

    @Test fun `a preset needs minutes that can be used`() = runTest {
        val form = form(ExerciseForm(day, activity = run.id))
        for (minutes in listOf("", "0", "1441", "abc", "2.5")) {
            form.setMinutes(minutes)
            assertFalse(minutes, form.now.canSave)
        }
        form.setMinutes("1440")
        assertTrue(form.now.canSave)
    }

    @Test fun `an entry that is changed keeps the rate it was saved with, whatever the user weighs now`() = runTest {
        val old = run.kcalPerMinute(70.0)
        val entry = logged(preset(run, minutes = 30, kcalPerMinute = old))
        diary.repository.saveWeight(day, 95.0)

        val form = form(ExerciseForm(day, entry.id))
        assertTrue(form.now.editing)
        assertEquals(run, form.now.activity)
        assertEquals(ExerciseRate.Saved(old), form.now.rate)
        assertTrue(form.now.followsRate)
        assertEquals(entry.kcal.toString(), form.now.kcalText)

        form.setMinutes("60")
        assertEquals(exerciseKcal(old, 60).toString(), form.now.kcalText)
        form.saved("Löpning")
        assertEquals(
            entry.copy(minutes = 60, kcal = exerciseKcal(old, 60)),
            diary.dao.exerciseEntries.single(),
        )
    }

    @Test fun `an entry whose calories the user typed opens with them`() = runTest {
        val entry = logged(preset(run, minutes = 30, kcalPerMinute = 9.7, kcal = 999))
        val form = form(ExerciseForm(day, entry.id))
        assertFalse(form.now.followsRate)
        assertEquals("999", form.now.kcalText)
        assertEquals(291, form.now.calculatedKcal)
    }

    @Test fun `choosing the activity anew for an entry gives the rate of today and keeps the minutes`() = runTest {
        val entry = logged(preset(run, minutes = 30, kcalPerMinute = 9.7))
        diary.repository.saveWeight(day, 80.0)

        val form = form(ExerciseForm(day, entry.id, activity = swim.id, minutes = 45))
        val rate = swim.kcalPerMinute(80.0)
        assertEquals(ExerciseRate.AtWeight(rate, 80.0, logged = true), form.now.rate)
        assertEquals("45", form.now.draft?.minutes)
        form.saved("Simning")
        assertEquals(
            ExerciseEntry(entry.id, day, "Simning", 45, exerciseKcal(rate, 45), swim.id, rate),
            diary.dao.exerciseEntries.single(),
        )
    }

    @Test fun `an entry from the version before opens with its name, minutes and calories, and stays what it is`() =
        runTest {
            val entry = logged(ExerciseEntry(date = day, name = "Promenad", minutes = 45, kcal = 300))
            val form = form(ExerciseForm(day, entry.id))
            assertNull(form.now.activity)
            assertNull(form.now.rate)
            assertEquals(ExerciseDraft(name = "Promenad", kcal = "300", minutes = "45"), form.now.draft)

            form.setMinutes("")
            form.setKcal("280")
            form.saved()
            assertEquals(entry.copy(minutes = null, kcal = 280), diary.dao.exerciseEntries.single())
        }

    @Test fun `an entry with a preset that this version does not know stays that preset when it is changed`() =
        runTest {
            val entry = logged(
                ExerciseEntry(date = day, name = "Curling", minutes = 60, kcal = 420, activity = "curling_2031", kcalPerMinute = 7.0),
            )
            val form = form(ExerciseForm(day, entry.id))
            assertNull(form.now.activity)
            assertEquals(ExerciseDraft(name = "Curling", kcal = "420", minutes = "60"), form.now.draft)

            form.setMinutes("45")
            form.setKcal("315")
            form.saved()
            assertEquals(entry.copy(minutes = 45, kcal = 315), diary.dao.exerciseEntries.single())
        }

    @Test fun `an entry with an unknown preset is the user's own activity once they give it another name`() = runTest {
        val entry = logged(
            ExerciseEntry(date = day, name = "Curling", minutes = 60, kcal = 420, activity = "curling_2031", kcalPerMinute = 7.0),
        )
        val form = form(ExerciseForm(day, entry.id))
        form.setName("Curling med jobbet")
        form.saved()
        assertEquals(
            entry.copy(name = "Curling med jobbet", activity = null, kcalPerMinute = null),
            diary.dao.exerciseEntries.single(),
        )
    }

    @Test fun `an entry made from a preset can become an activity of the user's own`() = runTest {
        val entry = logged(preset(run, minutes = 30, kcalPerMinute = 9.7))
        val form = form(ExerciseForm(day, entry.id, name = ""))
        assertNull(form.now.activity)
        assertEquals(ExerciseDraft(name = "Löpning", kcal = "291", minutes = "30"), form.now.draft)
        form.setName("Backlöpning")
        form.saved()
        assertEquals(
            ExerciseEntry(entry.id, day, "Backlöpning", 30, 291, activity = null, kcalPerMinute = null),
            diary.dao.exerciseEntries.single(),
        )
    }

    @Test fun `an activity of the user's own needs a name and calories, and the minutes may be left out`() = runTest {
        val form = form(ExerciseForm(day, name = "Klättring"))
        assertEquals(ExerciseDraft(name = "Klättring"), form.now.draft)
        assertFalse(form.now.canSave)
        form.setKcal("400")
        assertTrue(form.now.canSave)
        form.setMinutes("0")
        assertFalse(form.now.canSave)
        form.setMinutes("")
        form.setName("  ")
        assertFalse(form.now.canSave)
        form.setName(" Klättring ")
        form.saved()
        assertEquals(
            ExerciseEntry(diary.dao.exerciseEntries.single().id, day, "Klättring", null, 400),
            diary.dao.exerciseEntries.single(),
        )
    }

    @Test fun `a new entry starts as last time`() = runTest {
        logged(preset(run, minutes = 40, kcalPerMinute = 9.7).copy(date = day.minusDays(3)))
        logged(ExerciseEntry(date = day.minusDays(2), name = "Klättring", minutes = 90, kcal = 500))

        assertEquals("40", form(ExerciseForm(day, activity = run.id)).now.draft?.minutes)
        assertEquals("", form(ExerciseForm(day, activity = swim.id)).now.draft?.minutes)
        assertEquals(
            ExerciseDraft(name = "klättring", kcal = "500", minutes = "90"),
            form(ExerciseForm(day, name = "klättring")).now.draft,
        )
        assertEquals(
            "the minutes of the form that was left go before those of last time",
            "25", form(ExerciseForm(day, activity = run.id, minutes = 25)).now.draft?.minutes,
        )
    }

    @Test fun `what was typed comes back when Android has put the app away`() = runTest {
        val saved = SavedStateHandle()
        val key = ExerciseForm(day, activity = run.id)
        val before = form(key, saved)
        before.setMinutes("35")
        before.setKcal("123")

        val after = form(key, saved)
        assertEquals(before.now.draft, after.now.draft)
        assertFalse(after.now.followsRate)
        assertEquals("123", after.now.kcalText)
        assertEquals("35", after.now.draft?.minutes)
    }

    @Test fun `an entry that is gone closes the form`() = runTest {
        assertEquals(ExerciseFormResult.Gone, form(ExerciseForm(day, entryId = 77)).now.result)
    }

    @Test fun `the form stays as it is when the diary cannot be written, and the save can be tried again`() = runTest {
        val form = form(ExerciseForm(day, activity = run.id))
        form.setMinutes("30")
        diary.dao.failure = IOException("the storage is full")
        form.save("Löpning")
        assertTrue(form.state.first { it.failed }.failed)
        assertNull(form.now.result)
        assertEquals("30", form.now.draft?.minutes)

        diary.dao.failure = null
        assertEquals(ExerciseFormResult.Saved(day), form.saved("Löpning"))
    }

    @Test fun `deleting gives the entry back for undo`() = runTest {
        val entry = logged(preset(run, minutes = 30, kcalPerMinute = 9.7))
        val form = form(ExerciseForm(day, entry.id))
        form.delete()
        assertEquals(ExerciseFormResult.Deleted(entry), form.state.first { it.result != null }.result)
        assertTrue(diary.dao.exerciseEntries.isEmpty())
    }
}
