package com.kalorisparare.app

import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.domain.WeightProjection
import com.kalorisparare.app.domain.projectGoalWeight
import com.kalorisparare.app.domain.weighInPace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GoalWeightTest {
    private val today = LocalDate.of(2027, 3, 1)
    private fun weight(daysAgo: Long, kg: Double) = WeightEntry(today.minusDays(daysAgo), kg)

    @Test
    fun `without regular weigh-ins the plan gives the time, ten kilos at one a week is ten weeks`() {
        val result = projectGoalWeight(listOf(weight(40, 90.0)), goalKg = 80.0, plannedWeeklyKg = -1.0, today)
        result as WeightProjection.Estimate
        assertEquals(70, result.days)
        assertEquals(today.plusWeeks(10), result.date)
        assertFalse(result.fromWeighIns)
        assertFalse(result.weighInsAway)
    }

    @Test
    fun `regular weigh-ins give the pace and the time`() {
        // Half a kilo a week for three weeks, where the plan says one.
        val weights = listOf(weight(60, 93.0), weight(21, 91.5), weight(14, 91.0), weight(7, 90.5), weight(0, 90.0))
        assertEquals(-0.5, weighInPace(weights, today)!!, 0.001)
        val result = projectGoalWeight(weights, goalKg = 85.0, plannedWeeklyKg = -1.0, today) as WeightProjection.Estimate
        assertTrue(result.fromWeighIns)
        assertEquals(70, result.days)
        assertEquals(-0.5, result.weeklyKg, 0.001)
    }

    @Test
    fun `weigh-ins count only when they are regular`() {
        assertNull(weighInPace(listOf(weight(0, 90.0)), today))
        // Two weights three days apart say too little.
        assertNull(weighInPace(listOf(weight(3, 90.4), weight(0, 90.0)), today))
        // The last weight is more than two weeks old.
        assertNull(weighInPace(listOf(weight(27, 91.0), weight(15, 90.0)), today))
        // Older than four weeks does not count at all.
        assertNull(weighInPace(listOf(weight(50, 95.0), weight(0, 90.0)), today))
    }

    @Test
    fun `weigh-ins that go the wrong way leave the time to the plan and say so`() {
        val weights = listOf(weight(14, 89.0), weight(7, 89.5), weight(0, 90.0))
        val result = projectGoalWeight(weights, goalKg = 80.0, plannedWeeklyKg = -0.5, today) as WeightProjection.Estimate
        assertFalse(result.fromWeighIns)
        assertTrue(result.weighInsAway)
        assertEquals(140, result.days)
        assertEquals(WeightProjection.Unknown(weighInsAway = true), projectGoalWeight(weights, 80.0, null, today))
    }

    @Test
    fun `no plan and no weigh-ins, or a plan that leads away, give no time`() {
        val one = listOf(weight(2, 90.0))
        assertEquals(WeightProjection.Unknown(weighInsAway = false), projectGoalWeight(one, 80.0, null, today))
        assertEquals(WeightProjection.Unknown(weighInsAway = false), projectGoalWeight(one, 80.0, 0.0, today))
        assertEquals(WeightProjection.Unknown(weighInsAway = false), projectGoalWeight(one, 80.0, 0.25, today))
    }

    @Test
    fun `gaining works the same way`() {
        val result = projectGoalWeight(listOf(weight(1, 60.0)), goalKg = 62.0, plannedWeeklyKg = 0.25, today)
        assertEquals(56, (result as WeightProjection.Estimate).days)
    }

    @Test
    fun `the goal is reached at the goal weight and past it`() {
        assertEquals(WeightProjection.Reached, projectGoalWeight(listOf(weight(30, 90.0), weight(0, 80.0)), 80.0, -1.0, today))
        assertEquals(WeightProjection.Reached, projectGoalWeight(listOf(weight(30, 90.0), weight(0, 79.2)), 80.0, -1.0, today))
        assertEquals(WeightProjection.Reached, projectGoalWeight(listOf(weight(0, 80.0)), 80.0, null, today))
    }
}
