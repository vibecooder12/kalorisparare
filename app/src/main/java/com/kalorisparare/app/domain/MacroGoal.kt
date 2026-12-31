package com.kalorisparare.app.domain

/**
 * A way to divide the day's calories between protein, carbohydrates and fat, in percent of the calories. The three
 * always make 100.
 *
 * [BALANCED] lies inside the ranges of the Nordic Nutrition Recommendations 2023 (protein 10 to 20, carbohydrates
 * 45 to 60 and fat 25 to 40 percent) and is the goal until the user chooses another. The others are the usual forms
 * of the diets they are named after. Keep the names: the chosen one is stored by name.
 */
enum class MacroPreset(val protein: Int, val carbs: Int, val fat: Int) {
    BALANCED(20, 50, 30),
    HIGH_PROTEIN(30, 40, 30),
    HIGH_CARB(15, 60, 25),
    LOW_CARB(30, 25, 45),
    LCHF(20, 10, 70),
    KETO(20, 5, 75);

    /** The grams of each macro that [kcal] calories divide into: 4 kcal per gram of protein and carbs, 9 of fat. */
    fun grams(kcal: Int): Macros = Macros(
        protein = kcal * protein / 100.0 / KCAL_PER_G_PROTEIN,
        carbs = kcal * carbs / 100.0 / KCAL_PER_G_CARBS,
        fat = kcal * fat / 100.0 / KCAL_PER_G_FAT,
    )
}
