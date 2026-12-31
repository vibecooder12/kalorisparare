package com.kalorisparare.app.ui.search

import androidx.lifecycle.SavedStateHandle
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.TestDiary
import com.kalorisparare.app.ui.common.MainDispatcherRule
import com.kalorisparare.app.ui.common.afterRestore
import com.kalorisparare.app.ui.common.await
import com.kalorisparare.app.ui.food.Lookup
import com.kalorisparare.app.ui.food.PrefillNotice
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SearchViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val diary = TestDiary()
    private val key = Search(diary.day, Meal.LUNCH, "köttbullar")

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle(), key: Search = this.key) =
        SearchViewModel(handle, key, diary.repository)

    @Test fun `the search opens with the name from the form and finds Swedish foods without asking anybody`() = runBlocking {
        val state = viewModel().state.await { it.foods.isNotEmpty() }
        assertEquals("köttbullar", state.query)
        assertEquals(listOf("Köttbullar stekta"), state.foods.map { it.name })
        assertEquals(OnlineSearch.NotStarted, state.online)
        assertTrue(diary.openFoodFacts.asked.isEmpty())
    }

    @Test fun `typing never asks Open Food Facts`() = runBlocking {
        val viewModel = viewModel()
        "havregryn".indices.forEach { viewModel.setQuery("havregryn".take(it + 1)) }
        viewModel.setQuery("7311071330525")
        viewModel.state.await { it.query == "7311071330525" && it.foods.isEmpty() }
        assertTrue(diary.openFoodFacts.asked.isEmpty())
    }

    @Test fun `names follow the app's language`() = runBlocking {
        val viewModel = viewModel(key = key.copy(query = "meatballs"))
        viewModel.setEnglish(true)
        assertEquals(listOf("Meatballs fried"), viewModel.state.await { it.foods.isNotEmpty() }.foods.map { it.name })
    }

    @Test fun `the search key asks for packaged products, once`() = runBlocking {
        val viewModel = viewModel()
        viewModel.submit()
        val done = viewModel.state.await { it.online is OnlineSearch.Done }.online as OnlineSearch.Done
        assertEquals(listOf("LingonGrova Pågen", "Mellanmjölk Arla"), done.products.map { it.name })
        val asked = diary.openFoodFacts.asked.size

        viewModel.setQuery("köttbullar")
        assertEquals("the same text again changes nothing", asked, diary.openFoodFacts.asked.size)
        assertTrue(viewModel.state.value.online is OnlineSearch.Done)
    }

    @Test fun `new text drops the products that were found for the old one`() = runBlocking {
        val viewModel = viewModel()
        viewModel.submit()
        viewModel.state.await { it.online is OnlineSearch.Done }
        viewModel.setQuery("fil")
        assertEquals(OnlineSearch.NotStarted, viewModel.state.value.online)
    }

    @Test fun `a service that is down is told, and the search can be made again`() = runBlocking {
        diary.openFoodFacts.status = 503
        val viewModel = viewModel()
        viewModel.submit()
        viewModel.state.await { it.online == OnlineSearch.Failed }

        diary.openFoodFacts.status = 200
        viewModel.submit()
        assertTrue(viewModel.state.await { it.online is OnlineSearch.Done }.online is OnlineSearch.Done)
    }

    @Test fun `a barcode is looked up instead of searched for, spaces and all`() = runBlocking {
        val viewModel = viewModel()
        viewModel.setQuery("7311 0713 30525")
        assertEquals("7311071330525", viewModel.state.value.barcode)
        viewModel.submit()

        val found = viewModel.state.await { it.lookup is Lookup.Found }.lookup as Lookup.Found
        assertEquals(listOf("LingonGrova Pågen", 266, "7311071330525"), found.prefill.run { listOf(name, unitKcal, barcode) })
        assertTrue(diary.openFoodFacts.asked.none { "/search?" in it })

        viewModel.lookupHandled()
        assertEquals(Lookup.Idle, viewModel.state.value.lookup)
    }

    @Test fun `a barcode that nobody knows leads to a form to fill in`() = runBlocking {
        val viewModel = viewModel()
        viewModel.setQuery("7310865004710")
        viewModel.submit()
        val found = viewModel.state.await { it.lookup is Lookup.Found }.lookup as Lookup.Found
        assertEquals(PrefillNotice.NOT_FOUND, found.prefill.notice)
        assertEquals("7310865004710", found.prefill.barcode)
    }

    @Test fun `an unfinished number is neither looked up nor searched for`() = runBlocking {
        val viewModel = viewModel()
        viewModel.setQuery("73110713")
        viewModel.setQuery("7311071")
        viewModel.submit()
        assertEquals(OnlineSearch.NotStarted, viewModel.state.value.online)
        assertEquals(Lookup.Idle, viewModel.state.value.lookup)
        assertTrue(diary.openFoodFacts.asked.isEmpty())
    }

    @Test fun `the search text survives the app being put away, and the foods are found again`() = runBlocking {
        val handle = SavedStateHandle()
        viewModel(handle).setQuery("knäcke")

        val restored = viewModel(handle.afterRestore())

        val state = restored.state.await { it.foods.isNotEmpty() }
        assertEquals("knäcke", state.query)
        assertEquals(listOf("Knäckebröd råg"), state.foods.map { it.name })
        assertTrue(diary.openFoodFacts.asked.isEmpty())
    }
}
