package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.model.*

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.offlinevoiceassistant.ui.modifiers.*
import com.example.offlinevoiceassistant.ui.theme.*
import kotlinx.coroutines.flow.StateFlow
import android.util.Log
import com.example.offlinevoiceassistant.pipeline.SessionState

@Composable
fun LiveTranslatorScreenWrapper() {
    val viewModel = hiltViewModel<LiveTranslatorViewModel>()
    
    // 3️⃣/7️⃣ Lifecycle Fix: Pipeline reset on resume
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.resetPipeline() // 3️⃣ Continuous Stream Restart
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.stopSession() // 7️⃣ Lifecycle Fix: Stop on pause
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LiveTranslatorScreen(
        viewModel = viewModel,
        amplitude = viewModel.waveformAmplitude,
        sttText = viewModel.sttText.collectAsState(),
        translatedText = viewModel.translatedText.collectAsState(),
        isSpeaking = viewModel.isTtsSpeaking.collectAsState(),
        isClipping = viewModel.isClipping.collectAsState()
    )
}

/**
 * 🎨 LiveTranslatorScreen
 * A high-fidelity real-time visualization of the translation pipeline.
 */
@Composable
fun LiveTranslatorScreen(
    viewModel: LiveTranslatorViewModel,
    amplitude: StateFlow<Float>,           // From AudioCaptureManager
    sttText: State<String>,                // Live STT output
    translatedText: State<String>,         // Live translation output
    isSpeaking: State<Boolean>,            // From TTSManager
    isClipping: State<Boolean>             // Audio quality monitor
) {
    val stt by sttText
    val translated by translatedText
    val speaking by isSpeaking
    val clipping by isClipping
    val sessionState by viewModel.sessionState.collectAsState()
    // Animated smooth transitions

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Live Pipeline Monitor",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "STT -> Translation -> TTS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // 🚀 DEBUG STATE MONITOR
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when (sessionState) {
                    is SessionState.Error -> Color.Red.copy(alpha = 0.2f)
                    SessionState.Listening -> Color.Green.copy(alpha = 0.2f)
                    SessionState.Processing -> Color.Cyan.copy(alpha = 0.2f)
                    SessionState.Translating -> Color.Magenta.copy(alpha = 0.2f)
                    SessionState.Speaking -> Color.Yellow.copy(alpha = 0.2f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.padding(start = 8.dp)
            ) {
                Text(
                    text = sessionState.toString().split("$").last().split("@").first(),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = when (sessionState) {
                        is SessionState.Error -> Color.Red
                        SessionState.Stopped -> Color.Gray
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))

        // ── Amplitude / Waveform ─────────────
        SectionHeader(icon = "🎚️", title = if (speaking) "Output Pulse (TTS)" else "Microphone Waveform")
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
            shape = RoundedCornerShape(16.dp),
            color = CardBackgroundNavy
        ) {
            LiveWaveform(
                amplitude = amplitude,
                modifier = Modifier.padding(horizontal = 16.dp),
                isPulseMode = speaking // Automatically pulse during TTS
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))

        // ── STT Output ─────────────
        SectionHeader(icon = "🎤", title = "Detected Speech (STT)")
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .animatedBorder(
                    borderWidth = 2.dp, 
                    shape = RoundedCornerShape(16.dp),
                    gradientColors = if (clipping) listOf(Color.Red, Color.Red) else null
                ),
            shape = RoundedCornerShape(16.dp),
            color = CardBackgroundNavy,
            border = null
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                Column {
                    Text(
                        text = stt.ifBlank { "Listening..." },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (stt.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                    if (clipping && stt.isNotBlank()) {
                        Text(
                            "⚠️ Speaking too loud",
                            color = Color.Red,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }

        // ── Translated Text ─────────────
        Spacer(modifier = Modifier.height(16.dp))
        SectionHeader(icon = "📝", title = "Translation Output")
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .animatedBorder(2.dp, RoundedCornerShape(16.dp), durationMs = 1600),
            shape = RoundedCornerShape(16.dp),
            color = CardBackgroundNavy,
            border = null
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = translated.ifBlank { "Waiting..." },
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (translated.isBlank()) Color.Gray else Color(0xFF2E7D32)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // ── Control Buttons ─────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val backendStatus by viewModel.backendStatus.collectAsState()
            val startEnabled by viewModel.isStartEnabled.collectAsState()
            val modelStatus by viewModel.modelStatus.collectAsState()
            val isRunning = backendStatus == BackendStatus.RUNNING
            
            // 4️⃣ Optional: Smooth Color Animation (Better UI)
            val buttonColor by animateColorAsState(
                targetValue = when {
                    isRunning -> Color(0xFFE53935) // Red when running
                    startEnabled -> Color(0xFF4CAF50) // Green when ready
                    else -> Color.Gray
                },
                label = "buttonColor"
            )

            Button(
                onClick = { 
                    Log.d("APP_DEBUG", "Start button clicked")
                    if (!isRunning) viewModel.prepareAndStartSession() 
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                enabled = startEnabled || isRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = buttonColor,
                    disabledContainerColor = Color.Gray.copy(alpha = 0.5f)
                )
            ) {
                val buttonText = when {
                    isRunning -> "Running..."
                    modelStatus == ModelStatus.DOWNLOADING -> "Downloading Model..."
                    modelStatus == ModelStatus.READY -> "Start Translation"
                    modelStatus == ModelStatus.MISSING -> "Engine Missing"
                    else -> sessionState.toString().split("$").last()
                }
                Text(
                    text = buttonText,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            
            OutlinedButton(
                onClick = { 
                    Log.d("APP_DEBUG", "Stop button clicked")
                    viewModel.stopSession() 
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                enabled = isRunning
            ) {
                Text("Stop Session")
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SectionHeader(icon: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 18.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title, 
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun VerticalConnector() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}



