package com.kalorisparare.app.ui.weight

import androidx.lifecycle.SavedStateHandle
import com.kalorisparare.app.data.TestDiary
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class WeightViewModelTest {
    private val diary = TestDiary(LocalDate.of(2026, 12, 31))
    private val repository = diary.repository
    private val today = diary.day

    // The ViewModels work on the main thread, which a plain test does not have. Unconfined runs them where they are.
    @Before fun mainThread() = Dispatchers.setMain(Dispatchers.Unconfined)

    @After fun noMainThread() = Dispatchers.resetMain()

    private fun entries(vararg weights: Pair<Long, Double>) = weights.map { (daysAgo, kg) -> WeightEntry(today.minusDays(daysAgo), kg) }

    private fun log(vararg weights: Pair<Long, Double>) = runBlocking {
        entries(*weights).forEach { repository.saveWeight(it.date, it.kg) }
    }

    private fun tab(saved: SavedStateHandle = SavedStateHandle()) = WeightViewModel(saved, repository, diary.today)

    private fun sheet(key: LogWeight = LogWeight(), saved: SavedStateHandle = SavedStateHandle()) =
        LogWeightViewModel(saved, key, repository, diary.today, ',')

    /** The state once the weights have been read. */
    private fun WeightViewModel.loaded() = runBlocking { state.first { it.entries != null } }

    @Test fun `the change since the start needs two weights`() {
        assertNull(changeSinceStart(emptyList()))
        assertNull(changeSinceStart(entries(3L to 82.5)))
        assertEquals(-0.6, changeSinceStart(entries(40L to 82.5, 20L to 83.0, 0L to 81.9))!!, 0.0)
        assertEquals(1.2, changeSinceStart(entries(7L to 80.1, 0L to 81.3))!!, 0.0)
    }

    @Test fun `the change over 30 days is counted from the weight of 30 days ago`() {
        // The last weight up to that day is what the user weighed then.
        assertEquals(-1.1, changeOverDays(entries(90L to 85.0, 35L to 83.0, 10L to 82.4, 0L to 81.9), today)!!, 0.0)
        assertEquals(-1.1, changeOverDays(entries(30L to 83.0, 0L to 81.9), today)!!, 0.0)
        // Who started later has the change since the start, and it is not said twice.
        assertNull(changeOverDays(entries(12L to 82.4, 0L to 81.9), today))
        assertNull(changeOverDays(entries(29L to 83.0, 12L to 82.4, 0L to 81.9), today))
        // Nothing to say with one weight, or when the latest one is older than the 30 days.
        assertNull(changeOverDays(entries(0L to 81.9), today))
        assertNull(changeOverDays(entries(60L to 85.0, 30L to 83.0), today))
        assertNull(changeOverDays(emptyList(), today))
    }

    @Test fun `the tab shows the latest weight and both changes`() {
        log(100L to 85.0, 31L to 83.0, 7L to 82.4, 0L to 81.9)
        val state = tab().loaded()
        assertEquals(WeightEntry(today, 81.9), state.latest)
        assertEquals(-3.1, state.sinceStart!!, 0.0)
        assertEquals(-1.1, state.lastThirtyDays!!, 0.0)
        assertEquals(4, state.entries!!.size)
    }

    @Test fun `with nothing logged the tab has no figures`() {
        val state = tab().loaded()
        assertTrue(state.entries!!.isEmpty())
        assertNull(state.latest)
        assertNull(state.sinceStart)
        assertNull(state.lastThirtyDays)
        assertTrue(state.charted.isEmpty())
    }

    @Test fun `each period charts the weights from its first day on`() {
        log(400L to 90.0, 200L to 87.0, 92L to 85.0, 31L to 83.0, 30L to 82.9, 0L to 81.9)
        val viewModel = tab()
        fun charted(period: WeightPeriod): Pair<LocalDate, List<Double>> {
            viewModel.show(period)
            return runBlocking { viewModel.state.first { it.entries != null && it.period == period } }
                .let { it.chartStart to it.charted.map(WeightEntry::kg) }
        }
        assertEquals(WeightPeriod.QUARTER, viewModel.loaded().period)
        assertEquals(LocalDate.of(2026, 11, 30) to listOf(83.0, 82.9, 81.9), charted(WeightPeriod.MONTH))
        assertEquals(LocalDate.of(2026, 9, 30) to listOf(85.0, 83.0, 82.9, 81.9), charted(WeightPeriod.QUARTER))
        assertEquals(LocalDate.of(2025, 12, 31) to listOf(87.0, 85.0, 83.0, 82.9, 81.9), charted(WeightPeriod.YEAR))
        assertEquals(today.minusDays(400) to listOf(90.0, 87.0, 85.0, 83.0, 82.9, 81.9), charted(WeightPeriod.ALL))
    }

    @Test fun `the chosen period comes back after the app was put away`() {
        val saved = SavedStateHandle()
        tab(saved).show(WeightPeriod.YEAR)
        assertEquals(WeightPeriod.YEAR, tab(saved).loaded().period)
    }

    @Test fun `removing a weight can be told apart from failing to`() {
        log(7L to 82.4, 0L to 81.9)
        val viewModel = tab()
        var gone: Boolean? = null
        viewModel.remove(WeightEntry(today, 81.9)) { gone = it }
        assertEquals(true, gone)
        assertEquals(listOf(WeightEntry(today.minusDays(7), 82.4)), viewModel.loaded().entries)

        diary.dao.failure = IOException("no space left")
        viewModel.remove(WeightEntry(today.minusDays(7), 82.4)) { gone = it }
        assertEquals(false, gone)
    }

    @Test fun `only weights from 30 to 350 kg with one decimal at most are taken`() {
        assertEquals(81.9, weightOrNull("81,9")!!, 0.0)
        assertEquals(81.9, weightOrNull(" 81.9 ")!!, 0.0)
        assertEquals(82.0, weightOrNull("82")!!, 0.0)
        assertEquals(30.0, weightOrNull("30")!!, 0.0)
        assertEquals(350.0, weightOrNull("350,0")!!, 0.0)
        for (wrong in listOf("", " ", "20", "29,9", "400", "350,1", "81,95", "81,", ",5", "-82", "8e1", "åtta", "82 kg")) {
            assertNull(wrong, weightOrNull(wrong))
        }
    }

    @Test fun `the sheet opens with the latest weight, for today`() {
        log(7L to 83.0, 3L to 82.0)
        val state = sheet().state.value
        assertEquals(WeightDraft("82,0", today.toEpochDay()), state.draft)
        assertNull(state.replaces)
        assertFalse(state.changing)
        assertTrue(state.canSave)
    }

    @Test fun `the first sheet ever is empty and can not be saved`() {
        val viewModel = sheet()
        assertEquals("", viewModel.state.value.draft!!.kg)
        assertFalse(viewModel.state.value.canSave)
        // The buttons then start from a weight in the middle.
        viewModel.step(up = true)
        assertEquals("70,0", viewModel.state.value.draft!!.kg)
    }

    @Test fun `the buttons move the weight by a tenth and stay within the limits`() {
        log(0L to 82.0)
        val viewModel = sheet()
        viewModel.step(up = false)
        viewModel.step(up = false)
        assertEquals("81,8", viewModel.state.value.draft!!.kg)
        repeat(3) { viewModel.step(up = true) }
        assertEquals("82,1", viewModel.state.value.draft!!.kg)

        viewModel.setKg("350")
        viewModel.step(up = true)
        assertEquals("350,0", viewModel.state.value.draft!!.kg)
        viewModel.setKg("30.0")
        viewModel.step(up = false)
        assertEquals("30,0", viewModel.state.value.draft!!.kg)
        // From something that can't be used they find the way back to a weight.
        viewModel.setKg("400")
        viewModel.step(up = false)
        assertEquals("349,9", viewModel.state.value.draft!!.kg)
        viewModel.setKg("81,95")
        viewModel.step(up = true)
        assertEquals("82,1", viewModel.state.value.draft!!.kg)
    }

    @Test fun `the date is never in the future`() {
        val viewModel = sheet(LogWeight(today.plusDays(3)))
        assertEquals(today, viewModel.state.value.date)
        viewModel.setDate(today.minusDays(2))
        assertEquals(today.minusDays(2), viewModel.state.value.date)
        viewModel.setDate(today.plusDays(1))
        assertEquals(today, viewModel.state.value.date)
    }

    @Test fun `a day that has a weight says so before it is replaced`() {
        log(7L to 83.0, 0L to 81.9)
        val viewModel = sheet()
        assertEquals(WeightEntry(today, 81.9), viewModel.state.value.replaces)
        viewModel.setDate(today.minusDays(3))
        assertNull(viewModel.state.value.replaces)
        viewModel.setDate(today.minusDays(7))
        assertEquals(WeightEntry(today.minusDays(7), 83.0), viewModel.state.value.replaces)
        assertFalse(viewModel.state.value.changing)

        viewModel.setKg("82,6")
        viewModel.save()
        assertEquals(LogWeightResult.Saved(null), viewModel.state.value.result)
        assertEquals(entries(7L to 82.6, 0L to 81.9), runBlocking { repository.weights.first() })
    }

    @Test fun `a weight opened from the list is changed or removed`() {
        log(7L to 83.0, 0L to 81.9)
        val changing = sheet(LogWeight(today.minusDays(7)))
        assertEquals(WeightDraft("83,0", today.minusDays(7).toEpochDay()), changing.state.value.draft)
        assertTrue(changing.state.value.changing)
        changing.setKg("83.4")
        changing.save()
        assertEquals(entries(7L to 83.4, 0L to 81.9), runBlocking { repository.weights.first() })

        val removing = sheet(LogWeight(today.minusDays(7)))
        removing.delete()
        assertEquals(LogWeightResult.Deleted(WeightEntry(today.minusDays(7), 83.4)), removing.state.value.result)
        assertEquals(entries(0L to 81.9), runBlocking { repository.weights.first() })
    }

    @Test fun `wrong input can not be saved`() {
        val viewModel = sheet()
        for (wrong in listOf("20", "400", "81,95", "")) {
            viewModel.setKg(wrong)
            assertFalse(wrong, viewModel.state.value.canSave)
            viewModel.save()
            assertNull(viewModel.state.value.result)
        }
        assertTrue(runBlocking { repository.weights.first() }.isEmpty())
    }

    @Test fun `a half-filled sheet comes back after the app was put away`() {
        log(0L to 82.0)
        val saved = SavedStateHandle()
        sheet(saved = saved).apply {
            setKg("81,")
            setDate(today.minusDays(4))
        }
        assertEquals(WeightDraft("81,", today.minusDays(4).toEpochDay()), sheet(saved = saved).state.value.draft)
    }

    @Test fun `a weight that can not be stored keeps the sheet open and says so`() {
        val viewModel = sheet()
        viewModel.setKg("81,9")
        diary.dao.failure = IOException("no space left")
        viewModel.save()
        assertTrue(viewModel.state.value.failed)
        assertNull(viewModel.state.value.result)

        diary.dao.failure = null
        viewModel.save()
        assertEquals(LogWeightResult.Saved(null), viewModel.state.value.result)
    }

    @Test fun `a new weight leaves the goal alone and tells that the suggestion moved`() = runBlocking {
        val form = GoalSettings(
            mode = GoalMode.SUGGESTED, sex = Sex.MALE, birthYear = 1990, heightCm = 180.0, weightKg = 82.5,
            activity = ActivityLevel.LIGHT, weeklyChangeKg = -0.5,
        )
        val goal = GoalCalculator.suggest(form, today)!!.kcal
        repository.saveGoal(form, goal, today.minusDays(10))

        val viewModel = sheet()
        viewModel.setKg("78,0")
        viewModel.save()
        val suggestion = (viewModel.state.value.result as LogWeightResult.Saved).suggestion!!
        assertEquals(GoalCalculator.suggest(form.copy(weightKg = 78.0), today)!!.kcal, suggestion.kcal)
        assertEquals(listOf(goal), repository.goalChanges.first().map { it.kcal })
        assertEquals(suggestion, tab().loaded().suggestion)
    }

    @Test fun `a suggestion the user has declined is not offered on the tab or after a save`() = runBlocking {
        val form = GoalSettings(
            mode = GoalMode.SUGGESTED, sex = Sex.MALE, birthYear = 1990, heightCm = 180.0, weightKg = 82.5,
            activity = ActivityLevel.LIGHT, weeklyChangeKg = -0.5,
        )
        repository.saveGoal(form, GoalCalculator.suggest(form, today)!!.kcal, today.minusDays(10))
        val at78 = GoalCalculator.suggest(form.copy(weightKg = 78.0), today)!!.kcal
        val declined = MutableStateFlow<Int?>(null)
        fun tab() = WeightViewModel(SavedStateHandle(), repository, diary.today, declined)
        fun saved(kg: String): LogWeightResult? {
            val viewModel = LogWeightViewModel(SavedStateHandle(), LogWeight(), repository, diary.today, ',') { declined.value }
            viewModel.setKg(kg)
            viewModel.save()
            return viewModel.state.value.result
        }

        assertEquals(at78, (saved("78,0") as LogWeightResult.Saved).suggestion!!.kcal)
        assertEquals(at78, tab().loaded().suggestion!!.kcal)
        // The user says no in the goal form: the tab stops offering it, while it is still what the app would suggest.
        declined.value = at78
        assertNull(tab().loaded().suggestion)
        assertEquals(at78, repository.suggestionToConfirm.first()!!.kcal)
        // Another weight and back again moves the suggestion to the declined one, which is no news.
        assertNotNull((saved("80,0") as LogWeightResult.Saved).suggestion)
        assertEquals(LogWeightResult.Saved(null), saved("78,0"))
        // A suggestion that is not the declined one is offered as before.
        assertNotNull(tab().also { saved("80,0") }.loaded().suggestion)
    }

    @Test fun `a weight that does not move the suggestion says nothing about it`() = runBlocking {
        val form = GoalSettings(
            mode = GoalMode.SUGGESTED, sex = Sex.MALE, birthYear = 1990, heightCm = 180.0, weightKg = 82.5,
            activity = ActivityLevel.LIGHT, weeklyChangeKg = -0.5,
        )
        repository.saveGoal(form, GoalCalculator.suggest(form, today)!!.kcal, today.minusDays(10))
        fun saved(key: LogWeight, kg: String): LogWeightResult? {
            val viewModel = sheet(key)
            viewModel.setKg(kg)
            viewModel.save()
            return viewModel.state.value.result
        }

        // Nothing is pending, and the same weight again leaves it so.
        assertEquals(LogWeightResult.Saved(null), saved(LogWeight(), "82,5"))
        // A new weight moves the suggestion, and that is told once.
        val moved = (saved(LogWeight(), "78,0") as LogWeightResult.Saved).suggestion!!
        assertEquals(moved, repository.suggestionToConfirm.first())
        // From here on a suggestion waits. The same weight saved again is no news,
        assertEquals(LogWeightResult.Saved(null), saved(LogWeight(), "78,0"))
        // nor is a weight for an earlier day, which is not the user's weight now.
        assertEquals(LogWeightResult.Saved(null), saved(LogWeight(today.minusDays(5)), "80,0"))
        assertEquals(moved, repository.suggestionToConfirm.first())
        // Back at the weight of the goal, nothing is suggested any more, and nothing is said.
        assertEquals(LogWeightResult.Saved(null), saved(LogWeight(), "82,5"))
        assertNull(repository.suggestionToConfirm.first())
    }

    @Test fun `with nothing to step from, the first press gives 70 kg`() {
        val up = sheet()
        up.step(up = true)
        assertEquals("70,0", up.state.value.draft!!.kg)
        up.step(up = true)
        assertEquals("70,1", up.state.value.draft!!.kg)
        val down = sheet()
        down.step(up = false)
        assertEquals("70,0", down.state.value.draft!!.kg)
    }

    @Test fun `the axis has round figures around the weights and does not start at zero`() {
        assertEquals(listOf(81.5, 82.0, 82.5, 83.0), weightAxis(81.9, 83.0))
        assertEquals(listOf(81.5, 82.0, 82.5), weightAxis(82.0, 82.0))
        assertEquals(listOf(78.0, 80.0, 82.0, 84.0, 86.0), weightAxis(78.4, 85.1))
        assertEquals(listOf(60.0, 70.0, 80.0, 90.0, 100.0), weightAxis(62.0, 98.0))
        assertEquals(listOf(81.0, 81.5, 82.0), weightAxis(81.5, 81.9))
        for ((low, high) in listOf(30.0 to 350.0, 81.9 to 82.0, 99.5 to 100.4, 82.5 to 82.5)) {
            val axis = weightAxis(low, high)
            assertTrue("$low to $high: $axis", axis.size in 3..6 && axis.first() <= low && axis.last() >= high)
        }
    }
}
