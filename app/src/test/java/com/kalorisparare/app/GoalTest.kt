package com.kalorisparare.app

import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.DaySummary
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.GoalChange
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import com.kalorisparare.app.domain.goalOn
import com.kalorisparare.app.domain.toDecimalOrNull
import com.kalorisparare.app.domain.totalKcal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GoalTest {
    private val today = LocalDate.of(2026, 6, 15)
    private val man = GoalSettings(
        sex = Sex.MALE, birthYear = 1986, heightCm = 180.0, weightKg = 80.0, activity = ActivityLevel.SEDENTARY,
    )

    @Test fun `maintenance follows Mifflin-St Jeor`() {
        // 10*80 + 6.25*180 - 5*40 + 5 = 1730; 1730 * 1.2 = 2076
        val goal = GoalCalculator.suggest(man, today)!!
        assertEquals(2080, goal.kcal)
        assertEquals(2080, goal.maintenanceKcal)
        assertFalse(goal.raisedToMinimum)
    }

    @Test fun `weekly change moves the goal by 7700 kcal per kilo`() {
        // 2076 - 0.5 * 7700 / 7 = 1526
        assertEquals(1530, GoalCalculator.suggest(man.copy(weeklyChangeKg = -0.5), today)!!.kcal)
        assertEquals(2630, GoalCalculator.suggest(man.copy(weeklyChangeKg = 0.5), today)!!.kcal)
    }

    @Test fun `goal is never suggested below the minimum`() {
        val woman = GoalSettings(
            sex = Sex.FEMALE, birthYear = 1966, heightCm = 160.0, weightKg = 55.0, weeklyChangeKg = -0.75,
        )
        val goal = GoalCalculator.suggest(woman, today)!!
        assertEquals(1200, goal.kcal)
        assertTrue(goal.raisedToMinimum)
    }

    @Test fun `one kilo per week takes 1100 kcal a day when there is room for it`() {
        // 10*120 + 6.25*190 - 5*40 + 5 = 2192.5; 2192.5 * 1.725 = 3782; 3782 - 7700 / 7 = 2682
        val large = man.copy(heightCm = 190.0, weightKg = 120.0, activity = ActivityLevel.HIGH, weeklyChangeKg = -1.0)
        val goal = GoalCalculator.suggest(large, today)!!
        assertEquals(2680, goal.kcal)
        assertEquals(3780, goal.maintenanceKcal)
        assertFalse(goal.raisedToMinimum)
        assertEquals(-1.0, goal.weeklyChangeKg, 0.0)
    }

    @Test fun `one kilo per week stops at the minimum, and the pace that is left is reported`() {
        // 2076 - 1100 = 976 is far below 1500. Kept at 2080, so (1500 - 2080) * 7 / 7700 = -0.53
        val his = GoalCalculator.suggest(man.copy(weeklyChangeKg = -1.0), today)!!
        assertEquals(1500, his.kcal)
        assertTrue(his.raisedToMinimum)
        assertEquals(-0.5, his.weeklyChangeKg, 0.0)

        // 10*55 + 6.25*160 - 5*60 - 161 = 1089; 1089 * 1.2 = 1307; (1200 - 1310) * 7 / 7700 = -0.1
        val woman = GoalSettings(
            sex = Sex.FEMALE, birthYear = 1966, heightCm = 160.0, weightKg = 55.0, weeklyChangeKg = -1.0,
        )
        val hers = GoalCalculator.suggest(woman, today)!!
        assertEquals(1200, hers.kcal)
        assertEquals(1310, hers.maintenanceKcal)
        assertTrue(hers.raisedToMinimum)
        assertEquals(-0.1, hers.weeklyChangeKg, 0.0)
    }

    @Test fun `the pace at the minimum is counted from the figures on the screen, to one decimal`() {
        assertEquals(-0.6, GoalCalculator.weeklyChangeAt(1200, 1860), 0.0)
        assertEquals(-0.5, GoalCalculator.weeklyChangeAt(1500, 2080), 0.0)
        // Raised by only 10 kcal: -1090 * 7 / 7700 = -0.99
        assertEquals(-1.0, GoalCalculator.weeklyChangeAt(1500, 2590), 0.0)
        assertEquals(0.0, GoalCalculator.weeklyChangeAt(1200, 1230), 0.0)
    }

    @Test fun `a minimum above what keeps the weight is reported as a gain`() {
        // 10*40 + 6.25*150 - 5*90 - 161 = 726.5; 726.5 * 1.2 = 872; (1200 - 870) * 7 / 7700 = 0.3
        val small = GoalSettings(sex = Sex.FEMALE, birthYear = 1936, heightCm = 150.0, weightKg = 40.0)
        val goal = GoalCalculator.suggest(small, today)!!
        assertEquals(1200, goal.kcal)
        assertEquals(870, goal.maintenanceKcal)
        assertTrue(goal.raisedToMinimum)
        assertEquals(0.3, goal.weeklyChangeKg, 0.0)
    }

    @Test fun `the wanted pace is reported as it is when the minimum does not decide`() {
        assertEquals(-0.25, GoalCalculator.suggest(man.copy(weeklyChangeKg = -0.25), today)!!.weeklyChangeKg, 0.0)
        assertEquals(0.5, GoalCalculator.suggest(man.copy(weeklyChangeKg = 0.5), today)!!.weeklyChangeKg, 0.0)
        assertEquals(0.0, GoalCalculator.suggest(man, today)!!.weeklyChangeKg, 0.0)
    }

    @Test fun `missing data and minors get no suggestion`() {
        assertNull(GoalCalculator.suggest(man.copy(sex = null), today))
        assertNull(GoalCalculator.suggest(man.copy(weightKg = null), today))
        assertNull(GoalCalculator.suggest(man.copy(birthYear = 2010), today))
    }

    @Test fun `each day keeps the goal that applied then`() {
        val goals = listOf(GoalChange(today, 1800), GoalChange(today.minusDays(10), 2000))
        assertEquals(1800, goals.goalOn(today))
        assertEquals(2000, goals.goalOn(today.minusDays(1)))
        assertEquals(2000, goals.goalOn(today.minusDays(30)))
        assertNull(emptyList<GoalChange>().goalOn(today))
    }

    @Test fun `exercise adds to the budget only when enabled`() {
        val day = DaySummary(today, eaten = 2100, burned = 300, goal = 2000, exerciseAddsToBudget = true)
        assertEquals(200, day.remaining)
        assertEquals(-100, day.copy(exerciseAddsToBudget = false).remaining)
        assertNull(day.copy(goal = null).remaining)
    }

    @Test fun `decimals accept comma and point`() {
        assertEquals(1.5, "1,5".toDecimalOrNull()!!, 0.0)
        assertEquals(1.5, " 1.5 ".toDecimalOrNull()!!, 0.0)
        assertNull("1,5,0".toDecimalOrNull())
        assertNull("NaN".toDecimalOrNull())
        assertEquals(375, totalKcal(250, 1.5, FoodUnit.PORTION))
        assertEquals(150, totalKcal(375, 40.0, FoodUnit.GRAM))
    }
}
