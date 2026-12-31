package com.kalorisparare.app

import com.kalorisparare.app.ui.dayLabelPlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The labels under the history chart must never run into each other, however large the user's font is. */
class HistoryChartTest {
    // A plot from x = 100 to x = 800: a week has slots of 100, a month of 30 days slots of a little over 23.
    private fun week(labelWidth: Int) =
        dayLabelPlaces(List(7) { labelWidth }, left = 100f, slot = 100f, right = 800f, minGap = 10f, every = 1)

    private fun month(labelWidth: Int) =
        dayLabelPlaces(List(30) { labelWidth }, left = 100f, slot = 700f / 30, right = 800f, minGap = 10f, every = 7)

    private fun List<Pair<Int, Float>>.days() = map { it.first }

    @Test
    fun aWeekHasALabelForEveryDayWhenTheyFit() {
        val places = week(labelWidth = 60)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), places.days())
        // Centred under the day: the first slot runs from 100 to 200.
        assertEquals(120f, places.first().second, 0.01f)
    }

    @Test
    fun widerLabelsLeaveDaysOutButKeepTheLatestDay() {
        assertEquals(listOf(0, 2, 4, 6), week(labelWidth = 150).days())
        assertEquals(listOf(0, 3, 6), week(labelWidth = 200).days())
        assertEquals(listOf(0, 6), week(labelWidth = 340).days())
        assertEquals(listOf(6), week(labelWidth = 400).days())
    }

    @Test
    fun aMonthLabelsEverySeventhDayCountedBackFromTheLatest() {
        assertEquals(listOf(1, 8, 15, 22, 29), month(labelWidth = 60).days())
        assertEquals(listOf(1, 15, 29), month(labelWidth = 200).days())
        assertEquals(listOf(0, 29), month(labelWidth = 330).days())
    }

    @Test
    fun labelsStayInsideThePlotAndNeverTouch() {
        for (width in 10..420 step 10) {
            for (places in listOf(week(width), month(width))) {
                assertTrue("a label of width $width starts left of the plot", places.all { it.second >= 100f })
                assertTrue("a label of width $width ends right of the plot", places.all { it.second + width <= 800f })
                assertTrue(
                    "labels of width $width touch",
                    places.zipWithNext().all { (a, b) -> a.second + width + 10f <= b.second },
                )
            }
            assertEquals("the latest day of the week lost its label at width $width", 6, week(width).last().first)
            assertEquals("the latest day of the month lost its label at width $width", 29, month(width).last().first)
        }
    }

    @Test
    fun aSingleDayGetsItsLabel() {
        assertEquals(listOf(0), dayLabelPlaces(listOf(50), left = 100f, slot = 700f, right = 800f, minGap = 10f, every = 1).days())
    }
}
