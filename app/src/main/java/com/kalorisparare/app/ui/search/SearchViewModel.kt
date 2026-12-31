package com.kalorisparare.app.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.Product
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.searchKey
import com.kalorisparare.app.domain.isBarcode
import com.kalorisparare.app.domain.normalizeBarcode
import com.kalorisparare.app.ui.food.Lookup
import com.kalorisparare.app.ui.food.lookUp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

private const val QUERY = "query"

/** Where the search among packaged products at Open Food Facts stands. */
sealed interface OnlineSearch {
    data object NotStarted : OnlineSearch
    data object Loading : OnlineSearch
    data object Failed : OnlineSearch
    data class Done(val products: List<Product>) : OnlineSearch
}

/**
 * @property foods matches in the bundled Swedish list, which follow the typing.
 * @property online packaged products, which are only searched for when the user asks.
 * @property lookup the search for the barcode in [query], if it is one.
 */
data class SearchState(
    val query: String = "",
    val foods: List<Product> = emptyList(),
    val online: OnlineSearch = OnlineSearch.NotStarted,
    val lookup: Lookup = Lookup.Idle,
) {
    // Pasted barcodes often contain spaces.
    private val digits: String get() = query.filterNot { it.isWhitespace() }

    /** True when the query looks like a barcode, complete or not. */
    val numeric: Boolean get() = digits.length >= 6 && digits.all { it.isDigit() }

    /** The barcode in the query, if it is a complete one. */
    val barcode: String? get() = digits.takeIf { numeric && isBarcode(it) }

    /**
     * True when the packaged products that were found answer the query better than the bundled foods do, so that
     * they belong on top: more of their first [SHOWN_FIRST] names have a word beginning with each word of the query.
     */
    val productsFirst: Boolean
        get() {
            val products = (online as? OnlineSearch.Done)?.products.orEmpty()
            if (products.isEmpty()) return false
            if (foods.isEmpty()) return true
            val words = query.searchKey().split(' ').filter { it.isNotEmpty() }
            fun good(found: List<Product>) = found.take(SHOWN_FIRST).count { product ->
                val names = product.name.searchKey().split(' ')
                words.all { word -> names.any { it.startsWith(word) } }
            }
            return good(products) > good(foods)
        }
}

/** How many of a section's hits count when the sections are compared, and how many bundled foods are shown at first. */
const val SHOWN_FIRST = 5

/** The food search. The text survives rotation and Android putting the app away; the results are found again. */
class SearchViewModel(
    private val saved: SavedStateHandle,
    key: Search,
    private val repository: Repository,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchState(query = saved[QUERY] ?: key.query))
    val state: StateFlow<SearchState> = _state

    private var inEnglish = false
    private var foodsJob: Job? = null
    private var onlineJob: Job? = null
    private var lookupJob: Job? = null

    init {
        searchFoods()
    }

    fun setQuery(query: String) {
        if (query == _state.value.query) return
        saved[QUERY] = query
        onlineJob?.cancel()
        lookupJob?.cancel()
        _state.update { it.copy(query = query, online = OnlineSearch.NotStarted, lookup = Lookup.Idle) }
        searchFoods()
    }

    /** Chooses the language of the names in the Swedish list. */
    fun setEnglish(english: Boolean) {
        if (english == inEnglish) return
        inEnglish = english
        searchFoods()
    }

    private fun searchFoods() {
        foodsJob?.cancel()
        foodsJob = viewModelScope.launch {
            val foods = repository.searchSwedishFoods(_state.value.query, inEnglish)
            _state.update { it.copy(foods = foods) }
        }
    }

    /** What the search key does: looks up a barcode, or searches among packaged products. */
    fun submit() {
        val state = _state.value
        val barcode = state.barcode
        if (barcode != null) lookUp(barcode) else if (!state.numeric) searchOnline()
    }

    /** Open Food Facts is only asked here, when the user asks for it: never while typing. */
    private fun searchOnline() {
        val query = _state.value.query
        if (query.isBlank() || _state.value.online == OnlineSearch.Loading) return
        _state.update { it.copy(online = OnlineSearch.Loading) }
        onlineJob = viewModelScope.launch {
            val result = try {
                OnlineSearch.Done(repository.searchProducts(query))
            } catch (_: IOException) {
                OnlineSearch.Failed
            }
            _state.update { it.copy(online = result) }
        }
    }

    private fun lookUp(code: String) {
        if (_state.value.lookup == Lookup.Loading) return
        _state.update { it.copy(lookup = Lookup.Loading) }
        lookupJob = viewModelScope.launch {
            val result = repository.lookUp(normalizeBarcode(code))
            _state.update { it.copy(lookup = result) }
        }
    }

    /** The screen has opened the food form for what was found, or the user chose to fill it in. */
    fun lookupHandled() {
        lookupJob?.cancel()
        _state.update { it.copy(lookup = Lookup.Idle) }
    }
}
