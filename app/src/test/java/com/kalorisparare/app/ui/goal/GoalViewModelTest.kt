package com.kalorisparare.app.ui.goal

import com.kalorisparare.app.data.TestDiary
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import com.kalorisparare.app.domain.goalOn
import com.kalorisparare.app.ui.DeclinedSuggestion
import com.kalorisparare.app.ui.DraftStore
import com.kalorisparare.app.ui.GoalFormState
import com.kalorisparare.app.ui.GoalViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GoalViewModelTest {
    private val diary = TestDiary()
    private val repository = diary.repository

    /** What seed_0_2_0.py fills in: the suggestion is 1 890 kcal at 82,5 kg in 2026. */
    private val form = GoalSettings(
        mode = GoalMode.SUGGESTED,
        sex = Sex.MALE,
        birthYear = 1990,
        heightCm = 180.0,
        weightKg = 82.5,
        activity = ActivityLevel.LIGHT,
        weeklyChangeKg = -0.5,
    )

    private class Memory : DraftStore, DeclinedSuggestion {
        var draft: String? = null
        override var kcal: Int? = null
        override fun read() = draft
        override fun write(draft: String) { this.draft = draft }
    }

    private val memory = Memory()

    @Before fun mainThread() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun reset() = Dispatchers.resetMain()

    private fun viewModel() = GoalViewModel(memory, repository, diary.today, memory) { it.toString().removeSuffix(".0") }

    private fun GoalViewModel.stateWhen(holds: (GoalFormState) -> Boolean): GoalFormState =
        runBlocking { withTimeout(5_000) { state.filterNotNull().first(holds) } }

    private fun GoalViewModel.savedResult(): Boolean = runBlocking { withTimeout(5_000) { saved.filterNotNull().first() } }

    private fun goalToday() = runBlocking { repository.goalChanges.first().goalOn(diary.day) }

    @Test fun `the form opens with what was saved and the logged weight`() = runBlocking {
        repository.saveGoal(form, 1890, diary.day)
        val state = viewModel().stateWhen { true }
        assertEquals("1990", state.draft.birthYear)
        assertEquals("180", state.draft.height)
        assertEquals(82.5, state.weight?.kg)
        assertEquals(1890, state.suggestion?.kcal)
        assertEquals(1890, state.goalInForce)
        assertNull(state.offer)
    }

    @Test fun `a first weight is typed in the form and logged with the goal`() = runBlocking {
        val viewModel = viewModel()
        viewModel.stateWhen { true }
        viewModel.edit { it.copy(sex = Sex.MALE, birthYear = "1990", height = "180", weight = "82,5", activity = ActivityLevel.LIGHT, weeklyChange = -0.5) }
        assertEquals(1890, viewModel.stateWhen { it.goal != null }.goal)
        viewModel.save()
        assertEquals(true, viewModel.savedResult())
        assertEquals(82.5, repository.weights.first().single().kg, 0.0)
        assertEquals(1890, goalToday())
        assertEquals("", viewModel.stateWhen { it.weight != null }.draft.weight)
    }

    @Test fun `the suggestion uses the typed weight as the log keeps it`() {
        val viewModel = viewModel()
        viewModel.stateWhen { true }
        viewModel.edit { it.copy(sex = Sex.MALE, birthYear = "1990", height = "180", weight = "82,55") }
        assertEquals(82.6, viewModel.stateWhen { it.typedWeight != null }.settings.weightKg)
    }

    @Test fun `a new weight offers a new suggestion and leaves the goal alone until it is taken`() = runBlocking {
        repository.saveGoal(form, 1890, diary.day)
        diary.day = diary.day.plusDays(7)
        repository.saveWeight(diary.day, 79.0)
        val viewModel = viewModel()
        val state = viewModel.stateWhen { it.offer != null }
        assertEquals(79.0, state.weight?.kg)
        assertEquals(1840, state.offer?.kcal)
        assertEquals(1890, state.goalInForce)
        assertEquals(1890, goalToday())

        viewModel.takeOffer()
        assertEquals(true, viewModel.savedResult())
        assertEquals(1840, goalToday())
        assertEquals(1890, repository.goalChanges.first().goalOn(diary.day.minusDays(1)))
        assertNull(viewModel.stateWhen { it.offer == null }.offer)
    }

    @Test fun `a suggestion that was turned down is not offered again until it changes`() = runBlocking {
        repository.saveGoal(form, 1890, diary.day)
        repository.saveWeight(diary.day, 79.0)
        val viewModel = viewModel()
        viewModel.stateWhen { it.offer != null }
        viewModel.keepGoal()
        assertNull(viewModel.stateWhen { it.offer == null }.offer)
        assertEquals(1890, goalToday())
        assertNull("also after the app was closed", viewModel().stateWhen { true }.offer)

        repository.saveWeight(diary.day, 75.0)
        assertEquals(1790, viewModel().stateWhen { it.offer != null }.offer?.kcal)
    }

    @Test fun `a suggestion that was turned down is offered again once the goal is another`() = runBlocking {
        repository.saveGoal(form, 1890, diary.day)
        repository.saveWeight(diary.day, 79.0)
        val viewModel = viewModel()
        viewModel.stateWhen { it.offer?.kcal == 1840 }
        viewModel.keepGoal()
        repository.saveWeight(diary.day, 75.0)
        viewModel.stateWhen { it.offer?.kcal == 1790 }
        viewModel.takeOffer()
        assertEquals(true, viewModel.savedResult())
        viewModel.stateWhen { it.offer == null && it.goalInForce == 1790 }

        repository.saveWeight(diary.day, 79.0)
        assertEquals(1840, viewModel.stateWhen { it.offer != null }.offer?.kcal)
        assertEquals(1840, viewModel().stateWhen { it.offer != null }.offer?.kcal)
    }

    @Test fun `what is typed comes back after the app was put away`() {
        val viewModel = viewModel()
        viewModel.stateWhen { true }
        viewModel.edit { it.copy(mode = GoalMode.MANUAL, manual = "2100") }
        val state = viewModel().stateWhen { true }
        assertEquals("2100", state.draft.manual)
        assertEquals(2100, state.goal)
    }

    @Test fun `a goal that could not be stored is reported and nothing changes`() = runBlocking {
        repository.saveGoal(form, 1890, diary.day)
        val viewModel = viewModel()
        viewModel.stateWhen { true }
        viewModel.edit { it.copy(mode = GoalMode.MANUAL, manual = "2100") }
        viewModel.stateWhen { it.goal == 2100 }
        diary.dao.failure = java.io.IOException("no space left")
        viewModel.save()
        assertEquals(false, viewModel.savedResult())
    }
}
