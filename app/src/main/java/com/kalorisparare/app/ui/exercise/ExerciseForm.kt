package com.kalorisparare.app.ui.exercise

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.TrainingActivity
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.nav.BottomSheetSceneStrategy
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Navigator
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.weight.LogWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * Logging exercise, or changing an exercise entry. There are two steps, and the key says which one it is:
 *
 * - The list of activities to choose from, on a screen of its own: when nothing is chosen yet, which is what the
 *   diary opens with `ExerciseForm(date)`, and when [choosing] is set.
 * - The form with the minutes and the calories, as a bottom sheet: when an [activity] or a [name] is chosen, and
 *   for an entry that is opened from the diary with `ExerciseForm(date, entryId)`.
 *
 * @property date the day the entry is logged on.
 * @property entryId the entry to change, or null to add a new one.
 * @property activity the id of the preset activity that was chosen in the list.
 * @property name set when an activity of the user's own was chosen in the list: the name to start with, which may
 *   be empty.
 * @property minutes the minutes that were typed in a form whose activity is being chosen anew. The next form
 *   starts with them.
 * @property choosing true to show the list for an entry or a form that has an activity already.
 */
@Serializable
data class ExerciseForm(
    @Serializable(with = DateSerializer::class) val date: LocalDate,
    val entryId: Long? = null,
    val activity: String? = null,
    val name: String? = null,
    val minutes: Int? = null,
    val choosing: Boolean = false,
) : NavKey {
    /** True when the key shows the list of activities, false when it shows the form. */
    val isList: Boolean get() = choosing || (entryId == null && activity == null && name == null)
}

fun EntryProviderScope<NavKey>.exerciseEntries(shell: Shell) {
    entry<ExerciseForm>(
        metadata = { key -> if (key.isList) emptyMap() else BottomSheetSceneStrategy.sheet() },
    ) { key ->
        if (key.isList) ActivityList(key, shell) else Form(key, shell)
    }
}

@Composable
private fun ActivityList(key: ExerciseForm, shell: Shell) {
    val repository = shell.container.repository
    val viewModel = viewModel { ExercisePickerViewModel(createSavedStateHandle(), repository) }
    // Typed text has to come back at once, or the keyboard and the field disagree about what it says.
    val state by viewModel.state.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)

    // The form opens on top of the list, so that back from it returns to the list as it was.
    fun form(activity: TrainingActivity?, name: String?) =
        shell.navigator.open(key.copy(activity = activity?.id, name = name, choosing = false))

    ExercisePickerScreen(
        state = state,
        onQuery = viewModel::setQuery,
        onPick = { form(it, null) },
        onOwn = { form(null, it) },
        onLogWeight = { shell.navigator.open(LogWeight()) },
        onBack = shell.navigator::back,
    )
}

@Composable
private fun Form(key: ExerciseForm, shell: Shell) {
    val repository = shell.container.repository
    val viewModel = viewModel { ExerciseFormViewModel(createSavedStateHandle(), key, repository) }
    val state by viewModel.state.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)

    val deleted = stringResource(R.string.entry_deleted)
    val undo = stringResource(R.string.undo)
    LaunchedEffect(state.result) {
        when (val result = state.result) {
            is ExerciseFormResult.Saved -> shell.navigator.showDay(result.date)
            is ExerciseFormResult.Deleted -> {
                shell.messages.show(deleted, undo) { stored { repository.saveExercise(result.entry) } }
                // To the diary, also when the list is open under the form.
                shell.navigator.showDay(result.entry.date)
            }
            ExerciseFormResult.Gone -> shell.navigator.back()
            null -> {}
        }
    }

    ExerciseSheet(
        state = state,
        viewModel = viewModel,
        onChangeActivity = { shell.navigator.chooseAgain(key, state.minutesValue) },
        onLogWeight = { shell.navigator.open(LogWeight()) },
        onDismiss = shell.navigator::back,
    )
}

/**
 * From the form back to the list, to choose another activity. The form leaves, and the list hands the form's
 * [minutes] to the next form. The list that the form was opened from is used again, so that there is never more
 * than one, and back from it leaves the whole thing. It keeps its search unless it has to take new minutes along.
 */
private fun Navigator.chooseAgain(form: ExerciseForm, minutes: Int?) {
    back()
    val under = state.stack.last()
    when {
        under is ExerciseForm && under.isList -> if (under.minutes != minutes) replace(under.copy(minutes = minutes))
        else -> open(ExerciseForm(form.date, form.entryId, minutes = minutes, choosing = true))
    }
}
