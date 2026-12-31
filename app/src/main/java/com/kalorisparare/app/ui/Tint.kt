package com.kalorisparare.app.ui

import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Turning a colour to another hue, in the OKLCH colour space, where a colour keeps how light it looks when its
 * hue changes. A theme made this way from the green one has the same contrasts as the green one.
 */

private fun linear(channel: Int): Double {
    val c = channel / 255.0
    return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

private fun encoded(linear: Double): Double =
    if (linear <= 0.0031308) linear * 12.92 else 1.055 * linear.pow(1 / 2.4) - 0.055

/** Red, green and blue of the colour with that lightness, chroma and hue. They are outside 0..1 if no screen can show it. */
private fun rgb(l: Double, c: Double, h: Double): DoubleArray {
    val a = c * cos(h)
    val b = c * sin(h)
    val l3 = (l + 0.3963377774 * a + 0.2158037573 * b).pow(3)
    val m3 = (l - 0.1055613458 * a - 0.0638541728 * b).pow(3)
    val s3 = (l - 0.0894841775 * a - 1.2914855480 * b).pow(3)
    return doubleArrayOf(
        encoded(4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3),
        encoded(-1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3),
        encoded(-0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3),
    )
}

private const val EDGE = 0.0005

private fun DoubleArray.showable() = all { it >= -EDGE && it <= 1 + EDGE }

/**
 * The colour [argb] with its hue turned by [degrees] and its chroma multiplied by [chroma], as light as before.
 * If no screen can show the result, the chroma is lowered until one can.
 */
fun tinted(argb: Int, degrees: Double, chroma: Double): Int {
    val r = linear(argb shr 16 and 0xFF)
    val g = linear(argb shr 8 and 0xFF)
    val b = linear(argb and 0xFF)
    val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    val lightness = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
    val okA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
    val okB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
    val hue = atan2(okB, okA) + Math.toRadians(degrees)
    var wanted = hypot(okA, okB) * chroma
    var result = rgb(lightness, wanted, hue)
    if (!result.showable()) {
        var low = 0.0
        repeat(20) {
            val middle = (low + wanted) / 2
            if (rgb(lightness, middle, hue).showable()) low = middle else wanted = middle
        }
        result = rgb(lightness, low, hue)
    }
    val (red, green, blue) = result.map { (it.coerceIn(0.0, 1.0) * 255).roundToInt() }
    return (argb and 0xFF000000.toInt()) or (red shl 16) or (green shl 8) or blue
}
