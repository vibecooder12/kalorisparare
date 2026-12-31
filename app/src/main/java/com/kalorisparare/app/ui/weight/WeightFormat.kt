package com.kalorisparare.app.ui.weight

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** A weight with its one decimal, as 82,5 in Swedish. */
fun Double.oneDecimal(locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
        isGroupingUsed = false
    }.format(this)

/** A change of weight with its sign, a real minus sign when it went down: −0,6 and +1,2. Zero has none. */
fun Double.signed(locale: Locale): String {
    val sign = if (this > 0) "+" else if (this < 0) "\u2212" else ""
    return sign + abs(this).oneDecimal(locale)
}

/** Day, month and year with the month shortened: 24 dec. 2026. */
fun mediumDate(date: LocalDate, locale: Locale): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMMyyyy")
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}
