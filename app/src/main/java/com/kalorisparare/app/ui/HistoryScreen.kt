package com.kalorisparare.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.domain.DaySummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(viewModel: HistoryViewModel, onOpenDay: (LocalDate) -> Unit) {
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    val days by viewModel.days.collectAsStateWithLifecycle()
    val locale = appLocale()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(7, 30).forEachIndexed { index, count ->
                    SegmentedButton(
                        selected = days == count,
                        onClick = { viewModel.showDays(count) },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) { Text(pluralStringResource(R.plurals.last_days, count, count)) }
                }
            }
        }
        val list = summaries ?: return@LazyColumn
        val logged = list.filter { it.eaten > 0 }
        if (logged.isEmpty() && list.all { it.burned == 0 }) {
            item { Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyLarge) }
            return@LazyColumn
        }
        if (logged.isNotEmpty()) {
            item {
                Column {
                    Text(
                        logged.map { it.eaten }.average().roundToInt().counted(list.first().counting),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        // The number of logged days decides the form: "1 av 7 dagar loggad", "3 av 7 dagar loggade".
                        pluralStringResource(R.plurals.average_eaten, logged.size, logged.size, list.size),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { HistoryChart(list, locale, onOpenDay) }
        item {
            Column {
                list.asReversed().filter { it.eaten > 0 || it.burned > 0 }.forEach { day ->
                    HistoryRow(day, locale) { onOpenDay(day.date) }
                }
            }
        }
    }
}

/** Bars show what was eaten; the line shows the goal that applied each day. Tapping a day opens it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryChart(days: List<DaySummary>, locale: Locale, onOpenDay: (LocalDate) -> Unit) {
    val barColor = MaterialTheme.colorScheme.primary
    val goalColor = MaterialTheme.colorScheme.onSurface
    val surfaceColor = MaterialTheme.colorScheme.background
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textStyle = MaterialTheme.typography.labelMedium.copy(color = textColor)
    val measurer = rememberTextMeasurer()
    val points = days.first().counting == Counting.POINTS
    val description = stringResource(if (points) R.string.chart_description_points else R.string.chart_description)

    val highest = days.maxOf { maxOf(it.eaten, it.goal ?: 0) }
    // Points are a few dozen a day where calories are a couple of thousand.
    val step = when {
        highest <= 15 -> 5
        highest <= 60 -> 20
        highest <= 150 -> 50
        highest <= 1500 -> 500
        else -> ceil(highest / 3000.0).toInt() * 1000
    }
    val top = maxOf(1, ceil(highest / step.toDouble()).toInt()) * step

    // The texts follow the font size the user has chosen, so the room for them is measured and never a fixed size.
    val axisLabels = remember(top, step, locale, textStyle, measurer) {
        (0..top step step).map { it to measurer.measure(it.grouped(locale), textStyle) }
    }
    val dayLabels = remember(days, locale, textStyle, measurer) {
        // Day and month in the order of the user's language: 31/12 in Swedish, 12/31 in American English.
        val pattern = if (days.size <= 7) "EEE" else android.text.format.DateFormat.getBestDateTimePattern(locale, "Md")
        val format = DateTimeFormatter.ofPattern(pattern, locale)
        days.map { measurer.measure(it.date.format(format), textStyle) }
    }
    val density = LocalDensity.current
    val gap = with(density) { 8.dp.toPx() }
    val labelGap = with(density) { 6.dp.toPx() }
    val axisWidth = axisLabels.maxOf { it.second.size.width } + gap
    // The highest axis label is centred on the top line, so half of it has to fit above the plot.
    val plotTop = maxOf(gap, axisLabels.last().second.size.height / 2f)
    val labelRow = labelGap + dayLabels.maxOf { it.size.height }
    val chartHeight = 188.dp + with(density) { (plotTop + labelRow).toDp() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LegendItem(stringResource(R.string.eaten)) {
                Surface(Modifier.size(12.dp), shape = RoundedCornerShape(3.dp), color = barColor) {}
            }
            if (days.any { it.goal != null }) {
                LegendItem(stringResource(R.string.goal_before_exercise)) {
                    Surface(Modifier.width(16.dp).height(2.dp), color = goalColor) {}
                }
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .semantics { contentDescription = description }
                .pointerInput(days, axisWidth) {
                    detectTapGestures { tap ->
                        val slot = (size.width - axisWidth) / days.size
                        if (tap.x >= axisWidth) {
                            days.getOrNull(((tap.x - axisWidth) / slot).toInt())?.let { onOpenDay(it.date) }
                        }
                    }
                },
        ) {
            val left = axisWidth
            val bottom = size.height - labelRow
            val slot = (size.width - left) / days.size
            fun y(kcal: Int) = bottom - (bottom - plotTop) * kcal / top

            for ((value, text) in axisLabels) {
                drawLine(gridColor, Offset(left, y(value)), Offset(size.width, y(value)), 1.dp.toPx())
                drawText(text, topLeft = Offset(left - gap - text.size.width, y(value) - text.size.height / 2))
            }

            val barWidth = minOf(24.dp.toPx(), slot - 2.dp.toPx())
            days.forEachIndexed { i, day ->
                if (day.eaten > 0) {
                    val x = left + slot * i + (slot - barWidth) / 2
                    val barTop = y(day.eaten)
                    val radius = CornerRadius(minOf(4.dp.toPx(), barWidth / 2, bottom - barTop))
                    val bar = Path().apply {
                        addRoundRect(
                            RoundRect(Rect(x, barTop, x + barWidth, bottom), topLeft = radius, topRight = radius),
                        )
                    }
                    drawPath(bar, barColor)
                }
            }
            // A wider line in the background colour keeps the goal readable where it crosses a bar.
            drawGoal(days, surfaceColor, 4.dp.toPx(), left, slot, ::y)
            drawGoal(days, goalColor, 2.dp.toPx(), left, slot, ::y)

            // One label per day for a week and every seventh for a month, or fewer when the texts are too wide.
            val places = dayLabelPlaces(
                widths = dayLabels.map { it.size.width },
                left = left,
                slot = slot,
                right = size.width,
                minGap = labelGap,
                every = if (days.size <= 7) 1 else 7,
            )
            for ((day, x) in places) drawText(dayLabels[day], topLeft = Offset(x, bottom + labelGap))
        }
    }
}

/**
 * Which days get a label under the chart, and where it starts: pairs of the day's index and the label's left edge.
 *
 * A label is centred under its day, but stays between [left] and [right]. Every [every]-th day gets one, counted back
 * from the last day so that the latest day always has its label. If those would touch, with less than [minGap]
 * between them, every second or third of them is kept, then only the first and the last day, then only the last.
 */
internal fun dayLabelPlaces(
    widths: List<Int>,
    left: Float,
    slot: Float,
    right: Float,
    minGap: Float,
    every: Int,
): List<Pair<Int, Float>> {
    val last = widths.lastIndex
    fun places(stride: Int) = (last downTo 0 step stride).reversed().map { day ->
        val centred = left + slot * (day + 0.5f) - widths[day] / 2f
        day to centred.coerceAtMost(right - widths[day]).coerceAtLeast(left)
    }
    fun apart(places: List<Pair<Int, Float>>) =
        places.zipWithNext().all { (a, b) -> a.second + widths[a.first] + minGap <= b.second }

    val strides = listOf(every, every * 2, every * 3).filter { it < last } + listOfNotNull(last.takeIf { it > 0 })
    return strides.map(::places).firstOrNull(::apart) ?: places(maxOf(last, 1)).takeLast(1)
}

private fun DrawScope.drawGoal(
    days: List<DaySummary>,
    color: Color,
    width: Float,
    left: Float,
    slot: Float,
    y: (Int) -> Float,
) {
    days.forEachIndexed { i, day ->
        val goal = day.goal ?: return@forEachIndexed
        val start = left + slot * i
        drawLine(color, Offset(start, y(goal)), Offset(start + slot, y(goal)), width)
        val previous = days.getOrNull(i - 1)?.goal
        if (previous != null && previous != goal) {
            drawLine(color, Offset(start, y(previous)), Offset(start, y(goal)), width)
        }
    }
}

@Composable
private fun LegendItem(text: String, mark: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box { mark() }
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HistoryRow(day: DaySummary, locale: Locale, onClick: () -> Unit) {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
    val remaining = day.remaining
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        // The space keeps the two sides apart when large text makes the left one fill its room and wrap.
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                day.date.format(DateTimeFormatter.ofPattern(pattern, locale)).replaceFirstChar { it.titlecase(locale) },
                style = MaterialTheme.typography.bodyLarge,
            )
            if (day.burned > 0) {
                Text(
                    stringResource(
                        if (day.counting == Counting.POINTS) R.string.burned_points_value else R.string.burned_value,
                        day.burned.grouped(locale),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(day.eaten.counted(day.counting), style = MaterialTheme.typography.bodyLarge)
            if (remaining != null) {
                Text(
                    stringResource(
                        if (remaining >= 0) R.string.under_by else R.string.over_by,
                        abs(remaining).grouped(locale),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider()
}
