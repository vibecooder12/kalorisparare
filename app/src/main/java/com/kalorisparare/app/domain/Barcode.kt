package com.kalorisparare.app.domain

/** True for complete EAN-8, UPC-A, EAN-13 and GTIN-14 numbers with a correct check digit. */
fun isBarcode(text: String): Boolean {
    if (text.length !in setOf(8, 12, 13, 14) || text.any { it !in '0'..'9' }) return false
    // Counted from the right, every second digit starting next to the check digit weighs three.
    val sum = text.dropLast(1).reversed().withIndex().sumOf { (i, c) -> c.digitToInt() * if (i % 2 == 0) 3 else 1 }
    return (10 - sum % 10) % 10 == text.last().digitToInt()
}

/** The same product can be read as 12, 13 or 14 digits; this gives them one spelling. */
fun normalizeBarcode(code: String): String =
    if (code.length <= 8) code.padStart(8, '0') else code.trimStart('0').padStart(13, '0')

/**
 * True for numbers a shop prints itself, typically on meat, cheese and other goods sold by weight. They hold the
 * price or weight, so they differ from package to package and mean nothing outside the shop.
 */
fun isStoreBarcode(code: String): Boolean = code.length == 13 && code.startsWith("2")
