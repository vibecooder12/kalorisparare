package com.kalorisparare.app.ui.recipe

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.Recipe
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.MAX_RECIPE_GRAMS
import com.kalorisparare.app.domain.MAX_RECIPE_PORTIONS
import com.kalorisparare.app.domain.RecipeWithIngredients
import com.kalorisparare.app.domain.toDecimalOrNull
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.short
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

private const val PORTIONS = "portions"
private const val COOKED = "cooked"

/**
 * @property recipe the recipe as it is stored, or null until it has been read.
 * @property gone true when the recipe is not there any more.
 * @property name what is typed as the name; likewise [portions] and [cooked], kept as the texts they were typed as.
 * @property failed true when the last change could not be stored.
 */
data class RecipeEditorState(
    val recipe: RecipeWithIngredients? = null,
    val gone: Boolean = false,
    val name: String = "",
    val portions: String = "",
    val cooked: String = "",
    val failed: Boolean = false,
) {
    val portionsValue: Double? get() = portions.toDecimalOrNull()?.takeIf { it > 0 && it <= MAX_RECIPE_PORTIONS }
    val cookedOk: Boolean get() = cooked.isBlank() || cookedValue != null
    val cookedValue: Double? get() = cooked.toDecimalOrNull()?.takeIf { it >= 1 && it <= MAX_RECIPE_GRAMS }
}

/**
 * Puts a recipe together. Every change that can be used is stored at once; a number that cannot be used stays in
 * its field, through rotation and through Android putting the app away, until the user corrects it.
 */
class RecipeEditorViewModel(
    private val saved: SavedStateHandle,
    private val id: Long,
    private val repository: Repository,
    private val locale: Locale,
) : ViewModel() {
    private val _state = MutableStateFlow(RecipeEditorState())
    val state: StateFlow<RecipeEditorState> = _state

    // The recipe with every change made here, also those that are on their way to the database.
    private var current: Recipe? = null

    init {
        viewModelScope.launch {
            repository.recipes.collect { recipes ->
                val found = recipes.firstOrNull { it.recipe.id == id }
                if (found == null) {
                    _state.update { it.copy(gone = true) }
                } else if (current == null) {
                    current = found.recipe
                    _state.update {
                        it.copy(
                            recipe = found,
                            name = found.recipe.name,
                            portions = saved[PORTIONS] ?: found.recipe.portions.short(locale),
                            cooked = saved[COOKED] ?: found.recipe.cookedGrams?.short(locale).orEmpty(),
                        )
                    }
                } else {
                    // The ingredients change in their own forms. The fields here are the user's.
                    _state.update { it.copy(recipe = found.copy(recipe = current ?: found.recipe)) }
                }
            }
        }
    }

    private fun store(change: (Recipe) -> Recipe) {
        val changed = change(current ?: return)
        current = changed
        _state.update { state -> state.copy(recipe = state.recipe?.copy(recipe = changed)) }
        viewModelScope.launch {
            val stored = stored { repository.updateRecipe(changed) }
            _state.update { it.copy(failed = !stored) }
        }
    }

    fun setName(name: String) {
        _state.update { it.copy(name = name) }
        store { it.copy(name = name.trim()) }
    }

    fun setPortions(text: String) {
        saved[PORTIONS] = text
        _state.update { it.copy(portions = text) }
        _state.value.portionsValue?.let { value -> store { it.copy(portions = value) } }
    }

    fun setCooked(text: String) {
        saved[COOKED] = text
        _state.update { it.copy(cooked = text) }
        val state = _state.value
        if (state.cookedOk) store { it.copy(cookedGrams = state.cookedValue) }
    }

    /** Takes the recipe away and hands [done] what was removed, for undo, or null if that did not go through. */
    fun delete(done: (RecipeWithIngredients?) -> Unit) {
        val recipe = _state.value.recipe ?: return
        viewModelScope.launch { done(recipe.takeIf { stored { repository.deleteRecipe(id) } }) }
    }
}
