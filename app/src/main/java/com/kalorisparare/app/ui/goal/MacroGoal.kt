package com.kalorisparare.app.ui.goal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.MacroPreset
import com.kalorisparare.app.domain.goalOn
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.BackHeader
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.nav.Shell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.roundToInt

/** The screen where the user chooses how the day's calories should divide into protein, carbs and fat. */
@Serializable
data object MacroGoal : NavKey

@get:StringRes
val MacroPreset.label: Int
    get() = when (this) {
        MacroPreset.BALANCED -> R.string.macro_balanced
        MacroPreset.HIGH_PROTEIN -> R.string.macro_high_protein
        MacroPreset.HIGH_CARB -> R.string.macro_high_carb
        MacroPreset.LOW_CARB -> R.string.macro_low_carb
        MacroPreset.LCHF -> R.string.macro_lchf
        MacroPreset.KETO -> R.string.macro_keto
    }

@get:StringRes
private val MacroPreset.help: Int
    get() = when (this) {
        MacroPreset.BALANCED -> R.string.macro_balanced_help
        MacroPreset.HIGH_PROTEIN -> R.string.macro_high_protein_help
        MacroPreset.HIGH_CARB -> R.string.macro_high_carb_help
        MacroPreset.LOW_CARB -> R.string.macro_low_carb_help
        MacroPreset.LCHF -> R.string.macro_lchf_help
        MacroPreset.KETO -> R.string.macro_keto_help
    }

/**
 * @property preset the stored choice, or null until it has been read.
 * @property kcal today's calorie goal, which the grams are counted on, or null without a goal.
 * @property failed true when the last choice could not be stored.
 */
data class MacroGoalState(val preset: MacroPreset? = null, val kcal: Int? = null, val failed: Boolean = false)

class MacroGoalViewModel(private val settings: AppSettings, repository: Repository, today: LocalDate) : ViewModel() {
    private val failed = MutableStateFlow(false)

    val state: StateFlow<MacroGoalState> =
        combine(settings.macroPreset, repository.goalChanges, failed) { preset, goals, failed ->
            MacroGoalState(preset, goals.goalOn(today), failed)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MacroGoalState())

    /** Stores the choice. The diary follows what is stored. */
    fun choose(preset: MacroPreset) {
        viewModelScope.launch { failed.value = !stored { settings.setMacroPreset(preset) } }
    }
}

fun EntryProviderScope<NavKey>.macroGoalEntries(shell: Shell) {
    entry<MacroGoal> {
        val container = shell.container
        val viewModel = viewModel { MacroGoalViewModel(container.settings, container.repository, container.today()) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        MacroGoalScreen(state, viewModel::choose, shell.navigator::back)
    }
}

@Composable
fun MacroGoalScreen(state: MacroGoalState, onChoose: (MacroPreset) -> Unit, onBack: () -> Unit) {
    val locale = appLocale()
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.macro_goal), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.macro_goal_intro),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.selectableGroup()) {
                MacroPreset.entries.forEach { preset ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .selectable(state.preset == preset, role = Role.RadioButton) { onChoose(preset) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = state.preset == preset, onClick = null)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(stringResource(preset.label), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.macro_shares, preset.protein, preset.carbs, preset.fat),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            state.kcal?.let { kcal ->
                                val grams = preset.grams(kcal)
                                Text(
                                    stringResource(
                                        R.string.macro_grams_at,
                                        grams.protein.roundToInt().grouped(locale),
                                        grams.carbs.roundToInt().grouped(locale),
                                        grams.fat.roundToInt().grouped(locale),
                                        kcal.grouped(locale),
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Text(
                                stringResource(preset.help),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (state.failed) {
                Text(
                    stringResource(R.string.could_not_save),
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                stringResource(R.string.macro_goal_note),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
