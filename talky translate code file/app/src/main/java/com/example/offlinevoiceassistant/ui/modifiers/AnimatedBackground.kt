package com.example.offlinevoiceassistant.ui.modifiers

import androidx.compose.animation.core.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate

/**
 * ─── Smooth Animated Gradient Background ──────────────────────────────────────
 * Draws an oversized gradient that shifts continuously to create a dynamic feel.
 * Optimized with modulo translation and size correction.
 */
fun Modifier.animatedGradientBackground(
    colors: List<Color> = listOf(
        Color(0xFFFFF3E0),
        Color(0xFFE1F5FE),
        Color(0xFFF3E5F5),
        Color(0xFFFFF3E0)
    )
): Modifier = composed {
    val brush = remember(colors) { Brush.linearGradient(colors) }

    val infiniteTransition = rememberInfiniteTransition(label = "bgAnim")
    val offset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2000f, // Large enough for smooth loop
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 15000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "offset"
    )

    drawBehind {
        val currentSize = size
        // Use modulo to keep offset within bounds and prevent GPU overdraw / overflow issues
        val modX = offset % currentSize.width
        val modY = offset % currentSize.height
        
        translate(left = modX, top = modY) {
            drawRect(
                brush = brush,
                size = Size(currentSize.width * 2f, currentSize.height * 2f)
            )
        }
    }
}
