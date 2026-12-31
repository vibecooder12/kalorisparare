package com.kalorisparare.app.ui.search

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.food.FoodForm
import com.kalorisparare.app.ui.food.Lookup
import com.kalorisparare.app.ui.food.toPrefill
import com.kalorisparare.app.ui.food.unknownProduct
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * The search for a food to log, among the Swedish foods and at Open Food Facts.
 *
 * @property date the day and [meal] that the food is for.
 * @property query what the search starts with.
 */
@Serializable
data class Search(
    @Serializable(with = DateSerializer::class) val date: LocalDate,
    val meal: Meal?,
    val query: String = "",
    /** Set when the food is for an ingredient of that recipe. */
    val recipeId: Long? = null,
) : NavKey

fun EntryProviderScope<NavKey>.searchEntries(shell: Shell) {
    entry<Search> { key ->
        val repository = shell.container.repository
        val viewModel = viewModel { SearchViewModel(createSavedStateHandle(), key, repository) }
        // Typed text has to come back at once, or the keyboard and the field disagree about what it says.
        val state by viewModel.state.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)

        val english = appLocale().language == "en"
        LaunchedEffect(english) { viewModel.setEnglish(english) }

        // The form opens on top of the search, so that back from it returns to the results.
        val found = state.lookup as? Lookup.Found
        LaunchedEffect(found) {
            if (found != null) {
                viewModel.lookupHandled()
                shell.navigator.open(FoodForm(key.date, key.meal, recipeId = key.recipeId, prefill = found.prefill))
            }
        }

        val counting by shell.container.settings.counting.collectAsStateWithLifecycle(Counting.CALORIES)
        SearchScreen(
            state = state,
            points = counting == Counting.POINTS,
            onQuery = viewModel::setQuery,
            onSubmit = viewModel::submit,
            onPick = { shell.navigator.open(FoodForm(key.date, key.meal, recipeId = key.recipeId, prefill = it.toPrefill())) },
            onFillIn = { barcode ->
                viewModel.lookupHandled()
                shell.navigator.open(FoodForm(key.date, key.meal, recipeId = key.recipeId, prefill = unknownProduct(barcode).copy(notice = null)))
            },
            onBack = shell.navigator::back,
        )
    }
}
