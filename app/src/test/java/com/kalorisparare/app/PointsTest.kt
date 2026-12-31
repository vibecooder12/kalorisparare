package com.kalorisparare.app

import com.kalorisparare.app.data.FoodEntry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.Recipe
import com.kalorisparare.app.data.RecipeIngredient
import com.kalorisparare.app.data.SwedishFoods
import com.kalorisparare.app.data.TestDiary
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Points
import com.kalorisparare.app.domain.RecipeWithIngredients
import com.kalorisparare.app.ui.day.mealPointSplit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

class PointsTest {
    private class Food(val name: String, val kcal: Int, val saturatedFat: Int, val sugar: Int, val protein: Int, val fiber: Int, val points: Int)

    // What WeightWatchers' app showed for these foods in 2026, as collected with the fit that the weights come from.
    private val foods = listOf(
        Food("Vanilla ice cream 1/4 cup", 68, 2, 5, 1, 0, 4),
        Food("Vanilla ice cream 1/2 cup", 136, 4, 11, 2, 1, 7),
        Food("Vanilla ice cream 1 cup", 272, 9, 21, 5, 1, 15),
        Food("Peanut butter 1 tbsp", 95, 2, 1, 4, 1, 3),
        Food("Peanut butter 2 tbsp", 190, 4, 2, 7, 2, 7),
        Food("Peanut butter 1/3 cup", 507, 9, 5, 19, 5, 18),
        Food("Cheddar 1 oz", 114, 5, 0, 6, 0, 5),
        Food("Cheddar 2 slices", 225, 11, 0, 13, 0, 10),
        Food("Raisin bran 1/2 cup", 95, 0, 5, 3, 4, 3),
        Food("Raisin bran 1 cup", 190, 0, 9, 5, 7, 6),
        Food("Raisin bran 1.5 cups", 285, 0, 14, 8, 11, 9),
        Food("Cola 12 oz", 144, 0, 40, 0, 0, 12),
        Food("Cola 20 oz", 240, 0, 67, 0, 0, 20),
        Food("Cola 1 l", 405, 0, 113, 0, 0, 33),
        Food("Butter 1 tbsp", 100, 7, 0, 0, 0, 6),
        Food("Butter 2 tbsp", 200, 14, 0, 0, 0, 11),
        Food("Butter 1/4 cup", 400, 28, 0, 0, 0, 22),
        Food("Deli turkey 2 oz", 90, 2, 1, 9, 0, 3),
        Food("Whey 1 scoop", 122, 1, 0, 26, 0, 2),
        Food("Whey 3 scoops", 366, 2, 0, 78, 0, 6),
        Food("Hamburger", 590, 11, 7, 25, 3, 21),
        Food("Milkshake", 340, 6, 42, 9, 0, 20),
        Food("Large fries", 480, 3, 0, 7, 6, 14),
        Food("Wrap", 540, 7, 2, 16, 6, 17),
        Food("Pizza, 8 slices", 2560, 48, 16, 96, 16, 90),
    )

    private fun points(food: Food) =
        Points.raw(food.kcal.toDouble(), food.saturatedFat.toDouble(), food.sugar.toDouble(), food.protein.toDouble(), food.fiber.toDouble()).roundToInt()

    @Test fun theFormulaGivesWhatWeightWatchersShowsForKnownFoods() {
        for (food in foods) assertEquals(food.name, food.points, points(food))
    }

    @Test fun pointsNeverGoBelowNothing() {
        assertEquals(0.0, Points.raw(0.0, protein = 100.0), 0.0)
    }

    private fun entry(kcal: Int, zero: Boolean = false, perKcal: Double? = null, sugar: Double? = null) = FoodEntry(
        date = LocalDate.of(2026, 6, 15), meal = Meal.LUNCH, name = "Food", unitKcal = kcal, amount = 1.0,
        unit = FoodUnit.PORTION, kcal = kcal, unitSugar = sugar, zeroPoint = zero, pointsPerKcal = perKcal,
    )

    @Test fun anEntryWithCaloriesAloneIsCountedFromThem() {
        assertEquals(9, entry(300).points)
        assertNull(entry(300).macros)
    }

    @Test fun sugarAloneIsCountedButIsNoMacro() {
        val soda = entry(144, sugar = 40.0)
        assertEquals(12, soda.points)
        // The macro chart leaves out an entry without protein, carbohydrates and fat.
        assertNull(soda.macros)
    }

    @Test fun aZeroPointFoodCostsNothingWhateverItHolds() {
        assertEquals(0, entry(627, zero = true).points)
    }

    @Test fun aDishCostsWhatItsIngredientsDoAndFreeOnesStayFree() {
        fun ingredient(name: String, kcal: Int, zero: Boolean = false) =
            RecipeIngredient(recipeId = 1, name = name, unitKcal = kcal, amount = 1.0, unit = FoodUnit.PORTION, kcal = kcal, zeroPoint = zero)
        val stew = RecipeWithIngredients(
            Recipe(1, "Stew", portions = 2.0),
            listOf(ingredient("Chicken", 400, zero = true), ingredient("Cream", 600)),
        )
        // Only the cream costs: 600 kcal are 18.2 points, 9 a portion.
        assertEquals(9, stew.pointsPerPortion)
        val portion = entry(500, perKcal = stew.pointsPerKcal)
        assertEquals(9, portion.points)
    }

    @Test fun theBudgetFollowsTheCalorieGoalAndIsNeverBelowTheMinimum() {
        assertEquals(23, Points.budget(1200))
        assertEquals(23, Points.budget(900))
        assertEquals(33, Points.budget(1500))
        assertEquals(50, Points.budget(2000))
    }

    @Test fun inPointsModeTheDayIsSummedInPoints() = runTest {
        val diary = TestDiary()
        val day = diary.day
        diary.repository.saveGoal(GoalSettings(mode = GoalMode.MANUAL, manualKcal = 2000), 2000, day)
        diary.repository.logFood(entry(300).copy(date = day), remember = false, barcode = null)
        diary.repository.logFood(entry(627, zero = true).copy(date = day), remember = false, barcode = null)

        val calories = diary.repository.summaries(day, day).first().single()
        assertEquals(927, calories.eaten)
        assertEquals(2000, calories.goal)
        assertEquals(Counting.CALORIES, calories.counting)

        diary.counting = Counting.POINTS
        val points = diary.repository.summaries(day, day).first().single()
        assertEquals(9, points.eaten)
        assertEquals(50, points.goal)
        assertEquals(41, points.remaining)
        assertEquals(Counting.POINTS, points.counting)
        // What is counted from calories, such as the macro goal, still has them.
        assertEquals(2000, points.calorieBudget)
    }

    @Test fun theWeeklyPointsFollowTheDailyBudgetWithinTheirLimits() {
        assertEquals(14, Points.weekly(23))
        assertEquals(30, Points.weekly(50))
        assertEquals(42, Points.weekly(90))
    }

    @Test fun whatADayGoesOverByIsTakenFromTheWeeksPoints() = runTest {
        val diary = TestDiary(LocalDate.of(2026, 6, 17)) // a Wednesday
        val wednesday = diary.day
        diary.counting = Counting.POINTS
        diary.repository.saveGoal(GoalSettings(mode = GoalMode.MANUAL, manualKcal = 2000), 2000, wednesday.minusDays(10))
        // 2,000 kcal of plain food are 61 points: 11 over the budget of 50.
        diary.repository.logFood(entry(2000).copy(date = wednesday.minusDays(1)), remember = false, barcode = null)
        diary.repository.logFood(entry(300).copy(date = wednesday), remember = false, barcode = null)
        // Last week does not count, and neither does a day that stayed within its budget.
        diary.repository.logFood(entry(3000).copy(date = wednesday.minusDays(3)), remember = false, barcode = null)

        val weekly = diary.repository.weeklyPoints(wednesday).first()!!
        assertEquals(30, weekly.allowance)
        assertEquals(11, weekly.used)
        assertEquals(19, weekly.left)

        diary.counting = Counting.CALORIES
        assertNull(diary.repository.weeklyPoints(wednesday).first())
    }

    @Test fun thePieChartOfMealsIsInPoints() {
        val food = listOf(entry(300), entry(144, sugar = 40.0).copy(meal = Meal.DINNER), entry(600, zero = true).copy(meal = Meal.DINNER))
        assertEquals(listOf(Meal.BREAKFAST to 0, Meal.LUNCH to 9, Meal.DINNER to 12, Meal.SNACK to 0), mealPointSplit(food))
    }

    @Test fun theBundledListMarksPlainFoodsAsFreeAndPreparedOnesNot() = runTest {
        val foods = SwedishFoods { File("src/main/assets/livsmedel.tsv").inputStream() }
        suspend fun zero(name: String) = foods.search(name, inEnglish = false, limit = 400).firstOrNull { it.name == name }?.zeroPoint
            ?: error("$name is not in the list")
        for (name in listOf(
            "Äpple m. skal", "Banan", "Potatis kokt m. salt", "Kyckling bröstfilé rå u. skinn", "Ägg kokt", "Torsk rå",
            "Lax kokt m. salt", "Havregryn fullkorn", "Kikärtor konserv. u. lag", "Tofu fast", "Kvarg naturell fett 0,2%",
            "Nöt innanlår rå", "Broccoli",
        )) assertTrue(name, zero(name))
        for (name in listOf(
            "Kyckling bröstfilé rå m. skinn", "Potatis råstekt", "Äpple torkat", "Läsk cola", "Yoghurt naturell fett 3% berikad",
            "Havregrynsgröt kokt m. mjölk", "Vita bönor m. tomatsås konserv.",
        )) assertFalse(name, zero(name))
    }

    @Test fun theBundledListTellsWhatPointsAreCountedFrom() = runTest {
        val foods = SwedishFoods { File("src/main/assets/livsmedel.tsv").inputStream() }
        val cola = foods.search("Läsk cola", inEnglish = false).first { it.name == "Läsk cola" }
        assertEquals(10.0, cola.macrosPer100?.sugar)
        val oats = foods.search("Havregryn fullkorn", inEnglish = false).first()
        assertEquals(7.5, oats.macrosPer100?.fiber)
        assertEquals(1.1, oats.macrosPer100?.saturatedFat)
    }
}
