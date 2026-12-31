package com.kalorisparare.app

import com.kalorisparare.app.data.HttpResult
import com.kalorisparare.app.data.OpenFoodFacts
import com.kalorisparare.app.data.SwedishFoods
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.UnitMacros
import com.kalorisparare.app.domain.isBarcode
import com.kalorisparare.app.domain.isStoreBarcode
import com.kalorisparare.app.domain.normalizeBarcode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.URLDecoder

class FoodSearchTest {
    private val swedishFoods = SwedishFoods { File("src/main/assets/livsmedel.tsv").inputStream() }

    private fun hit(code: String, name: String, brand: String, kcal: Any?, country: String = "en:sweden") =
        """{"code":"$code","product_name":"$name","brands":["xx:$brand"],"countries":["$country"],
            "nutriments":{"energy-kcal_100g":$kcal}}"""

    private fun answer(vararg hits: String) = HttpResult(200, """{"hits":[${hits.joinToString(",")}]}""")

    @Test fun `barcodes are checked and normalized`() {
        assertTrue(isBarcode("7310865004703"))
        assertTrue(isBarcode("73513513"))
        assertFalse(isBarcode("7310865004704"))
        assertFalse(isBarcode("731086500470"))
        assertFalse(isBarcode("73108650047x3"))
        assertEquals("0012000161155", normalizeBarcode("012000161155"))
        assertEquals("73513513", normalizeBarcode("73513513"))
        assertTrue(isStoreBarcode("2367150112501"))
        assertFalse(isStoreBarcode("20001308"))
    }

    @Test fun `Swedish foods are found with and without accents`() = runBlocking {
        val withAccents = swedishFoods.search("köttbullar", inEnglish = false)
        assertTrue(withAccents.first().name.startsWith("Köttbullar"))
        assertEquals(withAccents, swedishFoods.search("kottbullar", inEnglish = false))
        assertEquals(375, swedishFoods.search("havregryn", inEnglish = false).first().kcalPer100)
        assertTrue(swedishFoods.search("falukorv stekt", inEnglish = false).first().name.contains("falukorv stekt"))
        assertEquals("Rolled oats wholegrain", swedishFoods.search("havregryn", inEnglish = true).first().name)
        assertTrue(swedishFoods.search("  ", inEnglish = false).isEmpty())
    }

    @Test fun `foods and products come with their macros when the source has them`() = runBlocking {
        // Rolled oats in the Swedish Food Agency's list: per 100 g.
        assertEquals(UnitMacros(protein = 9.5, carbs = 64.1, fat = 7.0, saturatedFat = 1.1, sugar = 0.0, fiber = 7.5), swedishFoods.search("havregryn", inEnglish = false).first().macrosPer100)

        fun lookUp(nutriments: String) = runBlocking {
            OpenFoodFacts { HttpResult(200, """{"status":1,"product":{"product_name":"X","nutriments":{$nutriments}}}""") }.product("1")!!
        }
        val bread = lookUp(""""energy-kcal_100g":266,"proteins_100g":8.5,"carbohydrates_100g":46,"fat_100g":3.9""")
        assertEquals(UnitMacros(8.5, 46.0, 3.9), bread.macrosPer100)
        // A value that no food can have is dropped, the others stay. With none at all there are no macros.
        assertEquals(UnitMacros(protein = 8.5), lookUp(""""proteins_100g":8.5,"fat_100g":390""").macrosPer100)
        assertNull(lookUp(""""energy-kcal_100g":266""").macrosPer100)
    }

    @Test fun `product lookup prefers the Swedish name and adds the brand`() = runBlocking {
        val body = """{"status":1,"product":{"code":"7311071330525","product_name":"Lincoln Grovs",
            "product_name_sv":"LingonGrova","brands":"Pågen, Pågen AB","countries_tags":["en:sweden"],
            "product_quantity":"500","product_quantity_unit":"g","serving_quantity":36,
            "nutriments":{"energy-kcal_100g":266}}}"""
        val product = OpenFoodFacts { HttpResult(200, body) }.product("7311071330525")!!
        assertEquals("LingonGrova, Pågen", product.name)
        assertEquals(266, product.kcalPer100)
        assertEquals(36.0, product.servingAmount!!, 0.0)
        assertEquals(500.0, product.packageAmount!!, 0.0)
        assertTrue(product.soldInSweden)
    }

    @Test fun `drinks use milliliters, kJ is converted and impossible values are dropped`() = runBlocking {
        fun lookUp(fields: String) = runBlocking {
            OpenFoodFacts { HttpResult(200, """{"status":1,"product":{"product_name":"X",$fields}}""") }.product("1")!!
        }
        val drink = lookUp(""""quantity":"1,5 l","nutriments":{"energy-kj_100g":196}""")
        assertEquals(FoodUnit.MILLILITER, drink.unit)
        assertEquals(47, drink.kcalPer100)
        assertNull(lookUp(""""quantity":"200 g","nutriments":{"energy-kcal_100g":31500}""").kcalPer100)
        assertNull(lookUp(""""nutriments":{}""").kcalPer100)
    }

    @Test fun `a serving told only in words, or calories told only per serving, are counted`() {
        fun lookUp(fields: String) = runBlocking {
            OpenFoodFacts { HttpResult(200, """{"status":1,"product":{"product_name":"X",$fields}}""") }.product("1")!!
        }
        // The size of a serving in words, without the number.
        assertEquals(60.0, lookUp(""""serving_size":"2 skivor (60 g)","nutriments":{"energy-kcal_100g":266}""").servingAmount)
        assertEquals(30.0, lookUp(""""serving_size":"30g","nutriments":{}""").servingAmount)
        assertEquals(200.0, lookUp(""""quantity":"1 l","serving_size":"1 glas (2 dl)","nutriments":{}""").servingAmount)
        // A solid food measured by volume has no weight to go by.
        assertNull(lookUp(""""quantity":"500 g","serving_size":"1 dl","nutriments":{}""").servingAmount)
        // The number wins over the words.
        assertEquals(36.0, lookUp(""""serving_quantity":36,"serving_size":"1 skiva (40 g)","nutriments":{}""").servingAmount)

        // Energy and macros only per serving: counted to 100 g with the serving's size.
        val bar = lookUp(""""serving_quantity":50,"nutriments":{"energy-kcal_serving":210,"proteins_serving":10,"fat_serving":6.5}""")
        assertEquals(420, bar.kcalPer100)
        assertEquals(UnitMacros(protein = 20.0, fat = 13.0), bar.macrosPer100)
        assertEquals(418, lookUp(""""serving_size":"50 g","nutriments":{"energy-kj_serving":874}""").kcalPer100)
        assertNull(lookUp(""""nutriments":{"energy-kcal_serving":210}""").kcalPer100)
        // Energy without a unit in its name is in kJ.
        assertEquals(100, lookUp(""""nutriments":{"energy_100g":418.4}""").kcalPer100)
    }

    @Test fun `unknown products and failures are told apart`() {
        runBlocking { assertNull(OpenFoodFacts { HttpResult(404, "") }.product("7300000000000")) }
        assertThrows(IOException::class.java) {
            runBlocking { OpenFoodFacts { HttpResult(503, "") }.product("7300000000000") }
        }
        assertThrows(IOException::class.java) {
            runBlocking { OpenFoodFacts { HttpResult(200, "<html>") }.product("7300000000000") }
        }
    }

    @Test fun `search with few hits is widened and best matches come first`() = runBlocking {
        val queries = mutableListOf<String>()
        val service = OpenFoodFacts { url ->
            val query = URLDecoder.decode(url.substringAfter("&q="), "UTF-8").also { queries += it }
            if ("OR" in query) {
                answer(hit("1", "Vanillas", "pagen", 288), hit("2", "Lingongrova", "pagen", 279), hit("3", "Mjöl", "x", "null"))
            } else {
                answer()
            }
        }
        assertEquals(listOf("Lingongrova, Pagen", "Vanillas, Pagen"), service.search("pågen: lingongrova").map { it.name })
        assertEquals(
            listOf(
                "pågen lingongrova countries:\"en:sweden\"",
                "(pågen OR lingongrova) countries:\"en:sweden\"",
                "pågen lingongrova",
            ),
            queries,
        )
    }

    @Test fun `a chain's own brand that is listed abroad is found, after what is sold in Sweden`() = runBlocking {
        val service = OpenFoodFacts { url ->
            if ("sweden" in url) {
                answer(hit("1", "Crownfield Müsli", "lidl", 370))
            } else {
                answer(
                    hit("2", "Crownfield Corn Flakes", "lidl", 377, country = "en:germany"),
                    hit("1", "Crownfield Müsli", "lidl", 370),
                )
            }
        }
        val found = service.search("crownfield")
        assertEquals(listOf("Crownfield Müsli, Lidl", "Crownfield Corn Flakes, Lidl"), found.map { it.name })
        assertEquals(listOf(true, false), found.map { it.soldInSweden })
    }

    @Test fun `with enough products sold in Sweden, other countries are not asked`() = runBlocking {
        val urls = mutableListOf<String>()
        val service = OpenFoodFacts { url ->
            urls += url
            answer(*(1..5).map { hit("$it", "Mjölk $it", "arla", 60) }.toTypedArray())
        }
        assertEquals(5, service.search("mjölk").size)
        assertEquals(1, urls.size)
    }

    @Test fun `products from other countries are only a last resort`() = runBlocking {
        val service = OpenFoodFacts { url ->
            if ("sweden" in url) answer() else answer(hit("4", "Marmite", "marmite", 260, country = "en:france"))
        }
        assertFalse(service.search("marmite").single().soldInSweden)
    }

    @Test fun `packaged products go on top only when they answer the search better`() {
        fun named(vararg names: String) = names.map { com.kalorisparare.app.data.Product(it, 100) }
        fun state(query: String, foods: List<com.kalorisparare.app.data.Product>, products: List<com.kalorisparare.app.data.Product>?) =
            com.kalorisparare.app.ui.search.SearchState(
                query = query,
                foods = foods,
                online = products?.let { com.kalorisparare.app.ui.search.OnlineSearch.Done(it) }
                    ?: com.kalorisparare.app.ui.search.OnlineSearch.NotStarted,
            )
        val skyr = named("Skyr vanilj, Arla", "Skyr naturell, Lidl", "Skyr blåbär")
        // One bundled food against three products that begin with the word.
        assertTrue(state("skyr", named("Skyr naturell"), skyr).productsFirst)
        // Nothing bundled at all.
        assertTrue(state("skyr vanilj", emptyList(), skyr).productsFirst)
        // Equally good: the bundled foods stay on top.
        assertFalse(state("skyr", named("Skyr a", "Skyr b", "Skyr c"), skyr).productsFirst)
        // Products that only hold the word inside another one are no better.
        assertFalse(state("ris", named("Ris kokt"), named("Grisfilé", "Krispbröd")).productsFirst)
        // Not searched yet, or nothing found.
        assertFalse(state("skyr", emptyList(), null).productsFirst)
        assertFalse(state("skyr", emptyList(), emptyList()).productsFirst)
    }
}
