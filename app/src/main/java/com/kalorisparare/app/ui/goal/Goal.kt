package com.kalorisparare.app.ui.goal

import com.kalorisparare.app.ui.FeverInfo
import kotlinx.coroutines.flow.map
import com.kalorisparare.app.domain.nextFeverSaturday
import com.kalorisparare.app.domain.keptStreak
import com.kalorisparare.app.domain.FEVER_STREAK_DAYS
import androidx.compose.runtime.remember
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
import com.kalorisparare.app.domain.Counting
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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

/**
 * The suggestion the user has said no to. Kept in a small file of its own, so that it holds when the app is closed
 * and opened again. There is one of these for the whole app: the goal form writes it, and the weight tab follows
 * [changes] so that it does not go on offering what the form no longer does.
 */
class StoredDecline private constructor(context: Context) : DeclinedSuggestion {
    private val file = context.getSharedPreferences("goal_form", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(if (file.contains(DECLINED)) file.getInt(DECLINED, 0) else null)

    /** The declined suggestion now and whenever it changes. */
    val changes: StateFlow<Int?> = current

    override var kcal: Int?
        get() = current.value
        set(value) {
            file.edit { if (value == null) remove(DECLINED) else putInt(DECLINED, value) }
            current.value = value
        }

    companion object {
        @Volatile private var only: StoredDecline? = null

        fun of(context: Context): StoredDecline =
            only ?: synchronized(this) { only ?: StoredDecline(context.applicationContext).also { only = it } }
    }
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
                StoredDecline.of(context),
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

        val macroPreset by remember(container) { container.settings.macroPreset }.collectAsStateWithLifecycle(null)
        // Fever mode: the next Saturday that can be a fever day, and how many days in a row the goal has been kept.
        val today = container.today()
        val streak by remember(container, today) {
            container.repository.summaries(today.minusDays(FEVER_STREAK_DAYS.toLong()), today.minusDays(1))
                .map { it.keptStreak() }
        }.collectAsStateWithLifecycle(null)

        val counting by remember(container) { container.settings.counting }.collectAsStateWithLifecycle(Counting.CALORIES)
        GoalScreen(
            viewModel,
            macroPreset,
            fever = streak?.let { FeverInfo(today.nextFeverSaturday(), it) },
            onSettings = { shell.navigator.open(Settings) },
            onLogWeight = { shell.navigator.open(LogWeight()) },
            onMacroGoal = { shell.navigator.open(MacroGoal) },
            counting = counting,
        )
    }
    macroGoalEntries(shell)
}
