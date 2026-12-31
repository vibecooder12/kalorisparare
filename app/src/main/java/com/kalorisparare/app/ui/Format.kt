package com.kalorisparare.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.domain.toDecimalOrNull
import java.text.NumberFormat
import java.util.Locale

/** The locale matching the language the texts are shown in, keeping the user's region when the language agrees. */
@Composable
fun appLocale(): Locale {
    val device = LocalConfiguration.current.locales[0]
    val shown = Locale.forLanguageTag(stringResource(R.string.locale_tag))
    return if (device.language == shown.language) device else shown
}

/** The number with what it is counted in: "1 250 kcal", or "42 p" when the user counts in points. */
@Composable
fun Int.counted(counting: Counting): String =
    stringResource(if (counting == Counting.POINTS) R.string.points_value else R.string.kcal_value, grouped(appLocale()))

fun Int.grouped(locale: Locale): String = NumberFormat.getIntegerInstance(locale).format(this)

fun Double.short(locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = 2
        isGroupingUsed = false
    }.format(this)

fun String.toDecimalIn(range: ClosedFloatingPointRange<Double>): Double? = toDecimalOrNull()?.takeIf { it in range }

fun String.toIntIn(range: IntRange): Int? = trim().toIntOrNull()?.takeIf { it in range }
