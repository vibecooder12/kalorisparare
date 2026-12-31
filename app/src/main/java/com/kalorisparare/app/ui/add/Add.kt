package com.kalorisparare.app.ui.add

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.exercise.ExerciseForm
import com.kalorisparare.app.ui.food.FoodForm
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.recipe.RecipeEditor
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** The page that the diary's round button opens: what to add to [date], a meal, a recipe or exercise. */
@Serializable
data class Add(@Serializable(with = DateSerializer::class) val date: LocalDate) : NavKey

fun EntryProviderScope<NavKey>.addEntries(shell: Shell) {
    entry<Add> { key ->
        val navigator = shell.navigator
        val scope = rememberCoroutineScope()
        val couldNotSave = stringResource(R.string.could_not_save)
        // Each choice takes this page's place, so that going back from it leads to the diary.
        AddScreen(
            // The form asks which meal the food is for.
            onMeal = { navigator.replace(FoodForm(key.date, null)) },
            onRecipe = {
                scope.launch {
                    var id = 0L
                    if (stored { id = shell.container.repository.newRecipe() }) {
                        navigator.replace(RecipeEditor(id, key.date, null))
                    } else {
                        shell.messages.show(couldNotSave)
                    }
                }
            },
            onExercise = { navigator.replace(ExerciseForm(key.date)) },
            onBack = navigator::back,
        )
    }
}
