package com.kalorisparare.app.data

import com.kalorisparare.app.domain.UnitMacros
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.text.Normalizer
import java.util.Locale

/**
 * Generic foods and dishes from Livsmedelsverket, the Swedish Food Agency. The list ships with the app and is
 * rebuilt with tools/update_livsmedel.py.
 */
class SwedishFoods(private val open: () -> InputStream) {
    private class Food(val swedish: String, val english: String, val kcal: Int, val macros: UnitMacros?, val zero: Boolean) {
        val swedishKey = swedish.searchKey()
        val englishKey = english.searchKey()
    }

    private val mutex = Mutex()
    private var loaded: List<Food>? = null

    suspend fun search(query: String, inEnglish: Boolean, limit: Int = 40): List<Product> =
        withContext(Dispatchers.Default) {
            val words = query.searchKey().split(' ').filter { it.isNotEmpty() }
            if (words.isEmpty()) return@withContext emptyList()
            foods()
                .mapNotNull { food ->
                    val rank = listOfNotNull(rank(food.swedishKey, words), rank(food.englishKey, words)).minOrNull()
                    rank?.let { it to food }
                }
                .sortedWith(compareBy({ it.first }, { it.second.swedish.length }))
                .take(limit)
                .map { (_, food) -> Product(if (inEnglish) food.english else food.swedish, food.kcal, macrosPer100 = food.macros, zeroPoint = food.zero) }
        }

    /** Null without a match on every word; otherwise lower is better. */
    private fun rank(key: String, words: List<String>): Int? {
        if (words.any { it !in key }) return null
        val names = key.split(' ')
        return when {
            names.first() == words.first() -> 0
            words.all { it in names } -> 1
            key.startsWith(words.first()) -> 2
            words.all { word -> names.any { it.startsWith(word) } } -> 3
            else -> 4
        }
    }

    private suspend fun foods(): List<Food> = mutex.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            open().bufferedReader().useLines { lines ->
                lines.map { it.split('\t') }.map { columns ->
                    // Columns: number, Swedish name, English name, kcal, then protein, fat, carbohydrates, saturated
                    // fat, added sugar and fibre in grams, each empty when the database has no value. All per 100 g.
                    // Last comes "0" for a food that costs no points.
                    fun grams(index: Int) = columns.getOrNull(index)?.toDoubleOrNull()
                    val macros = UnitMacros(
                        protein = grams(4), carbs = grams(6), fat = grams(5),
                        saturatedFat = grams(7), sugar = grams(8), fiber = grams(9),
                    ).orNull()
                    Food(columns[1], columns[2], columns[3].toInt(), macros, zero = columns.getOrNull(10) == "0")
                }.toList()
            }
        }.also { loaded = it }
    }
}

private val accents = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

/** Lower case without accents or punctuation, so that "kottbullar" also finds "Köttbullar". */
fun String.searchKey(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accents, "")
        .replace(separators, " ")
        .trim()
