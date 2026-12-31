package com.kalorisparare.app.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

// Once around the edges, ending where it began so that the turning has no seam.
private val neon = listOf(
    Color(0xFFFF00E5), Color(0xFF00E5FF), Color(0xFF76FF03), Color(0xFFFFEA00), Color(0xFFFF6D00), Color(0xFFD500F9),
    Color(0xFFFF00E5),
)

/**
 * The look of a fever day: neon colours that glow in from the edges of the window, wander around it and breathe.
 * It lies on top of the app without taking touches and says nothing to a screen reader. The movement is slow and
 * never blinks, and with animations turned off on the phone the colours stand still.
 */
@Composable
fun FeverGlow(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "fever")
    val turn by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(7_000, easing = LinearEasing)), label = "turn")
    val pulse by transition.animateFloat(
        0.6f, 1f, infiniteRepeatable(tween(1_600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val depth = 24.dp.toPx() * (0.65f + 0.35f * pulse)
        val ink = Color.Black
        val none = Color.Transparent
        val (w, h) = size
        // Where the glow is: strongest at each edge, gone a finger's width in.
        drawRect(Brush.horizontalGradient(listOf(ink, none), 0f, depth), size = Size(depth, h))
        drawRect(Brush.horizontalGradient(listOf(none, ink), w - depth, w), Offset(w - depth, 0f), Size(depth, h))
        drawRect(Brush.verticalGradient(listOf(ink, none), 0f, depth), size = Size(w, depth))
        drawRect(Brush.verticalGradient(listOf(none, ink), h - depth, h), Offset(0f, h - depth), Size(w, depth))
        // Its colours, which only show where something was drawn above.
        rotate(turn) {
            drawCircle(Brush.sweepGradient(neon, center), radius = hypot(w, h) / 2, alpha = pulse, blendMode = BlendMode.SrcIn)
        }
    }
}
