package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/**
 * 🌊 LiveWaveform
 * Draws a dynamic, animated waveform based on microphone amplitude.
 */
@Composable
fun LiveWaveform(
    amplitude: StateFlow<Float>,
    modifier: Modifier = Modifier,
    isPulseMode: Boolean = false
) {
    val currentAmp by amplitude.collectAsState()
    
    // 5️⃣ Real-Time Wave Bars (Storing 40 historical frames)
    val bars = remember { mutableStateListOf<Float>().apply { repeat(40) { add(0.01f) } } }
    
    // 6️⃣ Smooth Animation State
    var lastSmoothedAmp by remember { mutableStateOf(0f) }

    // Constants from 2️⃣ and 6️⃣
    val SILENCE_THRESHOLD = 0.02f
    val SMOOTH_FACTOR_OLD = 0.7f
    val SMOOTH_FACTOR_NEW = 0.3f

    // 1️⃣ & 2️⃣ Update logic triggered by incoming amplitude
    LaunchedEffect(isPulseMode) {
        while (true) {
            if (isPulseMode) {
                // Pulse mode for TTS (Simulated rhythm at 30fps)
                val pulse = (0.2f + 0.5f * abs(sin(System.currentTimeMillis() / 150f))).coerceIn(0.1f, 1.0f)
                lastSmoothedAmp = lastSmoothedAmp * 0.7f + pulse * 0.3f
                bars.removeAt(0)
                bars.add(lastSmoothedAmp.coerceAtLeast(0.05f))
            } else {
                val rawAmp = if (currentAmp < SILENCE_THRESHOLD) 0f else currentAmp
                // 6️⃣ Smooth Animation (Real Feel formula)
                lastSmoothedAmp = (lastSmoothedAmp * SMOOTH_FACTOR_OLD) + (rawAmp * SMOOTH_FACTOR_NEW)
                bars.removeAt(0)
                bars.add(lastSmoothedAmp.coerceAtLeast(0.02f))
            }
            delay(30) // ~33 fps for ultra-smooth scrolling
        }
    }

    // 4️⃣ Premium Multi-Color Gradient - Added Red/Orange for user "mowa" look
    val gradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFF1744), // Vibrant Red
            Color(0xFFFF9100), // Electric Orange
            Color(0xFFFF00FF), // Magenta/Purple
            Color(0xFF00B0FF)  // Electric Blue
        )
    )

    Canvas(
        modifier = modifier
            .height(80.dp)
            .fillMaxWidth()
    ) {
        val barCount = bars.size
        val canvasWidth = size.width
        val canvasHeight = size.height
        val barWidth = (canvasWidth / barCount) * 0.7f
        val spacing = (canvasWidth / barCount) * 0.3f
        val centerY = canvasHeight / 2f

        bars.forEachIndexed { index, amp ->
            // 3️⃣ Pitch / Loudness Batti Height
            val barHeight = (amp * canvasHeight * 0.9f).coerceAtLeast(4f)
            val x = index * (barWidth + spacing)

            // Draw symmetrical bars for "Siri/Spotify" feel
            drawLine(
                brush = gradient,
                start = Offset(x, centerY - barHeight / 2),
                end = Offset(x, centerY + barHeight / 2),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}



