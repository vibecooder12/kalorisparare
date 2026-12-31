package com.kalorisparare.app.ui.weight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.WeightEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

/** With more weights than this the chart is a line only: the dots would run into each other. */
private const val MOST_DOTS = 45

/**
 * The lines of the weight axis, lowest first, for weights from [lowest] to [highest] kg: round figures that reach
 * just past both, three to six of them. The axis starts near the lowest weight, not at zero, since a few kilos'
 * change would not show on an axis from zero.
 */
internal fun weightAxis(lowest: Double, highest: Double): List<Double> {
    val step = listOf(0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0).first { (highest - lowest) / it <= 4 }
    var bottom = floor(lowest / step + 1e-9)
    var top = ceil(highest / step - 1e-9)
    // The same weight all along still gets a line above and below it.
    if (top - bottom < 2) {
        bottom -= 1
        if (top - bottom < 2) top += 1
    }
    return (bottom.toInt()..top.toInt()).map { it * step }
}

/**
 * The weight over time as a line, each weighing placed by its date between [start] and [end].
 *
 * @param entries the weights from [start] on, oldest first, and at least one.
 */
@Composable
fun WeightChart(entries: List<WeightEntry>, start: LocalDate, end: LocalDate, locale: Locale, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.background
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val textStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()

    val lowest = entries.minOf { it.kg }
    val highest = entries.maxOf { it.kg }
    val axis = remember(lowest, highest) { weightAxis(lowest, highest) }
    val description = pluralStringResource(
        R.plurals.weight_chart_description, entries.size, entries.size,
        mediumDate(entries.first().date, locale), mediumDate(entries.last().date, locale),
        lowest.oneDecimal(locale), highest.oneDecimal(locale),
    )

    // The texts follow the font size the user has chosen, so the room for them is measured.
    val whole = axis.all { it % 1.0 == 0.0 }
    val axisLabels = remember(axis, locale, textStyle, measurer) {
        axis.map { it to measurer.measure(if (whole) it.toInt().toString() else it.oneDecimal(locale), textStyle) }
    }
    val firstDay = remember(start, locale, textStyle, measurer) { measurer.measure(mediumDate(start, locale), textStyle) }
    val lastDay = remember(end, locale, textStyle, measurer) { measurer.measure(mediumDate(end, locale), textStyle) }
    val density = LocalDensity.current
    val gap = with(density) { 8.dp.toPx() }
    val dot = with(density) { 4.dp.toPx() }
    val axisWidth = axisLabels.maxOf { it.second.size.width } + gap
    val plotTop = maxOf(gap, axisLabels.last().second.size.height / 2f)
    val labelRow = gap + maxOf(firstDay.size.height, lastDay.size.height)
    val chartHeight = 180.dp + with(density) { (plotTop + labelRow).toDp() }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.weight_chart_caption, axisLabels.first().second.layoutInput.text.text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(Modifier.fillMaxWidth().height(chartHeight).semantics { contentDescription = description }) {
            val left = axisWidth + dot
            val right = size.width - dot - 1.dp.toPx()
            val bottom = size.height - labelRow
            val days = ChronoUnit.DAYS.between(start, end)
            // A single day has no width: its weight goes in the middle.
            fun x(date: LocalDate) =
                if (days == 0L) (left + right) / 2 else left + (right - left) * ChronoUnit.DAYS.between(start, date) / days
            fun y(kg: Double) = bottom - (bottom - plotTop) * ((kg - axis.first()) / (axis.last() - axis.first())).toFloat()

            for ((kg, text) in axisLabels) {
                drawLine(gridColor, Offset(axisWidth, y(kg)), Offset(size.width, y(kg)), 1.dp.toPx())
                drawText(text, topLeft = Offset(axisWidth - gap - text.size.width, y(kg) - text.size.height / 2))
            }

            val points = entries.map { Offset(x(it.date), y(it.kg)) }
            if (points.size > 1) {
                val line = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(line, lineColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (points.size <= MOST_DOTS) {
                // A ring in the background colour keeps a dot apart from the line and from its neighbours.
                for (point in points) {
                    drawCircle(surfaceColor, dot + 2.dp.toPx(), point)
                    drawCircle(lineColor, dot, point)
                }
            }

            val labelTop = bottom + gap
            if (days == 0L || axisWidth + firstDay.size.width + gap > size.width - lastDay.size.width) {
                drawText(lastDay, topLeft = Offset(size.width - lastDay.size.width, labelTop))
            } else {
                drawText(firstDay, topLeft = Offset(axisWidth, labelTop))
                drawText(lastDay, topLeft = Offset(size.width - lastDay.size.width, labelTop))
            }
        }
    }
}
