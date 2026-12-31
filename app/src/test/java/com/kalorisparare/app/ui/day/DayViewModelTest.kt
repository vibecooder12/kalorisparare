package com.kalorisparare.app.ui.day

import androidx.lifecycle.SavedStateHandle
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.TestDiary
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.ui.common.MainDispatcherRule
import com.kalorisparare.app.ui.common.afterRestore
import com.kalorisparare.app.ui.common.await
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DayViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val diary = TestDiary()
    private val today = diary.day
    private val saved = SavedStateHandle()

    private fun viewModel(handle: SavedStateHandle = saved) = DayViewModel(handle, diary.repository, diary.today)

    private fun food(name: String, kcal: Int, date: java.time.LocalDate = today) = FoodEntry(
        date = date, meal = Meal.LUNCH, name = name, unitKcal = kcal, amount = 1.0, unit = FoodUnit.PORTION, kcal = kcal,
    )

    @Test fun `the diary opens on today with what is logged`() = runBlocking {
        diary.repository.logFood(food("Soppa", 300), remember = false, barcode = null)
        diary.repository.saveExercise(ExerciseEntry(date = today, name = "Promenad", minutes = 30, kcal = 120))

        val state = viewModel().state.await { it.content != null }

        assertEquals(today, state.date)
        assertEquals(today, state.today)
        assertEquals(listOf("Soppa"), state.content!!.food.map { it.name })
        assertEquals(listOf("Promenad"), state.content!!.exercise.map { it.name })
        assertEquals(300, state.content!!.summary.eaten)
    }

    @Test fun `the date and what is logged on it change together`() = runBlocking {
        diary.repository.logFood(food("I dag", 100), remember = false, barcode = null)
        diary.repository.logFood(food("I går", 200, today.minusDays(1)), remember = false, barcode = null)
        val viewModel = viewModel()
        viewModel.state.await { it.content != null }

        viewModel.move(-1)

        val state = viewModel.state.await { it.date == today.minusDays(1) }
        assertEquals(listOf("I går"), state.content!!.food.map { it.name })
    }

    @Test fun `two quick steps back go two days back`() = runBlocking {
        val viewModel = viewModel()
        viewModel.move(-1)
        viewModel.move(-1)
        assertEquals(today.minusDays(2), viewModel.state.await { it.date != today && it.date != today.minusDays(1) }.date)
    }

    @Test fun `the chosen day survives the app being put away`() = runBlocking {
        viewModel().showDate(today.minusDays(3))

        val restored = viewModel(saved.afterRestore())

        assertEquals(today.minusDays(3), restored.state.await { it.content != null }.date)
    }

    @Test fun `a diary on today follows to the next day at midnight`() = runBlocking {
        val viewModel = viewModel()
        viewModel.state.await { it.content != null }

        diary.day = today.plusDays(1)
        viewModel.refreshToday()

        val state = viewModel.state.await { it.today == today.plusDays(1) }
        assertEquals(today.plusDays(1), state.date)
    }

    @Test fun `a chosen day stays when the date changes`() = runBlocking {
        val viewModel = viewModel()
        viewModel.showDate(today.minusDays(1))

        diary.day = today.plusDays(1)
        viewModel.refreshToday()

        val state = viewModel.state.await { it.today == today.plusDays(1) }
        assertEquals(today.minusDays(1), state.date)
    }

    @Test fun `going back to today follows today again`() = runBlocking {
        val viewModel = viewModel()
        viewModel.showDate(today.minusDays(1))
        viewModel.showDate(today)

        diary.day = today.plusDays(1)
        viewModel.refreshToday()

        assertEquals(today.plusDays(1), viewModel.state.await { it.today == today.plusDays(1) }.date)
    }

    @Test fun `tomorrow that was chosen becomes today and is followed from then on`() = runBlocking {
        val viewModel = viewModel()
        viewModel.showDate(today.plusDays(1))
        diary.day = today.plusDays(1)
        viewModel.refreshToday()
        diary.day = today.plusDays(2)
        viewModel.refreshToday()

        assertEquals(today.plusDays(2), viewModel.state.await { it.today == today.plusDays(2) }.date)
    }
}
