package com.kalorisparare.app.ui.day

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.exercise.ExerciseForm
import com.kalorisparare.app.ui.food.FoodForm
import com.kalorisparare.app.ui.goal.GoalTab
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.settings.Settings
import kotlinx.serialization.Serializable
import java.time.LocalDate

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

        // The moment the day goes over its goal, the user is told. The card says so for as long as it stays over.
        val remaining = state.content?.summary?.remaining
        val locale = appLocale()
        val wentOver = remaining?.takeIf { it < 0 }?.let { stringResource(R.string.went_over_goal, (-it).grouped(locale)) }
        var seen by remember { mutableStateOf<Pair<LocalDate, Int>?>(null) }
        LaunchedEffect(state.date, remaining) {
            val before = seen
            if (remaining != null) seen = state.date to remaining
            if (wentOver != null && before != null && before.first == state.date && before.second >= 0) {
                shell.messages.show(wentOver)
            }
        }

        val macroPreset by remember(container) { container.settings.macroPreset }.collectAsStateWithLifecycle(null)
        DayScreen(
            state = state,
            macroPreset = macroPreset,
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
