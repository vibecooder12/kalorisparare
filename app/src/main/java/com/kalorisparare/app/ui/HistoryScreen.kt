package com.kalorisparare.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalorisparare.app.R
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
            Text(
                stringResource(R.string.tab_history),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(7, 30).forEachIndexed { index, count ->
                    SegmentedButton(
                        selected = days == count,
                        onClick = { viewModel.showDays(count) },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) { Text(stringResource(R.string.last_days, count)) }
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
                        stringResource(R.string.kcal_value, logged.map { it.eaten }.average().roundToInt().grouped(locale)),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        stringResource(R.string.average_eaten, logged.size, list.size),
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
@Composable
private fun HistoryChart(days: List<DaySummary>, locale: Locale, onOpenDay: (LocalDate) -> Unit) {
    val barColor = MaterialTheme.colorScheme.primary
    val goalColor = MaterialTheme.colorScheme.onSurface
    val surfaceColor = MaterialTheme.colorScheme.background
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textStyle = MaterialTheme.typography.labelMedium.copy(color = textColor)
    val measurer = rememberTextMeasurer()
    val description = stringResource(R.string.chart_description)

    val highest = days.maxOf { maxOf(it.eaten, it.goal ?: 0) }
    val step = if (highest <= 1500) 500 else ceil(highest / 3000.0).toInt() * 1000
    val top = maxOf(1, ceil(highest / step.toDouble()).toInt()) * step

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LegendItem(stringResource(R.string.eaten)) {
                Surface(Modifier.size(12.dp), shape = RoundedCornerShape(3.dp), color = barColor) {}
            }
            if (days.any { it.goal != null }) {
                LegendItem(stringResource(R.string.goal_before_exercise)) {
                    Surface(Modifier.width(16.dp).height(2.dp), color = goalColor) {}
                }
            }
        }
        val dayFormat = DateTimeFormatter.ofPattern(if (days.size <= 7) "EEE" else "d/M", locale)
        val axisWidth = 44.dp
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .semantics { contentDescription = description }
                .pointerInput(days) {
                    detectTapGestures { tap ->
                        val left = axisWidth.toPx()
                        val slot = (size.width - left) / days.size
                        if (tap.x >= left) days.getOrNull(((tap.x - left) / slot).toInt())?.let { onOpenDay(it.date) }
                    }
                },
        ) {
            val left = axisWidth.toPx()
            val plotTop = 8.dp.toPx()
            val bottom = size.height - 24.dp.toPx()
            val slot = (size.width - left) / days.size
            fun y(kcal: Int) = bottom - (bottom - plotTop) * kcal / top

            for (value in 0..top step step) {
                drawLine(gridColor, Offset(left, y(value)), Offset(size.width, y(value)), 1.dp.toPx())
                val text = measurer.measure(value.grouped(locale), textStyle)
                drawText(text, topLeft = Offset(left - 8.dp.toPx() - text.size.width, y(value) - text.size.height / 2))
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

            // One label per day for a week; for a month every seventh, counted back from today.
            days.forEachIndexed { i, day ->
                if (days.size <= 7 || (days.lastIndex - i) % 7 == 0) {
                    val text = measurer.measure(day.date.format(dayFormat), textStyle)
                    val x = (left + slot * (i + 0.5f) - text.size.width / 2).coerceAtMost(size.width - text.size.width)
                    drawText(text, topLeft = Offset(x, bottom + 6.dp.toPx()))
                }
            }
        }
    }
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
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                day.date.format(DateTimeFormatter.ofPattern(pattern, locale)).replaceFirstChar { it.titlecase(locale) },
                style = MaterialTheme.typography.bodyLarge,
            )
            if (day.burned > 0) {
                Text(
                    stringResource(R.string.burned_value, day.burned.grouped(locale)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(stringResource(R.string.kcal_value, day.eaten.grouped(locale)), style = MaterialTheme.typography.bodyLarge)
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
