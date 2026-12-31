package com.kalorisparare.app.data

import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.MAX_KCAL_PER_100
import com.kalorisparare.app.domain.normalizeBarcode
import com.kalorisparare.app.domain.UnitMacros
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/** Status and body of a response; the body is only needed for 200. */
class HttpResult(val status: Int, val body: String)

/**
 * Packaged products from the open, volunteer-run database openfoodfacts.org.
 *
 * The service asks apps to identify themselves and not to search on every keystroke, so [search] is only meant to be
 * called when the user asks for it.
 */
class OpenFoodFacts(private val get: (String) -> HttpResult = ::httpGet) {

    /** Null if the product isn't in the database. */
    suspend fun product(barcode: String): Product? = request(
        "https://world.openfoodfacts.org/api/v2/product/$barcode.json?fields=$FIELDS",
        notFound = null,
    ) { json ->
        if (json.optInt("status") == 1) json.optJSONObject("product")?.let(::parseProduct) else null
    }

    /**
     * Products sold in Sweden first. The service only matches when every word is in the product's name, and brands
     * are often missing there, so a search with few hits is repeated in a more forgiving way.
     */
    suspend fun search(query: String): List<Product> {
        val words = query.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val found = LinkedHashMap<String, Product>()
        fun add(products: List<Product>) = products.forEach { found.putIfAbsent(it.barcode ?: it.name, it) }

        add(searchFor(words.joinToString(" ") + SWEDEN))
        if (found.size < ENOUGH) {
            val loose = if (words.size == 1) "${words[0]}*" else words.joinToString(" OR ", "(", ")")
            add(searchFor(loose + SWEDEN))
        }
        if (found.isEmpty()) add(searchFor(words.joinToString(" ")))

        val keys = words.map { it.searchKey() }
        return found.values.sortedByDescending { product ->
            val name = product.name.searchKey()
            keys.count { it in name }
        }
    }

    private suspend fun searchFor(query: String): List<Product> = request(
        "https://search.openfoodfacts.org/search?langs=sv,en&page_size=30&fields=$FIELDS&q=" +
            URLEncoder.encode(query, "UTF-8"),
        notFound = emptyList(),
    ) { json ->
        val hits = json.optJSONArray("hits") ?: JSONArray()
        (0 until hits.length()).mapNotNull { hits.optJSONObject(it) }
            .mapNotNull(::parseProduct)
            .filter { it.kcalPer100 != null }
    }

    private suspend fun <T> request(url: String, notFound: T, parse: (JSONObject) -> T): T =
        withContext(Dispatchers.IO) {
            val result = get(url)
            when (result.status) {
                200 -> try {
                    parse(JSONObject(result.body))
                } catch (e: JSONException) {
                    throw IOException("Unexpected answer from Open Food Facts", e)
                }
                404 -> notFound
                else -> throw IOException("Open Food Facts answered ${result.status}")
            }
        }

    private companion object {
        const val FIELDS = "code,product_name,product_name_sv,brands,quantity,product_quantity,product_quantity_unit," +
            "serving_quantity,nutriments,countries,countries_tags"
        const val SWEDEN = " countries:\"en:sweden\""
        const val ENOUGH = 5
    }
}

/** Null if the product has neither name nor brand. Reads both the product and the search format. */
fun parseProduct(json: JSONObject): Product? {
    val brand = json.texts("brands").firstOrNull()?.toBrandName()
    val title = (json.text("product_name_sv") ?: json.text("product_name"))?.replace(Regex("\\s+"), " ")
    val name = when {
        title == null -> brand ?: return null
        brand == null || brand.searchKey() in title.searchKey() -> title
        else -> "$title, $brand"
    }
    return Product(
        name = name,
        kcalPer100 = json.optJSONObject("nutriments")?.let(::kcalPer100),
        unit = if (json.isLiquid()) FoodUnit.MILLILITER else FoodUnit.GRAM,
        // 100 is almost always the table's reference amount rather than a real serving.
        servingAmount = json.amount("serving_quantity")?.takeIf { it != 100.0 },
        packageAmount = json.amount("product_quantity"),
        barcode = json.text("code")?.let(::normalizeBarcode),
        soldInSweden = "en:sweden" in json.texts("countries") + json.texts("countries_tags"),
        macrosPer100 = json.optJSONObject("nutriments")?.let(::macrosPer100),
    )
}

/** Volunteers type these in, so impossible values are treated as missing. */
private fun kcalPer100(nutriments: JSONObject): Int? {
    val kcal = nutriments.number("energy-kcal_100g") ?: nutriments.number("energy-kj_100g")?.let { it / 4.184 }
    return kcal?.roundToInt()?.takeIf { it in 0..MAX_KCAL_PER_100 }
}

/** Grams per 100 g or ml. A value that no food can have is treated as missing, like the calories. */
private fun macrosPer100(nutriments: JSONObject): UnitMacros? {
    fun grams(key: String) = nutriments.number(key)?.takeIf { it in 0.0..100.0 }
    return UnitMacros(grams("proteins_100g"), grams("carbohydrates_100g"), grams("fat_100g")).orNull()
}

private fun JSONObject.isLiquid(): Boolean {
    val unit = text("product_quantity_unit")
    if (unit != null) return unit.lowercase() == "ml"
    return text("quantity")?.contains(Regex("\\d\\s*(ml|cl|dl|l|liter)\\b", RegexOption.IGNORE_CASE)) == true
}

private fun JSONObject.amount(key: String): Double? = number(key)?.takeIf { it in 1.0..10_000.0 }

private fun JSONObject.number(key: String): Double? = optDouble(key).takeIf { it.isFinite() }

private fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }

/** Lists come as arrays from the search and, for brands, as comma-separated text from the product lookup. */
private fun JSONObject.texts(key: String): List<String> {
    val array = optJSONArray(key) ?: return text(key)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    return (0 until array.length()).map { array.optString(it) }.filter { it.isNotEmpty() }
}

/** The search gives brands as "xx:arla-ko". */
private fun String.toBrandName(): String {
    val tag = removePrefix("xx:")
    return (if (tag != this) tag.replace('-', ' ') else tag).replaceFirstChar { it.titlecase() }
}

private fun httpGet(url: String): HttpResult {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "AndroidCalorieDiary/0.4")
        val status = connection.responseCode
        val body = if (status == 200) connection.inputStream.bufferedReader().use { it.readText() } else ""
        return HttpResult(status, body)
    } finally {
        connection.disconnect()
    }
}
