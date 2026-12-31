package com.kalorisparare.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.kalorisparare.app.data.AppColor
import com.kalorisparare.app.ui.appColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test fun `text can be read on its background in every colour, light and dark`() {
        for (color in AppColor.entries) for (dark in listOf(false, true)) {
            val c = appColors(color, dark)
            val pairs = mapOf(
                "primary" to (c.onPrimary to c.primary),
                "primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
                "secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
                "surface" to (c.onSurface to c.surface),
                "surfaceVariant on surfaceContainer" to (c.onSurfaceVariant to c.surfaceContainer),
                "primary on surface" to (c.primary to c.surface),
                "inverse" to (c.inverseOnSurface to c.inverseSurface),
            )
            for ((name, pair) in pairs) {
                val ratio = contrast(pair.first, pair.second)
                assertTrue("$color dark=$dark $name: $ratio", ratio >= 4.5f)
            }
        }
    }

    @Test fun `a theme is as dark or as light as the green one`() {
        for (color in AppColor.entries) {
            assertTrue("$color", appColors(color, dark = true).surface.luminance() < 0.02f)
            assertTrue("$color", appColors(color, dark = false).surface.luminance() > 0.85f)
        }
    }

    @Test fun `green is the theme as it was, and red is red`() {
        assertEquals(Color(0xFF1F6B4A), appColors(AppColor.GREEN, dark = false).primary)
        val red = appColors(AppColor.RED, dark = false).primary
        assertTrue("$red", red.red > 0.6f && red.green < 0.25f && red.blue < 0.25f)
    }
}
