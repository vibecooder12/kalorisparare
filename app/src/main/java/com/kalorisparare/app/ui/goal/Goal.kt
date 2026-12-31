package com.kalorisparare.app.ui.goal

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.DeclinedSuggestion
import com.kalorisparare.app.ui.DraftStore
import com.kalorisparare.app.ui.GoalScreen
import com.kalorisparare.app.ui.GoalViewModel
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.day.DiaryTab
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.settings.Settings
import com.kalorisparare.app.ui.short
import com.kalorisparare.app.ui.weight.LogWeight
import kotlinx.serialization.Serializable

/** The tab with the goal form. */
@Serializable
data object GoalTab : NavKey

private const val DRAFT = "draft"
private const val DECLINED = "declined_suggestion_kcal"

private class SavedDraft(private val saved: SavedStateHandle) : DraftStore {
    override fun read(): String? = saved[DRAFT]
    override fun write(draft: String) { saved[DRAFT] = draft }
}

/** Kept in a small file of its own, so that it holds when the app is closed and opened again. */
private class StoredDecline(context: Context) : DeclinedSuggestion {
    private val file = context.applicationContext.getSharedPreferences("goal_form", Context.MODE_PRIVATE)
    override var kcal: Int?
        get() = if (file.contains(DECLINED)) file.getInt(DECLINED, 0) else null
        set(value) = file.edit { if (value == null) remove(DECLINED) else putInt(DECLINED, value) }
}

fun EntryProviderScope<NavKey>.goalEntries(shell: Shell) {
    entry<GoalTab> {
        val container = shell.container
        val context = LocalContext.current
        val locale = appLocale()
        val viewModel = viewModel {
            GoalViewModel(
                SavedDraft(createSavedStateHandle()),
                container.repository,
                container.today,
                StoredDecline(context),
                decimal = { it.short(locale) },
            )
        }

        // The diary shows the new goal, so that is where a saved goal leads.
        val saved by viewModel.saved.collectAsStateWithLifecycle()
        val goalSaved = stringResource(R.string.goal_saved)
        val couldNotSave = stringResource(R.string.could_not_save)
        LaunchedEffect(saved) {
            when (saved) {
                true -> {
                    shell.messages.show(goalSaved)
                    shell.navigator.open(DiaryTab)
                }
                false -> shell.messages.show(couldNotSave)
                null -> return@LaunchedEffect
            }
            viewModel.savedShown()
        }

        GoalScreen(
            viewModel,
            onSettings = { shell.navigator.open(Settings) },
            onLogWeight = { shell.navigator.open(LogWeight()) },
        )
    }
}
