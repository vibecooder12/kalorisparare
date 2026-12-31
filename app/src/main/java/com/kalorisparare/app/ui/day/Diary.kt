package com.kalorisparare.app.ui.day

import com.kalorisparare.app.ui.food.label
import androidx.compose.ui.platform.LocalResources
import com.kalorisparare.app.ui.add.Add
import com.kalorisparare.app.ui.common.stored
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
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
import com.kalorisparare.app.domain.Counting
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
        val wentOver = remaining?.takeIf { it < 0 }?.let { 
            val points = state.content?.summary?.counting == Counting.POINTS
            val weekly = state.content?.weekly
            when {
                weekly != null && weekly.left >= 0 -> stringResource(R.string.went_into_weekly_points, weekly.left.grouped(locale))
                weekly != null -> stringResource(R.string.over_weekly_points, (-weekly.left).grouped(locale))
                points -> stringResource(R.string.went_over_goal_points, (-it).grouped(locale))
                else -> stringResource(R.string.went_over_goal, (-it).grouped(locale))
            }
        }
        var seen by remember { mutableStateOf<Pair<LocalDate, Int>?>(null) }
        LaunchedEffect(state.date, remaining) {
            val before = seen
            if (remaining != null) seen = state.date to remaining
            if (wentOver != null && before != null && before.first == state.date && before.second >= 0) {
                shell.messages.show(wentOver)
            }
        }

        val macroPreset by remember(container) { container.settings.macroPreset }.collectAsStateWithLifecycle(null)
        val scope = rememberCoroutineScope()
        val couldNotSave = stringResource(R.string.could_not_save)
        val undo = stringResource(R.string.undo)
        val resources = LocalResources.current
        DayScreen(
            state = state,
            macroPreset = macroPreset,
            onDate = viewModel::showDate,
            onMove = viewModel::move,
            onSetGoal = { navigator.open(GoalTab) },
            onAdd = { navigator.open(Add(state.date)) },
            onMoveFood = { entry, meal ->
                scope.launch {
                    if (stored { container.repository.moveFood(entry, meal) }) {
                        shell.messages.show(resources.getString(R.string.moved_to, entry.name, resources.getString(meal.label)), undo) {
                            stored { container.repository.moveFood(entry.copy(meal = meal), entry.meal) }
                        }
                    } else {
                        shell.messages.show(couldNotSave)
                    }
                }
            },
            onEditFood = { entry -> navigator.open(FoodForm(entry.date, entry.meal, entry.id)) },
            onEditExercise = { entry -> navigator.open(ExerciseForm(entry.date, entry.id)) },
            onSettings = { navigator.open(Settings) },
        )
    }
}
