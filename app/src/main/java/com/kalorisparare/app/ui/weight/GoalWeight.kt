package com.kalorisparare.app.ui.weight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.data.loggedKg
import com.kalorisparare.app.domain.WeightProjection
import com.kalorisparare.app.domain.toDecimalOrNull
import com.kalorisparare.app.ui.EntrySheet
import com.kalorisparare.app.ui.NumberField
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.nav.BottomSheetSceneStrategy
import com.kalorisparare.app.ui.nav.Shell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** The sheet in which the goal weight is set, changed or removed. */
@Serializable
data object GoalWeightForm : NavKey

fun EntryProviderScope<NavKey>.goalWeightEntries(shell: Shell) {
    entry<GoalWeightForm>(metadata = BottomSheetSceneStrategy.sheet()) {
        val settings = shell.container.settings
        val locale = appLocale()
        val scope = rememberCoroutineScope()
        // What is stored, read once. Unread is told from no goal weight by the flag.
        val current by produceState<Pair<Boolean, Double?>>(false to null) { value = true to settings.goalWeight.first() }
        // What the user has typed, kept when Android puts the app away. Null until they type.
        var typed by rememberSaveable { mutableStateOf<String?>(null) }
        var failed by rememberSaveable { mutableStateOf(false) }
        val text = typed ?: current.second?.oneDecimal(locale) ?: ""
        val kg = text.toDecimalOrNull()?.let(::loggedKg)

        fun store(value: Double?) {
            scope.launch {
                if (stored { settings.setGoalWeight(value) }) shell.navigator.back() else failed = true
            }
        }
        EntrySheet(
            title = stringResource(R.string.target_weight),
            canSave = kg != null,
            onSave = { store(kg) },
            onDelete = if (current.second != null) ({ store(null) }) else null,
            onDismiss = shell.navigator::back,
            failed = failed,
        ) {
            if (!current.first) return@EntrySheet
            Text(stringResource(R.string.goal_weight_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
            NumberField(
                text, { typed = it; failed = false }, stringResource(R.string.goal_weight_field), kg != null,
                Modifier.fillMaxWidth(),
                decimal = true,
                error = stringResource(R.string.weight_field_error),
                imeAction = ImeAction.Done,
            )
        }
    }
}

/** The goal weight with what is left to it and when the user gets there, or the invitation to set one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalWeightCard(state: WeightState, locale: Locale, onGoalWeight: () -> Unit) {
    val goal = state.goalKg
    val latest = state.latest ?: return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.padding(end = 12.dp).semantics(mergeDescendants = true) {}) {
                    Text(
                        stringResource(R.string.target_weight),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (goal != null) {
                        Text(
                            stringResource(R.string.weight_amount, goal.oneDecimal(locale)),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                }
                OutlinedButton(onClick = onGoalWeight, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(if (goal == null) R.string.goal_weight_set else R.string.target_weight_change))
                }
            }
            if (goal == null) {
                Text(stringResource(R.string.goal_weight_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            when (val projection = state.projection) {
                null -> {}
                WeightProjection.Reached -> Text(stringResource(R.string.goal_weight_reached))
                is WeightProjection.Estimate -> {
                    Text(stringResource(R.string.goal_weight_left, abs(goal - latest.kg).oneDecimal(locale)))
                    Text(
                        stringResource(R.string.goal_weight_eta, duration(projection.days), mediumDate(projection.date, locale)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val pace = projection.weeklyKg.signed(locale)
                    Text(
                        stringResource(
                            when {
                                projection.fromWeighIns -> R.string.goal_weight_by_weigh_ins
                                projection.weighInsAway -> R.string.goal_weight_by_plan_away
                                else -> R.string.goal_weight_by_plan
                            },
                            pace,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is WeightProjection.Unknown -> {
                    Text(stringResource(R.string.goal_weight_left, abs(goal - latest.kg).oneDecimal(locale)))
                    Text(
                        stringResource(
                            if (projection.weighInsAway) R.string.goal_weight_unknown_away else R.string.goal_weight_unknown,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** A time in words: days up to two weeks, then whole weeks. */
@Composable
private fun duration(days: Long): String {
    if (days < 14) return pluralStringResource(R.plurals.goal_weight_days, days.toInt(), days.toInt())
    val weeks = (days / 7.0).roundToInt()
    return pluralStringResource(R.plurals.goal_weight_weeks, weeks, weeks)
}
