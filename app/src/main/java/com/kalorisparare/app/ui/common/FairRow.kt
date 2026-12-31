package com.kalorisparare.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp

/**
 * A few items side by side, as wide as each other, for as long as each of them has room for its content that way.
 * With larger texts every item gets the width its content needs first, the items go on as many lines as that takes
 * and the lines are filled out. So no item is narrower than its content, and no word is broken in the middle.
 */
@Composable
fun FairRow(
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    lineSpacing: Dp = 8.dp,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val lineGap = lineSpacing.roundToPx()
        val wanted = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val available = if (constraints.hasBoundedWidth) constraints.maxWidth else wanted.sum() + gap * (wanted.size - 1)

        // Which items share a line, and how wide each one is.
        val lines = mutableListOf<List<Int>>()
        val widths = IntArray(measurables.size)
        val equal = if (measurables.isEmpty()) 0 else (available - gap * (measurables.size - 1)) / measurables.size
        if (wanted.all { it <= equal }) {
            lines += measurables.indices.toList()
            widths.fill(equal)
        } else {
            var line = mutableListOf<Int>()
            var used = 0
            for (index in measurables.indices) {
                val width = wanted[index].coerceAtMost(available)
                if (line.isNotEmpty() && used + gap + width > available) {
                    lines += line
                    line = mutableListOf()
                    used = 0
                }
                used += (if (line.isEmpty()) 0 else gap) + width
                line += index
                widths[index] = width
            }
            if (line.isNotEmpty()) lines += line
            for (items in lines) {
                val spare = (available - items.sumOf { widths[it] } - gap * (items.size - 1)) / items.size
                items.forEach { widths[it] += spare }
            }
        }

        val placeables = measurables.mapIndexed { index, item -> item.measure(Constraints.fixedWidth(widths[index])) }
        val heights = lines.map { items -> items.maxOf { placeables[it].height } }
        val height = heights.sum() + lineGap * (lines.size - 1).coerceAtLeast(0)
        layout(available.coerceIn(constraints.minWidth, constraints.maxWidth), constraints.constrainHeight(height)) {
            var y = 0
            lines.forEachIndexed { number, items ->
                var x = 0
                for (index in items) {
                    placeables[index].placeRelative(x, y)
                    x += widths[index] + gap
                }
                y += heights[number] + lineGap
            }
        }
    }
}
