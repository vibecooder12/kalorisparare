package com.kalorisparare.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What a fever day adds to the day's calories: a cheat meal's worth, on the careful side. */
const val FEVER_BONUS_KCAL = 700

/** How many days in a row before the Saturday the goal must have been kept. */
const val FEVER_STREAK_DAYS = 13

// Every second Saturday counted from this one can be a fever day.
private val firstFeverSaturday = LocalDate.of(2027, 1, 2)

/** True on every second Saturday: the only days that can be fever days. */
fun LocalDate.isFeverSaturday(): Boolean =
    dayOfWeek == DayOfWeek.SATURDAY && Math.floorMod(ChronoUnit.DAYS.between(firstFeverSaturday, this), 14L) == 0L

/** The next day that can be a fever day, counted from this day and including it. */
fun LocalDate.nextFeverSaturday(): LocalDate = generateSequence(this) { it.plusDays(1) }.first { it.isFeverSaturday() }

/** A day keeps its goal when something was logged as eaten and it stayed within the day's calories. */
val DaySummary.keptGoal: Boolean get() = eaten > 0 && (remaining ?: -1) >= 0

/**
 * The same days with the fever bonus on those that earned it: every second Saturday before which the goal was kept
 * [FEVER_STREAK_DAYS] days in a row. A Saturday whose days before are not all in the list earns nothing, so hand
 * in that many days more than are needed.
 *
 * @receiver days that follow on each other, oldest first, without bonus.
 * @param forced a day that is a fever day whatever came before it: the developer's switch.
 */
fun List<DaySummary>.withFever(forced: LocalDate? = null): List<DaySummary> = mapIndexed { index, day ->
    val earned = day.date.isFeverSaturday() && index >= FEVER_STREAK_DAYS &&
        subList(index - FEVER_STREAK_DAYS, index).all { it.keptGoal }
    if ((earned || day.date == forced) && day.goal != null) day.copy(bonus = FEVER_BONUS_KCAL) else day
}

/** How many days in a row up to and including the last of these the goal was kept. */
fun List<DaySummary>.keptStreak(): Int = asReversed().takeWhile { it.keptGoal }.size
