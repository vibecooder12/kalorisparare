package com.kalorisparare.app

import com.kalorisparare.app.domain.DaySummary
import com.kalorisparare.app.domain.FEVER_BONUS_KCAL
import com.kalorisparare.app.domain.MacroPreset
import com.kalorisparare.app.domain.isFeverSaturday
import com.kalorisparare.app.domain.keptStreak
import com.kalorisparare.app.domain.nextFeverSaturday
import com.kalorisparare.app.domain.withFever
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FeverTest {
    private val saturday = LocalDate.of(2027, 1, 16)

    /** The 13 days before [saturday] and the Saturday itself, every day with 1,800 of 2,000 kcal eaten. */
    private fun days(change: (DaySummary) -> DaySummary = { it }) = (13L downTo 0L).map { back ->
        change(DaySummary(saturday.minusDays(back), eaten = 1800, burned = 0, goal = 2000, exerciseAddsToBudget = false))
    }

    @Test
    fun `every second Saturday can be a fever day and no other day`() {
        assertTrue(LocalDate.of(2027, 1, 2).isFeverSaturday())
        assertFalse(LocalDate.of(2027, 1, 9).isFeverSaturday())
        assertTrue(saturday.isFeverSaturday())
        assertTrue(LocalDate.of(2026, 12, 19).isFeverSaturday())
        assertFalse(LocalDate.of(2027, 1, 15).isFeverSaturday())
        assertEquals(saturday, LocalDate.of(2027, 1, 3).nextFeverSaturday())
        assertEquals(saturday, saturday.nextFeverSaturday())
    }

    @Test
    fun `thirteen kept days before the Saturday add the bonus to that Saturday only`() {
        val result = days().withFever()
        assertEquals(FEVER_BONUS_KCAL, result.last().bonus)
        assertEquals(2700, result.last().budget)
        assertEquals(900, result.last().remaining)
        assertTrue(result.dropLast(1).none { it.fever })
    }

    @Test
    fun `one day over the goal, one day without food or one missing day gives no fever`() {
        val friday = saturday.minusDays(1)
        assertFalse(days { if (it.date == friday) it.copy(eaten = 2001) else it }.withFever().last().fever)
        assertFalse(days { if (it.date == saturday.minusDays(13)) it.copy(eaten = 0) else it }.withFever().last().fever)
        assertFalse(days().drop(1).withFever().last().fever)
        assertFalse(days { it.copy(goal = null) }.withFever().last().fever)
    }

    @Test
    fun `exercise counts when the user lets it add to the day`() {
        val over = days { it.copy(eaten = 2200, burned = 300) }
        assertFalse(over.withFever().last().fever)
        assertTrue(over.map { it.copy(exerciseAddsToBudget = true) }.withFever().last().fever)
    }

    @Test
    fun `the other Saturday gets nothing however well the days went`() {
        val week = days().map { it.copy(date = it.date.minusDays(7)) }
        assertTrue(week.withFever().none { it.fever })
    }

    @Test
    fun `the developer's day is a fever day whatever came before`() {
        val monday = saturday.minusDays(5)
        val result = days { it.copy(eaten = 5000) }.withFever(forced = monday)
        assertEquals(listOf(monday), result.filter { it.fever }.map { it.date })
    }

    @Test
    fun `the streak counts kept days back from the last one`() {
        assertEquals(14, days().keptStreak())
        assertEquals(3, days { if (it.date == saturday.minusDays(3)) it.copy(eaten = 2500) else it }.keptStreak())
        assertEquals(0, days { if (it.date == saturday) it.copy(eaten = 0) else it }.keptStreak())
    }

    @Test
    fun `every macro preset makes a hundred percent and gives the grams of its calories`() {
        MacroPreset.entries.forEach { assertEquals(it.name, 100, it.protein + it.carbs + it.fat) }
        val grams = MacroPreset.BALANCED.grams(2000)
        assertEquals(100.0, grams.protein, 0.001)
        assertEquals(250.0, grams.carbs, 0.001)
        assertEquals(66.667, grams.fat, 0.001)
        assertEquals(25.0, MacroPreset.KETO.grams(2000).carbs, 0.001)
    }
}
