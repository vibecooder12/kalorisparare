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
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.nav.BottomSheetSceneStrategy
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * The form for an exercise entry, as a bottom sheet.
 *
 * @property date the day the entry is logged on.
 * @property entryId the entry to change, or null to add a new one.
 */
@Serializable
data class ExerciseForm(
    @Serializable(with = DateSerializer::class) val date: LocalDate,
    val entryId: Long? = null,
) : NavKey

/** What an exercise entry is called in the diary and other lists. */
@Composable
fun exerciseTitle(entry: ExerciseEntry): String = entry.name

fun EntryProviderScope<NavKey>.exerciseEntries(shell: Shell) {
    entry<ExerciseForm>(metadata = BottomSheetSceneStrategy.sheet()) { key ->
        val repository = shell.container.repository
        val viewModel = viewModel { ExerciseFormViewModel(createSavedStateHandle(), key, repository) }
        // Typed text has to come back at once, or the keyboard and the field disagree about what it says.
        val state by viewModel.state.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)

        val deleted = stringResource(R.string.entry_deleted)
        val undo = stringResource(R.string.undo)
        LaunchedEffect(state.result) {
            when (val result = state.result) {
                is ExerciseFormResult.Saved -> shell.navigator.showDay(result.date)
                is ExerciseFormResult.Deleted -> {
                    shell.messages.show(deleted, undo) { stored { repository.saveExercise(result.entry) } }
                    shell.navigator.back()
                }
                ExerciseFormResult.Gone -> shell.navigator.back()
                null -> {}
            }
        }

        ExerciseSheet(state, viewModel, onDismiss = shell.navigator::back)
    }
}
