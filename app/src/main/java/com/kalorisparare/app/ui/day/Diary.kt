package com.kalorisparare.app.ui.day

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.ui.exercise.ExerciseForm
import com.kalorisparare.app.ui.food.FoodForm
import com.kalorisparare.app.ui.goal.GoalTab
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.settings.Settings
import kotlinx.serialization.Serializable

/** The tab with the diary of one day. The app starts here, and back leaves the app from here. */
@Serializable
data object DiaryTab : NavKey

fun EntryProviderScope<NavKey>.diaryEntries(shell: Shell) {
    entry<DiaryTab> {
        val container = shell.container
        val navigator = shell.navigator
        val viewModel = viewModel { DayViewModel(createSavedStateHandle(), container.repository, container.today) }
        val state by viewModel.state.collectAsStateWithLifecycle()

        // The app may have been left open past midnight.
        LifecycleResumeEffect(viewModel) {
            viewModel.refreshToday()
            onPauseOrDispose {}
        }
        // Another screen asked for a day, such as the history or a form that has just saved an entry.
        val dayToShow = navigator.state.dayToShow
        LaunchedEffect(dayToShow) {
            if (dayToShow != null) {
                viewModel.showDate(dayToShow)
                navigator.dayShown()
            }
        }

        DayScreen(
            state = state,
            onDate = viewModel::showDate,
            onMove = viewModel::move,
            onSetGoal = { navigator.open(GoalTab) },
            onAddFood = { meal -> navigator.open(FoodForm(state.date, meal)) },
            onEditFood = { entry -> navigator.open(FoodForm(entry.date, entry.meal, entry.id)) },
            onAddExercise = { navigator.open(ExerciseForm(state.date)) },
            onEditExercise = { entry -> navigator.open(ExerciseForm(entry.date, entry.id)) },
            onSettings = { navigator.open(Settings) },
        )
    }
}
