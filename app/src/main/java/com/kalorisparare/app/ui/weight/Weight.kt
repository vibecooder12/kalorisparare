package com.kalorisparare.app.ui.weight

import com.kalorisparare.app.ui.goal.StoredDecline
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.AppContainer
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.Messages
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.goal.GoalTab
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.nav.BottomSheetSceneStrategy
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable
import java.text.DecimalFormatSymbols
import java.time.LocalDate

/** The tab with the weight tracker. */
@Serializable
data object WeightTab : NavKey

/**
 * The sheet in which a weight is logged. Other forms open it too, when they need the user's weight.
 *
 * @property date the day to log the weight for, or null for today. A day that has a weight opens with it, to
 *   change or remove it.
 */
@Serializable
data class LogWeight(@Serializable(with = DateSerializer::class) val date: LocalDate? = null) : NavKey

fun EntryProviderScope<NavKey>.weightEntries(shell: Shell) {
    val navigator = shell.navigator
    entry<WeightTab> {
        WeightTabContent(
            container = shell.container,
            messages = shell.messages,
            onLog = { date -> navigator.open(LogWeight(date)) },
            onGoal = { navigator.open(GoalTab) },
            onSettings = { navigator.open(Settings) },
            onGoalWeight = { navigator.open(GoalWeightForm) },
        )
    }
    goalWeightEntries(shell)
    entry<LogWeight>(metadata = BottomSheetSceneStrategy.sheet()) { key ->
        LogWeightContent(
            key = key,
            container = shell.container,
            messages = shell.messages,
            onClose = navigator::back,
            // The goal form shows the new suggestion itself, and so does the weight tab.
            onGoal = if (navigator.state.tab in listOf(GoalTab, WeightTab)) null else ({ navigator.open(GoalTab) }),
        )
    }
}

/**
 * The weight tab with what it needs from the app.
 *
 * @param onLog opens the sheet: for today with null, or on the weight of a day to change it.
 */
@Composable
fun WeightTabContent(
    container: AppContainer,
    messages: Messages,
    onLog: (LocalDate?) -> Unit,
    onGoal: () -> Unit,
    onSettings: () -> Unit,
    onGoalWeight: () -> Unit = {},
) {
    val repository = container.repository
    val declined = StoredDecline.of(LocalContext.current)
    val viewModel = viewModel { WeightViewModel(createSavedStateHandle(), repository, container.today, declined.changes, container.settings.goalWeight) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    // The app may have been left open past midnight.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshToday()
        onPauseOrDispose {}
    }

    val removed = stringResource(R.string.weight_removed)
    val undo = stringResource(R.string.undo)
    val couldNotSave = stringResource(R.string.could_not_save)
    WeightScreen(
        state = state,
        onLog = { onLog(null) },
        onChange = { entry -> onLog(entry.date) },
        onRemove = { entry ->
            viewModel.remove(entry) { gone ->
                if (gone) {
                    messages.show(removed, undo) { stored { repository.saveWeight(entry.date, entry.kg) } }
                } else {
                    messages.show(couldNotSave)
                }
            }
        },
        onPeriod = viewModel::show,
        onGoal = onGoal,
        onSettings = onSettings,
        onGoalWeight = onGoalWeight,
    )
}

/**
 * The sheet with what it needs from the app.
 *
 * @param onGoal opens the goal form, for the message that the suggested goal has moved. Null where the screen
 *   behind the sheet tells that itself.
 */
@Composable
fun LogWeightContent(
    key: LogWeight,
    container: AppContainer,
    messages: Messages,
    onClose: () -> Unit,
    onGoal: (() -> Unit)?,
) {
    val repository = container.repository
    val locale = appLocale()
    val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
    val declined = StoredDecline.of(LocalContext.current)
    val viewModel = viewModel(key = key.toString()) {
        LogWeightViewModel(createSavedStateHandle(), key, repository, container.today, separator) { declined.kcal }
    }
    // Typed text has to come back at once, or the keyboard and the field disagree about what it says.
    val state by viewModel.state.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)

    val removed = stringResource(R.string.weight_removed)
    val undo = stringResource(R.string.undo)
    val showGoal = stringResource(R.string.weight_show_goal)
    val suggestion = (state.result as? LogWeightResult.Saved)?.suggestion
    val newSuggestion = suggestion?.let { stringResource(R.string.weight_suggestion_message, it.kcal.grouped(locale)) }
    LaunchedEffect(state.result) {
        when (val result = state.result) {
            is LogWeightResult.Saved -> {
                // The goal stays as it is. The user is told that the suggestion moved, and where to take it over.
                if (newSuggestion != null && onGoal != null) messages.show(newSuggestion, showGoal) { onGoal() }
                onClose()
            }
            is LogWeightResult.Deleted -> {
                messages.show(removed, undo) { stored { repository.saveWeight(result.entry.date, result.entry.kg) } }
                onClose()
            }
            null -> {}
        }
    }

    WeightSheet(state, viewModel, onDismiss = onClose)
}
