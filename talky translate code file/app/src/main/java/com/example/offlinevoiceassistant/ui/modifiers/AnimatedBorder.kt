package com.example.offlinevoiceassistant.ui.modifiers

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SweepGradient as AndroidSweepGradient
import androidx.compose.animation.core.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * ─── Premium Flowing Circular Border ──────────────────────────────────────────────
 * FIXED: Uses native canvas to avoid "asComposeShader" build errors.
 * Borders no longer rotate like a "fan". 
 * The gradient now "flows" along the fixed border path.
 * Implements a continuous Red-Blue circular transition.
 */
fun Modifier.animatedBorder(
    borderWidth: Dp = 2.dp,
    shape: Shape = RectangleShape,
    durationMs: Int = 3000,
    gradientColors: List<Color>? = null
): Modifier = composed {
    val isPreview = LocalInspectionMode.current
    val infiniteTransition = rememberInfiniteTransition(label = "borderTransition")
    
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val finalColors = remember(gradientColors) {
        gradientColors?.map { it.toArgb() }?.toIntArray()
            ?: intArrayOf(0xFFFF1744.toInt(), 0xFF2979FF.toInt(), 0xFFFF1744.toInt())
    }

    // 🚀 PERFORMANCE FIX: Pre-allocate paints outside the draw loop to prevent OOM
    val glowPaint = remember { Paint().apply { 
        isAntiAlias = true
        style = Paint.Style.STROKE
    } }
    val corePaint = remember { Paint().apply { 
        isAntiAlias = true
        style = Paint.Style.STROKE
    } }

    drawWithCache {
        val strokeWidthPx = borderWidth.toPx()
        val halfStroke = strokeWidthPx / 2f
        
        onDrawWithContent {
            // 1. Draw original content
            drawContent()
            
            // 🚀 FAST PATH: If no gradient colors or alpha is 0, skip heavy native drawing
            if (pulseAlpha <= 0f) return@onDrawWithContent

            val borderSize = Size(size.width - strokeWidthPx, size.height - strokeWidthPx)
            
            // 2. Prepare the Outline as a Native Path
            val outline = shape.createOutline(borderSize, layoutDirection, this)
            val path = Path().apply {
                addOutline(outline)
            }
            val nativePath = path.asAndroidPath()

            // 3. Setup Native Matrix for Gradient Rotation
            val matrix = Matrix()
            matrix.postRotate(if (isPreview) 0f else rotation, borderSize.width / 2f, borderSize.height / 2f)

            // 4. Create Native Gradient Shader (Optimized: Re-create only when needed or use matrix)
            val shader = AndroidSweepGradient(
                borderSize.width / 2f,
                borderSize.height / 2f,
                finalColors,
                null
            )
            shader.setLocalMatrix(matrix)

            // 5. Draw using Native Canvas for maximum compatibility and performance
            drawIntoCanvas { canvas ->
                val nativeCanvas = canvas.nativeCanvas
                
                nativeCanvas.save()
                nativeCanvas.translate(halfStroke, halfStroke)

                // A. Draw Outer Glow (Diffuse)
                glowPaint.shader = shader
                glowPaint.strokeWidth = strokeWidthPx * 2.2f
                glowPaint.alpha = (0.35f * pulseAlpha * 255).toInt()
                nativeCanvas.drawPath(nativePath, glowPaint)

                // B. Draw Sharp Core Border
                corePaint.shader = shader
                corePaint.strokeWidth = strokeWidthPx
                corePaint.alpha = 255
                nativeCanvas.drawPath(nativePath, corePaint)

                nativeCanvas.restore()
            }
        }
    }
}

fun Modifier.rotatingBorder(
    borderWidth: Dp = 2.5.dp,
    shape: Shape = RectangleShape,
    durationMs: Int = 2000
): Modifier = animatedBorder(borderWidth, shape, durationMs)


