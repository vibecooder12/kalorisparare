package com.kalorisparare.app.ui.day

import com.kalorisparare.app.ui.goal.label
import com.kalorisparare.app.domain.MacroPreset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.ui.counted
import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.food.label
import com.kalorisparare.app.ui.grouped
import com.kalorisparare.app.ui.short
import kotlin.math.roundToInt

// One colour per meal or macro, always the same one, in an order that people with the common kinds of colour
// blindness can tell apart, light and dark each chosen for its own background. The names and figures beside the
// chart carry the same information, so the colours are never the only way to read it.
private val LightSlices = listOf(Color(0xFF257DE0), Color(0xFFF47230), Color(0xFF00B894), Color(0xFFF2A600))
private val DarkSlices = listOf(Color(0xFF338CED), Color(0xFFE76624), Color(0xFF00A888), Color(0xFFD28E05))

private class Part(val name: String, val share: Int, val figure: String, val color: Color)

/**
 * How the day's calories are divided: by meal, or by protein, carbohydrates and fat. The user chooses which.
 *
 * @param food what was eaten on the day. With nothing eaten, nothing is shown.
 * @param preset the macro goal, and [budget] the day's calories that it divides: together they give each macro's
 * grams to aim for. Without either, the macros are shown without a goal.
 */
@Composable
fun SplitCard(
    food: List<FoodEntry>,
    preset: MacroPreset?,
    budget: Int?,
    modifier: Modifier = Modifier,
    counting: Counting = Counting.CALORIES,
) {
    val points = counting == Counting.POINTS
    if (food.isEmpty()) return
    var byMacros by rememberSaveable { mutableStateOf(false) }
    val locale = appLocale()
    val colors = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) DarkSlices else LightSlices

    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(if (points) R.string.split_title_points else R.string.split_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(R.string.split_by_meal, R.string.split_by_macros).forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = byMacros == (index == 1),
                        onClick = { byMacros = index == 1 },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) { Text(stringResource(label)) }
                }
            }

            if (byMacros) {
                val split = macroSplit(food)
                val kcal = split.kcal
                val goal = if (preset != null && budget != null) preset.grams(budget) else null
                val goals = goal?.let { listOf(it.protein, it.carbs, it.fat) }
                if (kcal.sum() == 0) {
                    Text(stringResource(R.string.split_macros_none), style = MaterialTheme.typography.bodyMedium)
                    if (preset != null && goal != null) MacroGoalLine(preset)
                } else {
                    val shares = percents(kcal)
                    val names = listOf(R.string.protein, R.string.carbs, R.string.fat)
                    val parts = names.indices.map { index ->
                        val eaten = stringResource(R.string.grams_short, split.grams[index].roundToInt().grouped(locale))
                        val grams = goals?.let {
                            val aim = stringResource(R.string.grams_short, it[index].roundToInt().grouped(locale))
                            stringResource(R.string.split_macro_of_goal, eaten, aim)
                        } ?: eaten
                        // In points the macros are followed by their shares alone.
                        val share = stringResource(R.string.percent, shares[index])
                        Part(stringResource(names[index]), kcal[index], if (points) share else "$grams · $share", colors[index])
                    }
                    Split(
                        parts, if (points) null else kcal.sum().grouped(locale), stringResource(R.string.split_center_kcal),
                        stringResource(R.string.split_macros_description),
                    )
                    if (split.without > 0) {
                        Text(
                            pluralStringResource(R.plurals.split_macros_missing, split.without, split.without),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (preset != null && goal != null) MacroGoalLine(preset)
                    Text(
                        stringResource(R.string.split_macros_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val split = if (points) mealPointSplit(food) else mealSplit(food)
                val shares = percents(split.map { it.second })
                val parts = split.mapIndexed { index, (meal, kcal) ->
                    val figure = kcal.counted(counting)
                    Part(stringResource(meal.label), kcal, "$figure · " + stringResource(R.string.percent, shares[index]), colors[index])
                }
                Split(
                    parts, split.sumOf { it.second }.grouped(locale),
                    stringResource(if (points) R.string.split_center_points else R.string.split_center_kcal),
                    stringResource(if (points) R.string.split_meals_description_points else R.string.split_meals_description),
                )
            }
        }
    }
}

@Composable
private fun MacroGoalLine(preset: MacroPreset) {
    Text(
        stringResource(
            R.string.split_macro_goal, stringResource(preset.label),
            stringResource(R.string.macro_shares, preset.protein, preset.carbs, preset.fat),
        ),
        style = MaterialTheme.typography.bodySmall,
    )
}

/** The ring and, beside it, each part with its name and figures. Under each other when there is no room beside. */
@Composable
private fun Split(parts: List<Part>, total: String?, unit: String, description: String) {
    BoxWithConstraints {
        val beside = maxWidth / LocalDensity.current.fontScale >= 280.dp && LocalDensity.current.fontScale <= 1.5f
        if (beside) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Ring(parts, total, unit, description)
                Legend(parts, Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Ring(parts, total, unit, description)
                Legend(parts, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Ring(parts: List<Part>, total: String?, unit: String, description: String) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    // The ring grows with the text size, so that the figure in its middle still fits inside it.
    val diameter = 120.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.7f)
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(diameter).semantics { contentDescription = description }) {
            val width = 18.dp.toPx()
            val inset = width / 2
            val arc = Size(size.width - width, size.height - width)
            val sum = parts.sumOf { it.share }
            if (sum <= 0) {
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(width))
                return@Canvas
            }
            // A gap of background between neighbours, so that two parts never touch. One part alone is a whole ring.
            val shown = parts.count { it.share > 0 }
            val gap = if (shown > 1) (2.dp.toPx() / (size.width / 2 - inset) * 180f / Math.PI.toFloat()) else 0f
            var start = -90f
            parts.forEach { part ->
                if (part.share <= 0) return@forEach
                val sweep = 360f * part.share / sum
                // A part smaller than the gap still gets a sliver, so that it does not vanish.
                drawArc(
                    part.color, start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false,
                    Offset(inset, inset), arc, style = Stroke(width),
                )
                start += sweep
            }
        }
        // The description of the ring says what this is; the legend has the figures.
        if (total != null) Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(total, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(
                unit,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Legend(parts: List<Part>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        parts.forEach { part ->
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).background(part.color, CircleShape))
                // Name and figures on one line while they have room for it, to keep the card low.
                FlowRow(
                    Modifier.padding(start = 10.dp).weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(part.name, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        part.figure,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
